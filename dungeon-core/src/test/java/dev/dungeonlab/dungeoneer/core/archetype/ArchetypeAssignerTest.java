package dev.dungeonlab.dungeoneer.core.archetype;

import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ArchetypeAssignerTest {

    private static final Map<Role, Set<Archetype>> LEGAL = Map.of(
            Role.ENTRANCE, Set.of(Archetype.ENTRANCE_HALL),
            Role.HUB, Set.of(Archetype.HUB_HALL, Archetype.ATRIUM),
            Role.MINIBOSS, Set.of(Archetype.MINIBOSS_CHAMBER),
            Role.CHECKPOINT, Set.of(Archetype.CHECKPOINT_HALL, Archetype.STAIR_WELL),
            Role.BOSS, Set.of(Archetype.BOSS_ARENA),
            Role.PUZZLE, Set.of(Archetype.PUZZLE_HALL),
            Role.SECRET, Set.of(Archetype.SECRET_ALCOVE, Archetype.CAVERN_NOOK),
            Role.COMBAT, Set.of(Archetype.COMBAT_HALL, Archetype.ARENA, Archetype.CRYPT_HALL,
                    Archetype.CAVERN_ARENA, Archetype.STAIR_WELL),
            Role.TREASURE, Set.of(Archetype.TREASURE_VAULT, Archetype.BURIED_CACHE),
            Role.CAVERN, Set.of(Archetype.CAVERN_CLUSTER, Archetype.CAVERN_ARENA));

    private static ProgressionGraph graph(long seed, int budget) {
        return new ProgressionGraphGenerator(new Random(seed), budget, 1).generate();
    }

    @Test
    void assignmentsAreLegalForEveryRoleAcrossSeeds() {
        for (long seed = 0; seed < 50; seed++) {
            final long s = seed;
            ProgressionGraph graph = graph(seed, 14);
            Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                    new Random(seed), StyleMix.DEFAULT).assign(graph);
            assertEquals(graph.nodes().size(), assigned.size(), "every node gets an archetype");
            graph.nodes().forEach(node -> {
                Archetype archetype = assigned.get(node.id());
                assertTrue(LEGAL.get(node.role()).contains(archetype),
                        "seed=" + s + " role=" + node.role() + " got illegal " + archetype);
            });
        }
    }

    @Test
    void fixedRolesAlwaysGetTheirArchetype() {
        for (long seed = 0; seed < 30; seed++) {
            ProgressionGraph graph = graph(seed, 16);
            Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                    new Random(seed), StyleMix.DEFAULT).assign(graph);
            graph.nodes().forEach(node -> {
                Set<Archetype> legal = LEGAL.get(node.role());
                if (legal.size() == 1) {
                    assertEquals(legal.iterator().next(), assigned.get(node.id()));
                }
            });
        }
    }

    @Test
    void deterministicPerSeed() {
        ProgressionGraph graph = graph(123, 14);
        Map<Integer, Archetype> a = new ArchetypeAssigner(new Random(99), StyleMix.DEFAULT).assign(graph);
        Map<Integer, Archetype> b = new ArchetypeAssigner(new Random(99), StyleMix.DEFAULT).assign(graph);
        assertEquals(a, b);
    }

    @Test
    void zeroCavernWeightProducesNoCavernFlavoredCombatOrTreasure() {
        StyleMix noCavern = new StyleMix(0.8, 0.2, 0.0);
        for (long seed = 0; seed < 40; seed++) {
            final long s = seed;
            ProgressionGraph graph = graph(seed, 16);
            Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                    new Random(seed), noCavern).assign(graph);
            graph.nodes().stream()
                    .filter(n -> n.role() == Role.COMBAT || n.role() == Role.TREASURE
                            || n.role() == Role.SECRET)
                    .forEach(n -> assertTrue(
                            assigned.get(n.id()).category() != ArchetypeCategory.CAVERN,
                            "seed=" + s + " cavern-flavored archetype with zero cavern weight"));
        }
    }

    @Test
    void highCavernWeightEventuallyFlavorsFlexibleRooms() {
        StyleMix heavyCavern = new StyleMix(0.4, 0.2, 0.4);
        boolean anyCavernCombat = false;
        for (long seed = 0; seed < 100 && !anyCavernCombat; seed++) {
            ProgressionGraph graph = graph(seed, 18);
            Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                    new Random(seed), heavyCavern).assign(graph);
            anyCavernCombat = graph.nodes().stream()
                    .filter(n -> n.role() == Role.COMBAT)
                    .anyMatch(n -> assigned.get(n.id()).category() == ArchetypeCategory.CAVERN);
        }
        assertTrue(anyCavernCombat, "cavern-flavored combat rooms should appear with 40% cavern mix");
    }

    @Test
    void verticalMixAssignsVerticalArchetypes() {
        StyleMix allVertical = new StyleMix(0.0, 1.0, 0.0);
        boolean anyVertical = false;
        for (long seed = 0; seed < 40 && !anyVertical; seed++) {
            ProgressionGraph graph = graph(seed, 16);
            Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                    new Random(seed), allVertical).assign(graph);
            anyVertical = assigned.values().stream()
                    .anyMatch(archetype -> archetype.category() == ArchetypeCategory.VERTICAL);
        }
        assertTrue(anyVertical, "vertical mix must pick a VERTICAL archetype");
    }

    @Test
    void rejectsZeroWeightMixWithoutFallback() {
        // A style mix with structured=0 and cavern=0 leaves combat/treasure
        // candidates empty only if both are zero; the assigner must still
        // produce a legal assignment (falls back to structured).
        StyleMix allVertical = new StyleMix(0.0, 1.0, 0.0);
        ProgressionGraph graph = graph(5, 12);
        Map<Integer, Archetype> assigned = new ArchetypeAssigner(
                new Random(5), allVertical).assign(graph);
        graph.nodes().forEach(node ->
                assertTrue(LEGAL.get(node.role()).contains(assigned.get(node.id()))));
    }
}
