package dev.dungeonlab.dungeoneer.core.decoration;

import dev.dungeonlab.dungeoneer.core.graph.EdgeType;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.CompoundData;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.Corridor;
import dev.dungeonlab.dungeoneer.core.route.CorridorPoint;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.RoomVolume;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Adds deterministic mobs, loot, traps, locks, keys, and lighting to a layout. */
public final class DecorationPlanner {

    private final long seed;

    public DecorationPlanner(long seed) {
        this.seed = seed;
    }

    public DecorationPlan plan(ProgressionGraph graph, FloorPlan floorPlan,
                               List<Route> routes, DungeonConfig config) {
        List<DecorationEntry> entries = new ArrayList<>();
        Set<String> occupied = new HashSet<>();
        Set<String> requiredKeys = graph.edges().stream()
                .filter(edge -> edge.type() == EdgeType.LOCKED)
                .map(GraphEdge::requiredKey)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        Map<Integer, GraphNode> nodes = graph.nodes().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(GraphNode::id, node -> node));

        for (RoomVolume room : floorPlan.rooms()) {
            addRoomContent(entries, occupied, room, nodes.get(room.nodeId()), config, requiredKeys);
        }
        for (GraphEdge edge : graph.edges()) {
            if (edge.type() != EdgeType.LOCKED) continue;
            Route route = routes.stream().filter(candidate -> candidate.edge().equals(edge)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("missing route for locked edge " + edge));
            CorridorPoint point = freeDoorPoint(route, floorPlan, config, occupied);
            addRequired(entries, occupied, new DecorationEntry(
                    DecorationType.LOCKED_DOOR, point.x(), point.floor() * config.floorHeight() + 1,
                    point.z(), ironDoor(), CompoundData.of("key_id", edge.requiredKey(), "locked", "true")));
        }
        for (Route route : routes) {
            addTrap(entries, occupied, route, floorPlan, config);
        }
        return new DecorationPlan(entries);
    }

    private void addRoomContent(List<DecorationEntry> entries, Set<String> occupied,
                                RoomVolume room, GraphNode node, DungeonConfig config,
                                Set<String> requiredKeys) {
        Rect rect = room.rect();
        int baseY = room.baseY(config.floorHeight());
        switch (room.role()) {
            case COMBAT -> {
                addSpawner(entries, occupied, room, node, config, 1, 1, "skeleton");
                addSpawner(entries, occupied, room, node, config, rect.width() - 2, rect.length() - 2, "zombie");
            }
            case MINIBOSS -> {
                addSpawner(entries, occupied, room, node, config, rect.width() / 2, rect.length() / 2, "vindicator");
                addChest(entries, occupied, room, node, config, 2, 2, "miniboss");
            }
            case BOSS -> {
                addSpawner(entries, occupied, room, node, config, 2, 2, "wither_skeleton");
                addSpawner(entries, occupied, room, node, config, rect.width() - 3, 2, "blaze");
                addSpawner(entries, occupied, room, node, config, rect.width() / 2, rect.length() - 3, "enderman");
                addChest(entries, occupied, room, node, config, rect.width() / 2, rect.length() / 2, "boss");
            }
            case TREASURE -> {
                addChest(entries, occupied, room, node, config, 2, 2, "treasure");
                addChest(entries, occupied, room, node, config, rect.width() - 3, rect.length() - 3, "treasure");
            }
            case PUZZLE -> addChest(entries, occupied, room, node, config,
                    rect.width() / 2, rect.length() / 2, "puzzle");
            default -> {
                if (room.role() == Role.SECRET) {
                    addChest(entries, occupied, room, node, config,
                            rect.width() / 2, rect.length() / 2, "secret");
                }
            }
        }
        if (node.keyId() != null && requiredKeys.contains(node.keyId())) {
            int[] point = freeInteriorPoint(room, occupied, config);
            addRequired(entries, occupied, new DecorationEntry(
                    DecorationType.KEY_ITEM, point[0], baseY + 1, point[1],
                    BlockKinds.CHISELED_STONE_BRICKS,
                    CompoundData.of("key_id", node.keyId(), "display_name", "Dungeon Key")));
        }
        if (room.role() == Role.ENTRANCE || room.role() == Role.HUB || room.role() == Role.CHECKPOINT) {
            add(entries, occupied, new DecorationEntry(
                    DecorationType.LIGHT, room.rect().centerX(), baseY + 4, room.rect().centerZ(),
                    BlockKinds.LANTERN, CompoundData.of("brightness", "15")));
        }
    }

    private void addSpawner(List<DecorationEntry> entries, Set<String> occupied, RoomVolume room,
                            GraphNode node, DungeonConfig config, int dx, int dz, String entity) {
        int[] point = interiorPoint(room, dx, dz);
        add(entries, occupied, new DecorationEntry(
                DecorationType.SPAWNER, point[0], room.baseY(config.floorHeight()) + 1, point[1], BlockKinds.SPAWNER,
                CompoundData.of("entity", entity, "difficulty", Integer.toString(1 + node.depth() / 3))));
    }

    private void addChest(List<DecorationEntry> entries, Set<String> occupied, RoomVolume room,
                          GraphNode node, DungeonConfig config, int dx, int dz, String tier) {
        int[] point = interiorPoint(room, dx, dz);
        add(entries, occupied, new DecorationEntry(
                DecorationType.LOOT_CHEST, point[0], room.baseY(config.floorHeight()) + 1, point[1], BlockKinds.CHEST,
                CompoundData.of("loot_table", "dungeoneer/" + tier, "depth", Integer.toString(node.depth()))));
    }

    private void addTrap(List<DecorationEntry> entries, Set<String> occupied, Route route,
                         FloorPlan floorPlan, DungeonConfig config) {
        for (Corridor corridor : route.corridors()) {
            List<CorridorPoint> points = corridor.centerline();
            Predicate<CorridorPoint> usable = point -> !insideAnyRoom(point, floorPlan)
                    && point != corridor.start() && point != corridor.end();
            List<CorridorPoint> candidates = points.stream().filter(usable).toList();
            if (candidates.isEmpty()) continue;
            CorridorPoint point = candidates.get(Math.floorMod(
                    hash(route.edge().from(), route.edge().to(), corridor.floor()), candidates.size()));
            add(entries, occupied, new DecorationEntry(
                    DecorationType.TRAP, point.x(), point.floor() * config.floorHeight() + 1, point.z(),
                    BlockKinds.STONE_PRESSURE_PLATE,
                    CompoundData.of("trap_id", "spike_plate", "damage", "4")));
            return;
        }
    }

    private CorridorPoint freeDoorPoint(Route route, FloorPlan floorPlan, DungeonConfig config,
                                        Set<String> occupied) {
        Corridor corridor = route.corridors().get(0);
        for (CorridorPoint point : corridor.centerline()) {
            int y = point.floor() * config.floorHeight() + 1;
            if (insideAnyRoom(point, floorPlan) && point != corridor.start()) continue;
            if (!occupied.contains(point.x() + ":" + y + ":" + point.z())) return point;
        }
        throw new IllegalStateException("no free routed cell for locked door " + route.edge());
    }

    private boolean insideAnyRoom(CorridorPoint point, FloorPlan floorPlan) {
        return floorPlan.rooms().stream().anyMatch(room -> room.floor() == point.floor()
                && room.rect().contains(point.x(), point.z()));
    }

    private int[] interiorPoint(RoomVolume room, int dx, int dz) {
        Rect rect = room.rect();
        int x = rect.x() + Math.max(1, Math.min(rect.width() - 2, dx));
        int z = rect.z() + Math.max(1, Math.min(rect.length() - 2, dz));
        return new int[]{x, z};
    }

    private int[] freeInteriorPoint(RoomVolume room, Set<String> occupied, DungeonConfig config) {
        Rect rect = room.rect();
        int y = room.baseY(config.floorHeight()) + 1;
        int preferredX = rect.width() / 2 + 1;
        int preferredZ = rect.length() / 2 + 1;
        int interiorWidth = rect.width() - 2;
        int interiorLength = rect.length() - 2;
        for (int offset = 0; offset < interiorWidth * interiorLength; offset++) {
            int dx = 1 + Math.floorMod(preferredX - 1 + offset, interiorWidth);
            int dz = 1 + Math.floorMod(preferredZ - 1 + offset / interiorWidth, interiorLength);
            int x = rect.x() + dx;
            int z = rect.z() + dz;
            if (!occupied.contains(x + ":" + y + ":" + z)) return new int[]{x, z};
        }
        throw new IllegalStateException("no free interior cell for key in room " + room.nodeId());
    }

    private void add(List<DecorationEntry> entries, Set<String> occupied, DecorationEntry entry) {
        if (occupied.add(key(entry))) entries.add(entry);
    }

    private void addRequired(List<DecorationEntry> entries, Set<String> occupied, DecorationEntry entry) {
        if (!occupied.add(key(entry))) {
            throw new IllegalStateException("required decoration collision at "
                    + entry.x() + "," + entry.y() + "," + entry.z());
        }
        entries.add(entry);
    }

    private String key(DecorationEntry entry) {
        return entry.x() + ":" + entry.y() + ":" + entry.z();
    }

    private BlockKind ironDoor() {
        return new BlockKind(BlockKinds.IRON_DOOR.base(),
                Map.of("facing", "north", "half", "lower", "hinge", "left", "open", "false", "powered", "false"));
    }

    private int hash(int from, int to, int floor) {
        long value = seed ^ ((long) from * 0x9E3779B97F4A7C15L)
                ^ ((long) to * 0xC2B2AE3D27D4EB4FL) ^ ((long) floor * 0x165667B19E3779F9L);
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        return (int) value;
    }
}
