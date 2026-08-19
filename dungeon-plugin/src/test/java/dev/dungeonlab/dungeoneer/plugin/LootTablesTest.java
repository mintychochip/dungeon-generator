package dev.dungeonlab.dungeoneer.plugin;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LootTablesTest {
    @Test
    void bossTableIsNotTheHardcodedIngotStub() {
        var stacks = LootTables.items("dungeoneer/boss");
        assertFalse(stacks.isEmpty());
        assertTrue(stacks.stream().anyMatch(stack -> stack.item().equals("diamond") && stack.count() >= 3));
        assertTrue(stacks.stream().noneMatch(stack -> stack.item().equals("iron_ingot")));
    }

    @Test
    void commonTableLoadsFromClasspath() {
        assertFalse(LootTables.items("dungeoneer/common").isEmpty());
        assertFalse(LootTables.items("dungeoneer/treasure").isEmpty());
    }
}
