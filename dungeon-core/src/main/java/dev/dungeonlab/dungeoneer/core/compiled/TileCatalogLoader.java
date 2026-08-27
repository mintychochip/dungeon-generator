package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;
import dev.dungeonlab.dungeoneer.core.tile.TileDefinition;
import dev.dungeonlab.dungeoneer.core.tile.TileFacing;
import dev.dungeonlab.dungeoneer.core.tile.TilePort;
import dev.dungeonlab.dungeoneer.core.tile.TileRotation;
import dev.dungeonlab.dungeoneer.core.tile.TileSocket;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Parses a versioned tileset manifest without making the core depend on a JSON library. */
public final class TileCatalogLoader {
    private static final int VERSION = 1;

    private TileCatalogLoader() {
    }

    public static TileCatalog load(InputStream input, String name) {
        Objects.requireNonNull(input, "input");
        try {
            return parse(new String(input.readAllBytes(), StandardCharsets.UTF_8), name);
        } catch (IOException exception) {
            throw new IllegalArgumentException("failed to read tileset " + name, exception);
        }
    }

    public static TileCatalog parse(String json, String name) {
        Objects.requireNonNull(json, "json");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("tileset name is required");
        String path = "tileset " + name;
        Map<String, Object> root = Json.object(Json.parse(json), path);
        Json.requireOnly(root, path, "version", "id", "tiles");
        int version = intValue(Json.requiredInteger(root, "version", path), path + ".version");
        if (version != VERSION) throw new IllegalArgumentException(path + " has unsupported version: " + version);
        String id = Json.requiredString(root, "id", path);
        List<Object> rawTiles = Json.array(required(root, "tiles", path), path + ".tiles");
        if (rawTiles.isEmpty()) throw new IllegalArgumentException(path + ".tiles must not be empty");
        List<TileDefinition> tiles = java.util.stream.IntStream.range(0, rawTiles.size())
                .mapToObj(index -> parseTile(Json.object(rawTiles.get(index), path + ".tiles[" + index + "]"),
                        path + ".tiles[" + index + "]"))
                .toList();
        return new TileCatalog(id, tiles);
    }

    private static TileDefinition parseTile(Map<String, Object> raw, String path) {
        Json.requireOnly(raw, path, "id", "structure", "size", "roles", "archetypes", "clearance",
                "rotations", "ports", "sockets");
        String id = Json.requiredString(raw, "id", path);
        String structure = Json.requiredString(raw, "structure", path);
        Map<String, Object> size = Json.object(required(raw, "size", path), path + ".size");
        Json.requireOnly(size, path + ".size", "width", "height", "length");
        int width = intValue(Json.requiredInteger(size, "width", path + ".size"), path + ".size.width");
        int height = intValue(Json.requiredInteger(size, "height", path + ".size"), path + ".size.height");
        int length = intValue(Json.requiredInteger(size, "length", path + ".size"), path + ".size.length");
        Set<Role> roles = parseRoles(Json.array(required(raw, "roles", path), path + ".roles"), path + ".roles");
        Set<Archetype> archetypes = parseArchetypes(
                Json.array(required(raw, "archetypes", path), path + ".archetypes"), path + ".archetypes");
        int clearance = intValue(Json.requiredInteger(raw, "clearance", path), path + ".clearance");
        Set<TileRotation> rotations = parseRotations(
                Json.array(required(raw, "rotations", path), path + ".rotations"), path + ".rotations");
        List<TilePort> ports = parsePorts(Json.array(required(raw, "ports", path), path + ".ports"), path + ".ports");
        List<TileSocket> sockets = parseSockets(
                Json.array(required(raw, "sockets", path), path + ".sockets"), path + ".sockets");
        return new TileDefinition(id, structure, width, height, length, roles, archetypes,
                clearance, rotations, ports, sockets);
    }

    private static Set<Archetype> parseArchetypes(List<Object> values, String path) {
        EnumSet<Archetype> archetypes = EnumSet.noneOf(Archetype.class);
        for (int index = 0; index < values.size(); index++) {
            String value = Json.string(values.get(index), path + "[" + index + "]");
            try {
                archetypes.add(Archetype.valueOf(value.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(
                        path + "[" + index + "] has unsupported archetype: " + value, exception);
            }
        }
        return Set.copyOf(archetypes);
    }

    private static Set<Role> parseRoles(List<Object> values, String path) {
        EnumSet<Role> roles = EnumSet.noneOf(Role.class);
        for (int index = 0; index < values.size(); index++) {
            String value = Json.string(values.get(index), path + "[" + index + "]");
            try {
                roles.add(Role.valueOf(value.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException(path + "[" + index + "] has unsupported role: " + value, exception);
            }
        }
        return Set.copyOf(roles);
    }

    private static Set<TileRotation> parseRotations(List<Object> values, String path) {
        EnumSet<TileRotation> rotations = EnumSet.noneOf(TileRotation.class);
        for (int index = 0; index < values.size(); index++) {
            rotations.add(TileRotation.parse(Json.string(values.get(index), path + "[" + index + "]"),
                    path + "[" + index + "]"));
        }
        return Set.copyOf(rotations);
    }

    private static List<TilePort> parsePorts(List<Object> values, String path) {
        return java.util.stream.IntStream.range(0, values.size())
                .mapToObj(index -> {
                    String itemPath = path + "[" + index + "]";
                    Map<String, Object> raw = Json.object(values.get(index), itemPath);
                    Json.requireOnly(raw, itemPath, "id", "x", "y", "z", "facing", "width");
                    return new TilePort(
                            Json.requiredString(raw, "id", itemPath),
                            intValue(Json.requiredInteger(raw, "x", itemPath), itemPath + ".x"),
                            intValue(Json.requiredInteger(raw, "y", itemPath), itemPath + ".y"),
                            intValue(Json.requiredInteger(raw, "z", itemPath), itemPath + ".z"),
                            TileFacing.parse(Json.requiredString(raw, "facing", itemPath), itemPath + ".facing"),
                            intValue(Json.requiredInteger(raw, "width", itemPath), itemPath + ".width"));
                })
                .toList();
    }

    private static List<TileSocket> parseSockets(List<Object> values, String path) {
        return java.util.stream.IntStream.range(0, values.size())
                .mapToObj(index -> {
                    String itemPath = path + "[" + index + "]";
                    Map<String, Object> raw = Json.object(values.get(index), itemPath);
                    Json.requireOnly(raw, itemPath, "id", "x", "y", "z", "tags");
                    List<Object> rawTags = Json.array(required(raw, "tags", itemPath), itemPath + ".tags");
                    List<String> tags = java.util.stream.IntStream.range(0, rawTags.size())
                            .mapToObj(tagIndex -> Json.string(rawTags.get(tagIndex),
                                    itemPath + ".tags[" + tagIndex + "]"))
                            .toList();
                    return new TileSocket(
                            Json.requiredString(raw, "id", itemPath),
                            intValue(Json.requiredInteger(raw, "x", itemPath), itemPath + ".x"),
                            intValue(Json.requiredInteger(raw, "y", itemPath), itemPath + ".y"),
                            intValue(Json.requiredInteger(raw, "z", itemPath), itemPath + ".z"),
                            Set.copyOf(tags));
                })
                .toList();
    }

    private static Object required(Map<String, Object> object, String key, String path) {
        Object value = object.get(key);
        if (value == null) throw new IllegalArgumentException(path + "." + key + " is required");
        return value;
    }

    private static int intValue(long value, String path) {
        try {
            return Math.toIntExact(value);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(path + " is outside the supported integer range", exception);
        }
    }
}
