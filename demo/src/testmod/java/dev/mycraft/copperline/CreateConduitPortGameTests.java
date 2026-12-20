package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.chute.SmartChuteBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Native handlers from the pinned Create jar, without emulated inventories or private field access. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class CreateConduitPortGameTests {
    @GameTest(template="test_room")
    public static void nativeProcessingPortsExposeTheirOwnFaceRestrictions(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        for (var block : java.util.List.of(AllBlocks.CHUTE, AllBlocks.SMART_CHUTE, AllBlocks.DEPOT,
                AllBlocks.MILLSTONE, AllBlocks.BASIN, AllBlocks.PACKAGER, AllBlocks.MECHANICAL_CRAFTER,
                AllBlocks.MECHANICAL_SAW, AllBlocks.ITEM_DRAIN, AllBlocks.SPOUT)) {
            level.setBlockAndUpdate(at, block.getDefaultState());
            for (var face : Direction.values()) {
                boolean items = block != AllBlocks.SPOUT && (block == AllBlocks.ITEM_DRAIN ? face.getAxis().isHorizontal()
                        : block != AllBlocks.MECHANICAL_SAW || face != Direction.DOWN);
                boolean fluid = block == AllBlocks.BASIN || block == AllBlocks.ITEM_DRAIN && face != Direction.UP
                        || block == AllBlocks.SPOUT && face != Direction.DOWN;
                h.assertTrue((level.getCapability(Capabilities.ItemHandler.BLOCK, at, face) != null) == items,
                        "item exposure on " + block.getId() + " " + face);
                h.assertTrue((level.getCapability(Capabilities.FluidHandler.BLOCK, at, face) != null) == fluid,
                        "fluid exposure on " + block.getId() + " " + face);
            }
        }
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
        var water = new FluidStack(Fluids.WATER, 1000);
        h.assertTrue(tank.fill(water, FluidAction.SIMULATE) == 1000 && tank.getFluidInTank(0).isEmpty()
                && tank.fill(water, FluidAction.EXECUTE) == 1000 && tank.getFluidInTank(0).getAmount() == 1000,
                "spout changed payment between simulation and fill");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void realConduitRespectsChuteOccupancyAndRoundTripsStock(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(at.west(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var conduit = (CopperlineConduitEntity)level.getBlockEntity(at);
        var barrel = (Container)level.getBlockEntity(at.west());
        var in = conduit.port(ConduitDomain.ITEM, Direction.WEST);
        var out = conduit.rule(ConduitDomain.ITEM, Direction.EAST, Direction.UP, 0);
        for (var block : java.util.List.of(AllBlocks.CHUTE, AllBlocks.SMART_CHUTE, AllBlocks.DEPOT)) {
            level.setBlockAndUpdate(at.east(), block.getDefaultState());
            var cap = level.getCapability(Capabilities.ItemHandler.BLOCK, at.east(), Direction.UP);
            barrel.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
            in.extract = out.insert = true;
            in.insert = out.extract = false;
            in.speed = 1; // four per batch
            out.insertFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
            conduit.portsChanged();
            ConduitTransfer.items(level, conduit, Direction.WEST, in);
            h.assertTrue(barrel.countItem(Items.IRON_INGOT) == 10, "filter bypass");
            out.insertFilter.clear();
            if (block == AllBlocks.SMART_CHUTE) {
                // The registered default is powered. Check that native redstone and filter gates
                // both apply even when the conduit itself would allow the full transfer.
                ConduitTransfer.items(level, conduit, Direction.WEST, in);
                h.assertTrue(barrel.countItem(Items.IRON_INGOT) == 10 && cap.getStackInSlot(0).isEmpty(),
                        "powered smart chute accepted items");
                level.setBlockAndUpdate(at.east(), block.getDefaultState().setValue(SmartChuteBlock.POWERED, false));
                cap = level.getCapability(Capabilities.ItemHandler.BLOCK, at.east(), Direction.UP);
                var filter = BlockEntityBehaviour.get(level, at.east(), FilteringBehaviour.TYPE);
                filter.setFilter(new ItemStack(Items.GOLD_INGOT));
                ConduitTransfer.items(level, conduit, Direction.WEST, in);
                h.assertTrue(barrel.countItem(Items.IRON_INGOT) == 10 && cap.getStackInSlot(0).isEmpty(),
                        "bypassed native smart chute filter");
                filter.setFilter(ItemStack.EMPTY);
            }
            ConduitTransfer.items(level, conduit, Direction.WEST, in);
            h.assertTrue(cap.getStackInSlot(0).getCount() == 4 && barrel.countItem(Items.IRON_INGOT) == 6,
                    "partial transfer into " + block.getId());
            barrel.setItem(1, new ItemStack(Items.GOLD_INGOT, 2));
            in.extractFilter.items[0] = new ItemStack(Items.GOLD_INGOT);
            ConduitTransfer.items(level, conduit, Direction.WEST, in);
            h.assertTrue(barrel.countItem(Items.GOLD_INGOT) == 2 && cap.getStackInSlot(0).is(Items.IRON_INGOT),
                    "occupied receiver replaced its payload");
            in.extractFilter.clear();
            in.insert = out.extract = true;
            in.extract = out.insert = false;
            conduit.portsChanged();
            ConduitTransfer.items(level, conduit, Direction.EAST, out);
            h.assertTrue(barrel.countItem(Items.IRON_INGOT) == 10 && cap.getStackInSlot(0).isEmpty(),
                    "failed retrieval from " + block.getId());
            barrel.clearContent();
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void unpoweredMillstoneGuardsItsPaidInput(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var level = h.getLevel();
        level.setBlockAndUpdate(at, AllBlocks.MILLSTONE.getDefaultState());
        var mill = level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP);
        var wheat = new ItemStack(Items.WHEAT, 3);
        h.assertTrue(ItemHandlerHelper.insertItemStacked(mill, wheat.copy(), true).isEmpty()
                && mill.getStackInSlot(0).isEmpty() && ItemHandlerHelper.insertItemStacked(mill, wheat.copy(), false).isEmpty(),
                "milling recipe refused or simulation mutated input");
        for (var face : Direction.values()) {
            var handler = level.getCapability(Capabilities.ItemHandler.BLOCK, at, face);
            h.assertTrue(handler.extractItem(0, 3, false).isEmpty(), "raw input exposed as output on " + face);
        }
        h.assertTrue(ItemStack.matches(wheat, mill.getStackInSlot(0)), "unpowered input lost");
        h.succeed();
    }
}
