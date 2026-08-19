package dev.dungeonlab.dungeoneer.core.spatial;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;
import dev.dungeonlab.dungeoneer.core.tile.TileDefinition;
import dev.dungeonlab.dungeoneer.core.tile.TileFacing;
import dev.dungeonlab.dungeoneer.core.spatial.TilePlacement;
import dev.dungeonlab.dungeoneer.core.tile.TilePort;
import dev.dungeonlab.dungeoneer.core.tile.TileRotation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Places authored structure tiles inside the dungeon footprint.
 *
 * <p>The solver never invents a room shape. It selects a manifest tile whose
 * role, height, rotation, and port count satisfy the graph, then searches
 * deterministic candidate origins while reserving each tile's declared
 * clearance. Candidate origins adjacent to already placed graph neighbors are
 * tried first so compatible ports have a short connection; scanline candidates
 * provide the complete fallback search. Placement is recursive, so a later
 * constraint can backtrack over an earlier tile choice.</p>
 */
public final class FloorPlanner {
    /** Retained as the minimum corridor breathing room around authored tiles. */
    public static final int MARGIN = 1;
    private static final int SHAFT_SIDE = 8;
    private static final int SHAFT_GAP = 2;
    private static final int MAX_CANDIDATES_PER_OPTION = 8_192;
    private static final int MAX_SEARCH_STEPS = 250_000;

    private final Random random;
    private final DungeonConfig config;

    public FloorPlanner(Random random, DungeonConfig config) {
        this.random = random;
        this.config = config.validate();
    }

    public FloorPlan plan(ProgressionGraph graph, TileCatalog catalog,
                          Map<Integer, Archetype> archetypes) {
        Objects.requireNonNull(graph, "graph");
        Objects.requireNonNull(catalog, "catalog");
        Objects.requireNonNull(archetypes, "archetypes");
        if (archetypes.size() != graph.nodes().size()) {
            throw new IllegalStateException("archetype map must cover every graph node: "
                    + archetypes.size() + " archetypes for " + graph.nodes().size() + " nodes");
        }
        List<Rect> shafts = placeShafts();
        List<GraphNode> ordered = new ArrayList<>(graph.nodes());
        ordered.sort(Comparator.comparingInt(GraphNode::floor)
                .thenComparing(Comparator.comparingInt((GraphNode node) -> degree(graph, node.id())).reversed())
                .thenComparingInt(GraphNode::id));

        List<TilePlacement> placed = new ArrayList<>();
        SearchBudget budget = new SearchBudget(MAX_SEARCH_STEPS);
        if (!placeRecursively(0, ordered, graph, catalog, archetypes, shafts, placed, budget)) {
            if (budget.exhausted()) {
                throw new IllegalStateException("tileset " + catalog.id()
                        + " exceeded the bounded placement search budget");
            }
            throw new IllegalStateException("tileset " + catalog.id()
                    + " cannot place all graph nodes inside " + config.width() + "x" + config.length());
        }
        return new FloorPlan(placed, shafts);
    }

    private boolean placeRecursively(int index, List<GraphNode> ordered, ProgressionGraph graph,
                                     TileCatalog catalog, Map<Integer, Archetype> archetypes,
                                     List<Rect> shafts,
                                     List<TilePlacement> placed, SearchBudget budget) {
        if (index == ordered.size()) return true;
        GraphNode node = ordered.get(index);
        List<PlacementOption> options = options(node, graph, catalog, archetypes);
        for (PlacementOption option : options) {
            int candidateCount = 0;
            for (Rect rect : candidateRects(node, option, graph, placed)) {
                if (++candidateCount > MAX_CANDIDATES_PER_OPTION || !budget.consume()) return false;
                if (!isClear(node.floor(), rect, option.tile(), placed, shafts)) continue;
                TilePlacement placement = new TilePlacement(
                        node.id(), node.role(), option.archetype(), option.tile(),
                        rect, node.floor(), option.rotation());
                placed.add(placement);
                if (placeRecursively(index + 1, ordered, graph, catalog, archetypes,
                        shafts, placed, budget)) return true;
                placed.remove(placed.size() - 1);
            }
        }
        return false;
    }

    private List<PlacementOption> options(GraphNode node, ProgressionGraph graph, TileCatalog catalog,
                                          Map<Integer, Archetype> archetypes) {
        int requiredPorts = degree(graph, node.id());
        Archetype archetype = Objects.requireNonNull(
                archetypes.get(node.id()), "no archetype for node " + node.id());
        List<PlacementOption> options = new ArrayList<>();
        for (TileDefinition tile : catalog.candidates(node.role(), archetype)) {
            if (tile.height() > config.floorHeight()) continue;
            if (tile.ports().size() < requiredPorts) continue;
            List<TileRotation> rotations = tile.rotations().stream()
                    .sorted(Comparator.comparingInt(Enum::ordinal))
                    .toList();
            for (TileRotation rotation : rotations) {
                int width = rotation.width(tile.width(), tile.length());
                int length = rotation.length(tile.width(), tile.length());
                if (width <= config.width() && length <= config.length()) {
                    options.add(new PlacementOption(archetype, tile, rotation));
                }
            }
        }
        if (options.isEmpty()) {
            throw new IllegalStateException("no compatible tile in " + catalog.id()
                    + " for node " + node.id() + " role=" + node.role()
                    + " archetype=" + archetype
                    + " degree=" + requiredPorts);
        }
        return options;
    }

    private List<Rect> candidateRects(GraphNode node, PlacementOption option,
                                      ProgressionGraph graph, List<TilePlacement> placed) {
        int width = option.rotation().width(option.tile().width(), option.tile().length());
        int length = option.rotation().length(option.tile().width(), option.tile().length());
        Set<Rect> candidates = new LinkedHashSet<>();
        int xMin = MARGIN;
        int zMin = MARGIN;
        int xMax = config.width() - width - MARGIN;
        int zMax = config.length() - length - MARGIN;
        int xPitch = width + 2 * Math.max(MARGIN, option.tile().clearance());
        int zPitch = length + 2 * Math.max(MARGIN, option.tile().clearance());

        boolean snapped = false;
        for (GraphEdge edge : graph.adjacency().getOrDefault(node.id(), List.of())) {
            TilePlacement neighbor = findPlaced(placed, edge.to());
            if (neighbor == null || neighbor.floor() != node.floor()) continue;
            for (TilePlacement.PlacedPort neighborPort : neighbor.ports(config.floorHeight())) {
                for (TilePort port : option.tile().ports()) {
                    TilePort.Position local = port.transform(
                            option.rotation(), option.tile().width(), option.tile().length());
                    if (local.facing() != neighborPort.facing().opposite()) continue;
                    int gap = Math.max(1, neighbor.tile().clearance() + option.tile().clearance() + 1);
                    int targetX = neighborPort.x() + neighborPort.facing().dx() * gap;
                    int targetZ = neighborPort.z() + neighborPort.facing().dz() * gap;
                    candidates.add(new Rect(targetX - local.x(), targetZ - local.z(), width, length));
                    snapped = true;
                }
            }
        }
        if (!snapped && xMax >= xMin && zMax >= zMin) {
            candidates.add(new Rect(
                    Math.max(xMin, (config.width() - width) / 2),
                    Math.max(zMin, (config.length() - length) / 2),
                    width, length));
        }

        if (xMax >= xMin && zMax >= zMin) {
            for (int z = zMin; z <= zMax && candidates.size() < MAX_CANDIDATES_PER_OPTION; z += zPitch) {
                for (int x = xMin; x <= xMax && candidates.size() < MAX_CANDIDATES_PER_OPTION; x += xPitch) {
                    candidates.add(new Rect(x, z, width, length));
                }
            }
        }

        for (int z = 0; z + length <= config.length() && candidates.size() < MAX_CANDIDATES_PER_OPTION; z++) {
            for (int x = 0; x + width <= config.width() && candidates.size() < MAX_CANDIDATES_PER_OPTION; x++) {
                candidates.add(new Rect(x, z, width, length));
            }
        }
        return List.copyOf(candidates);
    }

    private TilePlacement findPlaced(List<TilePlacement> placed, int nodeId) {
        for (TilePlacement placement : placed) {
            if (placement.nodeId() == nodeId) return placement;
        }
        return null;
    }

    private List<Rect> placeShafts() {
        List<Rect> shafts = new ArrayList<>();
        if (config.floors() < 2) return shafts;
        Rect tower = findShaftPosition(List.of());
        for (int transition = 0; transition < config.floors() - 1; transition++) {
            shafts.add(tower);
        }
        return shafts;
    }

    private Rect findShaftPosition(List<Rect> existing) {
        for (int attempt = 0; attempt < 400; attempt++) {
            Rect candidate = new Rect(
                    random.nextInt(Math.max(1, config.width() - SHAFT_SIDE + 1)),
                    random.nextInt(Math.max(1, config.length() - SHAFT_SIDE + 1)),
                    SHAFT_SIDE, SHAFT_SIDE);
            if (isShaftClear(candidate, existing)) return candidate;
        }
        for (int z = 0; z + SHAFT_SIDE <= config.length(); z++) {
            for (int x = 0; x + SHAFT_SIDE <= config.width(); x++) {
                Rect candidate = new Rect(x, z, SHAFT_SIDE, SHAFT_SIDE);
                if (isShaftClear(candidate, existing)) return candidate;
            }
        }
        throw new IllegalStateException("no space left for a vertical shaft column");
    }

    private boolean isShaftClear(Rect candidate, List<Rect> existing) {
        return existing.stream().noneMatch(
                other -> candidate.inflate(SHAFT_GAP).intersects(other.inflate(SHAFT_GAP)));
    }

    private boolean isClear(int floor, Rect candidate, TileDefinition tile,
                            List<TilePlacement> placed, List<Rect> shafts) {
        if (candidate.x() < 0 || candidate.z() < 0
                || candidate.x() + candidate.width() > config.width()
                || candidate.z() + candidate.length() > config.length()) {
            return false;
        }
        Rect candidateClearance = candidate.inflate(Math.max(MARGIN, tile.clearance()));
        for (TilePlacement other : placed) {
            if (other.floor() != floor) continue;
            if (candidateClearance.intersects(
                    other.rect().inflate(Math.max(MARGIN, other.tile().clearance())))) return false;
        }
        for (Rect shaft : shafts) {
            if (candidateClearance.intersects(shaft.inflate(SHAFT_GAP))) return false;
        }
        return true;
    }

    private int degree(ProgressionGraph graph, int nodeId) {
        return graph.adjacency().getOrDefault(nodeId, List.of()).size();
    }

    private static final class SearchBudget {
        private int remaining;

        private SearchBudget(int maximum) {
            this.remaining = maximum;
        }

        private boolean consume() {
            if (remaining == 0) return false;
            remaining--;
            return true;
        }

        private boolean exhausted() {
            return remaining == 0;
        }
    }
    private record PlacementOption(Archetype archetype, TileDefinition tile, TileRotation rotation) {
    }
}
