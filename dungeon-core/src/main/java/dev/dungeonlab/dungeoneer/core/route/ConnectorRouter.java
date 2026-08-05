package dev.dungeonlab.dungeoneer.core.route;

import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.Rect;
import dev.dungeonlab.dungeoneer.core.spatial.RoomVolume;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns every graph edge into a physical route. Same-floor edges become one
 * L-shaped (or straight) corridor between door ports on the two room
 * borders. Cross-floor edges chain corridor → vertical → corridor through one
 * reserved shaft column per floor transition, so an edge spanning N floors
 * uses N vertical connectors. Fully deterministic — no randomness here.
 */
public final class ConnectorRouter {

    public List<Route> route(ProgressionGraph graph, FloorPlan plan) {
        List<Route> routes = new ArrayList<>();
        for (GraphEdge edge : graph.edges()) {
            routes.add(routeOne(edge, plan));
        }
        return routes;
    }

    private Route routeOne(GraphEdge edge, FloorPlan plan) {
        RoomVolume from = plan.room(edge.from());
        RoomVolume to = plan.room(edge.to());

        if (from.floor() == to.floor()) {
            CorridorPoint a = doorPort(from.rect(), to.rect(), from.floor());
            CorridorPoint b = doorPort(to.rect(), from.rect(), from.floor());
            List<CorridorPoint> path = pathBetween(a, b, from.floor(), plan, from.nodeId(), to.nodeId());
            return new Route(edge, List.of(new Corridor(from.floor(), path)));
        }

        List<RouteSegment> segments = new ArrayList<>();
        int lowerFloor = Math.min(from.floor(), to.floor());
        int upperFloor = Math.max(from.floor(), to.floor());
        RoomVolume lowerRoom = from.floor() < to.floor() ? from : to;
        RoomVolume upperRoom = from.floor() < to.floor() ? to : from;

        // Corridor from the lower room to the first shaft.
        Rect entryShaft = shaftForTransition(plan, lowerFloor);
        segments.add(new Corridor(lowerFloor, pathBetween(
                doorPort(lowerRoom.rect(), entryShaft, lowerFloor),
                shaftPort(entryShaft, lowerRoom.rect(), lowerFloor),
                lowerFloor, plan, lowerRoom.nodeId(), upperRoom.nodeId())));

        // Climb transition by transition through successive shafts.
        for (int floor = lowerFloor; floor < upperFloor; floor++) {
            Rect shaft = shaftForTransition(plan, floor);
            segments.add(new VerticalConnector(shaft, floor, floor + 1));
            if (floor + 1 < upperFloor) {
                Rect nextShaft = shaftForTransition(plan, floor + 1);
                segments.add(new Corridor(floor + 1, pathBetween(
                        shaftPort(shaft, nextShaft, floor + 1),
                        shaftPort(nextShaft, shaft, floor + 1),
                        floor + 1, plan, lowerRoom.nodeId(), upperRoom.nodeId())));
            }
        }

        // Corridor from the last shaft to the upper room.
        Rect exitShaft = shaftForTransition(plan, upperFloor - 1);
        segments.add(new Corridor(upperFloor, pathBetween(
                shaftPort(exitShaft, upperRoom.rect(), upperFloor),
                doorPort(upperRoom.rect(), exitShaft, upperFloor),
                upperFloor, plan, lowerRoom.nodeId(), upperRoom.nodeId())));

        return new Route(edge, segments);
    }

    /** Shaft column connecting {@code floor} to {@code floor + 1}. */
    private Rect shaftForTransition(FloorPlan plan, int floor) {
        List<Rect> shafts = plan.shafts();
        if (shafts.isEmpty()) {
            throw new IllegalStateException("no shaft columns available for a cross-floor edge");
        }
        return shafts.get(Math.min(floor, shafts.size() - 1));
    }

    /** Midpoint of the side of {@code room} that faces {@code target}. */
    private CorridorPoint doorPort(Rect room, Rect target, int floor) {
        int dx = target.centerX() - room.centerX();
        int dz = target.centerZ() - room.centerZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            int x = dx >= 0 ? room.x() + room.width() - 1 : room.x();
            return new CorridorPoint(x, room.centerZ(), floor);
        }
        int z = dz >= 0 ? room.z() + room.length() - 1 : room.z();
        return new CorridorPoint(room.centerX(), z, floor);
    }

    /** Midpoint of the tower wall facing {@code target}, two blocks from center. */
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


    /** L-shaped centerline: x-leg then z-leg, both endpoints included. */
    private List<CorridorPoint> lPath(CorridorPoint a, CorridorPoint b, int floor) {
        List<CorridorPoint> points = new ArrayList<>();
        int x = a.x();
        int z = a.z();
        int xStep = Integer.signum(b.x() - x);
        while (x != b.x()) {
            points.add(new CorridorPoint(x, z, floor));
            x += xStep;
        }
        int zStep = Integer.signum(b.z() - z);
        while (z != b.z()) {
            points.add(new CorridorPoint(x, z, floor));
            z += zStep;
        }
        points.add(new CorridorPoint(x, z, floor));
        if (points.size() < 2) {
            CorridorPoint only = points.get(0);
            points.add(new CorridorPoint(only.x() + 1, only.z(), floor));
        }
        return points;
    }
    /**
     * Picks an L-shaped centerline between two points that does not intrude
     * into rooms other than the two endpoints. Tries x-leg-first then
     * z-leg-first; if both intrude, falls back to the shorter of the two so
     * the route still exists (rare, only under extreme packing).
     */
    private List<CorridorPoint> pathBetween(CorridorPoint a, CorridorPoint b, int floor,
                                            FloorPlan plan, int fromId, int toId) {
        List<CorridorPoint> xFirst = lPath(a, b, floor);
        List<CorridorPoint> zFirst = lPathZFirst(a, b, floor);
        boolean xOk = !intrudes(xFirst, floor, plan, fromId, toId);
        boolean zOk = !intrudes(zFirst, floor, plan, fromId, toId);
        if (xOk) return xFirst;
        if (zOk) return zFirst;
        return xFirst.size() <= zFirst.size() ? xFirst : zFirst;
    }

    /** True if any centerline cell sits inside a room that is not one of the endpoints. */
    private boolean intrudes(List<CorridorPoint> path, int floor, FloorPlan plan,
                             int fromId, int toId) {
        for (CorridorPoint point : path) {
            for (RoomVolume room : plan.rooms()) {
                if (room.floor() != floor) continue;
                if (room.nodeId() == fromId || room.nodeId() == toId) continue;
                if (room.rect().contains(point.x(), point.z())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** L-shaped centerline, z-leg first then x-leg. */
    private List<CorridorPoint> lPathZFirst(CorridorPoint a, CorridorPoint b, int floor) {
        List<CorridorPoint> points = new ArrayList<>();
        int x = a.x();
        int z = a.z();
        int zStep = Integer.signum(b.z() - z);
        while (z != b.z()) {
            points.add(new CorridorPoint(x, z, floor));
            z += zStep;
        }
        int xStep = Integer.signum(b.x() - x);
        while (x != b.x()) {
            points.add(new CorridorPoint(x, z, floor));
            x += xStep;
        }
        points.add(new CorridorPoint(x, z, floor));
        if (points.size() < 2) {
            CorridorPoint only = points.get(0);
            points.add(new CorridorPoint(only.x() + 1, only.z(), floor));
        }
        return points;
    }
}
