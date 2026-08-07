package dev.dungeonlab.dungeoneer.core.compiled;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.graph.EdgeType;
import dev.dungeonlab.dungeoneer.core.graph.GraphEdge;
import dev.dungeonlab.dungeoneer.core.graph.GraphNode;
import dev.dungeonlab.dungeoneer.core.graph.GraphValidator;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.Role;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Converts authored node/edge references into the existing validated graph model. */
public final class ExplicitGraphBuilder {
    public record Built(ProgressionGraph graph, Map<Integer, Archetype> archetypes) {
        public Built {
            archetypes = Map.copyOf(archetypes);
        }
    }

    public Built build(LoadedSpec.Explicit spec, StyleMix styleMix) {
        List<LoadedSpec.Node> refs = new ArrayList<>(spec.nodes());
        refs.sort(Comparator.comparingInt(LoadedSpec.Node::id));
        for (int index = 0; index < refs.size(); index++) {
            if (refs.get(index).id() != index) {
                throw new IllegalArgumentException(
                        "explicit node ids must be dense 0..n-1; expected " + index
                                + ", got " + refs.get(index).id());
            }
        }

        int entrance = nodeIdWithRole(refs, "entrance");
        int boss = nodeIdWithRole(refs, "boss");
        List<GraphEdge> edges = spec.edges().stream()
                .map(edge -> new GraphEdge(edge.from(), edge.to(),
                        EdgeType.valueOf(edge.type().toUpperCase(Locale.ROOT)), edge.requiredKey()))
                .toList();
        List<GraphNode> seedNodes = refs.stream()
                .map(node -> new GraphNode(node.id(),
                        Role.valueOf(node.role().toUpperCase(Locale.ROOT)), 0, node.floor(), node.keyId()))
                .toList();
        ProgressionGraph seedGraph = new ProgressionGraph(seedNodes, edges, entrance, boss);
        Map<Integer, Integer> distances = distances(seedGraph);
        List<GraphNode> nodes = refs.stream()
                .map(node -> new GraphNode(node.id(),
                        Role.valueOf(node.role().toUpperCase(Locale.ROOT)),
                        node.depth() == null ? distances.getOrDefault(node.id(), 0) : node.depth(),
                        node.floor(), node.keyId()))
                .toList();
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, entrance, boss);
        GraphValidator.validateOrThrow(graph);

        Map<Integer, Archetype> archetypes = new ArchetypeAssigner(
                new java.util.Random(spec.config().seed() ^ 0xA2F1_9C4D_77B3_2E11L), styleMix)
                .assign(graph);
        for (LoadedSpec.Node node : refs) {
            if (node.archetype() != null) {
                archetypes.put(node.id(), Archetype.valueOf(node.archetype().toUpperCase(Locale.ROOT)));
            }
        }
        return new Built(graph, archetypes);
    }

    private static int nodeIdWithRole(List<LoadedSpec.Node> nodes, String role) {
        return nodes.stream()
                .filter(node -> node.role().equalsIgnoreCase(role))
                .mapToInt(LoadedSpec.Node::id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("explicit graph needs a " + role + " node"));
    }

    private static Map<Integer, Integer> distances(ProgressionGraph graph) {
        Map<Integer, Integer> distance = new HashMap<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        distance.put(graph.entranceId(), 0);
        queue.add(graph.entranceId());
        while (!queue.isEmpty()) {
            int current = queue.remove();
            for (GraphEdge edge : graph.adjacency().get(current)) {
                if (distance.putIfAbsent(edge.to(), distance.get(current) + 1) == null) {
                    queue.add(edge.to());
                }
            }
        }
        return distance;
    }
}
