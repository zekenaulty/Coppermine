package dev.mycraft.copperline;

import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuConstructor;

/** Replace one station view with another; native server menu cleanup still runs without a client world-screen hop. */
record StationMenuProvider(MenuConstructor constructor, Component title) implements MenuProvider {
    @Override public Component getDisplayName() { return title; }

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return constructor.createMenu(id, inventory, player);
    }

    @Override public boolean shouldTriggerClientSideContainerClosingOnOpen() { return false; }
}
