package dev.dungeonlab.dungeoneer.plugin;

import dev.dungeonlab.dungeoneer.core.decoration.DecorationEntry;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationPlan;
import dev.dungeonlab.dungeoneer.core.decoration.DecorationType;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Applies runtime entities, chest loot, key items, and interaction metadata. */
public final class DungeonContentApplier {

    private final DungeoneerPlugin plugin;
    private final DungeonContentListener listener;
    private final org.bukkit.NamespacedKey keyId;
    private final org.bukkit.NamespacedKey lootId;

    public DungeonContentApplier(DungeoneerPlugin plugin, DungeonContentListener listener) {
        this.plugin = plugin;
        this.listener = listener;
        this.keyId = new org.bukkit.NamespacedKey(plugin, "key_id");
        this.lootId = new org.bukkit.NamespacedKey(plugin, "loot_table");
    }

    public void apply(World world, Location origin, DecorationPlan plan) {
        for (DecorationEntry entry : plan.entries()) {
            Location location = origin.clone().add(entry.x(), entry.y(), entry.z());
            switch (entry.type()) {
                case SPAWNER -> configureSpawner(location.getBlock(), entry);
                case LOOT_CHEST -> configureChest(location.getBlock(), entry);
                case KEY_ITEM -> dropKey(location, entry);
                case LOCKED_DOOR -> listener.registerLockedDoor(location, entry.data().get("key_id"));
                case TRAP -> listener.registerTrap(location);
                case LIGHT -> {
                }
            }
        }
    }

    private void configureSpawner(Block block, DecorationEntry entry) {
        if (!(block.getState() instanceof CreatureSpawner spawner)) return;
        EntityType type = EntityType.fromName(entry.data().getOrDefault("entity", "zombie"));
        if (type == null) type = EntityType.ZOMBIE;
        spawner.setSpawnedType(type);
        spawner.setMinSpawnDelay(160);
        spawner.setMaxSpawnDelay(320);
        spawner.update(true, false);
    }

    private void configureChest(Block block, DecorationEntry entry) {
        if (!(block.getState() instanceof Chest chest)) return;
        String tier = entry.data().getOrDefault("loot_table", "dungeoneer/common");
        chest.getPersistentDataContainer().set(lootId, PersistentDataType.STRING, tier);
        for (LootTables.Stack stack : LootTables.items(tier)) {
            Material material = Material.matchMaterial(stack.item());
            if (material == null) continue;
            chest.getInventory().addItem(new ItemStack(material, Math.max(1, stack.count())));
        }
        chest.update(true, false);
    }

    private void dropKey(Location location, DecorationEntry entry) {
        ItemStack item = new ItemStack(Material.TRIPWIRE_HOOK);
        ItemMeta meta = item.getItemMeta();
        String id = entry.data().get("key_id");
        meta.setDisplayName("Dungeon Key: " + id);
        meta.getPersistentDataContainer().set(keyId, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        Item dropped = location.getWorld().dropItem(location.clone().add(0.5, 1.0, 0.5), item);
        dropped.setGlowing(true);
        dropped.setPickupDelay(10);
    }
}
