package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;

import java.util.List;
import java.util.Map;

/** Parsed canonical `.dspec` data; contains no Bukkit types. */
public final class LoadedSpec {
    public enum Mode {
        PARAMETER,
        EXPLICIT
    }

    public record Parameter(DungeonConfig config, int nodeBudget,
                            int maxLoops, int maxShortcuts) {
        public Parameter {
            config = config.validate();
            if (nodeBudget != 0 && (nodeBudget < 8 || nodeBudget > 24)) {
                throw new IllegalArgumentException("nodeBudget must be 0 or in [8,24]: " + nodeBudget);
            }
            if (maxLoops < 0 || maxLoops > 2) {
                throw new IllegalArgumentException("maxLoops must be in [0,2]: " + maxLoops);
            }
            if (maxShortcuts < 0 || maxShortcuts > 1) {
                throw new IllegalArgumentException("maxShortcuts must be in [0,1]: " + maxShortcuts);
            }
        }
    }

    public record Node(int id, String role, int floor, String archetype,
                       Integer depth, String keyId) {
        public Node {
            if (id < 0) throw new IllegalArgumentException("node id must be >= 0");
            if (floor < 0) throw new IllegalArgumentException("node floor must be >= 0");
        }
    }

    public record Edge(int from, int to, String type, String requiredKey) {
        public Edge {
            if (from < 0 || to < 0) throw new IllegalArgumentException("edge endpoints must be >= 0");
            if (from == to) throw new IllegalArgumentException("self-edge not allowed: " + from);
        }
    }

    public record Spawner(String entity, int count) {
        public Spawner {
            if (count < 1) throw new IllegalArgumentException("spawner count must be >= 1");
        }
    }

    public record Chest(String lootTable) {
        public Chest {
            if (lootTable == null || lootTable.isBlank()) throw new IllegalArgumentException("loot table is required");
        }
    }

    public record Trap(String kind) {
    }

    public record Lock(String keyId) {
    }

    public record Key(String keyId) {
    }

    public record RoomContent(List<Spawner> spawners, List<Chest> chests,
                              List<Trap> traps, List<Lock> locks, List<Key> keys) {
        public RoomContent {
            spawners = List.copyOf(spawners);
            chests = List.copyOf(chests);
            traps = List.copyOf(traps);
            locks = List.copyOf(locks);
            keys = List.copyOf(keys);
        }

        public static RoomContent empty() {
            return new RoomContent(List.of(), List.of(), List.of(), List.of(), List.of());
        }
    }

    public record Explicit(DungeonConfig config, List<Node> nodes, List<Edge> edges,
                           Map<Integer, RoomContent> content) {
        public Explicit {
            config = config.validate();
            nodes = List.copyOf(nodes);
            edges = List.copyOf(edges);
            content = Map.copyOf(content);
        }
    }

    private final String name;
    private final Mode mode;
    private final Parameter parameter;
    private final Explicit explicit;
    private final String tileset;

    private LoadedSpec(String name, Mode mode, Parameter parameter, Explicit explicit, String tileset) {
        this.name = name;
        this.mode = mode;
        this.parameter = parameter;
        this.explicit = explicit;
        if (tileset != null) {
            tileset = tileset.trim();
            if (tileset.isEmpty()) throw new IllegalArgumentException("tileset selector must not be blank");
        }
        this.tileset = tileset;
    }

    public static LoadedSpec parameter(String name, Parameter parameter) {
        return parameter(name, parameter, null);
    }

    public static LoadedSpec parameter(String name, Parameter parameter, String tileset) {
        return new LoadedSpec(name, Mode.PARAMETER, parameter, null, tileset);
    }

    public static LoadedSpec explicit(String name, Explicit explicit) {
        return explicit(name, explicit, null);
    }

    public static LoadedSpec explicit(String name, Explicit explicit, String tileset) {
        return new LoadedSpec(name, Mode.EXPLICIT, null, explicit, tileset);
    }

    public String name() {
        return name;
    }

    public Mode mode() {
        return mode;
    }
    public String tileset() {
        return tileset;
    }

    public Parameter parameter() {
        if (parameter == null) throw new IllegalStateException("spec is not parameter mode");
        return parameter;
    }

    public Explicit explicit() {
        if (explicit == null) throw new IllegalStateException("spec is not explicit mode");
        return explicit;
    }

    public DungeonConfig config() {
        return mode == Mode.PARAMETER ? parameter.config() : explicit.config();
    }
}
