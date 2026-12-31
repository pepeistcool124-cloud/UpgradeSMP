package de.upgradesmp;

import io.papermc.paper.event.player.PlayerShieldDisableEvent;
import org.bukkit.*;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import java.util.*;

public class Abilities implements Listener {
    private record Link(UUID owner, LivingEntity other, long until) {}
    private record Pending(LivingEntity first, long until) {}

    private final UpgradeSMP plugin;
    private final NamespacedKey fullShot;
    private final Map<UUID, Integer> combo = new HashMap<>();
    private final Map<UUID, Long> lastHit = new HashMap<>(), breakUntil = new HashMap<>(),
            axeReady = new HashMap<>(), bowUntil = new HashMap<>(),
            shieldUntil = new HashMap<>(), shieldReady = new HashMap<>();
    private final Map<UUID, Deque<Long>> bowHits = new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, Link> links = new HashMap<>();
    private boolean transferring;

    public Abilities(UpgradeSMP plugin) {
        this.plugin = plugin;
        fullShot = new NamespacedKey(plugin, "fullshot");
    }

    private boolean has(Player p, Ability a) { return plugin.data.get(p.getUniqueId()).ability == a; }
    private static long now() { return System.currentTimeMillis(); }
    private static boolean active(Map<UUID, Long> m, Player p) { return m.getOrDefault(p.getUniqueId(), 0L) > now(); }
    private static void msg(Player p, String s) { p.sendActionBar(UpgradeSMP.mm(s)); }

    // ---------- Sword & Axe ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void melee(EntityDamageByEntityEvent e) {
        if (transferring) return;
        if (e.getEntity() instanceof Player hurt) combo.remove(hurt.getUniqueId()); // Treffer kassiert = Combo weg
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity target)
                || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        Material held = p.getInventory().getItemInMainHand().getType();
        UUID id = p.getUniqueId();

        if (has(p, Ability.SWORD) && Tag.ITEMS_SWORDS.isTagged(held)) {
            if (active(breakUntil, p)) {
                if (target instanceof Player v && v.isBlocking()) {
                    v.clearActiveItem();
                    v.setCooldown(Material.SHIELD, 100);
                    v.getWorld().playSound(v, Sound.ITEM_SHIELD_BREAK, 1, 1);
                }
                return;
            }
            if (target instanceof Player v && v.isBlocking()) return;
            if (now() - lastHit.getOrDefault(id, 0L) > 3000) combo.remove(id);
            lastHit.put(id, now());
            int c = combo.merge(id, 1, Integer::sum);
            if (c >= 5) {
                combo.remove(id);
                breakUntil.put(id, now() + 5000);
                msg(p, "<gold><bold>SCHILDBRECHER aktiv (5s)");
            } else msg(p, "<yellow>Combo " + c + "/5");
        }

        if (has(p, Ability.AXE) && Tag.ITEMS_AXES.isTagged(held) && !active(axeReady, p)) {
            Pending first = pending.get(id);
            if (first == null || first.until < now() || !first.first.isValid()) {
                pending.put(id, new Pending(target, now() + 10000));
                msg(p, "<yellow>Erstes Ziel markiert, triff ein zweites");
            } else if (!first.first.equals(target)) {
                long until = now() + 5000;
                links.put(first.first.getUniqueId(), new Link(id, target, until));
                links.put(target.getUniqueId(), new Link(id, first.first, until));
                pending.remove(id);
                axeReady.put(id, now() + 30000);
                msg(p, "<gold><bold>Lebensleisten verlinkt (5s)");
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void linked(EntityDamageEvent e) {
        if (transferring) return;
        Link link = links.get(e.getEntity().getUniqueId());
        if (link == null || link.until < now() || !link.other.isValid() || link.other.isDead()) return;
        double amount = e.getFinalDamage();
        if (amount <= 0) return;
        Player owner = Bukkit.getPlayer(link.owner);
        DamageSource.Builder source = DamageSource.builder(DamageType.MAGIC);
        if (owner != null) source.withCausingEntity(owner).withDirectEntity(owner);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (link.other.isDead()) return;
            transferring = true;
            try {
                link.other.setNoDamageTicks(0);
                link.other.damage(amount, source.build());
            } finally { transferring = false; }
        });
    }

    // ---------- Bow ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void shoot(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p) || !has(p, Ability.BOW)
                || e.getBow() == null || e.getBow().getType() != Material.BOW
                || !(e.getProjectile() instanceof AbstractArrow arrow)) return;
        if (!active(bowUntil, p)) {
            if (e.getForce() >= 1f) arrow.getPersistentDataContainer().set(fullShot, PersistentDataType.BYTE, (byte) 1);
            return;
        }
        // Power 10 = 2.0 Basis + 5.5 Bonus; vorhandenes Power auf dem Bogen wird abgezogen
        int power = e.getBow().getEnchantmentLevel(Enchantment.POWER);
        double damage = 7.5 - (power > 0 ? 0.5 * power + 0.5 : 0);
        arrow.setDamage(damage);
        arrow.setPierceLevel(4);
        boolean multi = e.getBow().containsEnchantment(Enchantment.MULTISHOT);
        if (multi) return;
        for (double angle : new double[]{-10, 10}) {
            Vector v = arrow.getVelocity().clone().rotateAroundY(Math.toRadians(angle));
            Arrow extra = p.launchProjectile(Arrow.class, v);
            extra.setDamage(damage);
            extra.setPierceLevel(4);
            extra.setCritical(arrow.isCritical());
            extra.setFireTicks(arrow.getFireTicks());
            extra.setWeapon(e.getBow());
            extra.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void arrowHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof AbstractArrow arrow) || !(arrow.getShooter() instanceof Player p)
                || !(e.getEntity() instanceof LivingEntity) || e.getEntity().equals(p)
                || !arrow.getPersistentDataContainer().has(fullShot)
                || !has(p, Ability.BOW) || active(bowUntil, p) || e.getFinalDamage() <= 0) return;
        Deque<Long> hits = bowHits.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        hits.add(now());
        hits.removeIf(t -> now() - t > 7000);
        if (hits.size() >= 3) {
            hits.clear();
            bowUntil.put(p.getUniqueId(), now() + 15000);
            msg(p, "<gold><bold>BOGEN ENTFESSELT (15s)");
            p.playSound(p, Sound.BLOCK_BEACON_POWER_SELECT, 1, 1.5f);
        } else msg(p, "<yellow>Volltreffer " + hits.size() + "/3");
    }

    // ---------- Shield ----------
    @EventHandler
    public void swap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() || !has(p, Ability.SHIELD)) return;
        e.setCancelled(true);
        if (active(shieldReady, p)) {
            msg(p, "<red>Cooldown: " + ((shieldReady.get(p.getUniqueId()) - now()) / 1000 + 1) + "s");
            return;
        }
        shieldUntil.put(p.getUniqueId(), now() + 3000);
        shieldReady.put(p.getUniqueId(), now() + 15000);
        p.setCooldown(Material.SHIELD, 0);
        p.playSound(p, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1, 1);
        msg(p, "<aqua><bold>UNZERBRECHLICHES SCHILD (3s)");
    }

    @EventHandler
    public void disable(PlayerShieldDisableEvent e) {
        if (active(shieldUntil, e.getPlayer())) e.setCancelled(true);
    }

    // ---------- Shield & Armor: Haltbarkeit ----------
    @EventHandler(ignoreCancelled = true)
    public void wear(PlayerItemDamageEvent e) {
        Player p = e.getPlayer();
        String type = e.getItem().getType().name();
        if (type.equals("SHIELD") && active(shieldUntil, p)) { e.setCancelled(true); return; }
        if (!has(p, Ability.ARMOR) || !(type.endsWith("_HELMET") || type.endsWith("_CHESTPLATE")
                || type.endsWith("_LEGGINGS") || type.endsWith("_BOOTS"))) return;
        int damage = 0;
        for (int i = 0; i < e.getDamage(); i++) if (Math.random() >= 0.15) damage++;
        e.setDamage(damage);
    }

    // ---------- Kristall ----------
    @EventHandler
    public void use(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (!plugin.isReroll(item)) return;
        e.setCancelled(true);
        Menu.reroll(plugin, e.getPlayer(), e.getHand());
    }

    @EventHandler
    public void noVanillaCraft(PrepareItemCraftEvent e) {
        for (ItemStack i : e.getInventory().getMatrix())
            if (plugin.isReroll(i)) { e.getInventory().setResult(null); return; }
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        combo.remove(id); pending.remove(id); bowHits.remove(id); links.remove(id);
    }
}
