package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** One recoverable carpet per block, independent of the number of arms or support faces. */
interface CableCover {
    DyeColor cover();
    void setCover(DyeColor color);

    default ItemStack coverStack() {
        return cover() == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.BLOCK.get(
                ResourceLocation.withDefaultNamespace(cover().getName() + "_carpet")));
    }

    static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        var next = Block.byItem(stack.getItem()) instanceof WoolCarpetBlock carpet ? carpet.getColor() : null;
        if ((next == null && !stack.is(Items.SHEARS)) || !(level.getBlockEntity(pos) instanceof CableCover wire))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide || wire.cover() == next) return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !IntegrationContent.mayModify(sp, pos, hand))
            return ItemInteractionResult.FAIL;
        var old = wire.coverStack();
        wire.setCover(next);
        if (next != null) stack.consume(1, player);
        if (!player.isCreative() && !old.isEmpty()) sp.getInventory().placeItemBackInInventory(old);
        return ItemInteractionResult.CONSUME;
    }

    static List<ItemStack> drops(List<ItemStack> original, LootParams.Builder context) {
        var drops = new ArrayList<>(original);
        if (context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CableCover wire
                && wire.cover() != null) drops.add(wire.coverStack());
        return drops;
    }
}
