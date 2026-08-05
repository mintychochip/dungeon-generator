package dev.dungeonlab.dungeoneer.core.spatial;

/** Axis-aligned rectangle on the floor grid (x = east/west, z = north/south). */
public record Rect(int x, int z, int width, int length) {

    public Rect {
        if (width <= 0 || length <= 0) {
            throw new IllegalArgumentException("rect dimensions must be positive");
        }
    }

    public boolean intersects(Rect other) {
        return x < other.x + other.width && other.x < x + width
                && z < other.z + other.length && other.z < z + length;
    }

    public boolean contains(int px, int pz) {
        return px >= x && px < x + width && pz >= z && pz < z + length;
    }

    public int area() {
        return width * length;
    }

    public Rect inflate(int by) {
        return new Rect(x - by, z - by, width + 2 * by, length + 2 * by);
    }

    public int centerX() {
        return x + width / 2;
    }

    public int centerZ() {
        return z + length / 2;
    }
}
