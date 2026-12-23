package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #379 owner decisions: a storage block or a loose ingot that mends an Omni-Tool spends exactly the nuggets' worth the repair
 * needs and gives every other nugget's worth back, at the bench and in a crafting grid. Change that can't fit holds the repair.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BlockRepairChangeGameTests {
    /** What {@code stacks} are worth in nuggets of their metal. */
    private static long ninths(Iterable<ItemStack> stacks) {
        long sum = 0;
        for (var s : stacks) {
            if (s.isEmpty()) continue;
            var payment = Metalwork.payment(s);
            sum += (payment == null ? 1L : 9L * payment.value()) * s.getCount();
        }
        return sum;
    }

    /** Fewest items: never nine or more loose nuggets or ingots of change. */
    private static boolean fewest(List<ItemStack> change) {
        return change.stream().noneMatch(s -> s.getCount() >= 9 && (Metalwork.payment(s) == null || Metalwork.payment(s).value() == 1));
    }

    /** An Omni-Tool reforged around iron, so its repairs run at the field rate rather than the copper bench rate. */
    private static ItemStack ironCore(GameTestHelper h) {
        var four = ToolmakingMenu.quote(OmniToolGameTests.fresh(), new ItemStack(Items.IRON_INGOT, 64), null, true, true, true).result();
        var ready = OmniToolGameTests.withXp(four, OmniTool.Function.MINING, OmniTool.LEVELS[3]);
        var iron = ToolmakingMenu.planAtTable(ready, new ItemStack(Items.IRON_INGOT), null, true, true).result();
        h.assertTrue(OmniTool.core(iron) == Items.IRON_INGOT, "fixture: the tool was not reforged around iron");
        return iron;
    }

    /** The bench quote for {@code block}, checked against the same repair paid in loose nuggets. */
    private static void conserves(GameTestHelper h, ItemStack tool, ItemStack block, Item nugget, String what) {
        var byNuggets = ToolmakingMenu.planAtTable(tool, new ItemStack(nugget, 64 * 9), null, false, false);
        var byBlock = ToolmakingMenu.planAtTable(tool, block, null, false, false);
        h.assertTrue(byNuggets.status() == ToolmakingMenu.REPAIR && byBlock.status() == ToolmakingMenu.REPAIR,
            what + ": expected two repairs, got " + byNuggets.status() + " and " + byBlock.status());
        h.assertTrue(byBlock.materialUse() == 1 && ItemStack.matches(byBlock.result(), byNuggets.result()),
            what + ": the block should mend exactly as loose nuggets do, with one block");
        var back = byBlock.changeFor(block);
        h.assertTrue(byNuggets.materialUse() + ninths(back) == 81 && fewest(back),
            what + ": spent " + byNuggets.materialUse() + " nuggets' worth of 81 but returned " + back);
    }

    /** One point of damage: a copper block spends what one point needs and returns the rest as ingots and nuggets. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aOnePointBlockRepairGivesBackEveryNuggetItDidNotSpend(GameTestHelper h) {
        var nugget = AllItems.COPPER_NUGGET.get();
        h.assertTrue(Metalwork.nugget(Items.COPPER_INGOT) == nugget && Metalwork.nugget(Items.IRON_INGOT) == Items.IRON_NUGGET
            && Metalwork.nugget(Items.DIAMOND) == null, "each metal should count out in its own nugget");
        var copper = OmniToolGameTests.fresh();
        copper.setDamageValue(1);
        conserves(h, copper, new ItemStack(Items.COPPER_BLOCK), nugget, "one point on copper");
        var plan = ToolmakingMenu.planAtTable(copper, new ItemStack(Items.COPPER_BLOCK), null, false, false);
        h.assertTrue(plan.nuggets() > 0, "one point should leave loose nuggets of change, got " + plan.change() + " ingots and " + plan.nuggets());

        var iron = ironCore(h);
        iron.setDamageValue(1);
        conserves(h, iron, new ItemStack(Items.IRON_BLOCK), Items.IRON_NUGGET, "one point on iron");
        h.succeed();
    }

    /**
     * A worn-out tool takes the most a block can give. At the default rates one block more than covers a full repair, so the
     * rest still comes back; the whole-ingot price it replaces would have kept up to eight nuggets' worth.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aFullRepairFromABlockSpendsOnlyWhatItMends(GameTestHelper h) {
        var copper = OmniToolGameTests.fresh();
        copper.setDamageValue(copper.getMaxDamage() - 1);
        conserves(h, copper, new ItemStack(Items.COPPER_BLOCK), AllItems.COPPER_NUGGET.get(), "full repair on copper");
        var iron = ironCore(h);
        iron.setDamageValue(iron.getMaxDamage() - 1);
        conserves(h, iron, new ItemStack(Items.IRON_BLOCK), Items.IRON_NUGGET, "full repair on iron");
        // Loose ingots are priced to the nugget too, never costing more ingots than before; nuggets never come back as change.
        var ingots = new ItemStack(Items.IRON_INGOT, 64);
        var byIngots = ToolmakingMenu.planAtTable(iron, ingots, null, false, false);
        var byNuggets = ToolmakingMenu.planAtTable(iron, new ItemStack(Items.IRON_NUGGET, 64 * 9), null, false, false);
        h.assertTrue(byIngots.status() == ToolmakingMenu.REPAIR && byIngots.change() == 0
            && byNuggets.materialUse() + byIngots.nuggets() == 9 * byIngots.materialUse()
            && byIngots.materialUse() == OmniTool.repairMaterialCount(iron, ingots),
            "a full ingot repair spent " + byIngots.materialUse() + " ingots for " + byNuggets.materialUse() + " nuggets' worth and returned "
                + byIngots.change() + " ingots and " + byIngots.nuggets() + " nuggets");
        h.assertTrue(!byNuggets.givesChange(), "a nugget repair gave change");
        h.succeed();
    }

    /** #379: a partly spent ingot returns its unspent nuggets; a fully spent one returns nothing. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anIngotRepairGivesBackOnlyTheNuggetsItDidNotSpend(GameTestHelper h) {
        var copper = OmniToolGameTests.fresh();
        copper.setDamageValue(1);
        var iron = ironCore(h);
        iron.setDamageValue(1);
        record Case(ItemStack tool, Item ingot, Item nugget) {}
        for (var c : List.of(new Case(copper, Items.COPPER_INGOT, AllItems.COPPER_NUGGET.get()), new Case(iron, Items.IRON_INGOT, Items.IRON_NUGGET))) {
            var byNuggets = ToolmakingMenu.planAtTable(c.tool(), new ItemStack(c.nugget(), 64), null, false, false);
            var byIngot = ToolmakingMenu.planAtTable(c.tool(), new ItemStack(c.ingot(), 3), null, false, false);
            var back = byIngot.changeFor(new ItemStack(c.ingot()));
            h.assertTrue(byIngot.status() == ToolmakingMenu.REPAIR && byIngot.materialUse() == 1
                && ItemStack.matches(byIngot.result(), byNuggets.result())
                && byNuggets.materialUse() + ninths(back) == 9 && back.stream().allMatch(s -> s.is(c.nugget())),
                c.ingot() + ": one point spent " + byNuggets.materialUse() + " nuggets' worth of an ingot but returned " + back);
        }
        // Damage one ingot mends exactly: nothing comes back.
        var exact = ironCore(h);
        int damage = 1;
        while (damage < exact.getMaxDamage()) {
            exact.setDamageValue(damage);
            if (ToolmakingMenu.planAtTable(exact, new ItemStack(Items.IRON_NUGGET, 64), null, false, false).materialUse() == 9) break;
            damage++;
        }
        var spent = ToolmakingMenu.planAtTable(exact, new ItemStack(Items.IRON_INGOT, 3), null, false, false);
        h.assertTrue(damage < exact.getMaxDamage() && spent.status() == ToolmakingMenu.REPAIR && spent.materialUse() == 1 && !spent.givesChange(),
            "a fully spent ingot (damage " + damage + ") should give no change: " + spent.change() + " ingots, " + spent.nuggets() + " nuggets");
        h.succeed();
    }

    /** #379: an ingot's nuggets of change need room too; the bench holds the repair, then pays once. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFullInventoryHoldsAnIngotRepairUntilItsNuggetsFit(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = new ToolmakingMenu(7, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.broadcastChanges();
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(1);
        var ingots = new ItemStack(Items.COPPER_INGOT, 2);
        var reference = ToolmakingMenu.planAtTable(tool, new ItemStack(Items.COPPER_INGOT), bench.p, false, false);
        h.assertTrue(reference.nuggets() > 0 && reference.change() == 0, "fixture: one point should leave nuggets of change");

        var inventory = bench.p.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) inventory.items.set(i, new ItemStack(Items.DIRT, 64));
        menu.getSlot(ToolmakingMenu.TOOL).set(tool.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(ingots.copy());
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM && menu.detail() == 1 && menu.preview().isEmpty(),
            "a full inventory should ask for room for one stack, status " + menu.status() + "/" + menu.detail());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(menu.getSlot(ToolmakingMenu.MATERIAL).getItem(), ingots)
            && ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(), tool), "a held repair changed the tool or the ingots");

        // A part stack of the same nuggets is room enough.
        inventory.items.set(0, new ItemStack(AllItems.COPPER_NUGGET.get(), 64 - reference.nuggets()));
        bench.p.tickCount = 0;
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR && menu.changeNuggets(false) == reference.nuggets()
            && ItemStack.matches(menu.preview(), reference.result()), "room in a nugget stack should allow the repair, status " + menu.status());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(ItemStack.matches(menu.getCarried(), reference.result()) && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1
            && inventory.items.get(0).getCount() == 64, "the repair should spend one ingot and fill the nugget stack exactly, slot 0 "
                + inventory.items.get(0));
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1
            && inventory.items.get(0).getCount() == 64, "a second click paid again");
        h.succeed();
    }

    /**
     * #379: a repair quoted with room, whose inventory fills before the take, asks for room again. Neither a click nor a
     * batch take spends the tool or the block, and no change lands at the player's feet.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aQuoteThatLosesItsRoomHoldsTheRepairInsteadOfDroppingChange(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = new ToolmakingMenu(7, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.broadcastChanges();
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(1);
        var block = new ItemStack(Items.COPPER_BLOCK, 2);
        menu.getSlot(ToolmakingMenu.TOOL).set(tool.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(block.copy());
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR, "fixture: an empty inventory should quote the repair, status " + menu.status());

        var inventory = bench.p.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) inventory.items.set(i, new ItemStack(Items.DIRT, 64));
        h.assertTrue(menu.quickMoveStack(bench.p, ToolmakingMenu.RESULT).isEmpty()
            && ItemStack.matches(menu.getSlot(ToolmakingMenu.MATERIAL).getItem(), block)
            && ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(), tool), "a batch take after the inventory filled spent the tool or the block");
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM, "the bench should ask for room again, status " + menu.status());

        // Room again, a fresh quote, then the inventory fills before a plain click.
        inventory.items.set(0, ItemStack.EMPTY);
        inventory.items.set(1, ItemStack.EMPTY);
        bench.p.tickCount = 0;
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR, "with room the bench should quote again, status " + menu.status());
        inventory.items.set(0, new ItemStack(Items.DIRT, 64));
        inventory.items.set(1, new ItemStack(Items.DIRT, 64));
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(menu.getSlot(ToolmakingMenu.MATERIAL).getItem(), block)
            && ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(), tool), "a click after the inventory filled spent the tool or the block");
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM, "the click should leave the bench asking for room, status " + menu.status());
        var dropped = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bench.p.getBoundingBox().inflate(8));
        h.assertTrue(dropped.isEmpty(), "change was dropped: " + dropped);
        h.succeed();
    }

    /** No room for the change: the bench asks for it and touches nothing; once there's room it pays exactly once. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFullInventoryHoldsTheRepairUntilTheChangeFits(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = new ToolmakingMenu(7, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.broadcastChanges();
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(1);
        var block = new ItemStack(Items.COPPER_BLOCK, 2);
        var reference = ToolmakingMenu.planAtTable(tool, new ItemStack(Items.COPPER_BLOCK), bench.p, false, false);
        var change = reference.changeFor(new ItemStack(Items.COPPER_BLOCK));
        h.assertTrue(change.size() == 2, "fixture: one point should give back ingots and nuggets, got " + change);

        var inventory = bench.p.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) inventory.items.set(i, new ItemStack(Items.DIRT, 64));
        menu.getSlot(ToolmakingMenu.TOOL).set(tool.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(block.copy());
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM && menu.detail() == 2 && menu.preview().isEmpty(),
            "a full inventory should ask for room for two stacks, status " + menu.status() + "/" + menu.detail());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(menu.getSlot(ToolmakingMenu.MATERIAL).getItem(), block)
            && ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(), tool), "a held repair changed the tool or the blocks");

        // One free slot is not enough for ingots and nuggets.
        inventory.items.set(0, ItemStack.EMPTY);
        bench.p.tickCount = 0;
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM, "one free slot should still hold the repair, status " + menu.status());
        inventory.items.set(1, ItemStack.EMPTY);
        bench.p.tickCount = 0;
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR && menu.change(false) == reference.change() && menu.changeNuggets(false) == reference.nuggets()
            && ItemStack.matches(menu.preview(), reference.result()), "with room the bench should quote the repair and its change, status " + menu.status());

        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(ItemStack.matches(menu.getCarried(), reference.result()) && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1,
            "taking the repair should spend exactly one of the two blocks");
        var returned = new ArrayList<ItemStack>();
        for (var stack : inventory.items) if (!stack.isEmpty() && !stack.is(Items.DIRT)) returned.add(stack);
        var spent = ToolmakingMenu.planAtTable(tool, new ItemStack(AllItems.COPPER_NUGGET.get(), 64), null, false, false).materialUse();
        h.assertTrue(ninths(returned) + spent == 81, "the bench returned " + returned + " after spending " + spent + " nuggets' worth of 81");
        // The mended tool is gone from the bench, so a second click pays nothing more.
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1, "a second click paid again");
        h.succeed();
    }

    /** A crafting grid hands back what a block or an ingot does not mend. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aCraftingGridGivesBackWhatABlockDoesNotMend(GameTestHelper h) {
        var level = h.getLevel();
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(1);
        var input = CraftingInput.of(2, 1, List.of(tool, new ItemStack(Items.COPPER_BLOCK)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value();
        var mended = recipe.assemble(input, level.registryAccess());
        var left = recipe.getRemainingItems(input);
        int need = OmniTool.repairNeed(tool);
        h.assertTrue(!mended.isDamaged() && ninths(left) + need == 81 && fewest(left)
                && left.get(1).is(Items.COPPER_INGOT) && (left.get(0).isEmpty() || left.get(0).is(AllItems.COPPER_NUGGET.get())),
            "the grid spent " + need + " nuggets' worth of 81 but left " + left);
        var ingots = CraftingInput.of(2, 1, List.of(tool, new ItemStack(Items.COPPER_INGOT)));
        var plain = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, ingots, level).orElseThrow().value();
        var nuggets = plain.getRemainingItems(ingots);
        h.assertTrue(nuggets.get(0).is(AllItems.COPPER_NUGGET.get()) && nuggets.get(1).isEmpty() && ninths(nuggets) + need == 9,
            "an ingot repair should leave its " + (9 - need) + " unspent nuggets in the tool's slot, left " + nuggets);
        h.succeed();
    }

    /** #379: in a real crafting table with a full inventory, the ingot's nuggets land in the emptied tool slot, paid once. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aCraftingTableReturnsAnIngotsNuggetsToTheGridOnce(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var at = bench.at.east();
        h.getLevel().setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.CRAFTING_TABLE.defaultBlockState());
        var p = bench.p;
        for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        var menu = new net.minecraft.world.inventory.CraftingMenu(7, p.getInventory(),
            net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(), at));
        p.containerMenu = menu;
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(1);
        int need = OmniTool.repairNeed(tool);
        menu.getSlot(1).set(tool.copy());
        menu.getSlot(2).set(new ItemStack(Items.COPPER_INGOT, 2));
        var mended = menu.getSlot(0).getItem().copy();
        h.assertTrue(OmniTool.is(mended) && !mended.isDamaged(), "the grid did not offer the repair: " + mended);
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(OmniTool.is(menu.getCarried()) && !menu.getCarried().isDamaged() && menu.getSlot(1).getItem().is(AllItems.COPPER_NUGGET.get())
            && menu.getSlot(1).getItem().getCount() == 9 - need && menu.getSlot(2).getItem().getCount() == 1,
            "the repair should take one ingot and leave " + (9 - need) + " nuggets in the tool's slot: " + menu.getSlot(1).getItem()
                + ", " + menu.getSlot(2).getItem());
        h.assertTrue(p.getInventory().items.stream().allMatch(s -> s.is(Items.DIRT) && s.getCount() == 64)
            && h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(p.blockPosition()).inflate(4)).isEmpty(),
            "the change went to the full inventory or the ground instead of the grid");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(2).getItem().getCount() == 1
            && menu.getSlot(1).getItem().getCount() == 9 - need, "a second click paid again");
        h.succeed();
    }
}
