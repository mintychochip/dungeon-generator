package dev.dungeonlab.dungeoneer.core.compiled;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VocabularyTest {
    private static Vocabulary vocabulary() {
        return Vocabulary.from(VocabularyTest.class.getResourceAsStream("/vocab.json"));
    }

    @Test
    void loadsSharedVocabulary() {
        Vocabulary vocabulary = vocabulary();
        assertTrue(vocabulary.version() == 1);
        assertDoesNotThrow(() -> vocabulary.checkBlock("stone"));
        assertDoesNotThrow(() -> vocabulary.checkArchetype("boss_arena"));
        assertDoesNotThrow(() -> vocabulary.checkRole("boss"));
        assertDoesNotThrow(() -> vocabulary.checkEdgeType("locked"));
        assertDoesNotThrow(() -> vocabulary.checkEntity("wither_skeleton"));
    }

    @Test
    void rejectsUnknownValues() {
        Vocabulary vocabulary = vocabulary();
        assertThrows(IllegalArgumentException.class, () -> vocabulary.checkBlock("not_block"));
        assertThrows(IllegalArgumentException.class, () -> vocabulary.checkArchetype("not_archetype"));
        assertThrows(IllegalArgumentException.class, () -> vocabulary.checkRole("not_role"));
    }

    @Test
    void rejectsUnknownVocabularyField() {
        String json = "{\"specVocabVersion\":1,\"blocks\":[],\"archetypes\":[],\"roles\":[],"
                + "\"edgeTypes\":[],\"decorationTypes\":[],\"entities\":[],\"extra\":true}";
        assertThrows(IllegalArgumentException.class, () -> Vocabulary.from(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))));
    }
}
