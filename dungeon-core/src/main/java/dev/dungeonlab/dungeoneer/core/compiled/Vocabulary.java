package dev.dungeonlab.dungeoneer.core.compiled;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;

/** Runtime backstop for the shared Rust/Java vocabulary contract. */
public final class Vocabulary {
    private final int version;
    private final Set<String> blocks;
    private final Set<String> archetypes;
    private final Set<String> roles;
    private final Set<String> edgeTypes;
    private final Set<String> decorationTypes;
    private final Set<String> entities;

    private Vocabulary(int version, Set<String> blocks, Set<String> archetypes,
                       Set<String> roles, Set<String> edgeTypes,
                       Set<String> decorationTypes, Set<String> entities) {
        this.version = version;
        this.blocks = Set.copyOf(blocks);
        this.archetypes = Set.copyOf(archetypes);
        this.roles = Set.copyOf(roles);
        this.edgeTypes = Set.copyOf(edgeTypes);
        this.decorationTypes = Set.copyOf(decorationTypes);
        this.entities = Set.copyOf(entities);
    }

    public static Vocabulary from(InputStream input) {
        if (input == null) throw new IllegalArgumentException("vocab input is required");
        try {
            String json = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            var root = Json.object(Json.parse(json), "vocab");
            Json.requireOnly(root, "vocab", "specVocabVersion", "blocks", "archetypes",
                    "roles", "edgeTypes", "decorationTypes", "entities");
            int version = Math.toIntExact(Json.requiredInteger(root, "specVocabVersion", "vocab"));
            return new Vocabulary(version,
                    strings(root, "blocks"), strings(root, "archetypes"),
                    strings(root, "roles"), strings(root, "edgeTypes"),
                    strings(root, "decorationTypes"), strings(root, "entities"));
        } catch (IOException exception) {
            throw new IllegalArgumentException("failed to read vocab", exception);
        }
    }

    private static Set<String> strings(java.util.Map<String, Object> root, String key) {
        return Json.array(root.get(key), "vocab." + key).stream()
                .map(value -> Json.string(value, "vocab." + key + "[]"))
                .collect(Collectors.toUnmodifiableSet());
    }

    public int version() {
        return version;
    }

    public Set<String> blocks() {
        return blocks;
    }

    public Set<String> archetypes() {
        return archetypes;
    }

    public Set<String> roles() {
        return roles;
    }

    public Set<String> edgeTypes() {
        return edgeTypes;
    }

    public Set<String> decorationTypes() {
        return decorationTypes;
    }

    public Set<String> entities() {
        return entities;
    }

    public void checkBlock(String id) {
        check(blocks, id, "block");
    }

    public void checkArchetype(String id) {
        check(archetypes, id, "archetype");
    }

    public void checkRole(String id) {
        check(roles, id, "role");
    }

    public void checkEdgeType(String id) {
        check(edgeTypes, id, "edge type");
    }

    public void checkDecorationType(String id) {
        check(decorationTypes, id, "decoration type");
    }

    public void checkEntity(String id) {
        check(entities, id, "entity");
    }

    private static void check(Set<String> accepted, String id, String kind) {
        if (!accepted.contains(id)) throw new IllegalArgumentException("unsupported " + kind + ": " + id);
    }
}
