package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Conduit ports in the manner of Ender IO: fluids, channels, filters, priority, stock levels, redstone and energy. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitPortGameTests {
    private static ChestBlockEntity chest(GameTestHelper h, BlockPos local) {
        h.setBlock(local, Blocks.CHEST);
        return (ChestBlockEntity) h.getBlockEntity(local);
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void wireCoversFilterBothDirectionsBeforeInversion(GameTestHelper h) {
        var center = new BlockPos(3, 1, 3);
        h.setBlock(center.west(2), Blocks.REDSTONE_BLOCK);
        h.setBlock(center.west(), LightingContent.WIRE.get());
        h.setBlock(center.east(), LightingContent.WIRE.get());
        var left = (RedAlloyWireEntity) h.getBlockEntity(center.west());
        var right = (RedAlloyWireEntity) h.getBlockEntity(center.east());
        var red = net.minecraft.world.item.DyeColor.RED;
        var blue = net.minecraft.world.item.DyeColor.BLUE;
        left.setCover(red);
        right.setCover(blue);
        var hub = conduit(h, center);
        var in = hub.port(ConduitDomain.REDSTONE, Direction.WEST);
        in.extract = true;
        in.extractChannel = blue.getId();
        var out = hub.port(ConduitDomain.REDSTONE, Direction.EAST);
        out.insert = true;
        out.insertChannel = red.getId();
        out.invert = true;
        hub.portsChanged();
        h.runAfterDelay(6, () -> {
            h.assertTrue(left.signal == 15 && ConduitRedstone.level(h.getLevel(), hub.getBlockPos(), blue.getId()) == 0,
                    "conduit read red on blue");
            h.assertTrue(right.signal == 0, "inversion powered a mismatched jacket");
            in.extractChannel = red.getId();
            out.invert = false;
            hub.portsChanged();
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(ConduitRedstone.level(h.getLevel(), hub.getBlockPos(), red.getId()) == 15 && right.signal == 0,
                    "conduit failed to isolate red output");
            right.setCover(red);
        });
        h.runAfterDelay(18, () -> {
            h.assertTrue(right.signal == 15, "matching wire did not receive red");
            right.setCover(blue);
            var state = right.getBlockState();
            ((RedAlloyWireBlock) state.getBlock()).tick(state, h.getLevel(), right.getBlockPos(), h.getLevel().random);
            h.assertTrue(right.signal == 0, "cached red pulse crossed a live jacket swap");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void labeledTrunkKeepsEveryChannelAndDeliversPower(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        var hub = conduit(h, at);
        h.setBlock(at.east(), LightingContent.WIRE.get());
        h.setBlock(at.east(2), PowerContent.BATTERIES.get(0).get());
        var tap = (RedAlloyWireEntity) h.getBlockEntity(at.east());
        var cell = (PowerBatteryEntity) h.getBlockEntity(at.east(2));
        var out = hub.port(ConduitDomain.REDSTONE, Direction.EAST);
        out.insert = true;
        hub.port(ConduitDomain.ENERGY, Direction.EAST).insert = true;
        hub.setCover(net.minecraft.world.item.DyeColor.YELLOW);
        hub.portsChanged();
        for (var color : net.minecraft.world.item.DyeColor.values()) {
            tap.setCover(color);
            out.insertChannel = color.getId();
            int[] signals = new int[16];
            signals[color.getId()] = 12;
            hub.emitChannels(signals);
            h.assertTrue(hub.emit(Direction.EAST) == 12, "yellow trunk filtered " + color);
        }
        var registry = h.getLevel().registryAccess();
        var copy = new CopperlineConduitEntity(hub.getBlockPos(), hub.getBlockState());
        copy.loadWithComponents(hub.getUpdateTag(registry), registry);
        h.assertTrue(copy.cover() == hub.cover(), "trunk label lost in client sync");
        int sent = FeNetwork.push(h.getLevel(), hub.getBlockPos(), 20, false);
        h.assertTrue(sent == 20 && cell.energy() == 20, "labeled conduit failed to feed a covered wire");
        hub.setCover(null);
        h.assertTrue(hub.emit(Direction.EAST) == 12 && out.insert, "removing the band changed the live port");
        h.succeed();
    }

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return (CopperlineConduitEntity) h.getBlockEntity(local);
    }

    private static int count(ChestBlockEntity chest, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(item)) n += chest.getItem(i).getCount();
        return n;
    }

    private static IFluidHandler tank(GameTestHelper h, BlockPos local) {
        var at = h.absolutePos(local);
        h.getLevel().setBlockAndUpdate(at, AllBlocks.FLUID_TANK.getDefaultState());
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
    }

    @GameTest(template = "test_room")
    public static void fourReadingsShareOneUpdateAndReverseWithoutChangingVolume(GameTestHelper h) {
        var c = conduit(h, new BlockPos(3, 2, 3));
        c.energyMoved(32);
        c.applyNetworkSummary(new SolarThermalNetwork.Summary(1, 1, 1, 24000, 0, 0,
                HeatLevel.NONE, HeatLevel.NONE, 0, 0, 0, 0, 0));
        int[] levels = new int[16];
        levels[2] = 3;
        levels[14] = 11;
        c.emitChannels(levels);
        c.fluidMoved(Fluids.LAVA, 250, Direction.DOWN, Direction.UP);
        c.fluidMoved(Fluids.LAVA, 250, Direction.UP, Direction.DOWN);
        var copy = new CopperlineConduitEntity(c.getBlockPos(), c.getBlockState());
        var registries = h.getLevel().registryAccess();
        copy.loadWithComponents(c.getUpdateTag(registries), registries);
        h.assertTrue(copy.heatLight() == 15 && copy.energyLight() == 6 && copy.signalLight() == 11
                && copy.fluidLight() == 8 && copy.displayedFluid() == Fluids.LAVA, "Channel readings interfered");
        h.assertTrue(copy.fluidDirection(Direction.UP) == -1 && copy.fluidDirection(Direction.DOWN) == 1,
                "Vertical pipe retained its previous direction");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 50)
    public static void currentFollowsOnlyDeliveredArmsAndExpires(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        var bend = conduit(h, pos);
        var first = conduit(h, pos.west());
        var unused = conduit(h, pos.east());
        var source = tank(h, pos.west(2));
        var sink = tank(h, pos.south());
        source.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        var drain = first.port(ConduitDomain.FLUID, Direction.WEST);
        drain.extract = true;
        bend.port(ConduitDomain.FLUID, Direction.SOUTH).insert = true;
        bend.setSideClosed(Direction.SOUTH, true);
        ConduitTransfer.fluids(h.getLevel(), first, Direction.WEST, drain);
        h.assertTrue(first.fluidLight() == 0 && bend.fluidLight() == 0, "Blocked delivery lit a pipe");
        bend.setSideClosed(Direction.SOUTH, false);
        ConduitTransfer.fluids(h.getLevel(), first, Direction.WEST, drain);
        drain.extract = false;
        first.portsChanged();
        h.assertTrue(!sink.getFluidInTank(0).isEmpty(), "No water delivered");
        h.assertTrue(first.fluidDirection(Direction.WEST) == -1 && first.fluidDirection(Direction.EAST) == 1,
                "Incorrect extraction direction");
        var copy = new CopperlineConduitEntity(bend.getBlockPos(), bend.getBlockState());
        var registries = h.getLevel().registryAccess();
        copy.loadWithComponents(bend.getUpdateTag(registries), registries);
        h.assertTrue(copy.displayedFluid() == Fluids.WATER && copy.fluidDirection(Direction.WEST) == -1
                && copy.fluidDirection(Direction.SOUTH) == 1 && copy.fluidDirection(Direction.EAST) == 0
                && unused.fluidLight() == 0, "The current missed the bend or lit a spare branch");
        h.assertTrue(!bend.saveWithoutMetadata(registries).contains("Lights"), "Saved a transient reading");
        h.runAfterDelay(15, () -> {
            h.assertTrue(bend.fluidLight() == 0 && bend.fluidDirection(Direction.SOUTH) == 0,
                    "The idle pipe retained its flow");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void aFluidFaceDrainsOneTankIntoAnother(GameTestHelper h) {
        var source = tank(h, new BlockPos(1, 1, 3));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        var push = conduit(h, new BlockPos(3, 1, 3));
        var target = tank(h, new BlockPos(4, 1, 3));
        h.assertTrue(source.fill(new FluidStack(Fluids.WATER, 4000), IFluidHandler.FluidAction.EXECUTE) == 4000, "could not fill the source tank");
        pull.port(ConduitDomain.FLUID, Direction.WEST).extract = true;
        pull.portsChanged();
        push.port(ConduitDomain.FLUID, Direction.EAST).insert = true;
        push.portsChanged();
        h.succeedWhen(() -> {
            h.assertTrue(source.getFluidInTank(0).isEmpty(), "source still holds " + source.getFluidInTank(0).getAmount() + " mB");
            h.assertTrue(target.getFluidInTank(0).is(Fluids.WATER) && target.getFluidInTank(0).getAmount() == 4000,
                    "target holds " + target.getFluidInTank(0).getAmount() + " mB");
            h.assertTrue(h.getBlockState(new BlockPos(2, 1, 3)).getValue(CopperlineConduitBlock.WEST) == CopperlineConduitBlock.Link.EXTRACT,
                    "no cog on the extracting fluid face");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void aFluidInsertFilterTurnsAwayOtherFluids(GameTestHelper h) {
        var source = tank(h, new BlockPos(1, 1, 3));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        var push = conduit(h, new BlockPos(3, 1, 3));
        var target = tank(h, new BlockPos(4, 1, 3));
        source.fill(new FluidStack(Fluids.LAVA, 2000), IFluidHandler.FluidAction.EXECUTE);
        pull.port(ConduitDomain.FLUID, Direction.WEST).extract = true;
        pull.portsChanged();
        var in = push.port(ConduitDomain.FLUID, Direction.EAST);
        in.insert = true;
        in.insertFilter.fluids[0] = new FluidStack(Fluids.WATER, 1000);
        push.portsChanged();
        h.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    h.assertTrue(target.getFluidInTank(0).isEmpty() && source.getFluidInTank(0).getAmount() == 2000, "lava passed a water-only filter");
                    in.insertFilter.deny = true;
                    push.portsChanged();
                })
                .thenWaitUntil(() -> h.assertTrue(target.getFluidInTank(0).getAmount() == 2000,
                        "lava did not pass once water was denied instead: " + target.getFluidInTank(0).getAmount()))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void channelsKeepTwoLinesApartOnOneNetwork(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 1, 3));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        var hub = conduit(h, new BlockPos(3, 1, 3));
        conduit(h, new BlockPos(3, 1, 2));
        conduit(h, new BlockPos(3, 1, 4));
        var red = chest(h, new BlockPos(4, 1, 2));
        var blue = chest(h, new BlockPos(4, 1, 4));
        source.setItem(0, new ItemStack(Items.FLINT, 32));
        var out = pull.port(ConduitDomain.ITEM, Direction.WEST);
        out.extract = true;
        out.extractChannel = net.minecraft.world.item.DyeColor.RED.getId();
        pull.portsChanged();
        var redIn = ((CopperlineConduitEntity) h.getBlockEntity(new BlockPos(3, 1, 2))).port(ConduitDomain.ITEM, Direction.EAST);
        redIn.insert = true;
        redIn.insertChannel = net.minecraft.world.item.DyeColor.RED.getId();
        var blueIn = ((CopperlineConduitEntity) h.getBlockEntity(new BlockPos(3, 1, 4))).port(ConduitDomain.ITEM, Direction.EAST);
        blueIn.insert = true;
        blueIn.insertChannel = net.minecraft.world.item.DyeColor.BLUE.getId();
        hub.portsChanged();
        h.succeedWhen(() -> {
            h.assertTrue(count(red, Items.FLINT) == 32, "the red receiver holds " + count(red, Items.FLINT));
            h.assertTrue(count(blue, Items.FLINT) == 0, "items crossed onto the blue channel");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void priorityFiltersAndStockLevelsSortASourceChest(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 1, 3));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        var first = conduit(h, new BlockPos(3, 1, 3));
        var second = conduit(h, new BlockPos(4, 1, 3));
        var near = chest(h, new BlockPos(3, 1, 4));
        var far = chest(h, new BlockPos(5, 1, 3));
        source.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        source.setItem(1, new ItemStack(Items.IRON_INGOT, 16));
        source.setItem(2, new ItemStack(Items.DIRT, 8));
        var out = pull.port(ConduitDomain.ITEM, Direction.WEST);
        out.extract = true;
        // The extract filter denies dirt, so it never leaves the source.
        out.extractFilter.deny = true;
        out.extractFilter.items[0] = new ItemStack(Items.DIRT);
        pull.portsChanged();
        // The far chest has the higher priority but only takes iron, and only up to ten.
        var farIn = second.port(ConduitDomain.ITEM, Direction.EAST);
        farIn.insert = true;
        farIn.priority = 5;
        farIn.insertFilter.limit = true;
        farIn.insertFilter.items[0] = new ItemStack(Items.IRON_INGOT, 10);
        second.portsChanged();
        first.port(ConduitDomain.ITEM, Direction.SOUTH).insert = true;
        first.portsChanged();
        h.succeedWhen(() -> {
            h.assertTrue(count(far, Items.IRON_INGOT) == 10 && count(far, Items.COBBLESTONE) == 0,
                    "the priority receiver holds " + count(far, Items.IRON_INGOT) + " iron and " + count(far, Items.COBBLESTONE) + " cobblestone");
            h.assertTrue(count(near, Items.IRON_INGOT) == 6 && count(near, Items.COBBLESTONE) == 64,
                    "the open receiver holds " + count(near, Items.IRON_INGOT) + " iron and " + count(near, Items.COBBLESTONE) + " cobblestone");
            h.assertTrue(count(source, Items.DIRT) == 8 && count(near, Items.DIRT) == 0, "denied dirt left the source");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void redstoneChannelsLightALampAndGateExtraction(GameTestHelper h) {
        var input = conduit(h, new BlockPos(2, 1, 1));
        conduit(h, new BlockPos(2, 1, 2));
        var hub = conduit(h, new BlockPos(2, 1, 3));
        var source = chest(h, new BlockPos(1, 1, 3));
        var target = chest(h, new BlockPos(2, 1, 4));
        h.setBlock(new BlockPos(3, 1, 3), Blocks.REDSTONE_LAMP);
        h.setBlock(new BlockPos(2, 2, 3), Blocks.REDSTONE_LAMP);
        source.setItem(0, new ItemStack(Items.FLINT, 16));
        int red = net.minecraft.world.item.DyeColor.RED.getId();
        var in = input.port(ConduitDomain.REDSTONE, Direction.WEST);
        in.extract = true;
        in.extractChannel = red;
        input.portsChanged();
        var lamp = hub.port(ConduitDomain.REDSTONE, Direction.EAST);
        lamp.insert = true;
        lamp.insertChannel = red;
        var inverted = hub.port(ConduitDomain.REDSTONE, Direction.UP);
        inverted.insert = true;
        inverted.insertChannel = red;
        inverted.invert = true;
        var pull = hub.port(ConduitDomain.ITEM, Direction.WEST);
        pull.extract = true;
        pull.control = ConduitPort.Control.WITH_SIGNAL;
        pull.signalChannel = red;
        hub.port(ConduitDomain.ITEM, Direction.SOUTH).insert = true;
        hub.portsChanged();
        h.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    h.assertFalse(h.getBlockState(new BlockPos(3, 1, 3)).getValue(RedstoneLampBlock.LIT), "the lamp lit with the red channel off");
                    h.assertTrue(h.getBlockState(new BlockPos(2, 2, 3)).getValue(RedstoneLampBlock.LIT), "the inverted output stayed dark");
                    h.assertTrue(count(source, Items.FLINT) == 16, "extraction ran without its red signal");
                    h.setBlock(new BlockPos(1, 1, 1), Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> {
                    h.assertTrue(h.getBlockState(new BlockPos(3, 1, 3)).getValue(RedstoneLampBlock.LIT), "the red channel did not light the lamp");
                    h.assertTrue(count(target, Items.FLINT) == 16, "the red signal did not start extraction");
                })
                .thenExecute(() -> h.setBlock(new BlockPos(1, 1, 1), Blocks.AIR))
                .thenWaitUntil(() -> {
                    h.assertFalse(h.getBlockState(new BlockPos(3, 1, 3)).getValue(RedstoneLampBlock.LIT), "the lamp stayed lit after the input went dark");
                    h.assertTrue(h.getBlockState(new BlockPos(2, 2, 3)).getValue(RedstoneLampBlock.LIT), "the inverted output did not relight");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void anEnergyFaceWithInsertOffFeedsNothing(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        var c = conduit(h, new BlockPos(2, 1, 3));
        h.setBlock(new BlockPos(3, 1, 3), PowerContent.BATTERIES.get(0).get());
        var cell = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
        c.port(ConduitDomain.ENERGY, Direction.EAST).insert = false;
        c.portsChanged();
        h.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    h.assertTrue(cell.energy() == 0, "energy reached a face with insert off: " + cell.energy());
                    c.port(ConduitDomain.ENERGY, Direction.EAST).insert = true;
                    c.portsChanged();
                })
                .thenWaitUntil(() -> h.assertTrue(cell.energy() > 0, "insert back on, but the battery stays empty"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void extractingFromABatteryNeverFillsAnotherBattery(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.BATTERIES.get(0).get());
        var full = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(1, 1, 3));
        full.setEnergy(100_000);
        var c = conduit(h, new BlockPos(2, 1, 3));
        h.setBlock(new BlockPos(3, 1, 3), PowerContent.BATTERIES.get(0).get());
        var empty = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
        var face = c.port(ConduitDomain.ENERGY, Direction.WEST);
        face.extract = true;
        face.control = ConduitPort.Control.ALWAYS;
        c.portsChanged();
        h.runAfterDelay(30, () -> {
            h.assertTrue(empty.energy() == 0 && full.energy() == 100_000, "an extracting face moved charge between batteries: "
                    + full.energy() + " / " + empty.energy());
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void portSettingsSurviveASaveAndDefaultsAreNotWritten(GameTestHelper h) {
        var c = conduit(h, new BlockPos(3, 1, 3));
        var reg = h.getLevel().registryAccess();
        h.assertTrue(c.saveWithoutMetadata(reg).getCompound("Ports").isEmpty(), "a fresh conduit wrote default ports");
        var p = c.port(ConduitDomain.FLUID, Direction.NORTH);
        p.insert = true;
        p.extract = true;
        p.insertChannel = 4;
        p.extractChannel = 9;
        p.control = ConduitPort.Control.NEVER;
        p.signalChannel = 14;
        p.priority = -7;
        p.roundRobin = false;
        p.selfFeed = true;
        p.speed = 6;
        p.extractFilter.deny = true;
        p.extractFilter.matchComponents = true;
        p.extractFilter.fluids[3] = new FluidStack(Fluids.LAVA, 2500);
        var r = c.port(ConduitDomain.REDSTONE, Direction.UP);
        r.insert = true;
        r.invert = true;
        r.strong = true;
        c.port(ConduitDomain.ITEM, Direction.EAST).insertFilter.items[8] = new ItemStack(Items.DIAMOND, 12);
        c.port(ConduitDomain.ENERGY, Direction.DOWN).insert = false;
        var tag = c.saveWithoutMetadata(reg);
        var copy = conduit(h, new BlockPos(4, 1, 3));
        copy.loadWithComponents(tag, reg);
        for (var domain : CopperlineConduitEntity.PORTS)
            for (var d : Direction.values()) {
                var a = c.port(domain, d).save(reg);
                var b = copy.port(domain, d).save(reg);
                h.assertTrue(a.equals(b), domain + " " + d + " did not survive: " + a + " vs " + b);
            }
        var back = copy.port(ConduitDomain.FLUID, Direction.NORTH);
        h.assertTrue(back.extractFilter.fluids[3].is(Fluids.LAVA) && back.extractFilter.fluids[3].getAmount() == 2500 && back.speed == 6,
                "the fluid sample or speed was lost");
        h.assertTrue(!copy.port(ConduitDomain.ENERGY, Direction.DOWN).insert && copy.port(ConduitDomain.ENERGY, Direction.UP).insert,
                "energy insert did not keep its per-face setting");
        var old = new CompoundTag();
        old.putInt("ItemModes", CopperlineConduitEntity.ItemMode.EXTRACT.ordinal() << (2 * Direction.WEST.ordinal()));
        copy.loadWithComponents(old, reg);
        h.assertTrue(copy.itemMode(Direction.WEST) == CopperlineConduitEntity.ItemMode.EXTRACT && !copy.port(ConduitDomain.FLUID, Direction.NORTH).active(),
                "an item mode saved before ports did not load as an extracting face");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void oneArmFeedsTopAndSideAndPullsBottom(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        var source = chest(h, pos.west());
        var sink = chest(h, pos.south());
        var c = conduit(h, pos);
        h.setBlock(pos.east(), Blocks.FURNACE);
        var furnace = (net.minecraft.world.Container)h.getBlockEntity(pos.east());
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT));
        source.setItem(0, new ItemStack(Items.COAL));
        source.setItem(1, new ItemStack(Items.RAW_IRON));
        var ore = c.port(ConduitDomain.ITEM, Direction.WEST);
        var fuel = c.rule(ConduitDomain.ITEM, Direction.WEST, Direction.EAST, 1);
        ore.extract = fuel.extract = true;
        ore.extractFilter.items[0] = new ItemStack(Items.RAW_IRON);
        fuel.extractFilter.items[0] = new ItemStack(Items.COAL);
        c.rule(ConduitDomain.ITEM, Direction.EAST, Direction.UP, 0).insert = true;
        c.rule(ConduitDomain.ITEM, Direction.EAST, Direction.NORTH, 1).insert = true;
        var bottom = c.rule(ConduitDomain.ITEM, Direction.EAST, Direction.DOWN, 2);
        bottom.extract = true;
        c.rule(ConduitDomain.ITEM, Direction.SOUTH, Direction.NORTH, 2).insert = true;
        c.portsChanged();
        h.assertTrue(c.faceFlow(Direction.EAST, Direction.UP) == 1 && c.faceFlow(Direction.EAST, Direction.DOWN) == 2,
                "wrong exposed face indicators");
        var level = h.getLevel();
        ConduitTransfer.items(level, c, Direction.WEST, ore);
        ConduitTransfer.items(level, c, Direction.WEST, fuel);
        ConduitTransfer.items(level, c, Direction.EAST, bottom);
        h.assertTrue(furnace.getItem(0).is(Items.RAW_IRON), "top did not accept ore");
        h.assertTrue(furnace.getItem(1).is(Items.COAL), "side did not accept fuel");
        h.assertTrue(count(sink, Items.IRON_INGOT) == 1, "bottom did not supply output");
        var data = ConduitTurnProcessor.turn(c.saveWithoutMetadata(level.registryAccess()),
                net.minecraft.world.level.block.Mirror.NONE, net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
        var copy = new CopperlineConduitEntity(c.getBlockPos(), c.getBlockState());
        copy.loadWithComponents(data, level.registryAccess());
        var saved = copy.rule(ConduitDomain.ITEM, Direction.NORTH, Direction.SOUTH, 1);
        h.assertTrue(saved.extract && saved.extractChannel == 1 && saved.extractFilter.items[0].is(Items.COAL), "lost second colour");
        h.assertTrue(copy.rule(ConduitDomain.ITEM, Direction.SOUTH, Direction.EAST, 1).insert, "target did not turn with arm");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void alternateFluidAndEnergyFacesRespectArmClosure(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        var c = conduit(h, pos);
        var source = tank(h, pos.west());
        var sink = tank(h, pos.east());
        source.fill(new FluidStack(Fluids.WATER, 1000), IFluidHandler.FluidAction.EXECUTE);
        var drain = c.rule(ConduitDomain.FLUID, Direction.WEST, Direction.DOWN, 4);
        drain.extract = true;
        c.rule(ConduitDomain.FLUID, Direction.EAST, Direction.UP, 4).insert = true;
        h.setBlock(pos.south(), PowerContent.BATTERIES.get(0).get());
        c.port(ConduitDomain.ENERGY, Direction.SOUTH).insert = false;
        var fe = c.rule(ConduitDomain.ENERGY, Direction.SOUTH, Direction.WEST, 0);
        h.assertTrue(!fe.insert, "extra energy access must be opt-in");
        fe.insert = true;
        c.portsChanged();
        var level = h.getLevel();
        ConduitTransfer.fluids(level, c, Direction.WEST, drain);
        int moved = sink.getFluidInTank(0).getAmount();
        h.assertTrue(moved > 0, "no alternate fluid route");
        h.assertTrue(FeNetwork.push(level, c.getBlockPos(), 20, false) == 20, "no alternate FE delivery");
        c.setSideClosed(Direction.EAST, true);
        c.setSideClosed(Direction.SOUTH, true);
        ConduitTransfer.fluids(level, c, Direction.WEST, drain);
        h.assertTrue(sink.getFluidInTank(0).getAmount() == moved, "fluid crossed a closed arm");
        h.assertTrue(FeNetwork.push(level, c.getBlockPos(), 20, false) == 0, "FE crossed a closed arm");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void signalOnlyOnChosenMachineFace(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        var c = conduit(h, pos);
        h.setBlock(pos.west(), Blocks.REDSTONE_BLOCK);
        h.setBlock(pos.east(), Blocks.REDSTONE_LAMP);
        var target = h.absolutePos(pos.east());
        c.port(ConduitDomain.REDSTONE, Direction.WEST).extract = true;
        var out = c.rule(ConduitDomain.REDSTONE, Direction.EAST, Direction.UP, 0);
        out.insert = out.strong = true;
        c.portsChanged();
        var level = h.getLevel();
        ConduitRedstone.refresh(level, c.getBlockPos());
        h.assertTrue(level.getSignal(target.above(), Direction.UP) == 15 && level.getDirectSignal(target.above(), Direction.UP) == 15,
                "missing virtual signal");
        h.assertTrue(level.getSignal(target.above(), Direction.NORTH) == 0 && c.emit(Direction.EAST) == 0, "signal leaked");
        h.assertTrue(level.getBlockState(target).getValue(RedstoneLampBlock.LIT), "lamp did not update");
        c.setSideClosed(Direction.EAST, true);
        h.assertTrue(level.getSignal(target.above(), Direction.UP) == 0, "closed arm left power behind");
        h.succeed();
    }
}
