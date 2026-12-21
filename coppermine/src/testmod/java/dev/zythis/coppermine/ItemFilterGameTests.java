package dev.zythis.coppermine;

import dev.zythis.coppermine.ItemFilters.Category;
import dev.zythis.coppermine.ItemFilters.Mode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.ClickType;
import net.neoforged.fml.ModList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Display-only drawer filters (#243): categories come from the game's own tabs, tags and components; Only and Hide
 * combine with Hide winning; choices survive a restart for their own player only; and a filtered view never changes
 * what is stored or what crafting can use.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ItemFilterGameTests {
    private ItemFilterGameTests() {}

    private static Path folder() {
        try { return Files.createTempDirectory("copperline-filters"); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    private static ItemFilters.Store store() { return new ItemFilters.Store(folder().resolve("filters.json")); }
    private static ItemFilters.Classifier classifier(GameTestHelper h) {
        var level = h.getLevel();
        return ItemFilters.Classifier.of(level.enabledFeatures(), false, level.registryAccess());
    }
    private static ItemStack of(Item item) { return new ItemStack(item); }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void categoriesComeFromTheGamesOwnData(GameTestHelper h) {
        var sorter = classifier(h);
        var seeds = sorter.categories(of(Items.WHEAT_SEEDS));
        h.assertTrue(seeds.contains(Category.SEEDS_CROPS) && !seeds.contains(Category.BUILDING), "wheat seeds: " + seeds);
        h.assertTrue(sorter.categories(of(Items.OAK_SAPLING)).contains(Category.SEEDS_CROPS), "a sapling is not a seed or crop");
        h.assertTrue(sorter.categories(of(Items.OAK_PLANKS)).contains(Category.BUILDING), "planks are not building blocks");
        h.assertTrue(sorter.categories(of(Items.IRON_INGOT)).contains(Category.ORES_METALS), "an ingot is not a metal");
        h.assertTrue(sorter.categories(of(Items.IRON_ORE)).contains(Category.ORES_METALS), "ore is not under ores and metals");
        h.assertTrue(sorter.categories(of(Items.FURNACE)).contains(Category.MACHINERY), "a furnace is not machinery");
        h.assertTrue(sorter.categories(of(Items.BREAD)).contains(Category.FOOD), "bread is not food");
        h.assertTrue(sorter.categories(of(Items.IRON_PICKAXE)).contains(Category.TOOLS), "a pickaxe is not a tool");
        h.assertTrue(sorter.categories(of(Items.IRON_CHESTPLATE)).contains(Category.EQUIPMENT), "armour is not equipment");
        h.assertTrue(sorter.categories(of(Items.BOW)).contains(Category.EQUIPMENT), "a bow is not equipment");
        h.assertTrue(sorter.categories(of(Items.STICK)).contains(Category.COMPONENTS), "a stick is not a part");
        h.assertTrue(sorter.categories(of(ProjectTableContent.ITEM.get())).contains(Category.MACHINERY),
            "the Project Table is not machinery: " + sorter.categories(of(ProjectTableContent.ITEM.get())));
        // A name tag has no tag or component that says what it is; only the creative tab does.
        h.assertTrue(ItemFilters.Classifier.withoutTabs().categories(of(Items.NAME_TAG)).equals(EnumSet.of(Category.MISC)),
            "an unknown item did not fall into Other");
        h.assertTrue(sorter.categories(of(Items.NAME_TAG)).contains(Category.TOOLS), "creative tab membership was ignored");
        h.assertTrue(sorter.categories(ItemStack.EMPTY).isEmpty(), "an empty stack has a category");
        h.assertTrue(ItemFilters.mod(of(ProjectTableContent.ITEM.get())).equals("coppermine")
            && ItemFilters.mod(of(Items.STICK)).equals("minecraft"), "mod namespaces are wrong");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void onlyAndHideCombineWithHideWinning(GameTestHelper h) {
        var sorter = classifier(h);
        var view = store().view("maker", "drawer");
        var planks = of(Items.OAK_PLANKS); var seeds = of(Items.WHEAT_SEEDS); var iron = of(Items.IRON_INGOT);
        var bread = of(Items.BREAD); var carrot = of(Items.CARROT); var table = of(ProjectTableContent.ITEM.get());
        h.assertFalse(view.active(), "a new view started with filters");
        for (var stack : List.of(planks, seeds, iron, bread, carrot, table))
            h.assertTrue(view.shows(stack, sorter), "an unfiltered view hid " + stack);
        h.assertFalse(view.shows(ItemStack.EMPTY, sorter), "an empty cell counted as a shown item");

        view.set(Category.SEEDS_CROPS, Mode.HIDE);
        h.assertTrue(view.active() && !view.shows(seeds, sorter) && view.shows(planks, sorter) && view.shows(iron, sorter),
            "hiding seeds hid the wrong items");

        view.set(Category.BUILDING, Mode.ONLY);
        h.assertTrue(view.shows(planks, sorter) && !view.shows(iron, sorter) && !view.shows(bread, sorter),
            "Only Building let other items through");
        view.set(Category.ORES_METALS, Mode.ONLY);
        h.assertTrue(view.shows(planks, sorter) && view.shows(iron, sorter) && !view.shows(bread, sorter),
            "two Only choices did not combine as either one");

        view.set(Category.BUILDING, Mode.ANY); view.set(Category.ORES_METALS, Mode.ANY);
        view.set(Category.FOOD, Mode.ONLY);
        h.assertTrue(view.shows(bread, sorter) && !view.shows(carrot, sorter),
            "a carrot is food and a crop: Hide must win over Only");

        view.reset();
        view.hide("minecraft", true);
        h.assertTrue(view.active() && !view.shows(planks, sorter) && view.shows(table, sorter), "hiding a mod failed");
        view.hide("minecraft", false);
        h.assertFalse(view.active(), "showing the mod again left a filter on");
        h.assertTrue(view.mode(Category.FOOD) == Mode.ANY && Mode.ANY.next() == Mode.ONLY && Mode.ONLY.next() == Mode.HIDE
            && Mode.HIDE.next() == Mode.ANY, "the Any, Only, Hide cycle is wrong");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void filtersSurviveARestartForTheirOwnPlayer(GameTestHelper h) {
        var file = folder().resolve("nested").resolve("filters.json");
        var before = new ItemFilters.Store(file);
        var mine = before.view("maker", "drawer");
        mine.set(Category.SEEDS_CROPS, Mode.HIDE);
        mine.set(Category.BUILDING, Mode.ONLY);
        mine.hide("create", true);
        before.view("maker", "belt_drawer").set(Category.FOOD, Mode.HIDE);

        var after = new ItemFilters.Store(file); // a restart: nothing kept in memory
        var again = after.view("maker", "drawer");
        h.assertTrue(again.mode(Category.SEEDS_CROPS) == Mode.HIDE && again.mode(Category.BUILDING) == Mode.ONLY
            && again.hidden("create") && again.mode(Category.FOOD) == Mode.ANY, "the drawer's filters were not restored");
        h.assertTrue(after.view("maker", "belt_drawer").mode(Category.FOOD) == Mode.HIDE
            && after.view("maker", "belt_drawer").mode(Category.SEEDS_CROPS) == Mode.ANY, "the belt's filters leaked or were lost");
        h.assertFalse(after.view("someone_else", "drawer").active(), "another player saw this player's filters");

        again.reset();
        var cleared = new ItemFilters.Store(file);
        h.assertFalse(cleared.view("maker", "drawer").active(), "Reset did not survive a restart");
        h.assertTrue(cleared.view("maker", "belt_drawer").active(), "resetting one view cleared another");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void unknownOrDamagedSavedFiltersAreHandled(GameTestHelper h) {
        try {
            var file = folder().resolve("filters.json");
            Files.writeString(file, """
                {"version": 1, "players": {"maker": {"drawer": {
                  "categories": {"seeds_crops": "hide", "rockets": "only", "food": "maybe", "tools": "any"},
                  "hidden_mods": ["mod_that_was_removed", 7]
                }}}}""", StandardCharsets.UTF_8);
            var view = new ItemFilters.Store(file).view("maker", "drawer");
            h.assertTrue(view.mode(Category.SEEDS_CROPS) == Mode.HIDE && view.mode(Category.FOOD) == Mode.ANY
                && view.mode(Category.TOOLS) == Mode.ANY, "known choices were not kept, or unknown ones were guessed");
            h.assertTrue(view.hidden("mod_that_was_removed"), "a removed mod's choice was dropped; it should return with the mod");

            Files.writeString(file, "{ not json", StandardCharsets.UTF_8);
            var damaged = new ItemFilters.Store(file);
            h.assertFalse(damaged.view("maker", "drawer").active(), "a damaged file produced filters");
            damaged.view("maker", "drawer").set(Category.MISC, Mode.HIDE);
            h.assertTrue(new ItemFilters.Store(file).view("maker", "drawer").mode(Category.MISC) == Mode.HIDE,
                "a damaged file was not rewritten by the next change");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        h.succeed();
    }

    /** The acceptance case: a completely full drawer with seeds hidden, then Reset brings every item back. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFullDrawerWithSeedsHiddenKeepsEveryItem(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = bench.open(bench.p);
        int cells = menu.drawerSlots();
        // One kind per cell (the drawer merges repeats), seeds and crops mixed through; counts differ so a lost stack shows.
        var kinds = List.of(Items.WHEAT_SEEDS, Items.OAK_PLANKS, Items.BEETROOT_SEEDS, Items.IRON_INGOT, Items.BREAD,
            Items.MELON_SEEDS, Items.COBBLESTONE, Items.PUMPKIN_SEEDS, Items.STICK, Items.OAK_SAPLING, Items.BIRCH_PLANKS,
            Items.TORCHFLOWER_SEEDS, Items.STONE, Items.CARROT, Items.GLASS, Items.POTATO, Items.COPPER_INGOT, Items.WHEAT,
            Items.GOLD_INGOT, Items.BIRCH_SAPLING, Items.IRON_ORE, Items.SPRUCE_SAPLING, Items.COOKED_BEEF, Items.STRING,
            Items.FURNACE, Items.REDSTONE, Items.SPRUCE_PLANKS);
        h.assertTrue(kinds.size() >= cells, "the fixture has fewer kinds than drawer cells: " + cells);
        for (int i = 0; i < cells; i++) bench.item(ProjectTableEntity.GRID + i, kinds.get(i), 1 + i);
        bench.sync(menu);
        var stock = new ArrayList<ItemStack>();
        for (int i = 0; i < cells; i++) stock.add(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).getItem());
        h.assertTrue(stock.stream().noneMatch(ItemStack::isEmpty), "the drawer was not completely full");
        int wheatBefore = menu.matchingDrawerCount(of(Items.WHEAT_SEEDS)), planksBefore = menu.matchingDrawerCount(of(Items.OAK_PLANKS));

        var sorter = classifier(h);
        var view = store().view("maker", "drawer");
        view.set(Category.SEEDS_CROPS, Mode.HIDE);
        var visible = ItemFilters.visible(stock, null, view.rules(), sorter, ProjectTableEntity.PAGE);
        java.util.function.IntPredicate seed = i -> sorter.categories(stock.get(i)).contains(Category.SEEDS_CROPS);
        int seedCells = (int) java.util.stream.IntStream.range(0, cells).filter(seed).count();
        h.assertTrue(seedCells >= 10, "the fixture's seeds and crops were not recognised: " + seedCells);
        h.assertTrue(visible.hidden() == seedCells && visible.matches().size() == cells - seedCells,
            "seeds hidden " + visible.hidden() + " of " + seedCells + ", shown " + visible.matches().size());
        for (var item : List.of(Items.WHEAT_SEEDS, Items.OAK_SAPLING, Items.CARROT, Items.WHEAT))
            h.assertFalse(visible.matches().contains(kinds.indexOf(item)), item + " stayed in view");
        for (var item : List.of(Items.OAK_PLANKS, Items.IRON_INGOT, Items.BREAD, Items.FURNACE))
            h.assertTrue(visible.matches().contains(kinds.indexOf(item)), item + " was hidden with the seeds");
        h.assertTrue(visible.shown().equals(visible.matches()), "a full drawer has no empty cells to offer, but some were added");

        int[] page = visible.shown().stream().limit(ProjectTableEntity.PAGE).mapToInt(Integer::intValue).toArray();
        h.assertTrue(menu.setDrawerView(true, page), "the server refused the filtered view");
        for (int i = 0; i < cells; i++) {
            h.assertTrue(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).isActive() == !seed.test(i),
                "drawer cell " + i + " visibility does not match the filter");
        }
        h.assertTrue(menu.matchingDrawerCount(of(Items.WHEAT_SEEDS)) == wheatBefore
            && menu.matchingDrawerCount(of(Items.OAK_PLANKS)) == planksBefore, "filtering changed what crafting can use");
        for (int i = 0; i < cells; i++)
            h.assertTrue(ItemStack.isSameItemSameComponents(bench.table.getItem(ProjectTableEntity.GRID + i), stock.get(i)),
                "filtering moved drawer cell " + i);

        view.reset();
        h.assertFalse(view.active(), "Reset left a filter on");
        h.assertTrue(menu.setDrawerView(false, new int[0]), "the unfiltered view was refused");
        for (int i = 0; i < Math.min(cells, ProjectTableEntity.PAGE); i++)
            h.assertTrue(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).isActive(), "Reset did not bring back cell " + i);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void filtersAndFindNarrowTogether(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = bench.open(bench.p);
        bench.item(ProjectTableEntity.GRID, Items.WHEAT_SEEDS, 5);
        bench.item(ProjectTableEntity.GRID + 1, Items.OAK_PLANKS, 6);
        bench.item(ProjectTableEntity.GRID + 2, Items.OAK_LOG, 7);
        bench.item(ProjectTableEntity.GRID + 3, Items.IRON_INGOT, 8);
        bench.sync(menu);
        var stock = new ArrayList<ItemStack>();
        for (int i = 0; i < menu.drawerSlots(); i++) stock.add(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).getItem());
        var sorter = classifier(h);
        var view = store().view("maker", "drawer");
        view.set(Category.SEEDS_CROPS, Mode.HIDE);

        // Filters alone: the last page is topped up with empty cells so there is somewhere to drop an item.
        var filtered = ItemFilters.visible(stock, null, view.rules(), sorter, ProjectTableEntity.PAGE);
        h.assertTrue(filtered.matches().equals(List.of(1, 2, 3)) && filtered.hidden() == 1, "filters alone: " + filtered);
        // Every empty cell fits on this one page; the hidden seed's cell is the only one not offered.
        h.assertTrue(filtered.shown().size() == menu.drawerSlots() - 1 && filtered.shown().subList(3, filtered.shown().size())
            .stream().allMatch(i -> stock.get(i).isEmpty()), "the page was not topped up with empty cells: " + filtered.shown());
        h.assertTrue(menu.setDrawerView(true, filtered.shown().stream().mapToInt(Integer::intValue).toArray()),
            "the server refused a page with empty cells");

        // Find's text narrows further and does not add empty cells.
        var oak = new DrawerFindQuery("oak");
        var found = ItemFilters.visible(stock, oak::matches, view.rules(), sorter, ProjectTableEntity.PAGE);
        h.assertTrue(found.matches().equals(List.of(1, 2)) && found.shown().equals(found.matches()), "Find with filters: " + found);
        var seeds = new DrawerFindQuery("seeds");
        h.assertTrue(ItemFilters.visible(stock, seeds::matches, view.rules(), sorter, ProjectTableEntity.PAGE).matches().isEmpty(),
            "Find showed an item the filters hide");

        // Sorting rearranges the drawer; the filtered view follows the items, not the old cells.
        h.assertTrue(menu.clickMenuButton(bench.p, ProjectTableMenu.SORT_BY_COUNT), "the drawer did not sort");
        bench.sync(menu);
        var sorted = new ArrayList<ItemStack>();
        for (int i = 0; i < menu.drawerSlots(); i++) sorted.add(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).getItem());
        var after = ItemFilters.visible(sorted, null, view.rules(), sorter, ProjectTableEntity.PAGE);
        h.assertTrue(after.matches().size() == 3 && after.matches().stream().noneMatch(i -> sorted.get(i).is(Items.WHEAT_SEEDS)),
            "after sorting the filter showed " + after.matches());
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theFilterPanelCoversOnlyTheDrawer(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = bench.open(bench.p);
        bench.item(ProjectTableEntity.GRID, Items.OAK_PLANKS, 4);
        bench.sync(menu);
        var drawer = menu.getSlot(ProjectTableMenu.drawerMenuSlot(0));
        var grid = menu.getSlot(1);
        h.assertTrue(drawer.isActive() && grid.isActive(), "slots started hidden");
        menu.coverDrawer(true);
        h.assertTrue(menu.drawerCovered() && !drawer.isActive() && grid.isActive(), "the panel covered the wrong slots");
        boolean playerShown = false;
        for (var slot : menu.slots) if (slot.container == bench.p.getInventory() && slot.isActive()) playerShown = true;
        h.assertTrue(playerShown, "the panel hid the player's inventory");
        h.assertTrue(menu.matchingDrawerCount(of(Items.OAK_PLANKS)) == 4, "covering the drawer changed what it holds");
        menu.coverDrawer(false);
        h.assertTrue(drawer.isActive(), "closing the panel did not bring the drawer back");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void filterRulesCrossTheNetworkIntact(GameTestHelper h) {
        var rules = new ItemFilters.Rules(Map.of(Category.SEEDS_CROPS, Mode.HIDE, Category.FOOD, Mode.ONLY, Category.TOOLS, Mode.ANY),
            Set.of("create", "minecraft"));
        h.assertTrue(rules.active() && !rules.modes().containsKey(Category.TOOLS), "Any was kept as a choice");
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        ItemFilters.Rules.CODEC.encode(buf, rules);
        var back = ItemFilters.Rules.CODEC.decode(buf);
        h.assertTrue(back.equals(rules) && back.mode(Category.FOOD) == Mode.ONLY && back.hiddenMods().contains("create"),
            "the rules changed on the way: " + back);
        var none = new FriendlyByteBuf(Unpooled.buffer());
        ItemFilters.Rules.CODEC.encode(none, ItemFilters.Rules.NONE);
        h.assertFalse(ItemFilters.Rules.CODEC.decode(none).active(), "no filters arrived as some");
        var hostile = new FriendlyByteBuf(Unpooled.buffer());
        hostile.writeVarInt(500);
        boolean refused = false;
        try { ItemFilters.Rules.CODEC.decode(hostile); } catch (DecoderException expected) { refused = true; }
        h.assertTrue(refused, "an oversized filter list was accepted");
        // A dedicated server sorts with the creative tabs too, like the client does.
        h.assertTrue(ItemFilters.forServer(h.getLevel().getServer()).categories(of(Items.NAME_TAG)).contains(Category.TOOLS),
            "the server's categories ignore the creative tabs");
        h.succeed();
    }

    /** The Work Belt only syncs one page of supplies, so the server lays out the filtered view itself. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theWorkBeltFiltersItsSuppliesOnTheServer(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 2);
        BeltContent.write(belt, data);
        var kinds = List.of(Items.WHEAT_SEEDS, Items.OAK_PLANKS, Items.BEETROOT_SEEDS, Items.IRON_INGOT, Items.CARROT, Items.BREAD,
            Items.COBBLESTONE, Items.MELON_SEEDS, Items.STICK, Items.OAK_SAPLING, Items.BIRCH_PLANKS, Items.PUMPKIN_SEEDS, Items.STONE,
            Items.GLASS, Items.POTATO, Items.COPPER_INGOT, Items.WHEAT, Items.GOLD_INGOT, Items.BIRCH_SAPLING, Items.IRON_ORE,
            Items.COOKED_BEEF, Items.STRING, Items.FURNACE, Items.REDSTONE, Items.SPRUCE_PLANKS, Items.FLINT, Items.CLAY_BALL,
            Items.BRICK, Items.FEATHER, Items.TORCHFLOWER_SEEDS);
        data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, p.registryAccess());
        for (int i = 0; i < kinds.size(); i++)
            if (!BeltContent.insert(drawer, new ItemStack(kinds.get(i), 1 + i)).isEmpty()) throw new IllegalStateException("stock did not fit");
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, belt);
        var menu = new BeltMenu(8, p.getInventory(), BeltContent.identify(belt), null, null);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.pages() == 2 && menu.getSlot(0).getItem().is(Items.WHEAT_SEEDS), "the unfiltered belt is laid out wrong");

        var sorter = ItemFilters.forServer(p.server);
        int seeds = (int) kinds.stream().filter(k -> sorter.categories(of(k)).contains(Category.SEEDS_CROPS)).count();
        menu.setViewRules(new ItemFilters.Rules(Map.of(Category.SEEDS_CROPS, Mode.HIDE), Set.of()));
        h.assertTrue(menu.hiddenByFilters() == seeds && seeds >= 10, "hidden " + menu.hiddenByFilters() + " of " + seeds + " seeds");
        h.assertTrue(menu.pages() == 1 && menu.pageIndex() == 0, "the filtered supplies fill " + menu.pages() + " pages");
        var expected = kinds.stream().filter(k -> !sorter.categories(of(k)).contains(Category.SEEDS_CROPS)).toList();
        for (int i = 0; i < BeltMenu.GROUPS; i++) {
            var cell = menu.getSlot(i).getItem();
            if (i < expected.size()) h.assertTrue(cell.is(expected.get(i)) && menu.count(i) == 1 + kinds.indexOf(expected.get(i)),
                "cell " + i + " shows " + cell + " x" + menu.count(i) + ", expected " + expected.get(i));
        }
        h.assertFalse(menu.clickMenuButton(p, BeltMenu.SELECT_PAGE + 1), "a page past the filtered list was accepted");

        // Clicks reach the group the cell shows, not the group that used to sit there.
        menu.clicked(0, 1, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().is(expected.getFirst()) && menu.getCarried().getCount() == 1,
            "right-clicking the first filtered cell took " + menu.getCarried());
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().isEmpty(), "the item did not go back");
        var stored = BeltContent.storage(BeltContent.read(belt), p.registryAccess());
        for (int i = 0; i < kinds.size(); i++)
            h.assertTrue(stored.exactCount(new ItemStack(kinds.get(i))) == 1 + i, kinds.get(i) + " count changed under the filter");

        menu.setViewRules(ItemFilters.Rules.NONE);
        h.assertTrue(menu.pages() == 2 && menu.hiddenByFilters() == 0 && menu.getSlot(0).getItem().is(Items.WHEAT_SEEDS),
            "clearing the filters did not restore every group");
        h.succeed();
    }

    /** A refresh keeps every visible cell in place (#250); only a cell the view now hides gives way. */
    @GameTest(template = "test_room")
    public static void aRefreshedViewKeepsItsCellsInPlace(GameTestHelper h) {
        var item = new ItemStack(Items.IRON_INGOT);
        var empty = ItemStack.EMPTY;
        // Find showed cells 0, 1 and 3. Cell 0 has since emptied, cell 1 holds something Find hides, 7 and 9 match.
        var drawer = List.of(empty, new ItemStack(Items.DIRT), empty, item, empty, empty, empty, item, empty, item);
        var now = new ItemFilters.Visible(List.of(3, 7, 9), List.of(3, 7, 9), 0);
        var settled = ItemFilters.settle(List.of(0, 1, 3), now, drawer, 4, false);
        h.assertTrue(settled.equals(List.of(0, 7, 3, 9)), "Find's refresh moved cells: " + settled);

        // Filters alone top the last page up with free cells, and a cell past a shrunken drawer goes.
        var stock = List.of(empty, item, empty, item, empty, empty);
        var full = new ItemFilters.Visible(List.of(1, 3), List.of(1, 3, 0, 2), 0);
        settled = ItemFilters.settle(List.of(1, 3, 12), full, stock, 4, true);
        h.assertTrue(settled.equals(List.of(1, 3, 0, 2)), "the topped-up refresh is wrong: " + settled);
        h.assertTrue(settled.stream().distinct().count() == settled.size(), "a cell appears twice: " + settled);
        h.succeed();
    }

    /** Emptying a filtered group leaves its cell, so the next click reaches the group the player saw (#250). */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFilteredBeltKeepsItsCellsWhileItsStockChanges(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var kinds = List.of(Items.WHEAT_SEEDS, Items.OAK_PLANKS, Items.BEETROOT_SEEDS, Items.IRON_INGOT, Items.COBBLESTONE, Items.STICK);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 1);
        BeltContent.write(belt, data);
        data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, p.registryAccess());
        for (int i = 0; i < kinds.size(); i++)
            if (!BeltContent.insert(drawer, new ItemStack(kinds.get(i), 1 + i)).isEmpty()) throw new IllegalStateException("stock did not fit");
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, belt);
        var menu = new BeltMenu(8, p.getInventory(), BeltContent.identify(belt), null, null);
        p.containerMenu = menu;
        menu.broadcastChanges();
        var sorter = ItemFilters.forServer(p.server);
        var rules = new ItemFilters.Rules(Map.of(Category.SEEDS_CROPS, Mode.HIDE), Set.of());
        menu.setViewRules(rules);
        var shown = kinds.stream().filter(k -> !sorter.categories(of(k)).contains(Category.SEEDS_CROPS)).toList();
        h.assertTrue(shown.size() == 4 && menu.getSlot(0).getItem().is(shown.get(0)) && menu.getSlot(1).getItem().is(shown.get(1)),
            "the filtered belt is laid out wrong: " + shown);

        // Take the whole first group. Its cell empties and nothing slides into it.
        menu.clicked(0, 0, ClickType.PICKUP, p);
        menu.broadcastChanges();
        h.assertTrue(menu.getCarried().is(shown.get(0)) && menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().is(shown.get(1)),
            "emptying the first cell moved the rest: cell 0 shows " + menu.getSlot(0).getItem() + ", cell 1 " + menu.getSlot(1).getItem());
        // The next click on the second cell reaches the group shown there, not the one after it.
        p.getInventory().add(menu.getCarried().copy());
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(1, 0, ClickType.PICKUP, p);
        menu.broadcastChanges();
        h.assertTrue(menu.getCarried().is(shown.get(1)), "the click on the second cell took " + menu.getCarried());

        // Choosing the filters again lays the view out from scratch, closing the gaps.
        menu.setViewRules(new ItemFilters.Rules(Map.of(Category.SEEDS_CROPS, Mode.HIDE), Set.of()));
        h.assertTrue(menu.getSlot(0).getItem().is(shown.get(2)) && menu.getSlot(1).getItem().is(shown.get(3)),
            "new rules kept the emptied cells: cell 0 shows " + menu.getSlot(0).getItem());
        h.succeed();
    }
}
