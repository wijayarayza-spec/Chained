package com.elementalchains;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

/** F-key abilities, double jump, stun enforcement, bleeding regen block. */
public final class AbilityListener implements Listener {
    private final ElementalChainsPlugin plugin;

    public AbilityListener(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------- F key (swap hands)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        ChainType type = plugin.chains().getEquipped(p);
        if (type != ChainType.AIR && type != ChainType.EARTH) {
            return;
        }
        // getMainHandItem() = the item that would move INTO the main hand = the current offhand item.
        ItemStack offhand = e.getMainHandItem();
        if (offhand != null && !offhand.getType().isAir()) {
            return; // offhand is not empty -> vanilla swap, no ability
        }
        if (p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        String path = type == ChainType.AIR ? "chains.air.burst" : "chains.earth.tremor";
        boolean cancelOnCooldown = plugin.getConfig().getBoolean(path + ".cancel-swap-on-cooldown", true);
        String abilityId = type == ChainType.AIR ? "air" : "earth";
        boolean onCooldown = plugin.chains().remainingMs(p, abilityId) > 0;
        if (plugin.stun().isStunned(p)) {
            e.setCancelled(true);
            plugin.actionBar(p, "stunned");
            return;
        }
        if (onCooldown && !cancelOnCooldown) {
            return; // let the normal swap happen
        }
        e.setCancelled(true);
        if (type == ChainType.AIR) {
            plugin.abilities().windBurst(p);
        } else {
            plugin.abilities().tremor(p);
        }
    }

    // ------------------------------------------------------------ double jump

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        if (!e.isFlying()) {
            return;
        }
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (plugin.doubleJump().onToggleFlight(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onGameMode(PlayerGameModeChangeEvent e) {
        plugin.doubleJump().forget(e.getPlayer());
    }

    // -------------------------------------------------- movement (stun + landing)

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedPosition()) {
            return;
        }
        Player p = e.getPlayer();
        if (plugin.stun().hasAny() && plugin.stun().isStunned(p)) {
            Location from = e.getFrom();
            Location to = e.getTo();
            boolean horizontal = from.getX() != to.getX() || from.getZ() != to.getZ();
            boolean up = to.getY() > from.getY();
            if (horizontal || up) {
                Location n = to.clone();
                n.setX(from.getX());
                n.setZ(from.getZ());
                if (up) {
                    n.setY(from.getY()); // no jumping; falling is still allowed
                }
                e.setTo(n);
            }
            return;
        }
        plugin.doubleJump().onMove(p);
    }

    // ------------------------------------------------------------ stun: attacks

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStunnedAttack(EntityDamageByEntityEvent e) {
        if (plugin.stun().hasAny() && e.getDamager() instanceof Player p && plugin.stun().isStunned(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStunnedShoot(ProjectileLaunchEvent e) {
        if (plugin.stun().hasAny() && e.getEntity().getShooter() instanceof Player p && plugin.stun().isStunned(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStunnedTeleport(PlayerTeleportEvent e) {
        if (!plugin.stun().hasAny() || !plugin.stun().isStunned(e.getPlayer())) {
            return;
        }
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        if (c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT) {
            e.setCancelled(true); // can't teleport out of a stun
        }
    }

    // ------------------------------------------------------------- bleeding

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegen(EntityRegainHealthEvent e) {
        if (!plugin.getConfig().getBoolean("chains.water.bleeding.block-natural-regen", true)) {
            return;
        }
        EntityRegainHealthEvent.RegainReason r = e.getRegainReason();
        if ((r == EntityRegainHealthEvent.RegainReason.REGEN || r == EntityRegainHealthEvent.RegainReason.SATIATED)
                && plugin.bleed().isBleeding(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    // --------------------------------------------------------------- death

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        var id = e.getEntity().getUniqueId();
        plugin.bleed().remove(id);
        plugin.fireCircles().remove(id);
        plugin.stun().release(id);
        if (e.getEntity() instanceof Player p) {
            plugin.doubleJump().forget(p);
        }
    }
}
