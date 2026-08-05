package dev.dungeonlab.dungeoneer.core.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class DungeonConfigTest {

    @Test
    void defaultsPassValidation() {
        DungeonConfig config = DungeonConfig.defaults();
        assertEquals(256, config.width());
        assertEquals(256, config.length());
        assertEquals(1, config.floors());
        assertEquals(48, config.floorHeight());
        config.validate(); // must not throw
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withWidth(32).validate());
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withWidth(1024).validate());
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withFloors(0).validate());
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withFloors(5).validate());
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withFloorHeight(8).validate());
        assertThrows(IllegalArgumentException.class,
                () -> DungeonConfig.defaults().withFloorHeight(96).validate());
    }

    @Test
    void styleMixMustSumToOne() {
        assertThrows(IllegalArgumentException.class, () -> new StyleMix(0.5, 0.2, 0.1));
        new StyleMix(0.7, 0.2, 0.1).validate(); // ok
        assertThrows(IllegalArgumentException.class, () -> new StyleMix(0.8, 0.2, 0.1).validate());
    }
}
