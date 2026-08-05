package dev.dungeonlab.dungeoneer.core.decoration;

import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.CompoundData;

/** One deterministic content placement in dungeon-local coordinates. */
public record DecorationEntry(DecorationType type, int x, int y, int z,
                              BlockKind block, CompoundData data) {

    public DecorationEntry {
        if (type == null) throw new IllegalArgumentException("decoration type is required");
        if (x < 0 || y < 0 || z < 0) {
            throw new IllegalArgumentException("decoration coordinates must be non-negative");
        }
        if (block == null) throw new IllegalArgumentException("decoration block is required");
        if (data == null) throw new IllegalArgumentException("decoration data is required");
    }
}
