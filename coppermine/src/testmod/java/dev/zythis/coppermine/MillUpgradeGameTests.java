package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillUpgradeGameTests {
    private static final VillageBlueprint HAND = VillageBlueprint.MILL_HOUSE;

    private static ServerPlayer builder(GameTestHelper h, WorkshopLot lot) {
        var player = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, 0)));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        return player;
    }

    private static UUID establish(ServerPlayer player, WorkshopLot lot) {
        for (var cell : HAND.cells(lot.ground().above(), lot.forward(), lot.floorMill()))
            player.level().setBlockAndUpdate(cell.pos(), cell.sample(false));
        var id = UUID.randomUUID();
        var project = new CompoundTag();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(player, HAND, project, "");
        return id;
    }

    private static MillUpgrade.Choice action(ServerPlayer player, WorkshopLot lot, int button) {
        var offer = MillUpgrade.open(player, WorkshopPlan.anchor(lot, HAND));
        if (!offer.hasUUID("Token")) throw new AssertionError("no review for " + lot);
        return new MillUpgrade.Choice(offer.getUUID("Token"), button);
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade")
    public static void fourRotationsKeepTheMillAndPriceOnlyUnfinishedWork(GameTestHelper h) {
        surveyRotations(h, false);
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade")
    public static void fourFloorRotationsKeepTheCogAndSwapOnlyTheCrank(GameTestHelper h) {
        surveyRotations(h, true);
    }

    private static void surveyRotations(GameTestHelper h, boolean floorMill) {
        var level = h.getLevel();
        for (var facing : Direction.Plane.HORIZONTAL) {
            var lot = WorkshopLot.of(HAND, h.absolutePos(new BlockPos(11, 1, 12)), facing, floorMill);
            var cells = WaterMillPlan.target(floorMill).oriented(facing);
            h.assertTrue(cells.stream().map(ConstructionPlan.Cell::offset).distinct().count() == cells.size(),
                "upgrade contains conflicting targets");
            for (var cell : cells) {
                var pos = lot.ground().offset(cell.offset());
                h.assertTrue(lot.bounds().isInside(pos), "retrofit left the reservation");
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
            for (var cell : HAND.cells(lot.ground().above(), facing, floorMill)) level.setBlock(cell.pos(), cell.sample(false), 2);
            var floor = lot.local(1, 0, 5);
            level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(lot.local(2, 0, 2), Blocks.BIRCH_PLANKS.defaultBlockState(), 2);
            var before = WaterMillPlan.survey(level, lot);
            int kept = 0, swaps = 0, price = 0;
            for (int i = 0; i < before.size(); i++) {
                var row = before.getCompound(i);
                var cell = cells.get(i);
                var pos = lot.ground().offset(cell.offset());
                switch (row.getString("State")) {
                    case "keep" -> { kept++; continue; }
                    case "swap" -> {
                        swaps++;
                        h.assertTrue(pos.equals(lot.drive(HAND)), "replacing anything except the crank");
                    }
                    case "add" -> {}
                    default -> h.assertTrue(false, "unexpected obstruction at " + pos);
                }
                if (!row.getString("Item").isEmpty()) price++;
                level.setBlock(pos, cell.sample(), 2);
            }
            h.assertTrue(kept > 60 && swaps == 1 && price == (floorMill ? 11 : 13) && WaterMillPlan.ready(level, lot),
                "wrong remaining bill or layout for " + facing + " (" + price + ")");
            h.assertTrue(level.getBlockState(floor).is(Blocks.STONE) && level.getBlockState(lot.local(2, 0, 2)).is(Blocks.BIRCH_PLANKS)
                && AllBlocks.MILLSTONE.has(level.getBlockState(lot.local(1, floorMill ? 1 : 2, 2))), "valid substitute lost");
            h.assertFalse(WorkshopPlan.of(HAND, 2, "water", !floorMill).ready(level, lot), "wrong layout accepted");
            var wheel = level.getBlockState(lot.local(1, 2, 5));
            for (var unsafe : java.util.List.of(Blocks.ICE, Blocks.SPONGE, Blocks.SAND, Blocks.BARREL)) {
                level.setBlock(floor, unsafe.defaultBlockState(), 2);
                h.assertFalse(WaterMillPlan.ready(level, lot), "unsafe trough bottom " + unsafe);
            }
            level.setBlock(floor, Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(lot.local(1, 2, 5), wheel.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                facing.getClockWise()), 2);
            h.assertTrue(WaterMillPlan.survey(level, lot).stream().anyMatch(v -> {
                var row = (CompoundTag) v;
                return row.getString("State").equals("blocked") && row.getString("Item").isEmpty()
                    && row.getString("Have").equals(wheel.getBlock().getDescriptionId());
            }), "misaligned wheel must be corrected without buying another");
            h.assertTrue(wheel.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
                .getAxis() == facing.getAxis(), "wheel axle did not rotate");
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade")
    public static void cancellationRepricesPartialWorkWithoutGrantingOrRemovingAnything(GameTestHelper h) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(HAND, h.absolutePos(new BlockPos(10, 1, 6)), Direction.SOUTH);
        var player = builder(h, lot);
        var other = builder(h, lot);
        var id = establish(player, lot);
        var record = VillageCommissions.Villages.in(level).workshop(id);
        var original = record.copy();
        var stone = lot.local(1, 2, 2);
        var obstacle = lot.local(1, 1, 6);
        level.setBlockAndUpdate(obstacle, Blocks.BARREL.defaultBlockState());
        var barrel = (net.minecraft.world.Container) level.getBlockEntity(obstacle);
        barrel.setItem(0, new ItemStack(Items.DIAMOND, 3));
        var data = MillUpgrade.open(player, stone);
        h.assertTrue(data.getList("Cells", 10).stream().anyMatch(row -> ((CompoundTag)row).getString("State").equals("blocked")),
            "failed to flag an occupied block entity");
        var start = new MillUpgrade.Choice(data.getUUID("Token"), 1);
        h.assertTrue(MillUpgrade.open(other, stone).isEmpty() && !MillUpgrade.choose(other, start), "another player could use the review");
        h.assertTrue(MillUpgrade.choose(player, start) && !MillUpgrade.choose(player, start), "start token was reusable");
        var ledger = VillageCommissions.ledger(player);
        var attempt = ledger.getCompound(MillUpgrade.KEY).getUUID("Copy");
        h.assertTrue(Blueprints.occupied(ledger) && !MillUpgrade.choose(player, action(player, lot, 21)), "unfinished site signed");
        var first = lot.drive(HAND);
        level.setBlockAndUpdate(first, VillageBlueprint.sample('G', false));
        var stale = action(player, lot, -1);
        h.assertTrue(Blueprints.recover(player) == 1 && !Blueprints.occupied(ledger) && !MillUpgrade.choose(player, stale),
            "recover failed to dismiss the old guide");
        h.assertTrue(MillUpgrade.choose(player, action(player, lot, -1)) && !attempt.equals(ledger.getCompound(MillUpgrade.KEY).getUUID("Copy")),
            "reused an old trial");
        var revised = MillUpgrade.open(player, stone);
        h.assertTrue(revised.getList("Cells", 10).stream().noneMatch(row -> ((CompoundTag)row).getString("State").equals("swap")),
            "completed crank replacement charged twice");
        var changed = new MillUpgrade.Choice(revised.getUUID("Token"), 3);
        record.putInt("LayoutVersion", 2);
        h.assertFalse(MillUpgrade.choose(player, changed), "stale layout changed guide");
        record.putInt("LayoutVersion", 1);
        level.removeBlock(stone, false);
        h.assertTrue(Blueprints.recover(player) == 1 && original.equals(record) && level.getBlockEntity(obstacle) == barrel
            && barrel.getItem(0).getCount() == 3 && AllBlocks.COGWHEEL.has(level.getBlockState(first))
            && player.getMainHandItem().is(Items.BOOK), "cancel, obstruction or missing mill lost work");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade", timeoutTicks = 750)
    public static void onlyTheChosenMillAdvancesBesideAnOperatingHandMill(GameTestHelper h) {
        upgradeBesideRaisedMill(h, false);
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade", timeoutTicks = 750)
    public static void floorRetrofitPreservesItsRaisedNeighborAndBothSavedLayouts(GameTestHelper h) {
        upgradeBesideRaisedMill(h, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 750)
    public static void gearedFloorMillKeepsItsCogAndFinishesWithoutWheat(GameTestHelper h) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(HAND, h.absolutePos(new BlockPos(8, 1, 8)), Direction.EAST, true);
        var owner = builder(h, lot);
        establish(owner, lot);
        var stone = WorkshopPlan.anchor(lot, HAND);
        var mill = (MillstoneBlockEntity) level.getBlockEntity(stone);
        var cog = level.getBlockEntity(lot.local(1, 1, 3));
        h.assertTrue(MillUpgrade.choose(owner, action(owner, lot, -1)), "no floor guide");
        for (var cell : WaterMillPlan.target(true).oriented(lot.forward())) {
            var pos = lot.ground().offset(cell.offset());
            if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, pos)) continue;
            if (cell.symbol() == 'w') {
                level.setBlockAndUpdate(pos, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
                ((CompactWaterMillEntity) level.getBlockEntity(pos)).setSelectedRpm(16);
            } else if (cell.symbol() == 'v') level.setBlockAndUpdate(pos, ShiftTransmissionContent.INVERTED_GEARBOX.get()
                .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            else if (cell.symbol() == 's') level.setBlockAndUpdate(pos, CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
            else level.setBlockAndUpdate(pos, cell.sample());
        }
        h.startSequence().thenWaitUntil(() -> {
            var view = MillUpgrade.open(owner, stone);
            h.assertTrue(view.getBoolean("Ready") && Math.abs(mill.getSpeed()) == 32, view.getString("Status"));
        }).thenExecute(() -> {
            h.assertTrue(MillUpgrade.choose(owner, action(owner, lot, 21)) && cog == level.getBlockEntity(lot.local(1, 1, 3))
                && MillUpgrade.registered(level, stone).getInt("Stage") == 2 && VillageSchematics.completed(mill, "grinding") == 0,
                "floor mill needed a receipt or lost the cog");
        }).thenSucceed();
    }

    private static void upgradeBesideRaisedMill(GameTestHelper h, boolean floorMill) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(HAND, h.absolutePos(new BlockPos(8, 1, 8)), Direction.SOUTH, floorMill);
        var next = WorkshopLot.of(HAND, lot.ground().east(9), Direction.SOUTH);
        var owner = builder(h, lot);
        var neighbor = builder(h, next);
        var id = establish(owner, lot);
        var siblingId = establish(owner, next);
        var registry = VillageCommissions.Villages.in(level);
        var expected = registry.workshop(id).copy();
        var untouched = registry.workshop(siblingId).copy();
        var stone = WorkshopPlan.anchor(lot, HAND);
        var mill = (MillstoneBlockEntity) level.getBlockEntity(stone);
        var hand = (MillstoneBlockEntity) level.getBlockEntity(next.local(1, 2, 2));
        var crank = next.drive(HAND);
        var hit = new BlockHitResult(Vec3.atCenterOf(crank), Direction.NORTH, crank, false);
        neighbor.setShiftKeyDown(false);
        neighbor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        hand.inputInv.setStackInSlot(0, new ItemStack(Items.WHEAT, 2));
        h.onEachTick(() -> {
            if (h.getTick() % 4 == 0)
                neighbor.gameMode.useItemOn(neighbor, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        });
        mill.outputInv.setStackInSlot(0, new ItemStack(AllItems.WHEAT_FLOUR.get(), 5));
        int xp = owner.totalExperience;
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(hand.getSpeed() != 0, "hand-driven neighbor stalled"))
            .thenExecute(() -> {
                h.assertTrue(MillUpgrade.choose(owner, action(owner, lot, -1)), "could not select mill");
                var cells = WaterMillPlan.target(floorMill).oriented(lot.forward());
                for (var cell : cells) {
                    var pos = lot.ground().offset(cell.offset());
                    if (cell.symbol() != 'U' && cell.symbol() != 'f' && !cell.matches(level, pos))
                        level.setBlockAndUpdate(pos, cell.sample());
                }
                level.setBlockAndUpdate(lot.local(1, 1, 5), Blocks.WATER.defaultBlockState());
            })
            .thenWaitUntil(() -> h.assertTrue(WaterMillPlan.ready(level, lot) && MillTrial.powered(mill, lot),
                "water failed to reach the original millstone"))
            .thenExecute(() -> {
                h.assertTrue(level.getBlockEntity(stone) == mill && mill.outputInv.getStackInSlot(0).getCount() == 5
                    && MillUpgrade.open(owner, stone).getBoolean("Ready"), "existing flour lost or blocked completion");
                var attempt = VillageCommissions.ledger(owner).getCompound(MillUpgrade.KEY).getUUID("Copy");
                h.assertFalse(MillTrial.armed(mill, lot, attempt), "new guide armed a trial");
                MillTrial.arm(mill, lot, attempt);
                h.assertFalse(MillTrial.proven(mill, lot, attempt), "old flour counted as a fresh sample");
                mill.inputInv.setStackInSlot(0, new ItemStack(Items.WHEAT));
            })
            .thenWaitUntil(() -> h.assertTrue(VillageSchematics.completed(hand, "grinding") == 2
                && VillageSchematics.completed(mill, "grinding") == 1, "both mills must actually finish"))
            .thenExecute(() -> {
                var finish = action(owner, lot, 21);
                var wall = lot.local(1, 1, 6);
                level.removeBlock(wall, false);
                h.assertFalse(MillUpgrade.choose(owner, finish), "old review ignored damage");
                level.setBlockAndUpdate(wall, Blocks.STONE_BRICKS.defaultBlockState());
                neighbor.setPos(owner.position());
                neighbor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
                var valid = action(owner, lot, 21);
                h.assertTrue(MillUpgrade.open(neighbor, stone).isEmpty() && !MillUpgrade.choose(neighbor, valid)
                    && MillUpgrade.choose(owner, valid) && !MillUpgrade.choose(owner, valid), "finish was not owner-only and once");
                expected.putInt("Stage", 2);
                expected.putString("Branch", "water");
                var reloaded = VillageCommissions.Villages.load(registry.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
                h.assertTrue(expected.equals(reloaded.workshop(id)) && untouched.equals(reloaded.workshop(siblingId))
                    && AllBlocks.HAND_CRANK.has(level.getBlockState(crank)) && level.getBlockEntity(stone) == mill
                    && mill.outputInv.getStackInSlot(0).getCount() > 5 && hand.outputInv.getStackInSlot(0).is(AllItems.WHEAT_FLOUR.get())
                    && owner.totalExperience == xp && !Blueprints.occupied(VillageCommissions.ledger(owner))
                    && MillUpgrade.open(owner, stone).getInt("Stage") == 3, "identity, goods, sibling or payout changed");
            }).thenSucceed();
    }
}
