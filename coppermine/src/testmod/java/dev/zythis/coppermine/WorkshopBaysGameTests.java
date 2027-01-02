package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run each annex before and after extending it. Retain the first machine, its receipts and its goods. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopBaysGameTests {
    private static final class Bay {
        final GameTestHelper h;
        final WorkshopLot lot;
        final VillageBlueprint family;
        final CompoundTag ticket = new CompoundTag();
        WorkshopPlan plan;

        Bay(GameTestHelper h, VillageBlueprint family, Direction facing) {
            this.h = h;
            this.family = family;
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(11, 1, 12)), facing);
            install(4);
        }

        BlockEntity at(int r, int y, int d) {
            return h.getLevel().getBlockEntity(lot.local(r, y, d));
        }

        void install(int stage) {
            var level = h.getLevel();
            plan = WorkshopPlan.of(family, stage, WorkshopPlan.specialty(family));
            var cells = plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(cell -> cell.offset().getY())).toList();
            for (var cell : cells) {
                var pos = lot.ground().offset(cell.offset());
                h.assertTrue(lot.bounds().isInside(pos), "annex left its lot at " + pos);
                if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, pos)) continue;
                h.assertTrue(level.getBlockState(pos).isAir(), "upgrade would displace a block at " + pos);
                level.setBlockAndUpdate(pos, cell.sample());
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity drive)
                    h.assertTrue(drive.setSelectedRpm(64), "cannot commission drive at " + pos);
                if (level.getBlockEntity(pos) instanceof HydraulicWashingChamberEntity washer)
                    washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            }
            for (var cell : cells) if (cell.symbol() == 'U') {
                var pos = lot.ground().offset(cell.offset());
                if (level.getBlockState(pos).isAir()) level.setBlockAndUpdate(pos, cell.sample());
            }
        }

        long count(WorkshopPlan.Proof proof) {
            return VillageSchematics.completed(h.getLevel().getBlockEntity(proof.at(lot)), proof.activity());
        }

        void ready() {
            var issue = WorkshopTrial.check(h.getLevel(), lot, plan, true);
            h.assertTrue(issue.isEmpty(), family + " tier " + plan.stage() + " · " + issue);
        }

        void checkEnclosure() {
            if (family != VillageBlueprint.BLAST_HOUSE) return;
            for (var at : BlockPos.betweenClosed(lot.local(-2, 0, 0), lot.local(6, 8, 8))) {
                if (h.getLevel().getFluidState(at).is(FluidTags.LAVA)
                        || h.getLevel().getBlockState(at).is(BlockTags.FIRE))
                    h.fail("exposed heat in tier " + plan.stage() + " at " + at);
            }
        }

        void arm() {
            checkEnclosure();
            if (at(1, 3, 6) instanceof IntegratedKilnEntity kiln) {
                kiln.configure(MachineItemSides.Face.TOP, MachineItemSides.Mode.DISABLED);
                h.assertTrue(WorkshopTrial.check(h.getLevel(), lot, plan, true).contains("kiln intake"),
                    "accepted a disabled charge port");
                kiln.resetSides();
            }
            h.assertTrue(plan.proofs().size() == plan.stage() - 3, "wrong number of annex proofs");
            WorkshopTrial.arm(h.getLevel(), lot, plan, ticket);
            h.assertFalse(WorkshopTrial.remaining(h.getLevel(), lot, plan, ticket).isEmpty(), "credited past work");
        }

        void producing() {
            var issue = WorkshopTrial.check(h.getLevel(), lot, plan, false);
            h.assertTrue(issue.isEmpty(), issue);
            // Two workers may share an activity and a drawer. Each dock must earn its own receipt.
            var pending = WorkshopTrial.remaining(h.getLevel(), lot, plan, ticket);
            h.assertTrue(pending.isEmpty(), family + " tier " + plan.stage() + " " + pending);
        }

        void run(Runnable supplyFirst, Runnable verifyFirst, Runnable supplyBoth, Runnable verifyBoth) {
            h.startSequence().thenWaitUntil(this::ready).thenExecute(this::arm).thenExecute(supplyFirst)
                .thenWaitUntil(this::producing).thenWaitUntil(verifyFirst).thenExecute(this::upgrade)
                .thenWaitUntil(this::ready).thenExecute(this::arm).thenExecute(supplyBoth)
                .thenWaitUntil(this::producing).thenWaitUntil(verifyBoth)
                .thenExecute(() -> WorkshopTrial.clear(h.getLevel(), lot, plan, ticket)).thenSucceed();
        }

        void upgrade() {
            var first = plan.proofs().getFirst();
            var pos = first.at(lot);
            var machine = h.getLevel().getBlockEntity(pos);
            var completed = count(first);
            WorkshopTrial.clear(h.getLevel(), lot, plan, ticket);
            install(5);
            h.assertTrue(plan.proofs().contains(first) && h.getLevel().getBlockEntity(pos) == machine
                && completed > 0 && count(first) == completed, "upgrade replaced the original machine or lost its work");
        }
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void pressSharesItsGoldSheetsWithAnAssemblyDock(GameTestHelper h) {
        shareSheets(h, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts", timeoutTicks = 1200)
    public static void originalPressShiftsStayInPlaceWhenTheAssemblyWorkerJoins(GameTestHelper h) {
        shareSheets(h, true);
    }

    private static void shareSheets(GameTestHelper h, boolean shifted) {
        var bay = new Bay(h, VillageBlueprint.PRESS_HOUSE, Direction.WEST);
        if (shifted) {
            h.getLevel().setBlockAndUpdate(bay.lot.local(2, 3, 2), AllBlocks.GEARSHIFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            h.getLevel().setBlockAndUpdate(bay.lot.local(4, 2, 2), ShiftTransmissionContent.OMNI_SHIFT.get()
                .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        }
        var inner = bay.at(2, 3, 2);
        var outer = bay.at(4, 2, 2);
        var table = (ProjectTableEntity) bay.at(0, 1, 6);
        var press = (ProcessGolemEntity) bay.at(0, 1, 7);
        var sheet = item("create:golden_sheet");
        press.select(new ItemStack(sheet), null);
        bay.run(() -> put(table, "minecraft:gold_ingot", 1), () -> {
            h.assertTrue(table.countItem(sheet) == 1, "no pressed gold sheet in the shared drawer");
        }, () -> {
            h.assertTrue(table == bay.at(0, 1, 6) && table.countItem(sheet) == 1, "lost gold sheet or drawer");
            // The tier IV one-shot order is finished. Reorder for the new trial, as in the guide.
            press.configureProduction(ProductionSettings.NEW_ORDER);
            var assembly = (AssemblyGolemEntity) bay.at(-1, 1, 6);
            h.assertTrue(assembly.applyPlayerTargetSelection(null,
                new ItemStack(item("create:precision_mechanism")), null), "no precision mechanism recipe");
            put(table, "create:cogwheel", 5);
            put(table, "create:large_cogwheel", 5);
            put(table, "minecraft:iron_nugget", 5);
            put(table, "minecraft:gold_ingot", 1);
        }, () -> {
            h.assertTrue(bay.at(2, 3, 2) == inner && bay.at(4, 2, 2) == outer, "replaced the front transmissions");
            // Create can roll a salvage item on the final step. Require a paid, delivered sequence.
            h.assertTrue(table.countItem(Items.GOLD_INGOT) == 0 && table.countItem(AllBlocks.LARGE_COGWHEEL.asItem()) < 5,
                "assembler and press did not consume the shared supply");
        });
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void sharedMillDrivesBothDocksAndLosesItsBonusOnABrokenBranch(GameTestHelper h) {
        var bay = new Bay(h, VillageBlueprint.PRESS_HOUSE, Direction.SOUTH);
        bay.install(5);
        var level = h.getLevel();
        var lot = bay.lot;
        var table = (ProjectTableEntity) bay.at(0, 1, 6);
        var press = (ProcessGolemEntity) bay.at(0, 1, 7);
        var assembly = (AssemblyGolemEntity) bay.at(-1, 1, 6);
        var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
        builder.setGameMode(GameType.SURVIVAL);
        var project = new CompoundTag();
        var id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(builder, bay.family, project, "");
        var record = VillageCommissions.Villages.in(level).workshop(id);
        record.putString("Branch", bay.plan.branch());
        record.putInt("Stage", 5);

        // Only the two shafts at the former mill positions belong to the plan. The owner
        // runs a common drive along the rear and left streets, outside the reserved box.
        var x = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        var z = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        var turn = AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        var branch = lot.local(-2, 1, 9);
        var source = lot.local(-1, 1, 9);
        h.assertFalse(lot.bounds().isInside(branch) || lot.bounds().isInside(source), "external drive claimed space");
        var motor = level.getBlockState(lot.local(-2, 1, 6));
        level.setBlockAndUpdate(lot.local(0, 1, 8), z);
        level.setBlockAndUpdate(lot.local(-2, 1, 6), x);
        level.setBlockAndUpdate(lot.local(0, 1, 9), turn);
        level.setBlockAndUpdate(branch, x);
        level.setBlockAndUpdate(lot.local(-3, 1, 9), turn);
        level.setBlockAndUpdate(lot.local(-3, 1, 8), z);
        level.setBlockAndUpdate(lot.local(-3, 1, 7), z);
        level.setBlockAndUpdate(lot.local(-3, 1, 6), turn);
        level.setBlockAndUpdate(source, motor);
        var mill = (CompactWaterMillEntity) level.getBlockEntity(source);
        h.assertTrue(mill.setSelectedRpm(64), "cannot gear the shared mill");

        class Crew {
            float before;

            void connected() {
                bay.ready();
                var network = mill.getOrCreateNetwork();
                h.assertTrue(press.getOrCreateNetwork() == network && assembly.getOrCreateNetwork() == network
                    && network.sources.size() == 1 && network.sources.containsKey(mill), "docks do not share one mill");
                h.assertTrue(Math.abs(press.workRpm()) == 64 && Math.abs(assembly.workRpm()) == 64
                    && WorkshopSpecialists.active(press) && WorkshopSpecialists.active(assembly), "crew is not at full speed");
            }
        }
        var crew = new Crew();
        var sheet = item("create:golden_sheet");
        h.startSequence().thenWaitUntil(crew::connected).thenExecute(() -> level.setBlockAndUpdate(branch, Blocks.AIR.defaultBlockState()))
            .thenWaitUntil(() -> {
                h.assertTrue(bay.plan.ready(level, lot) && Math.abs(press.workRpm()) == 64 && assembly.workRpm() == 0,
                    "the break should stop only the assembly branch");
                h.assertFalse(WorkshopSpecialists.active(press) || WorkshopSpecialists.active(assembly), "idle branch earned the bonus");
                h.assertTrue(press.workSpeed(Math.abs(press.workRpm()), GolemSkills.Discipline.PRESSING) == 64,
                    "the surviving press kept the crew multiplier");
            }).thenExecute(() -> level.setBlockAndUpdate(branch, x)).thenWaitUntil(crew::connected)
            .thenExecute(() -> {
                bay.arm();
                press.select(new ItemStack(sheet), null);
                put(table, "minecraft:gold_ingot", 1);
            }).thenWaitUntil(() -> h.assertTrue(press.remainingActionWork() > 512, "waiting for a paid press order"))
            .thenExecute(() -> crew.before = press.remainingActionWork()).thenIdle(1)
            .thenExecute(() -> h.assertTrue(crew.before - press.remainingActionWork() == 128, "press did not work at twice 64 RPM"))
            .thenWaitUntil(() -> h.assertTrue(table.countItem(sheet) == 1, "waiting for gold sheet"))
            .thenExecute(() -> {
                h.assertTrue(assembly.applyPlayerTargetSelection(null, new ItemStack(item("create:precision_mechanism")), null),
                    "missing assembly recipe");
                put(table, "create:cogwheel", 5);
                put(table, "create:large_cogwheel", 5);
                put(table, "minecraft:iron_nugget", 5);
            }).thenWaitUntil(() -> h.assertTrue(assembly.stepProgress() > 0, "waiting for the first assembly step"))
            .thenExecute(() -> crew.before = assembly.stepProgress()).thenIdle(1)
            .thenExecute(() -> h.assertTrue(assembly.stepProgress() - crew.before == 128, "assembly did not work at twice 64 RPM"))
            .thenWaitUntil(bay::producing).thenExecute(() -> WorkshopTrial.clear(level, lot, bay.plan, bay.ticket)).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void hotMixerFeedsBrassToTheSecondDock(GameTestHelper h) {
        var bay = new Bay(h, VillageBlueprint.MIX_HOUSE, Direction.NORTH);
        var table = (ProjectTableEntity) bay.at(0, 1, 6);
        var level = h.getLevel();
        var hearth = table.getBlockPos().below();
        if (level.getBlockState(hearth).isAir())
            level.setBlockAndUpdate(hearth, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING));
        BlazeBurnerBlock.tryInsert(level.getBlockState(hearth), level, hearth, new ItemStack(Items.CHARCOAL), false, false, false);
        var mixer = (ProcessGolemEntity) bay.at(0, 1, 7);
        var brass = item("create:brass_ingot");
        var sheet = item("create:brass_sheet");
        mixer.select(new ItemStack(brass), null);
        bay.run(() -> {
            put(table, "minecraft:copper_ingot", 1);
            put(table, "create:zinc_ingot", 1);
        }, () -> {
            h.assertTrue(table.countItem(brass) == 2, "heated mixer did not return brass");
        }, () -> {
            var press = (ProcessGolemEntity) bay.at(-1, 1, 6);
            mixer.configureProduction(ProductionSettings.NEW_ORDER);
            press.select(new ItemStack(sheet), null);
            press.configureProduction(new ProductionSettings(ProductionPolicy.CRAFT_COUNT, 4));
            put(table, "minecraft:copper_ingot", 1);
            put(table, "create:zinc_ingot", 1);
        }, () -> {
            h.assertTrue(table.countItem(sheet) == 4, "press did not receive both brass batches");
        });
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void gardenerSuppliesTheNewArtisanFromTheOriginalTree(GameTestHelper h) {
        var bay = new Bay(h, VillageBlueprint.SAWMILL, Direction.SOUTH);
        var table = (ProjectTableEntity) bay.at(0, 1, 6);
        var tree = (GardenPotEntity) bay.at(1, 1, 7);
        bay.run(() -> {
            h.assertTrue(GardenGameTests.sow(tree, new ItemStack(Items.OAK_SAPLING)), "could not plant oak");
            for (int n = 0; n < 6; n++) tree.boneMeal();
        }, () -> {
            h.assertTrue(table.countItem(Items.OAK_LOG) >= 4, "gardener failed to return the first harvest");
        }, () -> {
            h.assertTrue(tree == bay.at(1, 1, 7) && tree.planted(), "original tree was removed");
            var artisan = (ArtisanGolemEntity) bay.at(-1, 1, 6);
            artisan.select(new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
            for (int n = 0; n < 6; n++) tree.boneMeal();
        }, () -> {
            h.assertTrue(table.countItem(Items.OAK_PLANKS) >= 4, "artisan did not craft from the harvested logs");
        });
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void washHouseAddsAKilnUnderItsWaitingGrain(GameTestHelper h) {
        thermal(h, VillageBlueprint.WASH_HOUSE, Direction.EAST);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void blastHouseAddsWashingAboveTheWorkingKiln(GameTestHelper h) {
        thermal(h, VillageBlueprint.BLAST_HOUSE, Direction.WEST);
    }

    private static void thermal(GameTestHelper h, VillageBlueprint family, Direction facing) {
        var bay = new Bay(h, family, facing);
        boolean washFirst = family == VillageBlueprint.WASH_HOUSE;
        var grain = item("coppermine:washed_iron_grain");
        bay.run(() -> {
            if (washFirst) {
                configureWash(bay);
                var charge = (CopperlineConduitEntity) bay.at(1, 4, 6);
                charge.port(ConduitDomain.ITEM, Direction.UP).control = ConduitPort.Control.NEVER;
                charge.portsChanged();
                wash(bay);
            } else {
                fuel(bay);
                ((HopperBlockEntity) bay.at(1, 4, 6)).setItem(0, new ItemStack(grain));
            }
        }, () -> {
            bay.checkEnclosure();
            h.assertTrue(WorkshopFanDrive.safe(h.getLevel(), bay.lot, family), "starter fan lost its guarded current");
            if (washFirst) {
                var washer = (HydraulicWashingChamberEntity) bay.at(1, 5, 6);
                var out = washer.itemPort(Direction.DOWN).getStackInSlot(0);
                h.assertTrue(out.is(grain) && out.getCount() == 2, "washer did not retain the first grain");
            } else {
                h.assertTrue(((BarrelBlockEntity) bay.at(1, 1, 6)).countItem(Items.IRON_NUGGET) == 1,
                    "kiln did not deliver the original grain");
            }
        }, () -> {
            if (washFirst) {
                configureWash(bay);
                ((BarrelBlockEntity) bay.at(2, 3, 5)).setItem(0, new ItemStack(Items.CHARCOAL, 3));
            }
            wash(bay);
        }, () -> {
            bay.checkEnclosure();
            h.assertTrue(WorkshopFanDrive.safe(h.getLevel(), bay.lot, family), "extension defeated the starter guards");
            var barrel = (BarrelBlockEntity) (washFirst ? bay.at(1, 4, 5) : bay.at(1, 1, 6));
            h.assertTrue(barrel.countItem(Items.IRON_NUGGET) == (washFirst ? 4 : 3), "missing washed and fired metal");
        });
    }

    private static void configureWash(Bay bay) {
        var level = bay.h.getLevel();
        var job = bay.plan.routes().jobs().installed(level, bay.lot, bay.plan.stage()).getFirst();
        for (var target : job.targets()) PressingHouseGameTests.configure(level, target);
    }

    private static void fuel(Bay bay) {
        ((BarrelBlockEntity) bay.at(2, 4, 6)).setItem(0, new ItemStack(Items.CHARCOAL, 3));
    }

    private static void wash(Bay bay) {
        ((BarrelBlockEntity) bay.at(1, 7, 6)).setItem(0, new ItemStack(item("coppermine:iron_fines")));
    }
}
