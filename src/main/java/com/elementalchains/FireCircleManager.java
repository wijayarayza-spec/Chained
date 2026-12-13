package com.elementalchains;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Healing fire circles. Exactly one circle per owner; it only ever heals its owner.
 * One shared 5-tick task runs only while at least one circle exists.
 */
public final class FireCircleManager {
    private static final class Circle {
        final UUID owner;
        final World world;
        final double x;
        final double y;
        final double z;
        final long endMs;
        final double radius;
        long nextHealMs;
        int run;

        Circle(UUID owner, Location l, long endMs, double radius) {
            this.owner = owner;
            this.world = l.getWorld();
            this.x = l.getX();
            this.y = l.getY();
            this.z = l.getZ();
            this.endMs = endMs;
            this.radius = radius;
            this.nextHealMs = 0;
        }
    }

    private final ElementalChainsPlugin plugin;
    private final Map<UUID, Circle> circles = new HashMap<>();
    private BukkitTask task;

    public FireCircleManager(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean has(UUID owner) {
        return circles.containsKey(owner);
    }

    public void create(Player owner) {
        double duration = plugin.num("chains.fire.circle.duration-seconds", 30);
        double radius = Math.max(0.5, plugin.num("chains.fire.circle.radius", 4.0));
        if (duration <= 0) {
            return;
        }
        Location l = owner.getLocation();
        circles.put(owner.getUniqueId(), new Circle(owner.getUniqueId(), l,
                System.currentTimeMillis() + (long) (duration * 1000), radius));
        plugin.fx().sounds(l, "chains.fire.sounds");
        plugin.fx().particle(Particle.FLAME, l.clone().add(0, 0.2, 0), 40, radius * 0.4, 0.1, radius * 0.4, 0.05);
        plugin.actionBar(owner, "fire-circle");
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        double spacing = Math.max(0.2, plugin.num("chains.fire.circle.boundary-spacing", 0.5));
        double healAmount = plugin.num("chains.fire.circle.heal-amount", 1.0);
        long healEveryMs = Math.max(1, plugin.getConfig().getInt("chains.fire.circle.heal-interval-ticks", 20)) * 50L;

        Iterator<Circle> it = circles.values().iterator();
        while (it.hasNext()) {
            Circle c = it.next();
            Player owner = Bukkit.getPlayer(c.owner);
            if (owner == null || !owner.isOnline() || owner.isDead() || now >= c.endMs
                    || plugin.chains().getEquipped(owner) != ChainType.FIRE) {
                it.remove();
                continue;
            }
            c.run++;

            // Boundary: half the points per run (alternating) keeps the ring visible but cheap.
            int points = Math.max(8, (int) Math.ceil(2 * Math.PI * c.radius / spacing));
            Location pl = new Location(c.world, 0, 0, 0);
            for (int i = c.run % 2; i < points; i += 2) {
                double a = 2 * Math.PI * i / points;
                double px = c.x + Math.cos(a) * c.radius;
                double pz = c.z + Math.sin(a) * c.radius;
                pl.setX(px);
                pl.setZ(pz);
                pl.setY(TargetUtil.surfaceY(c.world, px, c.y, pz) + 0.1);
                plugin.fx().particle(Particle.FLAME, pl, 1, 0.03, 0.08, 0.03, 0.005);
            }
            // A little life inside the circle.
            double ia = Math.random() * Math.PI * 2;
            double ir = Math.random() * c.radius;
            Location inner = new Location(c.world, c.x + Math.cos(ia) * ir, c.y + 0.1, c.z + Math.sin(ia) * ir);
            inner.setY(TargetUtil.surfaceY(c.world, inner.getX(), c.y, inner.getZ()) + 0.1);
            plugin.fx().particle(Particle.SMALL_FLAME, inner, 2, 0.1, 0.1, 0.1, 0.01);

            // Healing - the owner, and nobody else.
            if (now >= c.nextHealMs) {
                c.nextHealMs = now + healEveryMs;
                if (healAmount > 0 && owner.getWorld().equals(c.world)) {
                    double dx = owner.getLocation().getX() - c.x;
                    double dz = owner.getLocation().getZ() - c.z;
                    double dy = Math.abs(owner.getLocation().getY() - c.y);
                    if (dx * dx + dz * dz <= c.radius * c.radius && dy <= 3.0) {
                        AttributeInstance max = owner.getAttribute(Attribute.MAX_HEALTH);
                        double maxHp = max == null ? 20.0 : max.getValue();
                        if (owner.getHealth() < maxHp) {
                            owner.setHealth(Math.min(maxHp, owner.getHealth() + healAmount));
                            plugin.fx().particle(Particle.HEART, owner.getLocation().add(0, 2.0, 0), 2, 0.3, 0.2, 0.3, 0.0);
                        }
                    }
                }
            }
        }
        if (circles.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    public void remove(UUID owner) {
        circles.remove(owner);
    }

    public void clearAll() {
        circles.clear();
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
