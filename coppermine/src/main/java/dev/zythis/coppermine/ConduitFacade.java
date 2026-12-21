package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.model.data.ModelProperty;

/**
 * A full-block disguise on a conduit, applied with the Cover Tool. It is appearance, full-block collision and
 * support only: the conduit keeps its block entity, ports, links, channels and networks, and never gains the
 * cover's behaviour, light blocking, blast resistance, redstone or rotation.
 */
public final class ConduitFacade {
    private ConduitFacade() {}

    /** The cover a conduit's baked model draws instead of itself. */
    public static final ModelProperty<BlockState> MODEL = new ModelProperty<>();

    /** The cover on the conduit at this position, or null. Off-thread reads see no cover. */
    public static BlockState at(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit ? conduit.facade() : null;
    }

    /** Ordinary opaque full cubes: no block entities, fluids, cutouts, partial shapes or invisible blocks. */
    public static boolean allowed(BlockState state, BlockGetter level, BlockPos pos) {
        var block = state.getBlock();
        return !(block instanceof EntityBlock) && !(block instanceof CopperlineConduitBlock)
                && block.asItem() != Items.AIR && state.getRenderShape() == RenderShape.MODEL
                && state.getFluidState().isEmpty() && state.isSolidRender(level, pos)
                && Block.isShapeFullBlock(state.getCollisionShape(level, pos));
    }

    /** The cover a block in the other hand would apply, oriented like a placement on the clicked face. */
    static BlockState placement(UseOnContext use, InteractionHand materialHand, ItemStack material) {
        if (!(material.getItem() instanceof BlockItem item)) return null;
        var hit = new BlockHitResult(use.getClickLocation(), use.getClickedFace(), use.getClickedPos(), use.isInside());
        BlockState state = null;
        try {
            state = item.getBlock().getStateForPlacement(new BlockPlaceContext(use.getLevel(), use.getPlayer(), materialHand, material, hit));
        } catch (RuntimeException ignored) {
            // A block whose placement logic needs its own position cannot judge a conduit's. Use its plain state.
        }
        if (state == null || !state.is(item.getBlock())) state = item.getBlock().defaultBlockState();
        return allowed(state, use.getLevel(), use.getClickedPos()) ? state : null;
    }

    static ItemStack stack(BlockState facade) {
        return facade == null ? ItemStack.EMPTY : new ItemStack(facade.getBlock().asItem());
    }

    /** Cover Tool use: apply the other hand's block, swap it for the current cover, or take the cover back. */
    static InteractionResult use(UseOnContext use) {
        var level = use.getLevel(); var pos = use.getClickedPos(); var player = use.getPlayer();
        if (player == null || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)) return InteractionResult.FAIL;
        var toolHand = use.getHand();
        var materialHand = toolHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var material = player.getItemInHand(materialHand);
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !IntegrationContent.mayModify(sp, pos, toolHand)) return InteractionResult.FAIL;
        var old = conduit.facade();
        if (material.isEmpty()) {
            if (old == null) {
                sp.displayClientMessage(Component.translatable("item.coppermine.cover_tool.needs_block"), true);
                return InteractionResult.FAIL;
            }
            conduit.setFacade(null);
            if (!sp.isCreative()) sp.getInventory().placeItemBackInInventory(stack(old));
            sound(sp, pos, old);
            sp.displayClientMessage(Component.translatable("item.coppermine.cover_tool.removed", old.getBlock().getName()), true);
            return InteractionResult.CONSUME;
        }
        var next = placement(use, materialHand, material);
        if (next == null) {
            sp.displayClientMessage(Component.translatable("item.coppermine.cover_tool.unsuitable", material.getHoverName()), true);
            return InteractionResult.FAIL;
        }
        if (next == old) return InteractionResult.CONSUME;
        conduit.setFacade(next);
        if (!sp.isCreative()) {
            material.shrink(1);
            if (old != null) sp.getInventory().placeItemBackInInventory(stack(old));
        }
        use.getItemInHand().hurtAndBreak(1, sp, LivingEntity.getSlotForHand(toolHand));
        sound(sp, pos, next);
        sp.displayClientMessage(Component.translatable("item.coppermine.cover_tool.covered", next.getBlock().getName()), true);
        return InteractionResult.CONSUME;
    }

    private static void sound(ServerPlayer player, BlockPos pos, BlockState block) {
        var sound = block.getSoundType(player.level(), pos, player);
        player.level().playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * .8f);
    }

    /** Breaking or wrenching a covered conduit also returns its cover. */
    static List<ItemStack> drops(List<ItemStack> original, LootParams.Builder context) {
        if (!(context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CopperlineConduitEntity conduit)
                || conduit.facade() == null) return original;
        var drops = new ArrayList<>(original);
        drops.add(stack(conduit.facade()));
        return drops;
    }
}
