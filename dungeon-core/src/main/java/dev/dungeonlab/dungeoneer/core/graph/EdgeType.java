package dev.dungeonlab.dungeoneer.core.graph;

/** How an edge participates in progression. */
public enum EdgeType {
    /** Normal progression path. */
    PATH,
    /** Extra connectivity among unlocked areas; never bypasses a lock. */
    LOOP,
    /** Back-route toward earlier areas. */
    SHORTCUT,
    /** Requires {@code requiredKey} to cross. */
    LOCKED
}
