package com.elementalchains;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ownership, equipping, passives, items and cooldowns. */
public final class ChainManager {
    private final ElementalChainsPlugin plugin;
    private final NamespacedKey typeKey;

    public ChainManager(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
        this.typeKey = new NamespacedKey(plugin, "chain_type");
    }

    // ------------------------------------------------------------------ state

    public boolean isEnabled(ChainType t) {
        return plugin.getConfig().getBoolean(t.configPath() + ".enabled", true);
    }

    /** The equipped chain, or null (also null if that chain was disabled in the config). */
    public ChainType getEquipped(Player p) {
        PlayerData d = plugin.data().peek(p.getUniqueId());
        if (d == null || d.equipped == null || !isEnabled(d.equipped)) {
            return null;
        }
        return d.equipped;
    }

    public boolean owns(UUID uuid, ChainType t) {
        if (plugin.getConfig().getBoolean("settings.free-for-all", false)) {
            return true;
        }
        PlayerData d = plugin.data().peek(uuid);
        return d != null && d.owned.contains(t);
    }

    public void grant(UUID uuid, ChainType t) {
        plugin.data().get(uuid).owned.add(t);
        plugin.data().markDirty();
    }

    /** Equips the chain. Returns true if the chain is now (or already was) equipped. */
    public boolean equip(Player p, ChainType type) {
        if (!isEnabled(type)) {
            plugin.send(p, "chain-disabled", "chain", type.coloredName());
            return false;
        }
        if (!owns(p.getUniqueId(), type)) {
            plugin.send(p, "not-owned", "chain", type.coloredName());
            return false;
        }
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d.equipped == type) {
            plugin.send(p, "already-equipped", "chain", type.coloredName());
            return true;
        }
        if (d.equipped != null) {
            cleanup(p, d.equipped);
        }
        d.equipped = type;
        plugin.data().markDirty();
        applyPassive(p, type);
        if (type == ChainType.AIR) {
            plugin.doubleJump().refresh(p);
        }
        plugin.send(p, "equipped", "chain", type.coloredName());
        plugin.debug(p.getName() + " equipped " + type.id());
        return true;
    }

    public boolean unequip(Player p) {
        PlayerData d = plugin.data().peek(p.getUniqueId());
        if (d == null || d.equipped == null) {
            plugin.send(p, "nothing-equipped");
            return false;
        }
        cleanup(p, d.equipped);
        d.equipped = null;
        plugin.data().markDirty();
        plugin.send(p, "unequipped");
        return true;
    }

    /** Removes everything a player owns and has equipped (admin command). */
    public void revokeAll(Player p) {
        PlayerData d = plugin.data().get(p.getUniqueId());
        if (d.equipped != null) {
            cleanup(p, d.equipped);
        }
        d.equipped = null;
        d.owned.clear();
        plugin.data().markDirty();
        stripChainItems(p);
    }

    /** Stops everything tied to the chain a player had equipped. */
    private void cleanup(Player p, ChainType old) {
        removePassive(p, old);
        plugin.fireCircles().remove(p.getUniqueId());
        plugin.doubleJump().revoke(p);
    }

    /** Called when a player leaves: clean up transient state without changing saved data. */
    public void onQuit(Player p) {
        PlayerData d = plugin.data().peek(p.getUniqueId());
        if (d != null && d.equipped != null) {
            removePassive(p, d.equipped);
        }
        plugin.fireCircles().remove(p.getUniqueId());
        plugin.doubleJump().revoke(p);
    }

    /** Re-applies everything for the equipped chain (join, respawn, reload). */
    public void refresh(Player p) {
        ChainType t = getEquipped(p);
        if (t == null) {
            return;
        }
        applyPassive(p, t);
        if (t == ChainType.AIR) {
            plugin.doubleJump().refresh(p);
        }
    }

    // --------------------------------------------------------------- passives

    private PotionEffectType passiveType(ChainType t) {
        return switch (t) {
            case FIRE -> PotionEffectType.FIRE_RESISTANCE;
            case WATER -> PotionEffectType.WATER_BREATHING;
            case EARTH -> PotionEffectType.HASTE;
            default -> null;
        };
    }

    private int passiveAmplifier(ChainType t) {
        return switch (t) {
            case FIRE -> Math.max(0, plugin.getConfig().getInt("chains.fire.fire-resistance-amplifier", 0));
            case EARTH -> Math.max(0, plugin.getConfig().getInt("chains.earth.haste-amplifier", 0));
            default -> 0;
        };
    }

    public void applyPassive(Player p, ChainType t) {
        PotionEffectType type = passiveType(t);
        if (type == null) {
            return;
        }
        int amp = passiveAmplifier(t);
        PotionEffect cur = p.getPotionEffect(type);
        if (cur != null && cur.isInfinite() && cur.getAmplifier() == amp) {
            return;
        }
        if (cur != null && cur.getAmplifier() > amp) {
            return; // never downgrade a stronger effect from elsewhere
        }
        p.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION, amp, true, false, true));
    }

    public void removePassive(Player p, ChainType t) {
        PotionEffectType type = passiveType(t);
        if (type == null) {
            return;
        }
        PotionEffect cur = p.getPotionEffect(type);
        if (cur != null && cur.isInfinite()) {
            p.removePotionEffect(type);
        }
    }

    /** Periodic task: re-applies passives that were cleared (milk, commands...). */
    public void maintainPassives() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ChainType t = getEquipped(p);
            if (t != null) {
                applyPassive(p, t);
            }
        }
    }

    // --------------------------------------------------------------- cooldowns

    public long remainingMs(Player p, String ability) {
        PlayerData d = plugin.data().peek(p.getUniqueId());
        if (d == null) {
            return 0;
        }
        Long end = d.cooldowns.get(ability);
        if (end == null) {
            return 0;
        }
        long rem = end - System.currentTimeMillis();
        if (rem <= 0) {
            d.cooldowns.remove(ability);
            return 0;
        }
        return rem;
    }

    public void startCooldown(Player p, String ability, double seconds) {
        if (seconds <= 0) {
            return;
        }
        plugin.data().get(p.getUniqueId()).cooldowns.put(ability, System.currentTimeMillis() + (long) (seconds * 1000));
        plugin.data().markDirty();
    }

    // ------------------------------------------------------------------ items

    /** The vanilla chain block item (named CHAIN, or IRON_CHAIN in newer versions) is never allowed as base. */
    static boolean isVanillaChain(Material m) {
        return m.name().equals("CHAIN") || m.name().equals("IRON_CHAIN");
    }

    private Material baseMaterial() {
        Material m = Material.matchMaterial(plugin.getConfig().getString("settings.base-material", "LEAD"));
        if (m == null || m.isAir() || !m.isItem() || isVanillaChain(m)) {
            return Material.LEAD;
        }
        return m;
    }

    private Component noItalic(String mini) {
        return plugin.mm(mini).decoration(TextDecoration.ITALIC, false);
    }

    /** The physical chain item (custom 3D model via the item_model component). */
    public ItemStack createItem(ChainType t) {
        ItemStack item = new ItemStack(baseMaterial());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(noItalic(t.coloredName()));
        meta.setItemModel(t.modelKey());
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, t.id());
        List<Component> lore = new ArrayList<>();
        for (String s : ChainInfo.describe(plugin, t)) {
            lore.add(noItalic(s));
        }
        lore.add(Component.empty());
        lore.add(noItalic("<yellow>Right-click to equip"));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    /** The GUI icon: same model, plus an ownership / equipped status line. */
    public ItemStack createIcon(Player viewer, ChainType t) {
        ItemStack item = createItem(t);
        ItemMeta meta = item.getItemMeta();
        List<Component> lore = new ArrayList<>();
        for (String s : ChainInfo.describe(plugin, t)) {
            lore.add(noItalic(s));
        }
        lore.add(Component.empty());
        boolean equipped = getEquipped(viewer) == t;
        if (!isEnabled(t)) {
            lore.add(noItalic("<dark_red>Disabled on this server"));
        } else if (equipped) {
            lore.add(noItalic("<green><bold>EQUIPPED"));
        } else if (owns(viewer.getUniqueId(), t)) {
            lore.add(noItalic("<yellow>Click to equip"));
        } else {
            lore.add(noItalic("<red>Not owned"));
        }
        meta.lore(lore);
        meta.setEnchantmentGlintOverride(equipped);
        item.setItemMeta(meta);
        return item;
    }

    public ChainType getChainType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return ChainType.fromString(id);
    }

    public void stripChainItems(Player p) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (getChainType(contents[i]) != null) {
                p.getInventory().setItem(i, null);
            }
        }
    }
}
