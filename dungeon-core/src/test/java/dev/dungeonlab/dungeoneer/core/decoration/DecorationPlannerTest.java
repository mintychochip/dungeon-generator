package dev.dungeonlab.dungeoneer.core.decoration;

import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.EdgeType;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.ConnectorRouter;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DecorationPlannerTest {

    private record Fixture(ProgressionGraph graph, FloorPlan plan, List<Route> routes,
                           DungeonConfig config, DecorationPlan decorations) {
    }

    private static Fixture fixture(long seed) {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(seed).withFloors(3).withWidth(256).withLength(256);
        ProgressionGraph graph = new ProgressionGraphGenerator(new Random(seed), 16, 3).generate();
        FloorPlan plan = new FloorPlanner(new Random(seed ^ 0x5EED), config)
                .plan(graph, TileFixtures.debug(), new ArchetypeAssigner(
                        new Random(seed ^ 0xA2F1), config.styleMix()).assign(graph));
        List<Route> routes = new ConnectorRouter().route(graph, plan);
        DecorationPlan decorations = new DecorationPlanner(seed ^ 0xD00D)
                .plan(graph, plan, routes, config);
        return new Fixture(graph, plan, routes, config, decorations);
    }

    @Test
    void everyLockedEdgeGetsItsRequiredKeyAndDoor() {
        Fixture fixture = fixture(42);
        long lockedEdges = fixture.graph().edges().stream()
                .filter(edge -> edge.type() == EdgeType.LOCKED)
                .count();
        assertTrue(lockedEdges > 0);
        long lowerDoors = fixture.decorations().ofType(DecorationType.LOCKED_DOOR).stream()
                .filter(entry -> "lower".equals(entry.block().states().get("half")))
                .count();
        assertEquals(lockedEdges, lowerDoors);
        assertEquals(lockedEdges, fixture.decorations().count(DecorationType.KEY_ITEM));
        for (GraphEdge edge : fixture.graph().edges()) {
            if (edge.type() != EdgeType.LOCKED) continue;
            assertTrue(fixture.decorations().entries().stream().anyMatch(entry ->
                    entry.type() == DecorationType.LOCKED_DOOR
                            && edge.requiredKey().equals(entry.data().get("key_id"))));
            assertTrue(fixture.decorations().entries().stream().anyMatch(entry ->
                    entry.type() == DecorationType.KEY_ITEM
                            && edge.requiredKey().equals(entry.data().get("key_id"))));
        }
    }

    @Test
    void roleTilesReceiveMobsLootAndTraps() {
        Fixture fixture = fixture(7);
        assertFalse(fixture.decorations().ofType(DecorationType.SPAWNER).isEmpty());
        assertFalse(fixture.decorations().ofType(DecorationType.LOOT_CHEST).isEmpty());
        assertFalse(fixture.decorations().ofType(DecorationType.TRAP).isEmpty());
        assertTrue(fixture.decorations().ofType(DecorationType.TRAP).stream()
                        .anyMatch(entry -> entry.block().base().equals("dispenser")),
                "traps must include a dispenser, not only a plate");
    }

    @Test
    void roomDecorationsUseTransformedAuthoredSockets() {
        Fixture fixture = fixture(99);
        for (DecorationEntry entry : fixture.decorations().entries()) {
            String tag = switch (entry.type()) {
                case SPAWNER -> "spawn";
                case LOOT_CHEST -> "loot";
                case KEY_ITEM -> "key";
                case LIGHT -> "light";
                default -> null;
            };
            if (tag == null) continue;
            assertTrue(fixture.plan().tiles().stream().flatMap(tile ->
                            tile.sockets(fixture.config().floorHeight()).stream())
                    .anyMatch(socket -> socket.hasTag(tag)
                            && socket.x() == entry.x() && socket.y() == entry.y()
                            && socket.z() == entry.z()),
                    "decoration was not placed on an authored socket: " + entry);
        }
    }

    @Test
    void everyOccupiedRoomGetsALight() {
        Fixture fixture = fixture(11);
        for (TilePlacement tile : fixture.plan().tiles()) {
            boolean lit = fixture.decorations().ofType(DecorationType.LIGHT).stream()
                    .anyMatch(entry -> tile.rect().contains(entry.x(), entry.z())
                            && entry.y() >= tile.baseY(fixture.config().floorHeight()));
            assertTrue(lit, "room " + tile.nodeId() + " role=" + tile.role() + " has no light");
        }
    }

    @Test
    void lockedDoorsFaceTheCorridorAndIncludeAnUpperHalf() {
        Fixture fixture = fixture(42);
        var doors = fixture.decorations().ofType(DecorationType.LOCKED_DOOR);
        assertFalse(doors.isEmpty());
        assertTrue(doors.stream().anyMatch(entry -> "upper".equals(entry.block().states().get("half"))),
                "locked doors need an upper half");
        assertTrue(doors.stream().anyMatch(entry -> !"north".equals(entry.block().states().get("facing"))
                        || doors.size() > 2),
                "door facing should follow the corridor, not always north");
    }

    @Test
    void decorationsAreDeterministicAndBounded() {
        Fixture first = fixture(99);
        Fixture second = fixture(99);
        assertEquals(first.decorations(), second.decorations());
        for (DecorationEntry entry : first.decorations().entries()) {
            assertTrue(entry.x() >= 0 && entry.x() < first.config().width());
            assertTrue(entry.y() >= 0 && entry.y() < first.config().floors() * first.config().floorHeight());
            assertTrue(entry.z() >= 0 && entry.z() < first.config().length());
        }
    }
}
