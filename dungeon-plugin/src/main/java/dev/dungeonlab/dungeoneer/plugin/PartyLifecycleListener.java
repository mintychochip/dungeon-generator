package dev.dungeonlab.dungeoneer.plugin;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Objects;

public final class PartyLifecycleListener implements Listener {
    private final PartyMatchmakingService matchmaking;
    private final MatchLaunchCoordinator launcher;

    public PartyLifecycleListener(PartyMatchmakingService matchmaking, MatchLaunchCoordinator launcher) {
        this.matchmaking = Objects.requireNonNull(matchmaking, "matchmaking");
        this.launcher = Objects.requireNonNull(launcher, "launcher");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        var playerId = event.getPlayer().getUniqueId();
        matchmaking.removePlayer(playerId);
        launcher.removePlayer(playerId);
    }
}
