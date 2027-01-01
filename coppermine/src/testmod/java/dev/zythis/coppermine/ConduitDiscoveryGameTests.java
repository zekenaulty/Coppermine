package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitDomain.FLUID;
import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Geometry can be shared until the conduits or loaded chunks change. Capabilities, settings and decisions must stay live. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitDiscoveryGameTests {
    private static final String BATCH = "conduit_discovery";
    private static final Direction IN = Direction.WEST, OUT = Direction.SOUTH;

    private record Line(CopperlineConduitEntity node, CopperlineConduitEntity end, ConduitTestEndpoint source,
                        ConduitTestEndpoint near, ConduitTestEndpoint far) {
        ConduitPort rule(ConduitDomain d, int n) { return node.rule(d, IN, Direction.EAST, n); }
        void configure() {
            end.portsChanged();
            node.portsChanged();
        }
        void pulse(GameTestHelper h, ConduitDomain d) {
            node.port(d, IN).schedule.pull(h.getLevel(), node, IN, 0);
        }
    }

    private static Line line(GameTestHelper h, ConduitDomain domain) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 3, 3));
        var source = ConduitTestEndpoint.place(level, pos.west(), 2, 1);
        var near = ConduitTestEndpoint.place(level, pos.south(), 1, 1);
        var far = ConduitTestEndpoint.place(level, pos.east().south(), 1, 1);
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(), SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var end = (CopperlineConduitEntity) level.getBlockEntity(pos.east());
        var line = new Line(node, end, source, near, far);
        for (int i = 0; i < 2; i++) {
            var port = line.rule(domain, i);
            port.extract = true;
            port.control = ConduitPort.Control.ALWAYS;
            port.speed = ConduitPort.speeds(domain) - 1;
        }
        node.port(domain, OUT).insert = true;
        end.rule(domain, OUT, Direction.NORTH, 1).insert = true;
        return line;
    }

    private static int amount(ConduitTestEndpoint endpoint) { return endpoint.items.getStackInSlot(0).getCount(); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void failedWriteCanCloseAnotherColorsRoute(GameTestHelper h) {
        var line = line(h, ITEM);
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        // Prime the adaptive path with two read-only refusals, then open both receivers
        // silently. A cold first walk would not yet have a second colour to invalidate.
        line.near.items.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        line.far.items.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        line.configure();
        line.near.itemLookups = line.far.itemLookups = 0;
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.source) == 64 && line.near.itemLookups > 0 && line.far.itemLookups > 0,
                "both blocked colours must participate");
        line.near.items.setStackInSlot(0, ItemStack.EMPTY);
        line.far.items.setStackInSlot(0, ItemStack.EMPTY);
        line.near.rejectCommit = true;
        line.near.beforeInsert = () -> line.end.setSideClosed(Direction.WEST, true);
        line.pulse(h, ITEM);
        h.assertTrue(line.end.isSideClosed(Direction.WEST) && amount(line.source) == 64 && amount(line.near) == 0
                && amount(line.far) == 0 && line.rule(ITEM, 0).cursor == 0 && line.rule(ITEM, 1).cursor == 0,
                "a late refusal left a stale route or spent a turn");
        line.end.setSideClosed(Direction.WEST, false);
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.source) == 0 && amount(line.far) == 64, "reopened receiver missed its turn");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changingSelfFeedChangesTheWalkExclusion(GameTestHelper h) {
        var line = line(h, ITEM);
        var port = line.rule(ITEM, 0);
        port.insert = true;
        line.configure();
        var level = h.getLevel();
        var pos = line.node.getBlockPos();
        var source = pos.west();
        var pull = new ConduitRoutes.Known();
        for (boolean allow : new boolean[]{false, true, false}) {
            port.selfFeed = allow;
            var shared = ConduitRoutes.Known.find(pull, level, pos, source, port);
            var fresh = ConduitRoutes.receivers(level, pos, ITEM, 0, allow ? new BlockPos[0] : new BlockPos[]{source});
            h.assertTrue(shared.equals(fresh) && shared.stream().anyMatch(r -> r.pos().equals(source)) == allow,
                    "self-feed did not match the independent walk");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fallbackInOneColorResolvesTheInventoryAgain(GameTestHelper h) {
        var line = line(h, ITEM);
        line.rule(ITEM, 1).extractChannel = 0;
        line.rule(ITEM, 0).extractFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.rule(ITEM, 1).extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        line.node.port(ITEM, OUT).insertFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 32));
        line.source.items.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 32));
        line.configure();
        line.near.itemLookups = line.far.itemLookups = 0;
        line.pulse(h, ITEM);
        h.assertTrue(line.near.itemLookups == 2 && line.far.itemLookups == 0 && amount(line.source) == 32
                && line.source.items.getStackInSlot(1).isEmpty() && amount(line.near) == 32
                && line.near.items.getStackInSlot(0).is(Items.GOLD_INGOT), "cached a handler or resolved an unrelated color");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void sharedFluidWalkPreservesDirectionsAndSilentRecovery(GameTestHelper h) {
        var line = line(h, FLUID);
        line.near.tanks[0].setFluid(new FluidStack(Fluids.LAVA, 320_000));
        line.far.tanks[0].setFluid(new FluidStack(Fluids.LAVA, 320_000));
        line.configure();
        line.pulse(h, FLUID);
        line.source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 20_000));
        line.pulse(h, FLUID);
        h.assertTrue(line.source.tanks[0].getFluidAmount() == 20_000 && line.node.fluidLight() == 0,
                "a full receiver took water");
        line.far.tanks[0].setFluid(FluidStack.EMPTY);
        line.pulse(h, FLUID);
        h.assertTrue(line.source.tanks[0].isEmpty() && line.far.tanks[0].getFluidAmount() == 20_000
                && line.far.tanks[0].getFluid().is(Fluids.WATER) && line.near.tanks[0].getFluidAmount() == 320_000
                && line.node.fluidDirection(Direction.EAST) == 1 && line.end.fluidDirection(Direction.WEST) == -1
                && line.end.fluidDirection(OUT) == 1, "missed the silently reopened route or its flow");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void sameCoordinatesDoNotKeepAnOldReceiver(GameTestHelper h) {
        var line = line(h, ITEM);
        var pos = line.end.getBlockPos().south();
        line.near.items.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        line.far.items.setStackInSlot(0, new ItemStack(Items.COAL, 64));
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        line.configure();
        line.pulse(h, ITEM);
        var level = h.getLevel();
        line.far.items.setStackInSlot(0, ItemStack.EMPTY);
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        var replacement = ConduitTestEndpoint.place(level, pos, 1, 1);
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.source) == 0 && amount(line.far) == 0 && amount(replacement) == 64,
                "old handler received a later pull");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void channelDiscoveryMatchesIndependentWalksInPriorityOrder(GameTestHelper h) {
        var line = line(h, FLUID);
        for (int i = 0; i < 16; i++) {
            var near = line.node.rule(FLUID, OUT, Direction.NORTH, i);
            var far = line.end.rule(FLUID, OUT, Direction.NORTH, i);
            near.insert = far.insert = true;
            far.priority = i % 3 - 1;
        }
        line.configure();
        var pull = new ConduitRoutes.Known();
        var pos = line.node.getBlockPos();
        var level = h.getLevel();
        for (int i = 0; i < 16; i++) {
            var p = line.rule(FLUID, i);
            var shared = ConduitRoutes.Known.find(pull, level, pos, pos.west(), p);
            var fresh = ConduitRoutes.receivers(level, pos, FLUID, i, true, pos.west());
            h.assertTrue(shared.size() == 2 && shared.equals(fresh)
                    && shared.getFirst().route().blocks().equals(i % 3 == 2 ? List.of(pos, pos.east()) : List.of(pos)),
                    "channel " + i + " lost priority, distance or trace");
        }
        h.succeed();
    }

    private static Line twoStacks(GameTestHelper h) {
        var line = line(h, ITEM);
        line.rule(ITEM, 1).extract = false;
        line.node.port(ITEM, OUT).priority = 3;
        line.node.port(ITEM, OUT).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        line.end.rule(ITEM, OUT, Direction.NORTH, 1).insertChannel = 0;
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 16));
        line.source.items.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 16));
        return line;
    }

    private static void noDrops(GameTestHelper h, Line line) {
        var area = new AABB(line.node.getBlockPos()).inflate(2);
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, area).isEmpty(), "unexpected loose items");
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void neverCreditADetachedBarrelBetweenSlots(GameTestHelper h) {
        var line = twoStacks(h);
        var level = h.getLevel();
        var far = line.end.getBlockPos().south();
        level.setBlockAndUpdate(far, Blocks.BARREL.defaultBlockState());
        var old = (BarrelBlockEntity) level.getBlockEntity(far);
        line.near.beforeInsert = () -> {
            level.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(far, Blocks.BARREL.defaultBlockState());
        };
        line.configure();
        line.pulse(h, ITEM);
        var live = (BarrelBlockEntity) level.getBlockEntity(far);
        h.assertTrue(old != live && old.isRemoved() && amount(line.near) == 16 && amount(line.source) == 0,
                "the first 16 iron should trigger barrel replacement");
        int left = line.source.items.getStackInSlot(1).getCount();
        int detached = old.countItem(Items.GOLD_INGOT), delivered = live.countItem(Items.GOLD_INGOT);
        h.assertTrue(detached == 0 && delivered + left == 16,
                "gold left=" + left + " detached=" + detached + " live=" + delivered);
        noDrops(h, line);
        line.pulse(h, ITEM);
        h.assertTrue(live.countItem(Items.GOLD_INGOT) == 16 && line.source.items.getStackInSlot(1).isEmpty(),
                "replacement barrel missed gold");
        noDrops(h, line);
        h.succeed();
    }

    private static void replaceSource(GameTestHelper h, Line line) {
        var current = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().west(), 2, 1);
        current.items.setStackInSlot(1, line.source.items.getStackInSlot(1).copy());
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void neverDebitRetiredSourceSlots(GameTestHelper h) {
        var line = twoStacks(h);
        line.near.beforeInsert = () -> replaceSource(h, line);
        line.configure();
        line.pulse(h, ITEM);
        var live = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                line.node.getBlockPos().west(), Direction.EAST);
        h.assertTrue(live != null && live != line.source.items && amount(line.near) == 16 && amount(line.source) == 0
                && live.getStackInSlot(0).isEmpty(), "missing source change after iron");
        int retired = line.source.items.getStackInSlot(1).getCount();
        int left = live.getStackInSlot(1).getCount();
        h.assertTrue(retired == 16 && left + amount(line.far) == 16,
                "gold left=" + left + " retired=" + retired + " delivered=" + amount(line.far));
        noDrops(h, line);
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.far) == 16 && live.getStackInSlot(1).isEmpty(), "missed live source");
        noDrops(h, line);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refusalReturnsToLiveSourceAndClosesPathForNextSlot(GameTestHelper h) {
        var line = twoStacks(h);
        line.near.rejectCommit = true;
        line.near.beforeInsert = () -> {
            replaceSource(h, line);
            line.end.setSideClosed(Direction.WEST, true);
        };
        line.configure();
        line.pulse(h, ITEM);
        var live = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                line.node.getBlockPos().west(), Direction.EAST);
        h.assertTrue(live != null && live != line.source.items && line.end.isSideClosed(Direction.WEST), "no callback");
        int returned = live.getStackInSlot(0).getCount(), left = live.getStackInSlot(1).getCount();
        h.assertTrue(amount(line.near) == 0 && amount(line.source) == 0 && returned == 16 && left == 16
                && amount(line.far) == 0 && line.rule(ITEM, 0).cursor == 0,
                "iron returned=" + returned + " retired=" + amount(line.source) + " gold left=" + left
                        + " across closed edge=" + amount(line.far));
        noDrops(h, line);
        line.near.rejectCommit = false;
        line.end.setSideClosed(Direction.WEST, false);
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.near) == 16 && amount(line.far) == 16 && live.getStackInSlot(0).isEmpty()
                && live.getStackInSlot(1).isEmpty(), "did not resume");
        noDrops(h, line);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fluidEndpointReplacedBetweenTanks(GameTestHelper h) {
        var line = line(h, FLUID);
        var source = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().west(), 1, 2);
        line.rule(FLUID, 1).extract = false;
        line.node.port(FLUID, OUT).priority = 3;
        line.end.rule(FLUID, OUT, Direction.NORTH, 1).insertChannel = 0;
        source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 250));
        source.tanks[1].setFluid(new FluidStack(Fluids.LAVA, 250));
        var current = new ConduitTestEndpoint[1];
        line.near.receiver = new FluidTank(1000) {
            @Override public int fill(FluidStack stack, FluidAction action) {
                int n = super.fill(stack, action);
                if (action.execute() && n > 0)
                    current[0] = ConduitTestEndpoint.place(h.getLevel(), line.end.getBlockPos().south(), 1, 1);
                return n;
            }
        };
        line.configure();
        line.pulse(h, FLUID);
        h.assertTrue(current[0] != null && line.near.receiver.getFluidAmount() == 250 && source.tanks[0].isEmpty(), "no first fill");
        int detached = line.far.tanks[0].getFluidAmount(), live = current[0].tanks[0].getFluidAmount();
        int left = source.tanks[1].getFluidAmount();
        h.assertTrue(detached == 0 && live + left == 250,
                "lava left=" + left + " detached=" + detached + " live=" + live);
        line.pulse(h, FLUID);
        h.assertTrue(current[0].tanks[0].getFluidAmount() == 250 && current[0].tanks[0].getFluid().is(Fluids.LAVA)
                && source.tanks[1].isEmpty(), "did not resume lava transfer");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refundToFullReplacementDropsOnce(GameTestHelper h) {
        var line = twoStacks(h);
        line.near.rejectCommit = true;
        line.near.beforeInsert = () -> {
            var next = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().west(), 2, 1);
            next.items.setStackInSlot(0, new ItemStack(Items.COAL, 64));
            next.items.setStackInSlot(1, line.source.items.getStackInSlot(1).copy());
            line.end.setSideClosed(Direction.WEST, true);
        };
        line.configure();
        line.pulse(h, ITEM);
        var live = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,
                line.node.getBlockPos().west(), Direction.EAST);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(line.node.getBlockPos()).inflate(2));
        h.assertTrue(live != null && live.getStackInSlot(0).is(Items.COAL) && live.getStackInSlot(0).getCount() == 64
                && live.getStackInSlot(1).getCount() == 16 && amount(line.source) == 0 && amount(line.near) == 0
                && amount(line.far) == 0, "full replacement changed or refund reached a retired source");
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(Items.IRON_INGOT)
                && drops.getFirst().getItem().getCount() == 16, "expected one stack of 16 refused iron");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void rejectedAndPartialFillsReturnToLiveTank(GameTestHelper h) {
        var line = line(h, FLUID);
        line.rule(FLUID, 1).extract = false;
        line.configure();
        for (int accepted : new int[]{0, 100}) {
            var source = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().west(), 1, 1);
            source.tanks[0].setFluid(new FluidStack(Fluids.WATER, 250));
            var live = new ConduitTestEndpoint[1];
            line.near.receiver = new FluidTank(1000) {
                @Override public int fill(FluidStack stack, FluidAction action) {
                    if (!action.execute()) return super.fill(stack, action);
                    live[0] = ConduitTestEndpoint.place(h.getLevel(), line.node.getBlockPos().west(), 1, 1);
                    return accepted == 0 ? 0 : super.fill(stack.copyWithAmount(accepted), action);
                }
            };
            line.pulse(h, FLUID);
            h.assertTrue(live[0] != null && line.near.receiver.getFluidAmount() == accepted, "unexpected fill");
            int returned = live[0].tanks[0].getFluidAmount(), retired = source.tanks[0].getFluidAmount();
            h.assertTrue(returned == 250 - accepted && retired == 0 && live[0].tanks[0].getFluid().is(Fluids.WATER),
                    "water accepted=" + accepted + " returned=" + returned + " retired=" + retired);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void closingSourceAlsoStopsNextColor(GameTestHelper h) {
        var line = line(h, ITEM);
        line.source.items.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        line.near.rejectCommit = true;
        line.near.beforeInsert = () -> line.node.setSideClosed(IN, true);
        line.configure();
        line.pulse(h, ITEM);
        h.assertTrue(line.node.isSideClosed(IN) && amount(line.source) == 64 && amount(line.far) == 0
                && amount(line.near) == 0, "closed source delivered " + amount(line.far));
        noDrops(h, line);
        line.node.setSideClosed(IN, false);
        line.pulse(h, ITEM);
        h.assertTrue(amount(line.source) == 0 && amount(line.far) == 64, "reopened source missed its turn");
        h.succeed();
    }
}
