package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns graph edges into deterministic grid corridors between authored tile
 * ports. Same-floor routes use breadth-first search around every other tile
 * footprint. Cross-floor routes use one reserved shaft transition per floor.
 */
public final class ConnectorRouter {

    public List<Route> route(ProgressionGraph graph, FloorPlan plan) {
        List<Route> routes = new ArrayList<>();
        Map<Integer, Set<String>> usedPorts = new HashMap<>();
        for (GraphEdge edge : graph.edges()) {
            routes.add(routeOne(edge, plan, usedPorts));
        }
        return routes;
    }

    private Route routeOne(GraphEdge edge, FloorPlan plan, Map<Integer, Set<String>> usedPorts) {
        TilePlacement from = plan.tile(edge.from());
        TilePlacement to = plan.tile(edge.to());

        if (from.floor() == to.floor()) {
            PortPair pair = choosePorts(from, to, usedPorts);
            markUsed(usedPorts, pair.from());
            markUsed(usedPorts, pair.to());
            List<CorridorPoint> path = pathBetween(
                    new CorridorPoint(pair.from().x(), pair.from().z(), from.floor()),
                    new CorridorPoint(pair.to().x(), pair.to().z(), to.floor()),
                    from.floor(), plan);
            return new Route(edge, List.of(new Corridor(from.floor(), path)));
        }

        List<RouteSegment> segments = new ArrayList<>();
        int lowerFloor = Math.min(from.floor(), to.floor());
        int upperFloor = Math.max(from.floor(), to.floor());
        TilePlacement lowerTile = from.floor() < to.floor() ? from : to;
        TilePlacement upperTile = from.floor() < to.floor() ? to : from;

        Rect entryShaft = shaftForTransition(plan, lowerFloor);
        TilePlacement.PlacedPort lowerPort = choosePort(
                lowerTile, entryShaft.centerX(), entryShaft.centerZ(), usedPorts);
        markUsed(usedPorts, lowerPort);
        CorridorPoint lowerRoomPoint = new CorridorPoint(lowerPort.x(), lowerPort.z(), lowerFloor);
        CorridorPoint lowerShaftPoint = shaftPort(entryShaft, lowerTile.rect(), lowerFloor);
        segments.add(new Corridor(lowerFloor, pathBetween(
                lowerRoomPoint, lowerShaftPoint, lowerFloor, plan)));

        for (int floor = lowerFloor; floor < upperFloor; floor++) {
            Rect shaft = shaftForTransition(plan, floor);
            segments.add(new VerticalConnector(shaft, floor, floor + 1));
            if (floor + 1 < upperFloor) {
                Rect nextShaft = shaftForTransition(plan, floor + 1);
                segments.add(new Corridor(floor + 1, pathBetween(
                        shaftPort(shaft, nextShaft, floor + 1),
                        shaftPort(nextShaft, shaft, floor + 1),
                        floor + 1, plan)));
            }
        }

        Rect exitShaft = shaftForTransition(plan, upperFloor - 1);
        TilePlacement.PlacedPort upperPort = choosePort(
                upperTile, exitShaft.centerX(), exitShaft.centerZ(), usedPorts);
        markUsed(usedPorts, upperPort);
        CorridorPoint upperShaftPoint = shaftPort(exitShaft, upperTile.rect(), upperFloor);
        CorridorPoint upperRoomPoint = new CorridorPoint(upperPort.x(), upperPort.z(), upperFloor);
        segments.add(new Corridor(upperFloor, pathBetween(
                upperShaftPoint, upperRoomPoint, upperFloor, plan)));
        return new Route(edge, segments);
    }

    private PortPair choosePorts(TilePlacement from, TilePlacement to,
                                 Map<Integer, Set<String>> usedPorts) {
        List<TilePlacement.PlacedPort> fromPorts = availablePorts(from, usedPorts);
        List<TilePlacement.PlacedPort> toPorts = availablePorts(to, usedPorts);
        TilePlacement.PlacedPort bestFrom = null;
        TilePlacement.PlacedPort bestTo = null;
        int bestScore = Integer.MAX_VALUE;
        for (TilePlacement.PlacedPort fromPort : fromPorts) {
            for (TilePlacement.PlacedPort toPort : toPorts) {
                int dx = Integer.signum(toPort.x() - fromPort.x());
                int dz = Integer.signum(toPort.z() - fromPort.z());
                int directionPenalty = 0;
                if (fromPort.facing().dx() != dx || fromPort.facing().dz() != dz) directionPenalty += 1000;
                if (toPort.facing().dx() != -dx || toPort.facing().dz() != -dz) directionPenalty += 1000;
                int score = directionPenalty + Math.abs(toPort.x() - fromPort.x())
                        + Math.abs(toPort.z() - fromPort.z());
                if (score < bestScore) {
                    bestScore = score;
                    bestFrom = fromPort;
                    bestTo = toPort;
                }
            }
        }
        if (bestFrom == null) {
            throw new IllegalStateException("no unused ports connect tiles "
                    + from.tile().id() + " and " + to.tile().id());
        }
        return new PortPair(bestFrom, bestTo);
    }

    private TilePlacement.PlacedPort choosePort(TilePlacement tile, int targetX, int targetZ,
                                                Map<Integer, Set<String>> usedPorts) {
        TilePlacement.PlacedPort best = null;
        int bestScore = Integer.MAX_VALUE;
        for (TilePlacement.PlacedPort port : availablePorts(tile, usedPorts)) {
            int dx = Integer.signum(targetX - port.x());
            int dz = Integer.signum(targetZ - port.z());
            int penalty = port.facing().dx() == dx && port.facing().dz() == dz ? 0 : 1000;
            int score = penalty + Math.abs(targetX - port.x()) + Math.abs(targetZ - port.z());
            if (score < bestScore) {
                bestScore = score;
                best = port;
            }
        }
        if (best == null) throw new IllegalStateException("no unused port on tile " + tile.tile().id());
        return best;
    }

    private List<TilePlacement.PlacedPort> availablePorts(
            TilePlacement tile, Map<Integer, Set<String>> usedPorts) {
        Set<String> used = usedPorts.getOrDefault(tile.nodeId(), Set.of());
        return tile.ports(1_000_000).stream()
                .filter(port -> !used.contains(port.id()))
                .toList();
    }

    private void markUsed(Map<Integer, Set<String>> usedPorts, TilePlacement.PlacedPort port) {
        usedPorts.computeIfAbsent(port.nodeId(), ignored -> new HashSet<>()).add(port.id());
    }

    /** Shaft column connecting {@code floor} to {@code floor + 1}. */
    private Rect shaftForTransition(FloorPlan plan, int floor) {
        List<Rect> shafts = plan.shafts();
        if (shafts.isEmpty()) {
            throw new IllegalStateException("no shaft columns available for a cross-floor edge");
        }
        return shafts.get(Math.min(floor, shafts.size() - 1));
    }

    /** Point on the shaft interior nearest the target room. */
    private CorridorPoint shaftPort(Rect shaft, Rect target, int floor) {
        int dx = target.centerX() - shaft.centerX();
        int dz = target.centerZ() - shaft.centerZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            int x = dx >= 0 ? shaft.centerX() + 2 : shaft.centerX() - 2;
            return new CorridorPoint(x, shaft.centerZ(), floor);
        }
        int z = dz >= 0 ? shaft.centerZ() + 2 : shaft.centerZ() - 2;
        return new CorridorPoint(shaft.centerX(), z, floor);
    }

    private List<CorridorPoint> pathBetween(CorridorPoint start, CorridorPoint goal, int floor,
                                            FloorPlan plan) {
        if (start.x() == goal.x() && start.z() == goal.z()) {
            CorridorPoint alternate = new CorridorPoint(start.x() + 1, start.z(), floor);
            return List.of(start, alternate);
        }
        int maxX = plan.tiles().stream().mapToInt(tile -> tile.rect().x() + tile.rect().width()).max()
                .orElse(0);
        int maxZ = plan.tiles().stream().mapToInt(tile -> tile.rect().z() + tile.rect().length()).max()
                .orElse(0);
        for (Rect shaft : plan.shafts()) {
            maxX = Math.max(maxX, shaft.x() + shaft.width());
            maxZ = Math.max(maxZ, shaft.z() + shaft.length());
        }
        maxX += 8;
        maxZ += 8;

        GridPoint source = new GridPoint(start.x(), start.z());
        GridPoint target = new GridPoint(goal.x(), goal.z());
        ArrayDeque<GridPoint> queue = new ArrayDeque<>();
        Map<GridPoint, GridPoint> previous = new HashMap<>();
        Set<GridPoint> visited = new HashSet<>();
        queue.add(source);
        visited.add(source);
        while (!queue.isEmpty()) {
            GridPoint current = queue.removeFirst();
            if (current.equals(target)) return reconstruct(previous, current, floor);
            for (int[] direction : directions(current, target)) {
                GridPoint next = new GridPoint(current.x() + direction[0], current.z() + direction[1]);
                if (next.x() < 0 || next.z() < 0 || next.x() >= maxX || next.z() >= maxZ) continue;
                if (!visited.add(next) || blocked(next, floor, start, goal, plan)) continue;
                previous.put(next, current);
                queue.addLast(next);
            }
        }
        throw new IllegalStateException("no corridor path between " + start + " and " + goal);
    }

    private boolean blocked(GridPoint point, int floor, CorridorPoint start,
                            CorridorPoint goal, FloorPlan plan) {
        boolean endpoint = (point.x() == start.x() && point.z() == start.z())
                || (point.x() == goal.x() && point.z() == goal.z());
        for (TilePlacement tile : plan.tiles()) {
            if (tile.floor() != floor) continue;
            if (tile.rect().contains(point.x(), point.z()) && !endpoint) return true;
        }
        for (Rect shaft : plan.shafts()) {
            if (!shaft.contains(point.x(), point.z()) || endpoint) continue;
            if (!shaftPassage(point, shaft, start, goal)) return true;
        }
        return false;
    }
    private boolean shaftPassage(GridPoint point, Rect shaft,
                                 CorridorPoint start, CorridorPoint goal) {
        for (CorridorPoint endpoint : List.of(start, goal)) {
            if (!shaft.contains(endpoint.x(), endpoint.z())) continue;
            if (point.x() == endpoint.x() || point.z() == endpoint.z()) return true;
        }
        return false;
    }

    private List<CorridorPoint> reconstruct(Map<GridPoint, GridPoint> previous,
                                             GridPoint current, int floor) {
        List<CorridorPoint> path = new ArrayList<>();
        while (current != null) {
            path.add(new CorridorPoint(current.x(), current.z(), floor));
            current = previous.get(current);
        }
        java.util.Collections.reverse(path);
        return path;
    }

    private List<int[]> directions(GridPoint current, GridPoint target) {
        List<int[]> directions = new ArrayList<>(4);
        if (target.x() > current.x()) directions.add(new int[]{1, 0});
        if (target.x() < current.x()) directions.add(new int[]{-1, 0});
        if (target.z() > current.z()) directions.add(new int[]{0, 1});
        if (target.z() < current.z()) directions.add(new int[]{0, -1});
        for (int[] direction : List.of(new int[]{1, 0}, new int[]{-1, 0},
                new int[]{0, 1}, new int[]{0, -1})) {
            boolean present = directions.stream()
                    .anyMatch(existing -> existing[0] == direction[0] && existing[1] == direction[1]);
            if (!present) directions.add(direction);
        }
        return directions;
    }

    private record GridPoint(int x, int z) {
    }

    private record PortPair(TilePlacement.PlacedPort from, TilePlacement.PlacedPort to) {
    }
}
