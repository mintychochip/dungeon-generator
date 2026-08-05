package dev.dungeonlab.dungeoneer.core.graph;

/**
 * One room slot. {@code depth} is the distance along the main progression
 * path (used for difficulty/loot scaling); {@code floor} is the tower level
 * (0 = ground floor). {@code keyId} is non-null when this node yields a key
 * (miniboss/puzzle rooms).
 */
public record GraphNode(int id, Role role, int depth, int floor, String keyId) {

    public GraphNode {
        if (id < 0) {
            throw new IllegalArgumentException("node id must be >= 0: " + id);
        }
        if (floor < 0) {
            throw new IllegalArgumentException("floor must be >= 0: " + floor);
        }
        if (role == null) {
            throw new IllegalArgumentException("role must not be null");
        }
    }
}
