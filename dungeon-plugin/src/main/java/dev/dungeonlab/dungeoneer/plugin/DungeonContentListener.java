package dev.dungeonlab.dungeoneer.plugin;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Openable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Handles key-gated doors and deterministic pressure-plate traps. */
public final class DungeonContentListener implements Listener {

    private final DungeoneerPlugin plugin;
    private final NamespacedKey keyId;
    private final Map<String, String> lockedDoors = new HashMap<>();
    private final Set<String> traps = new HashSet<>();
    private final Map<UUID, Long> trapCooldown = new HashMap<>();

    public DungeonContentListener(DungeoneerPlugin plugin) {
        this.plugin = plugin;
        this.keyId = new NamespacedKey(plugin, "key_id");
    }

    public void registerLockedDoor(Location location, String requiredKey) {
        lockedDoors.put(key(location), requiredKey);
    }

    public void registerTrap(Location location) {
        traps.add(key(location));
    }

    @EventHandler
    public void onDoorInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        String required = lockedDoors.get(key(event.getClickedBlock().getLocation()));
        if (required == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!hasKey(player, required)) {
            player.sendMessage("This door requires " + required + ".");
            return;
        }
        if (event.getClickedBlock().getBlockData() instanceof Openable openable) {
            openable.setOpen(true);
            event.getClickedBlock().setBlockData(openable, false);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (event.getClickedBlock().getBlockData() instanceof Openable closeable) {
                    closeable.setOpen(false);
                    event.getClickedBlock().setBlockData(closeable, false);
                }
            }, 40L);
        }
    }

    @EventHandler
    public void onTrapStep(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        Location blockLocation = event.getTo().getBlock().getLocation();
        String trap = key(blockLocation);
        if (!traps.contains(trap)) return;
        long now = System.currentTimeMillis();
        if (now - trapCooldown.getOrDefault(event.getPlayer().getUniqueId(), 0L) < 1000L) return;
        trapCooldown.put(event.getPlayer().getUniqueId(), now);
        event.getPlayer().damage(4.0);
    }

    private boolean hasKey(Player player, String required) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || !item.hasItemMeta()) continue;
            ItemMeta meta = item.getItemMeta();
            if (required.equals(meta.getPersistentDataContainer().get(keyId, PersistentDataType.STRING))) return true;
        }
        return false;
    }

    private String key(Location location) {
        return location.getWorld().getUID() + ":" + location.getBlockX() + ":"
                + location.getBlockY() + ":" + location.getBlockZ();
    }
}
