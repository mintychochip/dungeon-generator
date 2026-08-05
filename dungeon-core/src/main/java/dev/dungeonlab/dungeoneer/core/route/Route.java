package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;

import java.util.List;

/**
 * Full physical route for one graph edge: an ordered chain of corridors and
 * vertical connectors. Same-floor edges are a single corridor; edges spanning
 * N floors chain corridor → vertical → corridor … through one shaft column
 * per transition.
 */
public record Route(GraphEdge edge, List<RouteSegment> segments) {

    public Route {
        segments = List.copyOf(segments);
    }

    public List<Corridor> corridors() {
        return segments.stream().filter(Corridor.class::isInstance)
                .map(Corridor.class::cast).toList();
    }

    public List<VerticalConnector> verticals() {
        return segments.stream().filter(VerticalConnector.class::isInstance)
                .map(VerticalConnector.class::cast).toList();
    }
}
