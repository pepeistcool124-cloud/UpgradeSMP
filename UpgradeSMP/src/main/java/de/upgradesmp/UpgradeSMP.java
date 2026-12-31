package de.upgradesmp;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public class UpgradeSMP extends JavaPlugin {
    public Data data;
    public Limits limits;
    public Skills skills;
    public NameTags tags;
    public NamespacedKey rerollKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        data = new Data(getDataFolder());
        rerollKey = new NamespacedKey(this, "reroll");
        limits = new Limits(this);
        skills = new Skills(this);
        tags = new NameTags(this);
        Commands commands = new Commands(this);
        for (String name : List.of("lvl", "ability", "usmp")) {
            getCommand(name).setExecutor(commands);
            getCommand(name).setTabCompleter(commands);
        }
        for (var l : List.of(limits, skills, tags, new Abilities(this), new Menu.Listen()))
            getServer().getPluginManager().registerEvents(l, this);
        registerRecipe();
        Bukkit.getScheduler().runTaskTimer(this, data::save, 600, 600);
        Bukkit.getOnlinePlayers().forEach(skills::apply);
    }

    @Override
    public void onDisable() {
        if (tags != null) tags.removeAll();
        if (data != null) data.save();
    }

    public static Component mm(String s) {
        return MiniMessage.miniMessage().deserialize("<!italic>" + s);
    }

    public ItemStack icon(Material mat, String model, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta m = item.getItemMeta();
        m.displayName(mm(name));
        m.lore(Arrays.stream(lore).map(UpgradeSMP::mm).toList());
        if (model != null) m.setItemModel(new NamespacedKey(this, model));
        m.addItemFlags(ItemFlag.values());
        item.setItemMeta(m);
        return item;
    }

    public ItemStack rerollItem(int amount) {
        ItemStack item = icon(Material.PAPER, "reroll_crystal",
                "<gradient:#b14bff:#32e0ff><bold>Fähigkeiten-Kristall</bold></gradient>",
                "<gray>Rechtsklick, um deine Fähigkeit zu ändern.");
        ItemMeta m = item.getItemMeta();
        m.getPersistentDataContainer().set(rerollKey, PersistentDataType.BYTE, (byte) 1);
        m.setEnchantmentGlintOverride(true);
        item.setItemMeta(m);
        item.setAmount(amount);
        return item;
    }

    public boolean isReroll(ItemStack i) {
        return i != null && i.hasItemMeta() && i.getItemMeta().getPersistentDataContainer().has(rerollKey);
    }

    public void registerRecipe() {
        Bukkit.removeRecipe(rerollKey);
        List<String> r = getConfig().getStringList("recipe");
        if (r.size() != 9 || r.stream().allMatch(String::isEmpty)) return;
        ShapedRecipe recipe = new ShapedRecipe(rerollKey, rerollItem(1));
        Material[] mats = new Material[9];
        String[] rows = {"", "", ""};
        for (int i = 0; i < 9; i++) {
            Material m = Material.matchMaterial(r.get(i));
            if (m != null && !m.isAir()) mats[i] = m;
            rows[i / 3] += mats[i] == null ? ' ' : (char) ('a' + i);
        }
        if (Arrays.stream(mats).allMatch(Objects::isNull)) return;
        recipe.shape(rows);
        for (int i = 0; i < 9; i++)
            if (mats[i] != null) recipe.setIngredient((char) ('a' + i), mats[i]);
        Bukkit.addRecipe(recipe);
        Bukkit.getOnlinePlayers().forEach(p -> p.discoverRecipe(rerollKey));
    }
}
