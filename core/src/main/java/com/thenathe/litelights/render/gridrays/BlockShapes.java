package com.thenathe.litelights.render.gridrays;

import java.util.ArrayList;
import java.util.List;

/** The faces and boxes of what stands in a block, by their place from the block's lowest corner. They may reach out of it. */
record BlockShapes(List<KindTables.Face> faces, List<KindTables.Box> boxes) {
    static final BlockShapes NONE = new BlockShapes(List.of(), List.of());
    /** What reaches less far into the next block than this, in blocks, isn't in it. */
    private static final float EDGE = 1.0f / 256.0f;

    boolean isEmpty() {
        return faces.isEmpty() && boxes.isEmpty();
    }

    BlockShapes and(BlockShapes others) {
        if (isEmpty() || others.isEmpty()) {
            return isEmpty() ? others : this;
        }
        List<KindTables.Face> allFaces = new ArrayList<>(faces);
        allFaces.addAll(others.faces);
        List<KindTables.Box> allBoxes = new ArrayList<>(boxes);
        allBoxes.addAll(others.boxes);
        return new BlockShapes(allFaces, allBoxes);
    }

    BlockShapes movedBy(float x, float y, float z) {
        if (x == 0.0f && y == 0.0f && z == 0.0f) {
            return this;
        }
        return new BlockShapes(faces.stream().map(face -> moved(face, x, y, z)).toList(),
            boxes.stream().map(box -> new KindTables.Box(box.minX() + x, box.minY() + y, box.minZ() + z, box.maxX() + x, box.maxY() + y, box.maxZ() + z)).toList());
    }

    private static KindTables.Face moved(KindTables.Face face, float x, float y, float z) {
        float[] corner = {face.corner()[0] + x, face.corner()[1] + y, face.corner()[2] + z};
        return new KindTables.Face(corner, face.alongU(), face.alongV(), face.texel(), face.texelAlongU(), face.texelAlongV(), face.mask());
    }

    /** What of this reaches into the block that is one further on along each axis (-1, 0 or 1), by its place from that block's corner. */
    BlockShapes reachingInto(int stepX, int stepY, int stepZ) {
        List<KindTables.Face> facesThere = faces.stream().filter(face -> reaches(face, 0, stepX) && reaches(face, 1, stepY) && reaches(face, 2, stepZ)).toList();
        List<KindTables.Box> boxesThere = boxes.stream().filter(box -> reaches(box.minX(), box.maxX(), stepX) && reaches(box.minY(), box.maxY(), stepY)
            && reaches(box.minZ(), box.maxZ(), stepZ)).toList();
        return facesThere.isEmpty() && boxesThere.isEmpty() ? NONE : new BlockShapes(facesThere, boxesThere).movedBy(-stepX, -stepY, -stepZ);
    }

    private static boolean reaches(KindTables.Face face, int axis, int step) {
        float corner = face.corner()[axis];
        float u = face.alongU()[axis];
        float v = face.alongV()[axis];
        return reaches(corner + Math.min(u, 0.0f) + Math.min(v, 0.0f), corner + Math.max(u, 0.0f) + Math.max(v, 0.0f), step);
    }

    private static boolean reaches(float low, float high, int step) {
        // a face in the side of the block belongs to the block itself
        return step == 0 ? low <= 1.0f && high >= 0.0f : low < step + 1.0f - EDGE && high > step + EDGE;
    }
}
