package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;
import dev.dungeonlab.dungeoneer.core.tile.TileDefinition;
import dev.dungeonlab.dungeoneer.core.tile.TileFacing;
import dev.dungeonlab.dungeoneer.core.tile.TilePort;
import dev.dungeonlab.dungeoneer.core.tile.TileRotation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Constrained fixture: distinct tiles exist per archetype, and the planner must choose matching ones. */
final class ConstrainedTileCatalogTest {

    private static TileDefinition tile(String id, Role role, Archetype archetype, int ports) {
        List<TilePort> portList = new java.util.ArrayList<>();
        if (ports >= 1) {
            portList.add(new TilePort("north", 8, 1, 0, TileFacing.NORTH, 3));
        }
        if (ports >= 2) {
            portList.add(new TilePort("south", 8, 1, 15, TileFacing.SOUTH, 3));
        }
        if (ports >= 3) {
            portList.add(new TilePort("east", 15, 1, 8, TileFacing.EAST, 3));
        }
        if (ports >= 4) {
            portList.add(new TilePort("west", 0, 1, 8, TileFacing.WEST, 3));
        }
        return new TileDefinition(id, "tilesets/debug/" + id + ".nbt", 16, 8, 16,
                Set.of(role), Set.of(archetype), 2,
                Set.of(TileRotation.values()), portList, List.of());
    }

    private static TileCatalog catalog() {
        return new TileCatalog("constrained", List.of(
                tile("arena", Role.BOSS, Archetype.BOSS_ARENA, 4),
                tile("crypt", Role.COMBAT, Archetype.CRYPT_HALL, 3),
                tile("hall", Role.COMBAT, Archetype.COMBAT_HALL, 3),
                tile("entrance-hall", Role.ENTRANCE, Archetype.ENTRANCE_HALL, 3)));
    }

    private static Map<Integer, Archetype> archetypesFor(ProgressionGraph graph) {
        Map<Integer, Archetype> archetypes = new LinkedHashMap<>();
        for (GraphNode node : graph.nodes()) {
            switch (node.role()) {
                case ENTRANCE -> archetypes.put(node.id(), Archetype.ENTRANCE_HALL);
                case BOSS -> archetypes.put(node.id(), Archetype.BOSS_ARENA);
                default -> archetypes.put(node.id(), Archetype.COMBAT_HALL);
            }
        }
        return archetypes;
    }

    private static ProgressionGraph tinyGraph() {
        return new ProgressionGraph(
                List.of(
                        new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                        new GraphNode(1, Role.COMBAT, 1, 0, null),
                        new GraphNode(2, Role.COMBAT, 1, 0, null),
                        new GraphNode(3, Role.BOSS, 2, 0, null)),
                List.of(
                        new dev.dungeonlab.dungeoneer.core.graph.GraphEdge(0, 1, dev.dungeonlab.dungeoneer.core.graph.EdgeType.PATH, null),
                        new dev.dungeonlab.dungeoneer.core.graph.GraphEdge(0, 2, dev.dungeonlab.dungeoneer.core.graph.EdgeType.PATH, null),
                        new dev.dungeonlab.dungeoneer.core.graph.GraphEdge(1, 3, dev.dungeonlab.dungeoneer.core.graph.EdgeType.PATH, null)),
                0, 3);
    }

    @Test
    void placementsMatchArchetypeAndEveryEdgeRoutes() {
        var graph = tinyGraph();
        var archetypes = archetypesFor(graph);
        FloorPlan plan = new FloorPlanner(new Random(1L), dev.dungeonlab.dungeoneer.core.model.DungeonConfig.defaults()
                .withWidth(128).withLength(128)).plan(graph, catalog(), archetypes);

        assertEquals(graph.nodes().size(), plan.tiles().size());
        for (TilePlacement placement : plan.tiles()) {
            assertEquals(archetypes.get(placement.nodeId()), placement.archetype(),
                    "node " + placement.nodeId() + " tile must carry its assigned archetype");
            assertTrue(placement.tile().supports(placement.role()),
                    "node " + placement.nodeId() + " tile must support its role");
            assertTrue(placement.tile().supportsArchetype(placement.archetype()),
                    "node " + placement.nodeId() + " tile must support its archetype");
        }
        assertEquals(graph.edges().size(), new dev.dungeonlab.dungeoneer.core.route.ConnectorRouter().route(graph, plan).size());
    }

    @Test
    void missingArchetypeTileFailsBeforePlacement() {
        var graph = tinyGraph();
        var archetypes = archetypesFor(graph);
        archetypes.put(1, Archetype.CAVERN_ARENA); // no tile for CAVERN_ARENA in the constrained catalog
        assertThrows(IllegalStateException.class,
                () -> new FloorPlanner(new Random(1L), dev.dungeonlab.dungeoneer.core.model.DungeonConfig.defaults()
                        .withWidth(128).withLength(128)).plan(graph, catalog(), archetypes));
    }
}
