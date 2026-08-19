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
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Places runtime decorators only at authored tile sockets or routed cells. */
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

        for (TilePlacement tile : floorPlan.tiles()) {
            addTileContent(entries, occupied, tile, nodes.get(tile.nodeId()), config, requiredKeys);
        }
        for (GraphEdge edge : graph.edges()) {
            if (edge.type() != EdgeType.LOCKED) continue;
            Route route = routes.stream().filter(candidate -> candidate.edge().equals(edge)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("missing route for locked edge " + edge));
            DoorPlacement door = freeDoor(route, floorPlan, config, occupied);
            addRequired(entries, occupied, new DecorationEntry(
                    DecorationType.LOCKED_DOOR, door.x(), door.y(), door.z(),
                    ironDoor(door.facing(), "lower"),
                    CompoundData.of("key_id", edge.requiredKey(), "locked", "true")));
            addRequired(entries, occupied, new DecorationEntry(
                    DecorationType.LOCKED_DOOR, door.x(), door.y() + 1, door.z(),
                    ironDoor(door.facing(), "upper"),
                    CompoundData.of("key_id", edge.requiredKey(), "locked", "true")));
        }
        for (Route route : routes) {
            addTrap(entries, occupied, route, floorPlan, config);
        }
        return new DecorationPlan(entries);
    }

    private void addTileContent(List<DecorationEntry> entries, Set<String> occupied,
                                TilePlacement tile, GraphNode node, DungeonConfig config,
                                Set<String> requiredKeys) {
        switch (tile.role()) {
            case COMBAT -> {
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "skeleton");
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "zombie");
            }
            case MINIBOSS -> {
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "vindicator");
                addChest(entries, occupied, requiredSocket(tile, "loot", config, occupied), node, "miniboss");
            }
            case BOSS -> {
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "wither_skeleton");
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "blaze");
                addSpawner(entries, occupied, requiredSocket(tile, "spawn", config, occupied), node, "enderman");
                addChest(entries, occupied, requiredSocket(tile, "loot", config, occupied), node, "boss");
            }
            case TREASURE -> {
                addChest(entries, occupied, requiredSocket(tile, "loot", config, occupied), node, "treasure");
                addChest(entries, occupied, requiredSocket(tile, "loot", config, occupied), node, "treasure");
            }
            case PUZZLE -> addChest(entries, occupied,
                    requiredSocket(tile, "loot", config, occupied), node, "puzzle");
            case SECRET -> addChest(entries, occupied,
                    requiredSocket(tile, "loot", config, occupied), node, "secret");
            default -> {
            }
        }
        if (node.keyId() != null && requiredKeys.contains(node.keyId())) {
            TilePlacement.PlacedSocket socket = requiredSocket(tile, "key", config, occupied);
            addRequired(entries, occupied, new DecorationEntry(
                    DecorationType.KEY_ITEM, socket.x(), socket.y(), socket.z(),
                    BlockKinds.CHISELED_STONE_BRICKS,
                    CompoundData.of("key_id", node.keyId(), "display_name", "Dungeon Key")));
        }
        TilePlacement.PlacedSocket light = requiredSocket(tile, "light", config, occupied);
        addRequired(entries, occupied, new DecorationEntry(
                DecorationType.LIGHT, light.x(), light.y(), light.z(),
                BlockKinds.LANTERN, CompoundData.of("brightness", "15")));
    }

    private void addSpawner(List<DecorationEntry> entries, Set<String> occupied,
                            TilePlacement.PlacedSocket socket, GraphNode node, String entity) {
        addRequired(entries, occupied, new DecorationEntry(
                DecorationType.SPAWNER, socket.x(), socket.y(), socket.z(), BlockKinds.SPAWNER,
                CompoundData.of("entity", entity, "difficulty", Integer.toString(1 + node.depth() / 3))));
    }

    private void addChest(List<DecorationEntry> entries, Set<String> occupied,
                          TilePlacement.PlacedSocket socket, GraphNode node, String tier) {
        addRequired(entries, occupied, new DecorationEntry(
                DecorationType.LOOT_CHEST, socket.x(), socket.y(), socket.z(), BlockKinds.CHEST,
                CompoundData.of("loot_table", "dungeoneer/" + tier,
                        "depth", Integer.toString(node.depth()))));
    }

    private TilePlacement.PlacedSocket requiredSocket(TilePlacement tile, String tag, DungeonConfig config,
                                                      Set<String> occupied) {
        for (TilePlacement.PlacedSocket socket : tile.sockets(config.floorHeight())) {
            if (!socket.hasTag(tag)) continue;
            if (!occupied.contains(socket.x() + ":" + socket.y() + ":" + socket.z())) return socket;
        }
        throw new IllegalStateException("tile " + tile.tile().id() + " for node " + tile.nodeId()
                + " has no free authored socket tagged " + tag);
    }

    private void addTrap(List<DecorationEntry> entries, Set<String> occupied, Route route,
                         FloorPlan floorPlan, DungeonConfig config) {
        for (Corridor corridor : route.corridors()) {
            List<CorridorPoint> points = corridor.centerline();
            Predicate<CorridorPoint> usable = point -> !insideAnyTile(point, floorPlan)
                    && point != corridor.start() && point != corridor.end();
            List<CorridorPoint> candidates = points.stream().filter(usable).toList();
            if (candidates.isEmpty()) continue;
            CorridorPoint point = candidates.get(Math.floorMod(
                    hash(route.edge().from(), route.edge().to(), corridor.floor()), candidates.size()));
            int y = point.floor() * config.floorHeight() + 1;
            add(entries, occupied, new DecorationEntry(
                    DecorationType.TRAP, point.x(), y, point.z(),
                    BlockKinds.STONE_PRESSURE_PLATE,
                    CompoundData.of("trap_id", "spike_plate", "damage", "4")));
            int dx = 0;
            int dz = 0;
            int index = candidates.indexOf(point);
            if (index > 0) {
                CorridorPoint prev = candidates.get(index - 1);
                dx = Integer.signum(point.x() - prev.x());
                dz = Integer.signum(point.z() - prev.z());
            }
            int wx = point.x() - (dx == 0 && dz == 0 ? 0 : dx);
            int wz = point.z() - (dz == 0 && dx == 0 ? 1 : dz);
            if (wx == point.x() && wz == point.z()) wz = point.z() + 1;
            String facing = dx > 0 ? "west" : dx < 0 ? "east" : dz > 0 ? "north" : "south";
            add(entries, occupied, new DecorationEntry(
                    DecorationType.TRAP, wx, y, wz,
                    new BlockKind(BlockKinds.DISPENSER.base(), Map.of("facing", facing)),
                    CompoundData.of("trap_id", "arrow_dispenser", "damage", "4")));
            return;
        }
    }

    private DoorPlacement freeDoor(Route route, FloorPlan floorPlan, DungeonConfig config,
                                   Set<String> occupied) {
        Corridor corridor = route.corridors().get(0);
        List<CorridorPoint> line = corridor.centerline();
        for (int i = 0; i < line.size(); i++) {
            CorridorPoint point = line.get(i);
            int y = point.floor() * config.floorHeight() + 1;
            if (insideAnyTile(point, floorPlan) && point != corridor.start()) continue;
            if (occupied.contains(point.x() + ":" + y + ":" + point.z())) continue;
            CorridorPoint next = i + 1 < line.size() ? line.get(i + 1)
                    : i > 0 ? line.get(i - 1) : point;
            return new DoorPlacement(point.x(), y, point.z(), facing(point, next));
        }
        throw new IllegalStateException("no free routed cell for locked door " + route.edge());
    }

    private static String facing(CorridorPoint from, CorridorPoint toward) {
        int dx = Integer.signum(toward.x() - from.x());
        int dz = Integer.signum(toward.z() - from.z());
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0 ? "east" : "west";
        }
        return dz >= 0 ? "south" : "north";
    }

    private boolean insideAnyTile(CorridorPoint point, FloorPlan floorPlan) {
        return floorPlan.tiles().stream().anyMatch(tile -> tile.floor() == point.floor()
                && tile.rect().contains(point.x(), point.z()));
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

    private BlockKind ironDoor(String facing, String half) {
        return new BlockKind(BlockKinds.IRON_DOOR.base(),
                Map.of("facing", facing, "half", half, "hinge", "left", "open", "false", "powered", "false"));
    }

    private record DoorPlacement(int x, int y, int z, String facing) {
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
