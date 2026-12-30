// The page: what is shown, the camera, the facts beside it.

const byId = id => document.getElementById(id);
const ANY = 'ANY';
/** The height of a player's eyes, in blocks. */
const EYES = 1.62;
const GROUND = -manifest.groundBelow;
const ORBIT_VIEW = Math.PI * 50 / 180;
const PLAYER_VIEW = Math.PI * 70 / 180;
const UNDERSIDE_COLOURS = ['#21459e', '#2987cc', '#30b8ad', '#73d16b', '#dbdb4d', '#f5ab38', '#eb6b38', '#c73347'];

const kindOf = id => manifest.kinds.find(kind => kind.id === id);
const setOf = pane => manifest.sets[state.sets[pane]];

const today = Math.max(manifest.sets.findIndex(set => set.today), 0);
const state = {
    mode: 'cloud',
    /** What the Kind row asks for, which may be any, and the kind shown. */
    asked: ANY,
    kind: 'TALL',
    index: 0,
    weather: 'CLEAR',
    sky: 0,
    sets: [today, manifest.sets.length > 1 ? (today === manifest.sets.length - 1 ? today - 1 : manifest.sets.length - 1) : -1],
    compare: false,
    view: 'quarter',
    look: 'drawn',
    outlines: false,
    time: 8500,
};
/** Orbiting: turned round a point off each pane's middle. Walking: standing at a place and looking round. */
const camera = {walking: false, yaw: 0, pitch: 0, distance: 400, pan: [0, 0, 0], place: [0, 0, 0]};
/** What each pane shows: {parts, middle, size, players, ...}, or null where a shape set has nothing to show. */
let panes = [null, null];

const canvas = byId('canvas');
let renderer;

// ---- What to show ------------------------------------------------------------------------------

const loaded = new Map();

/** A cloud by its number: its cells and its faces, checked against the library's. */
async function cloud(number) {
    if (!loaded.has(number)) {
        const entry = manifest.clouds[number];
        loaded.set(number, unpack(entry[0]).then(bytes => {
            const cells = readCells(bytes, entry);
            const mesh = meshCells(cells);
            return {cells, asTheLibrary: mesh.asTheLibrary, faces: renderer.upload(mesh)};
        }));
    }
    return loaded.get(number);
}

/** Lets go of the clouds not on screen, all but the last few. */
function forgetOldClouds(shown) {
    for (const [number, entry] of loaded) {
        if (loaded.size <= 24) {
            return;
        }
        if (!shown.has(number)) {
            loaded.delete(number);
            entry.then(each => renderer.free(each.faces));
        }
    }
}

const samplesOf = pane => setOf(pane)?.samples[state.kind] ?? [];
const skiesOf = pane => (setOf(pane)?.skies ?? []).filter(sky => sky.weather === state.weather);

/** The sample a pane shows: in the second pane the same cloud as the first's where its set has it, else the one at the same number. */
function sampleFor(pane) {
    const own = samplesOf(pane);
    const first = samplesOf(0)[state.index];
    if (pane === 0 || !first) {
        return {sample: own[state.index], same: true};
    }
    const same = own.find(each => each.sky === first.sky && each.place === first.place);
    return {sample: same ?? own[state.index % own.length], same: same !== undefined};
}

async function cloudPane(pane) {
    const {sample, same} = sampleFor(pane);
    if (!sample) {
        return null;
    }
    const {cells, faces, asTheLibrary} = await cloud(sample.cloud);
    const grid = manifest.grids[cells.grid];
    const facts = measure(cells, grid.cell, manifest.step);
    const base = grid.bottom + facts.bottom * manifest.step;
    const size = [cells.width * grid.cell, facts.height, cells.depth * grid.cell];
    const middle = [0, base + facts.height / 2, 0];
    return {
        sample, same, facts, cells, asTheLibrary, middle, size,
        clouds: [sample.cloud],
        parts: [{faces, origin: [-size[0] / 2, grid.bottom, -size[2] / 2], cell: grid.cell, opacity: OPACITY[cells.grid], lowest: facts.bottom}],
        beside: [-size[0] / 2 - 14, base, size[2] / 2],
    };
}

async function skyPane(pane) {
    const sky = skiesOf(pane)[state.sky];
    if (!sky) {
        return null;
    }
    const numbers = state.view === 'ground' ? sky.fromGround : sky.levels;
    const levels = await Promise.all(numbers.map(cloud));
    const parts = levels.map(({cells, faces}) => {
        const grid = manifest.grids[cells.grid];
        return {faces, origin: [cells.minX * grid.cell, grid.bottom, cells.minZ * grid.cell], cell: grid.cell, opacity: OPACITY[cells.grid], lowest: 0};
    });
    const width = levels[0].cells.width * manifest.grids[0].cell;
    return {
        sky, parts, levels: levels.map(each => each.cells), asTheLibrary: levels.every(each => each.asTheLibrary), clouds: numbers,
        middle: [0, 100, 0], size: [width, 200, width], beside: null,
    };
}

let asked = 0;

async function show({keepCamera = false} = {}) {
    const request = ++asked;
    const wanted = [0, 1].map(pane => pane === 0 || state.compare && state.sets[1] >= 0);
    const made = await Promise.all(wanted.map((want, pane) => want ? (state.mode === 'cloud' ? cloudPane(pane) : skyPane(pane)) : null));
    if (request !== asked) {
        return;
    }
    panes = made;
    forgetOldClouds(new Set(panes.flatMap(pane => pane?.clouds ?? [])));
    if (!keepCamera) {
        setView(state.view);
    }
    syncControls();
    writeLabels();
    writeFacts();
    remember();
    redraw();
}

function random() {
    if (state.mode === 'sky') {
        const others = skiesOf(0).length - 1;
        step(others > 0 ? 1 + Math.floor(Math.random() * others) : 0);
        return;
    }
    const before = [state.kind, state.index].join();
    // Only the newest shapes have every kind.
    const kinds = manifest.kinds.filter(kind => setOf(0).samples[kind.id]);
    if (state.asked !== ANY && samplesOf(0).length < 2) {
        show();
        return;
    }
    do {
        if (state.asked === ANY) {
            state.kind = kinds[Math.floor(Math.random() * kinds.length)].id;
        }
        state.index = Math.floor(Math.random() * samplesOf(0).length);
    } while ([state.kind, state.index].join() === before);
    show();
}

function step(by) {
    const count = state.mode === 'cloud' ? samplesOf(0).length : skiesOf(0).length;
    const name = state.mode === 'cloud' ? 'index' : 'sky';
    if (count === 0) {
        return;
    }
    state[name] = (state[name] + by + count) % count;
    show({keepCamera: state.mode === 'sky'});
}

// ---- The camera --------------------------------------------------------------------------------

const DEGREE = Math.PI / 180;
const VIEWS = {
    quarter: {yaw: -35 * DEGREE, pitch: -24 * DEGREE},
    below: {yaw: -35 * DEGREE, pitch: 48 * DEGREE},
    side: {yaw: 0, pitch: 0},
    above: {yaw: 0, pitch: -89 * DEGREE},
};

function setView(view) {
    state.view = view;
    const shown = panes.filter(pane => pane);
    if (shown.length === 0) {
        return;
    }
    camera.pan = [0, 0, 0];
    camera.walking = view === 'ground' || view === 'fly';
    if (view === 'fly') {
        camera.place = [-700, 70, 700];
        [camera.yaw, camera.pitch] = [45 * DEGREE, -4 * DEGREE];
    } else if (view === 'ground' && state.mode === 'sky') {
        camera.place = [0, GROUND + EYES, 0];
        [camera.yaw, camera.pitch] = [-35 * DEGREE, 32 * DEGREE];
    } else if (view === 'ground') {
        // Far enough to one side to see the base and a flank at once.
        const reach = Math.max(...shown.map(pane => Math.hypot(pane.size[0], pane.size[2]) / 2));
        const away = reach * 0.75 + 70;
        [camera.yaw] = [-35 * DEGREE];
        camera.place = [-Math.sin(camera.yaw) * away, GROUND + EYES, Math.cos(camera.yaw) * away];
        camera.pitch = Math.atan2(shown[0].middle[1] - camera.place[1], away);
    } else {
        [camera.yaw, camera.pitch] = [VIEWS[view].yaw, VIEWS[view].pitch];
        const [width, height] = paneSize();
        camera.distance = state.mode === 'sky' ? 1500 : Math.max(...shown.map(pane => distanceToFit(pane.size, width / height)));
    }
}

/** How far off a box of this size just fits the view, whichever way the camera is turned. */
function distanceToFit(size, aspect) {
    const [across, ahead] = [right(), forward()];
    const up = [-Math.sin(camera.yaw) * ahead[1], Math.cos(camera.pitch), Math.cos(camera.yaw) * ahead[1]];
    const reach = Math.tan(ORBIT_VIEW / 2) * 0.88;
    let distance = 0;
    for (let corner = 0; corner < 8; corner++) {
        const place = size.map((length, axis) => (corner >> axis & 1 ? 0.5 : -0.5) * length);
        const along = axes => axes.reduce((sum, each, axis) => sum + each * place[axis], 0);
        distance = Math.max(distance, Math.max(Math.abs(along(across)) / aspect, Math.abs(along(up))) / reach - along(ahead));
    }
    return distance;
}

function paneSize() {
    return [canvas.clientWidth / (state.compare ? 2 : 1), Math.max(canvas.clientHeight, 1)];
}

const forward = () => [Math.sin(camera.yaw) * Math.cos(camera.pitch), Math.sin(camera.pitch), -Math.cos(camera.yaw) * Math.cos(camera.pitch)];
const right = () => [Math.cos(camera.yaw), 0, Math.sin(camera.yaw)];

function cameraFor(pane) {
    if (camera.walking) {
        return {place: camera.place, yaw: camera.yaw, pitch: camera.pitch, fieldOfView: PLAYER_VIEW};
    }
    const ahead = forward();
    const place = pane.middle.map((middle, axis) => middle + camera.pan[axis] - ahead[axis] * camera.distance);
    return {place, yaw: camera.yaw, pitch: camera.pitch, fieldOfView: ORBIT_VIEW};
}

function pan(right_, up_) {
    const [across, ahead] = [right(), forward()];
    const up = [-Math.sin(camera.yaw) * ahead[1], Math.cos(camera.pitch), Math.cos(camera.yaw) * ahead[1]];
    const moved = camera.walking ? camera.place : camera.pan;
    const next = moved.map((each, axis) => each + across[axis] * right_ + up[axis] * up_);
    camera[camera.walking ? 'place' : 'pan'] = next;
}

let dragging = null;
canvas.addEventListener('pointerdown', event => {
    canvas.setPointerCapture(event.pointerId);
    dragging = {x: event.clientX, y: event.clientY, pan: event.button === 2 || event.button === 1 || event.shiftKey};
});
canvas.addEventListener('pointermove', event => {
    if (!dragging) {
        return;
    }
    const [dx, dy] = [event.clientX - dragging.x, event.clientY - dragging.y];
    [dragging.x, dragging.y] = [event.clientX, event.clientY];
    if (dragging.pan) {
        const perPixel = camera.walking ? 0.4 : 2 * camera.distance * Math.tan(ORBIT_VIEW / 2) / canvas.clientHeight;
        pan(-dx * perPixel, dy * perPixel);
    } else {
        // Orbiting drags the cloud round; standing, it drags the view.
        const turn = camera.walking ? -0.0035 : 0.006;
        camera.yaw += dx * (camera.walking ? turn : -turn);
        camera.pitch = Math.min(Math.max(camera.pitch + dy * (camera.walking ? -turn : -turn), -89.9 * DEGREE), 89.9 * DEGREE);
    }
    redraw();
});
for (const ended of ['pointerup', 'pointercancel']) {
    canvas.addEventListener(ended, () => {
        dragging = null;
    });
}
canvas.addEventListener('contextmenu', event => event.preventDefault());
canvas.addEventListener('wheel', event => {
    event.preventDefault();
    const turns = event.deltaY * (event.deltaMode === 1 ? 33 : 1);
    if (camera.walking) {
        camera.place = camera.place.map((each, axis) => each - forward()[axis] * turns * 0.25);
        keepOverGround();
    } else {
        camera.distance = Math.min(Math.max(camera.distance * Math.exp(turns * 0.0012), 4), 9000);
    }
    redraw();
}, {passive: false});

function keepOverGround() {
    camera.place[1] = Math.max(camera.place[1], GROUND + EYES);
}

// ---- Keys --------------------------------------------------------------------------------------

const held = new Set();
const MOVES = {KeyW: [0, 0, 1], KeyS: [0, 0, -1], KeyA: [-1, 0, 0], KeyD: [1, 0, 0], KeyE: [0, 1, 0], KeyQ: [0, -1, 0]};
let lastMoved = 0;

document.addEventListener('keydown', event => {
    if (event.ctrlKey || event.metaKey || event.altKey || byId('help').open || event.target.matches('select, input[type="range"]')) {
        return;
    }
    if (event.code in MOVES && camera.walking) {
        if (held.size === 0) {
            lastMoved = performance.now();
            requestAnimationFrame(move);
        }
        held.add(event.code);
        return;
    }
    const views = [...document.querySelectorAll('footer [data-view]')].filter(button => button.offsetParent);
    const number = Number(event.key);
    if (event.key === 'r' || event.key === 'R') {
        random();
    } else if (event.key === 'ArrowLeft') {
        step(-1);
    } else if (event.key === 'ArrowRight') {
        step(1);
    } else if (event.key === 'c' || event.key === 'C') {
        byId('compare').click();
    } else if (event.key === 'o' || event.key === 'O') {
        byId('outlines').click();
    } else if (number >= 1 && number <= views.length) {
        views[number - 1].click();
    } else {
        return;
    }
    event.preventDefault();
});
document.addEventListener('keyup', event => held.delete(event.code));
window.addEventListener('blur', () => held.clear());

function move(now) {
    if (held.size === 0) {
        return;
    }
    const speed = 160 * Math.min((now - lastMoved) / 1000, 0.1);
    lastMoved = now;
    for (const code of held) {
        const [across, up, ahead] = MOVES[code];
        const axes = [right(), forward()];
        camera.place = camera.place.map((each, axis) => each + (axes[0][axis] * across + axes[1][axis] * ahead + (axis === 1 ? up : 0)) * speed);
    }
    keepOverGround();
    redraw();
    requestAnimationFrame(move);
}

// ---- Drawing -----------------------------------------------------------------------------------

let drawAsked = false;

function redraw() {
    if (!drawAsked) {
        drawAsked = true;
        requestAnimationFrame(draw);
    }
}

function draw() {
    drawAsked = false;
    const scale = window.devicePixelRatio || 1;
    const [width, height] = [Math.round(canvas.clientWidth * scale), Math.round(canvas.clientHeight * scale)];
    if (canvas.width !== width || canvas.height !== height) {
        [canvas.width, canvas.height] = [width, height];
    }
    const {gl} = renderer;
    gl.disable(gl.SCISSOR_TEST);
    gl.colorMask(true, true, true, true);
    gl.clearColor(0.11, 0.13, 0.16, 1);
    gl.clear(gl.COLOR_BUFFER_BIT);
    const raining = state.mode === 'sky' && (state.weather === 'RAIN' || state.weather === 'THUNDER');
    const light = lightAt(state.time, raining ? 1 : 0, state.weather === 'THUNDER' && raining ? 1 : 0);
    const paneWidth = state.compare ? Math.floor(width / 2) - 1 : width;
    panes.forEach((pane, index) => {
        byId(`player-${index}`).hidden = !pane?.beside;
        if (!pane) {
            return;
        }
        const x = index * (paneWidth + 2);
        // One player on the ground under the clouds, one on a stone beside a cloud's underside.
        const view = cameraFor(pane);
        const players = [...(view.place[1] > GROUND ? [[0, GROUND, 0]] : []), ...(pane.beside ? [pane.beside] : [])];
        const standing = camera.walking && state.mode === 'sky' && state.view === 'ground';
        const viewProjection = renderer.draw({x, y: 0, width: paneWidth, height}, view, {
            parts: pane.parts, players: standing ? [] : players, groundY: GROUND, look: state.look, outlines: state.outlines, light,
        });
        if (pane.beside) {
            placeTag(byId(`player-${index}`), viewProjection, pane.beside, x / scale, paneWidth / scale, height / scale);
        }
    });
}

function placeTag(tag, matrix, [x, y, z], left, width, height) {
    const at = [0, 1, 3].map(row => matrix[row] * x + matrix[4 + row] * (y + 2.4) + matrix[8 + row] * z + matrix[12 + row]);
    const [across, down] = [left + (at[0] / at[2] * 0.5 + 0.5) * width, (0.5 - at[1] / at[2] * 0.5) * height];
    tag.hidden = at[2] <= 0 || across < left + 80 || across > left + width - 80 || down < 24 || down > height;
    tag.style.left = `${across}px`;
    tag.style.top = `${down - 4}px`;
}

// ---- Words -------------------------------------------------------------------------------------

const escaped = text => String(text).replace(/[&<>"]/g, each => `&#${each.charCodeAt(0)};`);

function identity(pane) {
    if (pane.sky) {
        const weather = manifest.weathers.find(each => each.id === pane.sky.weather);
        return [`${weather.label}, sky ${pane.sky.sky}`, `2,048 blocks across, all four levels, round 0, 0 in cloud space`,
            state.view === 'ground' ? 'Thinned as the mod does for a player on the ground' : ''];
    }
    const {sample, same} = pane;
    const lines = [`${kindOf(state.kind).label} ${state.index + 1} of ${samplesOf(0).length}`,
        `Sky ${sample.sky}, ${manifest.weathers.find(each => each.id === sample.weather).label.toLowerCase()} weather, middle at ${sample.x}, ${sample.z}`];
    if (sample.latticeX !== undefined) {
        lines.push(`Body at lattice ${sample.latticeX}, ${sample.latticeZ}${sample.rank === undefined ? '' : `, rank ${sample.rank}`}`
            + (sample.lift > 0 ? `, lifted ${Math.round(sample.lift * 100)} % by the storm` : ''));
    } else if (sample.bodies > 1) {
        lines.push(`${sample.bodies} bodies grown together`);
    }
    if (sample.bodies > 0 && sample.flatColumns > 0) {
        lines.push(`${sample.flatColumns} of its columns are flat cloud touching it`);
    }
    if (!same) {
        lines[0] = `${kindOf(state.kind).label}, another one`;
        lines.push('This set has no cloud at the first one\'s place');
    }
    return lines;
}

function writeLabels() {
    panes.forEach((pane, index) => {
        const label = byId(`label-${index}`);
        label.hidden = !pane;
        label.style.left = index === 0 ? '10px' : 'calc(50% + 10px)';
        if (pane) {
            const [title, ...lines] = identity(pane);
            label.innerHTML = `<strong>${state.compare ? `${'AB'[index]}: ` : ''}${escaped(title)}</strong><span>Shape set ${escaped(setOf(index).label)}</span>`
                + lines.filter(line => line).map(line => `<span>${escaped(line)}</span>`).join('')
                + (pane.asTheLibrary ? '' : '<span class="wrong">Its faces differ from the library\'s: do not trust this one</span>');
        }
    });
    const missing = state.compare && !panes[1] || !panes[0];
    const note = byId('missing');
    note.hidden = !missing;
    note.style.left = state.compare ? 'calc(50% + 24px)' : '24px';
    note.style.right = '24px';
    note.textContent = state.sets[1] < 0 ? 'Only one shape set is exported, so there is nothing to compare it with yet.' : 'This shape set has no such cloud.';
}

const percent = value => `${Math.round(value * 100)} %`;
const blocks = value => `${Math.round(value).toLocaleString('en')}`;
const FACTS = [
    {title: 'Size, in blocks', rows: [
        ['Width', 'width', blocks, 'From its furthest box west to its furthest east'],
        ['Depth', 'depth', blocks, 'From north to south'],
        ['Height', 'height', blocks, 'From its lowest box to its highest'],
    ]},
    {title: 'Completely rounded?', rows: [
        ['Separate summits', 'summits', value => String(Math.round(value)), 'Heads at least 2 steps (and 12 % of the height) over the way across to anything taller. A dome has 1'],
        ['Outline inside a circle', 'circle', percent, 'How much of its outline from above lies inside a circle of the same area round its middle. A disc is 100 %'],
    ]},
    {title: 'Completely blob?', rows: [
        ['Convex outline filled', 'hull', percent, 'Its ground over that of a string pulled tight round it. Near 100 % means no bays or arms'],
    ]},
    {title: 'Completely flat on the bottom?', rows: [
        ['Underside within one step of flat', 'flat', percent, 'The most of its columns whose undersides lie within one step (4 blocks) of a single height'],
        ['Underside rises by, in blocks', 'baseRange', blocks, 'From its lowest underside to its highest. An overhang counts, so a storm\'s anvil or a stacked cloud gives a large number'],
    ]},
    {title: 'Large cylinders or squares?', rows: [
        ['Height at its edge', 'edge', percent, 'The mean height of its outer two boxes, as a share of its full height. A drum is near 100 %'],
        ['Ground under its top fifth', 'crown', percent, 'The share of its columns that reach at least 80 % of its height. A cylinder is 100 %, a cone 4 %, half a ball 36 %'],
        ['Rectangle filled', 'rectangle', percent, 'Its ground over its width times its depth. A square is 100 %, a disc 79 %'],
        ['Bounding box filled', 'box', percent, 'Its boxes over all that would fit in its width, depth and height'],
    ]},
    {title: 'Open air', rows: [
        ['Columns with a gap between two parts', 'openAir', value => value > 0 ? value < 0.01 ? 'under 1 %' : percent(value) : 'none', 'Cloud, then open air, then cloud again over it'],
    ]},
];

/** The middle value of each fact over every sample of a kind, worked out a cloud at a time between frames. */
const typical = new Map();

function typicalOf(setIndex, kind) {
    const key = `${setIndex} ${kind}`;
    if (!typical.has(key)) {
        typical.set(key, null);
        gatherTypical(setIndex, kind).then(facts => {
            typical.set(key, facts);
            writeFacts();
        });
    }
    return typical.get(key);
}

async function gatherTypical(setIndex, kind) {
    const all = [];
    for (const sample of manifest.sets[setIndex].samples[kind]) {
        const entry = manifest.clouds[sample.cloud];
        const cells = readCells(await unpack(entry[0]), entry);
        all.push(measure(cells, manifest.grids[cells.grid].cell, manifest.step));
        await new Promise(resolve => setTimeout(resolve));
    }
    const middle = name => {
        const values = all.map(facts => facts[name]).sort((a, b) => a - b);
        return (values[values.length - 1 >> 1] + values[values.length >> 1]) / 2;
    };
    return Object.fromEntries(FACTS.flatMap(({rows}) => rows.map(([, name]) => [name, middle(name)])));
}

function writeFacts() {
    const shown = panes.map((pane, index) => ({pane, index})).filter(({pane}) => pane);
    const facts = byId('facts');
    if (state.mode === 'sky') {
        facts.innerHTML = '<h2>This square of sky</h2><p>The share of it each level covers, and how many separate clouds stand in it.</p>'
            + `<table><thead><tr><th>Level</th>${shown.map(({index}) => `<th>${shown.length > 1 ? 'AB'[index] : ''} cover</th><th>clouds</th>`).join('')}</tr></thead><tbody>`
            + manifest.grids.map((grid, level) => `<tr><td>${['Low', 'Middle', 'High', 'Top'][level] ?? level + 1}, boxes of ${grid.cell}</td>`
                + shown.map(({pane}) => {
                    const {cover, clouds} = measureLevel(pane.levels[level]);
                    return `<td>${(cover * 100).toFixed(1)} %</td><td>${clouds}</td>`;
                }).join('') + '</tr>').join('')
            + `</tbody></table><h2>The weather</h2><p>${escaped(manifest.weathers.find(each => each.id === state.weather).about)}</p>`;
        return;
    }
    const kind = kindOf(state.kind);
    const columns = shown.map(({pane, index}) => ({name: shown.length > 1 ? 'AB'[index] : 'This one', facts: pane.facts, typical: typicalOf(state.sets[index], state.kind)}));
    const heads = columns.map(({name}) => `<th>${name}</th><th>typical</th>`).join('');
    facts.innerHTML = `<h2>${escaped(kind.label)}</h2><p>${escaped(kind.about)}</p>`
        + shown.map(({index}) => `<div class="maps"><figure><canvas id="outline-${index}"></canvas><figcaption>${shown.length > 1 ? `${'AB'[index]}: outline` : 'Outline'} from above, `
            + `string pulled tight, circle</figcaption></figure><figure><canvas id="under-${index}"></canvas><figcaption>${shown.length > 1 ? `${'AB'[index]}: underside` : 'Underside'} from below, by height</figcaption></figure></div>`).join('')
        + `<div class="key">${UNDERSIDE_COLOURS.map((colour, steps) => `<span style="background:${colour};${steps === 0 || steps === 7 ? 'color:#fff' : ''}">${steps * manifest.step}${steps === 7 ? '+' : ''}</span>`).join('')}</div>`
        + `<p>Blocks over its lowest point. "Typical" is the middle value of all ${samplesOf(0).length} exported.</p>`
        + `<table><thead><tr><th></th>${heads}</tr></thead>`
        + FACTS.map(({title, rows}) => `<tbody><tr><td colspan="${1 + columns.length * 2}"><h2>${title}</h2></td></tr>`
            + rows.map(([label, name, words, about]) => `<tr title="${escaped(about)}"><td>${label}</td>`
                + columns.map(column => `<td>${words(column.facts[name])}</td><td class="typical">${column.typical ? words(column.typical[name]) : '…'}</td>`).join('') + '</tr>').join('')
            + '</tbody>').join('')
        + '</table>';
    shown.forEach(({pane, index}) => drawMaps(pane, byId(`outline-${index}`), byId(`under-${index}`)));
}

/** The cloud's ground with its convex outline and the circle of its area, and its undersides coloured by height. */
function drawMaps({cells, facts}, outline, under) {
    const span = Math.max(cells.width, cells.depth) * 1.12;
    const across = 300;
    const scale = across / span;
    const place = (x, z) => [across / 2 + (x - cells.width / 2) * scale, across / 2 + (z - cells.depth / 2) * scale];
    for (const map of [outline, under]) {
        [map.width, map.height] = [across, across];
        const context = map.getContext('2d');
        cells.lowest.forEach((bottom, column) => {
            if (bottom < 0) {
                return;
            }
            const x = column % cells.width;
            const [left, top] = place(map === under ? cells.width - 1 - x : x, Math.floor(column / cells.width));
            context.fillStyle = map === under ? UNDERSIDE_COLOURS[Math.min(bottom - facts.bottom, 7)] : '#dfe6ee';
            context.fillRect(left, top, Math.ceil(scale + 0.2), Math.ceil(scale + 0.2));
        });
    }
    const context = outline.getContext('2d');
    context.lineWidth = 3;
    context.strokeStyle = '#ffc857';
    context.beginPath();
    facts.outline.forEach(([x, z]) => context.lineTo(...place(x, z)));
    context.closePath();
    context.stroke();
    context.strokeStyle = '#ff7a6b';
    context.setLineDash([9, 7]);
    context.beginPath();
    context.arc(...place(...facts.middle), facts.circleRadius * scale, 0, Math.PI * 2);
    context.stroke();
}

function writeHelp() {
    byId('help').innerHTML = `<button autofocus>Close</button>
<h2>Controls</h2>
<ul>
<li>Drag to turn round the cloud, wheel to come closer, right-drag or Shift-drag to move sideways.</li>
<li><kbd>R</kbd> random, <kbd>Left</kbd> <kbd>Right</kbd> previous and next, <kbd>1</kbd> to <kbd>5</kbd> views, <kbd>C</kbd> compare, <kbd>O</kbd> box outlines.</li>
<li>Standing on the ground or flying: drag to look round, <kbd>W</kbd> <kbd>A</kbd> <kbd>S</kbd> <kbd>D</kbd> to move, <kbd>E</kbd> up, <kbd>Q</kbd> down.</li>
<li>Kind "Any" lets Random pick the kind too. The address bar always holds what is on screen, so a link brings it back.</li>
</ul>
<h2>Where the clouds come from</h2>
<ul>
<li>Every cloud is the output of Layered Clouds ${escaped(manifest.library)}, box for box, with the mod's default settings: ${escaped(manifest.settings)}, four levels. Nothing is redrawn or invented here.</li>
<li>${escaped(manifest.check)} The page makes the faces the way the library does and compares them with the library's own checksum each time; a cloud that differed would say so in red.</li>
<li>Fair-weather clouds are cut out of a real sky: everything that touches, and nothing else. One that touches another is under "Heaps grown together", so the other kinds lean a little toward clouds that stand alone.</li>
<li>Storm masses and heaps lifted by a storm are shown on their own. In the game they stand in the rain deck and run into each other: see Whole sky, Thunder or One storm.</li>
</ul>
<h2>What the mod does between the library's answer and the screen</h2>
<ul>
<li><strong>Shown here as the mod does it:</strong> only outer faces are drawn, joined into larger ones; each side's fixed shade; the light of the time of day; darker parts under thick or stormy cloud; each level's see-through; only the nearest face of a cloud shows; storm walls low on a cloud darkened toward the underside.</li>
<li><strong>Only in Whole sky, Player on the ground:</strong> heaps more than 576 blocks away are thinned out, whole ones at a time. The other views show the sky without it, as from among the clouds.</li>
<li><strong>Left out: far clouds in wider boxes.</strong> The mod draws clouds more than about 160 boxes away (1,280 blocks on the low level, 640 on the top one) in boxes twice as wide, then wider still. Here everything is at full detail.</li>
<li><strong>Left out: fades.</strong> The dithered fade over the last 15 % of the cloud distance (8,192 blocks by default), and the fade when the weather changes a cloud.</li>
<li><strong>Left out: the air.</strong> Haze and fog with distance, the fog inside a cloud, lightning, rain, shadows on the land, the look from under water, and any brightness or colour change made to the whole picture afterwards. The sky, sun and ground here are simple stand-ins, so night and the underside of a storm can look darker than in the game.</li>
<li><strong>Not the mod's:</strong> box outlines, the underside colours, the silhouette, the stone with the player on it. A cut-out square's straight sides (the rain deck's, and the edge of a whole sky) are the cut, not a shape.</li>
<li>No step raises or moves a cloud after the library has answered; the wind only carries the whole sky along. Storms here all lean west, the library's own direction; in the game they lean with the wind. How strong each rain and storm is was chosen for this page, within what the mod uses.</li>
</ul>`;
    byId('help').querySelector('button').addEventListener('click', () => byId('help').close());
}

// ---- Controls ----------------------------------------------------------------------------------

function fillSelect(select, options) {
    select.innerHTML = options.map(([value, label]) => `<option value="${escaped(value)}">${escaped(label)}</option>`).join('');
}

function syncControls() {
    document.body.dataset.mode = state.mode;
    document.body.toggleAttribute('data-compare', state.compare);
    document.querySelectorAll('[data-mode]').forEach(button => button.setAttribute('aria-pressed', button.dataset.mode === state.mode));
    document.querySelectorAll('[data-view]').forEach(button => button.setAttribute('aria-pressed', button.dataset.view === state.view));
    byId('compare').setAttribute('aria-pressed', state.compare);
    byId('kind').value = state.asked;
    byId('weather').value = state.weather;
    byId('set-0').value = state.sets[0];
    byId('set-1').value = state.sets[1];
    byId('look').value = state.look;
    byId('outlines').checked = state.outlines;
    byId('time').value = state.time;
    const minutes = Math.floor((state.time + 6000) % 24000 * 0.06);
    byId('clock').textContent = `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
}

const REMEMBERED = ['mode', 'asked', 'kind', 'index', 'weather', 'sky', 'compare', 'view', 'look', 'outlines', 'time'];

/** Keeps what is shown in the address, so a link or a reload brings it back. */
function remember() {
    const words = new URLSearchParams(REMEMBERED.map(name => [name, state[name]]));
    words.set('sets', state.sets.map(index => manifest.sets[index]?.id ?? '').join());
    try {
        history.replaceState(null, '', `#${words}`);
    } catch {
        // Some browsers don't allow it for a file; the page works without.
    }
}

function recall() {
    const words = new URLSearchParams(location.hash.slice(1));
    for (const name of REMEMBERED) {
        const word = words.get(name);
        if (word !== null) {
            state[name] = typeof state[name] === 'number' ? Number(word) || 0 : typeof state[name] === 'boolean' ? word === 'true' : word;
        }
    }
    (words.get('sets') ?? '').split(',').forEach((id, pane) => {
        const index = manifest.sets.findIndex(set => set.id === id);
        state.sets[pane] = index >= 0 ? index : state.sets[pane];
    });
    if (!kindOf(state.kind)) {
        state.kind = manifest.kinds[0].id;
    }
}

function wire() {
    fillSelect(byId('kind'), [[ANY, 'Any (surprise me)'], ...manifest.kinds.map(kind => [kind.id, kind.label])]);
    fillSelect(byId('weather'), manifest.weathers.map(weather => [weather.id, weather.label]));
    const sets = manifest.sets.map((set, index) => [index, set.label]);
    fillSelect(byId('set-0'), sets);
    fillSelect(byId('set-1'), sets.length > 1 ? sets : [[-1, 'nothing exported yet']]);
    document.querySelectorAll('button[data-mode]').forEach(button => button.addEventListener('click', () => {
        state.mode = button.dataset.mode;
        state.view = 'quarter';
        show();
    }));
    document.querySelectorAll('[data-view]').forEach(button => button.addEventListener('click', () => {
        setView(button.dataset.view);
        show({keepCamera: true});
    }));
    byId('kind').addEventListener('change', event => {
        state.asked = event.target.value;
        if (state.asked === ANY) {
            random();
            return;
        }
        [state.kind, state.index] = [state.asked, 0];
        show();
    });
    byId('weather').addEventListener('change', event => {
        [state.weather, state.sky] = [event.target.value, 0];
        show({keepCamera: true});
    });
    [0, 1].forEach(pane => byId(`set-${pane}`).addEventListener('change', event => {
        state.sets[pane] = Number(event.target.value);
        show({keepCamera: true});
    }));
    byId('random').addEventListener('click', random);
    byId('previous').addEventListener('click', () => step(-1));
    byId('next').addEventListener('click', () => step(1));
    byId('compare').addEventListener('click', () => {
        state.compare = !state.compare;
        show();
    });
    byId('look').addEventListener('change', event => {
        state.look = event.target.value;
        if (state.look === 'heights') {
            // Undersides only show from under them.
            setView('below');
        }
        show({keepCamera: true});
    });
    byId('outlines').addEventListener('change', event => {
        state.outlines = event.target.checked;
        show({keepCamera: true});
    });
    byId('time').addEventListener('input', event => {
        state.time = Number(event.target.value);
        syncControls();
        remember();
        redraw();
    });
    byId('help-open').addEventListener('click', () => byId('help').showModal());
    // A control that keeps the focus would take the arrow keys.
    document.querySelectorAll('header select, footer select, footer input').forEach(control => control.addEventListener('change', () => control.blur()));
    new ResizeObserver(redraw).observe(canvas);
}

function start() {
    try {
        renderer = new Renderer(canvas);
    } catch (error) {
        byId('missing').textContent = error.message;
        return;
    }
    recall();
    wire();
    writeHelp();
    show();
}

start();
