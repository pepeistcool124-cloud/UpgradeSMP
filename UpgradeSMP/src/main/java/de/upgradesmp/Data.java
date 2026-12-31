package de.upgradesmp;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class Data {
    public static class Profile {
        public int free;
        public final EnumMap<Stat, Integer> stats = new EnumMap<>(Stat.class);
        public Ability ability;
        public int get(Stat s) { return stats.getOrDefault(s, 0); }
        public int total() { int t = free; for (Stat s : Stat.values()) t += get(s); return t; }

        public boolean up(Stat s) {
            if (free < 1 || get(s) >= 5) return false;
            free--; stats.put(s, get(s) + 1); return true;
        }
        public boolean down(Stat s) {
            if (get(s) < 1) return false;
            free++; stats.put(s, get(s) - 1); return true;
        }
        /** Tod: erst freie Punkte, sonst aus der höchsten Kategorie. */
        public boolean lose() {
            if (free > 0) { free--; return true; }
            Stat best = null;
            for (Stat s : Stat.values()) if (get(s) > 0 && (best == null || get(s) > get(best))) best = s;
            if (best == null) return false;
            stats.put(best, get(best) - 1); return true;
        }
    }

    private final File file;
    private final YamlConfiguration yml;
    private final Map<UUID, Profile> cache = new HashMap<>();

    public Data(File folder) {
        file = new File(folder, "data.yml");
        yml = YamlConfiguration.loadConfiguration(file);
    }

    public Profile get(UUID id) {
        return cache.computeIfAbsent(id, k -> {
            Profile p = new Profile();
            p.free = yml.getInt(k + ".free");
            for (Stat s : Stat.values()) p.stats.put(s, yml.getInt(k + "." + s.key));
            p.ability = Ability.parse(yml.getString(k + ".ability", ""));
            return p;
        });
    }

    public void save() {
        cache.forEach((id, p) -> {
            yml.set(id + ".free", p.free);
            for (Stat s : Stat.values()) yml.set(id + "." + s.key, p.get(s));
            yml.set(id + ".ability", p.ability == null ? null : p.ability.name());
        });
        try { yml.save(file); } catch (IOException e) { e.printStackTrace(); }
    }
}
