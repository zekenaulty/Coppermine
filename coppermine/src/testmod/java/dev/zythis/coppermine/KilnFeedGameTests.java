package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.BLAST_HOUSE;

import com.mojang.logging.LogUtils;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class KilnFeedGameTests {
    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1200)
    public static void kilnBarrelDetourKeepsTheFrontFeedAndManualAccess(GameTestHelper h) {
        var fit = new Retrofit(h);
        var line = fit.line;
        h.startSequence().thenWaitUntil(line::ready).thenExecute(line::connect)
            .thenExecute(line::toggleReceiver).thenExecute(line::batch)
            .thenIdle(40).thenExecute(() -> line.settled(2, 0))
            .thenExecute(fit::bend).thenExecute(fit::annex)
            .thenWaitUntil(fit::ready).thenExecute(fit::fire)
            .thenWaitUntil(fit::fired).thenExecute(() -> line.settled(2, 0))
            .thenExecute(line::handFeed).thenWaitUntil(line::blasting)
            .thenWaitUntil(() -> line.settled(2, 1)).thenExecute(line::toggleReceiver)
            .thenWaitUntil(line::blasting).thenWaitUntil(() -> line.settled(0, 3))
            .thenIdle(60).thenExecute(() -> {
                fit.fired();
                line.settled(0, 3);
                line.collect(3);
            }).thenSucceed();
    }

    private static final class Retrofit {
        final GameTestHelper h;
        final WashBlastGameTests.Line line;
        final WorkshopPlan kiln = WorkshopPlan.of(BLAST_HOUSE, 4, "smeltery");
        final CompoundTag trial = new CompoundTag();

        Retrofit(GameTestHelper h) {
            this.h = h;
            line = new WashBlastGameTests.Line(h);
            for (int d = 4; d <= 7; d++) {
                var floor = line.blast.local(0, 0, d);
                if (line.level.isEmptyBlock(floor)) line.level.setBlockAndUpdate(floor, Blocks.COBBLESTONE.defaultBlockState());
            }
        }

        void bend() {
            var player = line.player;
            var socket = line.blast.local(1, 1, 6);
            var pipe = SolarThermalContent.CONDUIT_ITEM.get();
            var inventory = player.getInventory();
            // The original four placements can earn a Building dividend in the first spare slot.
            int initial = inventory.countItem(pipe);
            h.assertTrue(initial == 0, "expected zero conduits before staging, got " + initial);
            var earlier = inventory.getItem(1).copy();
            int spares = line.stage(new ItemStack(pipe, 2));
            line.aim(line.blast.local(2, 1, 6), socket, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(player.gameMode.destroyBlock(socket) && line.level.isEmptyBlock(socket), "cannot clear barrel socket");
            var drops = line.level.getEntitiesOfClass(ItemEntity.class, new AABB(socket));
            h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(pipe)
                && drops.getFirst().getItem().getCount() == 1, "expected one conduit drop");
            var drop = drops.getFirst();
            // Collect the single construction drop immediately so the spill check stays active.
            drop.setNoPickUpDelay();
            drop.playerTouch(player);
            h.assertTrue(drop.isRemoved() && inventory.countItem(pipe) == 3, "expected two spares and one recovered conduit");

            var parts = inventory.removeItem(spares, 3);
            h.assertTrue(parts.getCount() == 3 && parts.is(pipe) && inventory.countItem(pipe) == 0,
                "expected the three detour conduits together");
            h.assertTrue(ItemStack.matches(earlier, inventory.getItem(1)), "reward lost");
            for (int d = 7; d >= 5; d--) {
                var at = line.blast.local(0, 1, d);
                line.use(line.blast.local(0, 1, d - 1), at.below(), parts);
                h.assertTrue(line.level.getBlockState(at).is(SolarThermalContent.CONDUIT.get())
                    && parts.getCount() == d - 5, "failed to place detour at " + d);
            }
            h.assertTrue(inventory.countItem(pipe) == 0, "unused detour conduits");
            line.use(6, socket.below(), new ItemStack(Items.BARREL));
            h.assertTrue(line.level.getBlockState(socket).is(Blocks.BARREL) && player.getMainHandItem().isEmpty(),
                "metal barrel no longer fits");
        }

        // Stage only the remaining IV cells. Keep the original machines, filters and both conduit ends live.
        void annex() {
            var existing = new HashSet<BlockPos>();
            for (var cell : line.hot.oriented(line.blast)) existing.add(cell.offset());
            for (var cell : kiln.oriented(line.blast)) {
                if (existing.contains(cell.offset())) continue;
                var pos = line.blast.ground().offset(cell.offset());
                if (pos.equals(line.blast.local(1, 1, 6))) continue;
                h.assertTrue(line.blast.bounds().isInside(pos) && line.level.isEmptyBlock(pos), "obstructed IV cell " + pos);
                line.level.setBlockAndUpdate(pos, cell.sample());
            }
        }

        void ready() {
            line.guarded();
            var wait = WorkshopTrial.check(line.level, line.blast, kiln, true);
            h.assertTrue(wait.isEmpty(), "IV not ready " + wait);
            // Three conduits touch the new metal barrel. None should feed it or take its output.
            var socket = line.blast.local(1, 1, 6);
            for (var side : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.WEST}) {
                var pipe = (CopperlineConduitEntity) line.level.getBlockEntity(socket.relative(side));
                var face = pipe.port(ConduitDomain.ITEM, side.getOpposite());
                h.assertFalse(face.insert || face.extract, "active metal barrel port at " + side);
            }
        }

        void fire() {
            var player = line.player;
            var from = line.port(7, 8, Direction.NORTH).port();
            h.assertTrue(from.extract && from.extractFilter.items[0].is(line.iron), "wash extraction changed");
            player.closeContainer();
            h.assertFalse(line.port(6, 5, Direction.SOUTH).port().insert, "blast inlet reopened");
            player.closeContainer();

            line.use(8, line.blast.local(1, 3, 6), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof IntegratedKilnMenu, "kiln controls blocked");
            player.closeContainer();
            WorkshopTrial.arm(line.level, line.blast, kiln, trial);
            h.assertFalse(WorkshopTrial.remaining(line.level, line.blast, kiln, trial).isEmpty(), "stale smelt");
            // A different product makes any crossover with the original iron line visible.
            line.use(8, line.blast.local(1, 4, 6), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof HopperMenu, "charge hopper blocked");
            line.quickMoveSample(Items.SAND);
            player.closeContainer();
            line.use(8, line.blast.local(2, 4, 6), ItemStack.EMPTY);
            h.assertTrue(player.containerMenu instanceof ChestMenu, "fuel barrel blocked");
            line.quickMoveSample(Items.CHARCOAL);
            player.closeContainer();
        }

        void fired() {
            ready();
            var barrel = line.barrel(6);
            h.assertTrue(WorkshopTrial.remaining(line.level, line.blast, kiln, trial).isEmpty()
                && barrel.countItem(Items.GLASS) == 1 && WashBlastGameTests.Line.total(barrel) == 1,
                "expected the separate smelt in the metal barrel");
            line.open(6, 6, ItemStack.EMPTY);
            h.assertTrue(line.player.containerMenu instanceof ChestMenu menu && menu.getContainer() == barrel,
                "metal barrel inaccessible");
            line.player.closeContainer();
            LogUtils.getLogger().info("Kiln feed at {} glass 1, iron held {}, front nuggets {}", h.getTick(),
                line.barrel(9).countItem(line.iron), line.barrel(0).countItem(Items.IRON_NUGGET));
        }
    }
}
