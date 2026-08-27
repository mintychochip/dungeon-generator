package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;

import java.util.List;

/**
 * Result of spatial planning: authored tile placements plus reserved vertical
 * shaft columns (one per floor transition, shared across all floors).
 */
public record FloorPlan(List<TilePlacement> tiles, List<Rect> shafts) {

    public FloorPlan {
        tiles = List.copyOf(tiles);
        shafts = List.copyOf(shafts);
    }

    public TilePlacement tile(int nodeId) {
        return tiles.stream()
                .filter(tile -> tile.nodeId() == nodeId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no tile for node " + nodeId));
    }

    /** Deterministic canonical form for equality checks in tests. */
    public String canonical() {
        StringBuilder sb = new StringBuilder();
        for (TilePlacement tile : tiles) {
            sb.append(tile.nodeId()).append(':')
                    .append(tile.tile().id()).append('@').append(tile.rotation().id()).append(':')
                    .append(tile.rect().x()).append(',').append(tile.rect().z()).append(',')
                    .append(tile.rect().width()).append(',').append(tile.rect().length()).append(',')
                    .append(tile.floor()).append(';');
        }
        sb.append('|');
        for (Rect shaft : shafts) {
            sb.append(shaft.x()).append(',').append(shaft.z()).append(',')
                    .append(shaft.width()).append(',').append(shaft.length()).append(';');
        }
        return sb.toString();
    }
}
