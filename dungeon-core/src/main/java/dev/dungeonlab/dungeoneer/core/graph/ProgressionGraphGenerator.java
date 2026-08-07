package dev.dungeonlab.dungeoneer.core.graph;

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
 * most one shortcut. Locked edges only ever guard the boss door and
 * optionally a treasure room gated by the puzzle key, so key sources always
 * precede their locks.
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
    private static final int SPINE_SIZE = 6;
    private static final double CLIMB_CHANCE = 0.3;

    private final Random random;
    private final int nodeBudget;
    private final int floors;
    private final int maxLoops;
    private final int maxShortcuts;

    public ProgressionGraphGenerator(Random random, int nodeBudget, int floors) {
        this(random, nodeBudget, floors, 2, 1);
    }

    public ProgressionGraphGenerator(Random random, int nodeBudget, int floors,
                                     int maxLoops, int maxShortcuts) {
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
    }

    public ProgressionGraph generate() {
        List<GraphNode> nodes = new ArrayList<>();
        List<GraphEdge> edges = new ArrayList<>();

        int entrance = addNode(nodes, Role.ENTRANCE, 0, spineFloor(0), null);
        int hub = addNode(nodes, Role.HUB, 1, spineFloor(1), null);
        int combat = addNode(nodes, Role.COMBAT, 2, spineFloor(2), null);
        int miniboss = addNode(nodes, Role.MINIBOSS, 3, spineFloor(3), MINIBOSS_KEY);
        int checkpoint = addNode(nodes, Role.CHECKPOINT, 4, spineFloor(4), null);
        int boss = addNode(nodes, Role.BOSS, 5, spineFloor(5), null);

        edges.add(path(entrance, hub));
        edges.add(path(hub, combat));
        edges.add(path(combat, miniboss));
        edges.add(path(miniboss, checkpoint));
        edges.add(new GraphEdge(checkpoint, boss, EdgeType.LOCKED, MINIBOSS_KEY));

        // Branch budget, consumed from a shuffled role pool.
        List<Role> pool = branchPool(nodeBudget - SPINE_SIZE);
        Collections.shuffle(pool, random);

        List<Integer> attachable = new ArrayList<>(List.of(hub, combat, miniboss, checkpoint));
        Set<Integer> existingPairs = new HashSet<>();
        for (GraphEdge edge : edges) {
            existingPairs.add(pairKey(edge.from(), edge.to()));
        }
        String puzzleKey = null;
        boolean puzzlePlaced = false;

        for (Role role : pool) {
            if (role == Role.PUZZLE && puzzlePlaced) {
                role = Role.COMBAT; // one puzzle key is enough
            }
            int parent = attachable.get(random.nextInt(attachable.size()));
            GraphNode parentNode = nodes.get(parent);
            int depth = parentNode.depth() + 1;
            int floor = branchFloor(parentNode.floor());
            switch (role) {
                case PUZZLE -> {
                    int puzzle = addNode(nodes, Role.PUZZLE, depth, floor, PUZZLE_KEY);
                    edges.add(path(parent, puzzle));
                    attachable.add(puzzle);
                    existingPairs.add(pairKey(parent, puzzle));
                    puzzleKey = PUZZLE_KEY;
                    puzzlePlaced = true;
                }
                case TREASURE -> {
                    int treasure = addNode(nodes, Role.TREASURE, depth, floor, null);
                    boolean lockIt = puzzleKey != null && random.nextDouble() < 0.7;
                    edges.add(lockIt
                            ? new GraphEdge(parent, treasure, EdgeType.LOCKED, puzzleKey)
                            : path(parent, treasure));
                    attachable.add(treasure);
                    existingPairs.add(pairKey(parent, treasure));
                }
                default -> {
                    int branch = addNode(nodes, role, depth, floor, null);
                    edges.add(path(parent, branch));
                    if (role != Role.SECRET) {
                        attachable.add(branch); // secrets stay leaf rooms
                    }
                    existingPairs.add(pairKey(parent, branch));
                }
            }
        }

        addLoops(nodes, edges, existingPairs, boss);
        addShortcut(nodes, edges, existingPairs, boss, entrance);

        return new ProgressionGraph(nodes, edges, entrance, boss);
    }

    /** Evenly spreads spine index 0..5 across floors 0..floors-1. */
    private int spineFloor(int spineIndex) {
        if (floors == 1) {
            return 0;
        }
        return spineIndex * (floors - 1) / (SPINE_SIZE - 1);
    }

    /** Branch rooms stay on the parent floor or climb one level. */
    private int branchFloor(int parentFloor) {
        if (parentFloor < floors - 1 && random.nextDouble() < CLIMB_CHANCE) {
            return parentFloor + 1;
        }
        return parentFloor;
    }

    /** Adds a random number of loop edges, bounded by the configured maximum. */
    private void addLoops(List<GraphNode> nodes, List<GraphEdge> edges,
                          Set<Integer> existingPairs, int bossId) {
        int wanted = maxLoops == 0 ? 0 : random.nextInt(maxLoops + 1);
        List<Integer> candidates = new ArrayList<>();
        for (GraphNode node : nodes) {
            if (node.id() != bossId) candidates.add(node.id());
        }
        int attempts = 0;
        while (wanted > 0 && attempts < 24) {
            attempts++;
            int a = candidates.get(random.nextInt(candidates.size()));
            int b = candidates.get(random.nextInt(candidates.size()));
            if (a == b || existingPairs.contains(pairKey(a, b))) continue;
            edges.add(new GraphEdge(a, b, EdgeType.LOOP, null));
            existingPairs.add(pairKey(a, b));
            wanted--;
        }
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
        GraphNode from = deep.get(random.nextInt(deep.size()));
        GraphNode to = shallow.get(random.nextInt(shallow.size()));
        if (existingPairs.contains(pairKey(from.id(), to.id()))) return;
        edges.add(new GraphEdge(from.id(), to.id(), EdgeType.SHORTCUT, null));
        existingPairs.add(pairKey(from.id(), to.id()));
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
