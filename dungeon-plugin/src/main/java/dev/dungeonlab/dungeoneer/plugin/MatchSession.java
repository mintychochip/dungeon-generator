package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.MatchGroup;
import org.bukkit.Location;

import java.util.List;
import java.util.UUID;

public record MatchSession(UUID matchId, List<UUID> playerIds, String spec, Location origin) {
    public MatchSession {
        playerIds = List.copyOf(playerIds);
        origin = origin.clone();
    }

    public static MatchSession from(MatchGroup match, Location origin) {
        return new MatchSession(match.matchId(), match.playerIds(), match.spec(), origin);
    }
}
