package dev.dungeonlab.dungeoneer.core.decoration;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;
import dev.dungeonlab.dungeoneer.core.route.ConnectorRouter;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlanner;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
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
        Map<Integer, Archetype> archetypes =
                new ArchetypeAssigner(new Random(seed ^ 0xABCD), StyleMix.DEFAULT).assign(graph);
        FloorPlan plan = new FloorPlanner(new Random(seed ^ 0x5EED), config).plan(graph, archetypes);
        List<Route> routes = new ConnectorRouter().route(graph, plan);
        DecorationPlan decorations = new DecorationPlanner(seed ^ 0xD00D).plan(graph, plan, routes, config);
        return new Fixture(graph, plan, routes, config, decorations);
    }

    @Test
    void everyLockedEdgeGetsItsRequiredKeyAndDoor() {
        Fixture f = fixture(42);
        long lockedEdges = f.graph().edges().stream()
                .filter(edge -> edge.type().name().equals("LOCKED"))
                .count();
        assertTrue(lockedEdges > 0);
        assertEquals(lockedEdges, f.decorations().count(DecorationType.LOCKED_DOOR));
        assertEquals(lockedEdges, f.decorations().count(DecorationType.KEY_ITEM));
        for (GraphEdge edge : f.graph().edges()) {
            if (!edge.type().name().equals("LOCKED")) continue;
            assertTrue(f.decorations().entries().stream().anyMatch(entry ->
                    entry.type() == DecorationType.LOCKED_DOOR
                            && edge.requiredKey().equals(entry.data().get("key_id"))));
            assertTrue(f.decorations().entries().stream().anyMatch(entry ->
                    entry.type() == DecorationType.KEY_ITEM
                            && edge.requiredKey().equals(entry.data().get("key_id"))));
        }
    }

    @Test
    void roleRoomsReceiveMobsLootAndTraps() {
        Fixture f = fixture(7);
        assertFalse(f.decorations().ofType(DecorationType.SPAWNER).isEmpty());
        assertFalse(f.decorations().ofType(DecorationType.LOOT_CHEST).isEmpty());
        assertFalse(f.decorations().ofType(DecorationType.TRAP).isEmpty());
    }

    @Test
    void decorationsAreDeterministicAndBounded() {
        Fixture a = fixture(99);
        Fixture b = fixture(99);
        assertEquals(a.decorations(), b.decorations());
        for (DecorationEntry entry : a.decorations().entries()) {
            assertTrue(entry.x() >= 0 && entry.x() < a.config().width());
            assertTrue(entry.y() >= 0 && entry.y() < a.config().floors() * a.config().floorHeight());
            assertTrue(entry.z() >= 0 && entry.z() < a.config().length());
        }
    }
}
