package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitPullGameTests {
    private static final Direction IN = Direction.WEST, OUT = Direction.EAST;

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return (CopperlineConduitEntity) h.getLevel().getBlockEntity(pos);
    }

    private static ConduitPort pull(CopperlineConduitEntity node, ConduitDomain domain) {
        var p = node.port(domain, IN);
        p.extract = true;
        p.control = ConduitPort.Control.ALWAYS;
        p.speed = ConduitPort.speeds(domain) - 1;
        node.port(domain, OUT).insert = true;
        return p;
    }

    @GameTest(template = "test_room", timeoutTicks = 180)
    public static void idleSourcesAndFullReceiversRecoverOnTheNextPull(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var source = ConduitTestEndpoint.place(h.getLevel(), pos.west(), 1, 1);
        var sink = ConduitTestEndpoint.place(h.getLevel(), pos.east(), 1, 1);
        var node = conduit(h, pos);
        pull(node, ConduitDomain.ITEM);
        pull(node, ConduitDomain.FLUID);
        pull(node, ConduitDomain.ENERGY);
        node.portsChanged();

        // Let initial arm updates settle. Each domain polls once every five ticks.
        h.runAtTickTime(20, () -> {
            source.itemProbes = source.tankReads = source.energyProbes = 0;
            sink.itemLookups = sink.fluidLookups = 0;
        });
        h.runAtTickTime(120, () -> {
            h.assertTrue(source.itemProbes == 20 && source.tankReads == 20 && source.energyProbes == 20,
                    "lost scheduled polls while empty");
            h.assertTrue(sink.itemLookups == 0 && sink.fluidLookups == 0 && node.fluidLight() == 0,
                    "an idle pull resolved a receiver or lit a pipe");
            source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 7));
            source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 700));
            source.energy.receiveEnergy(300, false);
        });
        h.runAtTickTime(125, () -> {
            h.assertTrue(source.items.getStackInSlot(0).isEmpty() && source.tanks[0].isEmpty()
                    && source.energy.getEnergyStored() == 0, "silent refill missed its next pull");
            h.assertTrue(sink.items.getStackInSlot(0).getCount() == 7 && sink.tanks[0].getFluidAmount() == 700
                    && sink.energy.getEnergyStored() == 300, "refill did not balance");
            sink.itemLookups = sink.fluidLookups = 0;
        });
        h.runAtTickTime(145, () -> {
            h.assertTrue(source.itemProbes == 25 && source.tankReads == 25 && source.energyProbes == 25
                    && sink.itemLookups == 0 && sink.fluidLookups == 0 && node.fluidLight() == 0,
                    "empty again should poll without resolving or displaying traffic");
            sink.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
            sink.tanks[0].setFluid(new FluidStack(Fluids.WATER, sink.tanks[0].getCapacity()));
            source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 8));
            source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 800));
        });
        h.runAtTickTime(155, () -> {
            h.assertTrue(source.items.getStackInSlot(0).getCount() == 8 && source.tanks[0].getFluidAmount() == 800
                    && node.fluidLight() == 0, "blocked delivery consumed stock or lit a pipe");
            sink.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 61));
            sink.tanks[0].setFluid(new FluidStack(Fluids.WATER, sink.tanks[0].getCapacity() - 300));
        });
        h.runAtTickTime(160, () -> {
            h.assertTrue(source.items.getStackInSlot(0).getCount() == 5 && source.tanks[0].getFluidAmount() == 500
                    && sink.items.getStackInSlot(0).getCount() == 64
                    && sink.tanks[0].getSpace() == 0 && node.fluidLight() > 0,
                    "partial capacity was missed or the actual transfer did not balance");
            h.succeed();
        });
    }

    /** One matching receiver, so each synchronous discovery must resolve its capability exactly once. */
    @GameTest(template = "test_room")
    public static void ineligibleOffersStayLocalAndARejectedOfferDoesNotEndThePull(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 2, 2);
        var sink = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        var node = conduit(h, pos);
        var item = pull(node, ConduitDomain.ITEM);
        var fluid = pull(node, ConduitDomain.FLUID);
        source.items.setStackInSlot(0, new ItemStack(Items.DIRT, 4));
        source.tanks[0].setFluid(new FluidStack(Fluids.LAVA, 400));
        sink.itemLookups = sink.fluidLookups = 0;
        source.locked = true;
        ConduitTransfer.items(level, node, IN, item);
        ConduitTransfer.fluids(level, node, IN, fluid);
        h.assertTrue(source.drainProbes == 1, "the non-drainable tank was not probed");
        source.locked = false;
        item.extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        fluid.extractFilter.fluids[0] = new FluidStack(Fluids.WATER, 1);
        ConduitTransfer.items(level, node, IN, item);
        ConduitTransfer.fluids(level, node, IN, fluid);
        item.extractFilter.limit = fluid.extractFilter.limit = true;
        item.extractFilter.items[0] = new ItemStack(Items.DIRT, 4);
        fluid.extractFilter.fluids[0] = new FluidStack(Fluids.LAVA, 400);
        ConduitTransfer.items(level, node, IN, item);
        ConduitTransfer.fluids(level, node, IN, fluid);
        h.assertTrue(source.itemProbes == 6 && source.drainProbes == 1 && source.tankReads == 8,
                "expected one pass per pull plus a two-tank reserve count");
        h.assertTrue(sink.itemLookups == 0 && sink.fluidLookups == 0 && item.cursor == 0 && fluid.cursor == 0,
                "locked, filtered or fully reserved stock triggered discovery or delivery");

        item.extractFilter.clear();
        fluid.extractFilter.clear();
        source.items.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 3));
        source.tanks[1].setFluid(new FluidStack(Fluids.WATER, 300));
        node.port(ConduitDomain.ITEM, OUT).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        node.port(ConduitDomain.FLUID, OUT).insertFilter.fluids[0] = new FluidStack(Fluids.WATER, 1);
        ConduitTransfer.items(level, node, IN, item);
        ConduitTransfer.fluids(level, node, IN, fluid);
        h.assertTrue(sink.itemLookups == 1 && sink.fluidLookups == 1 && source.itemProbes == 8
                && source.tankReads == 10 && source.drainProbes == 3, "repeated discovery or source scan");
        h.assertTrue(source.items.getStackInSlot(0).getCount() == 4 && source.items.getStackInSlot(1).isEmpty()
                && sink.items.getStackInSlot(0).is(Items.IRON_INGOT) && sink.items.getStackInSlot(0).getCount() == 3,
                "rejected dirt blocked or changed the iron transfer");
        h.assertTrue(source.tanks[0].getFluidAmount() == 400 && source.tanks[1].isEmpty()
                && sink.tanks[0].getFluid().is(Fluids.WATER) && sink.tanks[0].getFluidAmount() == 300,
                "rejected lava blocked or changed the water transfer");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void priorityStillWinsAfterTheAlternateReceivesABatch(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 1, 1);
        var preferred = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        var alternate = ConduitTestEndpoint.place(level, pos.north(), 1, 1);
        var node = conduit(h, pos);
        var item = pull(node, ConduitDomain.ITEM);
        var fluid = pull(node, ConduitDomain.FLUID);
        for (var domain : new ConduitDomain[]{ConduitDomain.ITEM, ConduitDomain.FLUID}) {
            node.port(domain, OUT).priority = 1;
            node.port(domain, Direction.NORTH).insert = true;
        }
        // North sorts before east at equal priority. Disable rotation so it cannot mask a lost priority.
        item.roundRobin = fluid.roundRobin = false;
        preferred.items.setStackInSlot(0, new ItemStack(Items.DIRT, 64));
        preferred.tanks[0].setFluid(new FluidStack(Fluids.LAVA, 1000));
        for (var target : new ConduitTestEndpoint[]{alternate, preferred}) {
            source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 9));
            source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 900));
            ConduitTransfer.items(level, node, IN, item);
            ConduitTransfer.fluids(level, node, IN, fluid);
            h.assertTrue(target.items.getStackInSlot(0).getCount() == 9 && target.tanks[0].getFluidAmount() == 900
                    && source.items.getStackInSlot(0).isEmpty() && source.tanks[0].isEmpty(),
                    "alternate or recovered higher-priority receiver missed its batch");
            if (target == alternate) {
                h.assertTrue(preferred.items.getStackInSlot(0).getCount() == 64 && preferred.tanks[0].getFluidAmount() == 1000,
                        "rejected delivery changed incompatible stock");
                preferred.items.setStackInSlot(0, ItemStack.EMPTY);
                preferred.tanks[0].setFluid(FluidStack.EMPTY);
            }
        }
        h.assertTrue(alternate.items.getStackInSlot(0).getCount() == 9 && alternate.tanks[0].getFluidAmount() == 900,
                "alternate received more than the first batch");
        h.succeed();
    }
}
