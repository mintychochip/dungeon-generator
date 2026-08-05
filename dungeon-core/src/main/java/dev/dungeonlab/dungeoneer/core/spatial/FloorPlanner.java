package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Places every graph node as an axis-aligned {@link RoomVolume} inside the
 * dungeon footprint. Strategy: reserve vertical shaft columns first (one per
 * floor transition), then place rooms largest-first per floor at jittered
 * random positions, rejecting anything that collides with rooms already on
 * that floor (including a corridor {@link #MARGIN}) or with shafts. Sizes
 * shrink adaptively until everything fits; a final scanline sweep at minimum
 * size guarantees placement. Deterministic for a given {@link Random}.
 */
public final class FloorPlanner {

    /** Free blocks required around every room so corridors can route. */
    public static final int MARGIN = 3;
    public static final int MIN_ROOM_SIDE = 5;
    public static final int MIN_INTERIOR_HEIGHT = 5;
    private static final int MAX_ROOM_SIDE = 40;
    private static final int SHAFT_SIDE = 8;
    private static final int SHAFT_GAP = 2;
    private static final int MAX_POSITION_ATTEMPTS = 300;
    private static final int MAX_SHRINK_ROUNDS = 5;
    private static final double SHRINK_FACTOR = 0.82;

    private final Random random;
    private final DungeonConfig config;

    public FloorPlanner(Random random, DungeonConfig config) {
        this.random = random;
        this.config = config;
    }

    public FloorPlan plan(ProgressionGraph graph, Map<Integer, Archetype> archetypes) {
        List<Rect> shafts = placeShafts();
        List<RoomVolume> rooms = new ArrayList<>();

        List<GraphNode> ordered = new ArrayList<>(graph.nodes());
        Comparator<GraphNode> byAreaDesc = Comparator.comparingDouble(
                (GraphNode n) -> archetypes.get(n.id()).areaFactor()).reversed();
        ordered.sort(Comparator.comparingInt(GraphNode::floor)
                .thenComparing(byAreaDesc)
                .thenComparingInt(GraphNode::id));

        for (GraphNode node : ordered) {
            Archetype archetype = archetypes.get(node.id());
            int roomsOnFloor = (int) rooms.stream().filter(r -> r.floor() == node.floor()).count() + 1;
            Rect rect = placeRoom(node.floor(), archetype, roomsOnFloor, rooms, shafts);
            int interior = interiorHeight(archetype, node.depth());
            rooms.add(new RoomVolume(node.id(), node.role(), archetype, rect, node.floor(), interior));
        }
        return new FloorPlan(rooms, shafts);
    }

    private List<Rect> placeShafts() {
        List<Rect> shafts = new ArrayList<>();
        for (int transition = 0; transition < config.floors() - 1; transition++) {
            shafts.add(findShaftPosition(shafts));
        }
        return shafts;
    }

    private Rect findShaftPosition(List<Rect> existing) {
        for (int attempt = 0; attempt < 400; attempt++) {
            Rect candidate = new Rect(
                    random.nextInt(Math.max(1, config.width() - SHAFT_SIDE + 1)),
                    random.nextInt(Math.max(1, config.length() - SHAFT_SIDE + 1)),
                    SHAFT_SIDE, SHAFT_SIDE);
            if (isShaftClear(candidate, existing)) {
                return candidate;
            }
        }
        // Deterministic fallback: first free scanline position.
        for (int z = 0; z + SHAFT_SIDE <= config.length(); z++) {
            for (int x = 0; x + SHAFT_SIDE <= config.width(); x++) {
                Rect candidate = new Rect(x, z, SHAFT_SIDE, SHAFT_SIDE);
                if (isShaftClear(candidate, existing)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("no space left for a vertical shaft column");
    }

    private boolean isShaftClear(Rect candidate, List<Rect> existing) {
        return existing.stream().noneMatch(
                other -> candidate.inflate(SHAFT_GAP).intersects(other.inflate(SHAFT_GAP)));
    }

    private Rect placeRoom(int floor, Archetype archetype, int roomsOnFloor,
                           List<RoomVolume> placed, List<Rect> shafts) {
        double side = targetSide(roomsOnFloor, archetype);
        int width = clampSide((int) Math.round(side * jitter()));
        int length = clampSide((int) Math.round(side * jitter()));

        for (int round = 0; round <= MAX_SHRINK_ROUNDS; round++) {
            for (int attempt = 0; attempt < MAX_POSITION_ATTEMPTS; attempt++) {
                if (width > config.width() || length > config.length()) break;
                Rect candidate = new Rect(
                        random.nextInt(config.width() - width + 1),
                        random.nextInt(config.length() - length + 1),
                        width, length);
                if (isClear(floor, candidate, placed, shafts)) {
                    return candidate;
                }
            }
            width = Math.max(MIN_ROOM_SIDE, (int) (width * SHRINK_FACTOR));
            length = Math.max(MIN_ROOM_SIDE, (int) (length * SHRINK_FACTOR));
        }
        // Last resort: exhaustive scanline at minimum size.
        for (int z = 0; z + MIN_ROOM_SIDE <= config.length(); z++) {
            for (int x = 0; x + MIN_ROOM_SIDE <= config.width(); x++) {
                Rect candidate = new Rect(x, z, MIN_ROOM_SIDE, MIN_ROOM_SIDE);
                if (isClear(floor, candidate, placed, shafts)) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("failed to place a room on floor " + floor);
    }

    private double jitter() {
        return 0.8 + random.nextDouble() * 0.5; // 0.8 .. 1.3
    }

    private int clampSide(int side) {
        return Math.max(MIN_ROOM_SIDE, Math.min(MAX_ROOM_SIDE, side));
    }

    private boolean isClear(int floor, Rect candidate, List<RoomVolume> placed, List<Rect> shafts) {
        Rect padded = candidate.inflate(MARGIN);
        for (RoomVolume room : placed) {
            if (room.floor() == floor && padded.intersects(room.rect().inflate(MARGIN))) {
                return false;
            }
        }
        for (Rect shaft : shafts) {
            if (candidate.inflate(SHAFT_GAP).intersects(shaft)) {
                return false;
            }
        }
        return true;
    }

    private double targetSide(int roomsOnFloor, Archetype archetype) {
        double base = Math.sqrt((double) config.width() * config.length() / Math.max(4, roomsOnFloor)) * 0.75;
        return base * Math.sqrt(archetype.areaFactor());
    }

    private int interiorHeight(Archetype archetype, int depth) {
        int base = 7;
        int interior = (int) Math.round(base * archetype.heightFactor() * (1 + depth * 0.04));
        return Math.max(MIN_INTERIOR_HEIGHT, Math.min(interior, config.floorHeight() - 2));
    }
}
