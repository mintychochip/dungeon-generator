package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.Vocabulary;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Paper lifecycle adapter; generation work is delegated to pure core services. */
public final class DungeoneerPlugin extends JavaPlugin {

    private PluginSettings settings;
    private GenerationService generation;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = PluginSettings.from(configValues());
        settings.toDungeonConfig();
        generation = new GenerationService();
        DungeonRegistry registry = new DungeonRegistry();
        DungeonContentListener listener = new DungeonContentListener(this);
        getServer().getPluginManager().registerEvents(listener, this);
        DungeonContentApplier content = new DungeonContentApplier(this, listener);
        Vocabulary vocabulary = Vocabulary.from(
                Objects.requireNonNull(getClassLoader().getResourceAsStream("vocab.json"),
                        "vocab.json missing from plugin resources"));
        CompiledSpecRegistry specs = new CompiledSpecRegistry(getClassLoader(), vocabulary);
        DungeonCommand command = new DungeonCommand(this, generation,
                new BlueprintPaster(new BlockKindMapper()), content, registry, specs);
        Objects.requireNonNull(getCommand("dungeon"), "dungeon command missing from plugin.yml")
                .setExecutor(command);
        getCommand("dungeon").setTabCompleter(command);
        getLogger().info("Dungeoneer enabled with " + settings.width() + "x" + settings.length()
                + " footprint and " + settings.floors() + " floor(s)");
    }

    @Override
    public void onDisable() {
        if (generation != null) generation.close();
    }

    public PluginSettings settings() {
        if (settings == null) throw new IllegalStateException("plugin is not enabled");
        return settings;
    }

    private Map<String, Object> configValues() {
        Map<String, Object> values = new HashMap<>();
        values.put("width", getConfig().getInt("width", 256));
        values.put("length", getConfig().getInt("length", 256));
        values.put("floors", getConfig().getInt("floors", 1));
        values.put("floor-height", getConfig().getInt("floor-height", 48));
        values.put("seed", getConfig().getLong("seed", 0L));
        values.put("blocks-per-tick", getConfig().getInt("blocks-per-tick", 2048));
        values.put("style.structured", getConfig().getDouble("style.structured", 0.7));
        values.put("style.vertical", getConfig().getDouble("style.vertical", 0.2));
        values.put("style.cavern", getConfig().getDouble("style.cavern", 0.1));
        return values;
    }
}
