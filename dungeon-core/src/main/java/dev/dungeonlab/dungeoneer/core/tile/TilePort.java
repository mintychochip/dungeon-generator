package dev.dungeonlab.dungeoneer.core.tile;

import java.util.Objects;

/** A named connection point on the boundary of an authored tile. */
public record TilePort(String id, int x, int y, int z, TileFacing facing, int width) {

    public TilePort {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("tile port id is required");
        Objects.requireNonNull(facing, "tile port facing");
        if (width < 1 || width % 2 == 0) {
            throw new IllegalArgumentException("tile port width must be a positive odd number: " + width);
        }
    }

    public Position transform(TileRotation rotation, int tileWidth, int tileLength) {
        TileRotation.Coordinate coordinate = rotation.transform(x, y, z, tileWidth, tileLength);
        return new Position(id, coordinate.x(), coordinate.y(), coordinate.z(), facing.rotate(rotation), width);
    }

    public record Position(String id, int x, int y, int z, TileFacing facing, int width) {
    }
}
