package dev.dungeonlab.dungeoneer.core.tile;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;

import java.util.List;
import java.util.Set;

public final class TileFixtures {
    private TileFixtures() {
    }

    public static TileCatalog debug() {
        return new TileCatalog("debug", List.of(new TileDefinition(
                "room", "tilesets/debug/room.nbt", 16, 8, 16,
                Set.of(Role.values()), Set.of(Archetype.values()), 2, Set.of(TileRotation.values()),
                List.of(
                        new TilePort("north-left", 4, 1, 0, TileFacing.NORTH, 3),
                        new TilePort("north", 8, 1, 0, TileFacing.NORTH, 3),
                        new TilePort("north-right", 12, 1, 0, TileFacing.NORTH, 3),
                        new TilePort("east-top", 15, 1, 4, TileFacing.EAST, 3),
                        new TilePort("east", 15, 1, 8, TileFacing.EAST, 3),
                        new TilePort("east-bottom", 15, 1, 12, TileFacing.EAST, 3),
                        new TilePort("south-left", 4, 1, 15, TileFacing.SOUTH, 3),
                        new TilePort("south", 8, 1, 15, TileFacing.SOUTH, 3),
                        new TilePort("south-right", 12, 1, 15, TileFacing.SOUTH, 3),
                        new TilePort("west-top", 0, 1, 4, TileFacing.WEST, 3),
                        new TilePort("west", 0, 1, 8, TileFacing.WEST, 3),
                        new TilePort("west-bottom", 0, 1, 12, TileFacing.WEST, 3)),
                List.of(
                        new TileSocket("spawn-a", 4, 1, 4, Set.of("spawn")),
                        new TileSocket("spawn-b", 11, 1, 4, Set.of("spawn")),
                        new TileSocket("spawn-c", 4, 1, 11, Set.of("spawn")),
                        new TileSocket("loot-a", 11, 1, 11, Set.of("loot")),
                        new TileSocket("loot-b", 8, 1, 8, Set.of("loot")),
                        new TileSocket("key", 7, 1, 7, Set.of("key")),
                        new TileSocket("light", 8, 5, 8, Set.of("light")),
                        new TileSocket("trap", 3, 1, 8, Set.of("trap")),
                        new TileSocket("door", 12, 1, 8, Set.of("door"))))));
    }
}
