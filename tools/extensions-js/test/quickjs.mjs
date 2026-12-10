// Exécute un script d'extension dans un VRAI QuickJS, le moteur embarqué par
// l'application, avec les ponts natifs réimplémentés côté hôte.
//
// Raison d'être : Node accepte quantité de choses que QuickJS refuse. Un
// script validé sous Node peut ne produire aucun catalogue sur téléphone,
// sans la moindre trace.
//
//   node test/quickjs.mjs dist/cpasmieux.js
import fs from "node:fs";
import { getQuickJS } from "quickjs-emscripten";

const file = process.argv[2] || "dist/cpasmieux.js";
const SRC = fs.readFileSync(file, "utf8");
const UA = "Mozilla/5.0 (Linux; Android 13; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

const { createJsBridgeContext } = await import("../../es-js-harness/harness.mjs");
// On réutilise les ponts du harnais, mais exécutés côté hôte : QuickJS ne
// voit que des fonctions natives, exactement comme dans l'application.
const bridgeHost = createJsBridgeContext({
  httpResponder: async ({ method, url, body, headers }) => {
    const h = { "User-Agent": UA, "Accept-Language": "fr-FR,fr;q=0.9", ...headers };
    const res = await fetch(url, { method, headers: h, body: method === "GET" ? undefined : body });
    const text = await res.text();
    const out = {};
    res.headers.forEach((v, k) => { out[k] = v; });
    return { code: res.status, finalUrl: res.url || url, headers: out, body: text };
  },
  extractorResolver: async (u) => [{ url: "resolu://" + String(u).slice(0, 50), server: "Test", streamType: "HLS" }],
  extractorHosts: async () => [],
}).runScript("globalThis.__ready = 1;");

const QuickJS = await getQuickJS();
const rt = QuickJS.newRuntime();
rt.setMemoryLimit(64 * 1024 * 1024);
rt.setMaxStackSize(1024 * 1024);
const vm = rt.newContext();

const pending = [];

function defineModule(name, fns, asyncFns = []) {
  const obj = vm.newObject();
  for (const fn of fns) {
    const h = vm.newFunction(fn, (...args) => {
      const a = args.map((x) => vm.dump(x));
      const r = bridgeHost[name][fn](...a);
      return vm.newString(String(r ?? ""));
    });
    vm.setProp(obj, fn, h);
    h.dispose();
  }
  for (const fn of asyncFns) {
    const h = vm.newFunction(fn, (...args) => {
      const a = args.map((x) => vm.dump(x));
      const promise = vm.newPromise();
      pending.push(
        Promise.resolve(bridgeHost[name][fn](...a))
          .then((r) => { const s = vm.newString(String(r ?? "")); promise.resolve(s); s.dispose(); })
          .catch((e) => { const s = vm.newString(String(e && e.message)); promise.reject(s); s.dispose(); })
          .finally(() => { promise.dispose(); }),
      );
      return promise.handle;
    });
    vm.setProp(obj, fn, h);
    h.dispose();
  }
  vm.setProp(vm.global, name, obj);
  obj.dispose();
}

defineModule("http", ["cookies"], ["get", "post", "request", "getFull", "postFull"]);
defineModule("html", ["parse", "select", "selectFirst", "text", "attr", "absUrl", "selectDoc", "selectFirstDoc", "textDoc", "attrDoc"].filter((f) => typeof bridgeHost.html[f] === "function"), []);
defineModule("crypto", ["btoa", "atob", "b64UrlDecode", "urlEncode", "urlDecode", "md5", "sha256", "hmacSha256", "aesCbcDecrypt", "aesGcmDecrypt"], []);
defineModule("extractors", [], ["resolve", "hosts"]);

const consoleObj = vm.newObject();
for (const lvl of ["log", "warn", "error"]) {
  const h = vm.newFunction(lvl, (...args) => { console.log(`       [script.${lvl}]`, args.map((x) => vm.dump(x)).join(" ")); });
  vm.setProp(consoleObj, lvl, h);
  h.dispose();
}
vm.setProp(vm.global, "console", consoleObj);
consoleObj.dispose();

// Le prélude exact de JsProviderEngine.
const PRELUDE = `
globalThis.__settings = {};
globalThis.setting = (k, defVal) => (globalThis.__settings && k in globalThis.__settings) ? globalThis.__settings[k] : defVal;
globalThis.atob = (s) => crypto.atob(String(s ?? ""));
globalThis.btoa = (s) => crypto.btoa(String(s ?? ""));
globalThis.encodeUrl = (s) => crypto.urlEncode(String(s ?? ""));
globalThis.decodeUrl = (s) => crypto.urlDecode(String(s ?? ""));
globalThis.dom = (rawHtml, baseUrl = "") => {
  const handle = html.parse(String(rawHtml ?? ""), baseUrl);
  return {
    select: (css) => handle ? JSON.parse(html.selectDoc(handle, css)) : [],
    first: (css) => handle ? JSON.parse(html.selectFirstDoc(handle, css)) : null,
    text: (css = "") => handle ? html.textDoc(handle, css) : "",
    attr: (css, attrName) => handle ? html.attrDoc(handle, css, attrName) : "",
    absUrl: (rel) => html.absUrl(baseUrl, rel)
  };
};
`;

function evalOrDie(code, label) {
  const r = vm.evalCode(code);
  if (r.error) {
    const err = vm.dump(r.error);
    r.error.dispose();
    console.log(`  REFUSE ${label}`);
    console.log("         " + JSON.stringify(err));
    rt.dispose();
    process.exit(1);
  }
  const v = vm.dump(r.value);
  r.value.dispose();
  return v;
}

console.log(`\n=== ${file} dans un vrai QuickJS ===\n`);
evalOrDie(PRELUDE, "prélude");
console.log("  ok     prélude évalué");
evalOrDie(SRC, "chargement du script (syntaxe / exécution de haut niveau)");
console.log("  ok     script chargé sans erreur de syntaxe");

async function call(expr, label) {
  const r = vm.evalCode(`(async () => { const __r = (${expr}); return JSON.stringify(__r ?? null); })()`);
  if (r.error) {
    const e = vm.dump(r.error);
    r.error.dispose();
    console.log(`  REFUSE ${label} -> ${JSON.stringify(e)}`);
    return null;
  }
  const promise = r.value;
  // On fait tourner les travaux en attente jusqu'à résolution.
  for (let i = 0; i < 400; i++) {
    rt.executePendingJobs();
    const st = vm.getPromiseState(promise);
    if (st.type !== "pending") break;
    if (pending.length) await Promise.race([...pending, new Promise((res) => setTimeout(res, 20))]);
    else await new Promise((res) => setTimeout(res, 20));
  }
  rt.executePendingJobs();
  const st = vm.getPromiseState(promise);
  if (st.type === "pending") { promise.dispose(); console.log(`  REFUSE ${label} -> toujours en attente`); return null; }
  if (st.type === "rejected") {
    const e = vm.dump(st.error);
    st.error.dispose(); promise.dispose();
    console.log(`  REFUSE ${label} -> rejet : ${JSON.stringify(e)}`);
    return null;
  }
  const out = vm.dump(st.value);
  st.value.dispose();
  promise.dispose();
  return JSON.parse(out);
}

let fail = 0;
const cats = await call("typeof categories === 'function' ? await categories() : []", "categories()");
if (!cats || !cats.length) { fail++; console.log("  REFUSE categories() ne rend rien"); }
else console.log(`  ok     categories() -> ${cats.length} rubriques (${cats.slice(0, 3).map((c) => c.key || c.id).join(", ")})`);

const cat = cats && cats[0] ? (cats[0].key || cats[0].id) : "main";
const main = await call(`typeof getMainPage === 'function' ? await getMainPage(1, ${JSON.stringify(cat)}) : {}`, "getMainPage()");
if (!main || !main.items || !main.items.length) { fail++; console.log("  REFUSE getMainPage() ne rend aucune fiche -> " + JSON.stringify(main).slice(0, 200)); }
else console.log(`  ok     getMainPage(1, "${cat}") -> ${main.items.length} fiches, 1re : ${main.items[0].title}`);

const found = await call(`typeof search === 'function' ? await search("avatar", 1, {}) : {}`, "search()");
if (!found || !found.items || !found.items.length) { fail++; console.log("  REFUSE search() ne rend rien"); }
else console.log(`  ok     search("avatar") -> ${found.items.length} résultats`);

if (main && main.items && main.items.length) {
  const det = await call(`await load(${JSON.stringify(main.items[0].url)})`, "load()");
  if (!det || !det.title) { fail++; console.log("  REFUSE load() ne rend pas de fiche"); }
  else console.log(`  ok     load() -> ${det.title} | genres ${JSON.stringify(det.genres)}`);
}

console.log(`\n${fail === 0 ? "TOUT PASSE" : fail + " ECHEC(S)"}\n`);
rt.dispose();
process.exit(fail ? 1 : 0);
