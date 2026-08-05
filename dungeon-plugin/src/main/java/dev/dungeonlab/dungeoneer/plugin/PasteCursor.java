package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.BlueprintCell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Scans lazy blueprint storage without materializing the whole paste queue. */
public final class PasteCursor {

    private final Blueprint blueprint;
    private final List<DecorationEntry> decorations;
    private int x;
    private int y;
    private int z;
    private int decorationIndex;
    private boolean blueprintDone;

    public PasteCursor(Blueprint blueprint, DecorationPlan decorations) {
        this.blueprint = blueprint;
        this.decorations = decorations.entries().stream()
                .sorted(Comparator.comparingInt(DecorationEntry::y)
                        .thenComparingInt(DecorationEntry::z)
                        .thenComparingInt(DecorationEntry::x))
                .toList();
    }

    public List<PasteCell> next(int maxCells) {
        if (maxCells < 1) throw new IllegalArgumentException("maxCells must be >= 1");
        List<PasteCell> batch = new ArrayList<>(maxCells);
        while (batch.size() < maxCells) {
            normalizeCursor();
            if (blueprintDone) {
                if (!emitDecoration(batch)) break;
                continue;
            }

            BlueprintCell cell = blueprint.cell(x, y, z);
            if (!cell.kind().equals(dev.dungeonlab.dungeoneer.core.model.BlockKinds.AIR)) {
                batch.add(new PasteCell(x, y, z, cell.kind(), cell.data()));
                advanceCursor();
                continue;
            }
            if (decorationIndex < decorations.size()
                    && compare(decorationAt(), x, y, z) <= 0) {
                emitDecoration(batch);
                continue;
            }
            advanceCursor();
        }
        return List.copyOf(batch);
    }

    private void normalizeCursor() {
        if (x >= blueprint.width()) {
            x = 0;
            z++;
        }
        if (z >= blueprint.length()) {
            z = 0;
            y++;
        }
        if (y >= blueprint.height()) blueprintDone = true;
    }

    private void advanceCursor() {
        x++;
    }

    private boolean emitDecoration(List<PasteCell> batch) {
        if (decorationIndex >= decorations.size()) return false;
        DecorationEntry entry = decorations.get(decorationIndex++);
        batch.add(new PasteCell(entry.x(), entry.y(), entry.z(), entry.block(), entry.data()));
        return true;
    }

    private DecorationEntry decorationAt() {
        return decorations.get(decorationIndex);
    }

    private int compare(DecorationEntry entry, int otherX, int otherY, int otherZ) {
        int byY = Integer.compare(entry.y(), otherY);
        if (byY != 0) return byY;
        int byZ = Integer.compare(entry.z(), otherZ);
        if (byZ != 0) return byZ;
        return Integer.compare(entry.x(), otherX);
    }
}
