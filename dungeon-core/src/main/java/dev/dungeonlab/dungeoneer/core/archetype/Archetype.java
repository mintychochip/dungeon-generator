package dev.dungeonlab.dungeoneer.core.archetype;

/**
 * Room archetypes — the modular "tileset" of the dungeon. Each archetype
 * knows its style category, a relative area factor (vs. a standard room) and
 * a height factor used by the spatial planner.
 */
public enum Archetype {

    ENTRANCE_HALL(ArchetypeCategory.STRUCTURED, 0.9, 1.0),
    HUB_HALL(ArchetypeCategory.STRUCTURED, 1.2, 1.2),
    COMBAT_HALL(ArchetypeCategory.STRUCTURED, 1.0, 1.0),
    ARENA(ArchetypeCategory.STRUCTURED, 1.4, 1.3),
    CRYPT_HALL(ArchetypeCategory.STRUCTURED, 1.1, 1.0),
    MINIBOSS_CHAMBER(ArchetypeCategory.STRUCTURED, 1.2, 1.2),
    BOSS_ARENA(ArchetypeCategory.STRUCTURED, 1.8, 1.5),
    CHECKPOINT_HALL(ArchetypeCategory.STRUCTURED, 0.8, 0.9),
    PUZZLE_HALL(ArchetypeCategory.STRUCTURED, 1.0, 1.0),
    TREASURE_VAULT(ArchetypeCategory.STRUCTURED, 0.6, 0.8),
    SECRET_ALCOVE(ArchetypeCategory.STRUCTURED, 0.4, 0.8),

    CAVERN_CLUSTER(ArchetypeCategory.CAVERN, 1.5, 1.1),
    CAVERN_ARENA(ArchetypeCategory.CAVERN, 1.3, 1.2),
    BURIED_CACHE(ArchetypeCategory.CAVERN, 0.6, 0.8),
    CAVERN_NOOK(ArchetypeCategory.CAVERN, 0.4, 0.8),

    ATRIUM(ArchetypeCategory.VERTICAL, 1.4, 1.8),
    STAIR_WELL(ArchetypeCategory.VERTICAL, 0.7, 2.0);

    private final ArchetypeCategory category;
    private final double areaFactor;
    private final double heightFactor;

    Archetype(ArchetypeCategory category, double areaFactor, double heightFactor) {
        this.category = category;
        this.areaFactor = areaFactor;
        this.heightFactor = heightFactor;
    }

    public ArchetypeCategory category() {
        return category;
    }

    public double areaFactor() {
        return areaFactor;
    }

    public double heightFactor() {
        return heightFactor;
    }
}
