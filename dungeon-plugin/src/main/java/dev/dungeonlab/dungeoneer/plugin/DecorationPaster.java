package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.function.Consumer;

/** Writes generated socket and route decorations after authored structures exist. */
public final class DecorationPaster {
    private final BlockKindMapper mapper;

    public DecorationPaster(BlockKindMapper mapper) {
        this.mapper = mapper;
    }

    public BukkitTask paste(JavaPlugin plugin, World world, Location origin,
                            DecorationPlan decorations, int blocksPerTick,
                            Runnable onComplete, Consumer<Throwable> onError) {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocksPerTick must be >= 1");
        List<DecorationEntry> entries = decorations.entries();
        int perTick = Math.max(1, blocksPerTick);
        int[] index = {0};
        BukkitTask[] taskHolder = new BukkitTask[1];
        taskHolder[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            try {
                int end = Math.min(entries.size(), index[0] + perTick);
                while (index[0] < end) {
                    DecorationEntry entry = entries.get(index[0]++);
                    Block block = world.getBlockAt(origin.getBlockX() + entry.x(),
                            origin.getBlockY() + entry.y(), origin.getBlockZ() + entry.z());
                    block.setBlockData(mapper.blockData(entry.block()), false);
                }
                if (index[0] >= entries.size()) {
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
