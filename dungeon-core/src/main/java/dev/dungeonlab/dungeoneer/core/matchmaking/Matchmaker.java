package dev.dungeonlab.dungeoneer.core.matchmaking;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class Matchmaker {
    private final int maxPlayers;
    private final Duration timeout;
    private final Clock clock;
    private final PartyDirectory parties;
    private final Deque<MatchQueueEntry> queue = new ArrayDeque<>();
    private final Deque<MatchGroup> matches = new ArrayDeque<>();

    public Matchmaker(int maxPlayers, Duration timeout, Clock clock) {
        this(maxPlayers, timeout, clock, null);
    }

    public Matchmaker(int maxPlayers, Duration timeout, Clock clock, PartyDirectory parties) {
        if (maxPlayers < 1) throw new IllegalArgumentException("maxPlayers must be >= 1");
        if (timeout.isNegative() || timeout.isZero()) throw new IllegalArgumentException("timeout must be positive");
        this.maxPlayers = maxPlayers;
        this.timeout = Objects.requireNonNull(timeout, "timeout");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.parties = parties;
    }

    public synchronized QueueResult enqueue(UUID actor, PartySnapshot party, String spec) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(party, "party");
        if (!party.leaderId().equals(actor)) return QueueResult.NOT_LEADER;
        if (party.size() > maxPlayers) return QueueResult.OVERSIZED;
        if (queue.stream().anyMatch(entry -> entry.party().partyId().equals(party.partyId()))) return QueueResult.DUPLICATE_PARTY;
        if (queue.stream().anyMatch(entry -> entry.party().memberIds().stream().anyMatch(party.memberIds()::contains))) {
            return QueueResult.PLAYER_ALREADY_QUEUED;
        }
        if (parties != null && !sameCurrentParty(party)) return QueueResult.STALE_PARTY;
        queue.addLast(new MatchQueueEntry(party, spec, clock.instant()));
        int matchCountBefore = matches.size();
        removeStaleEntries();
        formFullMatches();
        return matches.size() > matchCountBefore ? QueueResult.MATCHED : QueueResult.QUEUED;
    }

    public synchronized QueueResult cancel(UUID actor) {
        Objects.requireNonNull(actor, "actor");
        MatchQueueEntry entry = queue.stream().filter(candidate -> candidate.party().hasMember(actor)).findFirst().orElse(null);
        if (entry == null) return QueueResult.NOT_QUEUED;
        if (parties != null) {
            PartySnapshot current = currentParty(entry.party());
            if (current == null || !sameParty(entry.party(), current)) {
                queue.remove(entry);
                return QueueResult.STALE_PARTY;
            }
            if (!current.leaderId().equals(actor)) return QueueResult.NOT_LEADER;
        } else if (!entry.party().leaderId().equals(actor)) {
            return QueueResult.NOT_LEADER;
        }
        queue.remove(entry);
        return QueueResult.CANCELLED;
    }

    public synchronized QueueResult cancel(UUID actor, UUID partyId) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(partyId, "partyId");
        MatchQueueEntry entry = queue.stream().filter(candidate -> candidate.party().partyId().equals(partyId)).findFirst().orElse(null);
        if (entry == null) return QueueResult.NOT_QUEUED;
        if (!entry.party().hasMember(actor)) return QueueResult.NOT_LEADER;
        return cancel(actor);
    }

    public synchronized void removePlayer(UUID playerId) {
        queue.removeIf(entry -> entry.party().hasMember(playerId));
    }

    public synchronized MatchQueueEntry queuedParty(UUID partyId) {
        return queue.stream().filter(entry -> entry.party().partyId().equals(partyId)).findFirst().orElse(null);
    }

    public synchronized List<MatchGroup> drainMatches() {
        List<MatchGroup> drained = new ArrayList<>(matches);
        matches.clear();
        return drained;
    }

    public synchronized void tick() {
        tick(clock.instant());
    }

    public synchronized void tick(Instant now) {
        Objects.requireNonNull(now, "now");
        removeStaleEntries();
        formFullMatches();
        MatchQueueEntry first = queue.peekFirst();
        if (first == null || first.queuedAt().plus(timeout).isAfter(now)) return;
        removeStaleEntries();
        formTimedOutMatch();
    }

    public synchronized int queuedCount() { return queue.size(); }

    public synchronized void clear() {
        queue.clear();
        matches.clear();
    }

    private void removeStaleEntries() {
        if (parties == null) return;
        queue.removeIf(entry -> !sameCurrentParty(entry.party()));
    }

    private boolean sameCurrentParty(PartySnapshot expected) {
        PartySnapshot current = currentParty(expected);
        return current != null && sameParty(expected, current);
    }

    private PartySnapshot currentParty(PartySnapshot expected) {
        return parties.partyOf(expected.leaderId())
                .filter(current -> current.partyId().equals(expected.partyId()))
                .orElse(null);
    }

    private boolean sameParty(PartySnapshot expected, PartySnapshot current) {
        return expected.leaderId().equals(current.leaderId()) && expected.memberIds().equals(current.memberIds());
    }

    private void formFullMatches() {
        while (!queue.isEmpty()) {
            int size = 0;
            List<MatchQueueEntry> selected = new ArrayList<>();
            for (MatchQueueEntry entry : queue) {
                if (!sameSpec(entry, queue.peekFirst())) break;
                if (size + entry.party().size() > maxPlayers) break;
                selected.add(entry);
                size += entry.party().size();
                if (size == maxPlayers) break;
            }
            if (size < maxPlayers) return;
            removeAndMatch(selected);
        }
    }

    private void formTimedOutMatch() {
        MatchQueueEntry first = queue.peekFirst();
        int size = 0;
        List<MatchQueueEntry> selected = new ArrayList<>();
        for (MatchQueueEntry entry : queue) {
            if (!sameSpec(entry, first)) break;
            if (size + entry.party().size() > maxPlayers) break;
            selected.add(entry);
            size += entry.party().size();
        }
        if (!selected.isEmpty()) removeAndMatch(selected);
    }

    private boolean sameSpec(MatchQueueEntry left, MatchQueueEntry right) {
        return right != null && left.spec().equals(right.spec());
    }

    private void removeAndMatch(List<MatchQueueEntry> selected) {
        selected.forEach(queue::remove);
        matches.addLast(new MatchGroup(UUID.randomUUID(), selected.getFirst().spec(),
                selected.stream().map(MatchQueueEntry::party).toList()));
    }
}
