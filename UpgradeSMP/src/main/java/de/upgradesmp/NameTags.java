package de.upgradesmp;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import java.util.*;

/** TextDisplay als Passagier ueber dem Nametag. */
public class NameTags implements Listener {
    private final UpgradeSMP plugin;
    private final Map<UUID, TextDisplay> tags = new HashMap<>();

    public NameTags(UpgradeSMP plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::update), 10, 10);
    }

    private void update(Player p) {
        if (p.isDead() || p.isSneaking() || p.getGameMode() == GameMode.SPECTATOR
                || p.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
            remove(p);
            return;
        }
        TextDisplay t = tags.get(p.getUniqueId());
        if (t == null || !t.isValid() || !p.getPassengers().contains(t)) {
            remove(p);
            t = p.getWorld().spawn(p.getLocation(), TextDisplay.class, d -> {
                d.setPersistent(false);
                d.setBillboard(Display.Billboard.CENTER);
                d.setTransformation(new Transformation(new Vector3f(0, 0.3f, 0), new AxisAngle4f(),
                        new Vector3f(1, 1, 1), new AxisAngle4f()));
            });
            p.addPassenger(t);
            p.hideEntity(plugin, t);
            tags.put(p.getUniqueId(), t);
        }
        Data.Profile d = plugin.data.get(p.getUniqueId());
        StringBuilder text = new StringBuilder();
        for (Stat s : Stat.values())
            text.append(s.color).append(s.symbol).append(' ').append(d.get(s)).append("  ");
        t.text(UpgradeSMP.mm(text.toString().trim()));
    }

    private void remove(Player p) {
        TextDisplay t = tags.remove(p.getUniqueId());
        if (t != null) t.remove();
    }

    public void removeAll() {
        tags.values().forEach(Entity::remove);
        tags.clear();
    }

    // Passagiere blockieren Teleports, deshalb vorher entfernen
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) { remove(e.getPlayer()); }

    @EventHandler
    public void portal(PlayerPortalEvent e) { remove(e.getPlayer()); }

    @EventHandler
    public void quit(PlayerQuitEvent e) { remove(e.getPlayer()); }
}
