package dev.dungeonlab.dungeoneer.core.blueprint;

import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.Corridor;
import dev.dungeonlab.dungeoneer.core.route.CorridorPoint;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.route.VerticalConnector;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Emits only shared dungeon infrastructure. Authored tile structures own all
 * room floors, walls, ceilings, openings, pillars, platforms, and interior air.
 */
public final class BlueprintBuilder {

    private final DungeonConfig config;

    public BlueprintBuilder(DungeonConfig config) {
        this.config = config.validate();
    }

    public Blueprint build(FloorPlan plan, List<Route> routes) {
        Blueprint blueprint = new Blueprint(
                config.width(), config.floors() * config.floorHeight(), config.length());
        Set<Long> floorCells = new HashSet<>();
        for (Route route : routes) {
            for (Corridor corridor : route.corridors()) {
                collectFloor(floorCells, corridor, plan);
            }
        }
        for (long packed : floorCells) {
            int x = unpackX(packed);
            int z = unpackZ(packed);
            int floor = unpackFloor(packed);
            int baseY = floor * config.floorHeight();
            int ceilingY = baseY + Corridor.INTERIOR_HEIGHT + 1;
            blueprint.set(x, baseY, z, corridorFloor(floor));
            for (int y = baseY + 1; y <= baseY + Corridor.INTERIOR_HEIGHT; y++) {
                blueprint.set(x, y, z, BlockKinds.CAVE_AIR);
            }
            blueprint.set(x, ceilingY, z, BlockKinds.STONE_BRICKS);
        }
        int[][] cardinals = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (long packed : floorCells) {
            int x = unpackX(packed);
            int z = unpackZ(packed);
            int floor = unpackFloor(packed);
            int baseY = floor * config.floorHeight();
            int ceilingY = baseY + Corridor.INTERIOR_HEIGHT + 1;
            for (int[] delta : cardinals) {
                int wx = x + delta[0];
                int wz = z + delta[1];
                if (!inBounds(wx, wz) || floorCells.contains(pack(wx, wz, floor))) continue;
                if (insideTile(plan, floor, wx, wz)) continue;
                blueprint.set(wx, baseY, wz, corridorFloor(floor));
                for (int y = baseY + 1; y <= baseY + Corridor.INTERIOR_HEIGHT; y++) {
                    blueprint.set(wx, y, wz, BlockKinds.STONE_BRICKS);
                }
                blueprint.set(wx, ceilingY, wz, BlockKinds.STONE_BRICKS);
            }
        }
        for (Route route : routes) {
            route.verticals().forEach(vertical -> drawShaft(blueprint, vertical));
        }
        return blueprint;
    }

    private void collectFloor(Set<Long> floorCells, Corridor corridor, FloorPlan plan) {
        for (CorridorPoint point : corridor.centerline()) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int x = point.x() + dx;
                    int z = point.z() + dz;
                    if (!inBounds(x, z) || insideTile(plan, corridor.floor(), x, z)) continue;
                    floorCells.add(pack(x, z, corridor.floor()));
                }
            }
        }
    }

    private boolean inBounds(int x, int z) {
        return x >= 0 && z >= 0 && x < config.width() && z < config.length();
    }

    private static boolean insideTile(FloorPlan plan, int floor, int x, int z) {
        for (TilePlacement tile : plan.tiles()) {
            if (tile.floor() == floor && tile.rect().contains(x, z)) return true;
        }
        return false;
    }

    private static long pack(int x, int z, int floor) {
        return ((long) floor << 48) | ((long) (x & 0xFFFF) << 32) | (z & 0xFFFF);
    }

    private static int unpackX(long packed) {
        return (int) ((packed >>> 32) & 0xFFFF);
    }

    private static int unpackZ(long packed) {
        return (int) (packed & 0xFFFF);
    }

    private static int unpackFloor(long packed) {
        return (int) (packed >>> 48);
    }

    private BlockKind corridorFloor(int floor) {
        return switch (floor % 3) {
            case 0 -> BlockKinds.STONE_BRICKS;
            case 1 -> BlockKinds.POLISHED_BLACKSTONE;
            default -> BlockKinds.DEEPSLATE_BRICKS;
        };
    }

    /** Structural shaft shell and climbable air column between adjacent floors. */
    private void drawShaft(Blueprint blueprint, VerticalConnector vertical) {
        int fromBaseY = vertical.fromFloor() * config.floorHeight();
        int toBaseY = vertical.toFloor() * config.floorHeight();
        Rect shaft = vertical.shaft();
        int cx = shaft.centerX();
        int cz = shaft.centerZ();

        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                if (x < 0 || x >= config.width() || z < 0 || z >= config.length()) continue;
                boolean boundary = x == cx - 2 || x == cx + 2 || z == cz - 2 || z == cz + 2;
                blueprint.set(x, fromBaseY, z, BlockKinds.STONE_BRICKS);
                if (boundary) {
                    for (int y = fromBaseY + 1; y <= toBaseY + 4; y++) {
                        blueprint.set(x, y, z, BlockKinds.STONE_BRICKS);
                    }
                } else {
                    for (int y = fromBaseY + 1; y < toBaseY; y++) {
                        blueprint.set(x, y, z, BlockKinds.AIR);
                    }
                    blueprint.set(x, toBaseY, z, BlockKinds.STONE_BRICKS);
                    for (int y = toBaseY + 1; y <= toBaseY + 3; y++) {
                        blueprint.set(x, y, z, BlockKinds.AIR);
                    }
                }
            }
        }
        for (int y = fromBaseY + 1; y <= toBaseY + 1; y++) {
            blueprint.set(cx - 1, y, cz, new BlockKind("ladder",
                    java.util.Map.of("facing", "east")));
        }
    }
}
