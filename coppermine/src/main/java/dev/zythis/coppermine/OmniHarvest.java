package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Collect only drops created by a witnessed right-click harvest, including native and Ultimine drops. */
public final class OmniHarvest {
    private static final ThreadLocal<Action> ACTIVE = new ThreadLocal<>();

    private OmniHarvest() {}

    public static Action begin(ServerPlayer player, ItemStack tool, BlockHitResult hit) {
        return new Action(player, tool, hit, null);
    }

    static Action shearing(ServerPlayer player, ItemStack tool, LivingEntity target) {
        // Native shearable entities can drop their products at eye height or above their bounding box.
        return new Action(player, tool, null, target.getBoundingBox().inflate(.5, 1, .5));
    }

    static ItemStack tool(ServerPlayer player) {
        var action = ACTIVE.get();
        return action != null && action.player == player ? action.tool : player.getMainHandItem();
    }

    static boolean collects(ServerPlayer player) {
        var action = ACTIVE.get();
        return action != null && action.player == player && action.collecting;
    }

    static void spawned(EntityJoinLevelEvent event) {
        var action = ACTIVE.get();
        if (action != null && action.collecting && !event.loadedFromDisk()
                && event.getLevel() == action.player.level() && event.getEntity() instanceof ItemEntity item)
            action.drops.add(item);
    }

    /** Crop resets and pot collections teach farming; tree-pot logs teach woodcutting. */
    static boolean creditBlock(ServerPlayer player, BlockPos pos, BlockState state, int value) {
        var action = ACTIVE.get();
        if (action == null || action.player != player || !action.collecting) return true;
        if (!action.positions.add(pos.immutable())) return false;
        var function = state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM)
                || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK)
            ? OmniTool.Function.WOODCUTTING : OmniTool.Function.TILLING;
        action.learn(function, value);
        return true;
    }

    /** Native shears harvest these blocks before the tool's own useOn method can run. */
    public static void shearedBlock(ServerLevel level, BlockPos pos, BlockState before, BlockState after, ServerPlayer player) {
        var action = ACTIVE.get();
        if (action == null || action.player != player || !action.collecting
                || OmniTool.mode(action.tool) != OmniTool.Mode.SMART && OmniTool.mode(action.tool) != OmniTool.Mode.SHEAR
                || !OmniTool.has(action.tool, OmniTool.Function.SHEARING)) return;
        ItemStack product;
        if (before.getBlock() instanceof BeehiveBlock && before.getBlock() == after.getBlock()
                && before.getValue(BeehiveBlock.HONEY_LEVEL) == 5 && after.getValue(BeehiveBlock.HONEY_LEVEL) < 5) {
            product = new ItemStack(Items.HONEYCOMB);
        } else if (before.is(Blocks.PUMPKIN) && after.is(Blocks.CARVED_PUMPKIN)) {
            product = new ItemStack(Items.PUMPKIN_SEEDS);
            action.dropPositions.add(pos.relative(after.getValue(CarvedPumpkinBlock.FACING)));
        } else return;
        if (!action.positions.add(pos.immutable())) return;
        action.learn(OmniTool.Function.SHEARING, 1);
        HarvestSkill.creditShearing(level, pos, before, player, action.tool, product);
    }

    public static final class Action implements AutoCloseable {
        private final Action previous;
        private final ServerPlayer player;
        private final ItemStack tool;
        private final BlockHitResult hit;
        private final AABB target;
        private final boolean collecting;
        private final Set<BlockPos> positions = new HashSet<>(), dropPositions = new HashSet<>();
        private final List<ItemEntity> drops = new ArrayList<>();
        private boolean sheared;

        private Action(ServerPlayer player, ItemStack tool, BlockHitResult hit, AABB target) {
            this.previous = ACTIVE.get();
            this.player = player;
            this.tool = tool;
            this.hit = hit;
            this.target = target;
            // A final successful use may wear the tool out before its drops arrive.
            this.collecting = !(player instanceof FakePlayer) && !player.isCreative()
                && !player.isSpectator() && OmniTool.usable(tool);
            ACTIVE.set(this);
        }

        private void learn(OmniTool.Function function, int value) {
            if (OmniTool.has(tool, function)) OmniTool.grant(tool, function, value, player, player.getRandom());
        }

        void sheared() { sheared = true; }

        private boolean produced(ItemEntity item) {
            if (item.isRemoved() || player.serverLevel().getEntity(item.getId()) != item) return false;
            if (target != null) return sheared && target.contains(item.position());
            var pos = item.blockPosition();
            return positions.contains(pos) || dropPositions.contains(pos)
                // Ultimine emits the whole batch at the clicked face, after resetting all its crops.
                || hit != null && positions.contains(hit.getBlockPos()) && pos.equals(hit.getBlockPos().relative(hit.getDirection()));
        }

        @Override public void close() {
            if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
            if (!collecting) return;
            var produced = drops.stream().filter(this::produced).toList();
            if (target != null && !produced.isEmpty())
                HarvestSkill.creditShearing(player.serverLevel(), produced.getFirst().blockPosition(), Blocks.AIR.defaultBlockState(),
                    player, tool, produced.getFirst().getItem());
            for (var item : produced) {
                var original = item.getItem();
                var left = RewardDelivery.offerToBelt(player, original);
                if (left.getCount() == original.getCount()) continue;
                if (left.isEmpty()) item.discard(); else item.setItem(left);
            }
        }
    }
}
