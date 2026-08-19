package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Classpath loot tables keyed as {@code dungeoneer/<tier>}. */
public final class LootTables {
    private LootTables() {
    }

    public record Stack(String item, int count) {
    }

    public static List<Stack> items(String table) {
        String name = table == null ? "common" : table;
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        if (name.isBlank()) name = "common";
        String path = "/loot/" + name + ".json";
        try (InputStream input = LootTables.class.getResourceAsStream(path)) {
            if (input == null) return List.of();
            Map<String, Object> root = Json.object(Json.parse(
                    new String(input.readAllBytes(), StandardCharsets.UTF_8)), path);
            List<Object> raw = Json.array(root.get("items"), path + ".items");
            List<Stack> stacks = new ArrayList<>();
            for (int i = 0; i < raw.size(); i++) {
                Map<String, Object> row = Json.object(raw.get(i), path + ".items[" + i + "]");
                String item = Json.requiredString(row, "item", path + ".items[" + i + "]");
                int count = Math.toIntExact(Json.requiredInteger(row, "count", path + ".items[" + i + "]"));
                stacks.add(new Stack(item, count));
            }
            return List.copyOf(stacks);
        } catch (IOException exception) {
            throw new IllegalStateException("failed to read loot table " + table, exception);
        }
    }
}
