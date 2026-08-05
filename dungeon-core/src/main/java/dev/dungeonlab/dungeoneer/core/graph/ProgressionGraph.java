package dev.dungeonlab.dungeoneer.core.graph;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable progression graph: nodes with roles, typed edges, and derived
 * indices (adjacency, key sources). Movement is bidirectional.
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
        this.entranceId = entranceId;
        this.bossId = bossId;

        Map<Integer, List<GraphEdge>> adj = new HashMap<>();
        for (GraphNode node : this.nodes) {
            adj.put(node.id(), new ArrayList<>());
        }
        for (GraphEdge edge : this.edges) {
            Objects.requireNonNull(adj.get(edge.from()), "edge from unknown node " + edge.from());
            Objects.requireNonNull(adj.get(edge.to()), "edge to unknown node " + edge.to());
            adj.get(edge.from()).add(edge);
            adj.get(edge.to()).add(new GraphEdge(edge.to(), edge.from(), edge.type(), edge.requiredKey()));
        }
        this.adjacency = adj;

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

    /** Bidirectional adjacency: node id -> edges outward from it. */
    public Map<Integer, List<GraphEdge>> adjacency() {
        return adjacency;
    }

    /** Node id -> key id produced there (miniboss/puzzle rooms). */
    public Map<Integer, String> keySources() {
        return keySources;
    }
}
