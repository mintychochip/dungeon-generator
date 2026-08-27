package dev.dungeonlab.dungeoneer.core.matchmaking;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MatchmakerDirectoryTest {
    private static final UUID LEADER = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID MEMBER = UUID.fromString("10000000-0000-0000-0000-000000000002");
    private static final UUID PARTY_ID = UUID.fromString("10000000-0000-0000-0000-000000000010");
    private static final Instant NOW = Instant.parse("2026-08-12T00:00:00Z");

    @Test
    void removesChangedPartyBeforeFormingMatch() {
        PartySnapshot queued = new PartySnapshot(PARTY_ID, LEADER, List.of(LEADER, MEMBER));
        PartyDirectory directory = player -> Optional.of(new PartySnapshot(PARTY_ID, LEADER, List.of(LEADER)));
        Matchmaker matchmaker = new Matchmaker(2, Duration.ofSeconds(60), fixedClock(), directory);

        assertEquals(QueueResult.STALE_PARTY, matchmaker.enqueue(LEADER, queued, "tower"));
        assertEquals(0, matchmaker.queuedCount());
    }

    @Test
    void cancelUsesCurrentLeader() {
        PartySnapshot queued = new PartySnapshot(PARTY_ID, LEADER, List.of(LEADER, MEMBER));
        UUID newLeader = UUID.fromString("10000000-0000-0000-0000-000000000003");
        PartyDirectory directory = player -> Optional.of(new PartySnapshot(PARTY_ID, newLeader, List.of(newLeader, MEMBER)));
        Matchmaker matchmaker = new Matchmaker(3, Duration.ofSeconds(60), fixedClock());
        assertEquals(QueueResult.QUEUED, matchmaker.enqueue(LEADER, queued, "tower"));
        Matchmaker withDirectory = new Matchmaker(3, Duration.ofSeconds(60), fixedClock(), player ->
                player.equals(LEADER) ? Optional.of(queued) : directory.partyOf(player));
        assertEquals(QueueResult.QUEUED, withDirectory.enqueue(LEADER, queued, "tower"));
        assertEquals(QueueResult.NOT_LEADER, withDirectory.cancel(MEMBER));
    }

    @Test
    void cancelWithoutPartyIdFindsMemberQueueEntry() {
        PartySnapshot queued = new PartySnapshot(PARTY_ID, LEADER, List.of(LEADER, MEMBER));
        Matchmaker matchmaker = new Matchmaker(3, Duration.ofSeconds(60), fixedClock());
        assertEquals(QueueResult.QUEUED, matchmaker.enqueue(LEADER, queued, "tower"));
        assertEquals(QueueResult.CANCELLED, matchmaker.cancel(LEADER));
        assertEquals(0, matchmaker.queuedCount());
    }

    private static Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }
}
