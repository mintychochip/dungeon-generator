package dev.dungeonlab.dungeoneer.core.tile;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Pure metadata for one authored structure tile; the NBT remains a resource path. */
public record TileDefinition(
        String id,
        String structure,
        int width,
        int height,
        int length,
        Set<Role> roles,
        Set<Archetype> archetypes,
        int clearance,
        Set<TileRotation> rotations,
        List<TilePort> ports,
        List<TileSocket> sockets) {

    public TileDefinition {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("tile id is required");
        if (structure == null || structure.isBlank()) {
            throw new IllegalArgumentException("tile structure resource is required: " + id);
        }
        if (width < 1 || height < 1 || length < 1) {
            throw new IllegalArgumentException("tile dimensions must be positive: " + id);
        }
        if (clearance < 0) throw new IllegalArgumentException("tile clearance must be >= 0: " + id);
        roles = Set.copyOf(roles);
        archetypes = Set.copyOf(archetypes);
        rotations = Set.copyOf(rotations);
        ports = List.copyOf(ports);
        sockets = List.copyOf(sockets);
        if (roles.isEmpty()) throw new IllegalArgumentException("tile roles are required: " + id);
        if (archetypes.isEmpty()) throw new IllegalArgumentException("tile archetypes are required: " + id);
        if (rotations.isEmpty()) throw new IllegalArgumentException("tile rotations are required: " + id);
        uniquePorts(ports, id);
        uniqueSockets(sockets, id);
        for (TilePort port : ports) validatePort(port, id, width, height, length);
        for (TileSocket socket : sockets) validateSocket(socket, id, width, height, length);
    }

    public boolean supports(Role role) {
        return roles.contains(role);
    }

    public boolean supportsArchetype(Archetype archetype) {
        return archetypes.contains(archetype);
    }

    public boolean allows(TileRotation rotation) {
        return rotations.contains(rotation);
    }

    private static void validatePort(TilePort port, String id, int width, int height, int length) {
        if (port.x() < 0 || port.x() >= width || port.y() < 0 || port.y() >= height
                || port.z() < 0 || port.z() >= length) {
            throw new IllegalArgumentException("tile port outside tile bounds: " + id + "/" + port.id());
        }
        int half = port.width() / 2;
        boolean onBoundary = switch (port.facing()) {
            case NORTH -> port.z() == 0 && port.x() - half >= 0 && port.x() + half < width;
            case EAST -> port.x() == width - 1 && port.z() - half >= 0 && port.z() + half < length;
            case SOUTH -> port.z() == length - 1 && port.x() - half >= 0 && port.x() + half < width;
            case WEST -> port.x() == 0 && port.z() - half >= 0 && port.z() + half < length;
        };
        if (!onBoundary) {
            throw new IllegalArgumentException("tile port must fit its declared boundary: " + id + "/" + port.id());
        }
    }

    private static void validateSocket(TileSocket socket, String id, int width, int height, int length) {
        if (socket.x() < 0 || socket.x() >= width || socket.y() < 0 || socket.y() >= height
                || socket.z() < 0 || socket.z() >= length) {
            throw new IllegalArgumentException("tile socket outside tile bounds: " + id + "/" + socket.id());
        }
    }


    private static void uniquePorts(List<TilePort> ports, String id) {
        Set<String> ids = new HashSet<>();
        for (TilePort port : ports) {
            if (!ids.add(Objects.requireNonNull(port).id())) {
                throw new IllegalArgumentException("duplicate tile port: " + id + "/" + port.id());
            }
        }
    }

    private static void uniqueSockets(List<TileSocket> sockets, String id) {
        Set<String> ids = new HashSet<>();
        for (TileSocket socket : sockets) {
            if (!ids.add(Objects.requireNonNull(socket).id())) {
                throw new IllegalArgumentException("duplicate tile socket: " + id + "/" + socket.id());
            }
        }
    }
}
