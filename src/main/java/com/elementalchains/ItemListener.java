package com.elementalchains;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Right-clicking a chain item equips it; the (lead-based) item can never leash anything. */
public final class ItemListener implements Listener {
    private final ElementalChainsPlugin plugin;

    public ItemListener(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        ItemStack item = e.getItem();
        ChainType type = plugin.chains().getChainType(item);
        if (type == null) {
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return; // left clicks behave normally
        }
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        e.setCancelled(true);
        Player p = e.getPlayer();
        // If both hands hold a chain, only react to the main-hand event.
        if (e.getHand() == EquipmentSlot.OFF_HAND && plugin.chains().getChainType(p.getInventory().getItemInMainHand()) != null) {
            return;
        }
        if (!p.hasPermission("elementalchains.use")) {
            plugin.send(p, "no-permission");
            return;
        }
        // Holding a chain item proves ownership.
        if (!plugin.chains().owns(p.getUniqueId(), type)) {
            plugin.chains().grant(p.getUniqueId(), type);
        }
        plugin.chains().equip(p, type);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        Player p = e.getPlayer();
        ItemStack inHand = e.getHand() == EquipmentSlot.HAND ? p.getInventory().getItemInMainHand() : p.getInventory().getItemInOffHand();
        if (plugin.chains().getChainType(inHand) != null) {
            e.setCancelled(true); // never leash mobs with a chain item
        }
    }
}
