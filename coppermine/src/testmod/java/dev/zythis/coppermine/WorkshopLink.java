package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Two adjacent Tier III shops. Depth starts at the receiving corner and increases toward the supplier. */
abstract class WorkshopLink {
    final GameTestHelper h;
    final ServerLevel level;
    final ServerPlayer player;
    final WorkshopLot destination, source;
    final WorkshopPlan destinationPlan, sourcePlan;
    final int approach;

    WorkshopLink(GameTestHelper h, BlockPos corner, int approach, String name,
                 VillageBlueprint receiver, VillageBlueprint supplier) {
        this.h = h;
        this.approach = approach;
        level = h.getLevel();
        player = VillageBoardGameTests.viewer(level, name);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        destination = WorkshopLot.of(receiver, h.absolutePos(corner), Direction.NORTH);
        source = WorkshopLot.of(supplier, destination.local(0, 0, 9), destination.forward());
        h.assertFalse(destination.bounds().intersects(source.bounds()), "overlapping workshops");
        destinationPlan = WorkshopPlan.of(receiver, 3, "automatic");
        sourcePlan = WorkshopPlan.of(supplier, 3, "automatic");
        WorkshopPortsGameTests.fit(h, destination, destinationPlan);
        WorkshopPortsGameTests.fit(h, source, sourcePlan);
        for (int right = 1; right <= 2; right++) {
            for (int d = approach; d < 9; d++) {
                var ground = destination.local(right, 0, d);
                if (level.isEmptyBlock(ground)) level.setBlockAndUpdate(ground, Blocks.COBBLESTONE.defaultBlockState());
            }
        }
        var area = new AABB(destination.local(-2, 0, 0)).minmax(new AABB(source.local(6, 8, 8)));
        h.onEachTick(() -> h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "spilled stock"));
    }

    PrecisionExtractorEntity funnel(WorkshopLot lot, int depth) {
        return (PrecisionExtractorEntity) level.getBlockEntity(lot.local(1, 1, depth));
    }

    void filter(WorkshopLot lot, Item sample) {
        var outlet = funnel(lot, 1);
        outlet.policy.ghosts[0] = new ItemStack(sample);
        outlet.changed();
    }

    Container barrel(int depth) { return (Container) level.getBlockEntity(destination.local(1, 1, depth)); }

    void open(int stand, int depth, ItemStack hand) {
        use(stand, destination.local(1, 1, depth), hand);
    }

    void use(int stand, BlockPos target, ItemStack hand) {
        use(destination.local(2, 1, stand), target, hand);
    }

    void use(BlockPos feet, BlockPos target, ItemStack hand) {
        var hit = aim(feet, target, hand);
        player.gameMode.useItemOn(player, level, hand, InteractionHand.MAIN_HAND, hit);
    }

    BlockHitResult aim(BlockPos feet, BlockPos target, ItemStack hand) {
        player.setPos(Vec3.atBottomCenterOf(feet));
        player.setItemInHand(InteractionHand.MAIN_HAND, hand);
        var hit = level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(target),
            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        h.assertTrue(level.noCollision(player) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
            && player.canInteractWithBlock(target, 0) && hit.getBlockPos().equals(target),
            "no access from " + feet + " to " + target + " hit " + hit.getBlockPos());
        return hit;
    }

    ConduitMenu port(int stand, int depth, Direction face) {
        open(stand, depth, OmniToolGameTests.fresh());
        h.assertTrue(player.containerMenu instanceof ConduitMenu menu && menu.domain() == ConduitDomain.ITEM
            && menu.clickMenuButton(player, face.ordinal()), "cannot configure " + face);
        return (ConduitMenu) player.containerMenu;
    }

    void layConduits() {
        var pipes = new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 4);
        for (int d = 5; d <= 8; d++) {
            var pos = destination.local(1, 1, d);
            use(d, pos.below(), pipes);
            h.assertTrue(level.getBlockState(pos).is(SolarThermalContent.CONDUIT.get())
                && pipes.getCount() == 8 - d, "cannot lay conduit at depth " + d);
        }
    }

    static int total(Container barrel) {
        int count = 0;
        for (int i = 0; i < barrel.getContainerSize(); i++) count += barrel.getItem(i).getCount();
        return count;
    }
}
