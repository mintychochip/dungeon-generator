package dev.dungeonlab.dungeoneer.core.matchmaking;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record PartySnapshot(UUID partyId, UUID leaderId, List<UUID> memberIds) {
    public PartySnapshot {
        Objects.requireNonNull(partyId, "partyId");
        Objects.requireNonNull(leaderId, "leaderId");
        memberIds = List.copyOf(Objects.requireNonNull(memberIds, "memberIds"));
        if (memberIds.isEmpty()) throw new IllegalArgumentException("party must have members");
        if (!memberIds.contains(leaderId)) throw new IllegalArgumentException("leader must be a member");
        if (memberIds.stream().anyMatch(Objects::isNull)) throw new IllegalArgumentException("member IDs cannot be null");
        if (memberIds.stream().distinct().count() != memberIds.size()) throw new IllegalArgumentException("member IDs must be unique");
    }

    public int size() { return memberIds.size(); }

    public boolean hasMember(UUID playerId) { return memberIds.contains(playerId); }
}
