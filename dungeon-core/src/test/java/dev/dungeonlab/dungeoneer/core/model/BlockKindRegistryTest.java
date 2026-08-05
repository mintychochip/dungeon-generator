package dev.dungeonlab.dungeoneer.core.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BlockKindRegistryTest {

    @Test
    void parsesPlainName() {
        BlockKind kind = BlockKindRegistry.parse("stone_bricks");
        assertEquals("stone_bricks", kind.base());
        assertTrue(kind.states().isEmpty());
        assertEquals("stone_bricks", kind.asString());
    }

    @Test
    void parsesNameWithStates() {
        BlockKind kind = BlockKindRegistry.parse("oak_stairs[facing=east,half=bottom]");
        assertEquals("oak_stairs", kind.base());
        assertEquals("east", kind.states().get("facing"));
        assertEquals("bottom", kind.states().get("half"));
        // states are canonically sorted by key
        assertEquals("oak_stairs[facing=east,half=bottom]", kind.asString());
    }

    @Test
    void normalizesCase() {
        BlockKind kind = BlockKindRegistry.parse("Oak_Stairs[FACING=EAST]");
        assertEquals("oak_stairs", kind.base());
        assertEquals("east", kind.states().get("facing"));
    }

    @Test
    void rejectsMalformedInput() {
        String[] bad = {
                "", "   ", "Stone Bricks", "stone!", "stone bricks",
                "oak_stairs[", "oak_stairs]", "oak_stairs[]",
                "oak_stairs[facing]", "oak_stairs[facing=]",
                "oak_stairs[=east]", "oak_stairs[facing=east,",
                "oak_stairs[facing=east,,half=bottom]",
                "way_too_long_" + "x".repeat(64),
        };
        for (String s : bad) {
            assertThrows(IllegalArgumentException.class, () -> BlockKindRegistry.parse(s), s);
        }
    }

    @Test
    void rejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> BlockKindRegistry.parse(null));
    }

    @Test
    void equalsIgnoresStateOrder() {
        BlockKind a = BlockKindRegistry.parse("x_stairs[facing=north,half=top]");
        BlockKind b = BlockKindRegistry.parse("x_stairs[half=top,facing=north]");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(BlockKindRegistry.parse("x_stairs[facing=south,half=top]")));
    }
}
