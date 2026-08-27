package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.MatchGroup;
import dev.dungeonlab.dungeoneer.core.matchmaking.Matchmaker;
import dev.dungeonlab.dungeoneer.core.matchmaking.PartySnapshot;
import dev.dungeonlab.dungeoneer.core.matchmaking.QueueResult;
import org.bukkit.entity.Player;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class PartyMatchmakingService {
    private final PartyDirectory parties;
    private final Matchmaker matchmaker;
    private final MatchLaunchHandler launchHandler;
    private final DungeonLaunchGate launchGate;
    private final Deque<MatchGroup> pending = new ArrayDeque<>();

    public PartyMatchmakingService(PartyDirectory parties, int maxPlayers, int timeoutSeconds,
                                   MatchLaunchHandler launchHandler, DungeonLaunchGate launchGate) {
        this.parties = Objects.requireNonNull(parties, "parties");
        this.launchHandler = Objects.requireNonNull(launchHandler, "launchHandler");
        this.launchGate = Objects.requireNonNull(launchGate, "launchGate");
        this.matchmaker = new Matchmaker(maxPlayers, Duration.ofSeconds(timeoutSeconds), Clock.systemUTC(), parties);
    }

    public boolean available() { return parties.available(); }

    public QueueResult queue(Player leader, String spec) {
        Objects.requireNonNull(leader, "leader");
        Optional<PartySnapshot> party = parties.partyOf(leader.getUniqueId());
        return party.map(snapshot -> matchmaker.enqueue(leader.getUniqueId(), snapshot, spec))
                .orElse(QueueResult.NOT_QUEUED);
    }

    public QueueResult cancel(Player actor) { return matchmaker.cancel(actor.getUniqueId()); }
    public int queuedCount() { return matchmaker.queuedCount(); }

    public void tick() {
        matchmaker.tick();
        pending.addAll(matchmaker.drainMatches());
        if (pending.isEmpty() || !launchGate.tryAcquire()) return;
        MatchGroup match = pending.pollFirst();
        if (match == null) {
            launchGate.release();
            return;
        }
        try {
            launchHandler.launch(match);
        } catch (RuntimeException error) {
            pending.addFirst(match);
            launchGate.release();
            throw error;
        }
    }

    public void removePlayer(UUID playerId) {
        matchmaker.removePlayer(playerId);
        pending.removeIf(match -> match.playerIds().contains(playerId));
    }

    public void shutdown() {
        matchmaker.clear();
        pending.clear();
    }
}
