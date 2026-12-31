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
        BeltWorkshopGameTests.socket(belt);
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
        for (var expected : new BuildersWand.Mode[] {BuildersWand.Mode.LINE, BuildersWand.Mode.COLUMN, BuildersWand.Mode.SURFACE, BuildersWand.Mode.SINGLE}) {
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
    /**
     * The spots a plan names, as local positions, for readable failures. Unrotated test rooms only:
     * {@code GameTestHelper.relativePos} turns positions half way round in this version.
     */
    private static java.util.List<BlockPos> local(GameTestHelper h, java.util.List<BlockPos> plan) {
        var origin = h.absolutePos(BlockPos.ZERO);
        return plan.stream().map(at -> at.subtract(origin)).toList();
    }
    /** Clears {@code n} spots from {@code start} along {@code way} and closes the row with stone just past them. */
    private static void row(GameTestHelper h, BlockPos start, Direction way, int n) {
        for (int i = 0; i < n; i++) h.setBlock(start.relative(way, i), Blocks.AIR);
        h.setBlock(start.relative(way, n), Blocks.STONE);
    }

    /** Native neighbour updates on the last loaded block must not pull in the next chunk (#222). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aWandLineLeavesTheNextChunkUnloaded(GameTestHelper h) {
        var level = h.getLevel();
        // Find the eastern edge of the loaded area, well above any other test structures.
        var room = h.absolutePos(BlockPos.ZERO);
        var edge = new BlockPos(room.getX() | 15, level.getMaxBuildHeight() - 24, (room.getZ() & ~15) + 8);
        for (int i = 0; i < 128 && level.isLoaded(edge.east()); i++) edge = edge.east(16);
        h.assertTrue(level.isLoaded(edge) && !level.isLoaded(edge.east()), "expected a loaded chunk beside an unloaded one");
        var start = edge.west(3);
        for (int i = 0; i <= 3; i++) h.assertTrue(level.isEmptyBlock(start.east(i)), "edge fixture needs clear air");
        var p = builder(h);
        p.setPos(Vec3.atCenterOf(start.west(2)));
        var wand = p.getMainHandItem();
        BuildersWand.select(wand, new ItemStack(Items.STONE_BRICKS));
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        p.getInventory().add(new ItemStack(Items.STONE_BRICKS, 5));
        var hand = InteractionHand.MAIN_HAND;
        try {
            level.setBlock(start, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            var plan = BuildersWand.plan(level, wand, start, Direction.EAST, p);
            h.assertTrue(plan.equals(java.util.List.of(start.east(), start.east(2))), "unsafe edge plan " + plan);
            h.assertTrue(BuildersWand.refused(p, hand, java.util.List.of(edge, edge.east())) == 3
                && !level.isLoaded(edge.east()), "preview allowed an unsafe spot or loaded the neighbour");
            var hit = new BlockHitResult(Vec3.atCenterOf(start).add(.5, 0, 0), Direction.EAST, start, false);
            h.assertTrue(BuildersWand.build(p, hand, wand, hit) == 2 && level.isEmptyBlock(edge)
                && plan.stream().allMatch(at -> level.getBlockState(at).is(Blocks.STONE_BRICKS))
                && p.getInventory().countItem(Items.STONE_BRICKS) == 3, "placements or payment differed from the plan");
            h.assertTrue(!level.isLoaded(edge.east()), "placing the line loaded the next chunk");
        } finally {
            for (int i = 0; i <= 2; i++) level.setBlock(start.east(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        h.succeed();
    }

    /** #222: a Line from a top face runs the way the builder faces, along either axis in either direction. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aLineFromAboveRunsTheWayTheBuilderFaces(GameTestHelper h) {
        var wand = new ItemStack(BuildersWandContent.WAND.get());
        BuildersWand.select(wand, new ItemStack(Items.OAK_PLANKS));
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        var floor = new BlockPos(3, 2, 3);
        h.setBlock(floor, Blocks.STONE);
        var start = floor.above();
        for (var facing : Direction.Plane.HORIZONTAL) {
            for (var other : Direction.Plane.HORIZONTAL) h.setBlock(start.relative(other, 3), Blocks.AIR);
            row(h, start, facing, 3);
            var expected = java.util.List.of(start, start.relative(facing), start.relative(facing, 2));
            var planned = local(h, BuildersWand.plan(h.getLevel(), wand, h.absolutePos(floor), Direction.UP, facing, false));
            h.assertTrue(planned.equals(expected), "facing " + facing + " from above planned " + planned + ", not " + expected);
            // From below, the row hangs under the block the same way.
            var under = floor.below();
            for (var other : Direction.Plane.HORIZONTAL) h.setBlock(under.relative(other, 3), Blocks.AIR);
            row(h, under, facing, 3);
            var hanging = local(h, BuildersWand.plan(h.getLevel(), wand, h.absolutePos(floor), Direction.DOWN, facing, true));
            h.assertTrue(hanging.equals(java.util.List.of(under, under.relative(facing), under.relative(facing, 2))),
                "facing " + facing + " from below planned " + hanging);
        }
        // A side face still runs straight out from it, whichever way the builder faces.
        var post = new BlockPos(1, 4, 3);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.EAST, 4);
        var out = local(h, BuildersWand.plan(h.getLevel(), wand, h.absolutePos(post), Direction.EAST, Direction.NORTH, true));
        h.assertTrue(out.equals(java.util.List.of(post.east(), post.east(2), post.east(3), post.east(4))), "a side-face line planned " + out);
        h.succeed();
    }

    /** #222: a Column runs up from a top face, down from a bottom face, and from a side up unless the builder looks steeply down. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aColumnRunsUpOrDownAsTheFaceAndLookSay(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        BuildersWand.select(wand, new ItemStack(Items.OAK_PLANKS));
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.COLUMN);
        var level = h.getLevel();
        var base = new BlockPos(1, 1, 1);
        h.setBlock(base, Blocks.STONE);
        row(h, base.above(), Direction.UP, 3);
        var up = local(h, BuildersWand.plan(level, wand, h.absolutePos(base), Direction.UP, Direction.EAST, true));
        h.assertTrue(up.equals(java.util.List.of(base.above(), base.above(2), base.above(3))), "a column from a top face planned " + up);

        var roof = new BlockPos(3, 5, 1);
        h.setBlock(roof, Blocks.STONE);
        row(h, roof.below(), Direction.DOWN, 3);
        var down = local(h, BuildersWand.plan(level, wand, h.absolutePos(roof), Direction.DOWN, Direction.EAST, false));
        h.assertTrue(down.equals(java.util.List.of(roof.below(), roof.below(2), roof.below(3))), "a column from a bottom face planned " + down);

        var wall = new BlockPos(5, 3, 1);
        h.setBlock(wall, Blocks.STONE);
        var beside = wall.east();
        row(h, beside, Direction.UP, 2);
        row(h, beside, Direction.DOWN, 2);
        h.setBlock(beside, Blocks.AIR);
        p.setXRot(10);
        var level10 = local(h, BuildersWand.plan(level, wand, h.absolutePos(wall), Direction.EAST, p));
        h.assertTrue(level10.equals(java.util.List.of(beside, beside.above())), "a side column looking ahead planned " + level10);
        p.setXRot(BuildersWand.LOOK_DOWN + 10);
        var steep = local(h, BuildersWand.plan(level, wand, h.absolutePos(wall), Direction.EAST, p));
        h.assertTrue(steep.equals(java.util.List.of(beside, beside.below())), "a side column looking steeply down planned " + steep);
        h.assertTrue(BuildersWand.Mode.SINGLE.next() == BuildersWand.Mode.LINE && BuildersWand.Mode.LINE.next() == BuildersWand.Mode.COLUMN
            && BuildersWand.Mode.COLUMN.next() == BuildersWand.Mode.SURFACE && BuildersWand.Mode.SURFACE.next() == BuildersWand.Mode.SINGLE,
            "the starter wand does not cycle Single, Line, Column, Surface");
        h.succeed();
    }

    /**
     * #222: rows with nothing behind them still build exactly what the preview showed, facing as by hand, and are paid
     * per block placed: a Line across open ground from above, and a Column past the top of a one-block post.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void unsupportedRowsBuildAsPreviewedAndArePaidPerBlock(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var logs = new ItemStack(Items.OAK_LOG);
        var belt = belt(h, p, logs.copyWithCount(5));
        BuildersWand.select(wand, logs);

        // A Line across open ground: one block of floor, then air below the rest of the row.
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        var floor = new BlockPos(1, 2, 5);
        h.setBlock(floor, Blocks.STONE);
        row(h, floor.above(), Direction.EAST, 3);
        for (int i = 1; i <= 3; i++) h.setBlock(floor.east(i), Blocks.AIR);
        p.setYRot(-90); p.setXRot(40); // facing east, looking down at the floor
        var preview = BuildersWand.plan(h.getLevel(), wand, h.absolutePos(floor), Direction.UP, p);
        h.assertTrue(useOn(p, h, floor, Direction.UP).consumesAction(), "the wand did not build a row from above");
        for (var at : preview)
            h.assertTrue(h.getLevel().getBlockState(at).is(Blocks.OAK_LOG)
                && h.getLevel().getBlockState(at).getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y,
                "row spot " + at.subtract(h.absolutePos(BlockPos.ZERO)) + " was not built as a log stood on the floor");
        h.assertTrue(preview.size() == 3 && inBelt(p, belt, logs) == 2, "the row of " + preview.size() + " paid " + (5 - inBelt(p, belt, logs)));

        // A Column up the side of a one-block post: only the first spot has the post behind it.
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.COLUMN);
        var post = new BlockPos(5, 1, 5);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.UP, 2);
        for (int i = 1; i <= 2; i++) h.setBlock(post.above(i), Blocks.AIR);
        p.setXRot(0);
        var column = BuildersWand.plan(h.getLevel(), wand, h.absolutePos(post), Direction.EAST, p);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction(), "the wand did not build a column");
        for (var at : column)
            h.assertTrue(h.getLevel().getBlockState(at).is(Blocks.OAK_LOG)
                && h.getLevel().getBlockState(at).getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X,
                "column spot " + at.subtract(h.absolutePos(BlockPos.ZERO)) + " was not built as a log laid against the post's face");
        h.assertTrue(column.size() == 2 && inBelt(p, belt, logs) == 0, "the column of " + column.size() + " left " + inBelt(p, belt, logs));
        h.assertTrue(wand.getDamageValue() == 2, "two uses cost " + wand.getDamageValue() + " durability");
        h.succeed();
    }

    /**
     * #222: Building practice counts each block a wand use places once, as if each had been placed by hand. NeoForge's
     * item-use hook used to fire one extra place event for the first block of every use, so it counted twice.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void eachWandBlockCountsOnceForBuilding(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var planks = new ItemStack(Items.OAK_PLANKS);
        BuildersWand.select(wand, planks);
        // One plank by hand gives the per-block practice that every wand block must match.
        p.setItemInHand(InteractionHand.MAIN_HAND, planks.copyWithCount(1));
        var ground = new BlockPos(1, 1, 3);
        h.setBlock(ground, Blocks.STONE);
        h.setBlock(ground.above(), Blocks.AIR);
        long before = BuilderSkill.marks(p);
        h.assertTrue(useOn(p, h, ground, Direction.UP).consumesAction(), "the plank was not placed by hand");
        long each = BuilderSkill.marks(p) - before;
        h.assertTrue(each > 0, "placing a plank by hand gave no Building practice");

        p.setItemInHand(InteractionHand.MAIN_HAND, wand);
        p.getInventory().add(planks.copyWithCount(16));
        var post = new BlockPos(1, 3, 1);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.EAST, 3);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.SINGLE);
        before = BuilderSkill.marks(p);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction(), "the wand did not place a single block");
        h.assertTrue(BuilderSkill.marks(p) - before == each, "one wand block gave " + (BuilderSkill.marks(p) - before) + " practice, not " + each);

        h.setBlock(post.east(), Blocks.AIR);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        before = BuilderSkill.marks(p);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction(), "the wand did not build a line");
        h.assertTrue(count(h, Blocks.OAK_PLANKS, post.east(), post.east(3)) == 3, "the line did not place three planks");
        h.assertTrue(BuilderSkill.marks(p) - before == 3 * each, "three wand blocks gave " + (BuilderSkill.marks(p) - before) + " practice, not " + 3 * each);
        h.assertTrue(p.getInventory().countItem(Items.OAK_PLANKS) == 12, "four wand blocks were not each paid once");
        h.succeed();
    }
    /** #222: a wand grades up from the blocks it places, and each grade reaches further in the preview's plan and in placement. */
    @GameTest(template = "village_lot", timeoutTicks = 40)
    public static void aWandGradesUpFromTheBlocksItPlaces(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var planks = new ItemStack(Items.OAK_PLANKS);
        BuildersWand.select(wand, planks);
        p.getInventory().add(planks.copyWithCount(64));
        h.assertTrue(BuildersWand.grade(wand) == BuildersWand.Grade.I && BuildersWand.limit(wand, BuildersWand.Mode.SINGLE) == 1
            && BuildersWand.limit(wand, BuildersWand.Mode.LINE) == 5 && BuildersWand.limit(wand, BuildersWand.Mode.COLUMN) == 5
            && BuildersWand.limit(wand, BuildersWand.Mode.SURFACE) == 9, "a new wand is not Grade I with rows of 5 and surfaces of 9");

        // Three planks take a wand two short of Grade II past it.
        wand.set(BuildersWandContent.WORK.get(), BuildersWand.Grade.II.work - 2);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        var post = new BlockPos(0, 2, 0);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.EAST, 3);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction(), "the wand did not build a line");
        h.assertTrue(BuildersWand.work(wand) == BuildersWand.Grade.II.work + 1 && BuildersWand.grade(wand) == BuildersWand.Grade.II,
            "after three planks the wand has placed " + BuildersWand.work(wand) + " blocks at Grade " + BuildersWand.grade(wand));

        // A Grade II Line from above plans and builds nine.
        var floor = new BlockPos(0, 4, 4);
        h.setBlock(floor, Blocks.STONE);
        var start = floor.above();
        for (int i = 0; i < 16; i++) h.setBlock(start.east(i), Blocks.AIR);
        p.setYRot(-90); p.setXRot(40); // facing east, looking down at the floor
        var line = BuildersWand.plan(h.getLevel(), wand, h.absolutePos(floor), Direction.UP, p);
        h.assertTrue(line.size() == 9 && line.get(8).equals(h.absolutePos(start.east(8))), "a Grade II line from above planned " + line.size());
        h.assertTrue(useOn(p, h, floor, Direction.UP).consumesAction(), "the Grade II wand did not build a line from above");
        h.assertTrue(count(h, Blocks.OAK_PLANKS, start, start.east(15)) == 9, "a Grade II line built " + count(h, Blocks.OAK_PLANKS, start, start.east(15)));
        h.assertTrue(p.getInventory().countItem(Items.OAK_PLANKS) == 52, "twelve wand blocks were not each paid once");

        // Grade III reaches sixteen in a row and a seven-by-seven surface.
        wand.set(BuildersWandContent.WORK.get(), BuildersWand.Grade.III.work);
        for (int i = 0; i < 16; i++) h.setBlock(start.east(i), Blocks.AIR);
        h.assertTrue(BuildersWand.plan(h.getLevel(), wand, h.absolutePos(floor), Direction.UP, p).size() == 16, "a Grade III line from above is not sixteen long");
        var field = new BlockPos(7, 1, 11);
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            h.setBlock(field.offset(dx, 0, dz), Blocks.STONE);
            h.setBlock(field.offset(dx, 1, dz), Blocks.AIR);
        }
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.SURFACE);
        int surface = BuildersWand.plan(h.getLevel(), wand, h.absolutePos(field), Direction.UP, p).size();
        h.assertTrue(surface == 49, "a Grade III surface planned " + surface);
        wand.set(BuildersWandContent.WORK.get(), BuildersWand.Grade.II.work);
        surface = BuildersWand.plan(h.getLevel(), wand, h.absolutePos(field), Direction.UP, p).size();
        h.assertTrue(surface == 25, "a Grade II surface planned " + surface);

        // Creative building does not grade a wand.
        p.setGameMode(GameType.CREATIVE);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        row(h, post.east(), Direction.EAST, 3);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction(), "the creative wand did not build a line");
        h.assertTrue(BuildersWand.work(wand) == BuildersWand.Grade.II.work, "creative building counted toward the wand's grade");
        h.succeed();
    }

    /** #222: a wand keeps its grade, block and mode through saving, syncing and a copper repair on an anvil, and alone. */
    /** Crouch-scrolling (the client sends SelectMode) turns the held wand's mode both ways, and wraps around (#222). */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void crouchScrollingTurnsTheHeldWandsModeBothWays(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        for (var expected : new BuildersWand.Mode[] {BuildersWand.Mode.LINE, BuildersWand.Mode.COLUMN, BuildersWand.Mode.SURFACE, BuildersWand.Mode.SINGLE}) {
            BuildersWand.cycleMode(p, 1);
            h.assertTrue(BuildersWand.mode(wand) == expected, "a scroll down went to " + BuildersWand.mode(wand) + ", not " + expected);
        }
        for (var expected : new BuildersWand.Mode[] {BuildersWand.Mode.SURFACE, BuildersWand.Mode.COLUMN}) {
            BuildersWand.cycleMode(p, -1);
            h.assertTrue(BuildersWand.mode(wand) == expected, "a scroll up went to " + BuildersWand.mode(wand) + ", not " + expected);
        }
        // A wand in the other hand turns when the main hand holds something else; with no wand nothing changes.
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Blocks.STONE));
        p.setItemInHand(InteractionHand.OFF_HAND, wand);
        BuildersWand.cycleMode(p, 1);
        h.assertTrue(BuildersWand.mode(wand) == BuildersWand.Mode.SURFACE, "the other hand's wand did not turn: " + BuildersWand.mode(wand));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        BuildersWand.cycleMode(p, 1);
        h.assertTrue(BuildersWand.mode(wand) == BuildersWand.Mode.SURFACE && p.getMainHandItem().is(Blocks.STONE.asItem()),
            "scrolling without a wand changed something");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wand_repair")
    public static void lastWandUseCrossesGradeAndRefusesFurtherWork(GameTestHelper h) {
        var p = builder(h);
        var wand = p.getMainHandItem();
        var planks = new ItemStack(Items.OAK_PLANKS);
        BuildersWand.select(wand, planks);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        wand.set(BuildersWandContent.WORK.get(), 498);
        wand.setDamageValue(wand.getMaxDamage() - 1);
        var belt = belt(h, p, planks.copyWithCount(5));
        p.getInventory().add(planks.copyWithCount(4));
        var post = new BlockPos(0, 2, 0);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.EAST, 3);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction()
            && count(h, Blocks.OAK_PLANKS, post.east(), post.east(3)) == 3, "last use did not place three planks");
        h.assertTrue(BuildersWand.is(p.getMainHandItem()) && p.getMainHandItem().getCount() == 1,
            "after three placements the last use left " + p.getMainHandItem() + " in the builder's hand");
        h.assertTrue(BuildersWand.work(wand) == 501 && BuildersWand.grade(wand) == BuildersWand.Grade.II
            && wand.getDamageValue() == wand.getMaxDamage(), "last use lost work or left charge");
        var saved = wand.copy();
        for (int i = 0; i < 2; ++i) {
            h.assertTrue(!useOn(p, h, post, Direction.UP).consumesAction() && h.getBlockState(post.above()).isAir(),
                "spent wand built another line");
            h.assertTrue(ItemStack.matches(saved, p.getMainHandItem()) && inBelt(p, belt, planks) == 2
                && p.getInventory().countItem(Items.OAK_PLANKS) == 4, "spent wand changed supplies or progress");
        }
        h.succeed();
    }

    private static ItemStack spentWand() {
        var wand = new ItemStack(BuildersWandContent.WAND.get());
        var bricks = new ItemStack(Items.STONE_BRICKS);
        bricks.set(DataComponents.CUSTOM_NAME, Component.literal("South wall"));
        BuildersWand.select(wand, bricks);
        wand.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.LINE);
        wand.set(BuildersWandContent.WORK.get(), 501);
        wand.setDamageValue(wand.getMaxDamage());
        return wand;
    }

    private static ItemStack reloadWand(GameTestHelper h, ItemStack wand) {
        var nbt = h.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var loaded = ItemStack.CODEC.parse(nbt, ItemStack.CODEC.encodeStart(nbt, wand).getOrThrow()).getOrThrow();
        h.assertTrue(ItemStack.matches(loaded, wand), "wand components changed across reload");
        return loaded;
    }

    @GameTest(template = "test_room", batch = "wand_repair")
    public static void plainTableMendsAWandAndReturnsChangeOnce(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        var menu = new ToolmakingMenu(7, p.getInventory(), bench.table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        var gear = menu.getSlot(ToolmakingMenu.TOOL);
        var supply = menu.getSlot(ToolmakingMenu.MATERIAL);
        var wand = reloadWand(h, spentWand());
        var nugget = com.simibubi.create.AllItems.COPPER_NUGGET.get();
        var four = new ItemStack(nugget, 4);
        h.assertTrue(gear.mayPlace(wand), "exhausted wand refused");
        gear.set(wand);
        h.assertTrue(supply.mayPlace(four), "copper nuggets refused");
        supply.set(four);
        var expected = wand.copy();
        expected.setDamageValue(299); // 4 × 192/9, rounded down once for the whole payment
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR && menu.cost(false) == 4 && menu.changeNuggets(false) == 0
            && ItemStack.matches(menu.preview(), expected), "incorrect partial quote");
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(gear.getItem().isEmpty() && supply.getItem().isEmpty() && ItemStack.matches(menu.getCarried(), expected),
            "partial repair differed from preview");
        gear.set(reloadWand(h, menu.getCarried()));
        menu.setCarried(ItemStack.EMPTY);
        supply.set(new ItemStack(Items.COPPER_INGOT, 3));
        expected.setDamageValue(0);
        h.assertTrue(menu.cost(false) == 2 && menu.changeNuggets(false) == 3 && ItemStack.matches(menu.preview(), expected)
            && ItemStack.matches(menu.preview(true), expected), "two ingots should pay 15 nuggets with three back");
        for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().isEmpty() && supply.getItem().getCount() == 3 && gear.getItem().getDamageValue() == 299,
            "stale click spent the workpiece or copper without room for change");
        p.getInventory().clearContent();
        p.tickCount = 0;
        menu.broadcastChanges();
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(ItemStack.matches(reloadWand(h, menu.getCarried()), expected) && p.getInventory().countItem(nugget) == 3
            && supply.getItem().getCount() == 1 && !gear.hasItem(), "incorrect full repair or change");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().isEmpty() && supply.getItem().getCount() == 1 && p.getInventory().countItem(nugget) == 3,
            "repeat collection duplicated a wand or its change");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wand_repair")
    public static void wandAcceptsOnlyCopperAndPricesBlocksToTheNugget(GameTestHelper h) {
        var wand = spentWand();
        var ingot = new ItemStack(Items.COPPER_INGOT);
        var partial = ToolmakingMenu.planAtTable(wand, ingot, null, false, false);
        h.assertTrue(partial.result().getDamageValue() == 192 && partial.materialUse() == 1 && !partial.givesChange()
            && BuildersWand.exhausted(wand), "copper bench rate or input mutated");
        wand.setDamageValue(1);
        var block = ToolmakingMenu.planAtTable(wand, new ItemStack(Items.COPPER_BLOCK), null, false, false);
        h.assertTrue(block.materialUse() == 1 && block.change() == 8 && block.nuggets() == 8
            && !block.result().isEmpty() && !block.result().isDamaged(), "one damage should cost one nugget");
        for (var wrong : java.util.List.of(Items.IRON_INGOT, Items.CUT_COPPER, Items.RAW_COPPER))
            h.assertTrue(ToolmakingMenu.planAtTable(wand, new ItemStack(wrong), null, false, true).result().isEmpty(),
                "ineligible payment " + wrong);
        h.assertTrue(ToolmakingMenu.planAtTable(block.result(), ingot, null, false, false).result().isEmpty(),
            "undamaged wand accepted an investment");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wand_repair")
    public static void anvilRestoresAnExhaustedWandAndItBuildsAgain(GameTestHelper h) {
        var p = builder(h);
        var wand = reloadWand(h, spentWand());
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var anvil = new net.minecraft.world.inventory.AnvilMenu(1, p.getInventory(),
            net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), h.absolutePos(new BlockPos(1, 1, 1))));
        anvil.getSlot(0).set(wand);
        anvil.getSlot(1).set(new ItemStack(Items.COPPER_INGOT));
        anvil.createResult();
        var repaired = reloadWand(h, anvil.getSlot(2).getItem());
        h.assertTrue(repaired.getDamageValue() == 288 && BuildersWand.work(repaired) == 501
            && BuildersWand.grade(repaired) == BuildersWand.Grade.II && BuildersWand.mode(repaired) == BuildersWand.Mode.LINE
            && ItemStack.matches(BuildersWand.selected(repaired), BuildersWand.selected(wand)), "anvil changed the wand");
        p.setItemInHand(InteractionHand.MAIN_HAND, repaired);
        p.getInventory().add(BuildersWand.selected(wand));
        var post = new BlockPos(0, 2, 0);
        h.setBlock(post, Blocks.STONE);
        row(h, post.east(), Direction.EAST, 1);
        h.assertTrue(useOn(p, h, post, Direction.EAST).consumesAction() && h.getBlockState(post.east()).is(Blocks.STONE_BRICKS)
            && BuildersWand.work(repaired) == 502 && repaired.getDamageValue() == 289, "repaired wand could not build");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aWandKeepsItsGradeThroughSavesSyncsAndRepairs(GameTestHelper h) {
        var worn = new ItemStack(BuildersWandContent.WAND.get());
        BuildersWand.select(worn, new ItemStack(Items.STONE_BRICKS));
        worn.set(BuildersWandContent.MODE.get(), BuildersWand.Mode.SURFACE);
        worn.set(BuildersWandContent.WORK.get(), BuildersWand.Grade.III.work + 7);
        worn.setDamageValue(300);
        var fresh = new ItemStack(BuildersWandContent.WAND.get());
        var access = h.getLevel().registryAccess();
        var nbt = access.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var loaded = ItemStack.CODEC.parse(nbt, ItemStack.CODEC.encodeStart(nbt, worn).getOrThrow()).getOrThrow();
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), access);
        ItemStack.STREAM_CODEC.encode(buf, worn);
        var synced = ItemStack.STREAM_CODEC.decode(buf);
        for (var copy : java.util.List.of(loaded, synced))
            h.assertTrue(ItemStack.isSameItemSameComponents(copy, worn) && BuildersWand.grade(copy) == BuildersWand.Grade.III
                && BuildersWand.work(copy) == BuildersWand.Grade.III.work + 7 && BuildersWand.limit(copy, BuildersWand.Mode.SURFACE) == 49
                && BuildersWand.selected(copy).is(Items.STONE_BRICKS) && BuildersWand.mode(copy) == BuildersWand.Mode.SURFACE,
                "a saved or synced wand lost its grade, block or mode");
        h.assertTrue(BuildersWand.grade(fresh) == BuildersWand.Grade.I && BuildersWand.limit(fresh, BuildersWand.Mode.SURFACE) == 9,
            "a new wand shares the worn wand's grade");

        var p = builder(h);
        var anvil = new net.minecraft.world.inventory.AnvilMenu(1, p.getInventory(),
            net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), h.absolutePos(new BlockPos(1, 1, 1))));
        anvil.getSlot(0).set(worn.copy());
        anvil.getSlot(1).set(new ItemStack(Items.COPPER_INGOT, 2));
        anvil.createResult();
        var repaired = anvil.getSlot(2).getItem();
        h.assertTrue(BuildersWand.is(repaired) && repaired.getDamageValue() < 300, "copper ingots did not repair the wand: " + repaired);
        h.assertTrue(BuildersWand.work(repaired) == BuildersWand.Grade.III.work + 7 && BuildersWand.mode(repaired) == BuildersWand.Mode.SURFACE
            && BuildersWand.selected(repaired).is(Items.STONE_BRICKS), "the repaired wand lost its grade, block or mode");
        anvil.getSlot(1).set(new ItemStack(Items.IRON_INGOT, 2));
        anvil.createResult();
        h.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "iron ingots repaired the wand");
        h.succeed();
    }

    /** The preview's quiet question gets the same answer as a click: another team's claim refuses, the owner's own doesn't. */
    @GameTest(template = "test_room", batch = "wand_claims", timeoutTicks = 40)
    public static void thePreviewKnowsWhichSpotsAClaimRefuses(GameTestHelper h) {
        var stranger = builder(h);
        var owner = builder(h);
        CommissionRewardGameTests.login(stranger);
        CommissionRewardGameTests.login(owner);
        var level = h.getLevel();
        var hand = InteractionHand.MAIN_HAND;
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        var far = at.above(BuildersWand.ASK_RANGE + 8);
        var spots = java.util.List.of(at, at.above(), far);
        h.assertTrue(BuildersWand.refused(stranger, hand, spots) == 0b100, "open ground was refused, or a spot out of range was not");

        var manager = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, at);
        try {
            h.assertTrue(manager.getOrCreateData(owner).claim(source, chunk, false).isSuccess(), "the owner could not claim the chunk");
            h.assertTrue(BuildersWand.refused(stranger, hand, spots) == 0b111, "a stranger's preview ignores the claim");
            h.assertTrue(BuildersWand.refused(owner, hand, spots) == 0b100, "the owner's preview is refused in their own claim");
            for (var p : java.util.List.of(stranger, owner)) h.assertTrue(IntegrationContent.mightModify(p, at, hand) == IntegrationContent.mayModify(p, at, hand),
                "the preview and a click disagree about the claim");
            manager.setBypassProtection(stranger.getUUID(), true);
            h.assertTrue(BuildersWand.refused(stranger, hand, spots) == 0b100 && IntegrationContent.mayModify(stranger, at, hand),
                "the preview ignores an operator's claim bypass");
        } finally {
            manager.setBypassProtection(stranger.getUUID(), false);
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
        }
        h.assertTrue(BuildersWand.refused(stranger, hand, spots) == 0b100, "a released claim still refuses");
        stranger.setGameMode(GameType.ADVENTURE);
        h.assertTrue(BuildersWand.refused(stranger, hand, spots) == 0b111, "an adventure-mode player's preview shows spots");
        h.succeed();
    }
}
