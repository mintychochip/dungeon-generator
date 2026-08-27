package dev.dungeonlab.dungeoneer.core.matchmaking;

public enum QueueResult {
    QUEUED,
    MATCHED,
    NOT_LEADER,
    DUPLICATE_PARTY,
    PLAYER_ALREADY_QUEUED,
    OVERSIZED,
    CANCELLED,
    NOT_QUEUED,
    STALE_PARTY
}
