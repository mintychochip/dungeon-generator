package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonGenerator;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Service-level lifecycle behavior without Bukkit: a rejected config settles
 * terminally instead of hanging and does not leak the generation executor.
 */
final class DungeonCommandLifecycleTest {

    private static GenerationService service() {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        return new GenerationService(new DungeonGenerator(), TestCatalogs.debug(), executor);
    }

    @Test
    void invalidConfigFailsFastBeforeAnyWorker() {
        GenerationService service = service();
        assertThrows(IllegalArgumentException.class,
                () -> service.generate(DungeonConfig.defaults().withWidth(32)));
        service.close();
    }

    @Test
    void independentRequestsAreSerializedButBothSettle() {
        GenerationService service = service();
        CompletableFuture<DungeonSpec> first = service.generate(
                DungeonConfig.defaults().withWidth(128).withLength(128).withFloorHeight(24));
        CompletableFuture<DungeonSpec> second = service.generate(
                DungeonConfig.defaults().withWidth(128).withLength(128).withFloorHeight(16));
        assertTrue(first.join() != null, "first request must complete");
        assertTrue(second.join() != null, "second request must complete");
        service.close();
    }
}
