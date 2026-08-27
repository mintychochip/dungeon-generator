package dev.dungeonlab.dungeoneer.core.graph;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Key-aware solvability across parallel edges and multi-key progressions. */
final class SolvabilityRegressionTest {

    @Test
    void parallelPathAndLockedEdgesStaySolvableViaThePath() {
        // entrance -> miniboss(key) -> boss, plus a locked shortcut
        // entrance -> boss. The lock must not prevent reaching the boss
        // through the free path.
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.MINIBOSS, 1, 0, "key_k"),
                new GraphNode(2, Role.BOSS, 2, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 1, EdgeType.PATH, null),
                new GraphEdge(1, 2, EdgeType.PATH, null),
                new GraphEdge(0, 2, EdgeType.LOCKED, "key_k"),
                new GraphEdge(1, 0, EdgeType.PATH, null));
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, 0, 2);
        assertTrue(GraphValidator.isSolvable(graph));
        GraphValidator.validateOrThrow(graph);
    }

    @Test
    void multiKeyProgressionNeedingALaterSweepIsSolvable() {
        // Two branches out of the entrance: one reaches the key node, the
        // other gates the boss behind a locked edge. A later sweep must
        // revisit the locked branch once the key is collected.
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.MINIBOSS, 1, 0, "key_k"),
                new GraphNode(2, Role.BOSS, 2, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 1, EdgeType.PATH, null),
                new GraphEdge(0, 2, EdgeType.LOCKED, "key_k"));
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, 0, 2);
        assertTrue(GraphValidator.isSolvable(graph));
        GraphValidator.validateOrThrow(graph);
    }

    @Test
    void unsolvableKeyBehindItsOwnLockIsStillRejected() {
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.MINIBOSS, 1, 0, "key_k"),
                new GraphNode(2, Role.BOSS, 2, 0, null));
        List<GraphEdge> edges = List.of(
                new GraphEdge(0, 2, EdgeType.LOCKED, "key_k"),
                new GraphEdge(2, 1, EdgeType.PATH, null),
                new GraphEdge(1, 2, EdgeType.PATH, null));
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, 0, 2);
        assertFalse(GraphValidator.isSolvable(graph));
    }
}
