package dev.dungeonlab.dungeoneer.core.graph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable progression graph: nodes with roles, typed edges, and derived
 * indices (adjacency, key sources). Movement is bidirectional.
 *
 * <p>Node ids must be dense {@code 0..n-1}; the constructor validates this,
 * the entrance/boss indices, and edge endpoints. Adjacency is immutable.
 */
public final class ProgressionGraph {

    private final List<GraphNode> nodes;
    private final List<GraphEdge> edges;
    private final int entranceId;
    private final int bossId;
    private final Map<Integer, List<GraphEdge>> adjacency;
    private final Map<Integer, String> keySources;

    public ProgressionGraph(List<GraphNode> nodes, List<GraphEdge> edges,
                            int entranceId, int bossId) {
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);

        Set<Integer> seen = new HashSet<>();
        for (int index = 0; index < this.nodes.size(); index++) {
            GraphNode node = this.nodes.get(index);
            if (node == null) {
                throw new IllegalStateException("node " + index + " must not be null");
            }
            int id = node.id();
            if (id != index || !seen.add(id)) {
                throw new IllegalStateException(
                        "node ids must be dense 0..n-1; expected " + index + ", got " + id);
            }
        }
        this.entranceId = entranceId;
        this.bossId = bossId;
        checkIndex("entrance", entranceId, this.nodes.size());
        checkIndex("boss", bossId, this.nodes.size());

        Map<Integer, List<GraphEdge>> adj = new HashMap<>();
        for (GraphNode node : this.nodes) {
            adj.put(node.id(), new ArrayList<>());
        }
        for (GraphEdge edge : this.edges) {
            if (edge == null) {
                throw new IllegalStateException("edge must not be null");
            }
            if (edge.type() == null) {
                throw new IllegalStateException("edge type must not be null");
            }
            if (edge.from() < 0 || edge.from() >= this.nodes.size()
                    || edge.to() < 0 || edge.to() >= this.nodes.size()) {
                throw new IllegalStateException(
                        "edge " + edge.from() + "->" + edge.to() + " references an unknown node");
            }
            adj.get(edge.from()).add(edge);
            adj.get(edge.to()).add(new GraphEdge(edge.to(), edge.from(), edge.type(), edge.requiredKey()));
        }
        Map<Integer, List<GraphEdge>> immutable = new HashMap<>();
        for (Map.Entry<Integer, List<GraphEdge>> entry : adj.entrySet()) {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.adjacency = Map.copyOf(immutable);

        Map<Integer, String> keys = new HashMap<>();
        for (GraphNode node : this.nodes) {
            if (node.keyId() != null) {
                keys.put(node.id(), node.keyId());
            }
        }
        this.keySources = Map.copyOf(keys);
    }

    public List<GraphNode> nodes() {
        return nodes;
    }

    public List<GraphEdge> edges() {
        return edges;
    }

    public int entranceId() {
        return entranceId;
    }

    public int bossId() {
        return bossId;
    }

    public GraphNode node(int id) {
        return nodes.get(id);
    }

    /** Bidirectional adjacency: node id -> edges outward from it. Never mutable. */
    public Map<Integer, List<GraphEdge>> adjacency() {
        return adjacency;
    }

    /** Node id -> key id produced there (miniboss/puzzle rooms). */
    public Map<Integer, String> keySources() {
        return keySources;
    }

    private static void checkIndex(String what, int id, int size) {
        if (id < 0 || id >= size) {
            throw new IllegalStateException(
                    what + " id " + id + " outside node range 0.." + (size - 1));
        }
    }
}
