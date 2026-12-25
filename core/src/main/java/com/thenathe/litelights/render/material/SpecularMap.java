package com.thenathe.litelights.render.material;

/** What the {@code <name>_s.png} beside a block's texture says about it, in the public LabPBR layout. */
final class SpecularMap {
    /** Green holds how much light a surface reflects head-on, and from here up it names a metal. */
    private static final int FIRST_METAL = 230;
    /** Red holds how smooth it is, and from here on it is taken for polished. */
    private static final int POLISHED = 178;

    private SpecularMap() {
    }

    /** Whether more than half of a texture is metal. */
    static boolean isMetal(int[] abgr) {
        int metals = 0;
        for (int pixel : abgr) {
            if ((pixel >> 8 & 0xFF) >= FIRST_METAL) {
                metals++;
            }
        }
        return metals * 2 > abgr.length;
    }

    /** Whether more than half of a texture is smooth enough to mirror. */
    static boolean isPolished(int[] abgr) {
        int smooth = 0;
        for (int pixel : abgr) {
            if ((pixel & 0xFF) >= POLISHED) {
                smooth++;
            }
        }
        return smooth * 2 > abgr.length;
    }
}
