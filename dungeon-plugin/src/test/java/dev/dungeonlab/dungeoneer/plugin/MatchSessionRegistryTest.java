package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.MatchGroup;
import dev.dungeonlab.dungeoneer.core.matchmaking.PartySnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MatchSessionRegistryTest {
    @Test
    void removesSessionByMemberAndClearsRegistry() {
        UUID matchId = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        MatchGroup group = new MatchGroup(matchId, "tower",
                List.of(new PartySnapshot(UUID.randomUUID(), player, List.of(player))));
        MatchSessionRegistry registry = new MatchSessionRegistry();
        registry.register(MatchSession.from(group, new org.bukkit.Location(null, 0, 0, 0)));

        assertEquals(1, registry.removePlayer(player));
        assertEquals(0, registry.size());
        assertFalse(registry.remove(matchId));
    }
}
