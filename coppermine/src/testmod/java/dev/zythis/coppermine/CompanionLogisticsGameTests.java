package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompanionLogisticsGameTests {
    private static CompanionWorkshop kit(GameTestHelper h) {
        return CompanionContent.TYPE.get().create(h.getLevel()).workshop();
    }

    private static void install(GameTestHelper h, CompanionWorkshop kit) {
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false) == 1, "could not fit the table");
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionCompressesSplitGroupsAboveTheReserveAndKeepsNamedItems(GameTestHelper h) {
        var kit = kit(h);
        install(h, kit);
        var dirt = new ItemStack(Items.DIRT);
        var named = dirt.copyWithCount(9);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Starter soil"));
        kit.table().depositDrawer(-1, dirt.copyWithCount(64), false);
        kit.table().depositDrawer(-1, dirt.copyWithCount(5), false);
        kit.table().setReserveStacks(dirt, 1);
        kit.cargo.setStackInSlot(1, named.copy());
        kit.cargo.setStackInSlot(5, dirt.copyWithCount(3));
        kit.cargo.setStackInSlot(8, dirt.copy());
        var compressed = ResourceCompression.compress(dirt);
        h.assertTrue(CompanionLogistics.compress(kit) && !CompanionLogistics.compress(kit),
                "expected one compression from four loose dirt and five unprotected supplies");
        var copy = kit(h);
        copy.load(kit.save());
        h.assertTrue(copy.table().physicalSupply(dirt) == 64 && copy.table().availableSupply(dirt) == 0
                        && copy.table().physicalSupply(compressed) == 1 && copy.cargoStock().physicalSupply(dirt) == 0
                        && ItemStack.matches(copy.cargo.getStackInSlot(1), named),
                "compression or packing consumed protected soil, changed a named stack or lost the output");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aBlockedCompressionKeepsPaymentAndGivesAnotherMaterialATurn(GameTestHelper h) {
        var kit = kit(h);
        var dirt = new ItemStack(Items.DIRT, 64);
        var gravel = new ItemStack(Items.GRAVEL, 9);
        kit.cargo.setStackInSlot(0, dirt.copy());
        kit.cargo.setStackInSlot(1, gravel.copy());
        for (int i = 2; i < kit.cargoSlots(); i++) kit.cargo.setStackInSlot(i, new ItemStack(Items.STICK, 64));
        h.assertTrue(CompanionLogistics.needsRoom(kit) && !CompanionLogistics.compress(kit)
                        && ItemStack.matches(kit.cargo.getStackInSlot(0), dirt)
                        && ItemStack.matches(kit.cargo.getStackInSlot(1), gravel),
                "with no room for both the remainder and compressed dirt, payment should stay untouched");
        h.assertTrue(CompanionLogistics.compress(kit) && kit.cargoStock().physicalSupply(ResourceCompression.compress(gravel)) == 1
                        && kit.cargoStock().physicalSupply(dirt) == 64, "a blocked dirt conversion starved the exact gravel batch");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFullCompanionCompressesAStackOfOutputsAndCarriesToTheNextTier(GameTestHelper h) {
        var kit = kit(h);
        var stone = new ItemStack(Items.COBBLESTONE, 64);
        var first = ResourceCompression.compress(stone);
        var second = ResourceCompression.compress(first);
        for (int slot = 0; slot < 9; slot++) kit.cargo.setStackInSlot(slot, stone.copy());
        h.assertTrue(CompanionLogistics.compress(kit) && kit.cargoStock().physicalSupply(first) == 64
                        && !CompanionLogistics.needsRoom(kit), "nine stacks did not become one stack on the first turn");
        h.assertTrue(CompanionLogistics.compress(kit) && kit.cargoStock().physicalSupply(first) == 1
                        && kit.cargoStock().physicalSupply(second) == 7 && !CompanionLogistics.compress(kit),
                "the second turn should leave 7 × 81 and 1 × 9 cobblestone");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionUnloadsOnlyAcceptedGoodsAndKeepsItsToolsReservesAndGrid(GameTestHelper h) {
        var kit = kit(h);
        install(h, kit);
        kit.fit(OmniToolGameTests.fresh(), false);
        var tool = kit.tool().copy();
        var dirt = new ItemStack(Items.DIRT);
        var stone = new ItemStack(Items.COBBLESTONE);
        var supplies = kit.table();
        supplies.depositDrawer(-1, dirt.copyWithCount(64), false);
        supplies.depositDrawer(-1, dirt.copyWithCount(5), false);
        supplies.setReserveStacks(dirt, 1);
        supplies.setItem(0, new ItemStack(Items.OAK_PLANKS));
        kit.cargo.setStackInSlot(0, stone.copyWithCount(17));
        kit.cargo.setStackInSlot(1, new ItemStack(Items.COPPER_INGOT));
        var named = stone.copyWithCount(7);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Survey stone"));
        kit.cargo.setStackInSlot(2, named.copy());

        var dest = new ProjectTableGameTests.Bench(h).table;
        for (int n = dest.capacity(stone) - 2; n > 0; n -= 64)
            dest.depositDrawer(-1, stone.copyWithCount(Math.min(n, 64)), false);
        h.assertTrue(CompanionLogistics.unload(kit, dest) && !CompanionLogistics.unload(kit, dest)
                        && dest.physicalSupply(stone) == dest.capacity(stone) && dest.physicalSupply(named) == 7
                        && dest.physicalSupply(dirt) == 5 && kit.cargoStock().physicalSupply(stone) == 15,
                "an accepted partial stack or a separate component group was lost or deposited twice");
        h.assertTrue(kit.cargoStock().physicalSupplyType(Items.COPPER_INGOT) == 1 && ItemStack.matches(tool, kit.tool())
                        && supplies.physicalSupply(dirt) == 64 && supplies.reserveStacks(dirt) == 1
                        && supplies.getItem(0).is(Items.OAK_PLANKS), "a transfer spent repairs, reserve or workshop fittings");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionUnloadsInBoundedBatchesAndResumesAtTheNextGroup(GameTestHelper h) {
        var kit = kit(h);
        var dest = new ProjectTableGameTests.Bench(h).table;
        for (int i = 0; i < 4; i++) kit.cargo.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        kit.cargo.setStackInSlot(4, new ItemStack(Items.SAND, 7));
        h.assertTrue(CompanionLogistics.unload(kit, dest) && dest.physicalSupplyType(Items.STONE) == 256
                        && dest.physicalSupplyType(Items.SAND) == 0 && kit.cargoStock().physicalSupplyType(Items.SAND) == 7,
                "the first turn should move only four stacks");
        h.assertTrue(CompanionLogistics.unload(kit, dest) && dest.physicalSupplyType(Items.SAND) == 7
                        && !CompanionLogistics.unload(kit, dest), "the next turn skipped or repeated the final group");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void companionTripsRespectLockedTablesAndTheStockFloorAcrossBothStores(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var kit = kit(h);
        install(h, kit);
        var dirt = new ItemStack(Items.DIRT);
        kit.table().depositDrawer(-1, dirt.copyWithCount(10), false);
        kit.cargo.setStackInSlot(0, dirt.copyWithCount(10));
        kit.production.select(bench.p, dirt, null);
        kit.production.configure(new ProductionSettings(ProductionPolicy.KEEP_STOCK, 12));
        var regs = h.getLevel().registryAccess();
        var data = bench.table.saveCustomOnly(regs);
        new LockCode("Warehouse key").addToTag(data);
        bench.table.loadCustomOnly(data, regs);
        h.assertTrue(!CompanionLogistics.unload(kit, bench.table) && !CompanionLogistics.unload(kit, kit.table())
                        && !CompanionLogistics.compress(kit) && kit.production.physical() == 20,
                "the companion bypassed a lock, transferred into itself or compressed maintained stock");
        var plant = new AdvancedRefineryEntity(BlockPos.ZERO, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        plant.setLevel(h.getLevel());
        h.assertTrue(CompanionLogistics.unload(kit, plant.table()) && !CompanionLogistics.unload(kit, plant.table())
                        && kit.production.physical() == 12 && plant.table().physicalSupply(dirt) == 8,
                "the refinery should receive the surplus once while 12 dirt stay onboard");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionReservesUnplantedPotSuppliesThenLetsTheHarvestLeave(GameTestHelper h) {
        var kit = kit(h);
        kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        var dest = new ProjectTableGameTests.Bench(h).table;
        var at = h.absolutePos(new BlockPos(1, 2, 1));
        h.getLevel().setBlockAndUpdate(at, GardenContent.CROP_POT.get().defaultBlockState());
        var pot = (GardenPotEntity) h.getLevel().getBlockEntity(at);
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        kit.golem().assign(new CompanionWork(CompanionWork.POT, h.getLevel().dimension(), at));
        kit.cargo.setStackInSlot(0, new ItemStack(Items.DIRT, 9));
        kit.cargo.setStackInSlot(1, new ItemStack(Items.WHEAT_SEEDS, 4));
        h.assertTrue(!CompanionLogistics.compress(kit) && CompanionLogistics.unload(kit, dest)
                        && dest.physicalSupplyType(Items.DIRT) == 8 && dest.physicalSupplyType(Items.WHEAT_SEEDS) == 3,
                "the linked pot lost its last loose soil or seed");
        h.assertTrue(pot.setSoil(kit.cargo.extractItem(0, 1, false)) && pot.plant(kit.cargo.extractItem(1, 1, false)),
                "the reserved dirt and wheat seed were not available to plant");
        kit.cargo.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS, 4));
        h.assertTrue(CompanionLogistics.unload(kit, dest) && dest.physicalSupplyType(Items.WHEAT_SEEDS) == 7,
                "a planted pot kept reserving its own harvest");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anOrderKeepsWorkingInputsButDoesNotBlockAFullLoadOfLogs(GameTestHelper h) {
        var kit = kit(h);
        var bench = new ProjectTableGameTests.Bench(h);
        kit.production.select(bench.p, new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
        kit.cargo.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 64));
        kit.cargo.setStackInSlot(1, new ItemStack(Items.OAK_LOG, 64));
        h.assertTrue(CompanionLogistics.unload(kit, bench.table) && !CompanionLogistics.unload(kit, bench.table)
                        && kit.cargoStock().physicalSupplyType(Items.OAK_LOG) == 64
                        && bench.table.physicalSupplyType(Items.OAK_LOG) == 64,
                "an active recipe should keep one stack of logs and release the surplus");
        kit.production.select(bench.p, new ItemStack(Items.DIRT), null);
        kit.cargo.setStackInSlot(1, new ItemStack(Items.DIRT, 9));
        h.assertTrue(!CompanionLogistics.compress(kit), "a continuous dirt order was allowed to repack its own output");
        h.succeed();
    }
}
