package dev.dungeonlab.dungeoneer.core.model;

import java.util.Objects;

/** One blueprint cell: a block kind plus optional compound data. */
public record BlueprintCell(BlockKind kind, CompoundData data) {

    public BlueprintCell {
        Objects.requireNonNull(kind, "kind");
    }

    public BlueprintCell(BlockKind kind) {
        this(kind, null);
    }
}
