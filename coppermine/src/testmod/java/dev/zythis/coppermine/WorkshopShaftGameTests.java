package dev.zythis.coppermine;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;

import com.simibubi.create.AllBlocks;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Structural checks use the plan's own rotated cells. Live speed, signal and product checks live with the machines. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopShaftGameTests {
    @GameTest(template = "works_lot", batch = "workshop_shafts")
    public static void shaftFitsTwoOppositePortsWithoutOpeningTheTurnToStraightParts(GameTestHelper h) {
        var level = h.getLevel();
        var plan = WorkshopPlan.of(VillageBlueprint.WASH_HOUSE, 2, "water");
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        for (var facing : Direction.Plane.HORIZONTAL) {
            var cells = plan.plan().oriented(facing);
            var shaft = cells.stream().filter(c -> AllBlocks.SHAFT.has(c.sample())).findFirst().orElseThrow();
            var turn = cells.stream().filter(c -> AllBlocks.GEARBOX.has(c.sample())).findFirst().orElseThrow();
            var exact = new ConstructionPlan.Cell(shaft.offset(), shaft.symbol(), shaft.sample(), shaft.properties());
            for (var axis : Direction.Axis.values()) {
                for (var block : List.of(AllBlocks.GEARSHIFT.get(), ShiftTransmissionContent.INVERTED.get(),
                        AllBlocks.GEARBOX.get(), ShiftTransmissionContent.GEARBOX.get(),
                        ShiftTransmissionContent.INVERTED_GEARBOX.get(), ShiftTransmissionContent.OMNI.get(),
                        ShiftTransmissionContent.OMNI_SHIFT.get())) {
                    var state = block.defaultBlockState().setValue(AXIS, axis);
                    boolean omni = state.is(ShiftTransmissionContent.OMNI.get()) || state.is(ShiftTransmissionContent.OMNI_SHIFT.get());
                    boolean box = !AllBlocks.GEARSHIFT.has(state) && !state.is(ShiftTransmissionContent.INVERTED.get());
                    level.setBlockAndUpdate(pos, state);
                    h.assertTrue(shaft.matches(level, pos) == (omni || (axis == facing.getAxis()) != box),
                        "shaft " + facing + " " + state);
                    h.assertTrue(turn.matches(level, pos) == (omni || box && axis == Direction.Axis.Y),
                        "corner " + facing + " " + state);
                    h.assertFalse(exact.matches(level, pos), "substitution escaped the authored drive");
                }
            }
            for (var gear : CompoundGearboxContent.TIERS) {
                var state = gear.get().defaultBlockState();
                level.setBlockAndUpdate(pos, state.setValue(FACING, facing));
                h.assertFalse(shaft.matches(level, pos), "accepted LOW toward the fan");
                level.setBlockAndUpdate(pos, state.setValue(FACING, facing.getOpposite()));
                h.assertTrue(shaft.matches(level, pos), "lost compound at " + facing);
            }
            level.setBlockAndUpdate(pos, AllBlocks.CLUTCH.getDefaultState().setValue(AXIS, facing.getAxis()));
            h.assertFalse(shaft.matches(level, pos), "a disconnect is not a gearshift");
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts")
    public static void billKeepsTheActualDriveAtEveryTierAndFlagsOnlyTheWrongAxis(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.WASH_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 4)), Direction.SOUTH);
        var pos = lot.local(5, 2, 3);
        var box = ShiftTransmissionContent.INVERTED_GEARBOX.get().defaultBlockState();
        for (var axis : Direction.Axis.values()) {
            var state = box.setValue(AXIS, axis);
            level.setBlockAndUpdate(pos, state);
            var original = level.getBlockEntity(pos);
            for (int tier = 2; tier <= 5; tier++) {
                var plan = WorkshopPlan.of(family, tier, tier == 2 ? "water" : tier == 3 ? "automatic" : "assay");
                var row = WaterMillPlan.survey(level, lot, plan).stream().map(CompoundTag.class::cast)
                    .filter(c -> lot.local(c.getInt("X"), c.getInt("Y"), c.getInt("Z")).equals(pos))
                    .findFirst().orElseThrow();
                h.assertTrue(row.getString("State").equals(axis == Direction.Axis.Z ? "blocked" : "keep")
                    && !row.contains("Item") && !row.contains("ItemKey") && row.getString("Need").contains("south and north")
                    && level.getBlockState(pos).equals(state) && level.getBlockEntity(pos) == original,
                    "changed or billed the drive for tier " + tier + " " + row);
            }
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts", timeoutTicks = 450)
    public static void checkedManualUpgradeCannotBeTakenOrChargedByAConstructionWorker(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.WASH_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(15, 1, 5)), Direction.SOUTH);
        var owner = VillageBoardGameTests.viewer(level, "GearBuilder");
        owner.setGameMode(GameType.SURVIVAL);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        for (var c : family.cells(lot.ground().above(), lot.forward())) level.setBlockAndUpdate(c.pos(), c.sample(false));
        var ticket = new CompoundTag();
        var id = UUID.randomUUID();
        Copperline.child(ticket, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(owner, family, ticket, "");
        var site = VillageCommissions.Villages.in(level).workshop(id);
        var machine = WorkshopPlan.anchor(lot, family);
        owner.setPos(Vec3.atBottomCenterOf(machine.north(2)));
        var offer = MillUpgrade.open(owner, machine);
        h.assertTrue(MillUpgrade.choose(owner, new MillUpgrade.Choice(offer.getUUID("Token"), -1)), "no guide");
        var guide = VillageProjects.upgrade(VillageCommissions.ledger(owner), id);
        var plan = ConstructionPlan.read(level, guide);
        var position = lot.local(5, 2, 3);
        var shift = ShiftTransmissionContent.GEARBOX.get().defaultBlockState().setValue(AXIS, Direction.Axis.X);
        for (var cell : plan.oriented(lot.forward())) {
            var at = lot.ground().offset(cell.offset());
            if (cell.matches(level, at) || cell.symbol() == 'f' || cell.symbol() == 'U') continue;
            level.setBlockAndUpdate(at, at.equals(position) ? shift : at.equals(lot.local(5, 2, 4))
                ? CompoundGearboxContent.TIERS.getFirst().get().defaultBlockState().setValue(FACING, Direction.NORTH)
                : cell.sample());
        }
        level.setBlockAndUpdate(lot.local(5, 1, 5), Blocks.WATER.defaultBlockState());
        var installed = level.getBlockEntity(position);
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        AdvancedWorksGameTests.put(table, "create:shaft", 1);
        var saved = guide.copy();
        var ready = new CompoundTag();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(level, lot, family), "fan not blowing"))
            .thenExecute(() -> {
                // A finished drive needs no Builder. Assigning one spends nothing and keeps the geared-down shaft.
                var job = ConstructionJob.assign(owner, worker, table);
                h.assertTrue(job != null, "refused the owner's upgrade");
                job.advance(owner, worker, table);
                h.assertTrue(table.physicalSupply(new ItemStack(com.simibubi.create.AllBlocks.SHAFT.asItem())) == 1
                    && level.getBlockEntity(position) == installed && site.getInt("Stage") == 1, "builder charged for a finished drive");
                var why = WorkshopCommission.check(owner, lot, WorkshopPlan.of(family, 2, "water"), guide);
                h.assertTrue(why.contains("commissioning plan"), "expected service before Finish " + why);
                var setup = WorkshopService.inspect(owner, id);
                h.assertTrue(setup != null && setup.line.nodes.size() == 2, "missing shaft commissioning");
                for (int i = 0; i < 2; i++)
                    WorkshopActions.run(owner, WorkshopService.inspect(owner, id),
                        new WorkshopActions.Change(BuildingSession.Action.PASTE, i), false);
                h.assertTrue(WorkshopService.inspect(owner, id).ready(), "setup failed");
                saved.merge(guide);
                ready.merge(MillUpgrade.open(owner, machine));
                level.setBlockAndUpdate(position.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            }).thenWaitUntil(() -> h.assertTrue(WorkshopDrive.issue(level, lot, family).contains("Remove signal"),
                "power should reverse the straight gearbox"))
            .thenExecute(() -> {
                h.assertTrue(!MillUpgrade.choose(owner, new MillUpgrade.Choice(ready.getUUID("Token"), 21))
                    && site.getInt("Stage") == 1 && saved.equals(guide), "stale finish accepted or consumed the guide");
                level.removeBlock(position.above(), false);
            }).thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(level, lot, family), "fan did not recover"))
            .thenExecute(() -> {
                var retry = MillUpgrade.open(owner, machine);
                h.assertTrue(MillUpgrade.choose(owner, new MillUpgrade.Choice(retry.getUUID("Token"), 21))
                    && site.getInt("Stage") == 2 && site.getUUID("BuildingId").equals(id)
                    && level.getBlockState(position).equals(shift) && level.getBlockEntity(position) == installed
                    && table.physicalSupply(AllBlocks.SHAFT.asStack()) == 1, "lost the site, shift or supply");
            }).thenSucceed();
    }
}
