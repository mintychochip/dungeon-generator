package dev.dungeonlab.dungeoneer.core.graph;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Constructor-level invariants for the immutable progression graph. */
final class ProgressionGraphTest {

    private static final GraphNode ENTRANCE = new GraphNode(0, Role.ENTRANCE, 0, 0, null);
    private static final GraphNode HUB = new GraphNode(1, Role.HUB, 1, 0, null);
    private static final GraphNode BOSS = new GraphNode(2, Role.BOSS, 2, 0, null);

    @Test
    void rejectsSparseOrOutOfOrderNodeIds() {
        List<GraphNode> sparse = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(2, Role.BOSS, 1, 0, null));
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(sparse, List.of(), 0, 1));

        List<GraphNode> outOfOrder = List.of(
                new GraphNode(1, Role.ENTRANCE, 0, 0, null),
                new GraphNode(0, Role.BOSS, 1, 0, null));
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(outOfOrder, List.of(), 0, 1));
    }

    @Test
    void rejectsDuplicateNodeIdsAndUnknownEndpoints() {
        List<GraphNode> duplicate = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(0, Role.BOSS, 1, 0, null));
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(duplicate, List.of(), 0, 1));

        List<GraphNode> endpoints = List.of(ENTRANCE, HUB, BOSS);
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(endpoints, List.of(new GraphEdge(0, 9, EdgeType.PATH, null)), 0, 2));
    }

    @Test
    void rejectsEntranceAndBossIdsOutsideNodeRange() {
        List<GraphNode> nodes = List.of(ENTRANCE, HUB, BOSS);
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(nodes, List.of(), 0, 4));
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(nodes, List.of(), -1, 2));
        assertThrows(IllegalStateException.class,
                () -> new ProgressionGraph(nodes, List.of(), 3, 2));
    }

    @Test
    void adjacencyCopyCannotBeMutated() {
        ProgressionGraph graph = new ProgressionGraph(
                List.of(ENTRANCE, HUB, BOSS),
                List.of(new GraphEdge(0, 1, EdgeType.PATH, null)), 0, 2);
        assertThrows(UnsupportedOperationException.class,
                () -> graph.adjacency().clear());
        List<GraphEdge> adjacency = graph.adjacency().get(0);
        assertThrows(UnsupportedOperationException.class,
                () -> adjacency.clear());
        assertFalse(graph.edges().isEmpty());
        assertTrue(graph.keySources().isEmpty());
    }
}
