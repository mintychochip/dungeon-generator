package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationType;
import dev.dungeonlab.dungeoneer.core.generator.DungeonGenerator;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContentSpecAdapterTest {
    private static LoadedSpec.Explicit explicit(LoadedSpec.RoomContent content) {
        return new LoadedSpec.Explicit(
                new DungeonConfig(42, 256, 256, 1, 48,
                        new dev.dungeonlab.dungeoneer.core.model.StyleMix(0.7, 0.2, 0.1)),
                List.of(
                        new LoadedSpec.Node(0, "entrance", 0, "entrance_hall", null, null),
                        new LoadedSpec.Node(1, "hub", 0, "hub_hall", null, null),
                        new LoadedSpec.Node(2, "miniboss", 0, "miniboss_chamber", null, "key_miniboss"),
                        new LoadedSpec.Node(3, "boss", 0, "boss_arena", null, null)),
                List.of(
                        new LoadedSpec.Edge(0, 1, "path", null),
                        new LoadedSpec.Edge(1, 2, "path", null),
                        new LoadedSpec.Edge(2, 3, "locked", "key_miniboss")),
                Map.of(2, content));
    }

    @Test
    void authoredSpawnerAndChestReplaceDefaultsInThatRoom() {
        LoadedSpec.Explicit spec = explicit(new LoadedSpec.RoomContent(
                List.of(new LoadedSpec.Spawner("wither_skeleton", 2)),
                List.of(new LoadedSpec.Chest("dungeoneer/authored")),
                List.of(), List.of(), List.of()));
        DungeonSpec generated = new DungeonGenerator().generate(
                LoadedSpec.explicit("authored", spec), TileFixtures.debug());

        List<DecorationEntry> spawners = generated.decorations().ofType(DecorationType.SPAWNER);
        List<DecorationEntry> chests = generated.decorations().ofType(DecorationType.LOOT_CHEST);
        assertEquals(5, spawners.size(), "2 authored miniboss + 3 default boss");
        assertEquals(2, chests.size(), "1 authored miniboss + 1 default boss");
        assertTrue(spawners.stream().anyMatch(e -> "wither_skeleton".equals(e.data().get("entity"))));
        assertTrue(chests.stream().anyMatch(e -> "dungeoneer/authored".equals(e.data().get("loot_table"))));
    }

    @Test
    void authoredKeyReplacesGraphGeneratedKeyInThatRoom() {
        LoadedSpec.Explicit spec = explicit(new LoadedSpec.RoomContent(
                List.of(), List.of(), List.of(), List.of(),
                List.of(new LoadedSpec.Key("key_miniboss"))));
        DungeonSpec generated = new DungeonGenerator().generate(
                LoadedSpec.explicit("key", spec), TileFixtures.debug());
        long keys = generated.decorations().entries().stream()
                .filter(e -> e.type() == DecorationType.KEY_ITEM)
                .filter(e -> "key_miniboss".equals(e.data().get("key_id")))
                .count();
        assertEquals(1, keys);
    }
}
