package dev.dungeonlab.dungeoneer.core.matchmaking;

import java.time.Instant;
import java.util.Objects;

public record MatchQueueEntry(PartySnapshot party, String spec, Instant queuedAt) {
    public MatchQueueEntry {
        Objects.requireNonNull(party, "party");
        if (spec == null || spec.isBlank()) throw new IllegalArgumentException("spec is required");
        spec = spec.trim();
        Objects.requireNonNull(queuedAt, "queuedAt");
    }
}
