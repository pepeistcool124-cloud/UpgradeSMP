package de.upgradesmp;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import java.util.*;

public class Commands implements TabExecutor {
    private static final List<String> SUBS = List.of("admin", "enchant", "limit", "ban", "unban",
            "list", "setlevel", "ability", "item", "reload");
    private final UpgradeSMP pl;

    public Commands(UpgradeSMP pl) { this.pl = pl; }

    private static void say(CommandSender s, String text) { s.sendMessage(UpgradeSMP.mm(text)); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equals("lvl")) {
            if (s instanceof Player p) Menu.skills(pl, p);
            return true;
        }
        if (cmd.getName().equals("ability")) {
            if (s instanceof Player p) {
                Ability ab = pl.data.get(p.getUniqueId()).ability;
                if (ab != null) say(s, "<gold>" + ab.title + ": <gray>" + ab.info);
            }
            return true;
        }
        if (a.length == 0) { say(s, "<yellow>/usmp " + String.join(" | ", SUBS)); return true; }
        try {
            switch (a[0].toLowerCase()) {
                case "admin" -> { if (s instanceof Player p) Menu.admin(pl, p); }
                case "enchant" -> {
                    Enchantment e = Limits.enchants().get(NamespacedKey.minecraft(a[1].toLowerCase()));
                    int max = a[2].equalsIgnoreCase("off") ? -1 : Math.max(0, Integer.parseInt(a[2]));
                    pl.limits.setEnchant(Objects.requireNonNull(e), max);
                    say(s, "<green>Gespeichert.");
                }
                case "limit" -> {
                    int max = a[2].equalsIgnoreCase("off") ? -1 : Math.max(0, Integer.parseInt(a[2]));
                    pl.limits.setItem(Objects.requireNonNull(Material.matchMaterial(a[1])), max);
                    say(s, "<green>Gespeichert.");
                }
                case "ban", "unban" -> {
                    pl.limits.setBan(Objects.requireNonNull(Material.matchMaterial(a[1])), a[0].equalsIgnoreCase("ban"));
                    say(s, "<green>Gespeichert.");
                }
                case "list" -> {
                    for (String key : List.of("enchant-limits", "item-limits")) {
                        var sec = pl.getConfig().getConfigurationSection(key);
                        say(s, "<gold>" + key + ": <white>" + (sec == null ? "{}" : sec.getValues(false)));
                    }
                    say(s, "<gold>banned-items: <white>" + pl.getConfig().getStringList("banned-items"));
                }
                case "setlevel" -> {
                    Player t = Objects.requireNonNull(Bukkit.getPlayerExact(a[1]));
                    Data.Profile d = pl.data.get(t.getUniqueId());
                    int n = Math.max(0, Integer.parseInt(a[3]));
                    if (a[2].equalsIgnoreCase("free")) d.free = Math.min(15, n);
                    else d.stats.put(Objects.requireNonNull(Stat.parse(a[2])), Math.min(5, n));
                    pl.skills.apply(t);
                    pl.data.save();
                    say(s, "<green>Level gesetzt.");
                }
                case "ability" -> {
                    Player t = Objects.requireNonNull(Bukkit.getPlayerExact(a[1]));
                    pl.data.get(t.getUniqueId()).ability = Objects.requireNonNull(Ability.parse(a[2]));
                    pl.data.save();
                    say(s, "<green>Fähigkeit gesetzt.");
                }
                case "item" -> {
                    Player t = Objects.requireNonNull(Bukkit.getPlayerExact(a[1]));
                    int n = a.length > 2 ? Math.max(1, Math.min(64, Integer.parseInt(a[2]))) : 1;
                    t.getInventory().addItem(pl.rerollItem(n)).values()
                            .forEach(i -> t.getWorld().dropItem(t.getLocation(), i));
                }
                case "reload" -> { pl.reloadConfig(); pl.registerRecipe(); say(s, "<green>Neu geladen."); }
                default -> say(s, "<red>Unbekannter Befehl.");
            }
        } catch (RuntimeException ex) {
            say(s, "<red>Falsche oder fehlende Angaben.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (!cmd.getName().equals("usmp")) return List.of();
        List<String> options = new ArrayList<>();
        String sub = a[0].toLowerCase();
        if (a.length == 1) options.addAll(SUBS);
        else if (a.length == 2) switch (sub) {
            case "enchant" -> Limits.enchants().forEach(e -> options.add(e.getKey().getKey()));
            case "limit", "ban", "unban" -> {
                for (Material m : Material.values()) if (!m.isLegacy() && m.isItem()) options.add(m.name().toLowerCase());
            }
            case "setlevel", "ability", "item" -> Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
            default -> {}
        }
        else if (a.length == 3 && sub.equals("setlevel")) options.addAll(List.of("speed", "strength", "regen", "free"));
        else if (a.length == 3 && sub.equals("ability")) for (Ability x : Ability.values()) options.add(x.key());
        String typed = a[a.length - 1].toLowerCase();
        return options.stream().filter(o -> o.toLowerCase().startsWith(typed)).toList();
    }
}
