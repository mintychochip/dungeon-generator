package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonGenerator;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs pure generation off-thread; callers schedule all world writes separately. */
public final class GenerationService implements AutoCloseable {

    private final DungeonGenerator generator;
    private final ExecutorService executor;

    public GenerationService() {
        this(new DungeonGenerator(), Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "dungeoneer-generation");
            thread.setDaemon(true);
            return thread;
        }));
    }

    GenerationService(DungeonGenerator generator, ExecutorService executor) {
        this.generator = generator;
        this.executor = executor;
    }

    public CompletableFuture<DungeonSpec> generate(DungeonConfig config) {
        return CompletableFuture.supplyAsync(() -> generator.generate(config), executor);
    }

    public CompletableFuture<DungeonSpec> generate(LoadedSpec spec) {
        return CompletableFuture.supplyAsync(() -> generator.generate(spec), executor);
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
