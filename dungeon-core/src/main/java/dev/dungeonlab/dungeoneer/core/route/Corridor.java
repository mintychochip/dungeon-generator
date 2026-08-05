package dev.dungeonlab.dungeoneer.core.route;

import java.util.List;

/**
 * One corridor run on a single floor: a centerline that the blueprint
 * builder expands to {@link #WIDTH} wide and {@link #INTERIOR_HEIGHT} tall.
 */
public record Corridor(int floor, List<CorridorPoint> centerline) implements RouteSegment {

    public static final int WIDTH = 3;
    public static final int INTERIOR_HEIGHT = 4;

    public Corridor {
        if (centerline.size() < 2) {
            throw new IllegalArgumentException("corridor centerline needs at least 2 points");
        }
        centerline = List.copyOf(centerline);
    }

    public CorridorPoint start() {
        return centerline.get(0);
    }

    public CorridorPoint end() {
        return centerline.get(centerline.size() - 1);
    }
}
