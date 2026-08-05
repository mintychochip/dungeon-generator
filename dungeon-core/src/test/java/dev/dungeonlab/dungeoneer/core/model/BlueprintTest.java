package dev.dungeonlab.dungeoneer.core.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BlueprintTest {

    @Test
    void defaultsToAir() {
        Blueprint bp = new Blueprint(4, 3, 5);
        assertTrue(bp.isAir(0, 0, 0));
        assertEquals(BlockKinds.AIR, bp.cell(1, 1, 1).kind());
        assertNull(bp.cell(1, 1, 1).data());
        assertEquals(0, bp.nonAirCount());
    }

    @Test
    void setAndGetRoundTrip() {
        Blueprint bp = new Blueprint(4, 3, 5);
        bp.set(1, 2, 3, BlockKinds.STONE_BRICKS);
        assertTrue(bp.cell(1, 2, 3).kind().equals(BlockKinds.STONE_BRICKS));
        assertEquals(1, bp.nonAirCount());

        // overwrite replaces kind and clears stale compound data
        bp.set(1, 2, 3, BlockKinds.CHEST, CompoundData.of("loot_tier", "2"));
        BlueprintCell cell = bp.cell(1, 2, 3);
        assertEquals(BlockKinds.CHEST, cell.kind());
        assertEquals("2", cell.data().get("loot_tier"));
        bp.set(1, 2, 3, BlockKinds.COBBLESTONE);
        assertNull(bp.cell(1, 2, 3).data());
    }

    @Test
    void outOfBoundsThrows() {
        Blueprint bp = new Blueprint(2, 2, 2);
        assertThrows(IndexOutOfBoundsException.class, () -> bp.set(-1, 0, 0, BlockKinds.STONE));
        assertThrows(IndexOutOfBoundsException.class, () -> bp.set(0, 2, 0, BlockKinds.STONE));
        assertThrows(IndexOutOfBoundsException.class, () -> bp.set(0, 0, 2, BlockKinds.STONE));
        assertThrows(IndexOutOfBoundsException.class, () -> bp.cell(2, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Blueprint(0, 2, 2));
    }

    @Test
    void contentHashIsStableAndSensitive() {
        Blueprint a = new Blueprint(8, 4, 8);
        Blueprint b = new Blueprint(8, 4, 8);
        for (int x = 0; x < 8; x++) {
            a.set(x, 0, 0, BlockKinds.STONE_BRICKS);
            b.set(x, 0, 0, BlockKinds.STONE_BRICKS);
        }
        assertEquals(a.contentHash(), b.contentHash());

        b.set(7, 0, 0, BlockKinds.MOSSY_STONE_BRICKS);
        assertTrue(a.contentHash() != b.contentHash());
    }

    @Test
    void forEachNonAirVisitsExactlyWrittenCells() {
        Blueprint bp = new Blueprint(3, 3, 3);
        bp.set(0, 0, 0, BlockKinds.STONE);
        bp.set(2, 2, 2, BlockKinds.LADDER);
        int[] count = {0};
        bp.forEachNonAir((x, y, z, cell) -> count[0]++);
        assertEquals(2, count[0]);
        assertEquals(2, bp.nonAirCount());
    }
}
