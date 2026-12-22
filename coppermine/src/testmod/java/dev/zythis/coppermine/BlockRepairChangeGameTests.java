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
 * #379 owner decision: a storage block that mends an Omni-Tool spends exactly the nuggets' worth the repair needs and gives
 * every other nugget's worth back, at the bench and in a crafting grid. Change that can't fit holds the repair.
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
        // Loose ingots and nuggets keep their own price: nuggets mend and never come back as change.
        var byIngots = ToolmakingMenu.planAtTable(iron, new ItemStack(Items.IRON_INGOT, 64), null, false, false);
        h.assertTrue(byIngots.status() == ToolmakingMenu.REPAIR && !byIngots.givesChange(), "an ingot repair should keep its old price");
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

    /** A crafting grid hands back what a block does not mend; ingots alone keep the old rule. */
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
        h.assertTrue(plain.getRemainingItems(ingots).stream().allMatch(ItemStack::isEmpty), "an ingot repair should leave nothing behind");
        h.succeed();
    }
}
