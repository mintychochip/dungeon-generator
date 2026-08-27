package dev.dungeonlab.dungeoneer.core.tile;

import java.util.Locale;

/** Rotation applied by Minecraft's structure placement API around the tile origin. */
public enum TileRotation {
    NONE("none"),
    CLOCKWISE_90("clockwise_90"),
    CLOCKWISE_180("clockwise_180"),
    COUNTERCLOCKWISE_90("counterclockwise_90");

    private final String id;

    TileRotation(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static TileRotation parse(String value, String path) {
        if (value == null) throw new IllegalArgumentException(path + " is required");
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        for (TileRotation rotation : values()) {
            if (rotation.id.equals(normalized)) return rotation;
        }
        throw new IllegalArgumentException(path + " has unsupported rotation: " + value);
    }

    public int width(int tileWidth, int tileLength) {
        return this == CLOCKWISE_90 || this == COUNTERCLOCKWISE_90 ? tileLength : tileWidth;
    }

    public int length(int tileWidth, int tileLength) {
        return this == CLOCKWISE_90 || this == COUNTERCLOCKWISE_90 ? tileWidth : tileLength;
    }

    /** Transforms a local block coordinate using the same origin convention as Structure.place. */
    public Coordinate transform(int x, int y, int z, int tileWidth, int tileLength) {
        return switch (this) {
            case NONE -> new Coordinate(x, y, z);
            case CLOCKWISE_90 -> new Coordinate(tileLength - 1 - z, y, x);
            case CLOCKWISE_180 -> new Coordinate(tileWidth - 1 - x, y, tileLength - 1 - z);
            case COUNTERCLOCKWISE_90 -> new Coordinate(z, y, tileWidth - 1 - x);
        };
    }

    public record Coordinate(int x, int y, int z) {
    }
}
