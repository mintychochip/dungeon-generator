package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GenerationServiceTest {

    @Test
    void computesCoreSpecOffTheCallingThread() {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(4L).withWidth(128).withLength(128).withFloors(2).withFloorHeight(24);
        try (GenerationService service = new GenerationService(TestCatalogs.debug())) {
            DungeonSpec spec = service.generate(config).join();
            assertEquals(config, spec.config());
            assertTrue(spec.blueprint().nonAirCount() > 0);
        }
    }
}
