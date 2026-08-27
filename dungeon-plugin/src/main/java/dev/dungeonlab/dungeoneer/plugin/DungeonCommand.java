package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.compiled.LoadedSpec;
import dev.dungeonlab.dungeoneer.core.generator.DungeonSpec;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class DungeonCommand implements CommandExecutor, TabCompleter {
    private final DungeoneerPlugin plugin;
    private final GenerationService generation;
    private final BlueprintPaster infrastructure;
    private final StructurePaster structures;
    private final DecorationPaster decorations;
    private final DungeonContentApplier content;
    private final DungeonRegistry registry;
    private final CompiledSpecRegistry compiledSpecs;
    private final PartyMatchmakingService matchmaking;
    private final DungeonLaunchGate launchGate;
    private final AtomicBoolean busy = new AtomicBoolean();
    private final AtomicReference<DungeonPasteJob> activeJob = new AtomicReference<>();

    public DungeonCommand(DungeoneerPlugin plugin, GenerationService generation,
                          BlueprintPaster infrastructure, StructurePaster structures,
                          DecorationPaster decorations, DungeonContentApplier content,
                          DungeonRegistry registry, CompiledSpecRegistry compiledSpecs,
                          PartyMatchmakingService matchmaking, DungeonLaunchGate launchGate) {
        this.plugin = plugin;
        this.generation = generation;
        this.infrastructure = infrastructure;
        this.structures = structures;
        this.decorations = decorations;
        this.content = content;
        this.registry = registry;
        this.compiledSpecs = compiledSpecs;
        this.matchmaking = matchmaking;
        this.launchGate = launchGate;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("party")) return handleParty(sender, args);
        if (args.length == 1 && args[0].equalsIgnoreCase("info")) {
            registry.active().ifPresentOrElse(active -> sendInfo(sender, active.spec()),
                    () -> sender.sendMessage(ChatColor.YELLOW + "No dungeon has been generated yet."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "A player must anchor the dungeon generation.");
            return true;
        }
        boolean gateAcquired = launchGate.tryAcquire();
        if (!gateAcquired || !busy.compareAndSet(false, true)) {
            if (gateAcquired) launchGate.release();
            sender.sendMessage(ChatColor.YELLOW + "A dungeon is already generating.");
            return true;
        }
        final DungeonCommandParser.Request request;
        final CompletableFuture<DungeonSpec> future;
        try {
            request = DungeonCommandParser.parse(args, plugin.settings());
            if (request.kind() == DungeonCommandParser.Kind.LOAD) {
                LoadedSpec loaded = compiledSpecs.load(request.name());
                future = generation.generate(loaded);
            } else {
                future = generation.generate(request.toConfig(plugin.settings()));
            }
        } catch (RuntimeException exception) {
            busy.set(false);
            launchGate.release();
            sender.sendMessage(ChatColor.RED + exception.getMessage());
            return true;
        }
        Location origin = player.getLocation().getBlock().getLocation();
        sender.sendMessage(ChatColor.GRAY + "Generating dungeon off-thread...");
        DungeonPasteJob job = new DungeonPasteJob(plugin, generation,
                infrastructure, structures, decorations, content, registry);
        if (!activeJob.compareAndSet(null, job)) {
            busy.set(false);
            launchGate.release();
            sender.sendMessage(ChatColor.YELLOW + "A dungeon is already pasting.");
            future.cancel(true);
            return true;
        }
        job.start(origin, future).whenComplete((ignored, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            activeJob.set(null);
            if (error != null) sender.sendMessage(ChatColor.RED + "Generation failed: " + rootMessage(error));
            else if (job.isCancelled()) sender.sendMessage(ChatColor.YELLOW + "Dungeon pasting cancelled.");
            else sender.sendMessage(ChatColor.GREEN + "Dungeon generated: " + job.summary());
            busy.set(false);
            launchGate.release();
        }));
        return true;
    }

    private boolean handleParty(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "A player is required for party matchmaking.");
            return true;
        }
        try {
            DungeonCommandParser.Request request = DungeonCommandParser.parse(args, plugin.settings());
            if (!matchmaking.available()) {
                sender.sendMessage(ChatColor.RED + "Extras party service is unavailable.");
                return true;
            }
            switch (request.kind()) {
                case PARTY_QUEUE -> sender.sendMessage(ChatColor.GREEN + "Party queued: " + matchmaking.queue(player, request.name()));
                case PARTY_CANCEL -> sender.sendMessage(ChatColor.YELLOW + "Party queue: " + matchmaking.cancel(player));
                case PARTY_STATUS -> sender.sendMessage(ChatColor.AQUA + "Queued parties: " + matchmaking.queuedCount());
                default -> throw new IllegalStateException("not a party request");
            }
        } catch (RuntimeException exception) {
            sender.sendMessage(ChatColor.RED + exception.getMessage());
        }
        return true;
    }

    public void shutdown() {
        DungeonPasteJob job = activeJob.getAndSet(null);
        if (job != null) {
            job.cancel();
            launchGate.release();
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("generate", "load", "info", "party");
        if (args.length == 2 && args[0].equalsIgnoreCase("load")) {
            String prefix = args[1].toLowerCase(java.util.Locale.ROOT);
            return compiledSpecs.names().stream().filter(name -> name.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("party")) return List.of("queue", "cancel", "status");
        return new ArrayList<>();
    }

    private void sendInfo(CommandSender sender, DungeonSpec spec) {
        sender.sendMessage(ChatColor.AQUA + "Dungeon: " + spec.graph().nodes().size() + " tiles, "
                + spec.graph().edges().size() + " connections, " + spec.config().floors() + " floor(s), seed "
                + spec.config().seed());
        sender.sendMessage(ChatColor.AQUA + "Infrastructure: " + spec.blueprint().nonAirCount()
                + " non-air blocks; decorators: " + spec.decorations().entries().size() + ".");
    }

    private String rootMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }
}
