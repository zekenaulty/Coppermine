package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.WashHouseJobs.item;
import static dev.zythis.coppermine.WashTowerGameTests.rack;
import static net.minecraft.core.Direction.UP;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.WashCommissionGameTests.Site;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashAssayGameTests {
    @GameTest(template = "works_lot", batch = "wash_assay", timeoutTicks = 1200)
    public static void caughtFinesReturnByOrderAndFireOnceWithoutTheNuggets(GameTestHelper h) {
        var line = new Line(h, 5, Direction.EAST);
        var washer = WashTowerGameTests.chamber(line, 64);
        washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        rack(line, 1, 7);
        rack(line, 2, 6);
        var site = new Site(line);
        var metal = line.bin(2, 5, 6);
        var top = line.bin(1, 7, 6);
        var fuel = line.bin(2, 3, 5);
        var fired = line.bin(1, 4, 5);
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(line.lot.local(1, 3, 6));
        var tin = item("tin_fines");
        var gold = item("gold_fines");
        var nugget = item("tin_nugget");
        // Fixed post-roll contents. Neither the optional roll nor the next delivery depends on chance.
        var roll = saved(line, new ItemStack(Items.IRON_NUGGET, 3), new ItemStack(tin, 2), new ItemStack(gold));
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            site.teach(false);
            site.job("mixed_fines");
            washer.readModule(roll, h.getLevel().registryAccess());
        }).thenWaitUntil(() -> h.assertTrue(metal.countItem(gold) == 1, "reserved head held " + snapshot(washer)))
            .thenIdle(40).thenExecute(() -> {
                h.assertTrue(metal.countItem(Items.IRON_NUGGET) == 3 && metal.countItem(tin) == 2
                    && metal.countItem(gold) == 1 && fired.isEmpty() && !washer.washPending(), "early return");
                site.job("wash_recovery");
                top.setItem(0, new ItemStack(tin, 4));
                fuel.setItem(0, new ItemStack(Items.CHARCOAL));
            }).thenWaitUntil(() -> h.assertTrue(fired.countItem(nugget) == 6 && fired.countItem(Items.GOLD_NUGGET) == 3,
                "awaiting fired return " + fired.countItem(nugget) + "/" + fired.countItem(Items.GOLD_NUGGET)
                    + " catch " + metal.countItem(tin) + "/" + metal.countItem(gold) + " washer " + snapshot(washer)))
            .thenIdle(60).thenExecute(() -> {
                line.safe();
                h.assertTrue(metal.countItem(Items.IRON_NUGGET) == 3 && WorkshopLink.total(metal) == 3
                    && top.countItem(tin) == 4 && !washer.washPending() && kiln.isEmpty()
                    && fuel.isEmpty() && WorkshopLink.total(fired) == 9 && line.bin(1, 5, 7).isEmpty()
                    && line.bin(2, 4, 7).isEmpty() && line.bin(2, 4, 5).isEmpty(), "duplicate or wrong return");
                LogUtils.getLogger().info("WASH971 V staged roll, real return 2 Sn + 1 Au -> 6 + 3. Kept 3 Fe and 4 top fines.");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_assay", timeoutTicks = 800)
    public static void zincFiresWhilePowderUsesTheOnlyFreeSpare(GameTestHelper h) {
        var line = new Line(h, 5, Direction.WEST);
        var washer = WashTowerGameTests.chamber(line, 64);
        washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        rack(line, 1, 7);
        rack(line, 2, 6);
        var site = new Site(line);
        var top = line.bin(1, 7, 6);
        var full = line.bin(2, 4, 7);
        var relief = line.bin(2, 4, 5);
        var fired = line.bin(1, 4, 5);
        var zinc = com.simibubi.create.AllItems.ZINC_INGOT.get();
        var kiln = (IntegratedKilnEntity) h.getLevel().getBlockEntity(line.lot.local(1, 3, 6));
        // A known head exercises relief even on a zero roll. It never enters the production counter.
        var held = saved(line, new ItemStack(Items.GUNPOWDER));
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("mixed_piles");
            for (var bin : java.util.List.of(full, relief))
                for (int i = 0; i < bin.getContainerSize(); i++) bin.setItem(i, new ItemStack(Items.STONE, 64));
            washer.readModule(held, h.getLevel().registryAccess());
        }).thenIdle(45).thenExecute(() -> {
            h.assertTrue(held.equals(snapshot(washer)) && fired.isEmpty() && kiln.isEmpty(), "powder bypassed full spares");
            relief.removeItemNoUpdate(0);
        }).thenWaitUntil(() -> h.assertTrue(relief.countItem(Items.GUNPOWDER) == 1, "no relief after opening"))
            .thenExecute(() -> {
                h.assertTrue(VillageSchematics.completed(washer, "washing") == 0, "staged powder counted");
                line.bin(2, 3, 5).setItem(0, new ItemStack(Items.CHARCOAL));
                top.setItem(0, new ItemStack(item("zinc_fines_pile"), 8));
            }).thenWaitUntil(() -> h.assertTrue(fired.countItem(zinc) == 24, "no zinc at fired receiver"))
            .thenIdle(60).thenExecute(() -> {
                line.safe();
                long rolled = VillageSchematics.completed(washer, "washing") - 24;
                h.assertTrue(rolled >= 0 && rolled <= 8 && relief.countItem(Items.GUNPOWDER) == 1 + rolled
                    && full.countItem(Items.STONE) == 27 * 64 && relief.countItem(Items.STONE) == 26 * 64,
                    "lost or repeated powder " + rolled);
                h.assertTrue(top.isEmpty() && kiln.isEmpty() && snapshot(washer).isEmpty()
                    && line.bin(1, 5, 7).isEmpty() && line.bin(2, 5, 6).isEmpty()
                    && fired.countItem(zinc) == 24 && WorkshopLink.total(fired) == 24
                    && VillageSchematics.completed(kiln, "smelting") == 24, "wrong zinc or remaining goods");
                LogUtils.getLogger().info("WASH971 V 8 zinc piles -> 24 ingots, powder staged=1 rolled={} received={}",
                    rolled, relief.countItem(Items.GUNPOWDER));
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_assay", timeoutTicks = 1200)
    public static void partialRackStopsReloadsAndRestartsOnTheRealUpperClock(GameTestHelper h) {
        var line = new Line(h, 5, Direction.NORTH);
        var level = h.getLevel();
        var lot = line.lot;
        var washer = WashTowerGameTests.chamber(line, 64);
        washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        rack(line, 2, 6);
        var site = new Site(line);
        var top = line.bin(1, 7, 6);
        var fuel = line.bin(2, 3, 5);
        var output = line.bin(1, 4, 5);
        var node = (CopperlineConduitEntity) level.getBlockEntity(lot.local(1, 6, 6));
        var lever = lot.local(1, 6, 7);
        var input = item("iron_fines_pile");
        var registry = level.registryAccess();
        class Clock {
            long first, second;
            void stop() {
                h.assertTrue(level.isEmptyBlock(lever), "occupied upper control");
                level.setBlockAndUpdate(lever, Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
        }
        var clock = new Clock();
        var axle = lot.local(0, 5, 6);
        var motor = level.getBlockState(axle);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            site.teach(false);
            site.job("wash_piles");
            var port = node.port(ITEM, UP);
            port.speed = 1;
            node.portsChanged();
            h.assertTrue(port.itemBatch() == 4 && port.itemInterval() == 20, "four per second");
            clock.stop();
            top.setItem(0, new ItemStack(input, 10));
            fuel.setItem(0, new ItemStack(Items.CHARCOAL, 2));
        }).thenIdle(45).thenExecute(() -> {
            h.assertTrue(top.countItem(input) == 10 && !washer.washPending(), "stopped feed leaked");
            level.removeBlock(lever, false);
        }).thenWaitUntil(() -> h.assertTrue(top.countItem(input) == 9, "partial rack drew a stack"))
            .thenExecute(() -> {
                clock.first = h.getTick();
                clock.stop();
                // Detach the real drive before deserializing, then reconnect through Create's network.
                level.removeBlock(axle, false);
            }).thenIdle(4).thenExecute(() -> {
                h.assertTrue(!washer.workingDrive(), "shaft did not stop");
                var saved = node.saveWithoutMetadata(registry);
                var stock = top.saveWithoutMetadata(registry);
                var work = washer.saveWithoutMetadata(registry);
                top.loadWithComponents(stock, registry);
                washer.loadWithComponents(work, registry);
                node.loadWithComponents(saved, registry);
                h.assertTrue(site.view().trained() && node.port(ITEM, UP).itemBatch() == 4
                    && node.port(ITEM, UP).itemInterval() == 20, "lost setup or rate");
                h.assertTrue(washer.mediumReady() && washer.itemPort(UP).getStackInSlot(0).getCount()
                    + washer.workingStack().getCount() == 1, "lost the paid unit on reload");
                level.setBlockAndUpdate(axle, motor);
                h.assertTrue(((CompactWaterMillEntity) level.getBlockEntity(axle)).setSelectedRpm(64), "restore RPM");
            }).thenWaitUntil(() -> h.assertTrue(washer.workingDrive(), "drive did not reconnect"))
            .thenIdle(45).thenExecute(() -> {
                h.assertTrue(top.countItem(input) == 9, "restart ignored stop");
                rack(line, 1, 7);
                level.removeBlock(lever, false);
            }).thenWaitUntil(() -> h.assertTrue(top.countItem(input) == 5, "full rack did not take four"))
            .thenExecute(() -> clock.second = h.getTick())
            .thenWaitUntil(() -> h.assertTrue(top.countItem(input) == 1, "second four"))
            .thenExecute(() -> h.assertTrue(h.getTick() - clock.second == 20, "changed pull interval " + clock.second + " to " + h.getTick()))
            .thenWaitUntil(() -> h.assertTrue(top.isEmpty() && output.countItem(Items.IRON_INGOT) == 30, "firing"))
            .thenIdle(60).thenExecute(() -> {
                line.safe();
                h.assertTrue(!washer.washPending() && WorkshopLink.total(output) == 30
                    && output.countItem(Items.IRON_INGOT) == 30 && site.view().trained(), "replayed or stranded charge");
                LogUtils.getLogger().info("WASH971 stopped reload partial at {} then stack at {}. 1+4+4+1 paid, 30 fired",
                    clock.first, clock.second);
            }).thenSucceed();
    }

    static CompoundTag saved(Line line, ItemStack... products) {
        var values = new ListTag();
        for (var stack : products) values.add(stack.save(line.h.getLevel().registryAccess()));
        var tag = new CompoundTag();
        if (!values.isEmpty()) tag.put("Products", values);
        return tag;
    }

    static CompoundTag snapshot(HydraulicWashingChamberEntity chamber) {
        var tag = new CompoundTag();
        chamber.writeModule(tag, chamber.getLevel().registryAccess());
        return tag;
    }

    @GameTest(template = "works_lot", batch = "wash_assay", timeoutTicks = 960)
    public static void onlyTheCommissionedUprightOutletCanTakeTheReservedHead(GameTestHelper h) {
        var line = new Line(h, 5, Direction.NORTH);
        var level = h.getLevel();
        var lot = line.lot;
        var washer = WashTowerGameTests.chamber(line, 64);
        washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        rack(line, 1, 7);
        rack(line, 2, 6);
        var site = new Site(line);
        var metal = line.bin(2, 5, 6);
        var tails = line.bin(1, 5, 7);
        var other = line.bin(2, 4, 7);
        var outlet = (CopperlineConduitEntity) level.getBlockEntity(lot.local(1, 4, 7));
        var exit = outlet.port(ITEM, UP);
        var flint = new ItemStack(Items.FLINT, 5);
        var tin = new ItemStack(item("tin_fines"), 2);
        var restored = saved(line, flint, tin);
        var partial = saved(line, new ItemStack(Items.FLINT, 3), tin);
        var bottom = washer.itemPort(Direction.DOWN);
        Runnable held = () -> {
            h.assertTrue(bottom.getStackInSlot(0).isEmpty() && bottom.extractItem(0, 64, true).isEmpty()
                && bottom.extractItem(0, 64, false).isEmpty() && snapshot(washer).equals(restored),
                "lost first reserved head " + snapshot(washer));
            h.assertTrue(tails.isEmpty() && metal.isEmpty() && other.isEmpty(), "diverted or skipped the head");
        };
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            h.assertTrue(WorkshopSpecialists.active(washer), "unregistered " + WorkshopTrial.check(level, lot, line.plan, false));
            site.teach(true);
            site.job("mixed_fines");
            // Competing live insert on the same conduit. It must never see the reserved output.
            var tap = outlet.port(ITEM, lot.forward().getClockWise());
            tap.insertFilter.items[0] = flint.copyWithCount(1);
            tap.priority = 12;
            exit.insert = false;
            outlet.portsChanged();
            washer.readModule(restored, level.registryAccess());
        }).thenIdle(50).thenExecute(() -> {
            held.run();
            String status = WashOrderGuide.read(site.view()).waitReason();
            h.assertTrue(status.contains("Flint") && status.contains("rear catch"), "missing outlet hint " + status);
            exit.insert = true;
            exit.insertChannel = 12;
            outlet.portsChanged();
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            exit.insertChannel = 5;
            exit.insertFilter.items[0] = new ItemStack(Items.DIAMOND);
            outlet.portsChanged();
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            line.preset("mixed_fines");
            WashTowerGameTests.stop(line, 1, 4, UP, true);
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            WashTowerGameTests.stop(line, 1, 4, UP, false);
            tails.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                .set(DataComponents.LOCK, new LockCode("Keep out")).build());
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            h.assertTrue(washer.washWait().contains("access"), "locked catch should ask for access");
            tails.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                .set(DataComponents.LOCK, LockCode.NO_LOCK).build());
            level.setBlockAndUpdate(tails.getBlockPos(), tails.getBlockState().setValue(BarrelBlock.FACING, Direction.NORTH));
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            h.assertTrue(washer.washWait().contains("lid up"), "turned catch should ask for its lid");
            rack(line, 1, 7);
            for (int i = 0; i < tails.getContainerSize(); i++) tails.setItem(i, new ItemStack(Items.STONE, 64));
            tails.setItem(3, new ItemStack(Items.FLINT, 62));
        }).thenWaitUntil(() -> h.assertTrue(tails.countItem(Items.FLINT) == 64, "did not take two " + snapshot(washer)))
            .thenIdle(45).thenExecute(() -> {
                h.assertTrue(washer.washWait().contains("Make room"), "missing capacity cue");
                var state = snapshot(washer);
                h.assertTrue(state.equals(partial) && metal.isEmpty() && other.isEmpty(), "unexpected remainder " + state);
                washer.readModule(state, level.registryAccess());
                tails.removeItemNoUpdate(0);
            }).thenWaitUntil(() -> h.assertTrue(metal.countItem(tin.getItem()) == 2, "metal delivery"))
            .thenIdle(60).thenExecute(() -> {
                h.assertTrue(washer.washWait().isEmpty(), "stale hold");
                h.assertTrue(tails.countItem(Items.FLINT) == 67 && metal.countItem(tin.getItem()) == 2
                    && other.isEmpty() && snapshot(washer).isEmpty() && line.bin(1, 4, 5).isEmpty()
                    && site.view().trained(), "stock, kiln or commissioning changed");
                line.safe();
                LogUtils.getLogger().info("WASH971 catch first=2 reload=3 next=2 competing=0 kiln=0");
            }).thenSucceed();
    }
}
