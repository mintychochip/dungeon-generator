package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class FloorPlannerTest {

    private static FloorPlan plan(long seed, int budget, int floors, int side) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(floors).withWidth(side).withLength(side);
        Random random = new Random(seed);
        ProgressionGraph graph = new ProgressionGraphGenerator(random, budget, floors).generate();
        Map<Integer, Archetype> archetypes =
                new ArchetypeAssigner(new Random(seed ^ 0xABCD), StyleMix.DEFAULT).assign(graph);
        return new FloorPlanner(new Random(seed ^ 0x5EED), config).plan(graph, archetypes);
    }

    @Test
    void placesEveryNodeInsideFootprintAcrossSeedsAndFloors() {
        for (long seed = 0; seed < 30; seed++) {
            for (int floors = 1; floors <= 4; floors++) {
                ProgressionGraph graph = new ProgressionGraphGenerator(
                        new Random(seed), 12, floors).generate();
                FloorPlan plan = plan(seed, 12, floors, 256);
                assertEquals(graph.nodes().size(), plan.rooms().size(),
                        "seed=" + seed + " floors=" + floors);
                for (RoomVolume room : plan.rooms()) {
                    assertTrue(room.rect().x() >= 0 && room.rect().z() >= 0,
                            "negative origin seed=" + seed);
                    assertTrue(room.rect().x() + room.rect().width() <= 256,
                            "seed=" + seed + " room exceeds width");
                    assertTrue(room.rect().z() + room.rect().length() <= 256,
                            "seed=" + seed + " room exceeds length");
                    assertTrue(room.rect().width() >= FloorPlanner.MIN_ROOM_SIDE, "too narrow");
                    assertTrue(room.rect().length() >= FloorPlanner.MIN_ROOM_SIDE, "too short");
                    assertTrue(room.floor() < floors);
                }
            }
        }
    }

    @Test
    void roomsNeverOverlapIncludingMargin() {
        for (long seed = 0; seed < 30; seed++) {
            FloorPlan plan = plan(seed, 14, 1, 192);
            List<RoomVolume> rooms = plan.rooms();
            for (int i = 0; i < rooms.size(); i++) {
                for (int j = i + 1; j < rooms.size(); j++) {
                    Rect a = rooms.get(i).rect().inflate(FloorPlanner.MARGIN);
                    Rect b = rooms.get(j).rect().inflate(FloorPlanner.MARGIN);
                    assertFalse(a.intersects(b),
                            "seed=" + seed + " rooms " + i + " and " + j + " collide: " + a + " vs " + b);
                }
            }
        }
    }

    @Test
    void roomsNeverOverlapAcrossFloorsEither() {
        // Rooms on different floors may overlap in x/z (that is the point of
        // stacking), but must not share the same floor with overlap — check
        // per-floor pairwise including margin.
        for (long seed = 0; seed < 20; seed++) {
            FloorPlan plan = plan(seed, 16, 3, 256);
            List<RoomVolume> rooms = plan.rooms();
            for (int i = 0; i < rooms.size(); i++) {
                for (int j = i + 1; j < rooms.size(); j++) {
                    if (rooms.get(i).floor() != rooms.get(j).floor()) continue;
                    Rect a = rooms.get(i).rect().inflate(FloorPlanner.MARGIN);
                    Rect b = rooms.get(j).rect().inflate(FloorPlanner.MARGIN);
                    assertFalse(a.intersects(b),
                            "seed=" + seed + " same-floor collision " + i + "/" + j);
                }
            }
        }
    }

    @Test
    void shaftsReservedForMultiFloorAndNeverCollideWithRooms() {
        for (long seed = 0; seed < 20; seed++) {
            FloorPlan plan = plan(seed, 14, 3, 256);
            assertEquals(2, plan.shafts().size(), "one shaft column per floor transition");
            for (Rect shaft : plan.shafts()) {
                assertTrue(shaft.width() >= 6 && shaft.length() >= 6);
                for (RoomVolume room : plan.rooms()) {
                    assertFalse(shaft.inflate(1).intersects(room.rect()),
                            "seed=" + seed + " shaft collides with room " + room.nodeId());
                }
            }
        }
        FloorPlan single = plan(1, 12, 1, 256);
        assertTrue(single.shafts().isEmpty(), "no shafts for single-floor dungeons");
    }

    @Test
    void roomHeightsAreWithinFloorHeight() {
        for (long seed = 0; seed < 20; seed++) {
            DungeonConfig config = DungeonConfig.defaults()
                    .withSeed(seed).withWidth(256).withLength(256).withFloorHeight(40);
            ProgressionGraph graph = new ProgressionGraphGenerator(new Random(seed), 12, 1).generate();
            Map<Integer, Archetype> archetypes =
                    new ArchetypeAssigner(new Random(seed), StyleMix.DEFAULT).assign(graph);
            FloorPlan plan = new FloorPlanner(new Random(seed), config).plan(graph, archetypes);
            for (RoomVolume room : plan.rooms()) {
                assertTrue(room.interiorHeight() >= FloorPlanner.MIN_INTERIOR_HEIGHT,
                        "seed=" + seed + " room too low: " + room.interiorHeight());
                assertTrue(room.interiorHeight() <= 40,
                        "seed=" + seed + " room taller than floor height");
            }
        }
    }

    @Test
    void deterministicPerSeed() {
        FloorPlan a = plan(4242, 14, 2, 256);
        FloorPlan b = plan(4242, 14, 2, 256);
        assertEquals(a.canonical(), b.canonical());
    }

    @Test
    void tinyFootprintStillFitsMinimumDungeon() {
        // Minimum allowed side is 64; a small budget must still place.
        FloorPlan plan = plan(7, 8, 1, 64);
        assertEquals(8, plan.rooms().size());
    }
}
