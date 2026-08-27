package dev.dungeonlab.dungeoneer.core.graph;

/**
 * Directed graph edge; treated as bidirectional for movement. Locked edges
 * require {@code requiredKey} in either direction.
 */
public record GraphEdge(int from, int to, EdgeType type, String requiredKey) {

    public GraphEdge {
        if (from < 0 || to < 0) {
            throw new IllegalArgumentException("edge endpoints must be >= 0");
        }
        if (from == to) {
            throw new IllegalArgumentException("self-edge not allowed: " + from);
        }
        if (type == null) {
            throw new IllegalArgumentException("edge type must not be null");
        }
        if (type == EdgeType.LOCKED && (requiredKey == null || requiredKey.isBlank())) {
            throw new IllegalArgumentException("locked edge requires a key id");
        }
        if (type != EdgeType.LOCKED && requiredKey != null) {
            throw new IllegalArgumentException("non-locked edge must not set a requiredKey");
        }
    }
}
