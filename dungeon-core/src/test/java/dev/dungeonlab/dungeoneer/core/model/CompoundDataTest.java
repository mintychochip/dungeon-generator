package dev.dungeonlab.dungeoneer.core.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CompoundDataTest {

    @Test
    void ofBuildsPairs() {
        CompoundData data = CompoundData.of("entity", "zombie", "loot_tier", "3");
        assertEquals("zombie", data.get("entity"));
        assertEquals(3, data.getInt("loot_tier"));
        assertTrue(data.has("entity"));
        assertFalse(data.has("missing"));
        assertNull(data.get("missing"));
        assertEquals("fallback", data.getOrDefault("missing", "fallback"));
    }

    @Test
    void oddPairCountThrows() {
        assertThrows(IllegalArgumentException.class, () -> CompoundData.of("only_key"));
    }

    @Test
    void withCopies() {
        CompoundData base = CompoundData.of("a", "1");
        CompoundData extended = base.with("b", "2");
        assertFalse(base.has("b"));
        assertEquals("2", extended.get("b"));
        assertEquals("1", extended.get("a"));
    }

    @Test
    void getIntRejectsNonNumeric() {
        CompoundData data = CompoundData.of("x", "abc");
        assertThrows(NumberFormatException.class, () -> data.getInt("x"));
        assertThrows(IllegalArgumentException.class, () -> data.getInt("missing"));
    }
}
