package de.upgradesmp;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import java.util.*;

public class Limits implements Listener {
    private final UpgradeSMP plugin;

    public Limits(UpgradeSMP plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::sweep), 10, 10);
    }

    public static Registry<Enchantment> enchants() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
    }

    /** -1 = unbegrenzt */
    public int enchantMax(Enchantment e) {
        return plugin.getConfig().getInt("enchant-limits." + e.getKey().getKey(), -1);
    }

    public int itemMax(Material m) {
        if (plugin.getConfig().getStringList("banned-items").contains(m.name())) return 0;
        return plugin.getConfig().getInt("item-limits." + m.name(), -1);
    }

    public void setEnchant(Enchantment e, int max) {
        plugin.getConfig().set("enchant-limits." + e.getKey().getKey(), max < 0 ? null : max);
        plugin.saveConfig();
    }

    public void setItem(Material m, int max) {
        plugin.getConfig().set("item-limits." + m.name(), max < 0 ? null : max);
        plugin.saveConfig();
    }

    public void setBan(Material m, boolean banned) {
        Set<String> list = new LinkedHashSet<>(plugin.getConfig().getStringList("banned-items"));
        if (banned) list.add(m.name()); else list.remove(m.name());
        plugin.getConfig().set("banned-items", new ArrayList<>(list));
        plugin.saveConfig();
    }

    private static boolean bypass(Player p) {
        return p.getGameMode() == GameMode.CREATIVE || p.hasPermission("upgradesmp.bypass");
    }

    public boolean clean(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        boolean changed = false;
        for (var en : new HashMap<>(meta.getEnchants()).entrySet()) {
            int max = enchantMax(en.getKey());
            if (max < 0 || en.getValue() <= max) continue;
            meta.removeEnchant(en.getKey());
            if (max > 0) meta.addEnchant(en.getKey(), max, true);
            changed = true;
        }
        if (meta instanceof EnchantmentStorageMeta book) {
            for (var en : new HashMap<>(book.getStoredEnchants()).entrySet()) {
                int max = enchantMax(en.getKey());
                if (max < 0 || en.getValue() <= max) continue;
                book.removeStoredEnchant(en.getKey());
                if (max > 0) book.addStoredEnchant(en.getKey(), max, true);
                changed = true;
            }
        }
        if (changed) item.setItemMeta(meta);
        return changed;
    }

    private int count(Player p, Material m) {
        int n = 0;
        for (ItemStack i : p.getInventory().getContents()) if (i != null && i.getType() == m) n += i.getAmount();
        ItemStack c = p.getItemOnCursor();
        if (c.getType() == m) n += c.getAmount();
        return n;
    }

    private void sweep(Player p) {
        if (bypass(p) || p.isDead()) return;
        PlayerInventory inv = p.getInventory();
        ItemStack[] items = inv.getContents();
        Map<Material, Integer> seen = new HashMap<>();
        ItemStack cursor = p.getItemOnCursor();
        if (clean(cursor)) p.setItemOnCursor(cursor);
        if (!cursor.getType().isAir()) seen.put(cursor.getType(), cursor.getAmount());
        for (int slot = 0; slot < items.length; slot++) {
            ItemStack item = items[slot];
            if (item == null || item.getType().isAir()) continue;
            if (clean(item)) inv.setItem(slot, item);
            int max = itemMax(item.getType());
            if (max < 0) continue;
            int before = seen.getOrDefault(item.getType(), 0);
            int allowed = Math.max(0, Math.min(item.getAmount(), max - before));
            seen.put(item.getType(), before + allowed);
            if (allowed == item.getAmount()) continue;
            ItemStack excess = item.clone();
            excess.setAmount(item.getAmount() - allowed);
            item.setAmount(allowed);
            inv.setItem(slot, allowed == 0 ? null : item);
            p.getWorld().dropItemNaturally(p.getLocation(), excess).setPickupDelay(40);
            p.sendActionBar(UpgradeSMP.mm("<red>Limit erreicht: " + excess.getType().name()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void pickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p) || bypass(p)) return;
        ItemStack item = e.getItem().getItemStack();
        int max = itemMax(item.getType());
        if (max >= 0 && count(p, item.getType()) >= max) e.setCancelled(true);
    }

    @EventHandler
    public void enchant(EnchantItemEvent e) {
        Map<Enchantment, Integer> add = e.getEnchantsToAdd();
        for (var en : new HashMap<>(add).entrySet()) {
            int max = enchantMax(en.getKey());
            if (max < 0 || en.getValue() <= max) continue;
            if (max == 0) add.remove(en.getKey()); else add.put(en.getKey(), max);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void anvil(PrepareAnvilEvent e) {
        ItemStack result = e.getResult();
        if (result != null && clean(result)) e.setResult(result);
    }
}
