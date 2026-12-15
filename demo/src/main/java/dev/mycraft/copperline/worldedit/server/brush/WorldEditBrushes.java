package dev.mycraft.copperline.worldedit.server.brush;

import dev.mycraft.copperline.worldedit.common.WorldEditItems;
import dev.mycraft.copperline.worldedit.server.WorldEditAccess;
import dev.mycraft.copperline.worldedit.server.WorldEditLimits;
import dev.mycraft.copperline.worldedit.server.command.WorldEditCommandUtil;
import dev.mycraft.copperline.worldedit.server.pattern.BlockMask;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brushes bind to an item type in a player's main hand. Right-clicking with it, at a block or into the distance,
 * strokes the brush on the block in sight. The wand itself never holds a brush: it keeps selecting.
 */
public final class WorldEditBrushes {
    public static final int RANGE = 128;
    private static final int COOLDOWN_TICKS = 4;

    public record Binding(Brush brush, BlockMask mask, String maskText) {
        public String describe() {
            return brush.describe() + (maskText.isEmpty() ? "" : ", only on " + maskText);
        }
    }

    private static final Map<UUID, Map<Item, Binding>> BINDINGS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_STROKE = new ConcurrentHashMap<>();

    private WorldEditBrushes() {
    }

    public static boolean bindable(ItemStack stack) {
        return !stack.isEmpty() && !WorldEditItems.isWand(stack);
    }

    public static void bind(ServerPlayer player, Item item, Brush brush) {
        var held = BINDINGS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        var previous = held.get(item);
        held.put(item, previous == null ? new Binding(brush, BlockMask.ANY, "") : new Binding(brush, previous.mask(), previous.maskText()));
    }

    public static @Nullable Binding binding(ServerPlayer player, Item item) {
        var held = BINDINGS.get(player.getUUID());
        return held == null ? null : held.get(item);
    }

    public static boolean mask(ServerPlayer player, Item item, BlockMask mask, String text) {
        var binding = binding(player, item);
        if (binding == null) return false;
        BINDINGS.get(player.getUUID()).put(item, new Binding(binding.brush(), mask, text));
        return true;
    }

    public static boolean unbind(ServerPlayer player, Item item) {
        var held = BINDINGS.get(player.getUUID());
        return held != null && held.remove(item) != null;
    }

    public static void clearAll() {
        BINDINGS.clear();
        LAST_STROKE.clear();
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (stroke(player, event.getItemStack())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (stroke(player, event.getItemStack())) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
        }
    }

    /** True when the held item carries a brush, whether or not the stroke could be made. */
    static boolean stroke(ServerPlayer player, ItemStack stack) {
        if (!bindable(stack)) return false;
        var binding = binding(player, stack.getItem());
        if (binding == null || !WorldEditAccess.canUse(player)) return false;
        // A click on a block can also arrive as a use of the item; one stroke per click.
        long now = player.serverLevel().getGameTime();
        Long last = LAST_STROKE.get(player.getUUID());
        if (last != null && now - last < COOLDOWN_TICKS) return true;
        LAST_STROKE.put(player.getUUID(), now);
        var target = target(player);
        if (target == null) {
            player.displayClientMessage(Component.literal("No block in range."), true);
            return true;
        }
        strokeAt(player, binding, target);
        return true;
    }

    public static int strokeAt(ServerPlayer player, Binding binding, BlockPos target) {
        var source = player.createCommandSourceStack();
        if (!WorldEditLimits.allow(source, binding.brush().reach(), "The brush")) return 0;
        var operation = binding.brush().apply(player.serverLevel(), target, binding.mask(), player.getRandom());
        WorldEditCommandUtil.recordEdit(player, operation);
        player.displayClientMessage(Component.literal("Brushed " + operation.size() + " blocks."), true);
        return operation.size();
    }

    static @Nullable BlockPos target(ServerPlayer player) {
        HitResult hit = player.pick(RANGE, 1.0F, false);
        return hit.getType() == HitResult.Type.BLOCK ? ((BlockHitResult) hit).getBlockPos() : null;
    }
}
