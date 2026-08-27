package dev.dungeonlab.dungeoneer.core.tile;

import java.util.Set;

/** An authored local anchor where runtime decorators may be placed. */
public record TileSocket(String id, int x, int y, int z, Set<String> tags) {

    public TileSocket {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("tile socket id is required");
        tags = Set.copyOf(tags);
        if (tags.isEmpty()) throw new IllegalArgumentException("tile socket tags are required: " + id);
    }

    public boolean hasTag(String tag) {
        return tags.contains(tag);
    }

    public Position transform(TileRotation rotation, int tileWidth, int tileLength) {
        TileRotation.Coordinate coordinate = rotation.transform(x, y, z, tileWidth, tileLength);
        return new Position(id, coordinate.x(), coordinate.y(), coordinate.z(), tags);
    }

    public record Position(String id, int x, int y, int z, Set<String> tags) {
        public Position {
            tags = Set.copyOf(tags);
        }

        public boolean hasTag(String tag) {
            return tags.contains(tag);
        }
    }
}
