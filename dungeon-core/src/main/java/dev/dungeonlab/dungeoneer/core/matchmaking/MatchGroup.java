package dev.dungeonlab.dungeoneer.core.matchmaking;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record MatchGroup(UUID matchId, String spec, List<PartySnapshot> parties) {
    public MatchGroup {
        Objects.requireNonNull(matchId, "matchId");
        if (spec == null || spec.isBlank()) throw new IllegalArgumentException("spec is required");
        spec = spec.trim();
        parties = List.copyOf(Objects.requireNonNull(parties, "parties"));
        if (parties.isEmpty()) throw new IllegalArgumentException("match must contain parties");
    }

    public int playerCount() {
        return parties.stream().mapToInt(PartySnapshot::size).sum();
    }

    public List<UUID> playerIds() {
        return parties.stream().flatMap(party -> party.memberIds().stream()).toList();
    }
}
