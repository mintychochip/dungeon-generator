package dev.dungeonlab.dungeoneer.core.generator;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.tile.TileFixtures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class DungeonGeneratorTest {

    @Test
    void generatesCompleteDeterministicTileSpec() {
        DungeonConfig config = DungeonConfig.defaults()
                .withSeed(1234L).withWidth(128).withLength(128).withFloors(2).withFloorHeight(24);
        DungeonSpec first = new DungeonGenerator().generate(config, TileFixtures.debug());
        DungeonSpec second = new DungeonGenerator().generate(config, TileFixtures.debug());

        assertEquals(canonical(first), canonical(second));
        assertEquals(first.floorPlan(), second.floorPlan());
        assertEquals(first.routes(), second.routes());
        assertEquals(first.blueprint().contentHash(), second.blueprint().contentHash());
        assertEquals(first.decorations(), second.decorations());
        assertEquals(config.width(), first.blueprint().width());
        assertEquals(config.floors() * config.floorHeight(), first.blueprint().height());
        assertTrue(first.blueprint().nonAirCount() > 0);
        assertTrue(first.decorations().entries().size() > 0);
    }

    @Test
    void rejectsInvalidConfigurationBeforeAllocatingBlueprint() {
        DungeonConfig invalid = DungeonConfig.defaults().withWidth(32);
        assertThrows(IllegalArgumentException.class,
                () -> new DungeonGenerator().generate(invalid, TileFixtures.debug()));
    }
    @Test
    void rejectsSpecForDifferentTileset() {
        DungeonConfig config = DungeonConfig.defaults().withWidth(128).withLength(128);
        LoadedSpec loaded = LoadedSpec.parameter("mismatch",
                new LoadedSpec.Parameter(config, 0, 2, 1), "other");

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> new DungeonGenerator().generate(loaded, TileFixtures.debug()));
        assertTrue(failure.getMessage().contains("tileset"));
    }


    private static String canonical(DungeonSpec spec) {
        return spec.graph().nodes() + "|" + spec.graph().edges() + "|"
                + spec.graph().entranceId() + ":" + spec.graph().bossId();
    }
}
