package dev.dungeonlab.dungeoneer.plugin;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class PluginSettingsTest {

    @Test
    void defaultsProduceValidCoreConfig() {
        PluginSettings settings = PluginSettings.from(Map.of());
        assertEquals(256, settings.width());
        assertEquals(1, settings.floors());
        assertEquals(48, settings.floorHeight());
        assertEquals(2048, settings.blocksPerTick());
        assertEquals(256, settings.toDungeonConfig().width());
    }

    @Test
    void mapValuesOverrideDefaults() {
        PluginSettings settings = PluginSettings.from(Map.of(
                "width", 128, "length", 192, "floors", 3,
                "floor-height", 24, "seed", 99L, "blocks-per-tick", 512));
        assertEquals(128, settings.width());
        assertEquals(192, settings.length());
        assertEquals(3, settings.floors());
        assertEquals(24, settings.floorHeight());
        assertEquals(99L, settings.seed());
        assertEquals(512, settings.blocksPerTick());
    }

    @Test
    void invalidCoreValuesFailWhenConverted() {
        PluginSettings settings = PluginSettings.from(Map.of("width", 32));
        assertThrows(IllegalArgumentException.class, settings::toDungeonConfig);
    }
}
