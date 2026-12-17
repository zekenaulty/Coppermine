package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.mycraft.copperline.StationItemTransfer.*;

/** Direct item transfer between Project Table or refinery faces and the blocks beside them (#159). */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class StationItemTransferGameTests {
    static int drawer(ProjectTableEntity t, Item item) {
        int n = 0;
        for (int i = 0; i < t.drawerSlots(); i++)
            if (t.drawerPreview(ProjectTableEntity.GRID + i).is(item)) n += t.drawerCount(ProjectTableEntity.GRID + i);
        return n;
    }
    /** Drawer deposits take legal stacks, so larger amounts arrive in parts. */
    private static void fill(ProjectTableEntity t, Item item, int... parts) {
        for (int n : parts) if (!t.depositDrawer(-1, new ItemStack(item, n), false).isEmpty()) throw new IllegalStateException("drawer refused " + n);
    }
    private static Container chest(GameTestHelper h, BlockPos at) {
        h.getLevel().setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
        return (Container) h.getLevel().getBlockEntity(at);
    }
    private static boolean noDrops(GameTestHelper h, BlockPos around) {
        return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(around).inflate(3)).isEmpty();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void storageFaceExportsOnlySurplusAboveDrawerReserves(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        fill(t, Items.IRON_INGOT, 64, 6);
        h.assertTrue(t.setReserveStacks(new ItemStack(Items.IRON_INGOT), 1), "reserve refused");
        var above = chest(h, bench.at.above());
        h.assertTrue(t.setTransfer(Face.TOP, TO_BLOCK) && t.transferFlow(Face.TOP) == TO_BLOCK, "Storage face refused To block");
        h.assertTrue(!t.isFactoryDefault(), "a configured transfer counted as factory default");
        h.runAfterDelay(60, () -> {
            h.assertTrue(above.countItem(Items.IRON_INGOT) == 6, "chest should hold the 6 spare ingots, held " + above.countItem(Items.IRON_INGOT));
            h.assertTrue(drawer(t, Items.IRON_INGOT) == 64, "reserve stack left the drawer: " + drawer(t, Items.IRON_INGOT));
            h.assertTrue(noDrops(h, bench.at), "transfer dropped items");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void inputFacePullsFromItsNeighbourAndRedstonePausesIt(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var front = chest(h, bench.at.north());
        front.setItem(0, new ItemStack(Items.COBBLESTONE, 20));
        h.assertTrue(t.setSideMode(Face.FRONT, PortMode.INPUT), "Input role refused");
        h.assertTrue(!t.setTransfer(Face.FRONT, TO_BLOCK) && !t.setTransfer(Face.FRONT, BOTH), "an Input face accepted To block");
        h.getLevel().setBlockAndUpdate(bench.at.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(t.setTransfer(Face.FRONT, FROM_BLOCK), "Input face refused From block");
        h.runAfterDelay(30, () -> {
            h.assertTrue(front.countItem(Items.COBBLESTONE) == 20 && drawer(t, Items.COBBLESTONE) == 0, "a redstone signal did not pause the transfer");
            h.getLevel().setBlockAndUpdate(bench.at.below(), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(front.countItem(Items.COBBLESTONE) == 0 && drawer(t, Items.COBBLESTONE) == 20,
                    "pull left " + front.countItem(Items.COBBLESTONE) + " in the chest");
            h.assertTrue(t.setSideMode(Face.FRONT, PortMode.CRAFTED_OUTPUT) && t.transferFlow(Face.FRONT) == 0,
                    "a role that only gives out kept From block");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void bothWaysFaceFeedsAFurnaceAndTakesBackOnlyItsResults(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var at = bench.at.above();
        h.getLevel().setBlockAndUpdate(at, Blocks.FURNACE.defaultBlockState());
        var furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(at);
        furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 5));
        t.depositDrawer(-1, new ItemStack(Items.COAL, 4), false);
        h.assertTrue(t.setTransfer(Face.TOP, BOTH), "Storage face refused both directions");
        h.runAfterDelay(60, () -> {
            h.assertTrue(furnace.getItem(1).is(Items.COAL) && furnace.getItem(1).getCount() == 4, "fuel not delivered: " + furnace.getItem(1));
            h.assertTrue(furnace.getItem(2).isEmpty() && drawer(t, Items.IRON_INGOT) == 5, "results not collected: " + furnace.getItem(2));
            h.assertTrue(drawer(t, Items.COAL) == 0, "the face pulled its own delivery back");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void fullNeighbourLosesNothingAndAReplacedNeighbourResumes(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var east = bench.at.east();
        var full = chest(h, east);
        for (int i = 0; i < full.getContainerSize(); i++) full.setItem(i, new ItemStack(Items.DIRT, 64));
        t.depositDrawer(-1, new ItemStack(Items.IRON_INGOT, 16), false);
        h.assertTrue(t.setTransfer(Face.RIGHT, TO_BLOCK), "right face refused To block");
        h.runAfterDelay(30, () -> {
            h.assertTrue(drawer(t, Items.IRON_INGOT) == 16 && full.countItem(Items.IRON_INGOT) == 0 && noDrops(h, bench.at),
                    "a full chest lost or dropped items");
            h.getLevel().setBlockAndUpdate(east, Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(east, Blocks.CHEST.defaultBlockState());
        });
        h.runAfterDelay(130, () -> {
            var fresh = (Container) h.getLevel().getBlockEntity(east);
            h.assertTrue(fresh.countItem(Items.IRON_INGOT) == 16 && drawer(t, Items.IRON_INGOT) == 0,
                    "replaced chest did not receive the ingots: " + fresh.countItem(Items.IRON_INGOT));
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void transfersSaveMigrateFollowRolesAndReset(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var registries = h.getLevel().registryAccess();
        h.assertTrue(t.setTransfer(Face.TOP, BOTH) && t.setSideMode(Face.RIGHT, PortMode.CRAFTED_OUTPUT)
                && t.setTransfer(Face.RIGHT, TO_BLOCK) && !t.setTransfer(Face.RIGHT, FROM_BLOCK), "setup");
        h.assertTrue(!t.setTransfer(Face.TOP, BOTH), "an unchanged transfer reported a change");
        var tag = t.saveCustomOnly(registries);
        h.assertTrue(t.resetSides() && t.transferFlow(Face.TOP) == 0 && t.transferFlow(Face.RIGHT) == 0, "reset kept a transfer");
        t.loadCustomOnly(tag, registries);
        h.assertTrue(t.transferFlow(Face.TOP) == BOTH && t.transferFlow(Face.RIGHT) == TO_BLOCK
                && t.sideMode(Face.RIGHT) == PortMode.CRAFTED_OUTPUT, "transfers did not survive a save");
        var legacy = tag.copy();
        legacy.remove("TableItemTransfer");
        t.loadCustomOnly(legacy, registries);
        for (var face : Face.values()) h.assertTrue(t.transferFlow(face) == 0, "a pre-#159 save gained a transfer on " + face);
        h.assertTrue(t.sideMode(Face.RIGHT) == PortMode.CRAFTED_OUTPUT, "migration lost the face role");
        var tampered = tag.copy();
        tampered.getCompound("TableItemTransfer").putString(Face.RIGHT.key(), "both");
        t.loadCustomOnly(tampered, registries);
        h.assertTrue(t.transferFlow(Face.RIGHT) == TO_BLOCK, "a saved direction the role does not support was loaded");
        h.assertTrue(t.setSideMode(Face.TOP, PortMode.INPUT) && t.transferFlow(Face.TOP) == FROM_BLOCK, "Input kept To block");
        h.assertTrue(t.setSideMode(Face.TOP, PortMode.DISABLED) && t.transferFlow(Face.TOP) == 0, "Off kept a transfer");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void transferButtonsAreServerCheckedAndReportNeighbours(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var t = bench.table;
        var p = bench.p;
        chest(h, bench.at.above());
        var a = bench.open(p);
        var guest = bench.viewer("TransferObserver");
        var b = bench.open(guest);
        int set = ProjectTableMenu.transferButton(Face.TOP, ProjectTableMenu.TO_BLOCK);
        h.assertTrue(!a.clickMenuButton(p, set) && t.transferFlow(Face.TOP) == 0, "edited a transfer with Item sides closed");
        h.assertTrue(a.clickMenuButton(p, ProjectTableMenu.SIDES), "could not open Item sides");
        a.broadcastChanges();
        h.assertTrue(a.neighbourHasItems(Direction.UP) && !a.neighbourHasItems(Direction.DOWN), "neighbour inventories not reported");
        h.assertTrue(!a.clickMenuButton(guest, set), "a viewer without this menu open edited a transfer");
        p.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!a.clickMenuButton(p, set), "an adventure viewer edited a transfer");
        p.setGameMode(GameType.SURVIVAL);
        h.assertTrue(a.clickMenuButton(p, set) && t.transferFlow(Face.TOP) == ProjectTableMenu.TO_BLOCK, "valid transfer refused");
        b.broadcastChanges();
        h.assertTrue(b.transferFlow(Face.TOP) == ProjectTableMenu.TO_BLOCK, "second viewer did not see the transfer");
        h.assertTrue(a.clickMenuButton(p, ProjectTableMenu.sideButton(Face.LEFT, PortMode.INPUT))
                && !a.clickMenuButton(p, ProjectTableMenu.transferButton(Face.LEFT, ProjectTableMenu.TO_BLOCK)), "Input face took To block");
        h.assertTrue(!a.clickMenuButton(p, ProjectTableMenu.SET_TRANSFER_BASE + 24), "an out-of-range transfer action was handled");
        h.assertTrue(a.clickMenuButton(p, ProjectTableMenu.RESET_SIDES) && t.transferFlow(Face.TOP) == 0, "reset kept the transfer");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void refineryProductsFaceExportsDrawerSurplusAboveReserves(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = false;
        var t = plant.table();
        fill(t, Items.IRON_INGOT, 64, 6);
        h.assertTrue(t.setReserveStacks(new ItemStack(Items.IRON_INGOT), 1), "reserve refused");
        var above = chest(h, at.above());
        h.assertTrue(t.setSideMode(Face.TOP, PortMode.PRODUCTS) && t.setTransfer(Face.TOP, TO_BLOCK)
                && !t.setTransfer(Face.TOP, BOTH), "Products face should only push");
        h.runAfterDelay(60, () -> {
            h.assertTrue(above.countItem(Items.IRON_INGOT) == 6, "chest should hold the 6 spare ingots, held " + above.countItem(Items.IRON_INGOT));
            h.assertTrue(drawer(t, Items.IRON_INGOT) == 64, "refinery export spent its reserve");
            h.succeed();
        });
    }
}
