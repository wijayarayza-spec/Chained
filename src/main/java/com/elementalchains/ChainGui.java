package com.elementalchains;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** The /chains GUI: all five chains with their custom models; click to equip. */
public final class ChainGui implements Listener {
    private static final int SIZE = 27;
    private static final int[] SLOTS = {11, 12, 13, 14, 15};
    private static final int UNEQUIP_SLOT = 22;

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final ElementalChainsPlugin plugin;

    public ChainGui(ElementalChainsPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player p) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE,
                plugin.mm("<gradient:#35C8FF:#5FAE3C><bold>Elemental Chains</bold></gradient>"));
        holder.inventory = inv;
        fill(inv, p);
        p.openInventory(inv);
    }

    private void fill(Inventory inv, Player p) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        pm.displayName(Component.text(" "));
        pane.setItemMeta(pm);
        for (int i = 0; i < SIZE; i++) {
            inv.setItem(i, pane);
        }
        ChainType[] types = ChainType.values();
        for (int i = 0; i < types.length; i++) {
            inv.setItem(SLOTS[i], plugin.chains().createIcon(p, types[i]));
        }
        ItemStack off = new ItemStack(Material.BARRIER);
        ItemMeta om = off.getItemMeta();
        om.displayName(plugin.mm("<red>Unequip chain").decoration(TextDecoration.ITALIC, false));
        off.setItemMeta(om);
        inv.setItem(UNEQUIP_SLOT, off);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) {
            return;
        }
        e.setCancelled(true); // nothing can be taken out of, or put into, this menu
        if (!(e.getWhoClicked() instanceof Player p)) {
            return;
        }
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getInventory()) {
            return;
        }
        int slot = e.getSlot();
        ChainType clicked = null;
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == slot) {
                clicked = ChainType.values()[i];
            }
        }
        if (clicked != null) {
            if (plugin.chains().equip(p, clicked)) {
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
            } else {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
            }
        } else if (slot == UNEQUIP_SLOT) {
            plugin.chains().unequip(p);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0f, 0.8f);
        } else {
            return;
        }
        fill(e.getInventory(), p); // refresh equipped markers
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) {
            e.setCancelled(true);
        }
    }
}
