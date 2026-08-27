package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.PartySnapshot;

import java.util.Optional;
import java.util.UUID;

public interface PartyDirectory extends dev.dungeonlab.dungeoneer.core.matchmaking.PartyDirectory {
    boolean available();

    @Override
    Optional<PartySnapshot> partyOf(UUID playerId);
}
