package dev.dungeonlab.dungeoneer.core.graph;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/** Structural checks and key-aware solvability for progression graphs. */
public final class GraphValidator {

    private GraphValidator() {
    }

    /** Throws {@link IllegalStateException} describing the first violation. */
    public static void validateOrThrow(ProgressionGraph graph) {
        if (graph.nodes().isEmpty()) {
            throw new IllegalStateException("graph has no nodes");
        }
        int entrances = 0;
        int bosses = 0;
        for (GraphNode node : graph.nodes()) {
            if (node.role() == Role.ENTRANCE) entrances++;
            if (node.role() == Role.BOSS) bosses++;
        }
        if (entrances != 1) {
            throw new IllegalStateException("expected exactly 1 entrance, got " + entrances);
        }
        if (bosses != 1) {
            throw new IllegalStateException("expected exactly 1 boss, got " + bosses);
        }
        if (graph.node(graph.entranceId()).role() != Role.ENTRANCE) {
            throw new IllegalStateException("entranceId does not point at the entrance node");
        }
        if (graph.node(graph.bossId()).role() != Role.BOSS) {
            throw new IllegalStateException("bossId does not point at the boss node");
        }
        Set<String> producedKeys = new HashSet<>(graph.keySources().values());
        for (GraphEdge edge : graph.edges()) {
            if (edge.type() == EdgeType.LOCKED && !producedKeys.contains(edge.requiredKey())) {
                throw new IllegalStateException(
                        "locked edge " + edge.from() + "->" + edge.to()
                                + " requires unproduced key " + edge.requiredKey());
            }
        }
        if (!allNodesReachableIgnoringLocks(graph)) {
            throw new IllegalStateException("some nodes are physically unreachable");
        }
        if (!isSolvable(graph)) {
            throw new IllegalStateException(
                    "graph is not solvable: a key required by a locked edge cannot be "
                            + "reached before that edge (boss " + graph.bossId() + " unreachable)");
        }
    }

    /**
     * Key-aware reachability: BFS from the entrance, collecting keys as key
     * nodes are reached, restarting the sweep whenever a new key is gained.
     * Solvable iff the boss is reached. Movement follows each adjacency edge
     * (the graph is bidirectional), so a free parallel path between two nodes
     * remains traversable even when a locked sibling requires a key.
     */
    public static boolean isSolvable(ProgressionGraph graph) {
        Set<String> keys = new HashSet<>();
        boolean[] visited = new boolean[graph.nodes().size()];
        boolean gainedKey = true;
        while (gainedKey) {
            gainedKey = false;
            Arrays.fill(visited, false);
            Deque<Integer> queue = new ArrayDeque<>();
            queue.add(graph.entranceId());
            visited[graph.entranceId()] = true;
            while (!queue.isEmpty()) {
                int current = queue.poll();
                String key = graph.keySources().get(current);
                if (key != null && keys.add(key)) {
                    gainedKey = true;
                }
                for (GraphEdge edge : graph.adjacency().get(current)) {
                    if (edge.type() == EdgeType.LOCKED && !keys.contains(edge.requiredKey())) {
                        continue;
                    }
                    if (!visited[edge.to()]) {
                        visited[edge.to()] = true;
                        queue.add(edge.to());
                    }
                }
            }
            if (visited[graph.bossId()]) {
                return true;
            }
        }
        return visited[graph.bossId()];
    }

    private static boolean allNodesReachableIgnoringLocks(ProgressionGraph graph) {
        boolean[] visited = new boolean[graph.nodes().size()];
        Deque<Integer> queue = new ArrayDeque<>();
        queue.add(graph.entranceId());
        visited[graph.entranceId()] = true;
        int count = 1;
        while (!queue.isEmpty()) {
            int current = queue.poll();
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (!visited[edge.to()]) {
                    visited[edge.to()] = true;
                    queue.add(edge.to());
                    count++;
                }
            }
        }
        return count == graph.nodes().size();
    }
}
