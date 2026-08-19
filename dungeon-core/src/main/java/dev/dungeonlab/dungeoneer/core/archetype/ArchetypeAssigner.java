package dev.dungeonlab.dungeoneer.core.archetype;

import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Picks one {@link Archetype} per graph node. Single-candidate roles are
 * fixed; multi-candidate roles (combat, treasure, cavern, secret) roll among
 * their candidates weighted by the configured {@link StyleMix}, so the
 * structured/vertical/cavern flavor of flexible rooms follows the mix.
 * Flexible candidates that have zero weight fall back to structured so every
 * legal assignment is always possible. Deterministic for a given
 * {@link Random}.
 */
public final class ArchetypeAssigner {

    private static final Map<Role, List<Archetype>> CANDIDATES = new HashMap<>();

    static {
        CANDIDATES.put(Role.ENTRANCE, List.of(Archetype.ENTRANCE_HALL));
        CANDIDATES.put(Role.HUB, List.of(Archetype.HUB_HALL, Archetype.ATRIUM));
        CANDIDATES.put(Role.MINIBOSS, List.of(Archetype.MINIBOSS_CHAMBER));
        CANDIDATES.put(Role.CHECKPOINT, List.of(Archetype.CHECKPOINT_HALL, Archetype.STAIR_WELL));
        CANDIDATES.put(Role.BOSS, List.of(Archetype.BOSS_ARENA));
        CANDIDATES.put(Role.PUZZLE, List.of(Archetype.PUZZLE_HALL));
        CANDIDATES.put(Role.COMBAT, List.of(Archetype.COMBAT_HALL, Archetype.ARENA,
                Archetype.CRYPT_HALL, Archetype.CAVERN_ARENA, Archetype.STAIR_WELL));
        CANDIDATES.put(Role.TREASURE, List.of(Archetype.TREASURE_VAULT, Archetype.BURIED_CACHE));
        CANDIDATES.put(Role.CAVERN, List.of(Archetype.CAVERN_CLUSTER, Archetype.CAVERN_ARENA));
        CANDIDATES.put(Role.SECRET, List.of(Archetype.SECRET_ALCOVE, Archetype.CAVERN_NOOK));
    }

    private final Random random;
    private final StyleMix styleMix;

    public ArchetypeAssigner(Random random, StyleMix styleMix) {
        this.random = random;
        this.styleMix = styleMix;
    }

    public Map<Integer, Archetype> assign(ProgressionGraph graph) {
        Map<Integer, Archetype> result = new HashMap<>();
        for (GraphNode node : graph.nodes()) {
            result.put(node.id(), pickFor(node.role()));
        }
        return result;
    }

    private Archetype pickFor(Role role) {
        List<Archetype> candidates = CANDIDATES.get(role);
        List<Archetype> weighted = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        for (Archetype archetype : candidates) {
            double weight = weightFor(archetype.category());
            if (weight > 0) {
                weighted.add(archetype);
                weights.add(weight);
            }
        }
        if (weighted.isEmpty()) {
            // All category weights are zero except vertical; fall back to the
            // first structured candidate so assignment always succeeds.
            return candidates.stream()
                    .filter(a -> a.category() == ArchetypeCategory.STRUCTURED)
                    .findFirst()
                    .orElse(candidates.get(0));
        }
        double total = weights.stream().mapToDouble(Double::doubleValue).sum();
        double roll = random.nextDouble() * total;
        for (int i = 0; i < weighted.size(); i++) {
            roll -= weights.get(i);
            if (roll <= 0) {
                return weighted.get(i);
            }
        }
        return weighted.get(weighted.size() - 1);
    }

    private double weightFor(ArchetypeCategory category) {
        return switch (category) {
            case STRUCTURED -> styleMix.structured();
            case VERTICAL -> styleMix.vertical();
            case CAVERN -> styleMix.cavern();
        };
    }
}
