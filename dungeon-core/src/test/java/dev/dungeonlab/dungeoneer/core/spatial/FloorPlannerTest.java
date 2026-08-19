package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class FloorPlannerTest {

    private static FloorPlan plan(long seed, int budget, int floors, int side) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(floors).withWidth(side).withLength(side);
        ProgressionGraph graph = new ProgressionGraphGenerator(
                new Random(seed), budget, floors).generate();
        Map<Integer, Archetype> archetypes = new ArchetypeAssigner(
                new Random(seed ^ 0xA2F1), config.styleMix()).assign(graph);
        return new FloorPlanner(new Random(seed ^ 0x5EED), config)
                .plan(graph, TileFixtures.debug(), archetypes);
    }

    @Test
    void placesEveryAuthoredTileInsideFootprintAcrossSeedsAndFloors() {
        for (long seed = 0; seed < 30; seed++) {
            for (int floors = 1; floors <= 4; floors++) {
                ProgressionGraph graph = new ProgressionGraphGenerator(
                        new Random(seed), 12, floors).generate();
                FloorPlan plan = plan(seed, 12, floors, 256);
                assertEquals(graph.nodes().size(), plan.tiles().size(),
                        "seed=" + seed + " floors=" + floors);
                for (TilePlacement tile : plan.tiles()) {
                    assertTrue(tile.rect().x() >= 0 && tile.rect().z() >= 0,
                            "negative origin seed=" + seed);
                    assertTrue(tile.rect().x() + tile.rect().width() <= 256,
                            "seed=" + seed + " tile exceeds width");
                    assertTrue(tile.rect().z() + tile.rect().length() <= 256,
                            "seed=" + seed + " tile exceeds length");
                    assertEquals(tile.rotation().width(tile.tile().width(), tile.tile().length()),
                            tile.rect().width());
                    assertEquals(tile.rotation().length(tile.tile().width(), tile.tile().length()),
                            tile.rect().length());
                    assertTrue(tile.floor() < floors);
                }
            }
        }
    }

    @Test
    void authoredTileClearancesNeverOverlapOnOneFloor() {
        for (long seed = 0; seed < 30; seed++) {
            FloorPlan plan = plan(seed, 14, 1, 192);
            List<TilePlacement> tiles = plan.tiles();
            for (int i = 0; i < tiles.size(); i++) {
                for (int j = i + 1; j < tiles.size(); j++) {
                    TilePlacement a = tiles.get(i);
                    TilePlacement b = tiles.get(j);
                    assertFalse(a.rect().inflate(a.tile().clearance())
                                    .intersects(b.rect().inflate(b.tile().clearance())),
                            "seed=" + seed + " tiles " + i + " and " + j + " collide");
                }
            }
        }
    }

    @Test
    void tilesMayStackAcrossFloorsButNotWithinOneFloor() {
        for (long seed = 0; seed < 20; seed++) {
            FloorPlan plan = plan(seed, 16, 3, 256);
            List<TilePlacement> tiles = plan.tiles();
            for (int i = 0; i < tiles.size(); i++) {
                for (int j = i + 1; j < tiles.size(); j++) {
                    if (tiles.get(i).floor() != tiles.get(j).floor()) continue;
                    assertFalse(tiles.get(i).rect().inflate(tiles.get(i).tile().clearance())
                                    .intersects(tiles.get(j).rect().inflate(tiles.get(j).tile().clearance())),
                            "seed=" + seed + " same-floor collision " + i + "/" + j);
                }
            }
        }
    }

    @Test
    void shaftsAreReservedBeforeTiles() {
        for (long seed = 0; seed < 20; seed++) {
            FloorPlan plan = plan(seed, 14, 3, 256);
            assertEquals(2, plan.shafts().size());
            for (Rect shaft : plan.shafts()) {
                for (TilePlacement tile : plan.tiles()) {
                    assertFalse(shaft.inflate(2).intersects(tile.rect()),
                            "seed=" + seed + " shaft collides with tile " + tile.nodeId());
                }
            }
        }
        assertTrue(plan(1, 12, 1, 256).shafts().isEmpty());
    }

    @Test
    void authoredTileHeightMustFitFloorHeight() {
        for (long seed = 0; seed < 20; seed++) {
            DungeonConfig config = DungeonConfig.defaults()
                    .withSeed(seed).withWidth(256).withLength(256).withFloorHeight(16);
            ProgressionGraph graph = new ProgressionGraphGenerator(new Random(seed), 12, 1).generate();
            FloorPlan plan = new FloorPlanner(new Random(seed), config)
                    .plan(graph, TileFixtures.debug(), new ArchetypeAssigner(
                            new Random(seed ^ 0xA2F1), config.styleMix()).assign(graph));
            for (TilePlacement tile : plan.tiles()) {
                assertTrue(tile.tile().height() <= config.floorHeight());
            }
        }
    }

    @Test
    void deterministicPerSeed() {
        assertEquals(plan(4242, 14, 2, 256).canonical(),
                plan(4242, 14, 2, 256).canonical());
    }

    @Test
    void tinyFootprintStillFitsMinimumDungeon() {
        assertEquals(8, plan(7, 8, 1, 64).tiles().size());
    }

    @Test
    void stackedShaftsShareOneColumnAcrossFloors() {
        for (long seed = 0; seed < 20; seed++) {
            FloorPlan planned = plan(seed, 14, 3, 256);
            assertEquals(2, planned.shafts().size());
            assertEquals(planned.shafts().get(0), planned.shafts().get(1),
                    "seed=" + seed + " floor transitions must share one shaft tower");
        }
    }

    @Test
    void graphNeighborsSnapTogetherInsteadOfTopLeftLattice() {
        ProgressionGraph graph = new ProgressionGraph(
                List.of(
                        new dev.dungeonlab.dungeoneer.core.graph.GraphNode(0, dev.dungeonlab.dungeoneer.core.graph.Role.ENTRANCE, 0, 0, null),
                        new dev.dungeonlab.dungeoneer.core.graph.GraphNode(1, dev.dungeonlab.dungeoneer.core.graph.Role.BOSS, 1, 0, null)),
                List.of(new dev.dungeonlab.dungeoneer.core.graph.GraphEdge(0, 1, dev.dungeonlab.dungeoneer.core.graph.EdgeType.PATH, null)),
                0, 1);
        var small = tile("vestibule", dev.dungeonlab.dungeoneer.core.graph.Role.ENTRANCE,
                dev.dungeonlab.dungeoneer.core.archetype.Archetype.ENTRANCE_HALL, 8);
        var large = tile("arena", dev.dungeonlab.dungeoneer.core.graph.Role.BOSS,
                dev.dungeonlab.dungeoneer.core.archetype.Archetype.BOSS_ARENA, 24);
        var catalog = new dev.dungeonlab.dungeoneer.core.tile.TileCatalog("mixed", List.of(small, large));
        var archetypes = Map.of(0, dev.dungeonlab.dungeoneer.core.archetype.Archetype.ENTRANCE_HALL,
                1, dev.dungeonlab.dungeoneer.core.archetype.Archetype.BOSS_ARENA);
        DungeonConfig config = DungeonConfig.defaults().withWidth(128).withLength(128).withFloorHeight(24);
        FloorPlan planned = new FloorPlanner(new Random(1L), config).plan(graph, catalog, archetypes);
        TilePlacement a = planned.tile(0);
        TilePlacement b = planned.tile(1);
        int gapX = Math.max(0, Math.max(a.rect().x() - (b.rect().x() + b.rect().width()),
                b.rect().x() - (a.rect().x() + a.rect().width())));
        int gapZ = Math.max(0, Math.max(a.rect().z() - (b.rect().z() + b.rect().length()),
                b.rect().z() - (a.rect().z() + a.rect().length())));
        int separation = gapX + gapZ;
        assertTrue(separation <= 8,
                "mixed-size neighbors should snap together, gap=" + separation
                        + " a=" + a.rect() + " b=" + b.rect());
    }

    private static dev.dungeonlab.dungeoneer.core.tile.TileDefinition tile(
            String id, dev.dungeonlab.dungeoneer.core.graph.Role role,
            dev.dungeonlab.dungeoneer.core.archetype.Archetype archetype, int side) {
        return new dev.dungeonlab.dungeoneer.core.tile.TileDefinition(
                id, "tilesets/debug/" + id + ".nbt", side, 8, side,
                Set.of(role), Set.of(archetype), 2,
                Set.of(dev.dungeonlab.dungeoneer.core.tile.TileRotation.values()),
                List.of(
                        new dev.dungeonlab.dungeoneer.core.tile.TilePort("north", side / 2, 1, 0,
                                dev.dungeonlab.dungeoneer.core.tile.TileFacing.NORTH, 3),
                        new dev.dungeonlab.dungeoneer.core.tile.TilePort("south", side / 2, 1, side - 1,
                                dev.dungeonlab.dungeoneer.core.tile.TileFacing.SOUTH, 3),
                        new dev.dungeonlab.dungeoneer.core.tile.TilePort("east", side - 1, 1, side / 2,
                                dev.dungeonlab.dungeoneer.core.tile.TileFacing.EAST, 3),
                        new dev.dungeonlab.dungeoneer.core.tile.TilePort("west", 0, 1, side / 2,
                                dev.dungeonlab.dungeoneer.core.tile.TileFacing.WEST, 3)),
                List.of());
    }
}
