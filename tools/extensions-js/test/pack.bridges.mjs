// Contre-épreuve du pack avec le harnais officiel du dépôt
// (dkx2/tools/es-js-harness), qui réimplémente les ponts natifs réels —
// notamment `dom()`, là où un stub maison risque de mentir.
import fs from "node:fs";
import path from "node:path";
import { createJsBridgeContext } from "../../es-js-harness/harness.mjs";

const SRC = fs.readFileSync(path.resolve(path.dirname(new URL(import.meta.url).pathname), "../extractors-pack.js"), "utf8");

let ROUTES = {};
const ctx = createJsBridgeContext({
  httpResponder: async ({ url }) => {
    const hit = Object.keys(ROUTES).filter((k) => url.includes(k)).sort((a, b) => b.length - a.length)[0];
    if (!hit) return { code: 404, finalUrl: url, headers: {}, body: "" };
    return { code: 200, finalUrl: ROUTES[hit].finalUrl || url, headers: {}, body: ROUTES[hit].body };
  },
  extractorResolver: async (url) =>
    url.includes("uqload.net") ? [{ url: "https://cdn.uq/x.mp4", server: "Uqload", streamType: "DIRECT_FILE" }] : [],
});
const S = ctx.runScript(SRC);

let pass = 0;
let fail = 0;
const check = (label, cond, detail) => {
  if (cond) { pass++; console.log("  ok   " + label); }
  else { fail++; console.log("  FAIL " + label + (detail ? "  -> " + JSON.stringify(detail) : "")); }
};

console.log("\n-- appels dom() contre les vrais ponts --");

ROUTES = {
  "filemoon.sx/e/abc": { body: `<html><body><iframe src="/nested/player" allowfullscreen></iframe></body></html>` },
  "filemoon.sx/nested/player": { body: `jwplayer().setup({file:"https://cdn.fm/m/master.m3u8"});` },
};
let r = await S.resolveExtractor("Filemoon", "https://filemoon.sx/e/abc");
check("Filemoon : iframe relative suivie et résolue", r.some((l) => l.url === "https://cdn.fm/m/master.m3u8"), r);

ROUTES = { "sendvid.com": { body: `<video><source id="video_source" src="https://cdn.sendvid.com/x.mp4" type="video/mp4"></video>` } };
r = await S.resolveExtractor("SendVid", "https://sendvid.com/abc");
check("SendVid : balise source lue par le pont", r.length === 1 && r[0].url === "https://cdn.sendvid.com/x.mp4", r);

const meta = JSON.stringify({ flashvars: { metadata: JSON.stringify({ hlsManifestUrl: "https://ok.ru/m.m3u8", videos: [{ name: "hd", url: "https://ok.ru/720.mp4" }] }) } });
ROUTES = { "ok.ru/video": { body: `<div data-module="OKVideo" data-options='${meta}'></div>` } };
r = await S.resolveExtractor("OkRu", "https://ok.ru/video/1");
check("OkRu : attribut data-options lu puis décodé", r.length === 2 && r[0].streamType === "HLS" && r[1].quality === "720p", r);

ROUTES = { "multiup.io": { body: `<div><a href="https://uqload.net/e/m1" class="mirror">Uqload</a><a href="/local">x</a></div>` } };
r = await S.resolveExtractor("MultiUp", "https://multiup.io/en/download/abc");
check("MultiUp : miroir repéré puis délégué", r.length === 1 && r[0].server === "Uqload", r);

ROUTES = { "multiup.io": { body: `<div><a href="https://multiup.org/autre">soi-même</a></div>` } };
r = await S.resolveExtractor("MultiUp", "https://multiup.io/en/download/abc");
check("MultiUp : ne se rappelle pas lui-même", r.length === 0, r);

console.log(`\n${pass} réussites, ${fail} échecs\n`);
process.exit(fail === 0 ? 0 : 1);
