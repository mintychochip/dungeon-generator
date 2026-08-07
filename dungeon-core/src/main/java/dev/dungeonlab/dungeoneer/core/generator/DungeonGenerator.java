package dev.dungeonlab.dungeoneer.core.generator;

import dev.dungeonlab.dungeoneer.core.compiled.ContentSpecAdapter;
import dev.dungeonlab.dungeoneer.core.compiled.ExplicitGraphBuilder;
import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.archetype.ArchetypeAssigner;
import dev.dungeonlab.dungeoneer.core.build.BlueprintBuilder;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlanner;
import dev.dungeonlab.dungeoneer.core.graph.GraphValidator;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraph;
import dev.dungeonlab.dungeoneer.core.graph.ProgressionGraphGenerator;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.route.ConnectorRouter;
import dev.dungeonlab.dungeoneer.core.route.Route;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlan;
import dev.dungeonlab.dungeoneer.core.spatial.FloorPlanner;

import java.util.List;
import java.util.Map;
import java.util.Random;

/** Orchestrates graph, archetype, spatial, routing, blueprint, and content stages. */
public final class DungeonGenerator {

    public DungeonSpec generate(DungeonConfig requested) {
        DungeonConfig config = requested.validate();
        return generateProcedural(config, nodeBudget(config), 2, 1);
    }

    /** Interprets a canonical compiled spec through the existing pure stages. */
    public DungeonSpec generate(LoadedSpec loaded) {
        if (loaded.mode() == LoadedSpec.Mode.PARAMETER) {
            LoadedSpec.Parameter parameter = loaded.parameter();
            int budget = parameter.nodeBudget() == 0
                    ? nodeBudget(parameter.config()) : parameter.nodeBudget();
            return generateProcedural(parameter.config(), budget,
                    parameter.maxLoops(), parameter.maxShortcuts());
        }

        LoadedSpec.Explicit explicit = loaded.explicit();
        ExplicitGraphBuilder.Built built = new ExplicitGraphBuilder()
                .build(explicit, explicit.config().styleMix());
        return generateFromGraph(explicit.config(), built.graph(), built.archetypes(),
                explicit.content());
    }

    private DungeonSpec generateProcedural(DungeonConfig config, int nodeBudget,
                                           int maxLoops, int maxShortcuts) {
        ProgressionGraph graph = new ProgressionGraphGenerator(
                new Random(config.seed()), nodeBudget, config.floors(),
                maxLoops, maxShortcuts).generate();
        GraphValidator.validateOrThrow(graph);
        Map<Integer, Archetype> archetypes = new ArchetypeAssigner(
                new Random(config.seed() ^ 0xA2F1_9C4D_77B3_2E11L), config.styleMix()).assign(graph);
        return generateFromGraph(config, graph, archetypes, Map.of());
    }

    private DungeonSpec generateFromGraph(DungeonConfig config, ProgressionGraph graph,
                                          Map<Integer, Archetype> archetypes,
                                          Map<Integer, LoadedSpec.RoomContent> authoredContent) {
        FloorPlan floorPlan = new FloorPlanner(
                new Random(config.seed() ^ 0x5EED_1234_9ABCL), config).plan(graph, archetypes);
        List<Route> routes = new ConnectorRouter().route(graph, floorPlan);
        var blueprint = new BlueprintBuilder(config).build(floorPlan, routes);
        DecorationPlan decorations = authoredContent.isEmpty()
                ? new DecorationPlanner(config.seed() ^ 0xD00D_BAAD_CAFE_1234L)
                        .plan(graph, floorPlan, routes, config)
                : ContentSpecAdapter.apply(graph, floorPlan, routes, config, authoredContent);
        return new DungeonSpec(config, graph, archetypes, floorPlan, routes, blueprint, decorations);
    }

    private int nodeBudget(DungeonConfig config) {
        int footprintBudget = (config.width() * config.length()) / 4096;
        return Math.min(24, Math.max(8, footprintBudget + config.floors() * 2));
    }
}
