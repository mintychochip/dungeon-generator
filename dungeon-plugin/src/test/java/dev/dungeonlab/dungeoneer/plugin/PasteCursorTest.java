package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class PasteCursorTest {

    @Test
    void emitsOnlyInfrastructureAtMostConfiguredCellsPerBatch() {
        Blueprint blueprint = new Blueprint(8, 8, 8);
        blueprint.set(1, 1, 1, BlockKinds.STONE);
        blueprint.set(2, 1, 1, BlockKinds.STONE_BRICKS);
        blueprint.set(3, 1, 1, BlockKinds.CHEST);
        PasteCursor cursor = new PasteCursor(blueprint);

        List<PasteCell> first = cursor.next(2);
        List<PasteCell> second = cursor.next(2);
        List<PasteCell> third = cursor.next(2);

        assertEquals(2, first.size());
        assertEquals(1, second.size());
        assertEquals(0, third.size());
    }
}
