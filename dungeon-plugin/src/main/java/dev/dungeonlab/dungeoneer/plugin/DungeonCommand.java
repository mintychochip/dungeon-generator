package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
import dev.dungeonlab.dungeoneer.core.model.DungeonConfig;
import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Command surface for async generation and latest-dungeon inspection. */
public final class DungeonCommand implements CommandExecutor, TabCompleter {

    private final DungeoneerPlugin plugin;
    private final GenerationService generation;
    private final BlueprintPaster paster;
    private final DungeonContentApplier content;
    private final DungeonRegistry registry;
    private final CompiledSpecRegistry compiledSpecs;
    private final AtomicBoolean busy = new AtomicBoolean();

    public DungeonCommand(DungeoneerPlugin plugin, GenerationService generation,
                          BlueprintPaster paster, DungeonContentApplier content,
                          DungeonRegistry registry, CompiledSpecRegistry compiledSpecs) {
        this.plugin = plugin;
        this.generation = generation;
        this.paster = paster;
        this.content = content;
        this.registry = registry;
        this.compiledSpecs = compiledSpecs;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("info")) {
            registry.active().ifPresentOrElse(active -> sendInfo(sender, active.spec()),
                    () -> sender.sendMessage(ChatColor.YELLOW + "No dungeon has been generated yet."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "A player must anchor the dungeon generation.");
            return true;
        }

        final DungeonCommandParser.Request request;
        final java.util.concurrent.CompletableFuture<DungeonSpec> future;
        try {
            request = DungeonCommandParser.parse(args, plugin.settings());
            if (request.kind() == DungeonCommandParser.Kind.LOAD) {
                LoadedSpec loaded = compiledSpecs.load(request.name());
                future = generation.generate(loaded);
            } else {
                future = generation.generate(request.toConfig(plugin.settings()));
            }
        } catch (RuntimeException exception) {
            sender.sendMessage(ChatColor.RED + exception.getMessage());
            return true;
        }
        if (!busy.compareAndSet(false, true)) {
            sender.sendMessage(ChatColor.YELLOW + "A dungeon is already generating.");
            return true;
        }

        Location origin = player.getLocation().getBlock().getLocation();
        sender.sendMessage(ChatColor.GRAY + "Generating dungeon off-thread...");
        future.whenComplete((spec, error) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (error != null) {
                        busy.set(false);
                        sender.sendMessage(ChatColor.RED + "Generation failed: " + rootMessage(error));
                        return;
                    }
                    sender.sendMessage(ChatColor.GRAY + "Pasting " + spec.blueprint().nonAirCount()
                            + " blocks in bounded main-thread batches...");
                    paster.paste(plugin, origin.getWorld(), origin, spec.blueprint(), spec.decorations(),
                            plugin.settings().blocksPerTick(), () -> {
                                content.apply(origin.getWorld(), origin, spec.decorations());
                                registry.register(spec, origin);
                                busy.set(false);
                                sender.sendMessage(ChatColor.GREEN + "Dungeon generated: "
                                        + spec.graph().nodes().size() + " rooms, "
                                        + spec.graph().edges().size() + " connections.");
                            });
                }));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("generate", "load", "info");
        if (args.length == 2 && args[0].equalsIgnoreCase("load")) {
            String prefix = args[1].toLowerCase(java.util.Locale.ROOT);
            return compiledSpecs.names().stream()
                    .filter(name -> name.toLowerCase(java.util.Locale.ROOT).startsWith(prefix))
                    .toList();
        }
        return new ArrayList<>();
    }

    private void sendInfo(CommandSender sender, DungeonSpec spec) {
        sender.sendMessage(ChatColor.AQUA + "Dungeon: " + spec.graph().nodes().size() + " rooms, "
                + spec.graph().edges().size() + " connections, " + spec.config().floors() + " floor(s), seed "
                + spec.config().seed());
        sender.sendMessage(ChatColor.AQUA + "Blueprint: " + spec.blueprint().nonAirCount()
                + " non-air blocks; content: " + spec.decorations().entries().size() + " placements.");
    }

    private String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
