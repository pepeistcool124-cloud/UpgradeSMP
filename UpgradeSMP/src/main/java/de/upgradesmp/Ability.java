package de.upgradesmp;

public enum Ability {
    SWORD("Sword", "5er-Combo mit dem Schwert: 5 s lang bricht dein Treffer Schilde."),
    AXE("Axe", "Zwei Lebewesen nacheinander mit der Axt treffen: 5 s verlinkte Leben. Cooldown 30 s."),
    BOW("Bow", "3 voll gespannte Treffer in 7 s: 15 s Power X, Piercing IV, Multishot."),
    SHIELD("Shield", "Schleichen + F: 3 s unzerbrechliches Schild. Cooldown 15 s."),
    ARMOR("Armor", "Deine Rüstung geht 15 % langsamer kaputt.");

    public final String title, info;

    Ability(String title, String info) { this.title = title; this.info = info; }

    public String key() { return name().toLowerCase(); }

    public static Ability parse(String s) {
        for (Ability a : values()) if (a.name().equalsIgnoreCase(s)) return a;
        return null;
    }
}
