package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Parses and validates canonical `.dspec` resources without external JSON deps. */
public final class SpecLoader {
    private static final int VERSION = 1;
    private static final Set<String> TOP_LEVEL = Set.of(
            "spec", "mode", "tileset", "config", "tuning", "nodes", "edges", "content");

    private SpecLoader() {
    }

    public static LoadedSpec load(InputStream input, String name, Vocabulary vocabulary) {
        if (input == null) throw new IllegalArgumentException("spec resource not found: " + name);
        try {
            String json = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            return parse(json, name, vocabulary);
        } catch (IOException exception) {
            throw new IllegalArgumentException("failed to read spec " + name, exception);
        }
    }

    public static LoadedSpec load(ClassLoader loader, String name, Vocabulary vocabulary) {
        String resource = name.startsWith("/") ? name.substring(1) : name;
        if (!resource.endsWith(".dspec")) resource = resource + ".dspec";
        if (!resource.startsWith("dungeons/")) resource = "dungeons/" + resource;
        try (InputStream input = loader.getResourceAsStream(resource)) {
            return load(input, name, vocabulary);
        } catch (IOException exception) {
            throw new IllegalArgumentException("failed to close spec " + name, exception);
        }
    }

    public static LoadedSpec parse(String json, String name, Vocabulary vocabulary) {
        Map<String, Object> root = Json.object(Json.parse(json), "spec");
        Json.requireOnly(root, "spec", TOP_LEVEL.toArray(String[]::new));
        int version = intValue(root, "spec", "spec");
        if (version != VERSION) {
            throw new IllegalArgumentException("unsupported spec version: " + version + ", expected " + VERSION);
        }
        String tileset = optionalString(root, "tileset", "spec");
        String mode = Json.requiredString(root, "mode", "spec").toLowerCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "parameter" -> parseParameter(root, name, tileset);
            case "explicit" -> parseExplicit(root, name, vocabulary, tileset);
            default -> throw new IllegalArgumentException("spec.mode must be parameter or explicit: " + mode);
        };
    }

    private static LoadedSpec parseParameter(Map<String, Object> root, String name, String tileset) {
        DungeonConfig config = config(requireConfig(root), "spec.config");
        Map<String, Object> tuning = root.containsKey("tuning")
                ? Json.object(root.get("tuning"), "spec.tuning") : Map.of();
        Json.requireOnly(tuning, "spec.tuning", "nodeBudget", "maxLoops", "maxShortcuts");
        int nodeBudget = tuning.containsKey("nodeBudget") ? intValue(tuning, "nodeBudget", "spec.tuning") : 0;
        int maxLoops = tuning.containsKey("maxLoops") ? intValue(tuning, "maxLoops", "spec.tuning") : 2;
        int maxShortcuts = tuning.containsKey("maxShortcuts") ? intValue(tuning, "maxShortcuts", "spec.tuning") : 1;
        return LoadedSpec.parameter(name, new LoadedSpec.Parameter(config, nodeBudget, maxLoops, maxShortcuts), tileset);
    }

    private static LoadedSpec parseExplicit(Map<String, Object> root, String name,
                                             Vocabulary vocabulary, String tileset) {
        if (root.containsKey("layout")) {
            throw new IllegalArgumentException(
                    "spec.layout is authoring-only; canonical specs carry a complete config block");
        }
        DungeonConfig config = config(requireConfig(root), "spec.config");

        List<LoadedSpec.Node> nodes = parseNodes(root.get("nodes"), vocabulary, config.floors());
        List<LoadedSpec.Edge> edges = parseEdges(root.get("edges"), vocabulary, nodes);
        Map<Integer, LoadedSpec.RoomContent> content = parseContent(root.get("content"), vocabulary, nodes);
        return LoadedSpec.explicit(name, new LoadedSpec.Explicit(config, nodes, edges, content), tileset);
    }

    private static Map<String, Object> requireConfig(Map<String, Object> root) {
        Object raw = root.get("config");
        if (raw == null) {
            throw new IllegalArgumentException("spec.config is required in explicit mode");
        }
        return Json.object(raw, "spec.config");
    }

    private static DungeonConfig config(Map<String, Object> object, String path) {
        Json.requireOnly(object, path, "seed", "width", "length", "floors", "floorHeight", "style");
        int width = intValue(object, "width", path);
        int length = intValue(object, "length", path);
        int floors = intValue(object, "floors", path);
        int floorHeight = intValue(object, "floorHeight", path);
        long seed = longValue(object, "seed", path);
        StyleMix style = style(object.get("style"), path + ".style");
        return new DungeonConfig(seed, width, length, floors, floorHeight, style).validate();
    }

    private static StyleMix style(Object raw, String path) {
        Map<String, Object> object = Json.object(raw, path);
        Json.requireOnly(object, path, "structured", "vertical", "cavern");
        return new StyleMix(Json.number(object.get("structured"), path + ".structured"),
                Json.number(object.get("vertical"), path + ".vertical"),
                Json.number(object.get("cavern"), path + ".cavern"));
    }

    private static List<LoadedSpec.Node> parseNodes(Object raw, Vocabulary vocabulary, int floors) {
        if (raw == null) throw new IllegalArgumentException("spec.nodes is required in explicit mode");
        List<Object> values = Json.array(raw, "spec.nodes");
        List<LoadedSpec.Node> nodes = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        for (int i = 0; i < values.size(); i++) {
            String path = "spec.nodes[" + i + "]";
            Map<String, Object> object = Json.object(values.get(i), path);
            Json.requireOnly(object, path, "id", "role", "floor", "archetype", "depth", "keyId");
            int id = intValue(object, "id", path);
            if (!ids.add(id)) throw new IllegalArgumentException("duplicate node id: " + id);
            String role = Json.requiredString(object, "role", path).toLowerCase(java.util.Locale.ROOT);
            vocabulary.checkRole(role);
            int floor = intValue(object, "floor", path);
            if (floor < 0 || floor >= floors) {
                throw new IllegalArgumentException(path + ".floor outside configured floors: " + floor);
            }
            String archetype = optionalString(object, "archetype", path);
            if (archetype != null) vocabulary.checkArchetype(archetype.toLowerCase(java.util.Locale.ROOT));
            Integer depth = object.containsKey("depth") ? intValue(object, "depth", path) : null;
            if (depth != null && depth < 0) throw new IllegalArgumentException(path + ".depth must be >= 0");
            String keyId = optionalString(object, "keyId", path);
            if (keyId != null && !role.equals("miniboss") && !role.equals("puzzle")) {
                throw new IllegalArgumentException(path + ".keyId only allowed on miniboss/puzzle roles");
            }
            nodes.add(new LoadedSpec.Node(id, role, floor,
                    archetype == null ? null : archetype.toLowerCase(java.util.Locale.ROOT), depth, keyId));
        }
        List<Integer> sorted = nodes.stream().map(LoadedSpec.Node::id).sorted().toList();
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i) != i) {
                throw new IllegalArgumentException("explicit node ids must be dense 0..n-1");
            }
        }
        return List.copyOf(nodes);
    }

    private static List<LoadedSpec.Edge> parseEdges(Object raw, Vocabulary vocabulary,
                                                     List<LoadedSpec.Node> nodes) {
        if (raw == null) throw new IllegalArgumentException("spec.edges is required in explicit mode");
        Set<Integer> ids = nodes.stream().map(LoadedSpec.Node::id).collect(java.util.stream.Collectors.toSet());
        List<Object> values = Json.array(raw, "spec.edges");
        List<LoadedSpec.Edge> edges = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            String path = "spec.edges[" + i + "]";
            Map<String, Object> object = Json.object(values.get(i), path);
            Json.requireOnly(object, path, "from", "to", "type", "requiredKey");
            int from = intValue(object, "from", path);
            int to = intValue(object, "to", path);
            if (!ids.contains(from) || !ids.contains(to)) {
                throw new IllegalArgumentException(path + " references unknown node");
            }
            String type = Json.requiredString(object, "type", path).toLowerCase(java.util.Locale.ROOT);
            vocabulary.checkEdgeType(type);
            String key = optionalString(object, "requiredKey", path);
            if ("locked".equals(type) && (key == null || key.isBlank())) {
                throw new IllegalArgumentException(path + ".requiredKey is required for locked edge");
            }
            if (!"locked".equals(type) && key != null) {
                throw new IllegalArgumentException(path + ".requiredKey only allowed for locked edge");
            }
            edges.add(new LoadedSpec.Edge(from, to, type, key));
        }
        return List.copyOf(edges);
    }

    private static Map<Integer, LoadedSpec.RoomContent> parseContent(Object raw, Vocabulary vocabulary,
                                                                      List<LoadedSpec.Node> nodes) {
        if (raw == null) return Map.of();
        Map<String, Object> content = Json.object(raw, "spec.content");
        Json.requireOnly(content, "spec.content", "rooms");
        if (!content.containsKey("rooms")) return Map.of();
        Map<String, Object> rooms = Json.object(content.get("rooms"), "spec.content.rooms");
        Set<Integer> ids = nodes.stream().map(LoadedSpec.Node::id).collect(java.util.stream.Collectors.toSet());
        Map<Integer, LoadedSpec.RoomContent> result = new HashMap<>();
        for (Map.Entry<String, Object> entry : rooms.entrySet()) {
            int id;
            try {
                id = Integer.parseInt(entry.getKey());
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("spec.content.rooms key must be an integer: " + entry.getKey());
            }
            if (!ids.contains(id)) throw new IllegalArgumentException("content references unknown node " + id);
            result.put(id, parseRoomContent(entry.getValue(), vocabulary, "spec.content.rooms." + id));
        }
        return result;
    }

    private static LoadedSpec.RoomContent parseRoomContent(Object raw, Vocabulary vocabulary, String path) {
        Map<String, Object> object = Json.object(raw, path);
        Json.requireOnly(object, path, "spawners", "chests", "traps", "locks", "keys");
        List<LoadedSpec.Spawner> spawners = new ArrayList<>();
        for (Object value : optionalArray(object, "spawners", path)) {
            Map<String, Object> item = Json.object(value, path + ".spawners[]");
            Json.requireOnly(item, path + ".spawners[]", "entity", "count");
            String entity = Json.requiredString(item, "entity", path + ".spawners[]").toLowerCase(java.util.Locale.ROOT);
            vocabulary.checkEntity(entity);
            spawners.add(new LoadedSpec.Spawner(entity, intValue(item, "count", path + ".spawners[]")));
        }
        List<LoadedSpec.Chest> chests = new ArrayList<>();
        for (Object value : optionalArray(object, "chests", path)) {
            Map<String, Object> item = Json.object(value, path + ".chests[]");
            Json.requireOnly(item, path + ".chests[]", "lootTable");
            chests.add(new LoadedSpec.Chest(Json.requiredString(item, "lootTable", path + ".chests[]")));
        }
        List<LoadedSpec.Trap> traps = new ArrayList<>();
        for (Object value : optionalArray(object, "traps", path)) {
            Map<String, Object> item = Json.object(value, path + ".traps[]");
            Json.requireOnly(item, path + ".traps[]", "kind");
            String kind = Json.requiredString(item, "kind", path + ".traps[]").toLowerCase(java.util.Locale.ROOT);
            if (!kind.equals("pressure_plate") && !kind.equals("pit")) {
                throw new IllegalArgumentException("unsupported trap kind: " + kind);
            }
            traps.add(new LoadedSpec.Trap(kind));
        }
        List<LoadedSpec.Lock> locks = new ArrayList<>();
        for (Object value : optionalArray(object, "locks", path)) {
            Map<String, Object> item = Json.object(value, path + ".locks[]");
            Json.requireOnly(item, path + ".locks[]", "keyId");
            locks.add(new LoadedSpec.Lock(Json.requiredString(item, "keyId", path + ".locks[]")));
        }
        List<LoadedSpec.Key> keys = new ArrayList<>();
        for (Object value : optionalArray(object, "keys", path)) {
            Map<String, Object> item = Json.object(value, path + ".keys[]");
            Json.requireOnly(item, path + ".keys[]", "keyId");
            keys.add(new LoadedSpec.Key(Json.requiredString(item, "keyId", path + ".keys[]")));
        }
        return new LoadedSpec.RoomContent(spawners, chests, traps, locks, keys);
    }

    private static List<Object> optionalArray(Map<String, Object> object, String key, String path) {
        return object.containsKey(key) ? Json.array(object.get(key), path + "." + key) : List.of();
    }

    private static String optionalString(Map<String, Object> object, String key, String path) {
        return object.containsKey(key) ? Json.string(object.get(key), path + "." + key).trim() : null;
    }

    private static int intValue(Map<String, Object> object, String key, String path) {
        return Math.toIntExact(Json.requiredInteger(object, key, path));
    }

    private static long longValue(Map<String, Object> object, String key, String path) {
        return Json.requiredInteger(object, key, path);
    }
}
