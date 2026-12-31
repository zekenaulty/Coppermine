package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Use the same component round trip as vanilla container block items. Fittings, recipes and furnace
 * timers load from block entity data before BlockItem restores inventory slots and the container lock. */
@EventBusSubscriber(modid="coppermine")
public final class PackedWorkshop {
    private PackedWorkshop() {}

    public interface Machine {
        boolean isFactoryDefault();
        boolean canResetMachine();
        void resetMachine(ServerPlayer player);
        default void afterUnpacking() {}
    }

    public static final class WorkshopItem extends BlockItem {
        public WorkshopItem(Block block, Properties properties) { super(block, properties); }

        // Component equality alone would still let two identically configured machines merge.
        @Override public int getMaxStackSize(ItemStack stack) {
            return isPacked(stack) ? 1 : super.getMaxStackSize(stack);
        }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable(isPacked(stack) ? "item.coppermine.workshop.packed" : "item.coppermine.workshop.move")
                    .withStyle(isPacked(stack) ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            if (flag.isAdvanced()) lines.add(Component.translatable("item.coppermine.workshop.reset_hint").withStyle(ChatFormatting.GRAY));
        }
    }

    static boolean isPacked(ItemStack stack) {
        return stack.getItem() instanceof WorkshopItem && !stack.getComponentsPatch().isEmpty();
    }

    private static boolean needsPacking(BlockEntity be, Machine machine, Level level) {
        if (!machine.isFactoryDefault() || !be.components().isEmpty()) return true;
        // Vanilla stores the container name and key outside BlockEntity.components().
        // Preserve attached mod data even when the inventory and workshop settings are at defaults.
        var tag = be.saveCustomOnly(level.registryAccess());
        var attached = tag.getCompound("NeoForgeData").copy();
        attached.remove("VillageProduction"); // A coordinate-bound inspection counter isn't workshop cargo.
        attached.remove(WorkshopTrial.KEY);
        attached.remove("WorkshopTestId");
        WorksCredit.forget(attached); // Who ran this block here doesn't travel with it.
        return tag.contains("CustomName") || tag.contains("Lock") || !attached.isEmpty()
                || !tag.getCompound("neoforge:attachments").isEmpty();
    }

    static List<ItemStack> packDrops(List<ItemStack> drops, LootParams.Builder context) {
        var be = context.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof Machine machine && needsPacking(be, machine, context.getLevel())) {
            for (var stack : drops) if (stack.is(be.getBlockState().getBlock().asItem())) {
                be.saveToItem(stack, context.getLevel().registryAccess());
                WorksCredit.forget(stack);
                break; // one inventory, one recipient, even if another mod adds bonuses
            }
        }
        return drops;
    }

    static void creativeDrop(Level level, BlockPos pos, Player player) {
        if (level.isClientSide || !player.isCreative()) return;
        var be = level.getBlockEntity(pos);
        if (be instanceof Machine machine && needsPacking(be, machine, level)) {
            var item = new ItemStack(be.getBlockState().getBlock());
            be.saveToItem(item, level.registryAccess());
            WorksCredit.forget(item);
            Block.popResource(level, pos, item);
        }
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void crouchReset(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || !event.getEntity().isShiftKeyDown() || event.getUseItem() == TriState.FALSE || event.getUseBlock() == TriState.FALSE) return;
        var level = event.getLevel();
        var pos = event.getPos();
        if (!(level.getBlockEntity(pos) instanceof BaseContainerBlockEntity be) || !(be instanceof Machine machine)) return;
        // Players often build against a workshop with a block or torch in their off hand.
        // Only an actual matching key may stand in for an empty off hand. Lock data may not
        // be synced to the client, so let the server resolve that variant of the gesture.
        var offhand = event.getEntity().getOffhandItem();
        if (!offhand.isEmpty() && level.isClientSide) return;
        LockCode lock = null;
        if (!offhand.isEmpty()) {
            lock = be.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK);
            if (lock.equals(LockCode.NO_LOCK) || !lock.unlocksWith(offhand)) return;
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            if (!player.canInteractWithBlock(pos, 0) || !IntegrationContent.mayModify(player, pos, event.getHand())) {
                hint(player, "denied");
            } else if (!be.isEmpty() || !machine.canResetMachine()) {
                hint(player, "occupied");
            } else {
                var key = lock != null ? lock : be.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK);
                if (!key.unlocksWith(player.getMainHandItem()) && !key.unlocksWith(player.getOffhandItem())) {
                    hint(player, "locked");
                } else if (!needsPacking(be, machine, level)) {
                    hint(player, "already_default");
                } else {
                    machine.resetMachine(player);
                    // Inventory was checked on the server in this same interaction. Return fitted items
                    // before clearing native item components, including a former custom name and lock.
                    be.applyComponentsFromItemStack(new ItemStack(be.getBlockState().getBlock()));
                    be.setChanged();
                    level.invalidateCapabilities(pos);
                    level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), Block.UPDATE_CLIENTS);
                    level.updateNeighbourForOutputSignal(pos, be.getBlockState().getBlock());
                    hint(player, "reset");
                }
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    private static void hint(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.coppermine.workshop." + key), true);
    }
}
