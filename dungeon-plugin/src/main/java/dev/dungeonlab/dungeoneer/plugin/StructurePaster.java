package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.tile.TileDefinition;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import dev.dungeonlab.dungeoneer.core.tile.TileRotation;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.structure.Structure;
import org.bukkit.structure.StructureManager;
import org.bukkit.util.BlockVector;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;

/** Places validated structure-NBT tiles after infrastructure and before decorators. */
public final class StructurePaster {
    private final Map<String, Structure> cache = new HashMap<>();

    /** Verifies NBT resources and dimensions before any world mutation. */
    public void preflight(JavaPlugin plugin, DungeonSpec spec, int blocksPerTick) {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocksPerTick must be >= 1");
        if (spec.config().floorHeight() < 1) {
            throw new IllegalStateException("floor height must be positive");
        }
        for (TilePlacement placement : spec.floorPlan().tiles()) {
            Structure structure = load(plugin, placement.tile());
            BlockVector size = structure.getSize();
            int width = placement.rotation().width(placement.tile().width(), placement.tile().length());
            int length = placement.rotation().length(placement.tile().width(), placement.tile().length());
            if (size.getBlockX() != width || size.getBlockY() != placement.tile().height()
                    || size.getBlockZ() != length) {
                throw new IllegalStateException("structure " + placement.tile().structure() + " has size "
                        + size.getBlockX() + "x" + size.getBlockY() + "x" + size.getBlockZ()
                        + "; manifest declares " + width + "x" + placement.tile().height() + "x" + length);
            }
            long volume = (long) size.getBlockX() * size.getBlockY() * size.getBlockZ();
            if (volume > blocksPerTick) {
                throw new IllegalStateException("structure " + placement.tile().structure()
                        + " has " + volume + " blocks, exceeding the per-tick paste budget "
                        + blocksPerTick + "; raise blocks-per-tick or enlarge the tile");
            }
        }
    }

    public BukkitTask paste(JavaPlugin plugin, World world, Location origin, DungeonSpec spec,
                            int blocksPerTick, Runnable onComplete, Consumer<Throwable> onError) {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocksPerTick must be >= 1");
        List<TilePlacement> placements = spec.floorPlan().tiles();
        int[] index = {0};
        BukkitTask[] taskHolder = new BukkitTask[1];
        taskHolder[0] = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            try {
                int end = Math.min(placements.size(), index[0] + Math.max(1, blocksPerTick));
                while (index[0] < end) {
                    TilePlacement placement = placements.get(index[0]++);
                    place(plugin, world, origin, placement, spec.config().floorHeight());
                }
                if (index[0] >= placements.size()) {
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

    private void place(JavaPlugin plugin, World world, Location origin,
                       TilePlacement placement, int floorHeight) {
        TileDefinition tile = placement.tile();
        Structure structure = load(plugin, tile);
        BlockVector size = structure.getSize();
        if (size.getBlockX() != tile.width()
                || size.getBlockY() != tile.height()
                || size.getBlockZ() != tile.length()) {
            throw new IllegalStateException("structure " + tile.structure() + " has size "
                    + size.getBlockX() + "x" + size.getBlockY() + "x" + size.getBlockZ()
                    + "; manifest declares " + tile.width() + "x" + tile.height() + "x" + tile.length());
        }
        Location target = new Location(world,
                origin.getBlockX() + placement.rect().x(),
                origin.getBlockY() + placement.baseY(floorHeight),
                origin.getBlockZ() + placement.rect().z());
        structure.place(target, false, rotation(placement.rotation()), Mirror.NONE,
                0, 1.0f, new Random(0x5EED_1234L ^ placement.nodeId()));
    }

    private Structure load(JavaPlugin plugin, TileDefinition tile) {
        Structure cached = cache.get(tile.structure());
        if (cached != null) return cached;
        try (InputStream input = plugin.getResource(tile.structure())) {
            if (input == null) throw new IllegalStateException(
                    "structure resource missing: " + tile.structure());
            StructureManager manager = plugin.getServer().getStructureManager();
            Structure loaded = manager.loadStructure(input);
            if (loaded == null) throw new IllegalStateException(
                    "structure resource produced no structure: " + tile.structure());
            cache.put(tile.structure(), loaded);
            return loaded;
        } catch (IOException exception) {
            throw new IllegalStateException("failed to load structure resource " + tile.structure(), exception);
        }
    }

    private StructureRotation rotation(TileRotation rotation) {
        return switch (rotation) {
            case NONE -> StructureRotation.NONE;
            case CLOCKWISE_90 -> StructureRotation.CLOCKWISE_90;
            case CLOCKWISE_180 -> StructureRotation.CLOCKWISE_180;
            case COUNTERCLOCKWISE_90 -> StructureRotation.COUNTERCLOCKWISE_90;
        };
    }
}
