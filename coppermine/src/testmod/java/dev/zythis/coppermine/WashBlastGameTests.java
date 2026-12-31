package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.BLAST_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.WASH_HOUSE;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashBlastGameTests {
    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1500)
    public static void washCollectionFeedsLooseIronToGuardedBlastHouse(GameTestHelper h) {
        var line = new Line(h);
        h.startSequence().thenWaitUntil(line::ready).thenExecute(line::connect)
            .thenExecute(line::batch).thenWaitUntil(line::blasting).thenWaitUntil(() -> line.settled(0, 2))
            .thenExecute(line::toggleReceiver).thenExecute(line::batch)
            .thenIdle(60).thenExecute(() -> line.settled(2, 2))
            .thenExecute(line::toggleReceiver).thenWaitUntil(line::blasting)
            .thenWaitUntil(() -> line.settled(0, 4)).thenIdle(60).thenExecute(() -> line.settled(0, 4))
            .thenExecute(line::collect).thenExecute(line::handFeed).thenWaitUntil(line::blasting)
            .thenWaitUntil(() -> line.settled(0, 1)).thenIdle(40).thenExecute(() -> {
                line.settled(0, 1);
                h.assertTrue(line.player.getInventory().countItem(Items.IRON_NUGGET) == 4, "collected nuggets changed");
            }).thenSucceed();
    }

    static final class Line {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final WorkshopLot blast, wash;
        final WorkshopPlan hot = WorkshopPlan.of(BLAST_HOUSE, 3, "automatic");
        final WorkshopPlan wet = WorkshopPlan.of(WASH_HOUSE, 3, "automatic");
        final Item iron = OreAssayMachineGameTests.grain("iron");
        final Item copper = OreAssayMachineGameTests.grain("copper");
        final int approach;
        boolean connected;

        Line(GameTestHelper h) {
            this(h, new BlockPos(10, 1, 21), -2);
        }

        Line(GameTestHelper h, BlockPos corner, int approach) {
            this.approach = approach;
            this.h = h;
            level = h.getLevel();
            player = VillageBoardGameTests.viewer(level, "GrainRunner");
            player.setGameMode(GameType.SURVIVAL);
            player.setShiftKeyDown(false);
            blast = WorkshopLot.of(BLAST_HOUSE, h.absolutePos(corner), Direction.NORTH);
            wash = WorkshopLot.of(WASH_HOUSE, blast.local(0, 0, 9), blast.forward());
            h.assertFalse(blast.bounds().intersects(wash.bounds()), "overlapping workshops");
            // Stage the finished drawings, level approach and ordinary Tier III sample filters.
            WorkshopPortsGameTests.fit(h, blast, hot);
            WorkshopPortsGameTests.fit(h, wash, wet);
            for (int right = 1; right <= 2; right++) {
                for (int d = approach; d < 9; d++) {
                    var ground = blast.local(right, 0, d);
                    if (level.isEmptyBlock(ground)) level.setBlockAndUpdate(ground, Blocks.COBBLESTONE.defaultBlockState());
                }
            }
            filter(wash, iron);
            filter(blast, Items.GLASS);
            var area = new AABB(blast.local(-2, 0, 0)).minmax(new AABB(wash.local(6, 8, 8)));
            h.onEachTick(() -> {
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "spilled stock");
                if (!connected) return;
                h.assertTrue(barrel(9).getItem(0).is(copper) && barrel(9).countItem(copper) == 1, "unrelated grain moved");
                if (!onDepot().isEmpty()) guarded();
            });
        }

        PrecisionExtractorEntity funnel(WorkshopLot lot, int depth) {
            return (PrecisionExtractorEntity) level.getBlockEntity(lot.local(1, 1, depth));
        }

        void filter(WorkshopLot lot, Item sample) {
            var outlet = funnel(lot, 1);
            outlet.policy.ghosts[0] = new ItemStack(sample);
            outlet.changed();
        }

        Container barrel(int depth) { return (Container) level.getBlockEntity(blast.local(1, 1, depth)); }
        ItemStack onDepot() { return ((DepotBlockEntity) level.getBlockEntity(blast.local(1, 1, 2))).getHeldItem(); }

        void ready() {
            h.assertTrue(WorkshopTrial.check(level, blast, hot, true).isEmpty()
                && WorkshopTrial.check(level, wash, wet, true).isEmpty(), "waiting for both Tier III lines");
            guarded();
        }

        void guarded() {
            h.assertTrue(WorkshopFanDrive.safe(level, blast, BLAST_HOUSE)
                && WorkshopFanDrive.safe(level, wash, WASH_HOUSE), "lost guarded blast or wash current");
        }

        // Depth from the blast corner. The wash collection barrel is at depth nine.
        void open(int stand, int depth, ItemStack hand) {
            use(stand, blast.local(1, 1, depth), hand);
        }

        void use(int stand, BlockPos target, ItemStack hand) {
            use(blast.local(2, 1, stand), target, hand);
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

        void connect() {
            open(1, 1, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof PrecisionMenu menu && menu.editable(player)
                && menu.extractor == funnel(blast, 1), "cannot reach blast outlet");
            // Supply the ghost directly, without putting an extra nugget in the player's inventory.
            filter(blast, Items.IRON_NUGGET);
            player.closeContainer();
            var pipes = new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 4);
            for (int d = 5; d <= 8; d++) {
                var pos = blast.local(1, 1, d);
                use(d, pos.below(), pipes);
                h.assertTrue(level.getBlockState(pos).is(SolarThermalContent.CONDUIT.get())
                    && pipes.getCount() == 8 - d, "cannot lay conduit at depth " + d);
            }
            var from = port(7, 8, Direction.NORTH);
            h.assertTrue(from.clickMenuButton(player, ConduitMenu.FILTER_SIDE)
                && from.setGhost(0, new ItemStack(iron), FluidStack.EMPTY)
                && from.clickMenuButton(player, ConduitMenu.EXTRACT), "cannot filter wash extraction");
            player.closeContainer();
            toggleReceiver();
            barrel(9).setItem(0, new ItemStack(copper));
            connected = true;
        }

        void toggleReceiver() {
            var to = port(6, 5, Direction.SOUTH);
            h.assertTrue(to.clickMenuButton(player, ConduitMenu.INSERT), "cannot switch blast supply");
            player.closeContainer();
        }

        void batch() {
            // Start at wash collection. No upstream processing or intervening hand transfer.
            h.assertTrue(barrel(9).getItem(1).isEmpty(), "previous delivery outstanding");
            barrel(9).setItem(1, new ItemStack(iron, 2));
        }

        void blasting() {
            guarded();
            h.assertTrue(onDepot().is(iron), "waiting for loose grain under hood, got " + onDepot());
            LogUtils.getLogger().info("Wash to blast at {} under hood {}", h.getTick(), onDepot());
        }

        void settled(int waiting, int nuggets) {
            guarded();
            h.assertTrue(hot.ready(level, blast) && wet.ready(level, wash), "layout changed");
            var source = barrel(9);
            h.assertTrue(source.countItem(copper) == 1 && source.countItem(iron) == waiting
                && total(source) == 1 + waiting, "wrong wash stock " + total(source));
            h.assertTrue(barrel(4).isEmpty() && funnel(blast, 3).buffered() == 0 && onDepot().isEmpty()
                && funnel(blast, 1).buffered() == 0 && barrel(0).countItem(Items.IRON_NUGGET) == nuggets
                && total(barrel(0)) == nuggets, "waiting for " + nuggets + " nuggets, got " + total(barrel(0)) + ", Depot " + onDepot());
            LogUtils.getLogger().info("Wash to blast at {} copper 1, loose iron {}, finished nuggets {}", h.getTick(), waiting, nuggets);
        }

        static int total(Container barrel) {
            int count = 0;
            for (int i = 0; i < barrel.getContainerSize(); i++) count += barrel.getItem(i).getCount();
            return count;
        }

        void collect() { collect(4); }

        void collect(int expected) {
            open(9, 9, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(9), "wash barrel blocked");
            player.closeContainer();
            open(approach, 0, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(0), "blast collection blocked");
            player.containerMenu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(barrel(0).isEmpty() && player.getInventory().countItem(Items.IRON_NUGGET) == expected, "wrong collection");
            player.closeContainer();
        }

        void handFeed() {
            // One extra, separately staged loose grain for the manual control.
            h.assertTrue(player.getInventory().getItem(9).isEmpty(), "manual sample slot occupied");
            player.getInventory().setItem(9, new ItemStack(iron));
            open(5, 4, ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel(4), "blast feed blocked");
            player.containerMenu.clicked(27, 0, ClickType.QUICK_MOVE, player);
            h.assertTrue(player.getInventory().countItem(iron) == 0 && barrel(4).countItem(iron) == 1, "hand feed failed");
            player.closeContainer();
        }
    }
}
