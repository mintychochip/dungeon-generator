package dev.dungeonlab.dungeoneer.core.tile;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Immutable authored tile set used by the layout constraint solver. */
public final class TileCatalog {
    private final String id;
    private final List<TileDefinition> tiles;
    private final Map<String, TileDefinition> byId;

    public TileCatalog(String id, Collection<TileDefinition> tiles) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("tileset id is required");
        Objects.requireNonNull(tiles, "tiles");
        if (tiles.isEmpty()) throw new IllegalArgumentException("tileset must contain at least one tile: " + id);
        this.id = id;
        this.tiles = List.copyOf(tiles);
        LinkedHashMap<String, TileDefinition> definitions = new LinkedHashMap<>();
        for (TileDefinition tile : this.tiles) {
            Objects.requireNonNull(tile, "tileset tile");
            if (definitions.putIfAbsent(tile.id(), tile) != null) {
                throw new IllegalArgumentException("duplicate tileset tile: " + id + "/" + tile.id());
            }
        }
        this.byId = Map.copyOf(definitions);
    }

    public String id() {
        return id;
    }

    public List<TileDefinition> tiles() {
        return tiles;
    }

    public TileDefinition require(String tileId) {
        TileDefinition tile = byId.get(tileId);
        if (tile == null) throw new IllegalArgumentException("unknown tile " + id + "/" + tileId);
        return tile;
    }

    public List<TileDefinition> candidates(Role role) {
        Objects.requireNonNull(role, "role");
        List<TileDefinition> candidates = new ArrayList<>();
        for (TileDefinition tile : tiles) {
            if (tile.supports(role)) candidates.add(tile);
        }
        return List.copyOf(candidates);
    }

    public List<TileDefinition> candidates(Role role, Archetype archetype) {
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(archetype, "archetype");
        List<TileDefinition> candidates = new ArrayList<>();
        for (TileDefinition tile : tiles) {
            if (tile.supports(role) && tile.supportsArchetype(archetype)) candidates.add(tile);
        }
        return List.copyOf(candidates);
    }
}
