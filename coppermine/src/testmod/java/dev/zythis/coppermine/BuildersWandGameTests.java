package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Builder's Wand (#222): one chosen block, paid from the belt first and placed as a hand would place it. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BuildersWandGameTests {
    private BuildersWandGameTests() {}

    /** A survival builder well clear of the work, holding a fresh wand and nothing else. */
    private static ServerPlayer builder(GameTestHelper h) {
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(3, 6, 0)));
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuildersWandContent.WAND.get()));
        // Wand placements count as building, so a random Builder's dividend could add blocks mid-test. Spend this tick's
        // dividend roll up front so every count below is exact; each test runs within this one tick.
        Copperline.child(Copperline.data(p), "Building").putLong("LastStroke", p.server.overworld().getGameTime());
        return p;
    }

    /** An equipped belt holding the given stock. */
    private static ItemStack belt(GameTestHelper h, ServerPlayer p, ItemStack stock) {
        var belt = loose(p, ItemStack.EMPTY);
        equip(h, p, belt);
        if (!stock.isEmpty()) stock(p, belt, stock);
        return belt;
    }
    /** A belt with one storage page and the given stock, not yet worn. */
    private static ItemStack loose(ServerPlayer p, ItemStack stock) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 1);
        BeltContent.write(belt, data);
        if (!stock.isEmpty()) stock(p, belt, stock);
        return belt;
    }
    private static void equip(GameTestHelper h, ServerPlayer p, ItemStack belt) {
        if (ModList.get().isLoaded("curios")) {
            var handler = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("belt").orElseThrow();
            handler.getStacks().setStackInSlot(0, belt);
        } else p.setItemInHand(InteractionHand.OFF_HAND, belt);
        h.assertTrue(BeltContent.equipped(p) == belt, "fixture is not the equipped belt");
    }
    private static void stock(ServerPlayer p, ItemStack belt, ItemStack item) {
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, p.registryAccess());
        if (!BeltContent.insert(drawer, item).isEmpty()) throw new IllegalStateException("test stock did not fit");
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
    }
    private static long inBelt(ServerPlayer p, ItemStack belt, ItemStack item) {
        return BeltContent.storage(BeltContent.read(belt), p.registryAccess()).exactCount(item);
    }

    private static InteractionResult useOn(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face) {
        var at = h.absolutePos(local);
        return p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(at).relative(face, .5), face, at, false));
    }
    /** Uses the wand on a side face at a chosen height, as a slab or stair placement reads it. */
    private static InteractionResult useAt(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face, double height) {
        var at = h.absolutePos(local);
        var hit = new Vec3(at.getX() + .5, at.getY() + height, at.getZ() + .5).relative(face, .5);
        return p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, at, false));
    }
    private static void useInAir(ServerPlayer p) {
        p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }
    private static int count(GameTestHelper h, Block block, BlockPos from, BlockPos to) {
        int n = 0;
        for (var at : BlockPos.betweenClosed(from, to)) if (h.getBlockState(at).is(block)) n++;
        return n;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void shiftChoosesABlockAndALineIsPaidFromTheBeltBeforeTheInventory(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        h.setBlock(new BlockPos(1, 2, 3), Blocks.OAK_PLANKS);
        h.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
        var belt = belt(h, p, new ItemStack(Items.OAK_PLANKS, 2));
        p.getInventory().add(new ItemStack(Items.OAK_PLANKS, 10));

        h.assertTrue(useOn(p, h, new BlockPos(3, 1, 3), Direction.UP) == InteractionResult.FAIL, "a wand with no block built");
        p.setShiftKeyDown(true);
        useOn(p, h, new BlockPos(1, 2, 3), Direction.EAST);
        h.assertTrue(BuildersWand.selected(wand).is(Items.OAK_PLANKS), "Shift-use did not choose the clicked planks");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 3)).isAir(), "choosing a block also built");
        useInAir(p);
        h.assertTrue(BuildersWand.mode(wand) == BuildersWand.Mode.LINE, "Shift-use in the air did not change the mode to Line");
        p.setShiftKeyDown(false);

        h.assertTrue(useOn(p, h, new BlockPos(1, 2, 3), Direction.EAST).consumesAction(), "the wand did not build");
        h.assertTrue(count(h, Blocks.OAK_PLANKS, new BlockPos(2, 2, 3), new BlockPos(4, 2, 3)) == 3,
            "the line did not fill the three spots before the stone");
        h.assertTrue(h.getBlockState(new BlockPos(5, 2, 3)).is(Blocks.STONE), "the line replaced the stone that ends it");
        h.assertTrue(inBelt(p, belt, new ItemStack(Items.OAK_PLANKS)) == 0, "the belt did not pay first");
        h.assertTrue(p.getInventory().countItem(Items.OAK_PLANKS) == 9, "the inventory paid " + (10 - p.getInventory().countItem(Items.OAK_PLANKS)));
        h.assertTrue(wand.getDamageValue() == 1, "one use cost " + wand.getDamageValue() + " durability");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aSurfaceKeepsTheBeltStationsReserve(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        var belt = belt(h, p, ItemStack.EMPTY);
        BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p);
        var planks = new ItemStack(Items.OAK_PLANKS);
        h.assertTrue(BeltWorkshop.live(p, belt).table().setReserveStacks(planks, 1), "the belt table refused a reserve");
        stock(p, belt, new ItemStack(Items.OAK_PLANKS, 64));
        stock(p, belt, new ItemStack(Items.OAK_PLANKS, 8));
        h.assertTrue(BuildersWand.reserve(BeltContent.read(belt), planks, p.registryAccess()) == 64,
            "the wand reads the belt's reserve as " + BuildersWand.reserve(BeltContent.read(belt), planks, p.registryAccess()));
        p.getInventory().add(new ItemStack(Items.OAK_PLANKS, 4));
        h.assertTrue(BuildersWand.available(p, planks) == 12, "ready count " + BuildersWand.available(p, planks) + " ignores the reserve");
        BuildersWand.select(wand, planks);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.SURFACE);

        h.assertTrue(useOn(p, h, new BlockPos(3, 1, 3), Direction.UP).consumesAction(), "the wand did not build");
        h.assertTrue(count(h, Blocks.OAK_PLANKS, new BlockPos(2, 2, 2), new BlockPos(4, 2, 4)) == 9, "the surface did not cover the 3x3 of stone");
        h.assertTrue(inBelt(p, belt, planks) == 64, "the belt holds " + inBelt(p, belt, planks) + ", not its reserve of 64");
        h.assertTrue(p.getInventory().countItem(Items.OAK_PLANKS) == 3, "the inventory did not pay the ninth block");
        h.assertTrue(wand.getDamageValue() == 1, "one use cost " + wand.getDamageValue() + " durability");
        h.assertTrue(BuilderSkill.marks(p) > 0, "building with the wand did not count toward the Builder skill");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void blockedRefusedAndUnpaidSpotsCostNothing(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        h.setBlock(new BlockPos(2, 1, 3), Blocks.STONE);
        h.setBlock(new BlockPos(2, 2, 3), Blocks.STONE);
        BuildersWand.select(wand, new ItemStack(Items.COBBLESTONE));
        p.getInventory().add(new ItemStack(Items.COBBLESTONE, 5));

        // The spot above is taken: nothing to build.
        useOn(p, h, new BlockPos(2, 1, 3), Direction.UP);
        h.assertTrue(p.getInventory().countItem(Items.COBBLESTONE) == 5 && wand.getDamageValue() == 0, "a taken spot was paid for");
        // A player who may not build here places and pays nothing.
        p.setGameMode(GameType.ADVENTURE);
        var at = h.absolutePos(new BlockPos(2, 2, 3));
        int placed = BuildersWand.build(p, InteractionHand.MAIN_HAND, wand, new BlockHitResult(Vec3.atCenterOf(at).relative(Direction.EAST, .5),
            Direction.EAST, at, false));
        h.assertTrue(placed == 0 && h.getBlockState(new BlockPos(3, 2, 3)).isAir(), "an adventure-mode player built with the wand");
        h.assertTrue(p.getInventory().countItem(Items.COBBLESTONE) == 5 && wand.getDamageValue() == 0, "a refused spot was paid for");
        // With nothing to pay, nothing is placed and the wand does not wear.
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, wand);
        useOn(p, h, new BlockPos(2, 2, 3), Direction.EAST);
        h.assertTrue(h.getBlockState(new BlockPos(3, 2, 3)).isAir() && wand.getDamageValue() == 0, "the wand built without stock");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theOtherHandsBlockIsChosenAndPlacesAsByHand(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        h.setBlock(new BlockPos(2, 2, 3), Blocks.STONE);
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.OAK_LOG, 3));
        p.setShiftKeyDown(true);
        useInAir(p);
        h.assertTrue(BuildersWand.selected(wand).is(Items.OAK_LOG), "Shift-use in the air did not choose the other hand's log");
        h.assertTrue(BuildersWand.mode(wand) == BuildersWand.Mode.SINGLE, "choosing a block also changed the mode");
        p.setShiftKeyDown(false);

        useOn(p, h, new BlockPos(2, 2, 3), Direction.EAST);
        var log = h.getBlockState(new BlockPos(3, 2, 3));
        h.assertTrue(log.is(Blocks.OAK_LOG) && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X,
            "the wand did not place the log along the clicked face: " + log);
        h.assertTrue(p.getOffhandItem().getCount() == 2, "the other hand paid " + (3 - p.getOffhandItem().getCount()));

        // The mode cycles once the other hand is empty, and wraps around.
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.setShiftKeyDown(true);
        for (var expected : new BuildersWand.Mode[] {BuildersWand.Mode.LINE, BuildersWand.Mode.SURFACE, BuildersWand.Mode.SINGLE}) {
            useInAir(p);
            h.assertTrue(BuildersWand.mode(wand) == expected, "the mode went to " + BuildersWand.mode(wand) + ", not " + expected);
        }
        // A creative builder pays nothing and wears nothing.
        p.setShiftKeyDown(false);
        p.setGameMode(GameType.CREATIVE);
        useOn(p, h, new BlockPos(2, 2, 3), Direction.UP);
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 3)).is(Blocks.OAK_LOG) && wand.getDamageValue() == 1,
            "creative building did not place freely without wear");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void eachWandKeepsItsOwnChoiceFromTheBeltOrAnInventory(GameTestHelper h) {
        var p = builder(h);
        var first = p.getMainHandItem();
        var second = new ItemStack(BuildersWandContent.WAND.get());
        var bricks = new ItemStack(Items.STONE_BRICKS);
        var belt = belt(h, p, bricks.copyWithCount(5));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // In the belt: right-click the stored bricks with the wand on the cursor.
        var menu = new BeltMenu(8, p.getInventory(), BeltContent.identify(belt), null, null);
        p.containerMenu = menu;
        menu.broadcastChanges();
        menu.setCarried(first);
        menu.clicked(0, 1, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried() == first && BuildersWand.selected(first).is(Items.STONE_BRICKS),
            "right-clicking the belt's bricks did not choose them");
        h.assertTrue(inBelt(p, belt, bricks) == 5, "choosing from the belt moved its stock");
        menu.setCarried(ItemStack.EMPTY);

        // In an ordinary inventory, either way round: the wand onto a block, or a block onto the wand.
        var inventory = p.inventoryMenu;
        p.containerMenu = inventory;
        p.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 3));
        inventory.setCarried(second);
        inventory.clicked(9, 1, ClickType.PICKUP, p);
        h.assertTrue(inventory.getCarried() == second && BuildersWand.selected(second).is(Items.COBBLESTONE)
            && p.getInventory().getItem(9).getCount() == 3, "the cursor wand did not choose the cobblestone in place");
        p.getInventory().setItem(10, second);
        inventory.setCarried(new ItemStack(Items.OAK_PLANKS, 4));
        inventory.clicked(10, 1, ClickType.PICKUP, p);
        h.assertTrue(BuildersWand.selected(second).is(Items.OAK_PLANKS) && inventory.getCarried().getCount() == 4,
            "a block right-clicked onto the wand was not chosen, or left the cursor");
        inventory.setCarried(ItemStack.EMPTY);

        // Each wand keeps its own block and mode, and both survive saving.
        first.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.SURFACE);
        h.assertTrue(BuildersWand.selected(first).is(Items.STONE_BRICKS) && BuildersWand.mode(second) == BuildersWand.Mode.SINGLE,
            "configuring one wand changed the other");
        var saved = ItemStack.parse(p.registryAccess(), first.save(p.registryAccess())).orElseThrow();
        h.assertTrue(BuildersWand.selected(saved).is(Items.STONE_BRICKS) && BuildersWand.mode(saved) == BuildersWand.Mode.SURFACE,
            "a saved wand forgot its block or mode");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void swappingBeltsChangesWhereTheWandPays(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var planks = new ItemStack(Items.OAK_PLANKS);
        BuildersWand.select(wand, planks);
        h.setBlock(new BlockPos(2, 1, 3), Blocks.STONE);
        var first = belt(h, p, planks.copyWithCount(3));
        var second = loose(p, planks.copyWithCount(7));
        h.assertTrue(BuildersWand.available(p, planks) == 3, "ready count " + BuildersWand.available(p, planks) + " is not the worn belt's 3");
        equip(h, p, second);
        h.assertTrue(BuildersWand.available(p, planks) == 7, "ready count " + BuildersWand.available(p, planks) + " did not follow the swap");
        useOn(p, h, new BlockPos(2, 1, 3), Direction.UP);
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 3)).is(Blocks.OAK_PLANKS), "the wand did not build after the swap");
        h.assertTrue(inBelt(p, second, planks) == 6 && inBelt(p, first, planks) == 3,
            "the swapped-in belt did not pay: first " + inBelt(p, first, planks) + ", second " + inBelt(p, second, planks));
        h.succeed();
    }

    /** A line stops at the first spot it cannot pay for, and pays only for the blocks that stand (#222). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aLineStopsWhereTheStockRunsOut(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var planks = new ItemStack(Items.OAK_PLANKS);
        h.setBlock(new BlockPos(1, 2, 3), Blocks.OAK_PLANKS);
        var belt = belt(h, p, planks.copyWithCount(1));
        p.getInventory().add(planks.copyWithCount(1));
        BuildersWand.select(wand, planks);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);

        h.assertTrue(useOn(p, h, new BlockPos(1, 2, 3), Direction.EAST).consumesAction(), "the wand did not build");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 3)).is(Blocks.OAK_PLANKS) && h.getBlockState(new BlockPos(3, 2, 3)).is(Blocks.OAK_PLANKS)
            && h.getBlockState(new BlockPos(4, 2, 3)).isAir() && h.getBlockState(new BlockPos(5, 2, 3)).isAir(),
            "the line did not stop after the two blocks it could pay for");
        h.assertTrue(inBelt(p, belt, planks) == 0 && p.getInventory().countItem(Items.OAK_PLANKS) == 0,
            "the line paid wrongly: belt " + inBelt(p, belt, planks) + ", inventory " + p.getInventory().countItem(Items.OAK_PLANKS));
        h.assertTrue(wand.getDamageValue() == 1, "one use cost " + wand.getDamageValue() + " durability");
        h.succeed();
    }

    /** A renamed block is its own kind: plain ones never pay for it (#222). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aRenamedBlockIsOnlyPaidWithItsOwnKind(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var marked = new ItemStack(Items.OAK_PLANKS);
        marked.set(DataComponents.CUSTOM_NAME, Component.literal("Survey plank"));
        p.getInventory().add(new ItemStack(Items.OAK_PLANKS, 5));
        p.getInventory().add(marked.copy());
        h.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
        BuildersWand.select(wand, marked);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        h.assertTrue(BuildersWand.available(p, marked) == 1, "ready count " + BuildersWand.available(p, marked) + " counts the plain planks");

        useOn(p, h, new BlockPos(1, 2, 3), Direction.EAST);
        h.assertTrue(count(h, Blocks.OAK_PLANKS, new BlockPos(2, 2, 3), new BlockPos(4, 2, 3)) == 1, "the plain planks built the renamed ones");
        h.assertTrue(p.getInventory().countItem(Items.OAK_PLANKS) == 5
            && p.getInventory().items.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, marked)),
            "the wand paid with the wrong planks");
        h.succeed();
    }

    /** Stairs face the way the builder looks and slabs follow the height of the click, as by hand (#222). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void stairsAndSlabsPlaceAsTheHandWould(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        p.setYRot(-90);
        p.getInventory().add(new ItemStack(Items.OAK_STAIRS, 2));
        p.getInventory().add(new ItemStack(Items.OAK_SLAB, 2));

        h.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        BuildersWand.select(wand, new ItemStack(Items.OAK_STAIRS));
        useOn(p, h, new BlockPos(3, 1, 3), Direction.UP);
        var stairs = h.getBlockState(new BlockPos(3, 2, 3));
        h.assertTrue(stairs.is(Blocks.OAK_STAIRS) && stairs.getValue(StairBlock.FACING) == Direction.EAST
            && stairs.getValue(StairBlock.HALF) == Half.BOTTOM, "the stairs were placed as " + stairs);

        h.setBlock(new BlockPos(1, 2, 1), Blocks.STONE);
        BuildersWand.select(wand, new ItemStack(Items.OAK_SLAB));
        useAt(p, h, new BlockPos(1, 2, 1), Direction.EAST, .8);
        useAt(p, h, new BlockPos(1, 2, 1), Direction.WEST, .2);
        var high = h.getBlockState(new BlockPos(2, 2, 1));
        var low = h.getBlockState(new BlockPos(0, 2, 1));
        h.assertTrue(high.is(Blocks.OAK_SLAB) && high.getValue(SlabBlock.TYPE) == SlabType.TOP, "a high click placed " + high);
        h.assertTrue(low.is(Blocks.OAK_SLAB) && low.getValue(SlabBlock.TYPE) == SlabType.BOTTOM, "a low click placed " + low);
        h.assertTrue(p.getInventory().countItem(Items.OAK_STAIRS) == 1 && p.getInventory().countItem(Items.OAK_SLAB) == 0,
            "the placements were not paid one for one");
        h.succeed();
    }
}
