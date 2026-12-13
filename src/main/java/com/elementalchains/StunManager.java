package com.elementalchains;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;

/**
 * Stun: blocks horizontal movement, upward movement (jumping) and attacks (enforced by
 * {@link AbilityListener}), and shakes the camera with one shared per-tick task that only
 * runs while someone is stunned.
 */
public final class StunManager {
    private static final int SLOWNESS_AMPLIFIER = 6;

    private final ElementalChainsPlugin plugin;
    private final Map<UUID, Long> stunnedUntil = new HashMap<>();
    private BukkitTask shakeTask;
    private int shakeTick;

    public StunManager(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean hasAny() {
        return !stunnedUntil.isEmpty();
    }

    public boolean isStunned(Player p) {
        Long end = stunnedUntil.get(p.getUniqueId());
        if (end == null) {
            return false;
        }
        if (System.currentTimeMillis() >= end) {
            release(p.getUniqueId());
            return false;
        }
        return true;
    }

    public void stun(Player p, int ticks) {
        if (ticks <= 0) {
            return;
        }
        long end = System.currentTimeMillis() + ticks * 50L;
        stunnedUntil.merge(p.getUniqueId(), end, Long::max);
        if (p.isInsideVehicle()) {
            p.leaveVehicle();
        }
        if (p.isGliding()) {
            p.setGliding(false);
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, SLOWNESS_AMPLIFIER, true, false, false));
        p.showTitle(Title.title(plugin.mm(plugin.getConfig().getString("messages.stun-title", "")),
                plugin.mm(plugin.getConfig().getString("messages.stun-subtitle", "")),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(300))));
        if (shakeTask == null) {
            shakeTick = 0;
            shakeTask = Bukkit.getScheduler().runTaskTimer(plugin, this::shake, 1L, 1L);
        }
    }

    private void shake() {
        shakeTick++;
        double intensity = plugin.num("chains.earth.tremor.shake-intensity", 3.0);
        boolean hurt = plugin.getConfig().getBoolean("chains.earth.tremor.shake-hurt-animation", true);
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = stunnedUntil.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || !p.isOnline() || p.isDead() || now >= e.getValue()) {
                it.remove();
                if (p != null) {
                    endEffects(p);
                }
                continue;
            }
            if (intensity > 0) {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                float sign = (shakeTick % 2 == 0) ? 1f : -1f;
                float dy = (float) (sign * intensity * (0.5 + r.nextDouble() * 0.5));
                float dp = (float) (-sign * intensity * 0.6 * (0.5 + r.nextDouble() * 0.5));
                float pitch = Math.max(-90f, Math.min(90f, p.getLocation().getPitch() + dp));
                p.setRotation(p.getLocation().getYaw() + dy, pitch);
            }
            if (hurt && shakeTick % 8 == 0) {
                p.playHurtAnimation(0f);
            }
        }
        if (stunnedUntil.isEmpty() && shakeTask != null) {
            shakeTask.cancel();
            shakeTask = null;
        }
    }

    private void endEffects(Player p) {
        PotionEffect cur = p.getPotionEffect(PotionEffectType.SLOWNESS);
        if (cur != null && cur.getAmplifier() == SLOWNESS_AMPLIFIER) {
            p.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    public void release(UUID uuid) {
        stunnedUntil.remove(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            endEffects(p);
        }
    }

    public void clearAll() {
        for (UUID id : new java.util.ArrayList<>(stunnedUntil.keySet())) {
            release(id);
        }
        if (shakeTask != null) {
            shakeTask.cancel();
            shakeTask = null;
        }
    }

    /** Convenience for listeners. */
    public Component stunnedMessage() {
        return plugin.mm(plugin.getConfig().getString("messages.stunned", "<red>You are stunned!"));
    }
}
