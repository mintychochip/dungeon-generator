package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.Role;

/**
 * Placed room: the graph node it embeds, its footprint rect, floor level and
 * interior height. Interior volume starts 1 above the floor slab, so the
 * total occupied height is {@code interiorHeight + 2} (slab + ceiling).
 */
public record RoomVolume(int nodeId, Role role, Archetype archetype,
                         Rect rect, int floor, int interiorHeight) {

    public RoomVolume {
        if (interiorHeight < 3) {
            throw new IllegalArgumentException("interior height must be >= 3: " + interiorHeight);
        }
        if (floor < 0) {
            throw new IllegalArgumentException("floor must be >= 0");
        }
    }

    /** Y offset of the room's floor slab relative to the dungeon base. */
    public int baseY(int floorHeight) {
        return floor * floorHeight;
    }
}
