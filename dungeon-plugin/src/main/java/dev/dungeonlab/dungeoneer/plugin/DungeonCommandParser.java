package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;

/** Parses the small command surface without touching Bukkit world state. */
public final class DungeonCommandParser {

    private DungeonCommandParser() {
    }

    public static Request parse(String[] args, PluginSettings defaults) {
        if (args.length < 1) {
            throw usage();
        }
        return switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "generate" -> parseGenerate(args, defaults);
            case "load" -> parseLoad(args, defaults);
            default -> throw usage();
        };
    }

    private static Request parseGenerate(String[] args, PluginSettings defaults) {
        if (args.length > 5) throw usage();
        return new Request(Kind.GENERATE,
                integer(args, 1, defaults.width()),
                integer(args, 2, defaults.length()),
                integer(args, 3, defaults.floors()),
                longValue(args, 4, defaults.seed()), null);
    }

    private static Request parseLoad(String[] args, PluginSettings defaults) {
        if (args.length != 2 || args[1].isBlank()) {
            throw new IllegalArgumentException("usage: /dungeon load <name>");
        }
        return new Request(Kind.LOAD, defaults.width(), defaults.length(),
                defaults.floors(), defaults.seed(), args[1]);
    }

    private static IllegalArgumentException usage() {
        return new IllegalArgumentException(
                "usage: /dungeon <generate [width] [length] [floors] [seed]|load <name>>");
    }

    private static int integer(String[] args, int index, int fallback) {
        if (index >= args.length) return fallback;
        return Integer.parseInt(args[index]);
    }

    private static long longValue(String[] args, int index, long fallback) {
        if (index >= args.length) return fallback;
        return Long.parseLong(args[index]);
    }

    public enum Kind {
        GENERATE,
        LOAD
    }

    public record Request(Kind kind, int width, int length, int floors,
                          long seed, String name) {
        public DungeonConfig toConfig(PluginSettings defaults) {
            if (kind != Kind.GENERATE) {
                throw new IllegalStateException("load requests do not have a generated config");
            }
            return new DungeonConfig(seed, width, length, floors,
                    defaults.floorHeight(), defaults.styleMix()).validate();
        }
    }
}
