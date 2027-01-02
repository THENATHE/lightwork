package com.thenathe.panelwork.layout;

/**
 * What part of the world a map viewport shows: the block in its middle and how many blocks a GUI pixel covers.
 * North is up, so x runs to the right and z down. It only does the arithmetic; {@code MapFrame} holds one and
 * moves it with the pointer.
 */
public final class MapView {
    private double centreX;
    private double centreZ;
    private double blocksPerPixel = 1;
    private double closest = 0.125;
    private double farthest = 64;
    private int width;
    private int height;

    /** The viewport's size in GUI pixels, inside its frame. */
    public void resize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    /** How far in and out the map can be zoomed, in blocks a pixel. */
    public void limits(double closest, double farthest) {
        this.closest = closest;
        this.farthest = farthest;
        blocksPerPixel = Math.clamp(blocksPerPixel, closest, farthest);
    }

    public void lookAt(double blockX, double blockZ) {
        centreX = blockX;
        centreZ = blockZ;
    }

    public double centreX() {
        return centreX;
    }

    public double centreZ() {
        return centreZ;
    }

    public double blocksPerPixel() {
        return blocksPerPixel;
    }

    public void setBlocksPerPixel(double blocksPerPixel) {
        this.blocksPerPixel = Math.clamp(blocksPerPixel, closest, farthest);
    }

    public double pixelX(double blockX) {
        return width / 2.0 + (blockX - centreX) / blocksPerPixel;
    }

    public double pixelY(double blockZ) {
        return height / 2.0 + (blockZ - centreZ) / blocksPerPixel;
    }

    public double blockX(double pixelX) {
        return centreX + (pixelX - width / 2.0) * blocksPerPixel;
    }

    public double blockZ(double pixelY) {
        return centreZ + (pixelY - height / 2.0) * blocksPerPixel;
    }

    /** Moves the map with a drag of this many pixels: the land follows the pointer. */
    public void pan(double pixelsX, double pixelsY) {
        centreX -= pixelsX * blocksPerPixel;
        centreZ -= pixelsY * blocksPerPixel;
    }

    /**
     * Zooms by a factor (under 1 comes closer) so that the block under this pixel stays under it, as when the
     * wheel is turned over a place.
     */
    public void zoomAt(double pixelX, double pixelY, double factor) {
        double blockX = blockX(pixelX);
        double blockZ = blockZ(pixelY);
        setBlocksPerPixel(blocksPerPixel * factor);
        centreX = blockX - (pixelX - width / 2.0) * blocksPerPixel;
        centreZ = blockZ - (pixelY - height / 2.0) * blocksPerPixel;
    }

    /** Shows all of a rectangle of blocks with a margin of pixels around it, as close as the limits allow. */
    public void fit(double minX, double minZ, double maxX, double maxZ, int margin) {
        lookAt((minX + maxX) / 2, (minZ + maxZ) / 2);
        double roomX = Math.max(1, width - 2 * margin);
        double roomY = Math.max(1, height - 2 * margin);
        setBlocksPerPixel(Math.max((maxX - minX) / roomX, (maxZ - minZ) / roomY));
    }

    public boolean isInView(double blockX, double blockZ, int margin) {
        double x = pixelX(blockX);
        double y = pixelY(blockZ);
        return x >= -margin && x < width + margin && y >= -margin && y < height + margin;
    }

    /** The smallest round number of blocks (1, 2, 5, 10, 20, ...) that takes up at least this many pixels, for a scale bar. */
    public int roundBlocks(int pixels) {
        long blocks = 1;
        for (int step = 0; blocks / blocksPerPixel < pixels && blocks < 1_000_000_000L; step++) {
            blocks = step % 3 == 1 ? blocks * 5 / 2 : blocks * 2;
        }
        return (int) blocks;
    }
}
