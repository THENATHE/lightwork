// What a cloud's shape comes to in numbers, worked out from its cells alone.

/** The columns with cloud, x first. */
function cloudColumns(cells) {
    const columns = [];
    cells.lowest.forEach((bottom, column) => {
        if (bottom >= 0) {
            columns.push(column);
        }
    });
    return columns;
}

/** The corners of the convex outline round a cloud's columns, in cells, and its area. */
function convexOutline(cells, columns) {
    const corners = new Map();
    for (const column of columns) {
        const x = column % cells.width;
        const z = Math.floor(column / cells.width);
        for (const [cornerX, cornerZ] of [[x, z], [x + 1, z], [x, z + 1], [x + 1, z + 1]]) {
            corners.set(cornerX * 100000 + cornerZ, [cornerX, cornerZ]);
        }
    }
    const sorted = [...corners.values()].sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    const half = points => {
        const line = [];
        for (const point of points) {
            while (line.length > 1) {
                const [a, b] = line.slice(-2);
                if ((b[0] - a[0]) * (point[1] - a[1]) - (b[1] - a[1]) * (point[0] - a[0]) > 0) {
                    break;
                }
                line.pop();
            }
            line.push(point);
        }
        return line.slice(0, -1);
    };
    const outline = [...half(sorted), ...half(sorted.reverse())];
    let twice = 0;
    outline.forEach(([x, z], index) => {
        const [nextX, nextZ] = outline[(index + 1) % outline.length];
        twice += x * nextZ - nextX * z;
    });
    return {outline, area: Math.abs(twice) / 2};
}

/**
 * How many separate heads the cloud has: tops that stand at least two steps, and at least 12 % of the cloud's height, over
 * the highest way across to anything taller.
 */
function summits(cells, columns, steps) {
    const least = Math.max(2, Math.round(0.12 * steps));
    const order = [...columns].sort((a, b) => cells.highest[b] - cells.highest[a] || a - b);
    const parent = new Int32Array(cells.lowest.length).fill(-1);
    const peak = new Int16Array(cells.lowest.length);
    const root = column => {
        while (parent[column] !== column) {
            parent[column] = parent[parent[column]];
            column = parent[column];
        }
        return column;
    };
    let joined = 0;
    let heads = 0;
    let pieces = 0;
    for (const column of order) {
        const height = cells.highest[column];
        parent[column] = column;
        peak[column] = height;
        pieces++;
        const x = column % cells.width;
        const z = Math.floor(column / cells.width);
        for (let dz = -1; dz <= 1; dz++) {
            for (let dx = -1; dx <= 1; dx++) {
                const beside = column + dx + dz * cells.width;
                if (x + dx < 0 || x + dx >= cells.width || z + dz < 0 || z + dz >= cells.depth || beside === column || parent[beside] < 0) {
                    continue;
                }
                let [taller, lower] = [root(column), root(beside)];
                if (taller === lower) {
                    continue;
                }
                if (peak[taller] < peak[lower]) {
                    [taller, lower] = [lower, taller];
                }
                heads += peak[lower] - height >= least ? 1 : 0;
                parent[lower] = taller;
                joined++;
            }
        }
    }
    return heads + pieces - joined;
}

/** How many boxes in from the open sky each column is, by the fewest moves between side neighbours: 1 on the outline. */
function boxesIn(cells) {
    const {width, depth, lowest} = cells;
    const inward = new Int32Array(width * depth);
    const at = (x, z) => x < 0 || z < 0 || x >= width || z >= depth ? 0 : inward[x + z * width];
    for (let column = 0; column < inward.length; column++) {
        const x = column % width;
        const z = (column - x) / width;
        inward[column] = lowest[column] < 0 ? 0 : Math.min(at(x - 1, z), at(x, z - 1)) + 1;
    }
    for (let column = inward.length - 1; column >= 0; column--) {
        const x = column % width;
        const z = (column - x) / width;
        inward[column] = lowest[column] < 0 ? 0 : Math.min(inward[column], Math.min(at(x + 1, z), at(x, z + 1)) + 1);
    }
    return inward;
}

function measure(cells, cell, stepHeight) {
    const columns = cloudColumns(cells);
    const count = columns.length;
    let [fromX, toX, fromZ, toZ] = [Infinity, -1, Infinity, -1];
    let [bottom, top, boxes, middleX, middleZ, open] = [Infinity, 0, 0, 0, 0, 0];
    const undersides = new Array(MOST_STEPS + 2).fill(0);
    for (const column of columns) {
        const x = column % cells.width;
        const z = Math.floor(column / cells.width);
        [fromX, toX, fromZ, toZ] = [Math.min(fromX, x), Math.max(toX, x), Math.min(fromZ, z), Math.max(toZ, z)];
        [middleX, middleZ] = [middleX + (x + 0.5) / count, middleZ + (z + 0.5) / count];
        bottom = Math.min(bottom, cells.lowest[column]);
        top = Math.max(top, cells.highest[column] + 1);
        undersides[cells.lowest[column]]++;
        open += cells.gaps[column] > 0 ? 1 : 0;
        for (let step = cells.lowest[column]; step <= cells.highest[column]; step++) {
            boxes += cells.solid[column * cells.height + step];
        }
    }
    const steps = top - bottom;
    const nearLevel = undersides.map((level, step) => (undersides[step - 1] ?? 0) + level + (undersides[step + 1] ?? 0));
    const flat = Math.max(...nearLevel);
    const hull = convexOutline(cells, columns);
    const circle = Math.sqrt(count / Math.PI);
    const inCircle = columns.filter(column => Math.hypot(column % cells.width + 0.5 - middleX, Math.floor(column / cells.width) + 0.5 - middleZ) < circle);
    const crown = columns.filter(column => cells.highest[column] + 1 - bottom >= steps * 0.8);
    const inward = boxesIn(cells);
    const edge = columns.filter(column => inward[column] <= 2);
    const edgeHeight = edge.reduce((sum, column) => sum + cells.highest[column] + 1 - bottom, 0) / edge.length;
    const [boxWidth, boxDepth] = [toX - fromX + 1, toZ - fromZ + 1];
    return {
        width: boxWidth * cell,
        depth: boxDepth * cell,
        height: steps * stepHeight,
        summits: summits(cells, columns, steps),
        circle: inCircle.length / count,
        hull: count / hull.area,
        flat: flat / count,
        flatLevel: nearLevel.indexOf(flat),
        baseRange: (Math.max(...undersides.map((level, step) => level > 0 ? step : 0)) - bottom) * stepHeight,
        rectangle: count / (boxWidth * boxDepth),
        box: boxes / (boxWidth * boxDepth * steps),
        edge: edgeHeight / steps,
        crown: crown.length / count,
        openAir: open / count,
        bottom,
        outline: hull.outline,
        middle: [middleX, middleZ],
        circleRadius: circle,
    };
}

/** What a level of a whole sky comes to: the share of it with cloud, and how many separate clouds stand in it. */
function measureLevel(cells) {
    const seen = new Uint8Array(cells.lowest.length);
    let covered = 0;
    let clouds = 0;
    for (const start of cloudColumns(cells)) {
        covered++;
        if (seen[start]) {
            continue;
        }
        clouds++;
        seen[start] = 1;
        const open = [start];
        while (open.length > 0) {
            const column = open.pop();
            const x = column % cells.width;
            const beside = [x > 0 ? column - 1 : -1, x < cells.width - 1 ? column + 1 : -1, column - cells.width, column + cells.width];
            for (const next of beside) {
                if (next >= 0 && next < seen.length && !seen[next] && cells.lowest[next] >= 0) {
                    seen[next] = 1;
                    open.push(next);
                }
            }
        }
    }
    return {cover: covered / cells.lowest.length, clouds};
}
