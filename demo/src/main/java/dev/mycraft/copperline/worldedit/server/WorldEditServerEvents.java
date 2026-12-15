package dev.mycraft.copperline.worldedit.server;

import dev.mycraft.copperline.worldedit.common.WorldEditItems;
import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

public final class WorldEditServerEvents {
    private WorldEditServerEvents() {
    }

    public static void register(IEventBus bus) {
        bus.addListener((RegisterCommandsEvent event) -> WorldEditCommands.register(event.getDispatcher()));
        bus.addListener(WorldEditServerEvents::onLeftClickBlock);
        bus.addListener(WorldEditServerEvents::onRightClickBlock);
        bus.addListener(dev.mycraft.copperline.worldedit.server.brush.WorldEditBrushes::onRightClickBlock);
        bus.addListener(dev.mycraft.copperline.worldedit.server.brush.WorldEditBrushes::onRightClickItem);
        bus.addListener(WorldEditAccess::tick);
        bus.addListener(WorldEditAccess::login);
        bus.addListener(WorldEditAccess::logout);
        bus.addListener((ServerStoppedEvent event) -> WorldEditServerState.clearAll());
    }

    static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide()
                || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || !(event.getEntity() instanceof ServerPlayer player)
                || !WorldEditItems.isWand(event.getItemStack())) {
            return;
        }
        // The wand never breaks blocks, even for a player who may not edit.
        event.setCanceled(true);
        if (WorldEditAccess.canUse(player)) {
            select(player, event.getPos(), true);
        }
    }

    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()
                || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player)
                || !WorldEditItems.isWand(event.getItemStack())) {
            return;
        }
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        if (WorldEditAccess.canUse(player)) {
            select(player, event.getPos(), false);
        }
    }

    /** Cuboid: left click sets pos1 and right click pos2. Poly and convex: either click adds a point. */
    static void select(ServerPlayer player, BlockPos pos, boolean first) {
        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        Component message;
        if (selection.getMode() == SelectionMode.POLY) {
            selection.getPoly().addPoint(pos);
            message = Component.literal("Point added (" + selection.getPoly().getPointCount() + ").");
        } else if (selection.getMode() == SelectionMode.CONVEX) {
            selection.getConvex().addPoint(pos);
            message = Component.literal("Point added (" + selection.getConvex().getPointCount() + ").");
        } else if (first) {
            selection.getCuboid().setPos1(pos);
            message = Component.literal("Pos1 set to " + formatPos(pos));
        } else {
            selection.getCuboid().setPos2(pos);
            message = Component.literal("Pos2 set to " + formatPos(pos));
        }
        WorldEditNetwork.sendSelection(player, selection);
        player.displayClientMessage(message, true);
    }

    private static String formatPos(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }
}
