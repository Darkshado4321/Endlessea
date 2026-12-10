// Banc d'essai du pack d'extracteurs : charge le script tel que l'app le
// chargera (prélude + source), avec des réponses HTTP simulées, et vérifie
// que chaque extracteur rend bien l'adresse attendue.
import fs from "node:fs";
import vm from "node:vm";
import path from "node:path";

const SRC = fs.readFileSync(path.resolve(path.dirname(new URL(import.meta.url).pathname), "../extractors-pack.js"), "utf8");

let ROUTES = {};
let REQUESTS = [];

function makeSandbox() {
  const sandbox = {
    console,
    Date,
    Math,
    JSON,
    Set,
    Array,
    String,
    RegExp,
    isNaN,
    parseInt,
    http: {
      async getFull(url, headersJson) {
        REQUESTS.push({ url, headers: JSON.parse(headersJson || "{}") });
        const hit = Object.keys(ROUTES).filter((k) => url.includes(k)).sort((a, b) => b.length - a.length)[0];
        if (!hit) return JSON.stringify({ code: 404, finalUrl: url, headers: {}, body: "" });
        const r = ROUTES[hit];
        return JSON.stringify({ code: 200, finalUrl: r.finalUrl || url, headers: {}, body: r.body });
      },
    },
    extractors: {
      async resolve(url) {
        return JSON.stringify(ROUTES.__nested && url.includes(ROUTES.__nested.match)
          ? ROUTES.__nested.links
          : []);
      },
    },
    atob: (s) => Buffer.from(s, "base64").toString("utf8"),
    btoa: (s) => Buffer.from(s, "utf8").toString("base64"),
    decodeUrl: (s) => decodeURIComponent(s),
    // Pont DOM minimal : suffisant pour les sélecteurs utilisés par le pack.
    dom: (rawHtml, baseUrl = "") => ({
      attr(css, attrName) {
        if (css.includes("iframe")) {
          const m = /<iframe[^>]+src=["']([^"']+)["']/i.exec(rawHtml);
          return m ? new URL(m[1], baseUrl || "https://x/").toString() : "";
        }
        if (css.includes("data-options")) {
          const m = /data-options=["']([^"']+)["']/i.exec(rawHtml);
          return m ? m[1].replace(/&quot;/g, '"') : "";
        }
        if (css.includes("source")) {
          const m = /<source[^>]+src=["']([^"']+)["']/i.exec(rawHtml);
          return m ? new URL(m[1], baseUrl || "https://x/").toString() : "";
        }
        return "";
      },
      select(css) {
        const out = [];
        const re = /<(iframe|a|button)\b([^>]*)>/gi;
        let m;
        while ((m = re.exec(rawHtml)) !== null) {
          const attrs = {};
          const ar = /([\w-]+)=["']([^"']*)["']/g;
          let a;
          while ((a = ar.exec(m[2])) !== null) attrs[a[1]] = a[2];
          out.push({ tag: m[1], attrs, href: attrs.href || "", src: attrs.src || "" });
        }
        return out;
      },
    }),
  };
  sandbox.globalThis = sandbox;
  vm.createContext(sandbox);
  vm.runInContext(SRC, sandbox);
  return sandbox;
}

const S = makeSandbox();
let pass = 0;
let fail = 0;

function check(label, cond, detail) {
  if (cond) {
    pass++;
    console.log("  ok   " + label);
  } else {
    fail++;
    console.log("  FAIL " + label + (detail ? "  -> " + JSON.stringify(detail) : ""));
  }
}

async function run(name, url, referer) {
  ROUTES.__nested = ROUTES.__nested;
  return await S.resolveExtractor(name, url, referer);
}

console.log("\n-- outils --");
check("hostOf retire www et le port", S.hostOf("https://www.Dood.yt:443/e/abc") === "dood.yt");
check("resolveUrl protocole relatif", S.resolveUrl("https://a.io/x/y.html", "//cdn.b/v.mp4") === "https://cdn.b/v.mp4");
check("resolveUrl racine", S.resolveUrl("https://a.io/x/y.html", "/v.mp4") === "https://a.io/v.mp4");
check("resolveUrl relatif au dossier", S.resolveUrl("https://a.io/x/y.html", "v.mp4") === "https://a.io/x/v.mp4");

// Packer réel : eval(function(p,a,c,k,e,d){...}('0="1"',2,2,'x|https://cdn.test/f.m3u8'.split('|')))
const packed = `eval(function(p,a,c,k,e,d){return p}('file:"1"',2,2,'x|https://cdn.test/f.m3u8'.split('|'),0,{}))`;
const unpacked = S.unpackAll(packed);
check("unpackAll remplace les jetons", unpacked.includes("https://cdn.test/f.m3u8"), unpacked.slice(-120));

console.log("\n-- pêche générique (Uqload, StreamWish, Vidoza...) --");
ROUTES = { "uqload.net": { body: 'var player={file:"https://s1.uqload.net/hls/abc/master.m3u8"};' } };
let r = await run("Uqload", "https://uqload.net/e/abc");
check("Uqload trouve le m3u8", r.length === 1 && r[0].url.endsWith("master.m3u8"), r);
check("Uqload étiquette HLS", r[0] && r[0].streamType === "HLS", r[0]);
check("Uqload sans indice de qualité n'invente rien", r[0] && r[0].quality === undefined, r[0]);
check("Uqload pose le Referer", r[0] && r[0].headers.Referer === "https://uqload.net/e/abc", r[0]);

ROUTES = { "lulustream.com": { body: 'sources:[{label:"1080p",file:"https://cdn.lulu/v/x.mp4"},{label:"480p",file:"https://cdn.lulu/v/y.mp4"}]' } };
r = await run("LuluStream", "https://lulustream.com/e/1");
check("LuluStream lit la qualité annoncée par label", r.length === 2 && r[0].quality === "1080p" && r[1].quality === "480p", r);

ROUTES = { "vidoza.net": { body: '<script src="/p.js"></script><img src="https://a/f.jpg"> sources:[{src:"https://cdn.vidoza.net/v/720.mp4"}]' } };
r = await run("Vidoza", "https://vidoza.net/e/zz");
check("Vidoza ignore js/jpg et garde le mp4", r.length === 1 && r[0].url.endsWith("720.mp4"), r);

console.log("\n-- extracteurs à logique propre --");
ROUTES = {
  "dood.yt/e/x": { body: '$.get("/pass_md5/abc/def", ...) token=TOK123' },
  "/pass_md5/abc/def": { body: "https://cdn.dood.yt/stream/" },
};
r = await run("DoodStream", "https://dood.yt/e/x");
check("DoodStream construit l'adresse signée", r.length === 1 && /cdn\.dood\.yt\/stream\/\w{10}\?token=TOK123&expiry=\d+/.test(r[0].url), r);

ROUTES = { "streamtape.com": { body: `document.getElementById('robotlink').innerHTML = '//strtape.tech/get_video?id=1'+ ('xxtoken=abc').substring(2);` } };
r = await run("Streamtape", "https://streamtape.com/e/1");
check("Streamtape recompose la concaténation", r.length === 1 && r[0].url === "https://strtape.tech/get_video?id=1token=abc&stream=1", r);

ROUTES = { "voe.sx": { body: `var sources={'hls':'${Buffer.from("https://cdn.voe.sx/m/master.m3u8").toString("base64")}'};` } };
r = await run("Voe", "https://voe.sx/e/1");
check("Voe décode le base64", r.length === 1 && r[0].url === "https://cdn.voe.sx/m/master.m3u8", r);

ROUTES = { "voe.sx": { body: `window.location.href = 'https://voe-unblock.net/e/2';` }, "voe-unblock.net": { body: 'file:"https://cdn.voe.sx/x/720.mp4"' } };
r = await run("Voe", "https://voe.sx/e/1");
check("Voe suit la redirection JS", r.length === 1 && r[0].url.endsWith("720.mp4"), r);

const okMeta = JSON.stringify({ flashvars: { metadata: JSON.stringify({ hlsManifestUrl: "https://ok.ru/m.m3u8", videos: [{ name: "full", url: "https://ok.ru/1080.mp4" }, { name: "sd", url: "https://ok.ru/480.mp4" }] }) } });
ROUTES = { "ok.ru/video": { body: `<div data-options="${okMeta.replace(/"/g, "&quot;")}"></div>` } };
r = await run("OkRu", "https://ok.ru/video/1");
check("OkRu rend le HLS et les qualités", r.length === 3 && r[0].streamType === "HLS" && r[1].quality === "1080p" && r[2].quality === "480p", r);

ROUTES = { "player/metadata": { body: JSON.stringify({ qualities: { auto: [{ url: "https://dm.net/m.m3u8" }] } }) } };
r = await run("Dailymotion", "https://www.dailymotion.com/video/xabc1");
check("Dailymotion lit les métadonnées", r.length === 1 && r[0].streamType === "HLS", r);

ROUTES = { "api/play/options": { body: JSON.stringify({ video_balancer: { m3u8: "https://rt.ru/m.m3u8" } }) } };
r = await run("RuTube", "https://rutube.ru/video/abc123");
check("RuTube lit le balancer", r.length === 1 && r[0].url === "https://rt.ru/m.m3u8", r);

r = await run("Pixeldrain", "https://pixeldrain.com/u/Kd9fPa2");
check("Pixeldrain construit l'API", r.length === 1 && r[0].url === "https://pixeldrain.com/api/file/Kd9fPa2?download", r);

ROUTES = { "mixdrop.ag/e/": { body: `MDCore.wurl="//s-del.mxdcontent.net/v/x.mp4";` } };
r = await run("Mixdrop", "https://mixdrop.ag/f/abc");
check("Mixdrop convertit /f/ en /e/ et lit wurl", r.length === 1 && r[0].url === "https://s-del.mxdcontent.net/v/x.mp4", r);
check("Mixdrop a bien demandé /e/", REQUESTS.some((q) => q.url.includes("/e/abc")), REQUESTS.slice(-1));

ROUTES = { "sibnet.ru": { body: `player.src([{src: "/v/abc.mp4", type:"video/mp4"}]);` } };
r = await run("Sibnet", "https://video.sibnet.ru/shell.php?videoid=1");
check("Sibnet résout le chemin relatif", r.length === 1 && r[0].url === "https://video.sibnet.ru/v/abc.mp4", r);

ROUTES = { "sendvid.com": { body: `<video><source id="video_source" src="https://cdn.sendvid.com/x.mp4"></video>` } };
r = await run("SendVid", "https://sendvid.com/abc");
check("SendVid lit la balise source", r.length === 1 && r[0].url === "https://cdn.sendvid.com/x.mp4", r);

ROUTES = {
  "multiup.io": { body: `<a href="https://uqload.net/e/mirror1">lien</a>` },
  __nested: { match: "uqload.net", links: [{ url: "https://cdn.uq/x.mp4", server: "Uqload", streamType: "DIRECT_FILE" }] },
};
r = await run("MultiUp", "https://multiup.io/en/download/abc");
check("MultiUp délègue au miroir", r.length === 1 && r[0].server === "Uqload", r);

ROUTES = { "vk.com": { body: `{"hls":"https:\\/\\/vk.com\\/m.m3u8","url720":"https:\\/\\/vk.com\\/720.mp4"}` } };
r = await run("VK Video", "https://vk.com/video_ext.php?oid=1");
check("VK rend HLS + 720p", r.length === 2 && r[0].streamType === "HLS" && r[1].quality === "720p", r);

ROUTES = { "filemoon.sx": { body: `<iframe src="https://filemoon.sx/nested"></iframe>` }, "filemoon.sx/nested": { body: `file:"https://cdn.fm/m.m3u8"` } };
r = await run("Filemoon", "https://filemoon.sx/e/abc");
check("Filemoon suit l'iframe imbriquée", r.some((l) => l.url === "https://cdn.fm/m.m3u8"), r);

console.log("\n-- robustesse --");
ROUTES = {};
r = await run("Uqload", "https://uqload.net/e/mort");
check("page injoignable -> liste vide", Array.isArray(r) && r.length === 0, r);
r = await run("Inconnu", "https://nimporte.quoi/x");
check("extracteur inconnu -> liste vide, pas d'exception", Array.isArray(r) && r.length === 0, r);
ROUTES = { "ok.ru": { body: "<html>page de garde</html>" } };
r = await run("OkRu", "https://ok.ru/video/1");
check("JSON absent -> liste vide", r.length === 0, r);

console.log("\n-- interface --");
check("search rend un résultat paginé vide", (await S.search()).items.length === 0);
check("loadLinks rend une liste vide", (await S.loadLinks()).length === 0);

console.log(`\n${pass} réussites, ${fail} échecs\n`);
process.exit(fail === 0 ? 0 : 1);
