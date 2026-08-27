package dev.dungeonlab.dungeoneer.core.tile;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.compiled.TileCatalogLoader;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TileCatalogLoaderTest {

    @Test
    void loadsTileMetadataAndRotatesPorts() {
        TileCatalog catalog = TileCatalogLoader.parse(validJson(), "debug");
        TileDefinition tile = catalog.require("room");

        assertEquals("debug", catalog.id());
        assertTrue(tile.roles().contains(Role.BOSS));
        assertEquals(16, tile.width());
        assertEquals(8, tile.height());
        assertEquals(16, tile.length());

        TilePlacement placement = new TilePlacement(
                4, Role.BOSS, Archetype.BOSS_ARENA, tile, new Rect(20, 30, 16, 16), 1,
                TileRotation.CLOCKWISE_90);
        TilePlacement.PlacedPort east = placement.ports(48).stream()
                .filter(port -> port.id().equals("north"))
                .findFirst()
                .orElseThrow();

        assertEquals(35, east.x());
        assertEquals(49, east.y());
        assertEquals(38, east.z());
        assertEquals(TileFacing.EAST, east.facing());
    }

    @Test
    void rejectsTilePortThatDoesNotTouchItsDeclaredSide() {
        String invalid = validJson().replace("\"z\": 0, \"facing\": \"north\"", "\"z\": 1, \"facing\": \"north\"");
        assertThrows(IllegalArgumentException.class,
                () -> TileCatalogLoader.parse(invalid, "invalid"));
    }

    @Test
    void loadsFromInputStream() {
        TileCatalog catalog = TileCatalogLoader.load(
                new ByteArrayInputStream(validJson().getBytes(StandardCharsets.UTF_8)), "stream");
        assertEquals("debug", catalog.id());
    }

    private static String validJson() {
        return """
                {
                  "version": 1,
                  "id": "debug",
                  "tiles": [{
                    "id": "room",
                    "structure": "tilesets/debug/room.nbt",
                    "size": {"width": 16, "height": 8, "length": 16},
                    "roles": ["entrance", "boss"],
                    "archetypes": ["entrance_hall", "boss_arena"],
                    "clearance": 2,
                    "rotations": ["none", "clockwise_90"],
                    "ports": [
                      {"id": "north", "x": 8, "y": 1, "z": 0, "facing": "north", "width": 3},
                      {"id": "east", "x": 15, "y": 1, "z": 8, "facing": "east", "width": 3},
                      {"id": "south", "x": 8, "y": 1, "z": 15, "facing": "south", "width": 3},
                      {"id": "west", "x": 0, "y": 1, "z": 8, "facing": "west", "width": 3}
                    ],
                    "sockets": [
                      {"id": "center", "x": 8, "y": 1, "z": 8, "tags": ["spawn", "loot", "key", "light"]}
                    ]
                  }]
                }
                """;
    }
}
