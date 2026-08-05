package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.spatial.Rect;

/**
 * Vertical link between two ADJACENT floors inside a reserved shaft column
 * (stairs or ladders). {@code toFloor} is always {@code fromFloor + 1}.
 */
public record VerticalConnector(Rect shaft, int fromFloor, int toFloor) implements RouteSegment {

    public VerticalConnector {
        if (toFloor != fromFloor + 1) {
            throw new IllegalArgumentException(
                    "vertical connector must span exactly one floor transition: "
                            + fromFloor + " -> " + toFloor);
        }
    }
}
