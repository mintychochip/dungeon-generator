package dev.dungeonlab.dungeoneer.core.graph;

/** Named mission-graph templates (Dormans major-cycle types, simplified). */
public enum MissionGrammar {
    /** Linear spine; the gate key sits on the path to the lock. */
    GAUNTLET,
    /** High-degree hub with a key wing, a locked wing, and extra wings. */
    HUB_AND_WINGS,
    /** Two arcs leave the hub and merge before the gate lock. */
    SPLIT_MERGE
}
