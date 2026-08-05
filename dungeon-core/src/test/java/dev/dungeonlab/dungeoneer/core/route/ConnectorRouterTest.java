package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlanner;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ConnectorRouterTest {

    private record Fixture(ProgressionGraph graph, FloorPlan plan, List<Route> routes, DungeonConfig config) {
    }

    private static Fixture fixture(long seed, int budget, int floors, int side) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(floors).withWidth(side).withLength(side);
        ProgressionGraph graph = new ProgressionGraphGenerator(new Random(seed), budget, floors).generate();
        Map<Integer, Archetype> archetypes =
                new ArchetypeAssigner(new Random(seed ^ 0xABCD), StyleMix.DEFAULT).assign(graph);
        FloorPlan plan = new FloorPlanner(new Random(seed ^ 0x5EED), config).plan(graph, archetypes);
        List<Route> routes = new ConnectorRouter().route(graph, plan);
        return new Fixture(graph, plan, routes, config);
    }

    @Test
    void everyGraphEdgeGetsExactlyOneRoute() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture f = fixture(seed, 14, 1, 256);
            assertEquals(f.graph().edges().size(), f.routes().size(), "seed=" + seed);
        }
    }

    @Test
    void routeEndpointsTouchTheirRooms() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture f = fixture(seed, 14, 1, 256);
            for (Route route : f.routes()) {
                var fromRoom = f.plan().room(route.edge().from());
                var toRoom = f.plan().room(route.edge().to());
                for (Corridor corridor : route.corridors()) {
                    int fx = corridor.start().x();
                    int fz = corridor.start().z();
                    int tx = corridor.end().x();
                    int tz = corridor.end().z();
                    boolean startOk = touches(fx, fz, fromRoom.rect().inflate(1), toRoom.rect().inflate(1));
                    boolean endOk = touches(tx, tz, fromRoom.rect().inflate(1), toRoom.rect().inflate(1));
                    assertTrue(startOk, "seed=" + seed + " corridor start not touching a room");
                    assertTrue(endOk, "seed=" + seed + " corridor end not touching a room");
                }
            }
        }
    }

    @Test
    void crossFloorEdgesHaveVerticalConnectorsAndSameFloorDoNot() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture f = fixture(seed, 16, 3, 256);
            boolean sawCrossFloor = false;
            for (Route route : f.routes()) {
                int fromFloor = f.plan().room(route.edge().from()).floor();
                int toFloor = f.plan().room(route.edge().to()).floor();
                if (fromFloor == toFloor) {
                    assertTrue(route.verticals().isEmpty(),
                            "seed=" + seed + " same-floor edge must not have vertical connector");
                } else {
                    sawCrossFloor = true;
                    List<VerticalConnector> verticals = route.verticals();
                    int span = Math.abs(toFloor - fromFloor);
                    assertEquals(span, verticals.size(),
                            "seed=" + seed + " expected one vertical connector per floor transition");
                    int lower = Math.min(fromFloor, toFloor);
                    for (int i = 0; i < verticals.size(); i++) {
                        assertEquals(lower + i, verticals.get(i).fromFloor(),
                                "seed=" + seed + " vertical chain not continuous");
                        assertEquals(lower + i + 1, verticals.get(i).toFloor());
                    }
                }
            }
            assertTrue(sawCrossFloor, "seed=" + seed + " expected at least one cross-floor edge");
        }
    }
    @Test
    void crossFloorCorridorsMeetTheShaftTowerWall() {
        Fixture f = fixture(42, 16, 3, 256);
        for (Route route : f.routes()) {
            if (route.verticals().isEmpty()) continue;
            for (Corridor corridor : route.corridors()) {
                for (CorridorPoint point : List.of(corridor.start(), corridor.end())) {
                    boolean inRoom = f.plan().rooms().stream()
                            .anyMatch(room -> room.floor() == point.floor()
                                    && room.rect().contains(point.x(), point.z()));
                    if (inRoom) continue;
                    Rect shaft = f.plan().shafts().stream()
                            .filter(candidate -> candidate.contains(point.x(), point.z()))
                            .findFirst()
                            .orElseThrow();
                    int dx = Math.abs(point.x() - shaft.centerX());
                    int dz = Math.abs(point.z() - shaft.centerZ());
                    assertTrue(dx == 2 || dz == 2,
                            "shaft corridor endpoint must meet the tower wall: " + point);
                }
            }
        }
    }


    @Test
    void corridorCellsStayInsideFootprint() {
        for (long seed = 0; seed < 20; seed++) {
            Fixture f = fixture(seed, 14, 1, 192);
            for (Route route : f.routes()) {
                for (Corridor corridor : route.corridors()) {
                    for (CorridorPoint point : corridor.centerline()) {
                        assertTrue(point.x() >= 0 && point.x() < f.config().width(),
                                "seed=" + seed + " corridor x out of bounds: " + point);
                        assertTrue(point.z() >= 0 && point.z() < f.config().length(),
                                "seed=" + seed + " corridor z out of bounds: " + point);
                    }
                }
            }
        }
    }

    @Test
    void determinism() {
        Fixture a = fixture(999, 14, 2, 256);
        Fixture b = fixture(999, 14, 2, 256);
        assertEquals(canonical(a), canonical(b));
    }

    private static boolean touches(int x, int z, dev.dungeonlab.dungeoneer.core.spatial.Rect a,
                                   dev.dungeonlab.dungeoneer.core.spatial.Rect b) {
        return a.contains(x, z) || b.contains(x, z);
    }

    private static String canonical(Fixture f) {
        StringBuilder sb = new StringBuilder();
        for (Route route : f.routes()) {
            GraphEdge e = route.edge();
            sb.append(e.from()).append('>').append(e.to()).append(':');
            for (Corridor c : route.corridors()) {
                sb.append(c.floor()).append('#').append(c.centerline().size()).append(';');
            }
            sb.append('|');
            for (VerticalConnector v : route.verticals()) {
                sb.append(v.fromFloor()).append('^').append(v.toFloor()).append(',');
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
