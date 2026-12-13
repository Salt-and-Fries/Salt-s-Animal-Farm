package org.betterLostItems.salts_animal_farm.entity.ai;

/** Matches betweenClosed's x/y/z order after filtering out every ring's interior. */
public final class PerimeterCursor {
    private final int radiusLimit;
    private final int vertical;
    private int radius = 1;
    private int x = -1;
    private int y;
    private int z = -1;

    public PerimeterCursor(int radiusLimit, int vertical) {
        this.radiusLimit = radiusLimit;
        this.vertical = vertical;
        this.y = -vertical;
    }

    public boolean hasNext() { return radius <= radiusLimit; }
    public int x() { return x; }
    public int y() { return y; }
    public int z() { return z; }

    public void advance() {
        x += Math.abs(z) == radius ? 1 : radius * 2;
        if (x <= radius) return;
        x = -radius;
        if (++y <= vertical) return;
        y = -vertical;
        if (++z <= radius) return;
        radius++;
        x = z = -radius;
    }
}
