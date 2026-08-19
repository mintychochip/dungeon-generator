package dev.dungeonlab.dungeoneer.core.blueprint;

import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.ConnectorRouter;
import dev.dungeonlab.dungeoneer.core.route.Corridor;
import dev.dungeonlab.dungeoneer.core.route.CorridorPoint;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlanner;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BlueprintBuilderTest {

    private record Fixture(DungeonConfig config, FloorPlan plan, List<Route> routes, Blueprint blueprint) {
    }

    private static Fixture build(long seed, int budget, int floors, int side) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(floors).withWidth(side).withLength(side);
        ProgressionGraph graph = new ProgressionGraphGenerator(
                new Random(seed), budget, floors).generate();
        FloorPlan plan = new FloorPlanner(new Random(seed ^ 0x5EED), config)
                .plan(graph, TileFixtures.debug(), new ArchetypeAssigner(
                        new Random(seed ^ 0xA2F1), config.styleMix()).assign(graph));
        List<Route> routes = new ConnectorRouter().route(graph, plan);
        Blueprint blueprint = new BlueprintBuilder(config).build(plan, routes);
        return new Fixture(config, plan, routes, blueprint);
    }

    @Test
    void blueprintDimensionsMatchConfig() {
        Fixture fixture = build(1, 12, 2, 192);
        assertEquals(192, fixture.blueprint().width());
        assertEquals(192, fixture.blueprint().length());
        assertEquals(2 * 48, fixture.blueprint().height());
        assertTrue(fixture.blueprint().nonAirCount() > 0);
    }

    @Test
    void authoredTileInteriorsRemainUnwrittenForStructurePlacement() {
        Fixture fixture = build(2, 10, 1, 256);
        for (TilePlacement tile : fixture.plan().tiles()) {
            int baseY = tile.baseY(fixture.config().floorHeight());
            assertTrue(fixture.blueprint().isAir(tile.rect().centerX(), baseY + 1, tile.rect().centerZ()),
                    "room interior was procedurally generated");
        }
    }

    @Test
    void corridorInfrastructureIsWalkable() {
        Fixture fixture = build(4, 12, 1, 256);
        for (Route route : fixture.routes()) {
            for (Corridor corridor : route.corridors()) {
                CorridorPoint mid = corridor.centerline().get(corridor.centerline().size() / 2);
                if (insideTile(fixture.plan(), mid)) continue;
                int baseY = corridor.floor() * fixture.config().floorHeight();
                assertFalse(fixture.blueprint().isAir(mid.x(), baseY, mid.z()),
                        "corridor missing floor at " + mid);
                for (int y = baseY + 1; y <= baseY + Corridor.INTERIOR_HEIGHT; y++) {
                    assertEquals("cave_air", fixture.blueprint().cell(mid.x(), y, mid.z()).kind().base(),
                            "corridor interior must be carved at " + mid + " y=" + y);
                }
                if (mid.x() <= 1 || mid.z() <= 1
                        || mid.x() >= fixture.config().width() - 2
                        || mid.z() >= fixture.config().length() - 2) {
                    continue;
                }
                boolean walled = false;
                boolean junction = false;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int wx = mid.x() + d[0] * 2;
                    int wz = mid.z() + d[1] * 2;
                    if (wx < 0 || wz < 0 || wx >= fixture.config().width() || wz >= fixture.config().length()) {
                        continue;
                    }
                    String kind = fixture.blueprint().cell(wx, baseY + 1, wz).kind().base();
                    if ("cave_air".equals(kind)) junction = true;
                    else if (!fixture.blueprint().isAir(wx, baseY + 1, wz)) walled = true;
                }
                assertTrue(walled || junction, "corridor missing a wall beside " + mid);
            }
        }
    }

    @Test
    void verticalShaftsContainLaddersForMultiFloor() {
        Fixture fixture = build(5, 16, 3, 256);
        long[] ladderCount = {0};
        fixture.blueprint().forEachNonAir((x, y, z, cell) -> {
            if (cell.kind().base().equals("ladder")) ladderCount[0]++;
        });
        assertTrue(ladderCount[0] >= 3L * fixture.config().floorHeight() / 2,
                "ladders too few to climb all transitions: " + ladderCount[0]);
    }

    @Test
    void deterministicAndSeedSensitive() {
        Fixture first = build(4242, 14, 2, 192);
        Fixture second = build(4242, 14, 2, 192);
        assertEquals(first.blueprint().contentHash(), second.blueprint().contentHash());
        Fixture different = build(4243, 14, 2, 192);
        assertNotEquals(first.blueprint().contentHash(), different.blueprint().contentHash());
    }

    private static boolean insideTile(FloorPlan plan, CorridorPoint point) {
        return plan.tiles().stream().anyMatch(tile -> tile.floor() == point.floor()
                && tile.rect().contains(point.x(), point.z()));
    }

    @Test
    void noBlocksOutsideBounds() {
        Fixture fixture = build(7, 12, 2, 160);
        long[] cells = {0};
        fixture.blueprint().forEachNonAir((x, y, z, cell) -> {
            assertTrue(x >= 0 && x < 160 && y >= 0 && y < 96 && z >= 0 && z < 160);
            cells[0]++;
        });
        assertEquals(fixture.blueprint().nonAirCount(), cells[0]);
    }
}
