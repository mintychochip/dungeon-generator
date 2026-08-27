package dev.dungeonlab.dungeoneer.core.generator;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.model.Blueprint;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;

import java.util.List;
import java.util.Map;

/**
 * Complete pure generation result: graph, layout, routes, blueprint, and
 * decorations, plus the archetype selected for every room node.
 */
public record DungeonSpec(
        DungeonConfig config,
        ProgressionGraph graph,
        FloorPlan floorPlan,
        List<Route> routes,
        Blueprint blueprint,
        DecorationPlan decorations,
        Map<Integer, Archetype> archetypes) {

    public DungeonSpec {
        config = config.validate();
        routes = List.copyOf(routes);
        archetypes = Map.copyOf(archetypes);
    }
}
