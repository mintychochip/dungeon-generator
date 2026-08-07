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
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.RoomVolume;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Replaces role defaults with authored room content where a type is declared. */
public final class ContentSpecAdapter {
    private ContentSpecAdapter() {
    }

    public static DecorationPlan apply(ProgressionGraph graph, FloorPlan floorPlan,
                                       List<Route> routes, DungeonConfig config,
                                       Map<Integer, LoadedSpec.RoomContent> authored) {
        DecorationPlan defaults = new DecorationPlanner(config.seed() ^ 0xD00D_BAAD_CAFE_1234L)
                .plan(graph, floorPlan, routes, config);
        if (authored.isEmpty()) return defaults;

        Map<Integer, RoomVolume> rooms = new HashMap<>();
        for (RoomVolume room : floorPlan.rooms()) rooms.put(room.nodeId(), room);
        Map<Integer, Set<DecorationType>> replaced = new HashMap<>();
        for (Map.Entry<Integer, LoadedSpec.RoomContent> entry : authored.entrySet()) {
            if (!rooms.containsKey(entry.getKey())) {
                throw new IllegalArgumentException("content references unknown node " + entry.getKey());
            }
            replaced.put(entry.getKey(), types(entry.getValue()));
        }

        List<DecorationEntry> entries = new ArrayList<>();
        for (DecorationEntry entry : defaults.entries()) {
            int roomId = roomContaining(entry, rooms, config);
            Set<DecorationType> types = replaced.get(roomId);
            if (types == null || !types.contains(entry.type())) entries.add(entry);
        }

        Set<String> occupied = new HashSet<>();
        for (DecorationEntry entry : entries) occupied.add(key(entry));
        for (Map.Entry<Integer, LoadedSpec.RoomContent> entry : authored.entrySet()) {
            addAuthored(entries, occupied, rooms.get(entry.getKey()), entry.getValue(), config);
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

    private static int roomContaining(DecorationEntry entry, Map<Integer, RoomVolume> rooms,
                                      DungeonConfig config) {
        for (RoomVolume room : rooms.values()) {
            int baseY = room.baseY(config.floorHeight());
            if (entry.y() >= baseY && entry.y() < baseY + config.floorHeight()
                    && room.rect().contains(entry.x(), entry.z())) return room.nodeId();
        }
        return -1;
    }

    private static void addAuthored(List<DecorationEntry> entries, Set<String> occupied,
                                    RoomVolume room, LoadedSpec.RoomContent content,
                                    DungeonConfig config) {
        int y = room.baseY(config.floorHeight()) + 1;
        int ordinal = 0;
        for (LoadedSpec.Spawner spawner : content.spawners()) {
            for (int i = 0; i < spawner.count(); i++) {
                int[] point = nextPoint(room, occupied, ordinal++, y);
                add(entries, occupied, new DecorationEntry(DecorationType.SPAWNER,
                        point[0], y, point[1], BlockKinds.SPAWNER,
                        CompoundData.of("entity", spawner.entity())));
            }
        }
        for (LoadedSpec.Chest chest : content.chests()) {
            int[] point = nextPoint(room, occupied, ordinal++, y);
            add(entries, occupied, new DecorationEntry(DecorationType.LOOT_CHEST,
                    point[0], y, point[1], BlockKinds.CHEST,
                    CompoundData.of("loot_table", chest.lootTable())));
        }
        for (LoadedSpec.Trap trap : content.traps()) {
            int[] point = nextPoint(room, occupied, ordinal++, y);
            BlockKind block = trap.kind().equals("pit") ? BlockKinds.LAVA : BlockKinds.STONE_PRESSURE_PLATE;
            add(entries, occupied, new DecorationEntry(DecorationType.TRAP,
                    point[0], y, point[1], block,
                    CompoundData.of("trap_id", trap.kind())));
        }
        for (LoadedSpec.Lock lock : content.locks()) {
            int[] point = nextPoint(room, occupied, ordinal++, y);
            add(entries, occupied, new DecorationEntry(DecorationType.LOCKED_DOOR,
                    point[0], y, point[1], BlockKinds.IRON_DOOR,
                    CompoundData.of("key_id", lock.keyId(), "locked", "true")));
        }
        for (LoadedSpec.Key key : content.keys()) {
            int[] point = nextPoint(room, occupied, ordinal++, y);
            add(entries, occupied, new DecorationEntry(DecorationType.KEY_ITEM,
                    point[0], y, point[1], BlockKinds.CHISELED_STONE_BRICKS,
                    CompoundData.of("key_id", key.keyId(), "display_name", "Dungeon Key")));
        }
    }

    private static int[] nextPoint(RoomVolume room, Set<String> occupied, int ordinal, int y) {
        Rect rect = room.rect();
        int width = Math.max(1, rect.width() - 2);
        int length = Math.max(1, rect.length() - 2);
        int total = width * length;
        for (int offset = 0; offset < total; offset++) {
            int slot = Math.floorMod(ordinal + offset, total);
            int x = rect.x() + 1 + slot % width;
            int z = rect.z() + 1 + slot / width;
            if (!occupied.contains(x + ":" + y + ":" + z)) return new int[]{x, z};
        }
        throw new IllegalStateException("no free interior cell for authored content in room " + room.nodeId());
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
