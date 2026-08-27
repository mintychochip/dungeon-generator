package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.BlueprintCell;

import java.util.ArrayList;
import java.util.List;

/** Scans lazy infrastructure blueprint storage without materializing a queue. */
public final class PasteCursor {

    private final Blueprint blueprint;
    private int x;
    private int y;
    private int z;
    private boolean done;

    public PasteCursor(Blueprint blueprint) {
        this.blueprint = blueprint;
    }

    public List<PasteCell> next(int maxCells) {
        if (maxCells < 1) throw new IllegalArgumentException("maxCells must be >= 1");
        List<PasteCell> batch = new ArrayList<>(maxCells);
        while (batch.size() < maxCells && !done) {
            normalizeCursor();
            if (done) break;
            BlueprintCell cell = blueprint.cell(x, y, z);
            if (!cell.kind().equals(BlockKinds.AIR)) {
                batch.add(new PasteCell(x, y, z, cell.kind(), cell.data()));
            }
            advanceCursor();
        }
        return List.copyOf(batch);
    }

    private void normalizeCursor() {
        while (x >= blueprint.width()) {
            x = 0;
            z++;
        }
        while (z >= blueprint.length()) {
            z = 0;
            y++;
        }
        if (y >= blueprint.height()) done = true;
    }

    private void advanceCursor() {
        x++;
    }
}
