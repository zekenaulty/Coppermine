package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopDriveChoiceGameTests {
    private static WorkshopPlan hall() { return WorkshopPlan.of(VillageBlueprint.SAWMILL, 5, "timber"); }

    private static CompoundTag row(Iterable<Tag> cells, int right, int depth) {
        for (var t : cells) {
            var c = (CompoundTag) t;
            if (c.getInt("X") == right && c.getInt("Y") == (right == 5 ? 2 : 1) && c.getInt("Z") == depth) return c;
        }
        throw new AssertionError("missing drive row " + right + "/" + depth);
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices")
    public static void strictDrawingIsLocalAndRotates(GameTestHelper h) {
        var base = hall();
        var level = h.getLevel();
        var quote = WorkshopDriveChoices.quote(level, null, base, "CFH");
        var drawing = quote.selection().apply(base);
        var saved = new CompoundTag();
        quote.selection().save(saved);
        var decoded = WorkshopDriveChoices.read(base, saved.copy(), true);
        h.assertTrue(quote.selection().equals(decoded), "print settings did not round trip");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var lot = WorkshopLot.of(VillageBlueprint.SAWMILL, BlockPos.ZERO, facing);
            var original = base.oriented(lot);
            var cells = drawing.oriented(lot);
            var rows = WaterMillPlan.survey(level, lot, drawing.plan(), drawing, true);
            for (var fit : decoded.fits()) {
                var hub = fit.at(lot);
                var part = cells.stream().filter(c -> c.offset().equals(hub)).findFirst().orElseThrow();
                h.assertTrue(part.sample().is(fit.preset().block()) && part.alternatives().isEmpty()
                    && part.sample().getValue(BlockStateProperties.HORIZONTAL_AXIS) == fit.line().axis(lot), "wrong part " + part);
                var bill = row(rows, -fit.line().hub().getX(), fit.line().hub().getZ());
                h.assertTrue(bill.getString("ItemKey").equals(part.sample().getBlock().getDescriptionId()), "wrong price " + bill);
                var stack = fit.prepared(lot, new ItemStack(part.sample().getBlock()));
                h.assertTrue(CompactWaterMillEntity.carriedRpm(stack) == fit.preset().rpm
                    && CompactWaterMillEntity.carriedReverse(stack) == (fit.line().wheel()
                    && (facing == Direction.NORTH || facing == Direction.EAST)), "unsafe preset " + facing);
            }
            h.assertTrue(original == hall().oriented(lot) && original.stream().anyMatch(c -> c.symbol() == 'w')
                && cells.stream().noneMatch(c -> c.symbol() == 'w' || c.symbol() == 'U'), "print polluted other sites");
        }
        h.assertTrue(WorkshopDriveChoices.quote(level, null, base, "CCF") == null
            && WorkshopDriveChoices.quote(level, null, base, "CC") == null, "overload or missing line accepted");
        var noFront = saved.copy();
        noFront.getList(WorkshopDriveChoices.KEY, Tag.TAG_COMPOUND).remove(0);
        h.assertTrue(WorkshopDriveChoices.read(base, noFront, true) == null, "lost front changed the order to a wheel");
        var stock = new CompoundTag();
        var wheel = WorkshopDriveChoices.quote(level, null, base, "KCC");
        wheel.selection().save(stock);
        h.assertTrue(wheel.selection().equals(WorkshopDriveChoices.read(base, stock, true)), "stock wheel rejected");
        var entries = saved.getList(WorkshopDriveChoices.KEY, Tag.TAG_COMPOUND);
        entries.remove(2);
        h.assertTrue(WorkshopDriveChoices.read(base, saved, true) == null, "damaged print substituted stock drive");
        entries.add(entries.getCompound(0).copy());
        h.assertTrue(WorkshopDriveChoices.read(base, saved, true) == null, "duplicate hub accepted");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 500)
    public static void netBillAndStaleHub(GameTestHelper h) {
        var yard = new SawmillStockGameTests.Yard(h);
        yard.install(4);
        var level = yard.level;
        var lot = yard.lot;
        var hub = lot.local(5, 2, 2);
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            var keep = WorkshopDriveChoices.quote(level, lot, hall(), "");
            h.assertTrue(keep.codes().equals("KKC"), "default spent on a working hub");
            var selected = WorkshopDriveChoices.quote(level, lot, hall(), "CKH");
            h.assertTrue(selected != null, "missing earned option");
            var fit = selected.selection().at(lot, hub);
            var plan = selected.selection().apply(hall());
            var survey = WaterMillPlan.survey(level, lot, plan);
            var saw = row(survey, 5, 2);
            var gardener = row(survey, 0, 8);
            var artisan = row(survey, -2, 6);
            h.assertTrue(saw.getString("State").equals("swap") && saw.contains("Item")
                && gardener.getString("State").equals("keep") && !gardener.contains("Item")
                && artisan.getString("State").equals("add") && artisan.contains("Item"), "net bill " + survey);
            h.assertTrue(fit.swap(level, lot) && fit.recovered(level, lot).is(AllBlocks.WATER_WHEEL.asItem())
                && plan.issue(level, lot).contains(hub.toShortString()), "missed swap accepted");
            var outside = lot.local(6, 2, 2);
            var previous = level.getBlockState(outside);
            h.assertTrue(fit.installable(level, lot), "intended wheel not replaceable");
            level.setBlockAndUpdate(outside, AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, fit.line().axis(lot)));
            h.assertFalse(fit.installable(level, lot), "new outside shaft coupled to sealed drive");
            level.setBlockAndUpdate(outside, previous);
            var fallback = selected.selection().keep(level, lot, hall());
            h.assertTrue(fallback != null && fallback.fit().equals(fit), "missed wheel swap lacked Keep");
            var remaining = selected.selection().retaining(fallback);
            h.assertTrue(remaining.at(lot, hub) == null && remaining.at(lot, lot.local(-2, 1, 6)) != null
                && AllBlocks.WATER_WHEEL.has(level.getBlockState(hub)), "Keep lost the Artisan or touched the wheel");
            level.setBlockAndUpdate(hub, WaterMillContent.INDUSTRIAL_COMPACT.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
            h.assertFalse(fit.swap(level, lot) || fallback.equals(selected.selection().keep(level, lot, hall())),
                "changed part still replaceable or accepted for a stale Keep");
            h.assertTrue(WorkshopDriveChoices.quote(level, lot, hall(), "CKH") == null, "downgrade offered");
            checkCredits(yard, remaining);
            checkRecovery(yard);
        }).thenSucceed();
    }

    private static void checkCredits(SawmillStockGameTests.Yard yard, WorkshopDriveChoices remaining) {
        var h = yard.h;
        var level = yard.level;
        var lot = yard.lot;
        var hub = lot.local(5, 2, 2);
        // A credited hub can go missing between quoting and a Builder resuming after reload.
        var saved = new CompoundTag();
        WorkshopDriveChoices.quote(level, lot, hall(), "KFC").selection().save(saved);
        var retune = WorkshopDriveChoices.read(hall(), saved.copy(), false);
        var retained = new CompoundTag();
        remaining.save(retained);
        var keepAgain = WorkshopDriveChoices.read(hall(), retained.copy(), false);
        var position = lot.local(0, 1, 8);
        level.removeBlock(position, false);
        level.removeBlock(hub, false);
        var free = row(WaterMillPlan.survey(level, lot, retune.apply(hall())), 0, 8);
        var keepBill = WaterMillPlan.survey(level, lot, keepAgain.apply(hall()));
        var back = row(keepBill, 5, 2);
        var other = row(keepBill, 0, 8);
        var tune = retune.at(lot, position);
        h.assertTrue(!tune.installable(level, lot) && List.of(free, back, other).stream()
            .allMatch(r -> r.getString("State").equals("blocked") && !r.contains("Item")),
            "lost credit after reload · install=" + tune.installable(level, lot) + " free=" + free.getString("Item")
                + " recovered=" + back.getString("Item") + " keep=" + other.getString("Item"));
        h.assertTrue(row(keepBill, -2, 6).contains("Item"), "lost the separately ordered Artisan motor");
    }

    private static void checkRecovery(SawmillStockGameTests.Yard yard) {
        var h = yard.h;
        var level = yard.level;
        var lot = yard.lot;
        // Return the actual item that occupied the socket, including its name and gearing.
        var socket = lot.local(-2, 1, 6);
        var old = new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());
        old.set(DataComponents.CUSTOM_NAME, Component.literal("Grove"));
        old.set(MillGearing.OUTPUT_RPM.get(), 128);
        old.set(MillGearing.REVERSED.get(), true);
        level.setBlockAndUpdate(socket, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
        var mill = (CompactWaterMillEntity) level.getBlockEntity(socket);
        mill.applyComponentsFromItemStack(old);
        var quoted = WorkshopDriveChoices.quote(level, lot, hall(), "KCH").selection().at(lot, socket);
        var backPart = quoted.recovered(level, lot);
        h.assertTrue(quoted.swap(level, lot) && backPart.getCount() == 1
            && ItemStack.isSameItemSameComponents(old, backPart), "lost components · actual "
                + backPart.getComponentsPatch() + " carried " + mill.collectComponents());
    }

    private static CompoundTag preview(SawmillStockGameTests.Yard yard) {
        var site = CompletedBuilding.find(yard.level, yard.building);
        var p = yard.owner;
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        p.setPos(Vec3.atBottomCenterOf(site.ground().above().north()));
        var door = new BuildingSession.Door(BuildingSession.Kind.MACHINE, site.machine(),
            yard.level.dimension().location().toString(), "");
        var view = BuildingSession.overview(p, door, site, 0, "");
        return BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PREVIEW,
            view.getUUID("Session"), 5, "timber"));
    }

    private static CompoundTag review(SawmillStockGameTests.Yard yard, CompoundTag preview, String codes) {
        return BuildingSession.act(yard.owner, new BuildingSession.Request(BuildingSession.Action.DRIVES,
            preview.getUUID("Estimate"), 0, codes));
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 600)
    public static void previewsRecheckTheDoorAndEachLine(GameTestHelper h) {
        var yard = new SawmillStockGameTests.Yard(h);
        yard.install(4);
        var hub = yard.lot.local(5, 2, 2);
        var cogEnd = yard.lot.local(2, 2, 2);
        var fit = WorkshopDriveChoices.quote(yard.level, null, hall(), "CCC").selection().at(yard.lot, hub);
        var saw = (SawBlockEntity) yard.at(1, 2);
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            yard.commission();
            var view = preview(yard);
            h.assertTrue(view.hasUUID("Estimate") && view.getString("DriveCodes").equals("KKC"), "no drive quote");
            var proposed = review(yard, view, "CKH");
            h.assertTrue(proposed.hasUUID("Estimate") && proposed.getString("DriveCodes").equals("CKH")
                && proposed.getBoolean("CanOrder") && !proposed.getBoolean("Refit"), "missing revised bill");
            h.assertTrue(review(yard, view, "FFH").isEmpty(), "consumed estimate still accepted");
            var gardener = (CompactWaterMillEntity) yard.at(0, 8);
            var pos = yard.lot.local(0, 1, 8);
            var gear = WorkshopDriveChoices.quote(yard.level, yard.lot, hall(), "KFC").selection().at(yard.lot, pos);
            h.assertTrue(gear.tune(yard.level, yard.lot) && gardener.selectedRpm() == 256
                && gardener == yard.at(0, 8) && !gear.swap(yard.level, yard.lot), "gear needed a new part");
            gardener.setSelectedRpm(128);
            h.assertFalse(gear.tune(yard.level, yard.lot), "stale gear overwrote a later setting");
            var changed = review(yard, proposed, "FFH");
            h.assertFalse(changed.hasUUID("Estimate"), "quote survived a different Gardener setting");
            var next = preview(yard);
            yard.owner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(review(yard, next, "FFH").isEmpty(), "lost door authority");
            h.assertTrue(gardener.selectedRpm() == 128 && VillageProjects.upgrade(VillageCommissions.ledger(yard.owner),
                yard.building).isEmpty(), "preview altered the build");

            checkReadOnlyBoard(yard, preview(yard));

            // An empty socket can still have a live drive at the other end of the shaft.
            yard.level.removeBlock(hub, false);
        }).thenWaitUntil(() -> h.assertTrue(saw.getSpeed() == 0, "wheel still powering the saw")).thenExecute(() -> {
            h.assertTrue(fit.installable(yard.level, yard.lot), "idle train refused a new motor");
            OreAssayMachineGameTests.motor(yard.level, cogEnd, Direction.WEST).generatedSpeed.setValue(32);
        }).thenWaitUntil(() -> h.assertTrue(Math.abs(saw.getSpeed()) == 32, "backup drive never reached the saw"))
        .thenExecute(() -> {
            var blocked = preview(yard);
            h.assertTrue(!blocked.hasUUID("Estimate") && blocked.getString("Status").contains("other motors"),
                "offered a stock wheel on a powered train");
            h.assertTrue(yard.level.isEmptyBlock(hub) && !fit.installable(yard.level, yard.lot)
                && WorkshopDriveChoices.quote(yard.level, yard.lot, hall(), "CKC") == null,
                "offered a second drive on a live saw at " + saw.getSpeed() + " RPM");
            yard.level.removeBlock(cogEnd, false);
        }).thenWaitUntil(() -> h.assertTrue(saw.getSpeed() == 0 && fit.installable(yard.level, yard.lot),
            "cleared train did not recover")).thenExecute(() -> {
            h.assertTrue(preview(yard).hasUUID("Estimate"), "no new quote after the backup stopped");
        }).thenSucceed();
    }

    // A board can see a loaded shop without granting the machine's reach or the prior quote.
    private static void checkReadOnlyBoard(SawmillStockGameTests.Yard yard, CompoundTag local) {
        var p = yard.owner;
        var site = CompletedBuilding.find(yard.level, yard.building);
        var visitor = VillageBoardGameTests.viewer(yard.level, "Visitor");
        visitor.setPos(p.position());
        visitor.setItemInHand(InteractionHand.MAIN_HAND, p.getMainHandItem().copy());
        yard.h.assertTrue(BuildingSession.act(visitor, startRequest(local)).isEmpty()
            && VillageProjects.upgrade(VillageCommissions.ledger(visitor), yard.building).isEmpty(), "borrowed quote");

        var board = yard.h.absolutePos(new BlockPos(3, 2, 4));
        yard.level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(board.north()));
        var door = new BuildingSession.Door(BuildingSession.Kind.BOARD, board,
            yard.level.dimension().location().toString(), VillageCommissions.settlementAt(yard.level, board));
        var view = BuildingSession.overview(p, door, site, 0, "");
        var bill = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PREVIEW,
            view.getUUID("Session"), 5, "timber"));
        yard.h.assertTrue(bill.getBoolean("ReadOnly") && !bill.getBoolean("FullBill") && bill.contains("Cells")
            && !bill.hasUUID("Estimate") && !bill.contains("Drives"), "remote board offered an editable drive bill");
        yard.h.assertTrue(BuildingSession.act(p, startRequest(local)).isEmpty()
            && VillageProjects.upgrade(VillageCommissions.ledger(p), yard.building).isEmpty(), "old order escaped its site");
    }

    // Physical controls, with machinery staged. Exercise real orders, recipes, extraction and receipt.
    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 2400)
    public static void wheelAndCrew(GameTestHelper h) { deliver(h, false, false); }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 2400)
    public static void sealedAndCrew(GameTestHelper h) { deliver(h, true, false); }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 2400)
    public static void sealedAndSlowExit(GameTestHelper h) { deliver(h, true, true); }

    private static void deliver(GameTestHelper h, boolean sealed, boolean slow) {
        var yard = new SawmillStockGameTests.Yard(h);
        yard.install(5);
        var level = yard.level;
        var sequence = h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            if (!sealed) return;
            var quote = WorkshopDriveChoices.quote(level, yard.lot, hall(), "CKK");
            var fit = quote.selection().fits().getFirst();
            var pos = fit.at(yard.lot);
            var stack = fit.prepared(yard.lot, new ItemStack(fit.preset().block()));
            level.removeBlock(pos, false);
            level.setBlockAndUpdate(pos, fit.cell().sample());
            level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
            yard.plan = quote.selection().apply(hall());
        }).thenIdle(40).thenWaitUntil(yard::powered).thenExecute(() -> {
            yard.commission();
            yard.choose("log_build");
        });
        load(h, sequence, yard.lot, () -> yard.owner, sealed, slow, "staged").thenSucceed();
    }

    // Fetch machines after installation and reload. Each path pays the same two ten-log loads.
    private static GameTestSequence load(GameTestHelper h, GameTestSequence sequence, WorkshopLot lot,
            java.util.function.Supplier<ServerPlayer> owner, boolean sealed, boolean slow, String route) {
        var level = h.getLevel();
        class Load {
            long start;
            int rate;

            void begin() {
                var crew = (ProjectTableEntity) level.getBlockEntity(lot.local(0, 1, 6));
                var street = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, 0));
                var artisan = (ArtisanGolemEntity) level.getBlockEntity(lot.local(-1, 1, 6));
                var outlet = (CopperlineConduitEntity) level.getBlockEntity(lot.local(1, 1, 4));
                h.assertTrue(street.isEmpty() && crew.countItem(Items.OAK_LOG) == 0
                    && crew.countItem(Items.OAK_PLANKS) == 0, "unexpected starting stock");
                if (slow) {
                    outlet.port(ConduitDomain.ITEM, lot.forward().getOpposite()).speed = 0;
                    outlet.portsChanged();
                }
                rate = outlet.port(ConduitDomain.ITEM, lot.forward().getOpposite()).rate();
                artisan.commission(owner.get());
                artisan.select(new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
                artisan.configureProduction(ProductionSettings.CONTINUOUS);
                AdvancedWorksGameTests.put(crew, "minecraft:oak_log", 10);
                street.setItem(0, new ItemStack(Items.OAK_LOG, 10));
                start = level.getGameTime();
            }

            void receipt() {
                var crew = (ProjectTableEntity) level.getBlockEntity(lot.local(0, 1, 6));
                var drawer = (ProjectTableEntity) level.getBlockEntity(lot.local(2, 1, 6));
                var rear = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, 5));
                var street = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, 0));
                var saw = (SawBlockEntity) level.getBlockEntity(lot.local(1, 1, 2));
                var artisan = (ArtisanGolemEntity) level.getBlockEntity(lot.local(-1, 1, 6));
                var gardener = (KineticBlockEntity) level.getBlockEntity(lot.local(0, 1, 7));
                h.assertTrue(drawer.countItem(Items.OAK_PLANKS) == 59 && rear.countItem(Items.OAK_PLANKS) == 1
                    && crew.countItem(Items.OAK_PLANKS) == 40 && street.isEmpty() && crew.countItem(Items.OAK_LOG) == 0
                    && SawmillOrdersGameTests.idle(h, lot), "unsettled batch, street " + street.countItem(Items.OAK_LOG)
                        + " drawer " + drawer.countItem(Items.OAK_PLANKS) + " rear " + rear.countItem(Items.OAK_PLANKS)
                        + " crew " + crew.countItem(Items.OAK_PLANKS) + " " + artisan.status());
                h.assertTrue(Math.abs(saw.getSpeed()) == (sealed ? 64 : 8) && Math.abs(artisan.getSpeed()) == 64
                    && Math.abs(gardener.getSpeed()) == 64 && rate == (slow ? 1 : 64) && level.getEntitiesOfClass(ItemEntity.class, AABB.of(lot.bounds())).isEmpty(),
                    "wrong drive, rate or loose stock");
                LogUtils.getLogger().info("DRIVE971 {} saw={} Artisan={} outlet={}/s 59+1+40 in {} ticks",
                    route, saw.getSpeed(), artisan.getSpeed(), rate, level.getGameTime() - start);
            }
        }
        var load = new Load();
        return sequence.thenExecute(load::begin).thenWaitUntil(load::receipt);
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 500)
    public static void independentSealedHubsKeepWorkingAfterReload(GameTestHelper h) {
        var level = h.getLevel();
        var quote = WorkshopDriveChoices.quote(level, null, hall(), "CCH");
        var selected = quote.selection().apply(hall());
        var lots = List.of(lot(h, 7, 2, Direction.SOUTH), lot(h, 15, 10, Direction.NORTH),
            lot(h, 1, 16, Direction.EAST), lot(h, 21, 20, Direction.WEST));
        for (var lot : lots) {
            for (var cell : selected.oriented(lot).stream().sorted(Comparator.comparingInt(c -> c.offset().getY())).toList()) {
                var pos = lot.ground().offset(cell.offset());
                if (cell.matches(level, pos)) continue;
                h.assertTrue(level.isEmptyBlock(pos), "unexpected overlap " + pos);
                level.setBlockAndUpdate(pos, cell.sample());
                var fit = selected.drives().at(lot, pos);
                if (fit != null) level.getBlockEntity(pos).applyComponentsFromItemStack(
                    fit.prepared(lot, new ItemStack(fit.preset().block())));
            }
            var worker = (ArtisanGolemEntity) level.getBlockEntity(lot.local(-1, 1, 6));
            worker.mobility.fittings.setStackInSlot(0, new ItemStack(EquipmentContent.CELL.get()));
        }
        Runnable check = () -> {
            for (var lot : lots) {
                var problem = WorkshopTrial.check(level, lot, selected, false);
                h.assertTrue(problem.isEmpty(), lot.forward() + " " + problem);
                h.assertTrue(hall().ready(level, lot), "ordinary V validation forgot the sealed drive");
                for (var fit : selected.drives().fits()) {
                    var worker = (KineticBlockEntity) level.getBlockEntity(fit.line().at(lot, fit.line().consumer()));
                    h.assertTrue(Math.abs(worker.getSpeed()) == fit.preset().rpm && !worker.isOverStressed(),
                        "consumer speed " + fit.line().name() + " " + worker.getSpeed());
                    h.assertTrue(worker.calculateStressApplied() == fit.line().load(level, lot), "accessory omitted");
                }
                var keep = WorkshopDriveChoices.quote(level, lot, hall(), "KKK");
                h.assertFalse(keep.canOrder(level, lot, hall(), true), "unchanged hall ordered its own tier");
                var estimate = WorkshopDriveChoices.quote(level, lot, hall(), "CKH");
                h.assertTrue(estimate != null && estimate.lines().getCompound(2).getList("Options", Tag.TAG_COMPOUND)
                    .stream().anyMatch(t -> ((CompoundTag) t).getString("Power").contains("7168 / 8192")), "wrong Artisan load");
            }
        };
        h.startSequence().thenWaitUntil(check).thenExecute(() -> {
            for (var lot : lots) for (var fit : selected.drives().fits())
                WorkshopStorageGameTests.reload(level.getBlockEntity(fit.at(lot)));
        }).thenIdle(24).thenWaitUntil(check).thenSucceed();
    }

    private static WorkshopLot lot(GameTestHelper h, int x, int z, Direction bearing) {
        return WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(x, 1, z)), bearing);
    }

    private static CompoundTag estimate(WorkshopBuilderGameTests.Site s, String codes) {
        var p = s.player;
        var site = CompletedBuilding.find(s.level, s.id);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        p.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, 0)));
        var door = new BuildingSession.Door(BuildingSession.Kind.MACHINE, site.machine(),
            s.level.dimension().location().toString(), "");
        var screen = BuildingSession.overview(p, door, site, 0, "");
        var view = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PREVIEW,
            screen.getUUID("Session"), 5, "timber"));
        s.h.assertTrue(view.hasUUID("Estimate"), "no local drive estimate");
        return BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.DRIVES,
            view.getUUID("Estimate"), 0, codes));
    }

    private static BuildingSession.Request startRequest(CompoundTag choice) {
        return new BuildingSession.Request(BuildingSession.Action.START_DRIVES, choice.getUUID("Estimate"), 0, "");
    }

    private static void start(WorkshopBuilderGameTests.Site s, String codes) {
        var choice = estimate(s, codes);
        boolean refit = s.record().getInt("Stage") == 5;
        s.h.assertTrue(choice.getBoolean("CanOrder") && choice.getBoolean("Refit") == refit, "wrong project offered");
        var request = startRequest(choice);
        BuildingSession.act(s.player, request);
        s.plot = VillageProjects.upgrade(VillageCommissions.ledger(s.player), s.id);
        s.h.assertTrue(!s.plot.isEmpty() && BuildingSession.act(s.player, request).isEmpty(), "missing or repeated order");
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 800)
    public static void ownerCanKeepTheWorkingWheel(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "SawKeep", 5, Direction.SOUTH, false);
        var p = s.player;
        s.standing();
        var hub = s.lot.local(5, 2, 2);
        var original = s.level.getBlockEntity(hub);
        var ledger = VillageCommissions.ledger(p);
        h.startSequence().thenWaitUntil(() -> {
            var issue = WorkshopTrial.check(s.level, s.lot, WorkshopPlan.of(s.family, 4, s.route), false);
            h.assertTrue(issue.isEmpty(), issue);
        }).thenExecute(() -> {
            var quote = estimate(s, "CKH");
            s.drawn = WorkshopDriveChoices.quote(s.level, s.lot, s.plan, "CKH").selection().apply(s.plan).oriented(s.lot);
            s.survey();
            sameSiteBill(s, quote);
            var request = startRequest(quote);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BuildingSession.act(p, request);
            h.assertTrue(VillageProjects.upgrade(ledger, s.id).isEmpty(), "lost entrance authority");
            var stale = startRequest(estimate(s, "CKH"));
            var gardener = (CompactWaterMillEntity) s.level.getBlockEntity(s.lot.local(0, 1, 8));
            gardener.setSelectedRpm(128);
            BuildingSession.act(p, stale);
            h.assertTrue(VillageProjects.upgrade(ledger, s.id).isEmpty(), "stale Start");
            gardener.setSelectedRpm(64);
            start(s, "CKH");
            var id = s.plot.getUUID("Copy");
            var selected = WorkshopPlan.read(s.plot);
            var hint = new WaterMillPlan.DriveHints(s.plot).at(s.level, s.lot, hub);
            h.assertTrue(hint.change() && !hint.blocked() && hint.text().contains("64 RPM"), "wheel guide " + hint);
            h.assertTrue(selected.equals(WorkshopPlan.read(s.plot.copy())), "saved drawing changed on read");
            h.assertTrue(selected.drives().keep(s.level, s.lot, hall()) != null,
                "missing live Keep · " + WorkshopDrive.issue(s.level, s.lot, s.family));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var menu = MillUpgrade.open(p, WorkshopPlan.anchor(s.lot, s.family), s.route);
            h.assertTrue(menu.getString("KeepDrive").equals("Saw"), "no Keep in guide · " + menu.getString("Status"));
            h.assertTrue(MillUpgrade.choose(p, new MillUpgrade.Choice(menu.getUUID("Token"), MillUpgrade.KEEP_DRIVE)),
                "Keep failed · " + s.plot.getList(WorkshopDriveChoices.KEY, Tag.TAG_COMPOUND));
            var resumed = VillageProjects.upgrade(ledger, s.id);
            var choice = WorkshopPlan.read(resumed).drives();
            h.assertTrue(new WaterMillPlan.DriveHints(resumed).at(s.level, s.lot, hub) == null,
                "canceled change still shown on the retained wheel");
            h.assertTrue(id.equals(resumed.getUUID("Copy")) && choice.fits().size() == 1
                && choice.fits().getFirst().preset() == WorkshopDriveChoices.Preset.HEAVY
                && s.level.getBlockEntity(hub) == original, "Keep spent, forked or forgot the Artisan");
            s.choose(20);
            h.assertTrue(VillageProjects.upgrade(ledger, s.id).isEmpty() && s.record().getInt("Stage") == 4
                && s.level.getBlockEntity(hub) == original, "cancel left an active order or lost the wheel");
        }).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 750)
    public static void finishedHallDoesNotReplayItsTier(GameTestHelper h) {
        var yard = new SawmillStockGameTests.Yard(h);
        yard.install(5);
        var gardener = (CompactWaterMillEntity) yard.at(0, 8);
        var wheel = yard.level.getBlockEntity(yard.lot.local(5, 2, 2));
        var rear = (BarrelBlockEntity) yard.at(1, 5);
        var machine = WorkshopPlan.anchor(yard.lot, VillageBlueprint.SAWMILL);
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            yard.commission();
            yard.choose("log_build");
            rear.setItem(22, new ItemStack(Items.DIAMOND, 2));
            var p = yard.owner;
            var unchanged = preview(yard);
            h.assertTrue(unchanged.getBoolean("Refit") && !unchanged.getBoolean("CanOrder"), "free tier replay");
            BuildingSession.act(p, startRequest(unchanged));
            var ledger = VillageCommissions.ledger(p);
            h.assertTrue(VillageProjects.upgrade(ledger, yard.building).isEmpty(), "started an empty refit");
            var adjusted = review(yard, preview(yard), "KFK");
            var guide = BuildingSession.act(p, startRequest(adjusted));
            h.assertTrue(guide.getBoolean("Refit") && guide.getBoolean("Active") && !guide.getBoolean("Ready"),
                "missing refit or accepted an unset motor");
            h.assertFalse(MillUpgrade.choose(p, new MillUpgrade.Choice(guide.getUUID("Token"), 21)),
                "finish accepted a missed adjustment");
            var saved = VillageProjects.upgrade(ledger, yard.building).copy();
            h.assertTrue(saved.getBoolean("Refit") && WorkshopPlan.read(saved).drives().fits().size() == 1, "lost refit");
            // Independent manual alternative. Builder installation is checked separately.
            h.assertTrue(gardener.setSelectedRpm(256), "could not dial existing mill");
        }).thenWaitUntil(yard::powered).thenExecute(() -> {
            var p = yard.owner;
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var ready = MillUpgrade.open(p, machine);
            var finish = new MillUpgrade.Choice(ready.getUUID("Token"), 21);
            h.assertTrue(ready.getBoolean("Ready") && MillUpgrade.choose(p, finish) && !MillUpgrade.choose(p, finish),
                "refit not filed once · " + ready.getString("Status"));
            h.assertTrue(VillageProjects.upgrade(VillageCommissions.ledger(p), yard.building).isEmpty()
                && yard.inspect().ready() && yard.inspect().job.key().equals("log_build")
                && CompletedBuilding.find(yard.level, yard.building).stage() == 5
                && gardener == yard.at(0, 8) && gardener.selectedRpm() == 256
                && wheel == yard.level.getBlockEntity(yard.lot.local(5, 2, 2))
                && rear.countItem(Items.DIAMOND) == 2, "refit changed the shop, job or stock");
        }).thenSucceed();
    }

    // Compare the material list shown to the player with an independent count of the actual
    // cells the Builder would have to fill. Water and shaped gears use the paid item name.
    private static void sameBill(WorkshopBuilderGameTests.Site s, List<String> materials) {
        var price = s.bill.entrySet().stream().map(e -> e.getValue() + " × "
            + e.getKey().getDefaultInstance().getHoverName().getString()).sorted().toList();
        var shown = materials.stream().map(m -> m.replace("Water bucket", "Water Bucket")
            .replace("Vertical gearbox", "Vertical Gearbox")).sorted().toList();
        s.h.assertTrue(price.equals(shown), "displayed " + shown + " needed " + price);
    }

    private static void sameSiteBill(WorkshopBuilderGameTests.Site s, CompoundTag view) {
        var items = new java.util.TreeMap<String, Integer>();
        for (var entry : view.getList("Cells", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            var item = row.getString("Item");
            if (!row.getString("State").equals("keep") && !item.isBlank()) items.merge(item, 1, Integer::sum);
        }
        sameBill(s, items.entrySet().stream().map(e -> e.getValue() + " × " + e.getKey()).toList());
    }

    private static CompoundTag printRow(ServerPlayer player, String key, String suffix) {
        return SchematicShelf.catalog(player, key + suffix).getList("Rows", Tag.TAG_COMPOUND).stream()
            .map(CompoundTag.class::cast).filter(c -> c.getString("Key").equals(key)).findFirst().orElseThrow();
    }

    private static void print(WorkshopBuilderGameTests.Site s, String codes) {
        var h = s.h;
        var p = s.player;
        var earned = WorkshopLot.of(s.family, s.lot.ground().above(60), s.lot.forward());
        var project = new CompoundTag();
        var id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        earned.record(p, s.family, project, "");
        var record = VillageCommissions.Villages.in(s.level).workshop(id);
        record.putInt("Stage", 5);
        record.putString("Branch", "timber");
        Blueprints.learn(p, s.family.name(), s.family.title);
        var desk = s.lot.local(4, 1, -1);
        s.level.setBlockAndUpdate(desk, SurveyContent.TABLE.get().defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, -1)));
        p.getInventory().add(new ItemStack(Items.PAPER));
        p.getInventory().add(new ItemStack(Items.INK_SAC));
        var key = new WorkshopPrint(s.family, 5, "timber").key();
        var standard = printRow(p, key, "");
        h.assertTrue(standard.getString("DriveCodes").equals("KCC"), "wrong initial order " + standard.getString("Lock"));
        var parts = standard.getList("Materials", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        h.assertTrue(parts.contains("1 × Water bucket") && parts.contains("1 × Water Wheel")
            && parts.stream().mapToInt(m -> Integer.parseInt(m.split(" × ")[0])).sum() == 177, "wrong stock bill " + parts);
        var selected = printRow(p, key, "~" + codes);
        var materials = selected.getList("Materials", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        h.assertTrue(selected.getString("DriveCodes").equals(codes)
            && materials.contains((codes.equals("CCC") ? 3 : 2) + " × " + WaterMillContent.ADVANCED_COMPACT.get().getName().getString())
            && materials.contains("1 × " + WaterMillContent.ADVANCED_HEAVY.get().getName().getString()) == codes.equals("CFH")
            && materials.stream().noneMatch(m -> m.endsWith(" × " + AllBlocks.WATER_WHEEL.get().getName().getString())),
            "wrong full bill " + materials);
        h.assertTrue(printRow(p, key, "").equals(standard), "preview altered future orders");
        var bad = SchematicShelf.act(p, desk, "print", key + "~CCF");
        h.assertTrue(!bad.startsWith("Personal blueprint") && p.getInventory().countItem(Items.PAPER) == 1
            && p.getInventory().countItem(Items.INK_SAC) == 1, "invalid print charged");
        var reply = SchematicShelf.act(p, desk, "print", key + "~" + codes);
        h.assertTrue(reply.startsWith("Personal blueprint"), reply);
        h.assertTrue(p.getInventory().countItem(Items.PAPER) == 0 && p.getInventory().countItem(Items.INK_SAC) == 0,
            "print did not consume exactly the supplied paper and ink");
        var sheet = p.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        s.level.setBlockAndUpdate(s.lot.ground(), Blocks.DIRT.defaultBlockState());
        h.assertTrue(Blueprints.place(p, sheet, s.lot.ground(), s.lot.forward()), "anchor");
        s.level.removeBlock(s.lot.ground(), false);
        s.level.removeBlock(desk, false);
        s.plot = Blueprints.active(VillageCommissions.ledger(p));
        s.id = s.plot.getCompound(Blueprints.PAPER).getUUID("BuildingId");
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices")
    public static void selectedBillFollowsTheSheet(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "SawSheet", 5, Direction.NORTH, false);
        print(s, "CFH");
        var ticket = ConstructionJob.ticket(s.plot).copy();
        var sheet = WorkshopPrint.read(ticket);
        var quote = WorkshopDriveChoices.quote(s.level, null, hall(), "CFH");
        h.assertTrue(sheet != null && sheet.drives().equals(quote.selection())
            && ConstructionPlan.read(s.level, ticket).equals(quote.selection().apply(hall()).plan()), "drawing changed");
        s.drawn = sheet.target().oriented(s.lot);
        s.survey();
        var row = printRow(s.player, sheet.key(), "~CFH");
        h.assertTrue(row.getString("Hint").contains("Artisan Heavy 256"), "missing selected setting");
        sameBill(s, row.getList("Materials", Tag.TAG_STRING).stream().map(Tag::getAsString).toList());
        ticket.putString(WorkshopDesign.KEY, "private");
        h.assertTrue(WorkshopPrint.read(ticket) == null, "mixed private and issued settings");
        var old = WorkshopPrint.option(sheet.key());
        h.assertTrue(WorkshopPrint.read(old.drawing()).equals(old) && old.target().equals(hall()), "prior print changed");
        s.finish();
    }

    // Setup creates only the prior registration/standing tier, a prepared site and the stated stocks.
    // All owed equipment goes through the assigned Artisan, including old hub returns and dial settings.
    private static void priorReady(WorkshopBuilderGameTests.Site s) {
        var issue = WorkshopTrial.check(s.level, s.lot, WorkshopPlan.of(s.family, 4, s.route), false);
        s.h.assertTrue(issue.isEmpty(), issue);
    }

    private static void stageV(WorkshopBuilderGameTests.Site s) {
        for (var cell : s.cells(5)) {
            var pos = s.lot.ground().offset(cell.offset());
            if (cell.fitsWorkshop(s.level, pos, false)) continue;
            s.h.assertTrue(s.level.isEmptyBlock(pos), "refit setup replaced a drive");
            s.level.setBlockAndUpdate(pos, cell.sample());
            if (s.level.getBlockEntity(pos) instanceof CompactWaterMillEntity mill) mill.setSelectedRpm(64);
        }
        s.record().putInt("Stage", 5);
    }

    // A cancellation can revoke a guide inside a protection callback. The old assignment
    // object still contains its copy and order ids, even after removal from the ledger.
    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 500)
    public static void canceledDuringWheelRemoval(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "SawStop", 5, Direction.SOUTH, false);
        s.standing();
        stageV(s);
        h.startSequence().thenWaitUntil(s::running).thenExecute(() -> {
            start(s, "CKK");
            var part = WaterMillContent.ADVANCED_COMPACT.get().asItem();
            s.put(part, 1);
            s.assign();
            var hub = s.lot.local(5, 2, 2);
            var wheel = s.level.getBlockEntity(hub);
            boolean[] canceled = { false };
            java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.BreakEvent> stop = event -> {
                if (event.getPlayer() == s.player && event.getPos().equals(hub))
                    canceled[0] = MillUpgrade.cancel(s.player);
            };
            var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, stop);
            try {
                s.worker.buildOrder().advance(s.player, s.worker, s.drawer);
            } finally {
                bus.unregister(stop);
            }
            h.assertTrue(canceled[0] && VillageProjects.upgrade(VillageCommissions.ledger(s.player), s.id).isEmpty(),
                "did not cancel the current refit");
            h.assertTrue(wheel == s.level.getBlockEntity(hub) && s.count(part) == 1 && s.count(AllBlocks.WATER_WHEEL.asItem()) == 0,
                "canceled guide still spent the Compact and replaced the wheel");
        }).thenExecute(s::finish);
    }

    private enum Route { UPGRADE, PRINT, REFIT, MOBILE }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 4800)
    public static void firstChoiceDuringUpgrade(GameTestHelper h) { order(h, Route.UPGRADE); }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 6000)
    public static void learnedPrintWithDrives(GameTestHelper h) { order(h, Route.PRINT); }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 4800)
    public static void commissionedHallRefit(GameTestHelper h) { order(h, Route.REFIT); }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 12000)
    public static void mobileWorkerReturnsTheOriginalWheel(GameTestHelper h) { order(h, Route.MOBILE); }

    private static void order(GameTestHelper h, Route route) {
        boolean print = route == Route.PRINT, refit = route == Route.REFIT;
        boolean mobile = route == Route.MOBILE;
        var savedMotor = new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());
        savedMotor.set(MillGearing.OUTPUT_RPM.get(), 64);
        var s = new WorkshopBuilderGameTests.Site(h, "Saw" + route, 5, print || mobile ? Direction.NORTH : Direction.SOUTH, mobile);
        var p = s.player;
        var sequence = h.startSequence();
        if (print) {
            print(s, "CCC");
        } else {
            s.standing();
            if (refit) {
                stageV(s);
                sequence.thenWaitUntil(s::running);
            } else sequence.thenWaitUntil(() -> priorReady(s));
            sequence.thenExecute(() -> {
                var setup = WorkshopService.inspect(p, s.id);
                if (!setup.ready()) WorkshopCommission.supply(p, setup, false);
                SawmillServiceGameTests.commission(h, p, s.id);
                s.job("log_build");
                start(s, refit ? "CKK" : "CKC");
                s.barrel(5).setItem(22, new ItemStack(Items.DIAMOND, 3));
            });
        }
        sequence.thenExecute(() -> {
            var ticket = ConstructionJob.ticket(s.plot).copy();
            var target = print ? WorkshopPrint.read(ticket).target() : WorkshopPlan.read(ticket);
            h.assertTrue(target != null && target.drives().fits().size() == (print ? 3 : refit ? 1 : 2), "lost selection");
            s.drawn = target.oriented(s.lot);
            s.survey();
            if (!print) s.standing.remove(s.lot.local(5, 2, 2));
            h.assertTrue(s.bill.getOrDefault(WaterMillContent.ADVANCED_COMPACT.get().asItem(), 0)
                == (print ? 3 : refit ? 1 : 2), "wrong selected mill cost " + s.bill);
            if (print) sameBill(s, printRow(p, new WorkshopPrint(s.family, 5, "timber").key(), "~CCC")
                .getList("Materials", Tag.TAG_STRING).stream().map(Tag::getAsString).toList());
            if (mobile) {
                h.assertTrue(s.bill.remove(Items.DARK_OAK_PLANKS) == 5, "upgrade finish");
                s.bill.put(Items.DARK_OAK_LOG, 2);
            } else if (!refit) {
                // Leave exactly one of the selected Compact drives to the powered Builder.
                // Supply its paid recipe, never an order or an additional fabricated motor.
                Copperline.record(p, HydraulicCommission.GEARED);
                h.assertTrue(IntegrationPlan.Mastery.GEARED.in(IntegrationPlan.Mastery.earned(p)), "missing staged lesson");
                s.bill.merge(WaterMillContent.ADVANCED_COMPACT.get().asItem(), -1, Integer::sum);
                s.bill.put(WaterMillContent.STANDARD.get().asItem(), 4);
                s.bill.merge(AllBlocks.GEARBOX.asItem(), 4, Integer::sum);
                s.bill.merge(Items.WATER_BUCKET, 1, Integer::sum);
            }
            s.stock();
            // A previously returned motor carries a gear and is protected even at the requested RPM.
            if (route == Route.UPGRADE)
                h.assertTrue(s.drawer.depositDrawer(-1, savedMotor.copy(), false).isEmpty(), "preset did not fit");
            s.assign();
            if (refit) vetoAndResume(s);
            if (!print && !refit && !mobile) {
                var status = s.worker.buildOrder().advance(p, s.worker, s.drawer);
                h.assertFalse(status != null && status.contains("by hand"), "authorized hub refused · " + status);
            }
        });
        if (route == Route.UPGRADE || print) {
            var motor = new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());
            sequence.thenWaitUntil(() -> h.assertTrue(s.worker.pendingUnits(motor) == 1, s.info())).thenExecute(() -> {
                h.assertTrue(ResourceLocation.fromNamespaceAndPath("coppermine", "integration/advanced_compact_water_mill")
                    .equals(s.worker.paidRecipe()), "expected selected mill fabrication, got " + s.worker.paidRecipe());
                h.assertTrue(s.count(WaterMillContent.STANDARD.get().asItem()) == 0 && s.count(AllBlocks.GEARBOX.asItem()) == 0
                    && s.count(Items.WATER_BUCKET) == 0 && s.count(Items.BUCKET) == 1 && s.count(motor.getItem()) == 0,
                    "wrong charge or bucket return before drive installation");
            });
        }
        sequence.thenWaitUntil(s::built).thenExecute(() -> {
            s.paid("selected " + route);
            if (route == Route.UPGRADE)
                h.assertTrue(s.drawer.physicalSupply(savedMotor) == 1
                    && s.drawer.physicalSupplyType(savedMotor.getItem()) == 1, "spent or copied the preset motor");
            if (mobile) h.assertTrue(s.count(Items.DARK_OAK_PLANKS) == 3, "expected three surplus planks");
            h.assertTrue(s.worker.batches() == (mobile ? 2 : refit ? 0 : 1) && s.drawer.coordinator().size() == 0,
                "wrong automatic batch count " + s.worker.batches());
            verifyDrives(s);
            h.assertTrue(s.count(AllBlocks.WATER_WHEEL.asItem()) == (print ? 0 : 1), "wheel recovery");
            if (!print) h.assertTrue(s.barrel(5).countItem(Items.DIAMOND) == 3, "lost old stock");
        }).thenWaitUntil(s::running).thenExecute(() -> {
            s.reload();
            if (print) Blueprints.refresh(p, s.plot);
            var connections = WorkshopService.inspect(p, s.id);
            h.assertTrue(connections != null && connections.line.nodes.size() == 10, "missing connections " + route);
            long pastes = connections.line.nodes.stream().filter(n -> !n.ready()).count();
            h.assertTrue(pastes == (print ? 10 : 0) && (print || connections.job.key().equals("log_build")),
                "changed routes or job before filing " + route + " · pastes " + pastes + " · " + connections.job.key());
            s.register();
            if (print) s.job("log_build");
            h.assertTrue(WorkshopService.inspect(p, s.id).job.key().equals("log_build"), "changed existing job " + route);
        });
        load(h, sequence, s.lot, () -> p, true, false, route.name()).thenExecute(s::finish);
    }

    private static void verifyDrives(WorkshopBuilderGameTests.Site s) {
        var ticket = ConstructionJob.ticket(s.plot);
        var print = WorkshopPrint.read(ticket);
        var order = print != null ? print.target() : WorkshopPlan.read(ticket);
        for (var fit : order.drives().fits()) {
            var pos = fit.at(s.lot);
            s.h.assertTrue(fit.correct(s.level, s.lot), fit.guide(s.lot) + " · installed " + WorkshopDriveChoices.prior(s.level, pos));
        }
    }

    // A veto after breaking the old wheel must restore the wheel and the entire paid stack.
    // Cancel just the assignment, reload the replacement job and let the worker retry normally.
    private static void vetoAndResume(WorkshopBuilderGameTests.Site s) {
        var hub = s.lot.local(5, 2, 2);
        var h = s.h;
        var part = WaterMillContent.ADVANCED_COMPACT.get().asItem();
        int[] events = { 0 };
        java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent> veto = e -> {
            if (e.getEntity() == s.player && e.getPos().equals(hub)) {
                events[0]++;
                e.setCanceled(true);
            }
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, veto);
        var request = s.worker.buildOrder();
        String result;
        try { result = request.advance(s.player, s.worker, s.drawer); } finally { bus.unregister(veto); }
        h.assertTrue(AllBlocks.WATER_WHEEL.has(s.level.getBlockState(hub))
            && s.count(part) == 1 && s.count(AllBlocks.WATER_WHEEL.asItem()) == 0, "veto lost stock or the wheel");
        h.assertTrue(events[0] == 1, "expected one placement attempt · " + result);
        s.worker.assignConstruction(s.player);
        h.assertTrue(s.worker.buildOrder() == null && request.advance(s.player, s.worker, s.drawer) == null
            && s.count(part) == 1, "canceled replacement spent again");
        s.assign();
        var resumed = ConstructionJob.read(s.worker.buildOrder().save());
        h.assertTrue(resumed.equals(s.worker.buildOrder()), "lost saved job");
        resumed.advance(s.player, s.worker, s.drawer);
        h.assertTrue(s.count(part) == 0 && s.count(AllBlocks.WATER_WHEEL.asItem()) == 1, "missed or repeated exchange");
    }

    @GameTest(template = "works_lot", batch = "workshop_drive_choices", timeoutTicks = 1100)
    public static void existingGardenerOwesOnlyTheSelectedSetting(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "SawDial", 5, Direction.SOUTH, false);
        var p = s.player;
        s.standing();
        var wheel = s.level.getBlockEntity(s.lot.local(5, 2, 2));
        var hub = s.lot.local(0, 1, 8);
        var original = (CompactWaterMillEntity) s.level.getBlockEntity(hub);
        h.startSequence().thenWaitUntil(() -> priorReady(s)).thenExecute(() -> {
            var menu = estimate(s, "KFC");
            var bill = menu.getList("Cells", Tag.TAG_COMPOUND);
            h.assertTrue(row(bill, 0, 8).getString("State").equals("tune"), "free change shown as blocked");
            h.assertFalse(row(bill, 0, 8).contains("Item"), "charged for the existing Gardener motor");
            BuildingSession.act(p, startRequest(menu));
            s.plot = VillageProjects.upgrade(VillageCommissions.ledger(p), s.id);
            s.drawn = WorkshopPlan.read(s.plot.copy()).oriented(s.lot);
            s.survey();
            h.assertTrue(s.bill.getOrDefault(WaterMillContent.ADVANCED_COMPACT.get().asItem(), 0) == 1,
                "billed twice for the new Artisan mill");
            s.stock();
            s.assign();
            var hints = new WaterMillPlan.DriveHints(s.plot);
            var pending = hints.at(s.level, s.lot, hub);
            h.assertTrue(!pending.ready() && pending.change() && pending.text().contains("256 RPM"), "dial guide " + pending);
            original.setSelectedRpm(128);
            h.assertTrue(hints.at(s.level, s.lot, hub).blocked(), "stale dial guide");
            var order = s.worker.buildOrder();
            var changed = order.advance(p, s.worker, s.drawer);
            h.assertTrue(changed != null && changed.contains("changed hub") && original.selectedRpm() == 128,
                "overwrote a changed dial · " + changed);
            original.setSelectedRpm(64);
            s.bill.forEach((item, count) -> h.assertTrue(s.count(item) == count, "spent on a stale quote " + item));
        }).thenWaitUntil(s::built).thenExecute(() -> verifyDrives(s)).thenWaitUntil(s::running).thenExecute(() -> {
            s.paid("retune");
            h.assertTrue(new WaterMillPlan.DriveHints(s.plot).at(s.level, s.lot, hub).ready(), "guide still demands tuning");
            h.assertTrue(original == s.level.getBlockEntity(hub) && original.selectedRpm() == 256
                && wheel == s.level.getBlockEntity(s.lot.local(5, 2, 2)), "retune disturbed a working part");
            s.register();
        }).thenExecute(s::finish);
    }
}
