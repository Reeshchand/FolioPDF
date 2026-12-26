import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInThisContext } from 'node:vm';

// Exercise the same embedded scripts that ship to the browser.
const html = readFileSync(new URL('../FolioPDF.html', import.meta.url), 'utf8');
const blocks = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map(m => m[1]);
runInThisContext(blocks.find(s => s.startsWith('globalThis.PDFLib=')));
const engine = runInThisContext(blocks.find(s => s.startsWith('const Engine=')) + '\nEngine');
const save = (pages, sources = []) =>
    engine.save(pages, sources, {}, 'Test', false, () => {});
const load = bytes => globalThis.PDFLib.PDFDocument.load(bytes);
const page = {w: 612, h: 792, rot: 0, items: [], num: 1};
const first = await load(await save([page]));
const second = await load(await save([{...page, w: 420}]));
assert.equal(first.getPageCount(), 1);
const sources = [{pdf: first}, {pdf: second}];
const pages = [{...page, src: 0}, {...page, src: 1, w: 420}, {...page, src: 0, rot: 90}];
const merged = await load(await save(pages, sources));
assert.deepEqual(merged.getPages().map(p => p.getWidth()), [612, 420, 612]);
assert.deepEqual(merged.getPages().map(p => p.getRotation().angle), [0, 0, 90]);
const selected = engine.range('2-3, 2', pages.length).map(i => pages[i]);
const subset = await load(await save(selected, sources));
assert.deepEqual(subset.getPages().map(p => p.getWidth()), [420, 612]);
assert.throws(() => engine.range('0, 4', pages.length));
console.log('Passed creation, merging, duplicate rotation, page selection and export.');
