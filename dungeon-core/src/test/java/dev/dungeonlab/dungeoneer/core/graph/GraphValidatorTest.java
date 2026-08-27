package dev.dungeonlab.dungeoneer.core.graph;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GraphValidatorTest {

    /** entrance(0) -> hub(1) -> miniboss(2, key K) -> checkpoint(3) -> boss(4, locked K). */
    private static ProgressionGraph solvableGraph() {
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.HUB, 1, 0, null),
                new GraphNode(2, Role.MINIBOSS, 2, 0, "key_miniboss"),
                new GraphNode(3, Role.CHECKPOINT, 3, 0, null),
                new GraphNode(4, Role.BOSS, 4, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 1, EdgeType.PATH, null),
                new GraphEdge(1, 2, EdgeType.PATH, null),
                new GraphEdge(2, 3, EdgeType.PATH, null),
                new GraphEdge(3, 4, EdgeType.LOCKED, "key_miniboss"));
        return new ProgressionGraph(nodes, edges, 0, 4);
    }

    @Test
    void acceptsSolvableGraph() {
        ProgressionGraph graph = solvableGraph();
        GraphValidator.validateOrThrow(graph);
        assertTrue(GraphValidator.isSolvable(graph));
    }

    @Test
    void rejectsKeyBehindItsOwnLock() {
        // Key node only reachable through the door it unlocks: unsolvable.
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.MINIBOSS, 1, 0, "key_k"),
                new GraphNode(2, Role.BOSS, 2, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 2, EdgeType.LOCKED, "key_k"),
                new GraphEdge(2, 1, EdgeType.PATH, null));
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, 0, 2);
        assertFalse(GraphValidator.isSolvable(graph));
        assertThrows(IllegalStateException.class, () -> GraphValidator.validateOrThrow(graph));
    }

    @Test
    void rejectsMissingKeySource() {
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.BOSS, 1, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 1, EdgeType.LOCKED, "key_ghost"));
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, 0, 1);
        assertFalse(GraphValidator.isSolvable(graph));
    }

    @Test
    void rejectsMultipleEntrancesOrBosses() {
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.ENTRANCE, 0, 0, null),
                new GraphNode(2, Role.BOSS, 1, 0, null));
        ProgressionGraph graph = new ProgressionGraph(nodes, List.of(
                new GraphEdge(0, 2, EdgeType.PATH, null),
                new GraphEdge(1, 2, EdgeType.PATH, null)), 0, 2);
        try {
            GraphValidator.validateOrThrow(graph);
            throw new AssertionError("expected IllegalStateException");
        } catch (IllegalStateException expected) {
            // ok
        }
    }

    @Test
    void loopsDoNotBreakSolvability() {
        ProgressionGraph graph = solvableGraph();
        // Add a loop edge hub <-> checkpoint; still solvable.
        var edges = new java.util.ArrayList<>(graph.edges());
        edges.add(new GraphEdge(1, 3, EdgeType.LOOP, null));
        ProgressionGraph withLoop = new ProgressionGraph(graph.nodes(), edges, 0, 4);
        GraphValidator.validateOrThrow(withLoop);
        assertTrue(GraphValidator.isSolvable(withLoop));
    }
}
