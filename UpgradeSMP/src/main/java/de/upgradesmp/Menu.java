package de.upgradesmp;

import org.bukkit.*;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import java.util.*;
import java.util.function.Consumer;

public class Menu implements InventoryHolder {
    private final Inventory inv;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();
    /** Klick im eigenen Inventar bzw. Klick auf Rezeptfelder */
    private Consumer<ItemStack> ownClick = i -> {};

    private Menu(String title, int rows) {
        inv = Bukkit.createInventory(this, rows * 9, UpgradeSMP.mm(title));
    }

    @Override
    public Inventory getInventory() { return inv; }

    private void set(int slot, ItemStack item, Consumer<ClickType> action) {
        inv.setItem(slot, item);
        if (action != null) actions.put(slot, action); else actions.remove(slot);
    }

    private void frame(UpgradeSMP pl) {
        actions.clear();
        ItemStack dark = pl.icon(Material.BLACK_STAINED_GLASS_PANE, null, " ");
        ItemStack edge = pl.icon(Material.PURPLE_STAINED_GLASS_PANE, null, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            boolean border = i < 9 || i >= inv.getSize() - 9 || i % 9 == 0 || i % 9 == 8;
            inv.setItem(i, border ? edge : dark);
        }
    }

    public static class Listen implements Listener {
        @EventHandler
        public void click(InventoryClickEvent e) {
            if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
            e.setCancelled(true);
            if (e.getClick() == ClickType.DOUBLE_CLICK) return;
            if (e.getRawSlot() >= 0 && e.getRawSlot() < m.inv.getSize()) {
                Consumer<ClickType> a = m.actions.get(e.getRawSlot());
                if (a != null) a.accept(e.getClick());
            } else if (e.getCurrentItem() != null) m.ownClick.accept(e.getCurrentItem());
        }

        @EventHandler
        public void drag(InventoryDragEvent e) {
            if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
        }
    }

    private static void open(UpgradeSMP pl, Player p, Menu m) {
        Bukkit.getScheduler().runTask(pl, () -> { p.openInventory(m.inv); });
    }

    private static void click(Player p) { p.playSound(p, Sound.UI_BUTTON_CLICK, 0.5f, 1.3f); }

    // ---------- Skills ----------
    public static void skills(UpgradeSMP pl, Player p) {
        Menu m = new Menu("<dark_purple><bold>✦ Upgrade Skills ✦", 6);
        drawSkills(pl, p, m);
        open(pl, p, m);
    }

    private static void drawSkills(UpgradeSMP pl, Player p, Menu m) {
        Data.Profile d = pl.data.get(p.getUniqueId());
        m.frame(pl);
        m.set(4, pl.icon(Material.EXPERIENCE_BOTTLE, null, "<gold><bold>Freie Punkte: " + d.free,
                "<gray>Gesamtlevel: <white>" + d.total() + "/15", "<gray>Kill = +1, Tod = -1"), null);
        int row = 1;
        for (Stat s : Stat.values()) {
            Consumer<ClickType> action = c -> {
                boolean ok = c.isRightClick() ? d.down(s) : d.up(s);
                if (!ok) { p.playSound(p, Sound.ENTITY_VILLAGER_NO, 0.6f, 1); return; }
                click(p);
                pl.skills.apply(p);
                pl.data.save();
                drawSkills(pl, p, m);
            };
            int base = row * 9 + (row - 1) * 0;
            m.set(base + 1, pl.icon(Material.NETHER_STAR, s.key, s.color + "<bold>" + s.title,
                    "<gray>Stufe <white>" + d.get(s) + "/5", "", "<green>Linksklick: +1", "<red>Rechtsklick: -1"), action);
            for (int lvl = 1; lvl <= 5; lvl++) {
                boolean on = d.get(s) >= lvl;
                String effect = lvl == 1 ? "Effekt I" : lvl == 3 ? "Effekt II" : lvl == 5 ? "Effekt III"
                        : "Zwischenstufe " + (lvl == 2 ? "I-II" : "II-III");
                m.set(base + 1 + lvl, pl.icon(on ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE,
                        null, (on ? "<green>" : "<dark_gray>") + s.title + " " + lvl, "<gray>" + effect), action);
            }
            row++;
        }
        Ability a = d.ability;
        if (a != null) m.set(40, pl.icon(Material.NETHER_STAR, a.key(), "<gold><bold>Fähigkeit: " + a.title,
                "<gray>" + a.info), null);
    }

    // ---------- Faehigkeit aendern ----------
    public static void reroll(UpgradeSMP pl, Player p, EquipmentSlot hand) {
        Menu m = new Menu("<gradient:#b14bff:#32e0ff><bold>Fähigkeit ändern", 3);
        m.frame(pl);
        Data.Profile d = pl.data.get(p.getUniqueId());
        Consumer<Ability> choose = choice -> {
            ItemStack held = p.getInventory().getItem(hand);
            if (!pl.isReroll(held)) { p.closeInventory(); return; }
            held.setAmount(held.getAmount() - 1);
            Bukkit.getScheduler().runTask(pl, () -> p.closeInventory());
            if (choice == null) {
                List<Ability> others = new ArrayList<>(List.of(Ability.values()));
                others.remove(d.ability);
                d.ability = others.get(new Random().nextInt(others.size()));
            } else d.ability = choice;
            pl.data.save();
            p.sendMessage(UpgradeSMP.mm("<gold>Neue Fähigkeit: <bold>" + d.ability.title));
            p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1);
        };
        if (pl.getConfig().getString("reroll-mode", "auswahl").equalsIgnoreCase("zufall")) {
            m.set(13, pl.icon(Material.NETHER_STAR, "reroll_crystal", "<light_purple><bold>Neu auslosen",
                    "<gray>Verbraucht 1 Kristall"), c -> choose.accept(null));
        } else {
            int slot = 11;
            for (Ability a : Ability.values()) {
                boolean current = d.ability == a;
                m.set(slot++, pl.icon(Material.NETHER_STAR, a.key(), "<gold><bold>" + a.title, "<gray>" + a.info, "",
                        current ? "<green>✔ Aktiv" : "<yellow>Klicken zum Wählen"),
                        current ? null : c -> choose.accept(a));
            }
        }
        open(pl, p, m);
    }

    // ---------- Admin ----------
    public static void admin(UpgradeSMP pl, Player p) {
        Menu m = new Menu("<dark_red><bold>UpgradeSMP Admin", 3);
        m.frame(pl);
        m.set(10, pl.icon(Material.ENCHANTED_BOOK, null, "<aqua><bold>Enchantment-Limiter"), c -> enchantMenu(pl, p, 0));
        m.set(12, pl.icon(Material.HOPPER, null, "<yellow><bold>Item-Limiter"), c -> itemMenu(pl, p, false));
        m.set(14, pl.icon(Material.BARRIER, null, "<red><bold>Item-Banner"), c -> itemMenu(pl, p, true));
        m.set(16, pl.icon(Material.CRAFTING_TABLE, null, "<light_purple><bold>Kristall-Rezept"), c -> recipeMenu(pl, p));
        open(pl, p, m);
    }

    private static void enchantMenu(UpgradeSMP pl, Player p, int page) {
        Menu m = new Menu("<aqua><bold>Enchantment-Limiter", 6);
        drawEnchants(pl, p, m, page);
        open(pl, p, m);
    }

    private static void drawEnchants(UpgradeSMP pl, Player p, Menu m, int page) {
        m.frame(pl);
        List<Enchantment> all = new ArrayList<>(Limits.enchants().stream().toList());
        all.sort(Comparator.comparing(e -> e.getKey().getKey()));
        for (int i = 0; i < 28 && page * 28 + i < all.size(); i++) {
            Enchantment e = all.get(page * 28 + i);
            int max = pl.limits.enchantMax(e);
            m.set(10 + i / 7 * 9 + i % 7, pl.icon(Material.ENCHANTED_BOOK, null, "<aqua>" + e.getKey().getKey(),
                    "<gray>Maximum: <white>" + (max < 0 ? "unbegrenzt" : max == 0 ? "verboten" : max), "",
                    "<green>Links: +1", "<red>Rechts: -1", "<yellow>Shift: unbegrenzt"), c -> {
                int now = pl.limits.enchantMax(e);
                int next = c.isShiftClick() ? -1
                        : c.isRightClick() ? (now < 0 ? e.getMaxLevel() - 1 : Math.max(0, now - 1))
                        : (now < 0 ? e.getMaxLevel() : Math.min(255, now + 1));
                pl.limits.setEnchant(e, next);
                click(p);
                drawEnchants(pl, p, m, page);
            });
        }
        if (page > 0) m.set(45, pl.icon(Material.ARROW, null, "<yellow>Zurück"), c -> drawEnchants(pl, p, m, page - 1));
        if ((page + 1) * 28 < all.size())
            m.set(53, pl.icon(Material.ARROW, null, "<yellow>Weiter"), c -> drawEnchants(pl, p, m, page + 1));
        m.set(49, pl.icon(Material.OAK_DOOR, null, "<red>Hauptmenü"), c -> admin(pl, p));
    }

    private static void itemMenu(UpgradeSMP pl, Player p, boolean ban) {
        Menu m = new Menu(ban ? "<red><bold>Item-Banner" : "<yellow><bold>Item-Limiter", 6);
        drawItems(pl, p, m, ban, 0);
        open(pl, p, m);
    }

    private static void drawItems(UpgradeSMP pl, Player p, Menu m, boolean ban, int page) {
        m.frame(pl);
        List<String> names = new ArrayList<>();
        if (ban) names.addAll(pl.getConfig().getStringList("banned-items"));
        else {
            var section = pl.getConfig().getConfigurationSection("item-limits");
            if (section != null) names.addAll(section.getKeys(false));
        }
        for (int i = 0; i < 28 && page * 28 + i < names.size(); i++) {
            Material mat = Material.matchMaterial(names.get(page * 28 + i));
            if (mat == null || !mat.isItem()) continue;
            int max = pl.getConfig().getInt("item-limits." + mat.name());
            String[] lore = ban ? new String[]{"<red>Verboten", "<yellow>Klick: entbannen"}
                    : new String[]{"<gray>Maximum: <white>" + max, "<green>Links: +1 (Shift +16)",
                    "<red>Rechts: -1", "<yellow>Shift-Rechts: entfernen"};
            m.set(10 + i / 7 * 9 + i % 7, pl.icon(mat, null, "<white>" + mat.name(), lore), c -> {
                if (ban) pl.limits.setBan(mat, false);
                else if (c == ClickType.SHIFT_RIGHT) pl.limits.setItem(mat, -1);
                else pl.limits.setItem(mat, Math.max(0, max + (c.isRightClick() ? -1 : c.isShiftClick() ? 16 : 1)));
                click(p);
                drawItems(pl, p, m, ban, page);
            });
        }
        m.set(4, pl.icon(Material.BOOK, null, "<gold>So geht's",
                "<gray>Klicke ein Item in deinem Inventar an,", "<gray>um es hinzuzufügen."), null);
        if (page > 0) m.set(45, pl.icon(Material.ARROW, null, "<yellow>Zurück"), c -> drawItems(pl, p, m, ban, page - 1));
        if ((page + 1) * 28 < names.size())
            m.set(53, pl.icon(Material.ARROW, null, "<yellow>Weiter"), c -> drawItems(pl, p, m, ban, page + 1));
        m.set(49, pl.icon(Material.OAK_DOOR, null, "<red>Hauptmenü"), c -> admin(pl, p));
        m.ownClick = item -> {
            if (ban) pl.limits.setBan(item.getType(), true);
            else if (!pl.getConfig().contains("item-limits." + item.getType().name()))
                pl.limits.setItem(item.getType(), 1);
            click(p);
            drawItems(pl, p, m, ban, page);
        };
    }

    private static void recipeMenu(UpgradeSMP pl, Player p) {
        Menu m = new Menu("<light_purple><bold>Kristall-Rezept", 5);
        m.frame(pl);
        List<String> saved = pl.getConfig().getStringList("recipe");
        Material[] grid = new Material[9];
        for (int i = 0; i < 9 && i < saved.size(); i++) grid[i] = Material.matchMaterial(saved.get(i));
        Material[] selected = {null};
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            for (int i = 0; i < 9; i++) {
                int index = i, slot = 10 + i / 3 * 9 + i % 3;
                ItemStack shown = grid[i] == null || grid[i].isAir() ? null : new ItemStack(grid[i]);
                m.set(slot, shown, c -> {
                    grid[index] = c.isRightClick() ? null : selected[0];
                    draw[0].run();
                });
            }
            m.set(4, pl.icon(selected[0] == null ? Material.BOOK : selected[0], null, "<gold>So geht's",
                    "<gray>1. Item in deinem Inventar anklicken", "<gray>2. Feld links anklicken",
                    "<gray>Rechtsklick leert ein Feld"), null);
        };
        draw[0].run();
        m.set(23, pl.rerollItem(1), null);
        m.set(25, pl.icon(Material.LIME_CONCRETE, null, "<green><bold>Speichern"), c -> {
            pl.getConfig().set("recipe", Arrays.stream(grid).map(x -> x == null ? "" : x.name()).toList());
            pl.saveConfig();
            pl.registerRecipe();
            p.sendMessage(UpgradeSMP.mm("<green>Rezept gespeichert."));
            admin(pl, p);
        });
        m.set(40, pl.icon(Material.OAK_DOOR, null, "<red>Hauptmenü"), c -> admin(pl, p));
        m.ownClick = item -> { selected[0] = item.getType(); click(p); draw[0].run(); };
        open(pl, p, m);
    }
}
