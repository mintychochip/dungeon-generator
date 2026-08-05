package dev.dungeonlab.dungeoneer.core.route;

/** One element of a physical route: a same-floor corridor or a vertical link. */
public sealed interface RouteSegment permits Corridor, VerticalConnector {
}
