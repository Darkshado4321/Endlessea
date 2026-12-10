// Essai en conditions réelles : charge un script .js assemblé avec les ponts
// natifs du dépôt (tools/es-js-harness) et interroge le vrai site.
//   node test/live.mjs cpasmieux
import fs from "node:fs";
import { createJsBridgeContext } from "../../es-js-harness/harness.mjs";

const name = process.argv[2] || "cpasmieux";
const SRC = fs.readFileSync(`dist/${name}.js`, "utf8");
const UA = "Mozilla/5.0 (Linux; Android 13; Pixel 6) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

const ctx = createJsBridgeContext({
  httpResponder: async ({ method, url, body, headers }) => {
    const h = { "User-Agent": UA, "Accept-Language": "fr-FR,fr;q=0.9", ...headers };
    const res = await fetch(url, { method, headers: h, body: method === "GET" ? undefined : body });
    const text = await res.text();
    const out = {};
    res.headers.forEach((v, k) => { out[k] = v; });
    return { code: res.status, finalUrl: res.url || url, headers: out, body: text };
  },
  extractorResolver: async () => [],
  extractorHosts: async () => [],
});
const S = ctx.runScript(SRC);

let pass = 0, fail = 0;
const check = (label, cond, detail) => {
  if (cond) { pass++; console.log("  ok   " + label); }
  else { fail++; console.log("  FAIL " + label + (detail !== undefined ? "  -> " + JSON.stringify(detail).slice(0, 300) : "")); }
};

console.log(`\n=== ${name} en direct ===\n`);

const cats = typeof S.categories === "function" ? await S.categories() : [];
check(`categories() rend des rubriques (${cats.length})`, Array.isArray(cats) && cats.length > 0, cats.slice(0, 3));

const main = await S.getMainPage(1, cats[0] ? (cats[0].key || cats[0].id) : "main");
const items = (main && main.items) || [];
check(`getMainPage() rend des fiches (${items.length})`, items.length > 0);
if (items.length) {
  console.log("       1re fiche :", JSON.stringify({ title: items[0].title, url: items[0].url, poster: (items[0].posterUrl || "").slice(0, 70) }));
  check("la fiche a un titre", !!items[0].title);
  check("la fiche a une adresse", !!items[0].url);
  check("la fiche a une affiche", !!items[0].posterUrl);
}

const found = await S.search("avatar", 1, {});
const sitems = (found && found.items) || [];
check(`search("avatar") rend des résultats (${sitems.length})`, sitems.length > 0, sitems.slice(0, 2).map((i) => i.title));

if (items.length) {
  const det = await S.load(items[0].url);
  check("load() rend une fiche", !!det && !!det.title, det && det.title);
  if (det) {
    console.log("       titre    :", det.title);
    console.log("       synopsis :", String(det.synopsis || "").slice(0, 90) + "...");
    console.log("       genres   :", JSON.stringify(det.genres));
    console.log("       affiche  :", String(det.posterUrl || "").slice(0, 80));
    check("le synopsis est rempli", !!det.synopsis && det.synopsis.length > 25);
    check("les genres ne ramassent pas le menu (<= 6)", Array.isArray(det.genres) && det.genres.length > 0 && det.genres.length <= 6, det.genres);
    const eps = det.episodes || (det.seasons || []).flatMap((s) => s.episodes || []);
    console.log("       épisodes :", eps.length);
    if (eps.length) {
      const links = await S.loadLinks(JSON.stringify({ episodeId: eps[0].id, data: eps[0].data || eps[0].url, number: eps[0].number, season: eps[0].season }));
      check(`loadLinks() rend des liens (${(links || []).length})`, Array.isArray(links) && links.length > 0, (links || []).slice(0, 2));
    } else {
      const links = await S.loadLinks(JSON.stringify({ data: det.url || items[0].url }));
      check(`loadLinks() rend des liens (${(links || []).length})`, Array.isArray(links) && links.length > 0, (links || []).slice(0, 3));
    }
  }
}

console.log(`\n${pass} réussites, ${fail} échecs\n`);
process.exit(fail === 0 ? 0 : 1);
