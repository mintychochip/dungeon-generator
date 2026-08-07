package dev.dungeonlab.dungeoneer.plugin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class DungeonCommandParserTest {

    private final PluginSettings defaults = PluginSettings.from(java.util.Map.of());

    @Test
    void parsesOptionalGenerationArguments() {
        DungeonCommandParser.Request request = DungeonCommandParser.parse(
                new String[]{"generate", "128", "192", "2", "99"}, defaults);
        assertEquals(128, request.width());
        assertEquals(192, request.length());
        assertEquals(2, request.floors());
        assertEquals(99L, request.seed());
    }

    @Test
    void usesConfiguredDefaultsWhenArgumentsAreOmitted() {
        DungeonCommandParser.Request request = DungeonCommandParser.parse(
                new String[]{"generate"}, defaults);
        assertEquals(defaults.width(), request.width());
        assertEquals(defaults.length(), request.length());
        assertEquals(defaults.floors(), request.floors());
        assertEquals(defaults.seed(), request.seed());
    }

    @Test
    void parsesCompiledLoadName() {
        DungeonCommandParser.Request request = DungeonCommandParser.parse(
                new String[]{"load", "tower_of_trials"}, defaults);
        assertEquals(DungeonCommandParser.Kind.LOAD, request.kind());
        assertEquals("tower_of_trials", request.name());
    }

    @Test
    void rejectsLoadWithoutName() {
        assertThrows(IllegalArgumentException.class,
                () -> DungeonCommandParser.parse(new String[]{"load"}, defaults));
    }

    @Test
    void rejectsUnknownSubcommandAndMalformedNumbers() {
        assertThrows(IllegalArgumentException.class,
                () -> DungeonCommandParser.parse(new String[]{"remove"}, defaults));
        assertThrows(IllegalArgumentException.class,
                () -> DungeonCommandParser.parse(new String[]{"generate", "wide"}, defaults));
    }
}
