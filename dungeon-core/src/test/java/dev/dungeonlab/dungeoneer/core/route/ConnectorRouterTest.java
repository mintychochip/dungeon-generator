package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlanner;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConnectorRouterTest {

    private record Fixture(ProgressionGraph graph, FloorPlan plan, List<Route> routes,
                           DungeonConfig config) {
    }

    private static Fixture fixture(long seed, int budget, int floors, int side) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(floors).withWidth(side).withLength(side);
        ProgressionGraph graph = new ProgressionGraphGenerator(
                new Random(seed), budget, floors).generate();
        FloorPlan plan = new FloorPlanner(new Random(seed ^ 0x5EED), config)
                .plan(graph, TileFixtures.debug(), new ArchetypeAssigner(
                        new Random(seed ^ 0xA2F1), config.styleMix()).assign(graph));
        return new Fixture(graph, plan, new ConnectorRouter().route(graph, plan), config);
    }

    @Test
    void everyGraphEdgeGetsExactlyOneRoute() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture fixture = fixture(seed, 14, 1, 256);
            assertEquals(fixture.graph().edges().size(), fixture.routes().size(), "seed=" + seed);
        }
    }

    @Test
    void sameFloorRouteEndpointsAreAuthoredPorts() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture fixture = fixture(seed, 14, 1, 256);
            for (Route route : fixture.routes()) {
                TilePlacement from = fixture.plan().tile(route.edge().from());
                TilePlacement to = fixture.plan().tile(route.edge().to());
                Corridor corridor = route.corridors().getFirst();
                assertTrue(hasPort(from, corridor.start(), fixture.config().floorHeight()));
                assertTrue(hasPort(to, corridor.end(), fixture.config().floorHeight()));
            }
        }
    }

    @Test
    void crossFloorEdgesHaveVerticalConnectorsAndSameFloorDoNot() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture fixture = fixture(seed, 16, 3, 256);
            boolean sawCrossFloor = false;
            for (Route route : fixture.routes()) {
                int fromFloor = fixture.plan().tile(route.edge().from()).floor();
                int toFloor = fixture.plan().tile(route.edge().to()).floor();
                if (fromFloor == toFloor) {
                    assertTrue(route.verticals().isEmpty());
                } else {
                    sawCrossFloor = true;
                    List<VerticalConnector> verticals = route.verticals();
                    int span = Math.abs(toFloor - fromFloor);
                    assertEquals(span, verticals.size());
                    int lower = Math.min(fromFloor, toFloor);
                    for (int i = 0; i < verticals.size(); i++) {
                        assertEquals(lower + i, verticals.get(i).fromFloor());
                        assertEquals(lower + i + 1, verticals.get(i).toFloor());
                    }
                }
            }
            assertTrue(sawCrossFloor, "seed=" + seed + " expected a cross-floor edge");
        }
    }

    @Test
    void corridorSearchAvoidsTileInteriorsAndStaysInsideFootprint() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture fixture = fixture(seed, 14, 1, 192);
            for (Route route : fixture.routes()) {
                for (Corridor corridor : route.corridors()) {
                    for (CorridorPoint point : corridor.centerline()) {
                        assertTrue(point.x() >= 0 && point.x() < fixture.config().width());
                        assertTrue(point.z() >= 0 && point.z() < fixture.config().length());
                        boolean endpoint = point.equals(corridor.start()) || point.equals(corridor.end());
                        boolean insideTile = fixture.plan().tiles().stream().anyMatch(tile ->
                                tile.floor() == point.floor() && tile.rect().contains(point.x(), point.z()));
                        assertTrue(endpoint || !insideTile,
                                "corridor entered authored tile interior: " + point);
                        boolean insideShaft = fixture.plan().shafts().stream()
                                .anyMatch(shaft -> shaft.contains(point.x(), point.z()));
                        if (route.verticals().isEmpty()) {
                            assertFalse(insideShaft, "same-floor corridor entered a shaft: " + point);
                        }
                    }
                }
            }
        }
    }

    @Test
    void deterministicPerSeed() {
        Fixture first = fixture(999, 14, 2, 256);
        Fixture second = fixture(999, 14, 2, 256);
        assertEquals(canonical(first), canonical(second));
    }

    private static boolean hasPort(TilePlacement tile, CorridorPoint point, int floorHeight) {
        return tile.ports(floorHeight).stream()
                .anyMatch(port -> port.x() == point.x() && port.z() == point.z()
                        && tile.floor() == point.floor());
    }

    private static String canonical(Fixture fixture) {
        StringBuilder result = new StringBuilder();
        for (Route route : fixture.routes()) {
            GraphEdge edge = route.edge();
            result.append(edge.from()).append('>').append(edge.to()).append(':');
            for (Corridor corridor : route.corridors()) {
                result.append(corridor.floor()).append('#').append(corridor.centerline().size())
                        .append(':').append(corridor.start()).append(':').append(corridor.end()).append(';');
            }
            for (VerticalConnector vertical : route.verticals()) {
                result.append(vertical.fromFloor()).append('^').append(vertical.toFloor()).append(',');
            }
            result.append('\n');
        }
        return result.toString();
    }
}
