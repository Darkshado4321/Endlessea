// Verifie qu'un script assemble expose bien ses fonctions sur globalThis
// MEME evalue comme module. Sans cela, JsProviderEngine ne voit aucune
// fonction et rend un repli vide, sans erreur : catalogue vide silencieux.
import { getQuickJS } from "quickjs-emscripten";
import { readFileSync } from "node:fs";

const files = process.argv.slice(2);
if (files.length === 0) { console.error("usage: node test/scope.mjs dist/*.js"); process.exit(2); }
const QJS = await getQuickJS();
const ATTENDU = ["categories", "getMainPage", "search", "load", "loadLinks"];
let echecs = 0;

for (const f of files) {
  const code = readFileSync(f, "utf8");
  for (const mode of ["global", "module"]) {
    const vm = QJS.newContext();
    // Ponts minimaux : seule la portee nous interesse ici.
    const ponts = vm.evalCode("globalThis.http={};globalThis.html={};globalThis.crypto={};globalThis.extractors={};globalThis.console={log(){},warn(){},error(){}};");
    (ponts.value ?? ponts.error).dispose();
    const r = vm.evalCode(code, f, mode === "module" ? { type: "module" } : undefined);
    if (r.error) { console.log(`  REFUSE ${f} [${mode}] erreur de chargement : ${JSON.stringify(vm.dump(r.error)).slice(0, 160)}`); r.error.dispose(); echecs++; vm.dispose(); continue; }
    r.value.dispose();
    const manquantes = [];
    for (const nom of ATTENDU) {
      const t = vm.evalCode(`typeof globalThis.${nom}`);
      const v = vm.dump(t.value ?? t.error);
      (t.value ?? t.error).dispose();
      if (v !== "function") manquantes.push(nom);
    }
    const nom = `${f.split("/").pop()} [${mode}]`;
    if (manquantes.length && manquantes.length === ATTENDU.length) { console.log(`  REFUSE ${nom} aucune fonction globale`); echecs++; }
    else if (manquantes.length) console.log(`  ok     ${nom} (absentes, optionnelles : ${manquantes.join(", ")})`);
    else console.log(`  ok     ${nom} toutes globales`);
    vm.dispose();
  }
}
console.log(echecs ? `\n${echecs} ECHEC(S)` : "\nportee correcte dans les deux modes");
process.exit(echecs ? 1 : 0);
