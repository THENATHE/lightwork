// Unpacks every cloud of a written shape viewer with the page's own code and compares its faces with the checksum the
// library's mesher gave for it: node src/tools/check-page.mjs <folder>/cloud-shapes.html
import {readFileSync} from 'node:fs';
import {inflateRawSync} from 'node:zlib';

const page = readFileSync(process.argv[2], 'utf8');
const block = id => page.match(new RegExp(`<script type="[a-z/]+" id="${id}">([^<]*)</script>`))[1];
const manifest = JSON.parse(block('manifest'));
const code = readFileSync(new URL('resources/shape-viewer/cells.js', import.meta.url), 'utf8');
if (!page.includes(code.trim())) {
    throw new Error('The page was made with another cells.js: run shapeViewer again');
}
const {readCells, meshCells} = new Function(`${code}; return {readCells, meshCells};`)();

const packs = new Map();
let faces = 0;
let wrong = 0;
for (const entry of manifest.clouds) {
    const [pack] = entry;
    if (!packs.has(pack)) {
        packs.set(pack, inflateRawSync(Buffer.from(block(`pack-${pack}`), 'base64')));
    }
    const mesh = meshCells(readCells(packs.get(pack), entry));
    faces += mesh.count;
    wrong += mesh.asTheLibrary ? 0 : 1;
}
console.log(`${manifest.clouds.length} distinct clouds and levels, ${faces.toLocaleString('en')} faces: ${wrong === 0 ? 'all as the library makes them' : `${wrong} DIFFER`}`);
process.exitCode = wrong === 0 ? 0 : 1;
