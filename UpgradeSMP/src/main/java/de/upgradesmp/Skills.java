package de.upgradesmp;

import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlotGroup;
import java.util.*;

public class Skills implements Listener {
    // Stufe 1..5: Effekt I -> III in Zwischenschritten
    private static final double[] SPEED = {0.20, 0.30, 0.40, 0.50, 0.60};   // Anteil
    private static final double[] STRENGTH = {3, 4.5, 6, 7.5, 9};           // Schaden
    private static final int[] REGEN = {50, 37, 25, 18, 12};                // Ticks pro halbem Herz

    private final UpgradeSMP plugin;
    private final Map<UUID, Integer> regenTicks = new HashMap<>();
    private final Map<String, Long> victims = new HashMap<>();

    public Skills(UpgradeSMP plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::regen, 1, 1);
    }

    private void regen() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            int lvl = plugin.data.get(p.getUniqueId()).get(Stat.REGEN);
            if (lvl == 0 || p.isDead()) continue;
            int t = regenTicks.merge(p.getUniqueId(), 1, Integer::sum);
            if (t < REGEN[lvl - 1]) continue;
            regenTicks.put(p.getUniqueId(), 0);
            double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            if (p.getHealth() < max) p.setHealth(Math.min(max, p.getHealth() + 1));
        }
    }

    public void apply(Player p) {
        Data.Profile d = plugin.data.get(p.getUniqueId());
        modifier(p, Attribute.MOVEMENT_SPEED, "speed", d.get(Stat.SPEED), SPEED,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        modifier(p, Attribute.ATTACK_DAMAGE, "strength", d.get(Stat.STRENGTH), STRENGTH,
                AttributeModifier.Operation.ADD_NUMBER);
    }

    private void modifier(Player p, Attribute attr, String name, int lvl, double[] values,
                          AttributeModifier.Operation op) {
        AttributeInstance inst = p.getAttribute(attr);
        NamespacedKey key = new NamespacedKey(plugin, name);
        for (AttributeModifier m : new ArrayList<>(inst.getModifiers()))
            if (m.getKey().equals(key)) inst.removeModifier(m);
        if (lvl > 0) inst.addTransientModifier(
                new AttributeModifier(key, values[lvl - 1], op, EquipmentSlotGroup.ANY));
    }

    @EventHandler
    public void join(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        apply(p);
        p.discoverRecipe(plugin.rerollKey);
        String url = plugin.getConfig().getString("resource-pack.url", "");
        String sha = plugin.getConfig().getString("resource-pack.sha1", "");
        if (!url.isEmpty()) {
            if (sha.length() == 40) p.setResourcePack(url, HexFormat.of().parseHex(sha));
            else p.setResourcePack(url);
        }
        Data.Profile d = plugin.data.get(p.getUniqueId());
        if (d.ability == null) draw(p);
    }

    /** Ausgelost wird sofort (sicher bei Logout), die Animation ist nur Show. */
    public void draw(Player p) {
        Ability[] all = Ability.values();
        Ability result = all[new Random().nextInt(all.length)];
        plugin.data.get(p.getUniqueId()).ability = result;
        plugin.data.save();
        for (int i = 0; i <= 20; i++) {
            int step = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                Ability a = step == 20 ? result : all[step % all.length];
                p.showTitle(net.kyori.adventure.title.Title.title(
                        UpgradeSMP.mm((step == 20 ? "<gold><bold>" : "<gray>") + a.title),
                        UpgradeSMP.mm("<yellow>Deine Fähigkeit" + (step == 20 ? " steht fest!" : "..."))));
                p.playSound(p, step == 20 ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.UI_BUTTON_CLICK, 0.6f, 1.2f);
                if (step == 20) p.sendMessage(UpgradeSMP.mm("<gold>" + a.title + ": <gray>" + a.info));
            }, 20 + i * 4L);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent e) {
        regenTicks.remove(e.getPlayer().getUniqueId());
        plugin.data.save();
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent e) {
        Bukkit.getScheduler().runTask(plugin, () -> apply(e.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void death(PlayerDeathEvent e) {
        Player dead = e.getEntity();
        boolean lost = plugin.data.get(dead.getUniqueId()).lose();
        if (lost) dead.sendMessage(UpgradeSMP.mm("<red>Du hast 1 Level verloren."));
        apply(dead);

        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead)) return;
        String pair = killer.getUniqueId() + ":" + dead.getUniqueId();
        long cooldown = plugin.getConfig().getLong("same-victim-cooldown") * 1000;
        if (System.currentTimeMillis() - victims.getOrDefault(pair, 0L) < cooldown) return;
        victims.put(pair, System.currentTimeMillis());
        Data.Profile d = plugin.data.get(killer.getUniqueId());
        if (d.total() >= 15) return;
        d.free++;
        plugin.data.save();
        killer.sendMessage(UpgradeSMP.mm("<green>+1 Levelpunkt! <gray>Verteile ihn mit <yellow>/lvl"));
        killer.playSound(killer, Sound.ENTITY_PLAYER_LEVELUP, 1, 1);
    }
}
