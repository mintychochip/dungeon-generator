package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import org.bukkit.Material;

import java.util.Locale;

/** Converts validated core block IDs to Paper materials. */
public final class BlockKindMapper {
    public Material material(BlockKind kind) {
        try {
            return Material.valueOf(kind.base().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unsupported block kind: " + kind.base(), exception);
        }
    }

    public org.bukkit.block.data.BlockData blockData(BlockKind kind) {
        Material material = material(kind);
        if (!kind.hasStates()) return material.createBlockData();
        String states = kind.states().entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        return org.bukkit.Bukkit.createBlockData(material, states);
    }
}
