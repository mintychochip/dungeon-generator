package dev.dungeonlab.dungeoneer.core.matchmaking;

import java.util.Optional;
import java.util.UUID;

@FunctionalInterface
public interface PartyDirectory {
    Optional<PartySnapshot> partyOf(UUID playerId);
}
