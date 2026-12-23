package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Nuggets are repair material only (#379, owner decision of December 22). They mend an Omni-Tool, take only what the
 * damage needs, and never count toward an investment: not on a full-durability tool, and not when Invest is chosen.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class NuggetRepairGameTests {
    /** Every metal nugget that sits in a compression family, below its ingot and storage block. */
    private static final List<String> NUGGETS = List.of("minecraft:iron_nugget", "minecraft:gold_nugget", "create:copper_nugget",
            "create:zinc_nugget", "create:brass_nugget", "coppermine:tin_nugget", "coppermine:bronze_nugget",
            "coppermine:rose_gold_nugget", "coppermine:steel_nugget");

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(() -> new IllegalStateException("missing " + id));
    }

    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench) {
        var menu = new ToolmakingMenu(7, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.broadcastChanges();
        return menu;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void noNuggetPaysForAnInvestment(GameTestHelper h) {
        for (var id : NUGGETS) {
            var nugget = new ItemStack(item(id), 9);
            h.assertTrue(Metalwork.payment(nugget) == null, id + " counts as payment for an investment");
            var plan = ToolmakingMenu.plan(OmniToolGameTests.fresh(), nugget, null);
            h.assertTrue(plan.status() != ToolmakingMenu.INVEST && plan.status() != ToolmakingMenu.REFORGE && plan.result().isEmpty(),
                    id + " invested in a full-durability Omni-Tool: status " + plan.status());
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void fieldRepairTakesOnlyTheNuggetsTheDamageNeeds(GameTestHelper h) {
        var tool = OmniToolGameTests.fresh();
        int per = OmniTool.repairPer(tool);
        tool.setDamageValue(per * 2 + 1);
        var nugget = item("create:copper_nugget");
        // Each nugget is one ninth of a copper ingot.
        long need = (9L * tool.getDamageValue() + per - 1) / per;
        var plan = ToolmakingMenu.plan(tool, new ItemStack(nugget, 64), null);
        h.assertTrue(plan.status() == ToolmakingMenu.REPAIR && plan.materialUse() == need && !plan.result().isDamaged(),
                "field repair used " + plan.materialUse() + " nuggets for " + tool.getDamageValue() + " damage, not " + need
                        + ", or left the tool worn: status " + plan.status());
        var shy = ToolmakingMenu.plan(tool, new ItemStack(nugget, (int) need - 1), null);
        h.assertTrue(shy.status() == ToolmakingMenu.REPAIR && shy.materialUse() == need - 1 && shy.result().isDamaged(),
                "one nugget fewer than the damage needs still mended the tool, so the bench overcharges");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theBenchMendsWithNuggetsAndNeverInvestsThem(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = equipment(bench);
        var nugget = item("create:copper_nugget");

        // A full-durability tool: nothing to mend, and Invest must not turn nuggets into an investment.
        menu.getSlot(ToolmakingMenu.TOOL).set(OmniToolGameTests.fresh());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(nugget, 9));
        menu.clickMenuButton(bench.p, ToolmakingMenu.CHOOSE_INVEST);
        h.assertTrue(menu.status() != ToolmakingMenu.INVEST && menu.status() != ToolmakingMenu.REFORGE && menu.preview().isEmpty(),
                "Invest offered an investment paid in nuggets: status " + menu.status());
        // The tool's own nuggets are not an incompatible material: the bench says there is nothing to mend (#379).
        h.assertTrue(menu.status() == ToolmakingMenu.NOTHING_TO_MEND,
                "a full-durability tool with its own nuggets should read nothing to mend, not status " + menu.status());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 9,
                "the bench took nuggets from a full-durability tool");
        menu.clickMenuButton(bench.p, ToolmakingMenu.CHOOSE_REPAIR);

        // A worn tool: the bench mends it and leaves every nugget it did not need.
        var worn = OmniToolGameTests.fresh();
        worn.setDamageValue(OmniTool.repairPer(worn) * 2 + 1);
        menu.getSlot(ToolmakingMenu.TOOL).set(worn.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(nugget, 64));
        h.assertTrue(menu.status() == ToolmakingMenu.REPAIR && menu.detail() > 0 && menu.detail() < 64 && !menu.preview().isDamaged(),
                "the bench did not offer a nugget repair: status " + menu.status() + ", " + menu.detail() + " nuggets");
        int used = menu.detail();
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(!menu.getCarried().isEmpty() && !menu.getCarried().isDamaged()
                        && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 64 - used,
                "the bench charged other than the " + used + " nuggets it quoted");
        h.assertTrue(OmniTool.upgrades(menu.getCarried()).units(Items.COPPER_INGOT) == OmniTool.upgrades(worn).units(Items.COPPER_INGOT),
                "a nugget repair changed the tool's copper investment");

        // One nugget fewer must not finish the job, so the quote was the least that does.
        menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(ToolmakingMenu.TOOL).set(worn.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(nugget, used - 1));
        h.assertTrue(menu.preview().isEmpty() || menu.preview().isDamaged(), used - 1 + " nuggets also mended the tool completely");
        h.succeed();
    }
}
