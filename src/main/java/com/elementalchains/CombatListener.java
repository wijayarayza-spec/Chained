package com.elementalchains;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.concurrent.ThreadLocalRandom;

/** Melee-hit procs: Lightning, Fire circle, Water shark. */
public final class CombatListener implements Listener {
    private final ElementalChainsPlugin plugin;

    public CombatListener(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeleeHit(EntityDamageByEntityEvent e) {
        if (DamageUtil.isInternal()) {
            return;
        }
        if (e.getCause() != DamageCause.ENTITY_ATTACK || !(e.getDamager() instanceof Player owner)
                || !(e.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        if (e.getFinalDamage() <= 0) { // blocked by a shield, etc. -> not a "successful" hit
            return;
        }
        ChainType type = plugin.chains().getEquipped(owner);
        if (type != ChainType.LIGHTNING && type != ChainType.FIRE && type != ChainType.WATER) {
            return;
        }
        if (!plugin.targets().isValidEnemy(owner, victim)) {
            return;
        }
        double chance = plugin.chance(type.configPath() + ".chance-percent");
        if (chance <= 0 || ThreadLocalRandom.current().nextDouble() * 100.0 >= chance) {
            return;
        }
        if (type == ChainType.WATER && plugin.getConfig().getBoolean("chains.water.require-owner-underwater", true)
                && !TargetUtil.isUnderwater(owner)) {
            return;
        }
        // Run next tick: damage from the original hit has been applied by then.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!owner.isOnline() || owner.isDead() || plugin.chains().getEquipped(owner) != type) {
                return;
            }
            switch (type) {
                case LIGHTNING -> lightning(owner, victim);
                case FIRE -> plugin.fireCircles().create(owner);
                case WATER -> {
                    if (!plugin.getConfig().getBoolean("chains.water.require-owner-underwater", true)
                            || TargetUtil.isUnderwater(owner)) {
                        plugin.sharks().summon(owner);
                    }
                }
                default -> {
                }
            }
        });
    }

    private void lightning(Player owner, LivingEntity victim) {
        if (!victim.isValid() || victim.isDead() || !plugin.targets().isValidEnemy(owner, victim)) {
            return;
        }
        Location loc = victim.getLocation();
        World w = loc.getWorld();
        if (w == null) {
            return;
        }
        // Visual + thunder only: a cosmetic strike can never ignite or damage the owner.
        w.strikeLightningEffect(loc);
        plugin.fx().sounds(loc, "chains.lightning.sounds");
        Location chest = loc.clone().add(0, victim.getHeight() * 0.5, 0);
        plugin.fx().particle(Particle.ELECTRIC_SPARK, chest, 40, 0.5, 0.8, 0.5, 0.25);
        plugin.fx().dust(chest, 30, 0.6, Color.fromRGB(53, 200, 255), 1.5f);
        DamageUtil.trueDamage(victim, plugin.num("chains.lightning.damage", 6.0), owner);
        plugin.debug(owner.getName() + " lightning-struck " + victim.getName());
    }
}
