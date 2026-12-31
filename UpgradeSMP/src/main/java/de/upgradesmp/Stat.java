package de.upgradesmp;

public enum Stat {
    SPEED("Speed", "<aqua>", "⚡", "speed"),
    STRENGTH("Stärke", "<red>", "⚔", "strength"),
    REGEN("Regeneration", "<light_purple>", "❤", "regen");

    public final String title, color, symbol, key;

    Stat(String title, String color, String symbol, String key) {
        this.title = title; this.color = color; this.symbol = symbol; this.key = key;
    }

    public static Stat parse(String s) {
        for (Stat v : values()) if (v.key.equalsIgnoreCase(s) || v.name().equalsIgnoreCase(s)) return v;
        return null;
    }
}
