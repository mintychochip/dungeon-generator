package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.matchmaking.MatchGroup;

@FunctionalInterface
public interface MatchLaunchHandler {
    void launch(MatchGroup match);
}
