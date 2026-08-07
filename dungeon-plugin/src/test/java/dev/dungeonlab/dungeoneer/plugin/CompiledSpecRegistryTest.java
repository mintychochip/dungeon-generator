package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.compiled.Vocabulary;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompiledSpecRegistryTest {
    private final CompiledSpecRegistry registry = new CompiledSpecRegistry(
            getClass().getClassLoader(),
            Vocabulary.from(getClass().getResourceAsStream("/vocab.json")));

    @Test
    void discoversCompiledResources() {
        List<String> names = registry.names();
        assertTrue(names.contains("classic_param"), names.toString());
        assertTrue(names.contains("tower_of_trials"), names.toString());
    }

    @Test
    void loadsBothModes() {
        assertEquals(LoadedSpec.Mode.PARAMETER, registry.load("classic_param").mode());
        assertEquals(LoadedSpec.Mode.EXPLICIT, registry.load("tower_of_trials").mode());
    }
}
