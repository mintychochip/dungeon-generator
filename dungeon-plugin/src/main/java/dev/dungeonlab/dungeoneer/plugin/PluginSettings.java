package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;

import java.util.Map;

/** Validated plugin-facing generation and paste settings. */
public record PluginSettings(int width, int length, int floors, int floorHeight,
                             long seed, int blocksPerTick, StyleMix styleMix) {

    public static PluginSettings from(Map<String, ?> values) {
        return new PluginSettings(
                integer(values, "width", 256),
                integer(values, "length", 256),
                integer(values, "floors", 1),
                integer(values, "floor-height", 48),
                longValue(values, "seed", 0L),
                integer(values, "blocks-per-tick", 2048),
                new StyleMix(doubleValue(values, "style.structured", 0.7),
                        doubleValue(values, "style.vertical", 0.2),
                        doubleValue(values, "style.cavern", 0.1)));
    }

    public DungeonConfig toDungeonConfig() {
        if (blocksPerTick < 1) throw new IllegalArgumentException("blocks-per-tick must be >= 1");
        return new DungeonConfig(seed, width, length, floors, floorHeight, styleMix).validate();
    }

    private static int integer(Map<String, ?> values, String key, int fallback) {
        Object value = values.get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static long longValue(Map<String, ?> values, String key, long fallback) {
        Object value = values.get(key);
        return value instanceof Number number ? number.longValue() : fallback;
    }

    private static double doubleValue(Map<String, ?> values, String key, double fallback) {
        Object value = values.get(key);
        return value instanceof Number number ? number.doubleValue() : fallback;
    }
}
