package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Owns one asynchronous generation + paste pipeline: acquire once, run
 * structure preflight before any world mutation, paste infrastructure,
 * structures, decorations, then apply content and register the dungeon. One
 * completion future and one terminal error path; cancellation stops pending
 * stages.
 */
public final class DungeonPasteJob {

    private final DungeoneerPlugin plugin;
    private final GenerationService generation;
    private final BlueprintPaster infrastructure;
    private final StructurePaster structures;
    private final DecorationPaster decorations;
    private final DungeonContentApplier content;
    private final DungeonRegistry registry;
    private final AtomicReference<BukkitTask> activeTask = new AtomicReference<>();
    private final CompletableFuture<Void> finished = new CompletableFuture<>();
    private volatile boolean cancelled;

    public DungeonPasteJob(DungeoneerPlugin plugin, GenerationService generation,
                           BlueprintPaster infrastructure, StructurePaster structures,
                           DecorationPaster decorations, DungeonContentApplier content,
                           DungeonRegistry registry) {
        this.plugin = plugin;
        this.generation = generation;
        this.infrastructure = infrastructure;
        this.structures = structures;
        this.decorations = decorations;
        this.content = content;
        this.registry = registry;
    }

    public CompletableFuture<Void> start(Location origin, CompletableFuture<DungeonSpec> generationFuture) {
        generationFuture.whenComplete((spec, error) -> {
            if (error != null) {
                finishError(error);
                return;
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (cancelled) {
                    finishCancelled();
                    return;
                }
                try {
                    structures.preflight(plugin, spec, plugin.settings().blocksPerTick());
                } catch (Throwable failure) {
                    finishError(failure);
                    return;
                }
                pasteInfrastructure(origin, spec);
            });
        });
        return finished;
    }

    private void pasteInfrastructure(Location origin, DungeonSpec spec) {
        BukkitTask task = infrastructure.paste(plugin, origin.getWorld(), origin, spec.blueprint(),
                plugin.settings().blocksPerTick(),
                () -> pasteStructures(origin, spec),
                this::finishError);
        activeTask.set(task);
    }

    private void pasteStructures(Location origin, DungeonSpec spec) {
        if (cancelled) {
            finishCancelled();
            return;
        }
        BukkitTask task = structures.paste(plugin, origin.getWorld(), origin, spec,
                plugin.settings().blocksPerTick(),
                () -> pasteDecorations(origin, spec),
                this::finishError);
        activeTask.set(task);
    }

    private void pasteDecorations(Location origin, DungeonSpec spec) {
        if (cancelled) {
            finishCancelled();
            return;
        }
        BukkitTask task = decorations.paste(plugin, origin.getWorld(), origin, spec.decorations(),
                plugin.settings().blocksPerTick(),
                () -> finishContent(origin, spec),
                this::finishError);
        activeTask.set(task);
    }

    private void finishContent(Location origin, DungeonSpec spec) {
        if (cancelled) {
            finishCancelled();
            return;
        }
        try {
            content.apply(origin.getWorld(), origin, spec.decorations());
            registry.register(spec, origin);
            finishSuccess();
        } catch (Throwable failure) {
            finishError(failure);
        }
    }

    public void cancel() {
        cancelled = true;
        cancelActiveTask();
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean isFinished() {
        return finished.isDone();
    }

    public String summary() {
        DungeonSpec spec = registry.active().map(entry -> entry.spec()).orElse(null);
        if (spec == null) return "no dungeon registered";
        return spec.graph().nodes().size() + " tiles, "
                + spec.graph().edges().size() + " connections.";
    }

    private void finishError(Throwable error) {
        if (finished.isDone()) return;
        cancelled = true;
        cancelActiveTask();
        finished.completeExceptionally(error);
    }

    private void finishCancelled() {
        if (finished.isDone()) return;
        cancelled = true;
        cancelActiveTask();
        finished.complete(null);
    }

    private void finishSuccess() {
        if (finished.isDone()) return;
        cancelled = false;
        finished.complete(null);
    }

    private void cancelActiveTask() {
        BukkitTask task = activeTask.getAndSet(null);
        if (task != null) task.cancel();
    }
}
