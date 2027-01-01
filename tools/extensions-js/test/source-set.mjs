#!/usr/bin/env node
import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const root = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
const sourceDir = path.join(root, 'sources');
const files = fs.readdirSync(sourceDir)
  .filter((name) => name.endsWith('.js') && !name.startsWith('_'))
  .sort();
const expectedCatalogs = 26;
const ids = new Set();
const errors = [];

if (files.length !== expectedCatalogs) {
  errors.push(`${expectedCatalogs} sources catalogue attendues, ${files.length} trouvées`);
}
for (const name of files) {
  const source = fs.readFileSync(path.join(sourceDir, name), 'utf8');
  const line = source.split('\n').find((value) => value.startsWith('// @manifest '));
  if (!line) {
    errors.push(`${name}: manifeste absent`);
    continue;
  }
  let manifest;
  try {
    manifest = JSON.parse(line.slice('// @manifest '.length));
  } catch (error) {
    errors.push(`${name}: manifeste JSON invalide (${error.message})`);
    continue;
  }
  if (ids.has(manifest.id)) errors.push(`${name}: id dupliqué ${manifest.id}`);
  ids.add(manifest.id);
  if (!manifest.id?.startsWith('dev.endlesssea.')) errors.push(`${name}: id invalide`);
  if (!Number.isInteger(manifest.version) || manifest.version < 1) errors.push(`${name}: version invalide`);
  for (const entry of ['categories', 'getMainPage', 'search', 'load', 'loadLinks']) {
    if (!new RegExp(`async\\s+function\\s+${entry}\\s*\\(`).test(source)) {
      errors.push(`${name}: point d’entrée ${entry} absent`);
    }
  }
}

if (errors.length) {
  console.error('Jeu de sources JS invalide :');
  errors.forEach((error) => console.error(`- ${error}`));
  process.exit(1);
}
console.log(`Jeu de sources JS complet : ${files.length} catalogues, ids et points d’entrée valides.`);
