package org.betterLostItems.salts_animal_farm.entity.ai;

/** Square rings from the inside out, checking level ground before climbing or descending. */
public final class PerimeterCursor {
    private final int radiusLimit;
    private final int vertical;
    private final int oldX, oldY, oldZ;
    private int radius = 1;
    private int x = -1;
    private int y;
    private int z = -1;

    public PerimeterCursor(int radiusLimit, int vertical) {
        this(radiusLimit, vertical, 0, 2 * vertical + 1, 0);
    }

    /** The previous, exhausted search center is relative to the new origin. */
    public PerimeterCursor(int radiusLimit, int vertical, int oldX, int oldY, int oldZ) {
        this.radiusLimit = radiusLimit;
        this.vertical = vertical;
        this.oldX = oldX;
        this.oldY = oldY;
        this.oldZ = oldZ;
        if (oldY == 0) {
            int sharedRadius = radiusLimit - Math.max(Math.abs(oldX), Math.abs(oldZ));
            radius = Math.max(1, sharedRadius + 1);
            x = z = -radius;
        }
        skipOverlap();
    }

    public boolean hasNext() { return radius <= radiusLimit; }
    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }

    public void advance() {
        x += Math.abs(z) == radius ? 1 : radius * 2;
        if (x > radius) nextRow();
        skipOverlap();
    }

    private void nextRow() {
        if (++z > radius) {
            y = y > 0 ? -y : 1 - y;
            if (y > vertical) {
                y = 0;
                radius++;
            }
            z = -radius;
        }
        x = -radius;
    }

    private void skipOverlap() {
        // Jump over a whole shared run instead of spending a scheduler slot per old block.
        while (hasNext() && Math.abs(y - oldY) <= vertical
                && Math.abs(z - oldZ) <= radiusLimit && Math.abs(x - oldX) <= radiusLimit) {
            if (Math.abs(z) == radius) x = oldX + radiusLimit + 1;
            else x += radius * 2;
            if (x > radius) nextRow();
        }
    }
}
