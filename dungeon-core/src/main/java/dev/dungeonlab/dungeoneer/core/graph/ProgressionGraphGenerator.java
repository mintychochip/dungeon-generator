package dev.dungeonlab.dungeoneer.core.graph;

import dev.dungeonlab.dungeoneer.core.model.StyleMix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Builds the progression graph: a guaranteed spine
 * entrance → hub → combat → miniboss → checkpoint → boss, plus budget-driven
 * branches (puzzle/treasure/cavern/secret/combat), controlled loops and at
 * most one shortcut. A hub combat leaf holds {@code key_gate} and the first
 * spine combat's forward edge is locked (GraphDungeonGenerator addKeyLock /
 * Metazelda key-level 1). The miniboss key still locks the boss. Optional
 * treasure remains gated by the puzzle key. Extra loops stay inside one
 * key-level.
 *
 * <p>Multi-floor: spine nodes are distributed evenly across
 * {@code floors} levels (floor 0 … floors-1), so the boss always sits on the
 * top floor and at least one spine edge crosses floors whenever
 * {@code floors > 1}. Branch rooms inherit their parent's floor, with a
 * chance to climb one level (never beyond the top floor). Deterministic for
 * a given {@link Random}.
 */
public final class ProgressionGraphGenerator {

    public static final String MINIBOSS_KEY = "key_miniboss";
    public static final String PUZZLE_KEY = "key_puzzle";
    public static final String GATE_KEY = "key_gate";
    private static final int SPINE_SIZE = 6;
    private static final double CLIMB_CHANCE = 0.3;

    private final Random random;
    private final int nodeBudget;
    private final int floors;
    private final int maxLoops;
    private final int maxShortcuts;
    private final StyleMix styleMix;

    public ProgressionGraphGenerator(Random random, int nodeBudget, int floors) {
        this(random, nodeBudget, floors, 2, 1, StyleMix.DEFAULT);
    }

    public ProgressionGraphGenerator(Random random, int nodeBudget, int floors,
                                     int maxLoops, int maxShortcuts) {
        this(random, nodeBudget, floors, maxLoops, maxShortcuts, StyleMix.DEFAULT);
    }

    public ProgressionGraphGenerator(Random random, int nodeBudget, int floors,
                                     int maxLoops, int maxShortcuts, StyleMix styleMix) {
        if (nodeBudget < SPINE_SIZE + 2) {
            throw new IllegalArgumentException(
                    "node budget must be at least " + (SPINE_SIZE + 2) + ": " + nodeBudget);
        }
        if (floors < 1) {
            throw new IllegalArgumentException("floors must be >= 1: " + floors);
        }
        if (maxLoops < 0 || maxLoops > 2) {
            throw new IllegalArgumentException("maxLoops must be in [0,2]: " + maxLoops);
        }
        if (maxShortcuts < 0 || maxShortcuts > 1) {
            throw new IllegalArgumentException("maxShortcuts must be in [0,1]: " + maxShortcuts);
        }
        this.random = random;
        this.nodeBudget = nodeBudget;
        this.floors = floors;
        this.maxLoops = maxLoops;
        this.maxShortcuts = maxShortcuts;
        this.styleMix = styleMix == null ? StyleMix.DEFAULT : styleMix.validate();
    }

    public ProgressionGraph generate() {
        return switch (pickGrammar()) {
            case GAUNTLET -> generateGauntlet();
            case HUB_AND_WINGS -> generateHubAndWings();
            case SPLIT_MERGE -> generateSplitMerge();
        };
    }

    private MissionGrammar pickGrammar() {
        random.nextLong();
        random.nextLong();
        double roll = random.nextDouble();
        if (roll < styleMix.structured()) return MissionGrammar.GAUNTLET;
        if (roll < styleMix.structured() + styleMix.vertical()) return MissionGrammar.SPLIT_MERGE;
        return MissionGrammar.HUB_AND_WINGS;
    }

    private ProgressionGraph generateGauntlet() {
        List<GraphNode> nodes = new ArrayList<>();
        List<GraphEdge> edges = new ArrayList<>();
        int extraSpine = (nodeBudget - SPINE_SIZE) / 3;
        int spineLength = SPINE_SIZE + extraSpine;
        int spineIndex = 0;
        int entrance = addNode(nodes, Role.ENTRANCE, spineIndex, spineFloor(spineIndex++, spineLength), null);
        int hub = addNode(nodes, Role.HUB, spineIndex, spineFloor(spineIndex++, spineLength), null);
        edges.add(path(entrance, hub));
        int last = hub;
        List<Integer> spineCombat = new ArrayList<>();
        for (int i = 0; i < 1 + extraSpine; i++) {
            boolean gate = i == extraSpine;
            int combat = addNode(nodes, Role.COMBAT, spineIndex,
                    spineFloor(spineIndex++, spineLength), gate ? GATE_KEY : null);
            edges.add(path(last, combat));
            spineCombat.add(combat);
            last = combat;
        }
        int miniboss = addNode(nodes, Role.MINIBOSS, spineIndex,
                spineFloor(spineIndex++, spineLength), MINIBOSS_KEY);
        edges.add(new GraphEdge(last, miniboss, EdgeType.LOCKED, GATE_KEY));
        return finish(nodes, edges, entrance, hub, miniboss, spineCombat, spineIndex, spineLength, false);
    }

    private ProgressionGraph generateHubAndWings() {
        List<GraphNode> nodes = new ArrayList<>();
        List<GraphEdge> edges = new ArrayList<>();
        int extraSpine = (nodeBudget - SPINE_SIZE) / 3;
        int spineLength = SPINE_SIZE + extraSpine;
        int spineIndex = 0;
        int entrance = addNode(nodes, Role.ENTRANCE, spineIndex, spineFloor(spineIndex++, spineLength), null);
        int hub = addNode(nodes, Role.HUB, spineIndex, spineFloor(spineIndex++, spineLength), null);
        edges.add(path(entrance, hub));
        int last = hub;
        List<Integer> spineCombat = new ArrayList<>();
        for (int i = 0; i < 1 + extraSpine; i++) {
            int combat = addNode(nodes, Role.COMBAT, spineIndex,
                    spineFloor(spineIndex++, spineLength), null);
            edges.add(path(last, combat));
            spineCombat.add(combat);
            last = combat;
        }
        int gateKey = addNode(nodes, Role.COMBAT, nodes.get(hub).depth() + 1,
                nodes.get(hub).floor(), GATE_KEY);
        edges.add(path(hub, gateKey));
        int miniboss = addNode(nodes, Role.MINIBOSS, spineIndex,
                spineFloor(spineIndex++, spineLength), MINIBOSS_KEY);
        edges.add(new GraphEdge(last, miniboss, EdgeType.LOCKED, GATE_KEY));
        return finish(nodes, edges, entrance, hub, miniboss, spineCombat, spineIndex, spineLength, true);
    }

    private ProgressionGraph generateSplitMerge() {
        List<GraphNode> nodes = new ArrayList<>();
        List<GraphEdge> edges = new ArrayList<>();
        int extraSpine = Math.max(0, (nodeBudget - 8) / 3);
        int spineLength = 8 + extraSpine;
        int spineIndex = 0;
        int entrance = addNode(nodes, Role.ENTRANCE, spineIndex, spineFloor(spineIndex++, spineLength), null);
        int hub = addNode(nodes, Role.HUB, spineIndex, spineFloor(spineIndex++, spineLength), null);
        edges.add(path(entrance, hub));
        int left = addNode(nodes, Role.COMBAT, spineIndex, spineFloor(spineIndex++, spineLength), null);
        int right = addNode(nodes, Role.COMBAT, spineIndex, spineFloor(spineIndex++, spineLength), GATE_KEY);
        edges.add(path(hub, left));
        edges.add(path(hub, right));
        int merge = addNode(nodes, Role.COMBAT, spineIndex, spineFloor(spineIndex++, spineLength), null);
        edges.add(path(left, merge));
        edges.add(path(right, merge));
        int last = merge;
        List<Integer> spineCombat = new ArrayList<>(List.of(left, right, merge));
        for (int i = 0; i < extraSpine; i++) {
            int combat = addNode(nodes, Role.COMBAT, spineIndex,
                    spineFloor(spineIndex++, spineLength), null);
            edges.add(path(last, combat));
            spineCombat.add(combat);
            last = combat;
        }
        int miniboss = addNode(nodes, Role.MINIBOSS, spineIndex,
                spineFloor(spineIndex++, spineLength), MINIBOSS_KEY);
        edges.add(new GraphEdge(last, miniboss, EdgeType.LOCKED, GATE_KEY));
        return finish(nodes, edges, entrance, hub, miniboss, spineCombat, spineIndex, spineLength, false);
    }

    private ProgressionGraph finish(List<GraphNode> nodes, List<GraphEdge> edges,
                                    int entrance, int hub, int miniboss,
                                    List<Integer> spineCombat, int spineIndex, int spineLength,
                                    boolean preferHubWings) {
        int checkpoint = addNode(nodes, Role.CHECKPOINT, spineIndex,
                spineFloor(spineIndex++, spineLength), null);
        edges.add(path(miniboss, checkpoint));
        int boss = addNode(nodes, Role.BOSS, spineIndex,
                spineFloor(spineIndex, spineLength), null);
        edges.add(new GraphEdge(checkpoint, boss, EdgeType.LOCKED, MINIBOSS_KEY));

        List<Integer> attachable = new ArrayList<>();
        attachable.add(hub);
        attachable.addAll(spineCombat);
        attachable.add(miniboss);
        attachable.add(checkpoint);
        Set<Integer> existingPairs = new HashSet<>();
        for (GraphEdge edge : edges) {
            existingPairs.add(pairKey(edge.from(), edge.to()));
        }
        int branchCount = nodeBudget - nodes.size();
        List<Role> pool = branchPool(Math.max(0, branchCount));
        Collections.shuffle(pool, random);
        boolean puzzlePlaced = false;
        int hubWings = 0;
        for (Role role : pool) {
            if (role == Role.PUZZLE && puzzlePlaced) {
                role = Role.COMBAT;
            }
            int parent = preferHubWings && hubWings < 2 && attachable.contains(hub)
                    ? hub : pickParent(attachable, nodes, edges);
            if (parent == hub) hubWings++;
            GraphNode parentNode = nodes.get(parent);
            int depth = parentNode.depth() + 1;
            int floor = branchFloor(parentNode.floor());
            switch (role) {
                case PUZZLE -> {
                    int puzzle = addNode(nodes, Role.PUZZLE, depth, floor, PUZZLE_KEY);
                    edges.add(path(parent, puzzle));
                    attachable.add(puzzle);
                    existingPairs.add(pairKey(parent, puzzle));
                    puzzlePlaced = true;
                }
                case TREASURE -> {
                    int treasure = addNode(nodes, Role.TREASURE, depth, floor, null);
                    edges.add(path(parent, treasure));
                    existingPairs.add(pairKey(parent, treasure));
                }
                default -> {
                    int branch = addNode(nodes, role, depth, floor, null);
                    edges.add(path(parent, branch));
                    if (role != Role.SECRET) {
                        attachable.add(branch);
                    }
                    existingPairs.add(pairKey(parent, branch));
                }
            }
        }
        gateTreasures(nodes, edges, puzzlePlaced);
        addLoops(nodes, edges, existingPairs, boss, entrance);
        addShortcut(nodes, edges, existingPairs, boss, entrance);
        return new ProgressionGraph(nodes, edges, entrance, boss);
    }

    /** Spreads the spine across floors so later beats actually climb. */
    private int spineFloor(int spineIndex, int spineLength) {
        if (floors == 1) {
            return 0;
        }
        return Math.min(floors - 1, spineIndex * floors / spineLength);
    }

    /** Branch rooms stay on the parent floor or climb one level. */
    private int branchFloor(int parentFloor) {
        if (parentFloor < floors - 1 && random.nextDouble() < CLIMB_CHANCE) {
            return parentFloor + 1;
        }
        return parentFloor;
    }

    /** Locks at least one treasure with the puzzle key when both rooms exist. */
    private void gateTreasures(List<GraphNode> nodes, List<GraphEdge> edges, boolean puzzlePlaced) {
        if (!puzzlePlaced) return;
        List<Integer> treasures = new ArrayList<>();
        for (GraphNode node : nodes) {
            if (node.role() == Role.TREASURE) treasures.add(node.id());
        }
        if (treasures.isEmpty()) return;
        boolean gated = false;
        for (int i = 0; i < treasures.size(); i++) {
            boolean last = i == treasures.size() - 1;
            if (!gated && last || random.nextDouble() < 0.7) {
                lockIncoming(edges, treasures.get(i), PUZZLE_KEY);
                gated = true;
            }
        }
    }

    private static void lockIncoming(List<GraphEdge> edges, int treasureId, String key) {
        for (int i = 0; i < edges.size(); i++) {
            GraphEdge edge = edges.get(i);
            if (edge.type() != EdgeType.PATH) continue;
            if (edge.to() != treasureId && edge.from() != treasureId) continue;
            int from = edge.from() == treasureId ? edge.to() : edge.from();
            edges.set(i, new GraphEdge(from, treasureId, EdgeType.LOCKED, key));
            return;
        }
    }

    private int pickParent(List<Integer> attachable, List<GraphNode> nodes, List<GraphEdge> edges) {
        List<Integer> preferred = new ArrayList<>();
        for (int id : attachable) {
            int cap = nodes.get(id).role() == Role.HUB ? 8 : 3;
            if (degree(edges, id) < cap) preferred.add(id);
        }
        List<Integer> pool = preferred.isEmpty() ? attachable : preferred;
        return pool.get(random.nextInt(pool.size()));
    }

    private static int degree(List<GraphEdge> edges, int nodeId) {
        int count = 0;
        for (GraphEdge edge : edges) {
            if (edge.from() == nodeId || edge.to() == nodeId) count++;
        }
        return count;
    }

    /** At least one same-key-level cycle when loops are allowed, then extras. */
    private void addLoops(List<GraphNode> nodes, List<GraphEdge> edges,
                          Set<Integer> existingPairs, int bossId, int entranceId) {
        if (maxLoops == 0) return;
        int wanted = 1 + (maxLoops > 1 ? random.nextInt(maxLoops) : 0);
        if (addDesignedCycle(nodes, edges, existingPairs, bossId, entranceId)) {
            wanted--;
        }
        List<Integer> candidates = new ArrayList<>();
        for (GraphNode node : nodes) {
            if (node.id() != bossId) candidates.add(node.id());
        }
        ProgressionGraph snapshot = new ProgressionGraph(nodes, edges, entranceId, bossId);
        int attempts = 0;
        while (wanted > 0 && attempts < 48) {
            attempts++;
            int a = candidates.get(random.nextInt(candidates.size()));
            int b = candidates.get(random.nextInt(candidates.size()));
            if (a == b || existingPairs.contains(pairKey(a, b))) continue;
            if (!keyLevel(snapshot, a).equals(keyLevel(snapshot, b))) continue;
            if (treeDistance(snapshot, a, b) < 2) continue;
            if (bypassesLock(nodes, edges, a, b, entranceId, bossId)) continue;
            edges.add(new GraphEdge(a, b, EdgeType.LOOP, null));
            existingPairs.add(pairKey(a, b));
            wanted--;
        }
    }

    private boolean addDesignedCycle(List<GraphNode> nodes, List<GraphEdge> edges,
                                     Set<Integer> existingPairs, int bossId, int entranceId) {
        ProgressionGraph current = new ProgressionGraph(nodes, edges, entranceId, bossId);
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < nodes.size(); i++) {
            if (i == bossId) continue;
            for (int j = i + 1; j < nodes.size(); j++) {
                if (j == bossId || existingPairs.contains(pairKey(i, j))) continue;
                if (!keyLevel(current, i).equals(keyLevel(current, j))) continue;
                if (treeDistance(current, i, j) < 2) continue;
                if (bypassesLock(nodes, edges, i, j, entranceId, bossId)) continue;
                pairs.add(new int[]{i, j});
            }
        }
        if (pairs.isEmpty()) return false;
        int[] pair = pairs.get(random.nextInt(pairs.size()));
        edges.add(new GraphEdge(pair[0], pair[1], EdgeType.LOOP, null));
        existingPairs.add(pairKey(pair[0], pair[1]));
        return true;
    }

    private static Set<String> keyLevel(ProgressionGraph graph, int nodeId) {
        int[] parent = new int[graph.nodes().size()];
        GraphEdge[] via = new GraphEdge[graph.nodes().size()];
        java.util.Arrays.fill(parent, -1);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(graph.entranceId());
        parent[graph.entranceId()] = graph.entranceId();
        while (!queue.isEmpty()) {
            int current = queue.removeFirst();
            if (current == nodeId) break;
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (parent[edge.to()] == -1) {
                    parent[edge.to()] = current;
                    via[edge.to()] = edge;
                    queue.addLast(edge.to());
                }
            }
        }
        Set<String> keys = new HashSet<>();
        int cursor = nodeId;
        while (cursor != graph.entranceId() && cursor >= 0) {
            GraphEdge edge = via[cursor];
            if (edge != null && edge.type() == EdgeType.LOCKED && edge.requiredKey() != null) {
                keys.add(edge.requiredKey());
            }
            cursor = parent[cursor];
            if (cursor < 0) break;
        }
        return keys;
    }

    private static int treeDistance(ProgressionGraph graph, int from, int to) {
        int[] dist = new int[graph.nodes().size()];
        java.util.Arrays.fill(dist, -1);
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        queue.add(from);
        dist[from] = 0;
        while (!queue.isEmpty()) {
            int current = queue.removeFirst();
            if (current == to) return dist[current];
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (dist[edge.to()] == -1) {
                    dist[edge.to()] = dist[current] + 1;
                    queue.addLast(edge.to());
                }
            }
        }
        return -1;
    }

    /** At most the configured number of shortcuts from deep nodes to shallow nodes. */
    private void addShortcut(List<GraphNode> nodes, List<GraphEdge> edges,
                             Set<Integer> existingPairs, int bossId, int entranceId) {
        if (maxShortcuts == 0 || random.nextDouble() >= 0.5) return;
        List<GraphNode> deep = nodes.stream()
                .filter(n -> n.id() != bossId && n.depth() >= 3)
                .toList();
        List<GraphNode> shallow = nodes.stream()
                .filter(n -> n.depth() <= 1)
                .toList();
        if (deep.isEmpty() || shallow.isEmpty()) return;
        ProgressionGraph snapshot = new ProgressionGraph(nodes, edges, entranceId, bossId);
        for (int attempt = 0; attempt < 16; attempt++) {
            GraphNode from = deep.get(random.nextInt(deep.size()));
            GraphNode to = shallow.get(random.nextInt(shallow.size()));
            if (existingPairs.contains(pairKey(from.id(), to.id()))) continue;
            if (!keyLevel(snapshot, from.id()).equals(keyLevel(snapshot, to.id()))) continue;
            if (bypassesLock(nodes, edges, from.id(), to.id(), entranceId, bossId)) continue;
            edges.add(new GraphEdge(from.id(), to.id(), EdgeType.SHORTCUT, null));
            existingPairs.add(pairKey(from.id(), to.id()));
            return;
        }
    }

    private static boolean bypassesLock(List<GraphNode> nodes, List<GraphEdge> edges,
                                        int a, int b, int entranceId, int bossId) {
        List<GraphEdge> trial = new ArrayList<>(edges);
        trial.add(new GraphEdge(a, b, EdgeType.LOOP, null));
        ProgressionGraph graph = new ProgressionGraph(nodes, trial, entranceId, bossId);
        for (GraphEdge locked : graph.edges()) {
            if (locked.type() != EdgeType.LOCKED) continue;
            if (reachableWithoutThisKey(graph, locked.to(), locked.requiredKey())) return true;
        }
        return false;
    }

    private static boolean reachableWithoutThisKey(ProgressionGraph graph, int target, String blockedKey) {
        Set<String> keys = new HashSet<>();
        boolean[] visited = new boolean[graph.nodes().size()];
        boolean gained = true;
        while (gained) {
            gained = false;
            java.util.Arrays.fill(visited, false);
            java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
            queue.add(graph.entranceId());
            visited[graph.entranceId()] = true;
            while (!queue.isEmpty()) {
                int current = queue.removeFirst();
                String produced = graph.keySources().get(current);
                if (produced != null && !produced.equals(blockedKey) && keys.add(produced)) {
                    gained = true;
                }
                for (GraphEdge edge : graph.adjacency().get(current)) {
                    if (edge.type() == EdgeType.LOCKED && !keys.contains(edge.requiredKey())) continue;
                    if (!visited[edge.to()]) {
                        visited[edge.to()] = true;
                        queue.addLast(edge.to());
                    }
                }
            }
            if (visited[target]) return true;
        }
        return visited[target];
    }

    private static List<Role> branchPool(int size) {
        Role[] pattern = {Role.PUZZLE, Role.TREASURE, Role.CAVERN, Role.SECRET,
                Role.COMBAT, Role.COMBAT, Role.SECRET, Role.CAVERN,
                Role.TREASURE, Role.COMBAT};
        List<Role> pool = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            pool.add(pattern[i % pattern.length]);
        }
        return pool;
    }

    private static int addNode(List<GraphNode> nodes, Role role, int depth, int floor, String keyId) {
        int id = nodes.size();
        nodes.add(new GraphNode(id, role, depth, floor, keyId));
        return id;
    }

    private static GraphEdge path(int from, int to) {
        return new GraphEdge(from, to, EdgeType.PATH, null);
    }

    private static int pairKey(int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return (lo << 16) | hi;
    }
}
