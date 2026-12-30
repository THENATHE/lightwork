// The exported cells: unpacked, and turned into faces exactly as the library's LayeredMesher does. Every cloud's faces are
// checked against the checksum the library's own mesher gave for it, so what is drawn is what the mod would draw.

const CHUNK = 32;
const MOST_STEPS = 128;
const DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

/** One script block of the page, inflated once. */
const unpacked = new Map();

function unpack(pack) {
    if (!unpacked.has(pack)) {
        const text = document.getElementById(`pack-${pack}`).textContent;
        const deflated = Uint8Array.from(atob(text), character => character.charCodeAt(0));
        const inflated = new Response(new Blob([deflated]).stream().pipeThrough(new DecompressionStream('deflate-raw'))).arrayBuffer();
        unpacked.set(pack, inflated.then(buffer => new Uint8Array(buffer)));
    }
    return unpacked.get(pack);
}

/**
 * Reads what CloudCells.write wrote. `solid` holds a column's steps one after another, `height` of them, x first, then z.
 */
function readCells(bytes, [, offset, grid, minX, minZ, width, depth, faceCount, faceSum]) {
    const columns = width * depth;
    const runs = [];
    let at = offset;
    let height = 0;
    for (let column = 0; column < columns;) {
        const count = bytes[at++];
        if (count === 0) {
            column += bytes[at++] + 1;
            continue;
        }
        for (let run = 0; run < count; run++) {
            const bottom = bytes[at++];
            const top = bottom + bytes[at++];
            runs.push(column, bottom, top);
            height = Math.max(height, top);
        }
        column++;
    }
    const solid = new Uint8Array(columns * height);
    const lowest = new Int16Array(columns).fill(-1);
    const highest = new Int16Array(columns).fill(-1);
    const gaps = new Uint8Array(columns);
    for (let run = 0; run < runs.length; run += 3) {
        const [column, bottom, top] = [runs[run], runs[run + 1], runs[run + 2]];
        solid.fill(1, column * height + bottom, column * height + top);
        if (lowest[column] < 0) {
            lowest[column] = bottom;
        } else {
            gaps[column]++;
        }
        highest[column] = top - 1;
    }
    const storm = new Uint8Array(columns);
    let left = 0;
    let level = 0;
    for (let column = 0; column < columns; column++) {
        if (lowest[column] < 0) {
            continue;
        }
        if (left === 0) {
            left = bytes[at++] + 1;
            level = bytes[at++];
        }
        storm[column] = level;
        left--;
    }
    return {grid, minX, minZ, width, depth, height, solid, lowest, highest, gaps, storm, faceCount, faceSum};
}

const LONGEST_RUN = 32;
const DEEPEST_RUN = 16;
const RUN_BITS = 13;
const SHADE_BITS = 22;
const ALL_BUT_RUN = ~(31 << RUN_BITS);
const ALL_BUT_STEP_AND_SHADE = ~(127 | 31 << SHADE_BITS);
const JOINED = -1;

const sideOf = look => look >>> 7 & 7;
const runOf = look => (look >>> RUN_BITS & 31) + 1;

/** LayeredMesher.mesh for one chunk with open sky or its own cloud round it: two words a face, placed within the chunk. */
function meshChunk(cells, chunkX, chunkZ) {
    const {minX, minZ, width, depth, height, solid, storm, grid} = cells;
    const faces = [];
    const rowFace = new Int32Array(4 * MOST_STEPS);
    const rowEnd = new Int32Array(4 * MOST_STEPS);
    const columnFace = new Int32Array(2 * CHUNK * MOST_STEPS);
    const columnEnd = new Int32Array(2 * CHUNK * MOST_STEPS).fill(-9);
    let lastRowFlats = new Map();

    const columnAt = (x, z) => {
        const localX = chunkX * CHUNK + x - minX;
        const localZ = chunkZ * CHUNK + z - minZ;
        return localX < 0 || localZ < 0 || localX >= width || localZ >= depth ? -1 : localX + localZ * width;
    };
    const has = (column, step) => column >= 0 && step >= 0 && step < height && solid[column * height + step] === 1;

    const joins = (face, look) => {
        const existing = faces[face + 1];
        if ((existing & ALL_BUT_RUN) !== (look & ALL_BUT_RUN) || runOf(existing) >= LONGEST_RUN) {
            return false;
        }
        faces[face + 1] = existing + (1 << RUN_BITS) | 0;
        return true;
    };
    const emit = (x, z, step, side, shade, stormy) => {
        const look = step | side << 7 | grid << 18 | Math.min(shade, 31) << SHADE_BITS | Math.min(stormy, 31) << 27;
        const alongX = side <= SOUTH;
        const slot = alongX ? side * MOST_STEPS + step : ((side - WEST) * CHUNK + x) * MOST_STEPS + step;
        const [face, end, place] = alongX ? [rowFace, rowEnd, x] : [columnFace, columnEnd, z];
        if (end[slot] !== place - 1 || !joins(face[slot], look)) {
            face[slot] = faces.length;
            faces.push(x | z << 8, look);
        }
        end[slot] = place;
    };

    for (let z = 0; z < CHUNK; z++) {
        rowEnd.fill(-9);
        const rowStart = faces.length;
        for (let x = 0; x < CHUNK; x++) {
            const column = columnAt(x, z);
            if (column < 0) {
                continue;
            }
            let over = 0;
            for (let step = 0; step < height; step++) {
                over += solid[column * height + step];
            }
            const beside = [columnAt(x, z - 1), columnAt(x, z + 1), columnAt(x - 1, z), columnAt(x + 1, z)];
            for (let step = 0; step < height && over > 0; step++) {
                if (!has(column, step)) {
                    continue;
                }
                over--;
                if (!has(column, step - 1)) {
                    emit(x, z, step, DOWN, over, storm[column]);
                }
                if (!has(column, step + 1)) {
                    emit(x, z, step, UP, over, storm[column]);
                }
                for (let side = NORTH; side <= EAST; side++) {
                    if (!has(beside[side - NORTH], step)) {
                        emit(x, z, step, side, over, storm[column]);
                    }
                }
            }
        }
        lastRowFlats = joinRows(faces, rowStart, lastRowFlats);
    }
    joinWalls(faces);
    return faces.filter((word, index) => faces[index & ~1] !== JOINED);
}

/** Joins a row's tops and bottoms into matching ones of the rows before. */
function joinRows(faces, rowStart, lastRowFlats) {
    const rowFlats = new Map();
    for (let face = rowStart; face < faces.length; face += 2) {
        const look = faces[face + 1];
        if (sideOf(look) > UP) {
            continue;
        }
        const key = (look >>> 0) * 256 + (faces[face] & 0xFF);
        const above = lastRowFlats.get(key);
        if (above !== undefined) {
            const place = faces[above];
            const rows = (place >>> 16 & 0xF) + 1;
            if (rows < DEEPEST_RUN) {
                faces[above] = place & 0xFFFF | rows << 16;
                faces[face] = JOINED;
                rowFlats.set(key, above);
                continue;
            }
        }
        rowFlats.set(key, face);
    }
    return rowFlats;
}

/** Joins each wall face into the one under it, lit with the shade of the joined wall's middle step. */
function joinWalls(faces) {
    const growing = new Map();
    for (let face = 0; face < faces.length; face += 2) {
        const place = faces[face];
        const look = faces[face + 1];
        if (place === JOINED || sideOf(look) <= UP) {
            continue;
        }
        const key = ((look & ALL_BUT_STEP_AND_SHADE) >>> 0) * 65536 + (place & 0xFFFF);
        const under = growing.get(key);
        if (under !== undefined) {
            const underPlace = faces[under];
            const underLook = faces[under + 1];
            const steps = (underPlace >>> 16 & 0xF) + 1;
            if ((underLook & 127) + steps === (look & 127) && steps < DEEPEST_RUN) {
                const middleShade = Math.min((look >>> SHADE_BITS & 31) + (steps >> 1), 31);
                faces[under] = underPlace & 0xFFFF | steps << 16;
                faces[under + 1] = underLook & ~(31 << SHADE_BITS) | middleShade << SHADE_BITS;
                faces[face] = JOINED;
                continue;
            }
        }
        growing.set(key, face);
    }
}

/**
 * A cloud's faces in the mod's two words each (LayeredFaces), placed from the cloud's own corner, and whether they are the
 * library's: the same number and the same checksum.
 */
function meshCells(cells) {
    const {minX, minZ, width, depth} = cells;
    const words = [];
    let sum = 0x811C9DC5 | 0;
    const add = word => {
        sum = Math.imul(sum ^ word, 0x01000193);
    };
    for (let chunkZ = Math.floor(minZ / CHUNK); chunkZ <= Math.floor((minZ + depth - 1) / CHUNK); chunkZ++) {
        for (let chunkX = Math.floor(minX / CHUNK); chunkX <= Math.floor((minX + width - 1) / CHUNK); chunkX++) {
            const faces = meshChunk(cells, chunkX, chunkZ);
            if (faces.length === 0) {
                continue;
            }
            add(chunkX);
            add(chunkZ);
            for (let face = 0; face < faces.length; face += 2) {
                add(faces[face]);
                add(faces[face + 1]);
                const x = chunkX * CHUNK + (faces[face] & 0xFF) - minX;
                const z = chunkZ * CHUNK + (faces[face] >>> 8 & 0xFF) - minZ;
                words.push(x & 0x3FFF | (z & 0x3FFF) << 14 | (faces[face] >>> 16 & 0xF) << 28, faces[face + 1]);
            }
        }
    }
    const count = words.length / 2;
    return {words: new Int32Array(words), count, asTheLibrary: count === cells.faceCount && sum === cells.faceSum};
}
