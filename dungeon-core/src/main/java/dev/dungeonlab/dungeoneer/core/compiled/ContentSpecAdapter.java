package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationType;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlanner;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.CompoundData;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Replaces role defaults with authored content placed at tile sockets. */
public final class ContentSpecAdapter {
    private ContentSpecAdapter() {
    }

    public static DecorationPlan apply(ProgressionGraph graph, FloorPlan floorPlan,
                                       List<Route> routes, DungeonConfig config,
                                       Map<Integer, LoadedSpec.RoomContent> authored) {
        DecorationPlan defaults = new DecorationPlanner(config.seed() ^ 0xD00D_BAAD_CAFE_1234L)
                .plan(graph, floorPlan, routes, config);
        if (authored.isEmpty()) return defaults;

        Map<Integer, TilePlacement> tiles = new HashMap<>();
        for (TilePlacement tile : floorPlan.tiles()) tiles.put(tile.nodeId(), tile);
        Map<Integer, Set<DecorationType>> replaced = new HashMap<>();
        for (Map.Entry<Integer, LoadedSpec.RoomContent> entry : authored.entrySet()) {
            if (!tiles.containsKey(entry.getKey())) {
                throw new IllegalArgumentException("content references unknown node " + entry.getKey());
            }
            replaced.put(entry.getKey(), types(entry.getValue()));
        }

        List<DecorationEntry> entries = new ArrayList<>();
        for (DecorationEntry entry : defaults.entries()) {
            int tileId = tileContaining(entry, tiles, config);
            Set<DecorationType> types = replaced.get(tileId);
            if (types == null || !types.contains(entry.type())) entries.add(entry);
        }

        Set<String> occupied = new HashSet<>();
        for (DecorationEntry entry : entries) occupied.add(key(entry));
        for (Map.Entry<Integer, LoadedSpec.RoomContent> entry : authored.entrySet()) {
            addAuthored(entries, occupied, tiles.get(entry.getKey()), entry.getValue(), config);
        }
        return new DecorationPlan(entries);
    }

    private static Set<DecorationType> types(LoadedSpec.RoomContent content) {
        Set<DecorationType> result = new HashSet<>();
        if (!content.spawners().isEmpty()) result.add(DecorationType.SPAWNER);
        if (!content.chests().isEmpty()) result.add(DecorationType.LOOT_CHEST);
        if (!content.traps().isEmpty()) result.add(DecorationType.TRAP);
        if (!content.locks().isEmpty()) result.add(DecorationType.LOCKED_DOOR);
        if (!content.keys().isEmpty()) result.add(DecorationType.KEY_ITEM);
        return result;
    }

    private static int tileContaining(DecorationEntry entry, Map<Integer, TilePlacement> tiles,
                                      DungeonConfig config) {
        for (TilePlacement tile : tiles.values()) {
            int baseY = tile.baseY(config.floorHeight());
            if (entry.y() >= baseY && entry.y() < baseY + config.floorHeight()
                    && tile.rect().contains(entry.x(), entry.z())) return tile.nodeId();
        }
        return -1;
    }

    private static void addAuthored(List<DecorationEntry> entries, Set<String> occupied,
                                    TilePlacement tile, LoadedSpec.RoomContent content,
                                    DungeonConfig config) {
        for (LoadedSpec.Spawner spawner : content.spawners()) {
            for (int i = 0; i < spawner.count(); i++) {
                TilePlacement.PlacedSocket socket = nextSocket(tile, "spawn", occupied, config);
                add(entries, occupied, new DecorationEntry(DecorationType.SPAWNER,
                        socket.x(), socket.y(), socket.z(), BlockKinds.SPAWNER,
                        CompoundData.of("entity", spawner.entity())));
            }
        }
        for (LoadedSpec.Chest chest : content.chests()) {
            TilePlacement.PlacedSocket socket = nextSocket(tile, "loot", occupied, config);
            add(entries, occupied, new DecorationEntry(DecorationType.LOOT_CHEST,
                    socket.x(), socket.y(), socket.z(), BlockKinds.CHEST,
                    CompoundData.of("loot_table", chest.lootTable())));
        }
        for (LoadedSpec.Trap trap : content.traps()) {
            TilePlacement.PlacedSocket socket = nextSocket(tile, "trap", occupied, config);
            BlockKind block = trap.kind().equals("pit") ? BlockKinds.LAVA : BlockKinds.STONE_PRESSURE_PLATE;
            add(entries, occupied, new DecorationEntry(DecorationType.TRAP,
                    socket.x(), socket.y(), socket.z(), block,
                    CompoundData.of("trap_id", trap.kind())));
        }
        for (LoadedSpec.Lock lock : content.locks()) {
            TilePlacement.PlacedSocket socket = nextSocket(tile, "door", occupied, config);
            add(entries, occupied, new DecorationEntry(DecorationType.LOCKED_DOOR,
                    socket.x(), socket.y(), socket.z(), BlockKinds.IRON_DOOR,
                    CompoundData.of("key_id", lock.keyId(), "locked", "true")));
        }
        for (LoadedSpec.Key key : content.keys()) {
            TilePlacement.PlacedSocket socket = nextSocket(tile, "key", occupied, config);
            add(entries, occupied, new DecorationEntry(DecorationType.KEY_ITEM,
                    socket.x(), socket.y(), socket.z(), BlockKinds.CHISELED_STONE_BRICKS,
                    CompoundData.of("key_id", key.keyId(), "display_name", "Dungeon Key")));
        }
    }

    private static TilePlacement.PlacedSocket nextSocket(TilePlacement tile, String tag,
                                                         Set<String> occupied, DungeonConfig config) {
        for (TilePlacement.PlacedSocket socket : tile.sockets(config.floorHeight())) {
            if (!socket.hasTag(tag)) continue;
            if (!occupied.contains(socket.x() + ":" + socket.y() + ":" + socket.z())) return socket;
        }
        throw new IllegalStateException("tile " + tile.tile().id() + " for node " + tile.nodeId()
                + " has no free authored socket tagged " + tag);
    }

    private static void add(List<DecorationEntry> entries, Set<String> occupied, DecorationEntry entry) {
        if (!occupied.add(key(entry))) {
            throw new IllegalStateException("authored content collision at "
                    + entry.x() + "," + entry.y() + "," + entry.z());
        }
        entries.add(entry);
    }

    private static String key(DecorationEntry entry) {
        return entry.x() + ":" + entry.y() + ":" + entry.z();
    }
}
