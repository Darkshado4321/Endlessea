// Contrôle du manifeste d'un script, calqué sur `ExtensionManifest`
// (extensions-api/.../manifest/ManifestModels.kt).
//
// Raison d'être : kotlinx.serialization refuse en bloc un manifeste dont un
// champ obligatoire manque ou dont le type ne correspond pas. L'application
// se contente alors de « invalid .js package », sans dire lequel. Deux
// paquets ont été publiés ininstallables faute de ce contrôle.
//
//   node test/manifest.mjs dist/*.js
import fs from "node:fs";

const REQUIRED = ["id", "name", "version", "versionName", "apiVersion"];
const SHAPES = {
  id: "string", name: "string", version: "number", versionName: "string",
  apiVersion: "number", iconUrl: "string", entryClass: "string",
  sourceUrl: "string", nsfw: "boolean",
};
const LISTS = ["languages", "types", "permissions"];

function problems(src, label) {
  const out = [];
  const line = /^\s*\/\/\s*@manifest\s+(\{.+\})\s*$/m.exec(src);
  if (!line) {
    out.push("aucune ligne `// @manifest {...}` sur une seule ligne");
    return out;
  }
  let m;
  try {
    m = JSON.parse(line[1]);
  } catch (e) {
    out.push("JSON du manifeste invalide : " + e.message);
    return out;
  }
  for (const k of REQUIRED) if (!(k in m)) out.push(`champ obligatoire absent : ${k}`);
  for (const [k, t] of Object.entries(SHAPES)) {
    if (k in m && m[k] !== null && typeof m[k] !== t) out.push(`${k} doit être ${t}, reçu ${typeof m[k]}`);
  }
  for (const k of LISTS) {
    if (k in m && (!Array.isArray(m[k]) || m[k].some((v) => typeof v !== "string"))) {
      out.push(`${k} doit être une liste de chaînes`);
    }
  }
  if ("author" in m && (typeof m.author !== "object" || Array.isArray(m.author))) {
    out.push(`author doit être un objet {name,url}, reçu ${typeof m.author}`);
  }
  if ("description" in m) {
    const d = m.description;
    if (typeof d !== "object" || Array.isArray(d) || Object.values(d).some((v) => typeof v !== "string")) {
      out.push(`description doit être une carte {"fr":"…"}, reçu ${Array.isArray(d) ? "liste" : typeof d}`);
    }
  }
  if ("capabilities" in m && (typeof m.capabilities !== "object" || Array.isArray(m.capabilities))) {
    out.push("capabilities doit être un objet");
  }
  if (m.apiVersion !== 1) out.push(`apiVersion doit valoir 1, reçu ${m.apiVersion}`);

  // Le bloc d'extracteurs est lu par une regex MULTILINE où `.` ne franchit
  // pas un retour à la ligne : il doit tenir sur une seule ligne.
  if (src.includes("@extractors")) {
    const ex = /^\s*\/\/\s*@extractors\s+(\[.+\])\s*$/m.exec(src);
    if (!ex) out.push("`// @extractors [...]` absent ou réparti sur plusieurs lignes");
    else {
      try {
        const arr = JSON.parse(ex[1]);
        arr.forEach((e, i) => {
          if (!e.name) out.push(`extracteur ${i} sans name`);
          if (!Array.isArray(e.hosts) || !e.hosts.length) out.push(`extracteur ${e.name || i} sans hosts`);
        });
      } catch (e) {
        out.push("JSON du bloc @extractors invalide : " + e.message);
      }
    }
  }
  return out;
}

const files = process.argv.slice(2);
if (!files.length) {
  console.error("usage: node test/manifest.mjs <fichier.js>...");
  process.exit(2);
}
let bad = 0;
for (const f of files) {
  const errs = problems(fs.readFileSync(f, "utf8"), f);
  if (errs.length) {
    bad++;
    console.log(`  REFUSE ${f}`);
    for (const e of errs) console.log("         - " + e);
  } else {
    console.log(`  ok     ${f}`);
  }
}
console.log(`\n${files.length - bad} valide(s), ${bad} refusé(s)\n`);
process.exit(bad ? 1 : 0);
