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

/** Complete pure generation result ready for a platform-specific paste adapter. */
public record DungeonSpec(
        DungeonConfig config,
        ProgressionGraph graph,
        Map<Integer, Archetype> archetypes,
        FloorPlan floorPlan,
        List<Route> routes,
        Blueprint blueprint,
        DecorationPlan decorations) {

    public DungeonSpec {
        config = config.validate();
        archetypes = Map.copyOf(archetypes);
        routes = List.copyOf(routes);
    }
}
