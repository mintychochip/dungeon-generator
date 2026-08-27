package dev.dungeonlab.dungeoneer.core.tile;

import java.util.Locale;

/** Horizontal direction for a tile connection port. */
public enum TileFacing {
    NORTH(0, -1),
    EAST(1, 0),
    SOUTH(0, 1),
    WEST(-1, 0);

    private final int dx;
    private final int dz;

    TileFacing(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public int dx() {
        return dx;
    }

    public int dz() {
        return dz;
    }

    public TileFacing opposite() {
        return switch (this) {
            case NORTH -> SOUTH;
            case EAST -> WEST;
            case SOUTH -> NORTH;
            case WEST -> EAST;
        };
    }

    public TileFacing rotate(TileRotation rotation) {
        return switch (rotation) {
            case NONE -> this;
            case CLOCKWISE_90 -> switch (this) {
                case NORTH -> EAST;
                case EAST -> SOUTH;
                case SOUTH -> WEST;
                case WEST -> NORTH;
            };
            case CLOCKWISE_180 -> opposite();
            case COUNTERCLOCKWISE_90 -> switch (this) {
                case NORTH -> WEST;
                case WEST -> SOUTH;
                case SOUTH -> EAST;
                case EAST -> NORTH;
            };
        };
    }

    public static TileFacing parse(String value, String path) {
        if (value == null) throw new IllegalArgumentException(path + " is required");
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + " has unsupported facing: " + value, exception);
        }
    }
}
