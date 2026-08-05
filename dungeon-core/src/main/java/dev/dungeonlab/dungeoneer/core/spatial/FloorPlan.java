package dev.dungeonlab.dungeoneer.core.spatial;

import java.util.List;

/**
 * Result of spatial planning: placed rooms plus reserved vertical shaft
 * columns (one per floor transition, shared across all floors).
 */
public record FloorPlan(List<RoomVolume> rooms, List<Rect> shafts) {

    public FloorPlan {
        rooms = List.copyOf(rooms);
        shafts = List.copyOf(shafts);
    }

    public RoomVolume room(int nodeId) {
        return rooms.stream()
                .filter(r -> r.nodeId() == nodeId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no room for node " + nodeId));
    }

    /** Deterministic canonical form for equality checks in tests. */
    public String canonical() {
        StringBuilder sb = new StringBuilder();
        for (RoomVolume room : rooms) {
            sb.append(room.nodeId()).append(':')
                    .append(room.rect().x()).append(',').append(room.rect().z()).append(',')
                    .append(room.rect().width()).append(',').append(room.rect().length()).append(',')
                    .append(room.floor()).append(',').append(room.interiorHeight()).append(';');
        }
        sb.append('|');
        for (Rect shaft : shafts) {
            sb.append(shaft.x()).append(',').append(shaft.z()).append(',')
                    .append(shaft.width()).append(',').append(shaft.length()).append(';');
        }
        return sb.toString();
    }
}
