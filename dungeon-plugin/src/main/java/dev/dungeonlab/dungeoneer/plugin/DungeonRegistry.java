package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import org.bukkit.Location;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Holds the latest completed dungeon for inspection and replacement. */
public final class DungeonRegistry {

    private final AtomicReference<ActiveDungeon> active = new AtomicReference<>();

    public void register(DungeonSpec spec, Location origin) {
        active.set(new ActiveDungeon(spec, origin.clone()));
    }

    public Optional<ActiveDungeon> active() {
        return Optional.ofNullable(active.get());
    }

    public record ActiveDungeon(DungeonSpec spec, Location origin) {
        public ActiveDungeon {
            origin = origin.clone();
        }
    }
}
