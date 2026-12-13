package com.elementalchains;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds the (MiniMessage) description lines shown in the GUI, item lore and /chains info. */
public final class ChainInfo {
    private ChainInfo() {
    }

    static String fmt(double d) {
        if (d == Math.rint(d)) {
            return String.valueOf((long) d);
        }
        return String.format(Locale.ROOT, "%.1f", d);
    }

    private static void add(List<String> l, String passiveOrSpecial) {
        l.add("<gray> - <white>" + passiveOrSpecial);
    }

    public static List<String> describe(ElementalChainsPlugin pl, ChainType t) {
        FileConfiguration c = pl.getConfig();
        String p = t.configPath();
        List<String> l = new ArrayList<>();
        switch (t) {
            case LIGHTNING -> {
                l.add("<gray><italic>Channel the fury of the storm.");
                l.add("");
                l.add("<gold>Passive:");
                add(l, fmt(c.getDouble(p + ".chance-percent", 5)) + "% chance on melee hit");
                add(l, "to strike your foe with lightning");
                add(l, fmt(c.getDouble(p + ".damage", 6) / 2.0) + " hearts of damage - never hurts you");
                l.add("<gold>Special: <white>None");
                l.add("<gold>Cooldown: <white>None");
            }
            case FIRE -> {
                l.add("<gray><italic>Forged in molten lava.");
                l.add("");
                l.add("<gold>Passive:");
                add(l, "Permanent Fire Resistance");
                l.add("<gold>Special:");
                add(l, fmt(c.getDouble(p + ".chance-percent", 5)) + "% chance on melee hit to");
                add(l, "ignite a healing fire circle (" + fmt(c.getDouble(p + ".circle.duration-seconds", 30)) + "s)");
                add(l, "Heals ONLY you while you stand inside");
                l.add("<gold>Cooldown: <white>None");
            }
            case WATER -> {
                l.add("<gray><italic>Born from the deep ocean.");
                l.add("");
                l.add("<gold>Passive:");
                add(l, "Permanent Water Breathing");
                l.add("<gold>Special:");
                add(l, "Underwater melee hits: " + fmt(c.getDouble(p + ".chance-percent", 5)) + "% chance");
                add(l, "to summon a shark that bites your");
                add(l, "nearest enemy once (" + fmt(c.getDouble(p + ".shark.damage", 6) / 2.0) + " hearts)");
                add(l, "and leaves them bleeding for " + fmt(c.getDouble(p + ".bleeding.duration-seconds", 8)) + "s");
                l.add("<gold>Cooldown: <white>None");
            }
            case AIR -> {
                l.add("<gray><italic>Light as the wind itself.");
                l.add("");
                l.add("<gold>Passive:");
                add(l, "Double Jump (resets on landing)");
                l.add("<gold>Special: <gray>(press <white>F</white> with an empty offhand)");
                add(l, "Wind Burst pushes enemies within " + fmt(c.getDouble(p + ".burst.radius", 8)) + " blocks");
                add(l, "away and slows them for " + fmt(c.getDouble(p + ".burst.slowness-seconds", 3)) + "s");
                l.add("<gold>Cooldown: <white>" + fmt(c.getDouble(p + ".burst.cooldown-seconds", 60)) + "s");
            }
            case EARTH -> {
                l.add("<gray><italic>Heavy as the mountain.");
                l.add("");
                l.add("<gold>Passive:");
                add(l, "Permanent Haste " + roman(c.getInt(p + ".haste-amplifier", 0) + 1));
                l.add("<gold>Special: <gray>(press <white>F</white> with an empty offhand)");
                add(l, "Tremor stuns enemy players within " + fmt(c.getDouble(p + ".tremor.radius", 10)) + " blocks");
                add(l, "for " + fmt(c.getDouble(p + ".tremor.stun-seconds", 3)) + "s (no moving, jumping or attacking)");
                l.add("<gold>Cooldown: <white>" + fmt(c.getDouble(p + ".tremor.cooldown-seconds", 65)) + "s");
            }
        }
        return l;
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
