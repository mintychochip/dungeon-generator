package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.TileCatalogLoader;
import dev.dungeonlab.dungeoneer.core.compiled.Vocabulary;
import dev.dungeonlab.dungeoneer.core.tile.TileCatalog;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Paper lifecycle adapter; generation work is delegated to pure core services. */
public final class DungeoneerPlugin extends JavaPlugin {

    private PluginSettings settings;
    private GenerationService generation;
    private DungeonCommand command;
    private PartyMatchmakingService matchmaking;
    private MatchLaunchCoordinator launcher;
    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = PluginSettings.from(configValues());
        settings.toDungeonConfig();
        TileCatalog catalog;
        try (InputStream input = Objects.requireNonNull(
                getClassLoader().getResourceAsStream("tilesets/" + settings.tileset() + ".json"),
                "tileset manifest missing: " + settings.tileset())) {
            catalog = TileCatalogLoader.load(input, settings.tileset());
        } catch (IOException exception) {
            throw new IllegalStateException("failed to close tileset manifest " + settings.tileset(), exception);
        }
        generation = new GenerationService(catalog);
        DungeonRegistry registry = new DungeonRegistry();
        DungeonContentListener listener = new DungeonContentListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        DungeonContentApplier content = new DungeonContentApplier(this, listener);
        Vocabulary vocabulary = Vocabulary.from(
                Objects.requireNonNull(getClassLoader().getResourceAsStream("vocab.json"),
                        "vocab.json missing from plugin resources"));
        CompiledSpecRegistry specs = new CompiledSpecRegistry(getClassLoader(), vocabulary);
        DungeonLaunchGate launchGate = new DungeonLaunchGate();
        MatchSessionRegistry sessions = new MatchSessionRegistry();
        PartyDirectory partyDirectory = new ExtrasPartyDirectory();
        launcher = new MatchLaunchCoordinator(this, generation, specs,
                new BlueprintPaster(new BlockKindMapper()), new StructurePaster(),
                new DecorationPaster(new BlockKindMapper()), content, registry, launchGate, sessions);
        matchmaking = new PartyMatchmakingService(partyDirectory,
                settings.matchMaxPlayers(), settings.matchTimeoutSeconds(), launcher, launchGate);
        this.command = new DungeonCommand(this, generation,
                new BlueprintPaster(new BlockKindMapper()), new StructurePaster(),
                new DecorationPaster(new BlockKindMapper()), content, registry, specs, matchmaking, launchGate);
        Objects.requireNonNull(getCommand("dungeon"), "dungeon command missing from plugin.yml")
                .setExecutor(this.command);
        getCommand("dungeon").setTabCompleter(this.command);
        getServer().getPluginManager().registerEvents(new PartyLifecycleListener(matchmaking, launcher), this);
        getServer().getScheduler().runTaskTimer(this, matchmaking::tick, 1L, 20L);
        getLogger().info("Dungeoneer enabled with " + settings.width() + "x" + settings.length()
                + " footprint and " + settings.floors() + " floor(s) using tileset " + catalog.id());
    }

    @Override
    public void onDisable() {
        if (matchmaking != null) matchmaking.shutdown();
        if (launcher != null) launcher.shutdown();
        if (command != null) command.shutdown();
        if (generation != null) generation.close();
    }

    public PluginSettings settings() {
        if (settings == null) throw new IllegalStateException("plugin is not enabled");
        return settings;
    }

    public PartyMatchmakingService matchmaking() {
        if (matchmaking == null) throw new IllegalStateException("plugin is not enabled");
        return matchmaking;
    }

    private Map<String, Object> configValues() {
        Map<String, Object> values = new HashMap<>();
        values.put("width", getConfig().getInt("width", 256));
        values.put("length", getConfig().getInt("length", 256));
        values.put("floors", getConfig().getInt("floors", 1));
        values.put("floor-height", getConfig().getInt("floor-height", 48));
        values.put("seed", getConfig().getLong("seed", 0L));
        values.put("blocks-per-tick", getConfig().getInt("blocks-per-tick", 2048));
        values.put("tileset", getConfig().getString("tileset", "debug"));
        values.put("style.structured", getConfig().getDouble("style.structured", 0.7));
        values.put("style.vertical", getConfig().getDouble("style.vertical", 0.2));
        values.put("style.cavern", getConfig().getDouble("style.cavern", 0.1));
        values.put("match-max-players", getConfig().getInt("match-max-players", 4));
        values.put("match-timeout-seconds", getConfig().getInt("match-timeout-seconds", 60));
        return values;
    }
}
