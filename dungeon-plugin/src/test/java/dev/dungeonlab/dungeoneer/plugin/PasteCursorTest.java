package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationType;
import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.CompoundData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class PasteCursorTest {

    @Test
    void emitsAtMostConfiguredCellsPerBatchAndIncludesDecorations() {
        Blueprint blueprint = new Blueprint(8, 8, 8);
        blueprint.set(1, 1, 1, BlockKinds.STONE);
        blueprint.set(2, 1, 1, BlockKinds.STONE_BRICKS);
        blueprint.set(3, 1, 1, BlockKinds.CHEST);
        DecorationPlan decorations = new DecorationPlan(List.of(new DecorationEntry(
                DecorationType.LOOT_CHEST, 4, 1, 1, BlockKinds.CHEST,
                CompoundData.of("loot_table", "dungeoneer/test"))));
        PasteCursor cursor = new PasteCursor(blueprint, decorations);

        List<PasteCell> first = cursor.next(2);
        List<PasteCell> second = cursor.next(2);
        List<PasteCell> third = cursor.next(2);

        assertEquals(2, first.size());
        assertEquals(2, second.size());
        assertEquals(0, third.size());
        assertTrue(first.stream().noneMatch(cell -> cell.x() == 4));
        assertTrue(second.stream().anyMatch(cell -> cell.x() == 4));
    }
}
