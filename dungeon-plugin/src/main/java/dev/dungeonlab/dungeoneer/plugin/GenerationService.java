package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.generator.DungeonGenerator;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs pure generation off-thread with one validated authored tileset. */
public final class GenerationService implements AutoCloseable {

    private final DungeonGenerator generator;
    private final TileCatalog catalog;
    private final ExecutorService executor;

    public GenerationService(TileCatalog catalog) {
        this(new DungeonGenerator(), Objects.requireNonNull(catalog, "catalog"),
                Executors.newSingleThreadExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "dungeoneer-generation");
                    thread.setDaemon(true);
                    return thread;
                }));
    }

    GenerationService(DungeonGenerator generator, TileCatalog catalog, ExecutorService executor) {
        this.generator = generator;
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.executor = executor;
    }

    public CompletableFuture<DungeonSpec> generate(DungeonConfig config) {
        DungeonConfig validated = config.validate(); // fail fast, before any worker is used
        return CompletableFuture.supplyAsync(() -> generator.generate(validated, catalog), executor);
    }

    public CompletableFuture<DungeonSpec> generate(LoadedSpec spec) {
        return CompletableFuture.supplyAsync(() -> generator.generate(spec, catalog), executor);
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
