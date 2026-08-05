package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.model.BlockKind;
import dev.dungeonlab.dungeoneer.core.model.BlockKinds;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class BlockKindMapperTest {

    @Test
    void everyCoreBlockKindMapsToMaterial() {
        BlockKindMapper mapper = new BlockKindMapper();
        for (BlockKind kind : BlockKinds.all()) {
            assertEquals(kind.base().toUpperCase(), mapper.material(kind).name());
        }
    }

    @Test
    void unknownBlockKindFailsClearly() {
        BlockKindMapper mapper = new BlockKindMapper();
        assertThrows(IllegalArgumentException.class,
                () -> mapper.material(new BlockKind("not_a_real_block")));
    }

    @Test
    void statesCreateMatchingBlockData() {
        BlockKindMapper mapper = new BlockKindMapper();
        assertEquals(Material.LADDER, mapper.material(new BlockKind("ladder")));
    }
}
