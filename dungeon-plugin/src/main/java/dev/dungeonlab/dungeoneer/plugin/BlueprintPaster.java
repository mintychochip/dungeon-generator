package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

/** Writes a generated blueprint only from bounded synchronous scheduler batches. */
public final class BlueprintPaster {

    private final BlockKindMapper mapper;

    public BlueprintPaster(BlockKindMapper mapper) {
        this.mapper = mapper;
    }

    public BukkitTask paste(JavaPlugin plugin, World world, Location origin,
                            Blueprint blueprint, DecorationPlan decorations,
                            int blocksPerTick, Runnable onComplete) {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocksPerTick must be >= 1");
        PasteCursor cursor = new PasteCursor(blueprint, decorations);
        BukkitTask[] taskHolder = new BukkitTask[1];
        taskHolder[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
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
        }, 1L, 1L);
        return taskHolder[0];
    }
}
