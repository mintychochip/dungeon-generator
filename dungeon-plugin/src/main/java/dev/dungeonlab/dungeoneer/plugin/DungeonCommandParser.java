package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;

/** Parses the small command surface without touching Bukkit world state. */
public final class DungeonCommandParser {

    private DungeonCommandParser() {
    }

    public static Request parse(String[] args, PluginSettings defaults) {
        if (args.length < 1 || !args[0].equalsIgnoreCase("generate") || args.length > 5) {
            throw new IllegalArgumentException("usage: /dungeon generate [width] [length] [floors] [seed]");
        }
        return new Request(
                integer(args, 1, defaults.width()),
                integer(args, 2, defaults.length()),
                integer(args, 3, defaults.floors()),
                longValue(args, 4, defaults.seed()));
    }

    private static int integer(String[] args, int index, int fallback) {
        if (index >= args.length) return fallback;
        return Integer.parseInt(args[index]);
    }

    private static long longValue(String[] args, int index, long fallback) {
        if (index >= args.length) return fallback;
        return Long.parseLong(args[index]);
    }

    public record Request(int width, int length, int floors, long seed) {
        public DungeonConfig toConfig(PluginSettings defaults) {
            return new DungeonConfig(seed, width, length, floors, defaults.floorHeight(), defaults.styleMix()).validate();
        }
    }
}
