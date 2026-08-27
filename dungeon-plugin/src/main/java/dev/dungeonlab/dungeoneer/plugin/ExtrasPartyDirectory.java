package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.PartySnapshot;
import dev.mintychochip.api.Party;
import dev.mintychochip.api.PartyService;
import org.bukkit.Bukkit;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class ExtrasPartyDirectory implements PartyDirectory {
    private final Supplier<PartyService> resolver;

    public ExtrasPartyDirectory() {
        this(() -> Bukkit.getServicesManager().load(PartyService.class));
    }

    public ExtrasPartyDirectory(Supplier<PartyService> resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    @Override
    public boolean available() {
        return resolver.get() != null;
    }

    @Override
    public Optional<PartySnapshot> partyOf(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        PartyService service = resolver.get();
        if (service == null) return Optional.empty();
        return service.partyOf(playerId).map(this::snapshot);
    }

    private PartySnapshot snapshot(Party party) {
        return new PartySnapshot(party.partyId(), party.leaderId(), party.memberIds());
    }
}
