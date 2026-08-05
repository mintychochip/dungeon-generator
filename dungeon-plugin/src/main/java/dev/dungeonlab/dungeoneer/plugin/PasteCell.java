package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.CompoundData;

/** One local-coordinate block write consumed by the synchronous paste loop. */
public record PasteCell(int x, int y, int z, BlockKind kind, CompoundData data) {
}
