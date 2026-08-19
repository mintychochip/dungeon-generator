package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.compiled.Vocabulary;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationType;
import dev.dungeonlab.dungeoneer.core.generator.DungeonGenerator;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompiledSpecGenerationTest {
    private final CompiledSpecRegistry registry = new CompiledSpecRegistry(
            getClass().getClassLoader(),
            Vocabulary.from(getClass().getResourceAsStream("/vocab.json")));

    @Test
    void parameterAndExplicitResourcesGenerateDeterministically() {
        DungeonGenerator generator = new DungeonGenerator();
        LoadedSpec parameter = registry.load("classic_param");
        LoadedSpec explicit = registry.load("tower_of_trials");

        DungeonSpec parameterA = generator.generate(parameter, TestCatalogs.debug());
        DungeonSpec parameterB = generator.generate(parameter, TestCatalogs.debug());
        DungeonSpec explicitA = generator.generate(explicit, TestCatalogs.debug());
        DungeonSpec explicitB = generator.generate(explicit, TestCatalogs.debug());

        assertTrue(parameterA.blueprint().nonAirCount() > 0);
        assertTrue(explicitA.blueprint().nonAirCount() > 0);
        assertEquals(parameterA.blueprint().contentHash(), parameterB.blueprint().contentHash());
        assertEquals(explicitA.blueprint().contentHash(), explicitB.blueprint().contentHash());
        assertTrue(explicitA.decorations().ofType(DecorationType.SPAWNER).stream()
                .anyMatch(entry -> "wither_skeleton".equals(entry.data().get("entity"))));
        assertTrue(explicitA.decorations().ofType(DecorationType.LOOT_CHEST).stream()
                .anyMatch(entry -> "dungeoneer/boss".equals(entry.data().get("loot_table"))));
        assertEquals(2, explicitA.config().floors());
        assertTrue(explicitA.floorPlan().tiles().stream()
                .anyMatch(tile -> "boss_arena".equals(tile.tile().id())));
        assertTrue(explicitA.floorPlan().tiles().stream()
                .anyMatch(tile -> "entrance_hall".equals(tile.tile().id())));
        assertTrue(parameterA.floorPlan().tiles().stream().map(tile -> tile.tile().id()).distinct().count() > 1,
                "parameter dungeon must pick more than one structure tile");
    }
}
