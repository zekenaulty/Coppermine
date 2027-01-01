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
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashAssayGameTests {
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
            tails.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                .set(DataComponents.LOCK, LockCode.NO_LOCK).build());
            level.setBlockAndUpdate(tails.getBlockPos(), tails.getBlockState().setValue(BarrelBlock.FACING, Direction.NORTH));
        }).thenIdle(45).thenExecute(() -> {
            held.run();
            rack(line, 1, 7);
            for (int i = 0; i < tails.getContainerSize(); i++) tails.setItem(i, new ItemStack(Items.STONE, 64));
            tails.setItem(3, new ItemStack(Items.FLINT, 62));
        }).thenWaitUntil(() -> h.assertTrue(tails.countItem(Items.FLINT) == 64, "did not take two " + snapshot(washer)))
            .thenIdle(45).thenExecute(() -> {
                var state = snapshot(washer);
                h.assertTrue(state.equals(partial) && metal.isEmpty() && other.isEmpty(), "unexpected remainder " + state);
                washer.readModule(state, level.registryAccess());
                tails.removeItemNoUpdate(0);
            }).thenWaitUntil(() -> h.assertTrue(metal.countItem(tin.getItem()) == 2, "metal delivery"))
            .thenIdle(60).thenExecute(() -> {
                h.assertTrue(tails.countItem(Items.FLINT) == 67 && metal.countItem(tin.getItem()) == 2
                    && other.isEmpty() && snapshot(washer).isEmpty() && line.bin(1, 1, 6).isEmpty()
                    && site.view().trained(), "stock, kiln or commissioning changed");
                line.safe();
                LogUtils.getLogger().info("WASH971 catch first=2 reload=3 next=2 competing=0 kiln=0");
            }).thenSucceed();
    }
}
