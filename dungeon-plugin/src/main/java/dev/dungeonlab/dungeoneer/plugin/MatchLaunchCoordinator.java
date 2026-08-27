package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.matchmaking.MatchGroup;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

public final class MatchLaunchCoordinator implements MatchLaunchHandler {
    private final DungeoneerPlugin plugin;
    private final GenerationService generation;
    private final CompiledSpecRegistry specs;
    private final BlueprintPaster infrastructure;
    private final StructurePaster structures;
    private final DecorationPaster decorations;
    private final DungeonContentApplier content;
    private final DungeonRegistry registry;
    private final DungeonLaunchGate launchGate;
    private final MatchSessionRegistry sessions;

    public MatchLaunchCoordinator(DungeoneerPlugin plugin, GenerationService generation,
                                  CompiledSpecRegistry specs, BlueprintPaster infrastructure,
                                  StructurePaster structures, DecorationPaster decorations,
                                  DungeonContentApplier content, DungeonRegistry registry,
                                  DungeonLaunchGate launchGate, MatchSessionRegistry sessions) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.generation = Objects.requireNonNull(generation, "generation");
        this.specs = Objects.requireNonNull(specs, "specs");
        this.infrastructure = Objects.requireNonNull(infrastructure, "infrastructure");
        this.structures = Objects.requireNonNull(structures, "structures");
        this.decorations = Objects.requireNonNull(decorations, "decorations");
        this.content = Objects.requireNonNull(content, "content");
        this.registry = Objects.requireNonNull(registry, "registry");
        this.launchGate = Objects.requireNonNull(launchGate, "launchGate");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
    }

    @Override
    public void launch(MatchGroup match) {
        Player anchor = match.playerIds().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).findFirst().orElse(null);
        if (anchor == null) {
            finish(match, ChatColor.RED + "Match cancelled: no party member is online.");
            return;
        }
        Location origin = anchor.getLocation().getBlock().getLocation();
        MatchSession session = MatchSession.from(match, origin);
        sessions.register(session);
        final LoadedSpec loaded;
        try {
            loaded = specs.load(match.spec());
        } catch (RuntimeException error) {
            finish(match, ChatColor.RED + "Match failed: " + error.getMessage());
            return;
        }
        generation.generate(loaded).whenComplete((spec, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (error != null) {
                finish(match, ChatColor.RED + "Match generation failed: " + rootMessage(error));
                return;
            }
            DungeonPasteJob job = new DungeonPasteJob(plugin, generation, infrastructure,
                    structures, decorations, content, registry);
            if (!sessions.attachJob(match.matchId(), job)) {
                job.cancel();
                return;
            }
            job.start(origin, CompletableFuture.completedFuture(spec))
                    .whenComplete((ignored, pasteError) -> Bukkit.getScheduler().runTask(plugin, () -> {
                        if (pasteError != null) {
                            finish(match, ChatColor.RED + "Match paste failed: " + rootMessage(pasteError));
                        } else {
                            placeRoster(session);
                            finish(match, ChatColor.GREEN + "Party dungeon ready for match " + match.matchId() + ".");
                        }
                    }));
        }));
    }
    public void removePlayer(java.util.UUID playerId) {
        for (int i = 0; i < sessions.removePlayer(playerId); i++) launchGate.release();
    }

    public void shutdown() {
        for (int i = 0; i < sessions.clear(); i++) launchGate.release();
    }


    private void placeRoster(MatchSession session) {
        for (int i = 0; i < session.playerIds().size(); i++) {
            Player player = Bukkit.getPlayer(session.playerIds().get(i));
            if (player != null) {
                player.teleport(session.origin().clone().add((i % 2) * 2, 0, (i / 2) * 2));
            }
        }
    }

    private void finish(MatchGroup match, String message) {
        if (!sessions.remove(match.matchId())) return;
        launchGate.release();
        match.playerIds().stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
                .forEach(player -> player.sendMessage(message));
        plugin.getLogger().info("Processed party match " + match.matchId());
    }

    private String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
