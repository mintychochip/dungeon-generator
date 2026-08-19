package dev.dungeonlab.dungeoneer.core.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ProgressionGraphGeneratorTest {

    private static ProgressionGraph generate(long seed, int nodeBudget, int floors) {
        ProgressionGraphGenerator generator =
                new ProgressionGraphGenerator(new Random(seed), nodeBudget, floors);
        return generator.generate();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 7, 42, 99, 123456789, -3, Long.MAX_VALUE})
    void generatesValidSolvableGraphsAcrossSeedsBudgetsAndFloors(long seed) {
        for (int floors = 1; floors <= 4; floors++) {
            for (int budget = 8; budget <= 24; budget += 4) {
                ProgressionGraph graph = generate(seed, budget, floors);
                GraphValidator.validateOrThrow(graph);
                assertTrue(GraphValidator.isSolvable(graph),
                        "graph must be solvable for seed=" + seed + " budget=" + budget + " floors=" + floors);
            }
        }
    }

    @Test
    void twoHundredSeedsAllValidate() {
        for (long seed = 0; seed < 200; seed++) {
            ProgressionGraph graph = generate(seed, 12, 1);
            GraphValidator.validateOrThrow(graph);
            assertTrue(GraphValidator.isSolvable(graph), "seed=" + seed);
        }
    }

    @Test
    void spineRolesAlwaysPresent() {
        ProgressionGraph graph = generate(42, 10, 1);
        List<Role> roles = graph.nodes().stream().map(GraphNode::role).toList();
        for (Role required : new Role[]{Role.ENTRANCE, Role.HUB, Role.COMBAT,
                Role.MINIBOSS, Role.CHECKPOINT, Role.BOSS}) {
            assertTrue(roles.contains(required), "missing " + required);
        }
    }

    @Test
    void entranceAndBossAreUnique() {
        ProgressionGraph graph = generate(5, 16, 2);
        assertEquals(1, graph.nodes().stream().filter(n -> n.role() == Role.ENTRANCE).count());
        assertEquals(1, graph.nodes().stream().filter(n -> n.role() == Role.BOSS).count());
    }

    @Test
    void bossEdgeIsLockedAndKeyedFromMiniboss() {
        ProgressionGraph graph = generate(11, 12, 1);
        GraphNode boss = graph.node(graph.bossId());
        List<GraphEdge> intoBoss = graph.edges().stream()
                .filter(e -> e.to() == boss.id()).toList();
        assertFalse(intoBoss.isEmpty());
        assertTrue(intoBoss.stream().allMatch(e -> e.type() == EdgeType.LOCKED),
                "every edge into the boss must be locked");
        for (GraphEdge e : intoBoss) {
            String key = e.requiredKey();
            assertTrue(key != null && graph.keySources().containsValue(key),
                    "locked boss edge must require a key produced by some node");
        }
    }

    @Test
    void lockedEdgesNeverRequireKeysTrappedBehindThemselves() {
        // For 200 seeds, each locked edge's key source must be reachable from
        // the entrance WITHOUT crossing any edge that requires that same key.
        for (long seed = 0; seed < 200; seed++) {
            ProgressionGraph graph = generate(seed, 12, 1);
            for (GraphEdge locked : graph.edges()) {
                if (locked.type() != EdgeType.LOCKED) continue;
                String key = locked.requiredKey();
                int source = graph.keySources().entrySet().stream()
                        .filter(en -> en.getValue().equals(key))
                        .findFirst().orElseThrow().getKey();
                assertTrue(reachableWithoutKey(graph, source, key),
                        "seed=" + seed + ": key " + key + " unreachable without itself");
            }
        }
    }

    @Test
    void multiFloorGraphsSpanAllLevelsAndPutBossOnTop() {
        for (int floors = 2; floors <= 4; floors++) {
            ProgressionGraph graph = generate(42, 14, floors);
            int maxFloor = graph.nodes().stream().mapToInt(GraphNode::floor).max().orElseThrow();
            assertEquals(floors - 1, maxFloor, "highest used floor must be the top floor");
            for (int f = 0; f < floors; f++) {
                int level = f;
                assertTrue(graph.nodes().stream().anyMatch(n -> n.floor() == level),
                        "no node on floor " + level);
            }
            // Boss sits on the top floor and at least one spine edge crosses floors.
            assertEquals(floors - 1, graph.node(graph.bossId()).floor());
            assertEquals(0, graph.node(graph.entranceId()).floor());
            boolean crossFloorSpine = graph.edges().stream()
                    .filter(e -> e.type() == EdgeType.PATH || e.type() == EdgeType.LOCKED)
                    .anyMatch(e -> graph.node(e.from()).floor() != graph.node(e.to()).floor());
            assertTrue(crossFloorSpine, "multi-floor dungeon needs a cross-floor spine edge");
        }
    }

    @Test
    void nodeFloorsNeverExceedConfiguredCount() {
        for (long seed = 0; seed < 50; seed++) {
            for (int floors = 1; floors <= 4; floors++) {
                ProgressionGraph graph = generate(seed, 16, floors);
                for (GraphNode node : graph.nodes()) {
                    assertTrue(node.floor() < floors,
                            "seed=" + seed + " node " + node.id() + " floor out of range");
                }
            }
        }
    }

    @Test
    void deterministicPerSeed() {
        ProgressionGraph a = generate(777, 14, 2);
        ProgressionGraph b = generate(777, 14, 2);
        assertEquals(canonical(a), canonical(b));
        // different seeds should produce different graphs across a sweep
        boolean anyDifferent = false;
        for (long seed = 0; seed < 20 && !anyDifferent; seed++) {
            if (seed == 777) continue;
            anyDifferent = !canonical(generate(seed, 14, 2)).equals(canonical(a));
        }
        assertTrue(anyDifferent);
    }

    @Test
    void rejectsInvalidGraph() {
        // Boss unreachable: no edges at all.
        List<GraphNode> nodes = List.of(
                new GraphNode(0, Role.ENTRANCE, 0, 0, null),
                new GraphNode(1, Role.BOSS, 1, 0, null));
        ProgressionGraph broken = new ProgressionGraph(nodes, List.of(), 0, 1);
        assertThrows(IllegalStateException.class, () -> GraphValidator.validateOrThrow(broken));
        assertFalse(GraphValidator.isSolvable(broken));
    }

    @Test
    void rejectsTooSmallBudget() {
        assertThrows(IllegalArgumentException.class,
                () -> new ProgressionGraphGenerator(new Random(0), 7, 1));
    }

    @Test
    void criticalPathGrowsWithNodeBudget() {
        int shortPath = pathAndLockDistance(generate(7, 8, 1));
        int longPath = pathAndLockDistance(generate(7, 24, 1));
        assertTrue(shortPath >= 5 && shortPath <= 6,
                "minimum dungeon keeps a short spine, got " + shortPath);
        assertTrue(longPath > shortPath,
                "budget 24 must insert extra spine rooms, got " + longPath + " vs " + shortPath);
        assertEquals(24, generate(7, 24, 1).nodes().size());
    }

    @Test
    void puzzleGatesAtLeastOneTreasureWhenBothExist() {
        for (long seed = 0; seed < 200; seed++) {
            ProgressionGraph graph = generate(seed, 12, 1);
            boolean hasPuzzle = graph.nodes().stream().anyMatch(n -> n.role() == Role.PUZZLE);
            boolean hasTreasure = graph.nodes().stream().anyMatch(n -> n.role() == Role.TREASURE);
            if (!hasPuzzle || !hasTreasure) continue;
            boolean gated = graph.edges().stream().anyMatch(edge ->
                    edge.type() == EdgeType.LOCKED
                            && ProgressionGraphGenerator.PUZZLE_KEY.equals(edge.requiredKey())
                            && graph.node(edge.to()).role() == Role.TREASURE);
            assertTrue(gated, "seed=" + seed + " puzzle+treasure must lock at least one vault");
        }
    }

    @Test
    void loopsAndShortcutsNeverBypassLockedDestinations() {
        for (long seed = 0; seed < 200; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 16, 1, 2, 1).generate();
            GraphValidator.validateOrThrow(graph);
            for (GraphEdge locked : graph.edges()) {
                if (locked.type() != EdgeType.LOCKED) continue;
                assertFalse(reachableWithoutAnyKey(graph, locked.to()),
                        "seed=" + seed + " locked dest " + locked.to() + " reachable without keys");
            }
        }
    }

    @Test
    void eachLockedDestinationRequiresItsOwnKeyEvenAfterOtherKeys() {
        long[] reported = {99L, 206L};
        for (long seed : reported) {
            assertOwnKeyRequired(seed);
        }
        for (long seed = 0; seed < 250; seed++) {
            assertOwnKeyRequired(seed);
        }
    }

    @Test
    void everyLoopAndShortcutStaysInsideOneKeyLevel() {
        for (long seed = 0; seed < 250; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 16, 1, 2, 1).generate();
            for (GraphEdge edge : graph.edges()) {
                if (edge.type() != EdgeType.LOOP && edge.type() != EdgeType.SHORTCUT) continue;
                assertEquals(keyLevel(graph, edge.from()), keyLevel(graph, edge.to()),
                        "seed=" + seed + " " + edge.type() + " " + edge.from()
                                + "->" + edge.to() + " crosses key-levels "
                                + keyLevel(graph, edge.from()) + " vs "
                                + keyLevel(graph, edge.to()));
            }
        }
    }

    private static void assertOwnKeyRequired(long seed) {
        ProgressionGraph graph = new ProgressionGraphGenerator(
                new Random(seed), 16, 1, 2, 1).generate();
        GraphValidator.validateOrThrow(graph);
        for (GraphEdge locked : graph.edges()) {
            if (locked.type() != EdgeType.LOCKED) continue;
            assertFalse(reachableWithoutThisKey(graph, locked.to(), locked.requiredKey()),
                    "seed=" + seed + " locked dest " + locked.to()
                            + " reachable without " + locked.requiredKey());
        }
    }

    @Test
    void twoFloorSpinePutsMoreThanTheBossUpstairs() {
        ProgressionGraph graph = generate(42, 12, 2);
        assertEquals(1, graph.node(graph.bossId()).floor());
        assertEquals(1, graph.nodes().stream()
                .filter(n -> n.role() == Role.MINIBOSS).findFirst().orElseThrow().floor(),
                "miniboss should climb on a 2-floor spine");
        assertEquals(1, graph.nodes().stream()
                .filter(n -> n.role() == Role.CHECKPOINT).findFirst().orElseThrow().floor());
    }

    @Test
    void defaultMixIsNotASingleMissionShape() {
        int gateOnSpine = 0;
        int gateLeaf = 0;
        int splitMerge = 0;
        for (long seed = 0; seed < 80; seed++) {
            ProgressionGraph graph = generate(seed, 12, 1);
            if (isSplitMerge(graph)) splitMerge++;
            else if (gateKeyIsLeaf(graph)) gateLeaf++;
            else gateOnSpine++;
        }
        assertTrue(gateOnSpine > 0, "gauntlet (gate key on the spine) must appear");
        assertTrue(gateLeaf > 0 || splitMerge > 0, "hub-wings or split-merge must appear");
        assertTrue(splitMerge > 0 || gateLeaf > 0);
    }

    @Test
    void structuredStylePutsGateKeyOnTheSpine() {
        for (long seed = 0; seed < 20; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 12, 1, 2, 1,
                    new dev.dungeonlab.dungeoneer.core.model.StyleMix(1.0, 0.0, 0.0)).generate();
            assertFalse(isSplitMerge(graph), "seed=" + seed);
            assertFalse(gateKeyIsLeaf(graph),
                    "seed=" + seed + " structured gauntlet must carry key_gate on the spine");
        }
    }

    @Test
    void cavernStyleMakesAHighDegreeHub() {
        for (long seed = 0; seed < 20; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 16, 1, 2, 1,
                    new dev.dungeonlab.dungeoneer.core.model.StyleMix(0.0, 0.0, 1.0)).generate();
            int hub = graph.nodes().stream()
                    .filter(n -> n.role() == Role.HUB).findFirst().orElseThrow().id();
            assertTrue(graph.adjacency().get(hub).size() >= 4,
                    "seed=" + seed + " hub-and-wings hub degree="
                            + graph.adjacency().get(hub).size());
        }
    }

    @Test
    void verticalStyleSplitsAndMergesBeforeTheGate() {
        for (long seed = 0; seed < 20; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 12, 1, 2, 1,
                    new dev.dungeonlab.dungeoneer.core.model.StyleMix(0.0, 1.0, 0.0)).generate();
            assertTrue(isSplitMerge(graph), "seed=" + seed + " vertical mix must split-merge");
        }
    }

    @Test
    void proceduralGraphsRequireASecondBigKeyBeforeTheBoss() {
        for (long seed = 0; seed < 50; seed++) {
            ProgressionGraph graph = generate(seed, 12, 1);
            GraphValidator.validateOrThrow(graph);
            List<GraphEdge> required = requiredLocksOnBossPath(graph);
            assertTrue(required.size() >= 2,
                    "seed=" + seed + " boss path must cross two locks, got " + required);
            assertTrue(required.stream().anyMatch(e -> "key_gate".equals(e.requiredKey())),
                    "seed=" + seed + " missing key_gate on the required path");
            assertTrue(required.stream().anyMatch(e ->
                            ProgressionGraphGenerator.MINIBOSS_KEY.equals(e.requiredKey())),
                    "seed=" + seed + " missing miniboss lock on the required path");
            assertTrue(graph.keySources().containsValue("key_gate"),
                    "seed=" + seed + " key_gate must be produced");
        }
    }

    @Test
    void maxLoopsPlacesASameKeyLevelCycle() {
        for (long seed = 0; seed < 50; seed++) {
            ProgressionGraph graph = new ProgressionGraphGenerator(
                    new Random(seed), 16, 1, 2, 0).generate();
            GraphValidator.validateOrThrow(graph);
            List<GraphEdge> loops = graph.edges().stream()
                    .filter(e -> e.type() == EdgeType.LOOP).toList();
            assertFalse(loops.isEmpty(), "seed=" + seed + " maxLoops=2 must place a designed cycle");
            boolean designed = loops.stream().anyMatch(loop ->
                    keyLevel(graph, loop.from()).equals(keyLevel(graph, loop.to()))
                            && treeDistance(graph, loop.from(), loop.to()) >= 2);
            assertTrue(designed, "seed=" + seed + " loop must stay inside one key-level");
        }
    }

    private static boolean gateKeyIsLeaf(ProgressionGraph graph) {
        Integer source = graph.keySources().entrySet().stream()
                .filter(e -> "key_gate".equals(e.getValue()))
                .map(java.util.Map.Entry::getKey)
                .findFirst().orElse(null);
        if (source == null) return false;
        return graph.edges().stream().noneMatch(edge ->
                edge.from() == source
                        && (edge.type() == EdgeType.PATH || edge.type() == EdgeType.LOCKED));
    }

    private static boolean isSplitMerge(ProgressionGraph graph) {
        int hub = graph.nodes().stream()
                .filter(n -> n.role() == Role.HUB).findFirst().orElseThrow().id();
        List<Integer> children = new ArrayList<>();
        for (GraphEdge edge : graph.edges()) {
            if (edge.from() != hub) continue;
            if (edge.type() != EdgeType.PATH) continue;
            children.add(edge.to());
        }
        if (children.size() < 2) return false;
        Set<Integer> first = directedReachable(graph, children.get(0));
        for (int i = 1; i < children.size(); i++) {
            Set<Integer> next = directedReachable(graph, children.get(i));
            next.retainAll(first);
            if (!next.isEmpty()) return true;
        }
        return false;
    }

    private static Set<Integer> directedReachable(ProgressionGraph graph, int start) {
        Set<Integer> out = new HashSet<>();
        List<Integer> queue = new ArrayList<>();
        queue.add(start);
        out.add(start);
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            for (GraphEdge edge : graph.edges()) {
                if (edge.from() != current) continue;
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (out.add(edge.to())) queue.add(edge.to());
            }
        }
        return out;
    }

    private static List<GraphEdge> requiredLocksOnBossPath(ProgressionGraph graph) {
        int[] parent = new int[graph.nodes().size()];
        GraphEdge[] via = new GraphEdge[graph.nodes().size()];
        java.util.Arrays.fill(parent, -1);
        List<Integer> queue = new ArrayList<>();
        queue.add(graph.entranceId());
        parent[graph.entranceId()] = graph.entranceId();
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            if (current == graph.bossId()) break;
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (parent[edge.to()] == -1) {
                    parent[edge.to()] = current;
                    via[edge.to()] = edge;
                    queue.add(edge.to());
                }
            }
        }
        List<GraphEdge> locked = new ArrayList<>();
        int cursor = graph.bossId();
        while (cursor != graph.entranceId()) {
            GraphEdge edge = via[cursor];
            if (edge != null && edge.type() == EdgeType.LOCKED) locked.add(edge);
            cursor = parent[cursor];
            if (cursor < 0) break;
        }
        return locked;
    }

    private static java.util.Set<String> keyLevel(ProgressionGraph graph, int nodeId) {
        int[] parent = new int[graph.nodes().size()];
        GraphEdge[] via = new GraphEdge[graph.nodes().size()];
        java.util.Arrays.fill(parent, -1);
        List<Integer> queue = new ArrayList<>();
        queue.add(graph.entranceId());
        parent[graph.entranceId()] = graph.entranceId();
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            if (current == nodeId) break;
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (parent[edge.to()] == -1) {
                    parent[edge.to()] = current;
                    via[edge.to()] = edge;
                    queue.add(edge.to());
                }
            }
        }
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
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
        List<Integer> queue = new ArrayList<>();
        queue.add(from);
        dist[from] = 0;
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            if (current == to) return dist[current];
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (dist[edge.to()] == -1) {
                    dist[edge.to()] = dist[current] + 1;
                    queue.add(edge.to());
                }
            }
        }
        return -1;
    }

    private static int pathAndLockDistance(ProgressionGraph graph) {
        int[] dist = new int[graph.nodes().size()];
        java.util.Arrays.fill(dist, -1);
        List<Integer> queue = new ArrayList<>();
        queue.add(graph.entranceId());
        dist[graph.entranceId()] = 0;
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOOP || edge.type() == EdgeType.SHORTCUT) continue;
                if (dist[edge.to()] == -1) {
                    dist[edge.to()] = dist[current] + 1;
                    queue.add(edge.to());
                }
            }
        }
        return dist[graph.bossId()];
    }

    /** Key-aware BFS that collects every key except {@code blockedKey}. */
    private static boolean reachableWithoutThisKey(ProgressionGraph graph, int target, String blockedKey) {
        Set<String> keys = new HashSet<>();
        boolean[] visited = new boolean[graph.nodes().size()];
        boolean gained = true;
        while (gained) {
            gained = false;
            java.util.Arrays.fill(visited, false);
            List<Integer> queue = new ArrayList<>();
            queue.add(graph.entranceId());
            visited[graph.entranceId()] = true;
            while (!queue.isEmpty()) {
                int current = queue.remove(0);
                String produced = graph.keySources().get(current);
                if (produced != null && !produced.equals(blockedKey) && keys.add(produced)) {
                    gained = true;
                }
                for (GraphEdge edge : graph.adjacency().get(current)) {
                    if (edge.type() == EdgeType.LOCKED && !keys.contains(edge.requiredKey())) continue;
                    if (!visited[edge.to()]) {
                        visited[edge.to()] = true;
                        queue.add(edge.to());
                    }
                }
            }
            if (visited[target]) return true;
        }
        return visited[target];
    }

    private static boolean reachableWithoutAnyKey(ProgressionGraph graph, int target) {
        boolean[] visited = new boolean[graph.nodes().size()];
        List<Integer> queue = new ArrayList<>();
        queue.add(graph.entranceId());
        visited[graph.entranceId()] = true;
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            if (current == target) return true;
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOCKED) continue;
                if (!visited[edge.to()]) {
                    visited[edge.to()] = true;
                    queue.add(edge.to());
                }
            }
        }
        return false;
    }

    private static boolean reachableWithoutKey(ProgressionGraph graph, int target, String key) {
        boolean[] visited = new boolean[graph.nodes().size()];
        List<Integer> queue = new ArrayList<>();
        queue.add(graph.entranceId());
        visited[graph.entranceId()] = true;
        while (!queue.isEmpty()) {
            int current = queue.remove(0);
            if (current == target) return true;
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (edge.type() == EdgeType.LOCKED && key.equals(edge.requiredKey())) continue;
                if (!visited[edge.to()]) {
                    visited[edge.to()] = true;
                    queue.add(edge.to());
                }
            }
        }
        return false;
    }

    private static String canonical(ProgressionGraph graph) {
        StringBuilder sb = new StringBuilder();
        for (GraphNode n : graph.nodes()) {
            sb.append(n.id()).append(':').append(n.role()).append(':')
                    .append(n.depth()).append(':').append(n.floor()).append(':')
                    .append(n.keyId()).append(';');
        }
        for (GraphEdge e : graph.edges()) {
            sb.append(e.from()).append('>').append(e.to()).append(':')
                    .append(e.type()).append(':').append(e.requiredKey()).append(';');
        }
        return sb.toString();
    }
}
