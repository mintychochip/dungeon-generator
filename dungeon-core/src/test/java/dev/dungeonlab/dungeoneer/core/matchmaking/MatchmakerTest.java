package dev.dungeonlab.dungeoneer.core.matchmaking;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MatchmakerTest {
    private static final Instant NOW = Instant.parse("2026-08-12T00:00:00Z");
    private final UUID leaderA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final UUID memberA = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private final UUID leaderB = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private final UUID leaderC = UUID.fromString("00000000-0000-0000-0000-000000000004");

    @Test
    void queuesWholePartiesAndFormsAtCapacity() {
        Matchmaker matchmaker = new Matchmaker(4, Duration.ofSeconds(60), fixedClock());
        PartySnapshot first = party("00000000-0000-0000-0000-000000000011", leaderA, memberA);
        PartySnapshot second = party("00000000-0000-0000-0000-000000000012", leaderB, leaderC);

        assertEquals(QueueResult.QUEUED, matchmaker.enqueue(leaderA, first, "tower"));
        assertEquals(QueueResult.MATCHED, matchmaker.enqueue(leaderB, second, "tower"));
        MatchGroup group = matchmaker.drainMatches().getFirst();
        assertEquals(4, group.playerCount());
        assertEquals(List.of(first, second), group.parties());
    }

    @Test
    void timeoutLaunchesFittingPrefixAndRetainsNextParty() {
        Matchmaker matchmaker = new Matchmaker(4, Duration.ofSeconds(60), fixedClock());
        PartySnapshot first = party("00000000-0000-0000-0000-000000000021", leaderA, memberA);
        UUID memberB = UUID.fromString("00000000-0000-0000-0000-000000000005");
        PartySnapshot second = party("00000000-0000-0000-0000-000000000022", leaderB, leaderC, memberB);
        assertEquals(QueueResult.QUEUED, matchmaker.enqueue(leaderA, first, "tower"));
        assertEquals(QueueResult.QUEUED, matchmaker.enqueue(leaderB, second, "tower"));

        matchmaker.tick(NOW.plusSeconds(60));

        List<MatchGroup> matches = matchmaker.drainMatches();
        assertEquals(1, matches.size());
        assertEquals(List.of(first), matches.getFirst().parties());
        assertNotNull(matchmaker.queuedParty(second.partyId()));
    }

    @Test
    void rejectsOversizedPartyAndNonLeader() {
        Matchmaker matchmaker = new Matchmaker(2, Duration.ofSeconds(60), fixedClock());
        PartySnapshot oversized = party("00000000-0000-0000-0000-000000000031", leaderA, memberA, leaderB);
        assertEquals(QueueResult.OVERSIZED, matchmaker.enqueue(leaderA, oversized, "tower"));
        assertEquals(QueueResult.NOT_LEADER, matchmaker.enqueue(memberA,
                party("00000000-0000-0000-0000-000000000032", leaderA, memberA), "tower"));
    }

    private static Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    private static PartySnapshot party(String partyId, UUID leader, UUID... members) {
        return new PartySnapshot(UUID.fromString(partyId), leader,
                java.util.stream.Stream.concat(java.util.stream.Stream.of(leader), List.of(members).stream()).toList());
    }
}
