package dev.zythis.coppermine;

import dev.zythis.coppermine.BeltSwitch.Gesture;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The worn belt in place of the bag, on menus that know nothing about it (#955). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltSwitchGameTests {
    private static final BlockPos STATION = new BlockPos(3, 2, 3);
    private static final ItemStack ORE = new ItemStack(Items.RAW_IRON), COAL = new ItemStack(Items.COAL), DIRT = new ItemStack(Items.DIRT),
        INGOT = new ItemStack(Items.IRON_INGOT);

    private static ServerPlayer player(GameTestHelper h) { return new BeltCursorTransitionGameTests.Viewer(h); }
    private static Item item(String id) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) throw new IllegalArgumentException("No item " + id);
        return item;
    }
    private static ItemStack wear(ServerPlayer player, int pages) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", pages);
        data.putInt("Depth", 2048);
        BeltContent.write(belt, data);
        wear(player, belt);
        return belt;
    }
    private static void wear(ServerPlayer player, ItemStack belt) {
        top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("belt").orElseThrow()
            .getStacks().setStackInSlot(0, belt);
    }
    private static void stock(ServerPlayer player, ItemStack belt, int cell, ItemStack key, int count) {
        for (int left = count; left > 0; left -= key.getMaxStackSize())
            if (!BeltSwitch.deposit(player, belt, cell, key, Math.min(left, key.getMaxStackSize())).isEmpty())
                throw new IllegalStateException("Fixture stock did not fit");
    }
    private static int inBelt(ServerPlayer player, ItemStack key) {
        int count = 0;
        var view = BeltSwitch.view(player);
        for (int i = 0; i < view.cells(); i++) if (ItemStack.isSameItemSameComponents(view.shown(i), key)) count += view.count(i);
        return count;
    }
    private static int inBag(ServerPlayer player, ItemStack key) {
        return player.getInventory().items.stream().filter(s -> ItemStack.isSameItemSameComponents(s, key)).mapToInt(ItemStack::getCount).sum();
    }
    private static boolean click(ServerPlayer player, Gesture gesture, int button, int target, ItemStack expected) {
        return BeltSwitch.handle(player, new BeltSwitch.Click(player.containerMenu.containerId, gesture, button, target,
            expected.isEmpty() ? ItemStack.EMPTY : expected.copyWithCount(1)));
    }
    private static void clear(ServerPlayer player) {
        player.doCloseContainer();
        player.getInventory().clearContent();
    }
    /** A fresh block, or the held item for an item menu, with an empty inventory. */
    private static void open(GameTestHelper h, ServerPlayer player, String id) {
        clear(player);
        var level = h.getLevel();
        var at = h.absolutePos(STATION);
        Clearable.tryClear(level.getBlockEntity(at));
        level.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
        if (id.startsWith("use ")) {
            player.getInventory().selected = 0;
            var held = new ItemStack(item(id.substring(4)));
            player.getInventory().setItem(0, held);
            held.use(level, player, InteractionHand.MAIN_HAND);
        } else {
            level.setBlock(at, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState(), 18);
            var state = level.getBlockState(at);
            state.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
            if (player.containerMenu == player.inventoryMenu) {
                var menu = state.getMenuProvider(level, at);
                if (menu == null && level.getBlockEntity(at) instanceof MenuProvider own) menu = own;
                if (menu != null) player.openMenu(menu, buf -> buf.writeBlockPos(at));
            }
        }
        h.assertTrue(player.containerMenu != player.inventoryMenu, "Did not open " + id);
    }
    private static TreeMap<Integer, String> station(ServerPlayer player) {
        var found = new TreeMap<Integer, String>();
        for (var slot : player.containerMenu.slots)
            if (slot.container != player.getInventory() && slot.hasItem())
                found.put(slot.index, BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()) + " x" + slot.getItem().getCount());
        return found;
    }

    private static final List<String> MENUS = List.of("minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker", "minecraft:chest",
        "minecraft:barrel", "minecraft:shulker_box", "minecraft:hopper", "minecraft:dispenser", "minecraft:crafting_table", "minecraft:crafter",
        "minecraft:brewing_stand", "minecraft:beacon", "minecraft:anvil", "minecraft:enchanting_table", "minecraft:smithing_table",
        "minecraft:stonecutter", "minecraft:grindstone", "minecraft:loom", "minecraft:cartography_table",
        "create:schematicannon", "create:schematic_table", "create:package_frogport", "create:redstone_requester", "create:white_toolbox",
        "use create:filter", "use create:attribute_filter",
        "coppermine:integrated_kiln", "coppermine:crop_pot", "coppermine:mixer_golem", "coppermine:artisan_golem", "coppermine:gardener_golem",
        "coppermine:quarry_refinery", "coppermine:cobble_crucible", "coppermine:copper_chest", "coppermine:iron_chest");
    private static final List<String> ITEMS = List.of("minecraft:coal", "minecraft:raw_iron", "minecraft:iron_ingot", "minecraft:dirt",
        "minecraft:oak_log", "minecraft:blaze_powder", "minecraft:nether_wart", "minecraft:potion", "minecraft:lapis_lazuli", "minecraft:iron_pickaxe",
        "minecraft:paper", "minecraft:white_banner", "minecraft:lava_bucket", "minecraft:wheat_seeds", "minecraft:gunpowder",
        "minecraft:netherite_upgrade_smithing_template", "minecraft:cobblestone", "create:empty_schematic", "coppermine:barrel_drawer");

    /** The machine must take exactly what it takes from the bag, and the hidden bag must never notice. */
    @GameTest(template = "test_room", batch = "belt_switch_menus", timeoutTicks = 400)
    public static void beltSwitchSendsWhatTheBagWould(GameTestHelper h) {
        var player = player(h);
        int entered = 0, leaks = 0;
        for (String id : MENUS) for (String name : ITEMS) for (boolean full : new boolean[]{false, true}) {
            var key = new ItemStack(item(name));
            int stack = Math.min(64, key.getMaxStackSize());
            String what = name + " into " + id + (full ? " with a full bag" : "");
            open(h, player, id);
            var bag = BeltSwitch.bag(player.containerMenu, player);
            h.assertTrue(bag.size() == 27, id + " should have the switch");
            var proxy = bag.getLast();
            player.getInventory().setItem(proxy.getContainerSlot(), key.copyWithCount(stack));
            if (full) fill(player);
            player.containerMenu.clicked(proxy.index, 0, ClickType.QUICK_MOVE, player);
            var expected = station(player);
            int paid = stack - inBag(player, key);
            if (paid < stack && proxy.getItem().getCount() < stack - paid) leaks++;

            open(h, player, id);
            var belt = wear(player, 2);
            stock(player, belt, 30, key, stack * 3);
            if (full) fill(player);
            var before = player.getInventory().items.stream().map(ItemStack::copy).toList();
            click(player, Gesture.SEND, 0, 30, key);
            h.assertTrue(station(player).equals(expected), what + ": " + station(player) + " instead of " + expected);
            h.assertTrue(stack * 3 - inBelt(player, key) == paid, what + " cost " + (stack * 3 - inBelt(player, key)) + " instead of " + paid);
            for (int i = 0; i < 36; i++)
                h.assertTrue(ItemStack.matches(before.get(i), player.getInventory().items.get(i)), what + " changed bag slot " + i);
            if (paid > 0) entered++;
        }
        // Without these the comparison could pass while proving nothing.
        h.assertTrue(entered > 200, "Too few items entered a machine: " + entered);
        h.assertTrue(leaks > 50, "Too few ordinary Shift-clicks fell back to the hotbar: " + leaks);
        clear(player);
        h.succeed();
    }
    private static void fill(ServerPlayer player) {
        var items = player.getInventory().items;
        for (int i = 0; i < items.size(); i++) if (items.get(i).isEmpty()) items.set(i, new ItemStack(Items.TUFF, 64));
    }

    @GameTest(template = "test_room", batch = "belt_switch", timeoutTicks = 200)
    public static void beltSwitchFeedsAFurnace(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:furnace");
        var menu = player.containerMenu;
        var belt = wear(player, 2);
        stock(player, belt, 0, ORE, 200); stock(player, belt, 30, COAL, 100); stock(player, belt, 31, DIRT, 70);

        h.assertTrue(click(player, Gesture.PICKUP, 1, 0, ORE) && menu.getCarried().getCount() == 32 && inBelt(player, ORE) == 168, "Right-click takes half a stack");
        menu.clicked(1, 0, ClickType.PICKUP, player);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().getCount() == 32 && station(player).isEmpty(), "Fuel and result slots refuse ore");
        menu.clicked(0, 1, ClickType.PICKUP, player);
        h.assertTrue(menu.getSlot(0).getItem().getCount() == 1, "Right-click places one");
        h.assertTrue(click(player, Gesture.PICKUP, 1, 0, ORE) && menu.getCarried().getCount() == 30 && inBelt(player, ORE) == 169, "Right-click stores one");
        h.assertTrue(click(player, Gesture.PICKUP, 0, 5, ItemStack.EMPTY) && menu.getCarried().isEmpty() && inBelt(player, ORE) == 199, "Left-click stores the rest");

        h.assertTrue(click(player, Gesture.SEND, 0, 30, COAL) && menu.getSlot(1).getItem().getCount() == 64 && inBelt(player, COAL) == 36, "Shift-click fuels the furnace");
        h.assertTrue(!click(player, Gesture.SEND, 0, 31, DIRT) && inBelt(player, DIRT) == 70, "Unusable items stay in the belt");

        h.assertTrue(!click(player, Gesture.PICKUP, 0, 0, COAL) && !click(player, Gesture.PICKUP, 0, 0, ItemStack.EMPTY), "A cell that changed is refused");
        h.assertTrue(!click(player, Gesture.PICKUP, 0, 54, ItemStack.EMPTY) && !click(player, Gesture.PICKUP, 0, -1, ORE)
            && !click(player, Gesture.PICKUP, 2, 0, ORE) && !click(player, Gesture.FETCH, 0, 999, ItemStack.EMPTY), "Nonsense is refused");
        h.assertTrue(!BeltSwitch.handle(player, new BeltSwitch.Click(menu.containerId + 1, Gesture.PICKUP, 0, 0, ORE)), "Another menu's click is refused");
        h.assertTrue(player.getInventory().isEmpty() && menu.getCarried().isEmpty(), "The bag stays untouched");
        wear(player, ItemStack.EMPTY);
        h.assertTrue(!click(player, Gesture.PICKUP, 0, 0, ORE), "No belt, no switch");
        clear(player);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "belt_switch", timeoutTicks = 200)
    public static void beltSwitchCollectsOutput(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:furnace");
        var furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(STATION));
        wear(player, 2);
        player.getInventory().setItem(4, INGOT.copyWithCount(10));
        furnace.setItem(2, INGOT.copyWithCount(40));
        h.assertTrue(click(player, Gesture.FETCH, 0, 2, ItemStack.EMPTY), "Fetch");
        h.assertTrue(furnace.getItem(2).isEmpty() && inBelt(player, INGOT) == 40 && player.getInventory().getItem(4).getCount() == 10, "Output goes to the belt and the carried ingots stay");

        // The belt has room even though the bag doesn't.
        fill(player);
        player.getInventory().setItem(4, new ItemStack(Items.TUFF, 64));
        furnace.setItem(2, INGOT.copyWithCount(40));
        click(player, Gesture.FETCH, 0, 2, ItemStack.EMPTY);
        h.assertTrue(furnace.getItem(2).isEmpty() && inBelt(player, INGOT) == 80 && inBag(player, new ItemStack(Items.TUFF)) == 36 * 64, "A full bag doesn't block output");
        // With no belt room either, the output waits where it is.
        var small = wear(player, 1);
        for (int i = 0; i < 27; i++) {
            var filler = new ItemStack(Items.PAPER);
            filler.set(DataComponents.CUSTOM_NAME, Component.literal("Filler " + i));
            stock(player, small, i, filler, 1);
        }
        furnace.setItem(2, INGOT.copyWithCount(40));
        click(player, Gesture.FETCH, 0, 2, ItemStack.EMPTY);
        h.assertTrue(furnace.getItem(2).getCount() == 40 && inBag(player, new ItemStack(Items.TUFF)) == 36 * 64, "Output waits when nothing has room");

        // A hotbar stack the machine can't use would land in the hidden bag.
        player.getInventory().clearContent();
        wear(player, 2);
        player.getInventory().setItem(0, DIRT.copyWithCount(12));
        var bar = player.containerMenu.slots.stream().filter(s -> s.container == player.getInventory() && s.getContainerSlot() == 0).findFirst().orElseThrow();
        click(player, Gesture.FETCH, 0, bar.index, ItemStack.EMPTY);
        h.assertTrue(inBelt(player, DIRT) == 12 && player.getInventory().isEmpty(), "A hotbar stack goes to the side that is showing");
        // So does one with the 27 main slots full, whether or not the hotbar has a gap.
        for (boolean gap : new boolean[]{false, true}) {
            fill(player);
            wear(player, 2);
            player.getInventory().setItem(0, DIRT.copyWithCount(12));
            if (gap) player.getInventory().setItem(4, ItemStack.EMPTY);
            int others = inBag(player, new ItemStack(Items.TUFF));
            click(player, Gesture.FETCH, 0, bar.index, ItemStack.EMPTY);
            h.assertTrue(inBelt(player, DIRT) == 12 && inBag(player, DIRT) == 0 && inBag(player, new ItemStack(Items.TUFF)) == others,
                "A hotbar stack reaches the belt past a full bag, hotbar gap " + gap);
        }
        player.getInventory().clearContent();
        var bagSlot = BeltSwitch.bag(player.containerMenu, player).getFirst();
        player.getInventory().setItem(9, DIRT.copyWithCount(3));
        h.assertTrue(!click(player, Gesture.FETCH, 0, bagSlot.index, ItemStack.EMPTY) && inBag(player, DIRT) == 3, "The hidden bag can't be clicked");
        clear(player);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "belt_switch", timeoutTicks = 200)
    public static void beltSwitchReturnsTheCursor(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:furnace");
        var belt = wear(player, 2);
        stock(player, belt, 40, ORE, 200);
        click(player, Gesture.PICKUP, 0, 40, ORE);
        player.containerMenu.clicked(0, 1, ClickType.PICKUP, player);
        player.doCloseContainer();
        h.assertTrue(inBelt(player, ORE) == 199 && player.getInventory().isEmpty(), "Closing sends the rest home " + inBelt(player, ORE));

        // Used up, then the same item picked up elsewhere: that stack was never the belt's.
        open(h, player, "minecraft:furnace");
        wear(player, belt);
        click(player, Gesture.PICKUP, 0, 40, ORE);
        player.containerMenu.clicked(0, 0, ClickType.PICKUP, player);
        player.getInventory().setItem(0, ORE.copyWithCount(20));
        var bar = player.containerMenu.slots.stream().filter(s -> s.container == player.getInventory() && s.getContainerSlot() == 0).findFirst().orElseThrow();
        player.containerMenu.clicked(bar.index, 0, ClickType.PICKUP, player);
        player.doCloseContainer();
        h.assertTrue(inBelt(player, ORE) == 135 && inBag(player, ORE) == 20, "Bag items return to the bag " + inBelt(player, ORE) + "/" + inBag(player, ORE));

        // A belt taken off meanwhile can't take its stock back. Nothing may vanish.
        open(h, player, "minecraft:furnace");
        click(player, Gesture.PICKUP, 0, 40, ORE);
        wear(player, ItemStack.EMPTY);
        player.doCloseContainer();
        h.assertTrue(inBag(player, ORE) == 64, "Stock of a removed belt goes to the bag");
        wear(player, belt);
        h.assertTrue(inBelt(player, ORE) == 71, "The removed belt paid once");

        // A save while belt stock is on the cursor keeps it. Vanilla's own cursor items keep vanilla's rule.
        open(h, player, "minecraft:furnace");
        click(player, Gesture.PICKUP, 0, 40, ORE);
        h.assertTrue(saved(player).contains("raw_iron"), "Saved with the player");
        click(player, Gesture.PICKUP, 0, 40, ORE);
        h.assertTrue(saved(player).isEmpty(), "Put back, so nothing to save");
        player.containerMenu.setCarried(DIRT.copyWithCount(5));
        h.assertTrue(saved(player).isEmpty(), "Ordinary cursor items aren't ours to save");
        player.containerMenu.setCarried(ItemStack.EMPTY);
        clear(player);
        h.succeed();
    }
    private static String saved(ServerPlayer player) {
        var tag = player.saveWithoutId(new CompoundTag()).getCompound("neoforge:attachments").get("coppermine:workshop_cursor");
        return tag == null ? "" : tag.toString();
    }

    @GameTest(template = "test_room", batch = "belt_switch", timeoutTicks = 200)
    public static void beltSwitchStaysOffOtherScreens(GameTestHelper h) {
        var player = player(h);
        wear(player, 2);
        h.assertTrue(BeltSwitch.bag(player.inventoryMenu, player).isEmpty(), "The player inventory keeps its Belt button");
        h.assertTrue(BeltSwitch.bag(new top.theillusivec4.curios.common.inventory.container.CuriosContainer(7, player.getInventory()), player).isEmpty(), "Curios is excluded");
        for (String id : List.of("coppermine:project_table", "coppermine:precision_funnel", "coppermine:mechanical_assembly_golem", "coppermine:milling_column")) {
            open(h, player, id);
            h.assertTrue(BeltSwitch.bag(player.containerMenu, player).isEmpty(), id + " has its own switch or only a sample palette");
            h.assertTrue(!click(player, Gesture.PICKUP, 0, 0, ItemStack.EMPTY), id + " refuses the packet");
        }
        var named = new ItemStack(Items.DIAMOND_SWORD);
        named.setDamageValue(9);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Edge"));
        var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), player.registryAccess());
        BeltSwitch.Click.CODEC.encode(buf, new BeltSwitch.Click(7, Gesture.SEND, 1, 700, named));
        var back = BeltSwitch.Click.CODEC.decode(buf);
        h.assertTrue(back.menuId() == 7 && back.gesture() == Gesture.SEND && back.button() == 1 && back.target() == 700
            && ItemStack.matches(back.expected(), named) && !buf.isReadable(), "Packet round trip");
        buf.release();
        clear(player);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "belt_switch", timeoutTicks = 200)
    public static void beltSwitchLoadsACompanion(GameTestHelper h) {
        var player = player(h);
        var at = h.absolutePos(STATION);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
        var golem = CompanionContent.TYPE.get().create(h.getLevel());
        golem.moveTo(at, 0, 0);
        golem.deploy(player, new ItemStack(CompanionContent.COMPANION.get()));
        golem.setNoAi(true);
        golem.setNoGravity(true);
        h.getLevel().addFreshEntity(golem);
        player.containerMenu = new CompanionMenu(77, player.getInventory(), golem);
        var belt = wear(player, 2);
        stock(player, belt, 3, COAL, 100);
        h.assertTrue(click(player, Gesture.SEND, 0, 3, COAL) && inBelt(player, COAL) == 36 && station(player).containsValue("minecraft:coal x64"), "Cargo takes belt coal " + station(player));
        int cargo = station(player).firstKey();
        h.assertTrue(click(player, Gesture.FETCH, 0, cargo, ItemStack.EMPTY) && inBelt(player, COAL) == 100 && station(player).isEmpty() && player.getInventory().isEmpty(), "And gives it back");
        clear(player);
        golem.discard();
        h.succeed();
    }

    private static final ItemStack PLANK = new ItemStack(Items.OAK_PLANKS), STICK = new ItemStack(Items.STICK);
    /** What JEI sends for these recipe slots on the open menu, through the real packet format. */
    private static BeltRecipeTransfer recipe(ServerPlayer player, int firstGrid, int gridSize, boolean maximum, BeltRecipeTransfer.Need... needs) {
        var menu = player.containerMenu;
        var grid = java.util.stream.IntStream.range(firstGrid, firstGrid + gridSize).boxed().toList();
        var bag = menu.slots.stream().filter(s -> s.container == player.getInventory() && s.getContainerSlot() < 36).map(s -> s.index).toList();
        return sent(player, new BeltRecipeTransfer(menu.containerId, grid, bag, List.of(needs), maximum, true, -1));
    }
    private static BeltRecipeTransfer sent(ServerPlayer player, BeltRecipeTransfer request) {
        if (!request.fits(player.registryAccess())) throw new IllegalStateException("Too large to send");
        var buf = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), player.registryAccess());
        BeltRecipeTransfer.CODEC.encode(buf, request);
        return BeltRecipeTransfer.CODEC.decode(buf);
    }
    private static BeltRecipeTransfer.Need need(int to, ItemStack key) { return new BeltRecipeTransfer.Need(to, 1, key.copyWithCount(1)); }
    private static int inGrid(ServerPlayer player, ItemStack key) {
        return player.containerMenu.slots.stream().filter(s -> s.container != player.getInventory() && s.index > 0 && ItemStack.isSameItemSameComponents(s.getItem(), key))
            .mapToInt(s -> s.getItem().getCount()).sum();
    }

    /** A ladder-shaped plan: planks in 1 and 2, sticks in 5, from the grid, then the bag, then the belt. */
    @GameTest(template = "test_room", batch = "belt_recipe", timeoutTicks = 200)
    public static void beltRecipeFillsTheGrid(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:crafting_table");
        var menu = player.containerMenu;
        var belt = wear(player, 2);
        stock(player, belt, 40, PLANK, 100);
        stock(player, belt, 3, STICK, 10);
        player.getInventory().setItem(12, PLANK.copyWithCount(1));
        menu.getSlot(9).set(DIRT.copyWithCount(5));
        h.assertTrue(recipe(player, 1, 9, false, need(1, PLANK), need(2, PLANK), need(5, STICK)).apply(player), "One set");
        h.assertTrue(menu.getSlot(1).getItem().getCount() == 1 && menu.getSlot(2).getItem().getCount() == 1 && menu.getSlot(5).getItem().is(Items.STICK), "Grid filled");
        h.assertTrue(inBag(player, PLANK) == 0 && inBelt(player, PLANK) == 99 && inBelt(player, STICK) == 9, "The bag pays first, then the belt");
        h.assertTrue(inBag(player, DIRT) == 5 && inBelt(player, DIRT) == 0 && inGrid(player, DIRT) == 0, "The old grid returns to the bag");

        h.assertTrue(recipe(player, 1, 9, true, need(1, PLANK), need(2, PLANK), need(5, STICK)).apply(player), "As many as possible");
        h.assertTrue(inGrid(player, PLANK) == 20 && inGrid(player, STICK) == 10 && inBelt(player, STICK) == 0 && inBelt(player, PLANK) == 81, "Ten sets, limited by sticks");

        // A full bag sends a displaced grid to the belt.
        menu.slots.subList(1, 10).forEach(s -> s.set(ItemStack.EMPTY));
        player.getInventory().clearContent();
        fill(player);
        menu.getSlot(4).set(DIRT.copyWithCount(7));
        h.assertTrue(recipe(player, 1, 9, true, need(1, PLANK)).apply(player), "Full bag");
        h.assertTrue(inGrid(player, PLANK) == 64 && inBelt(player, PLANK) == 17 && inBelt(player, DIRT) == 7 && inBag(player, new ItemStack(Items.TUFF)) == 36 * 64, "Nothing is dropped");
        menu.slots.subList(1, 10).forEach(s -> s.set(ItemStack.EMPTY));
        clear(player);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "belt_recipe", timeoutTicks = 200)
    public static void beltRecipeFillsAFurnace(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:furnace");
        stock(player, wear(player, 2), 30, ORE, 200);
        h.assertTrue(recipe(player, 0, 1, true, need(0, ORE)).apply(player), "Ore");
        var furnace = (FurnaceBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(STATION));
        h.assertTrue(furnace.getItem(0).getCount() == 64 && inBelt(player, ORE) == 136, "A full stack of input");
        h.assertTrue(!recipe(player, 1, 1, false, need(1, ORE)).apply(player) && inBelt(player, ORE) == 136, "Ore is no fuel");
        clear(player);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "belt_recipe", timeoutTicks = 200)
    public static void beltRecipeRefusalsMoveNothing(GameTestHelper h) {
        var player = player(h);
        open(h, player, "minecraft:crafting_table");
        var menu = player.containerMenu;
        var belt = wear(player, 1);
        stock(player, belt, 0, PLANK, 10);
        player.getInventory().setItem(9, STICK.copyWithCount(1));
        menu.getSlot(9).set(DIRT.copyWithCount(5));
        var good = recipe(player, 1, 9, false, need(1, PLANK));
        var bag = good.inventory();
        var all = java.util.stream.IntStream.rangeClosed(0, 9).boxed().toList();
        int first = bag.getFirst();
        var requests = new java.util.LinkedHashMap<String, BeltRecipeTransfer>();
        requests.put("Too few sticks", recipe(player, 1, 9, false, need(1, PLANK), need(2, STICK), need(3, STICK)));
        requests.put("Another menu", new BeltRecipeTransfer(menu.containerId + 1, good.grid(), bag, good.needs(), false, true, -1));
        requests.put("Result slot as the target", new BeltRecipeTransfer(menu.containerId, all, bag, List.of(need(0, PLANK)), false, true, -1));
        requests.put("Bag slot as the grid", new BeltRecipeTransfer(menu.containerId, List.of(first), bag.subList(1, bag.size()), List.of(need(first, PLANK)), false, true, -1));
        requests.put("Slot used twice", new BeltRecipeTransfer(menu.containerId, good.grid(), List.of(1), good.needs(), false, true, -1));
        requests.put("Target outside the grid", recipe(player, 1, 9, false, need(0, PLANK)));
        requests.put("Target filled twice", recipe(player, 1, 9, false, need(1, PLANK), need(1, PLANK)));
        requests.put("Slot out of range", new BeltRecipeTransfer(menu.containerId, List.of(1, 500), bag, good.needs(), false, true, -1));
        requests.put("More than a stack", recipe(player, 1, 9, false, new BeltRecipeTransfer.Need(1, 65, PLANK.copyWithCount(1))));
        requests.forEach((what, request) -> {
            h.assertTrue(!request.apply(player), what + " should be refused");
            h.assertTrue(inBelt(player, PLANK) == 10 && inBag(player, STICK) == 1 && inGrid(player, DIRT) == 5 && inGrid(player, PLANK) == 0, what + " moved something");
        });
        wear(player, ItemStack.EMPTY);
        h.assertTrue(!good.apply(player) && inGrid(player, DIRT) == 5, "No belt");
        wear(player, belt);
        h.assertTrue(good.apply(player) && inBelt(player, PLANK) == 9 && inBag(player, DIRT) == 5, "The same request works with the belt");
        menu.slots.subList(1, 10).forEach(s -> s.set(ItemStack.EMPTY));
        clear(player);
        h.succeed();
    }
}
