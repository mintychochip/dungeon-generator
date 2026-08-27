package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.function.Consumer;

/** Writes generated corridor and shaft infrastructure in bounded batches. */
public final class BlueprintPaster {

    private final BlockKindMapper mapper;

    public BlueprintPaster(BlockKindMapper mapper) {
        this.mapper = mapper;
    }

    public BukkitTask paste(JavaPlugin plugin, World world, Location origin,
                            Blueprint blueprint, int blocksPerTick, Runnable onComplete,
                            Consumer<Throwable> onError) {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocksPerTick must be >= 1");
        PasteCursor cursor = new PasteCursor(blueprint);
        BukkitTask[] taskHolder = new BukkitTask[1];
        taskHolder[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            try {
                List<PasteCell> batch = cursor.next(blocksPerTick);
                for (PasteCell cell : batch) {
                    Block block = world.getBlockAt(origin.getBlockX() + cell.x(),
                            origin.getBlockY() + cell.y(), origin.getBlockZ() + cell.z());
                    block.setBlockData(mapper.blockData(cell.kind()), false);
                }
                if (batch.size() < blocksPerTick) {
                    taskHolder[0].cancel();
                    onComplete.run();
                }
            } catch (Throwable failure) {
                taskHolder[0].cancel();
                onError.accept(failure);
            }
        }, 1L, 1L);
        return taskHolder[0];
    }
}
