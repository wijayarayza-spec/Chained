package com.elementalchains;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** The two F-key abilities: Air "Wind Burst" and Earth "Tremor". */
public final class ActiveAbilities {
    private final ElementalChainsPlugin plugin;

    public ActiveAbilities(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Returns false (and tells the player) if the ability is on cooldown. */
    private boolean checkCooldown(Player p, String id, String label) {
        long rem = plugin.chains().remainingMs(p, id);
        if (rem > 0) {
            plugin.actionBar(p, "cooldown", "ability", label,
                    "seconds", String.format(Locale.ROOT, "%.1f", rem / 1000.0));
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------- AIR

    public void windBurst(Player owner) {
        if (!checkCooldown(owner, "air", "Wind Burst")) {
            return;
        }
        plugin.chains().startCooldown(owner, "air", plugin.num("chains.air.burst.cooldown-seconds", 60));

        double radius = Math.max(1.0, plugin.num("chains.air.burst.radius", 8.0));
        double strength = plugin.num("chains.air.burst.push-strength", 1.8);
        double vertical = plugin.num("chains.air.burst.push-vertical", 0.5);
        int slowTicks = (int) Math.round(plugin.num("chains.air.burst.slowness-seconds", 3) * 20);
        int slowAmp = Math.max(0, plugin.getConfig().getInt("chains.air.burst.slowness-amplifier", 1));

        Location center = owner.getLocation().add(0, 1.0, 0);
        plugin.fx().sounds(center, "chains.air.burst.sounds");
        plugin.actionBar(owner, "wind-burst");
        playBurstVisual(center, radius);

        for (Entity e : owner.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof Player target) || !plugin.targets().isValidEnemy(owner, target)) {
                continue; // also skips the owner
            }
            if (target.getLocation().distanceSquared(owner.getLocation()) > radius * radius) {
                continue;
            }
            Vector dir = target.getLocation().toVector().subtract(owner.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 1.0E-4) {
                dir = owner.getLocation().getDirection().setY(0);
            }
            if (dir.lengthSquared() < 1.0E-4) {
                dir = new Vector(1, 0, 0);
            }
            dir.normalize().multiply(strength).setY(vertical);
            target.setVelocity(dir);
            if (slowTicks > 0) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, slowAmp, false, true, true));
            }
            plugin.fx().particle(Particle.CLOUD, target.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.05);
        }
    }

    private void playBurstVisual(Location center, double radius) {
        World w = center.getWorld();
        if (w == null) {
            return;
        }
        plugin.fx().particle(Particle.POOF, center, 30, 0.4, 0.4, 0.4, 0.15);
        final int steps = 8;
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                step++;
                double r = radius * step / steps;
                int n = Math.max(16, (int) (r * 8));
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * i / n;
                    Location l = center.clone().add(Math.cos(a) * r, ((i % 3) - 1) * 0.35, Math.sin(a) * r);
                    plugin.fx().particle(Particle.CLOUD, l, 1, 0.05, 0.05, 0.05, 0.02);
                    if (i % 4 == 0) {
                        plugin.fx().particle(Particle.SWEEP_ATTACK, l, 1, 0, 0, 0, 0);
                    }
                }
                if (step >= steps) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ----------------------------------------------------------------- EARTH

    public void tremor(Player owner) {
        if (!checkCooldown(owner, "earth", "Tremor")) {
            return;
        }
        plugin.chains().startCooldown(owner, "earth", plugin.num("chains.earth.tremor.cooldown-seconds", 65));

        double radius = Math.max(1.0, plugin.num("chains.earth.tremor.radius", 10.0));
        int stunTicks = (int) Math.round(plugin.num("chains.earth.tremor.stun-seconds", 3.0) * 20);

        Location center = owner.getLocation();
        plugin.fx().sounds(center, "chains.earth.tremor.sounds");
        plugin.actionBar(owner, "tremor");
        playTremorVisual(center, radius);

        for (Entity e : owner.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof Player target) || !plugin.targets().isValidEnemy(owner, target)) {
                continue; // also skips the owner
            }
            if (target.getLocation().distanceSquared(owner.getLocation()) > radius * radius) {
                continue;
            }
            plugin.stun().stun(target, stunTicks);
            BlockData stone = Material.STONE.createBlockData();
            plugin.fx().particle(Particle.BLOCK, target.getLocation().add(0, 0.2, 0), 40, 0.5, 0.2, 0.5, 0.1, stone);
        }
    }

    private void playTremorVisual(Location center, double radius) {
        World w = center.getWorld();
        if (w == null) {
            return;
        }
        final BlockData stone = Material.STONE.createBlockData();
        final BlockData deepslate = Material.DEEPSLATE.createBlockData();
        final BlockData dirt = Material.COARSE_DIRT.createBlockData();
        final int steps = 12;
        final int rays = 16;
        final double[] jitter = new double[rays];
        for (int i = 0; i < rays; i++) {
            jitter[i] = ThreadLocalRandom.current().nextDouble(-0.12, 0.12);
        }
        plugin.fx().particle(Particle.BLOCK, center.clone().add(0, 0.3, 0), 60, 0.6, 0.2, 0.6, 0.25, stone);
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                step++;
                double r = radius * step / steps;
                Location l = new Location(w, 0, 0, 0);
                for (int i = 0; i < rays; i++) {
                    double a = 2 * Math.PI * i / rays + jitter[i];
                    // each ray is a crack line from the previous radius to the current one
                    for (double rr = Math.max(0.5, r - radius / steps); rr <= r; rr += 0.6) {
                        double x = center.getX() + Math.cos(a) * rr;
                        double z = center.getZ() + Math.sin(a) * rr;
                        l.setX(x);
                        l.setZ(z);
                        l.setY(TargetUtil.surfaceY(w, x, center.getY(), z) + 0.05);
                        plugin.fx().particle(Particle.BLOCK, l, 2, 0.05, 0.02, 0.05, 0.0, deepslate);
                    }
                    if (i % 2 == step % 2) { // flying debris
                        double x = center.getX() + Math.cos(a) * r;
                        double z = center.getZ() + Math.sin(a) * r;
                        l.setX(x);
                        l.setZ(z);
                        l.setY(TargetUtil.surfaceY(w, x, center.getY(), z) + 0.2);
                        plugin.fx().particle(Particle.BLOCK, l, 6, 0.25, 0.3, 0.25, 0.15, (step % 2 == 0) ? stone : dirt);
                    }
                }
                if (step % 3 == 0) {
                    plugin.fx().particle(Particle.LARGE_SMOKE, center.clone().add(0, 0.3, 0), 6, r * 0.3, 0.1, r * 0.3, 0.01);
                }
                if (step >= steps) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }
}
