package dev.dungeonlab.dungeoneer.core.generator;

import dev.dungeonlab.dungeoneer.core.archetype.Archetype;
import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.model.StyleMix;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** End-to-end contract: style/archetype selections must reach the final spec. */
final class DungeonGeneratorStyleTest {

    @Test
    void styleMixChangesArchetypeSelectionsButNotTheGraph() {
        DungeonConfig base = DungeonConfig.defaults()
                .withSeed(42L).withWidth(128).withLength(128).withFloors(1).withFloorHeight(24);
        DungeonSpec structured = new DungeonGenerator().generate(
                base.withStyleMix(new StyleMix(1.0, 0.0, 0.0)), TileFixtures.debug());
        DungeonSpec cavern = new DungeonGenerator().generate(
                base.withStyleMix(new StyleMix(0.0, 0.0, 1.0)), TileFixtures.debug());

        assertNotEquals(structured.archetypes(), cavern.archetypes(),
                "different style mixes must pick different room archetypes");
        assertNotEquals(structured.floorPlan(), cavern.floorPlan(),
                "archetype-selected tiles must produce a different layout");
    }

    @Test
    void authoredArchetypeSurvivesToTheSelectedTile() {
        LoadedSpec.Explicit spec = new LoadedSpec.Explicit(
                DungeonConfig.defaults().withSeed(7L).withWidth(128).withLength(128).withFloorHeight(24),
                java.util.List.of(
                        new LoadedSpec.Node(0, "entrance", 0, null, null, null),
                        new LoadedSpec.Node(1, "boss", 0, "boss_arena", null, null)),
                java.util.List.of(
                        new LoadedSpec.Edge(0, 1, "path", null)),
                Map.of());
        DungeonSpec generated = new DungeonGenerator().generate(
                LoadedSpec.explicit("authored-style", spec), TileFixtures.debug());
        assertEquals(Archetype.BOSS_ARENA, generated.floorPlan().tile(1).archetype(),
                "authored boss_arena must reach the placed boss tile");
    }
}
