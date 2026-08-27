package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.tile.TileDefinition;
import dev.dungeonlab.dungeoneer.core.tile.TileFacing;
import dev.dungeonlab.dungeoneer.core.tile.TilePort;
import dev.dungeonlab.dungeoneer.core.tile.TileRotation;
import dev.dungeonlab.dungeoneer.core.tile.TileSocket;

import java.util.List;
import java.util.Objects;

/** A solved world-space placement of one authored tile for a node and archetype. */
public record TilePlacement(
        int nodeId,
        Role role,
        Archetype archetype,
        TileDefinition tile,
        Rect rect,
        int floor,
        TileRotation rotation) {

    public TilePlacement {
        if (nodeId < 0) throw new IllegalArgumentException("tile placement node id must be non-negative");
        Objects.requireNonNull(role, "tile placement role");
        Objects.requireNonNull(archetype, "tile placement archetype");
        Objects.requireNonNull(tile, "tile placement tile");
        Objects.requireNonNull(rect, "tile placement rect");
        Objects.requireNonNull(rotation, "tile placement rotation");
        if (floor < 0) throw new IllegalArgumentException("tile placement floor must be non-negative");
        if (!tile.supports(role)) {
            throw new IllegalArgumentException("tile " + tile.id() + " does not support role " + role);
        }
        if (!tile.allows(rotation)) {
            throw new IllegalArgumentException("tile " + tile.id() + " does not allow rotation " + rotation.id());
        }
        if (!tile.supportsArchetype(archetype)) {
            throw new IllegalArgumentException(
                    "tile " + tile.id() + " does not support archetype " + archetype);
        }
        if (rect.width() != rotation.width(tile.width(), tile.length())
                || rect.length() != rotation.length(tile.width(), tile.length())) {
            throw new IllegalArgumentException("tile placement rect does not match rotated tile dimensions: " + tile.id());
        }
    }

    public int baseY(int floorHeight) {
        if (floorHeight < 1) throw new IllegalArgumentException("floor height must be positive");
        return Math.multiplyExact(floor, floorHeight);
    }

    public List<PlacedPort> ports(int floorHeight) {
        int baseY = baseY(floorHeight);
        return tile.ports().stream()
                .map(port -> {
                    TilePort.Position local = port.transform(rotation, tile.width(), tile.length());
                    return new PlacedPort(nodeId, tile.id(), local.id(),
                            rect.x() + local.x(), baseY + local.y(), rect.z() + local.z(),
                            local.facing(), local.width());
                })
                .toList();
    }

    public List<PlacedSocket> sockets(int floorHeight) {
        int baseY = baseY(floorHeight);
        return tile.sockets().stream()
                .map(socket -> {
                    TileSocket.Position local = socket.transform(rotation, tile.width(), tile.length());
                    return new PlacedSocket(nodeId, tile.id(), local.id(),
                            rect.x() + local.x(), baseY + local.y(), rect.z() + local.z(), local.tags());
                })
                .toList();
    }

    public PlacedPort port(String id, int floorHeight) {
        return ports(floorHeight).stream()
                .filter(port -> port.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown tile port " + tile.id() + "/" + id));
    }

    public record PlacedPort(
            int nodeId,
            String tileId,
            String id,
            int x,
            int y,
            int z,
            TileFacing facing,
            int width) {
    }

    public record PlacedSocket(
            int nodeId,
            String tileId,
            String id,
            int x,
            int y,
            int z,
            java.util.Set<String> tags) {
        public PlacedSocket {
            tags = java.util.Set.copyOf(tags);
        }

        public boolean hasTag(String tag) {
            return tags.contains(tag);
        }
    }
}
