package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.belt.behaviour.DirectBeltInputBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** An inexhaustible mining face. No fluid simulation, replacement tick or air state. */
public final class CobbleforgeBlock extends Block implements EntityBlock {
    CobbleforgeBlock() {
        super(Properties.ofFullCopy(Blocks.COBBLESTONE).lootFrom(() -> Blocks.COBBLESTONE)
                .pushReaction(PushReaction.BLOCK));
    }

    @Override public CobbleforgeEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CobbleforgeEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer server && level.getBlockEntity(pos) instanceof CobbleforgeEntity forge)
            forge.inspect(server);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean harvest, FluidState fluid) {
        // Client prediction also calls this with harvest=false. Complete the stroke on BOTH sides
        // without changing the target. The server still checks the tool and calls playerDestroy once.
        return !player.isCreative() || super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    static void moveDropsOutside(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || event.getDrops().isEmpty()) return;
        // Normal drops originate inside the broken block. Here the solid cube is still present.
        var center = Vec3.atCenterOf(event.getPos());
        var eye = player.getEyePosition().subtract(center);
        var face = Direction.getNearest(eye.x, eye.y, eye.z);
        var exit = center.relative(face, .7);
        for (var drop : event.getDrops()) drop.setPos(exit.x, exit.y - drop.getBbHeight() / 2, exit.z);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".mine").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(getDescriptionId() + ".move").withStyle(ChatFormatting.GRAY));
        CobbleforgeEntity.tooltip(stack, lines);
    }

    /** Called once per completed stationary drill stroke, after Create has paid its normal work cost. */
    public static void drill(ServerLevel level, BlockPos pos, BlockState state) {
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS) || level.restoringBlockSnapshots
                || level.getBlockState(pos) != state || !(level.getBlockEntity(pos) instanceof CobbleforgeEntity forge)) return;
        var below = pos.below();
        var output = new ItemStack(Items.COBBLESTONE, forge.nextDrillYield());
        var belt = BlockEntityBehaviour.get(level, below, DirectBeltInputBehaviour.TYPE);
        if (belt != null) {
            if (!belt.canInsertFromSide(Direction.UP)
                    || !belt.handleInsertion(output.copy(), Direction.UP, true).isEmpty()
                    || !belt.handleInsertion(output, Direction.UP, false).isEmpty()) return;
        } else if (level.getBlockEntity(below) instanceof HopperBlockEntity) {
            var hopper = level.getCapability(Capabilities.ItemHandler.BLOCK, below, Direction.UP);
            if (hopper == null || !ItemHandlerHelper.insertItemStacked(hopper, output, true).isEmpty()
                    || !ItemHandlerHelper.insertItemStacked(hopper, output, false).isEmpty()) return;
        } else if (!looseOutput(level, pos, output)) return;
        forge.drilled();
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
    }

    private static boolean looseOutput(ServerLevel level, BlockPos pos, ItemStack output) {
        // Leave a single stack resting on top, or alongside a downward-facing drill. Never rain items into a shaft.
        var at = landing(level, pos);
        if (at == null) return false;
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(at))) {
            var stack = drop.getItem();
            if (drop.getTarget() != null || !ItemStack.isSameItemSameComponents(stack, output)) continue;
            if (stack.getCount() + output.getCount() > stack.getMaxStackSize()) return false;
            drop.setItem(stack.copyWithCount(stack.getCount() + output.getCount()));
            return true;
        }
        var out = Vec3.atBottomCenterOf(at);
        var drop = new ItemEntity(level, out.x, out.y, out.z, output, 0, 0, 0);
        drop.setDefaultPickUpDelay();
        return level.addFreshEntity(drop);
    }

    private static BlockPos landing(ServerLevel level, BlockPos pos) {
        if (level.isEmptyBlock(pos.above())) return pos.above();
        for (var side : Direction.Plane.HORIZONTAL) {
            var at = pos.relative(side);
            var floor = at.below();
            if (level.hasChunkAt(at) && level.isEmptyBlock(at)
                    && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)) return at;
        }
        return null;
    }
}
