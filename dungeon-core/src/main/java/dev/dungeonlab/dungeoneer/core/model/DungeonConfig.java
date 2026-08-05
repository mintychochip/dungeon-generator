package dev.dungeonlab.dungeoneer.core.model;

/**
 * Immutable, validated generation configuration. Use {@link #defaults()} and
 * the {@code with*} mutators; call {@link #validate()} before generating.
 *
 * <p>Caps: width/length in [64, 512], floors in [1, 4], floor height in
 * [16, 64], and total volume (width*length*floors*floorHeight) at most
 * {@link #MAX_CELLS} (16M) so chunked blueprint storage stays bounded.
 */
public record DungeonConfig(
        long seed,
        int width,
        int length,
        int floors,
        int floorHeight,
        StyleMix styleMix) {

    public static final int MIN_SIDE = 64;
    public static final int MAX_SIDE = 512;
    public static final int MIN_FLOORS = 1;
    public static final int MAX_FLOORS = 4;
    public static final int MIN_FLOOR_HEIGHT = 16;
    public static final int MAX_FLOOR_HEIGHT = 64;
    public static final long MAX_CELLS = 16_777_216L;

    public static DungeonConfig defaults() {
        return new DungeonConfig(0L, 256, 256, 1, 48, StyleMix.DEFAULT);
    }

    public DungeonConfig withSeed(long newSeed) {
        return new DungeonConfig(newSeed, width, length, floors, floorHeight, styleMix);
    }

    public DungeonConfig withWidth(int newWidth) {
        return new DungeonConfig(seed, newWidth, length, floors, floorHeight, styleMix);
    }

    public DungeonConfig withLength(int newLength) {
        return new DungeonConfig(seed, width, newLength, floors, floorHeight, styleMix);
    }

    public DungeonConfig withFloors(int newFloors) {
        return new DungeonConfig(seed, width, length, newFloors, floorHeight, styleMix);
    }

    public DungeonConfig withFloorHeight(int newFloorHeight) {
        return new DungeonConfig(seed, width, length, floors, newFloorHeight, styleMix);
    }

    public DungeonConfig withStyleMix(StyleMix newStyleMix) {
        return new DungeonConfig(seed, width, length, floors, floorHeight, newStyleMix);
    }

    public long totalHeight() {
        return (long) floors * floorHeight;
    }

    public long volume() {
        return (long) width * length * floors * floorHeight;
    }

    public DungeonConfig validate() {
        checkSide(width, "width");
        checkSide(length, "length");
        if (floors < MIN_FLOORS || floors > MAX_FLOORS) {
            throw new IllegalArgumentException("floors must be in [" + MIN_FLOORS + ", " + MAX_FLOORS + "]: " + floors);
        }
        if (floorHeight < MIN_FLOOR_HEIGHT || floorHeight > MAX_FLOOR_HEIGHT) {
            throw new IllegalArgumentException(
                    "floorHeight must be in [" + MIN_FLOOR_HEIGHT + ", " + MAX_FLOOR_HEIGHT + "]: " + floorHeight);
        }
        if (volume() > MAX_CELLS) {
            throw new IllegalArgumentException(
                    "dungeon volume " + volume() + " exceeds max " + MAX_CELLS
                            + " cells; reduce width/length/floors/height");
        }
        styleMix.validate();
        return this;
    }

    private static void checkSide(int value, String name) {
        if (value < MIN_SIDE || value > MAX_SIDE) {
            throw new IllegalArgumentException(
                    name + " must be in [" + MIN_SIDE + ", " + MAX_SIDE + "]: " + value);
        }
    }
}
