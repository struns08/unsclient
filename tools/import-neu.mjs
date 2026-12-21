import fs from 'node:fs';
import path from 'node:path';
import { gzipSync } from 'node:zlib';

// Import a local NotEnoughUpdates-REPO checkout. No network access is needed.
const [root, output] = process.argv.slice(2);
if (!root || !output) throw new Error('Usage: node tools/import-neu.mjs <repo> <output.json.gz>');
const clean = s => String(s ?? '').replace(/§[0-9a-fk-or]/gi, '');
const slots = ['A1','A2','A3','B1','B2','B3','C1','C2','C3'];
function recipe(r) {
  if (!r || typeof r !== 'object') return null;
  const type = r.type || 'crafting';
  if (type === 'drops') return null;
  const grid = slots.map(k => typeof r[k] === 'string' ? r[k] : '');
  let inputs = Array.isArray(r.inputs) ? r.inputs.map(String) : [];
  if (!inputs.length && r.cost) inputs = (Array.isArray(r.cost) ? r.cost : [r.cost]).map(String);
  if (!inputs.length && r.input) inputs = [String(r.input)];
  if (Array.isArray(r.items)) inputs.push(...r.items.filter(x => typeof x === 'string'));
  return {type, grid: grid.some(Boolean) ? grid : [], inputs,
    count: Number(r.count) || 1, duration: Number(r.duration || r.time) || 0,
    coins: Number(r.coins) || 0};
}
const items = [];
for (const file of fs.readdirSync(path.join(root, 'items')).sort()) {
  if (!file.endsWith('.json')) continue;
  let j;
  try { j = JSON.parse(fs.readFileSync(path.join(root, 'items', file), 'utf8')); }
  catch { continue; }
  if (!j.internalname || !j.displayname) continue;
  const recipes = [];
  for (const r of [j.recipe, ...(Array.isArray(j.recipes) ? j.recipes : [])]) {
    const normalized = recipe(r);
    if (normalized && !recipes.some(x => JSON.stringify(x) === JSON.stringify(normalized))) recipes.push(normalized);
  }
  items.push({id: String(j.internalname), name: clean(j.displayname), icon: j.itemid || '',
    lore: Array.isArray(j.lore) ? j.lore.map(clean) : [], recipes});
}
fs.mkdirSync(path.dirname(output), {recursive:true});
fs.writeFileSync(output, gzipSync(JSON.stringify(items), {level:9}));
console.log(`Imported ${items.length} items into ${output}`);
