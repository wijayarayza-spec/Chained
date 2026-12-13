package com.elementalchains;

import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Double jump via the classic allow-flight trick: on the ground the player is allowed to "fly";
 * the first flight toggle in mid-air is cancelled and turned into a boost, then flight
 * permission is removed until they touch the ground again. A PDC marker remembers that WE
 * granted flight, so a crash can never leave someone permanently able to fly.
 */
public final class DoubleJumpManager {
    private final ElementalChainsPlugin plugin;
    private final Set<UUID> granted = new HashSet<>();
    private final NamespacedKey marker;

    public DoubleJumpManager(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
        this.marker = new NamespacedKey(plugin, "dj_flight");
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("chains.air.double-jump.enabled", true);
    }

    private static boolean survivalLike(Player p) {
        GameMode gm = p.getGameMode();
        return gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE;
    }

    /** Called from the move listener - must stay cheap. */
    public void onMove(Player p) {
        if (granted.contains(p.getUniqueId()) || plugin.chains().getEquipped(p) != ChainType.AIR || !enabled()) {
            return;
        }
        refresh(p);
    }

    /** Grants the (single) air jump if the player is grounded and eligible. */
    public void refresh(Player p) {
        if (!enabled() || plugin.chains().getEquipped(p) != ChainType.AIR) {
            return;
        }
        if (granted.contains(p.getUniqueId()) || !survivalLike(p) || !p.isOnGround() || p.getAllowFlight()) {
            return;
        }
        p.setAllowFlight(true);
        granted.add(p.getUniqueId());
        p.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
    }

    /** Handles a flight toggle. Returns true if the event belongs to us and must be cancelled. */
    public boolean onToggleFlight(Player p) {
        if (!granted.remove(p.getUniqueId())) {
            return false;
        }
        p.getPersistentDataContainer().remove(marker);
        p.setFlying(false);
        p.setAllowFlight(false);
        if (!enabled() || plugin.stun().isStunned(p) || plugin.chains().getEquipped(p) != ChainType.AIR) {
            return true;
        }
        Vector dir = p.getLocation().getDirection().setY(0);
        Vector v = p.getVelocity();
        double forward = plugin.num("chains.air.double-jump.forward-strength", 0.35);
        if (dir.lengthSquared() > 1.0E-4 && forward > 0) {
            dir.normalize().multiply(forward);
            v.setX(v.getX() * 0.5 + dir.getX());
            v.setZ(v.getZ() * 0.5 + dir.getZ());
        }
        v.setY(plugin.num("chains.air.double-jump.vertical-strength", 0.85));
        p.setVelocity(v);
        p.setFallDistance(Math.min(p.getFallDistance(), 3.0f));

        var loc = p.getLocation().add(0, 0.1, 0);
        plugin.fx().particle(Particle.CLOUD, loc, 14, 0.35, 0.05, 0.35, 0.04);
        plugin.fx().particle(Particle.POOF, loc, 6, 0.3, 0.05, 0.3, 0.02);
        plugin.fx().sounds(loc, "chains.air.double-jump.sounds");
        return true;
    }

    /** Takes back flight permission we granted (unequip, quit, death...). */
    public void revoke(Player p) {
        boolean ours = granted.remove(p.getUniqueId());
        if (ours || p.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) {
            p.getPersistentDataContainer().remove(marker);
            if (survivalLike(p)) {
                p.setFlying(false);
                p.setAllowFlight(false);
            }
        }
    }

    /** Game mode changed: forget our grant without touching the new mode's flight rules. */
    public void forget(Player p) {
        granted.remove(p.getUniqueId());
        p.getPersistentDataContainer().remove(marker);
    }

    /** On join: clear flight that a previous session granted and never revoked (crash safety). */
    public void cleanupStale(Player p) {
        if (p.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) {
            p.getPersistentDataContainer().remove(marker);
            if (survivalLike(p)) {
                p.setFlying(false);
                p.setAllowFlight(false);
            }
        }
    }

    public boolean isGranted(UUID uuid) {
        return granted.contains(uuid);
    }
}
