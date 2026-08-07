package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.GraphValidator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplicitGraphBuilderTest {
    private static LoadedSpec.Explicit explicit(List<LoadedSpec.Node> nodes,
                                                List<LoadedSpec.Edge> edges) {
        return new LoadedSpec.Explicit(DungeonConfig.defaults(), nodes, edges, Map.of());
    }

    @Test
    void buildsSolvableAuthoredSpineAndUsesAuthoredArchetype() {
        LoadedSpec.Explicit spec = explicit(
                List.of(
                        new LoadedSpec.Node(0, "entrance", 0, "entrance_hall", null, null),
                        new LoadedSpec.Node(1, "hub", 0, "hub_hall", null, null),
                        new LoadedSpec.Node(2, "miniboss", 0, "miniboss_chamber", null, "key_miniboss"),
                        new LoadedSpec.Node(3, "boss", 0, "boss_arena", null, null)),
                List.of(
                        new LoadedSpec.Edge(0, 1, "path", null),
                        new LoadedSpec.Edge(1, 2, "path", null),
                        new LoadedSpec.Edge(2, 3, "locked", "key_miniboss")));

        ExplicitGraphBuilder.Built built = new ExplicitGraphBuilder().build(spec, spec.config().styleMix());
        GraphValidator.validateOrThrow(built.graph());
        assertTrue(GraphValidator.isSolvable(built.graph()));
        assertEquals(4, built.graph().nodes().size());
        assertEquals(Archetype.BOSS_ARENA, built.archetypes().get(3));
        assertEquals(2, built.graph().node(2).depth());
    }

    @Test
    void rejectsSparseIdsBeforeProgressionGraphIndexing() {
        LoadedSpec.Explicit spec = explicit(
                List.of(new LoadedSpec.Node(1, "entrance", 0, null, null, null),
                        new LoadedSpec.Node(3, "boss", 0, null, null, null)),
                List.of(new LoadedSpec.Edge(1, 3, "path", null)));
        assertThrows(IllegalArgumentException.class,
                () -> new ExplicitGraphBuilder().build(spec, spec.config().styleMix()));
    }

    @Test
    void rejectsMissingBossAndUnsolvableLock() {
        LoadedSpec.Explicit missingBoss = explicit(
                List.of(new LoadedSpec.Node(0, "entrance", 0, null, null, null),
                        new LoadedSpec.Node(1, "hub", 0, null, null, null)),
                List.of(new LoadedSpec.Edge(0, 1, "path", null)));
        assertThrows(IllegalArgumentException.class,
                () -> new ExplicitGraphBuilder().build(missingBoss, missingBoss.config().styleMix()));

        LoadedSpec.Explicit noKey = explicit(
                List.of(new LoadedSpec.Node(0, "entrance", 0, null, null, null),
                        new LoadedSpec.Node(1, "boss", 0, null, null, null)),
                List.of(new LoadedSpec.Edge(0, 1, "locked", "missing")));
        assertThrows(IllegalStateException.class,
                () -> new ExplicitGraphBuilder().build(noKey, noKey.config().styleMix()));
    }
}
