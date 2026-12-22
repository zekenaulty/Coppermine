package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Paying for gear with compressed blocks, and the exact change that comes back (#379). */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompressedPaymentGameTests {
    private static Item item(String name) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:" + name));
    }

    private static ItemStack block(Item base, int tier) {
        return new ItemStack(ResourceCompression.tierItem(base, tier));
    }

    /** Armor and pistols take a random identity when first written; give one up front so two quotes can be compared. */
    private static ItemStack identified(ItemStack gear) {
        if (EquipmentProgress.is(gear)) EquipmentProgress.identity(gear);
        if (PistolProgression.is(gear)) PistolProgression.identify(gear);
        return gear;
    }

    /** What {@code stacks} are worth in loose units, by the payment rules themselves. */
    private static long worth(Iterable<ItemStack> stacks) {
        long sum = 0;
        for (var stack : stacks) sum = Math.addExact(sum, Math.multiplyExact(Metalwork.payment(stack).value(), (long) stack.getCount()));
        return sum;
    }

    @GameTest(template = "test_room")
    public static void compressedBlocksPayExactlyWhatTheyHold(GameTestHelper h) {
        var iron2 = Metalwork.payment(block(Items.IRON_BLOCK, 2));
        h.assertTrue(iron2 != null && iron2.item() == Items.IRON_INGOT && iron2.value() == 729, "tier 2 iron pays " + iron2);
        var iron9 = Metalwork.payment(block(Items.IRON_BLOCK, 9));
        h.assertTrue(iron9 != null && iron9.value() == 3_486_784_401L, "tier 9 iron pays " + iron9);
        var amethyst = Metalwork.payment(block(Items.AMETHYST_BLOCK, 1));
        h.assertTrue(amethyst != null && amethyst.item() == Items.AMETHYST_SHARD && amethyst.value() == 36, "compressed amethyst pays " + amethyst);
        var shards = Metalwork.payment(block(Items.AMETHYST_SHARD, 1));
        h.assertTrue(shards != null && shards.value() == 9, "compressed amethyst shards pay " + shards);
        var named = block(Items.IRON_BLOCK, 1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
        for (var refused : new ItemStack[] {block(Items.RAW_IRON_BLOCK, 1), block(Items.COBBLESTONE, 3), block(Items.COAL_BLOCK, 1),
                block(Items.WAXED_COPPER_BLOCK, 1), named})
            h.assertTrue(Metalwork.payment(refused) == null, refused + " pays for gear");

        int eligible = 0;
        for (var item : BuiltInRegistries.ITEM) {
            var stack = item.getDefaultInstance();
            int tier = ResourceCompression.tier(stack);
            if (tier == 0) continue;
            var unit = Metalwork.payment(new ItemStack(ResourceCompression.base(stack)));
            var paid = Metalwork.payment(stack);
            h.assertTrue(unit == null ? paid == null
                    : paid != null && paid.item() == unit.item() && paid.value() == unit.value() * ResourceCompression.power(tier),
                stack + " pays " + paid + " though its base pays " + unit);
            if (paid != null) eligible++;
        }
        h.assertTrue(eligible >= 9 * 12, "expected at least twelve metal and gem families to pay, found " + eligible + " blocks");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void changeComesBackInTheFewestItemsAndAddsUp(GameTestHelper h) {
        // The issue's example: five ingots from a tier 2 block leaves 724.
        var change = Metalwork.change(block(Items.IRON_BLOCK, 2), 724);
        h.assertTrue(change.size() == 3 && change.get(0).is(ResourceCompression.tierItem(Items.IRON_BLOCK, 1)) && change.get(0).getCount() == 8
                && change.get(1).is(Items.IRON_BLOCK) && change.get(1).getCount() == 8 && change.get(2).is(Items.IRON_INGOT)
                && change.get(2).getCount() == 4, "724 iron ingots came back as " + change);
        // An ordinary block still gives back loose ingots.
        var loose = Metalwork.change(new ItemStack(Items.IRON_BLOCK), 5);
        h.assertTrue(loose.size() == 1 && loose.getFirst().is(Items.IRON_INGOT) && loose.getFirst().getCount() == 5, "ordinary change " + loose);

        for (var item : BuiltInRegistries.ITEM) {
            var stack = item.getDefaultInstance();
            int tier = ResourceCompression.tier(stack);
            if (tier == 0 || Metalwork.payment(stack) == null) continue;
            long value = Metalwork.payment(stack).value();
            for (long units : new long[] {1, 8, 9, 80, value / 2, value - 1}) {
                if (units <= 0) continue;
                var back = Metalwork.change(stack, units);
                h.assertTrue(worth(back) == units, stack + ": " + units + " in change is worth " + worth(back) + " as " + back);
                for (var piece : back)
                    h.assertTrue(piece.getCount() <= piece.getMaxStackSize() && piece.isComponentsPatchEmpty(), "bad change stack " + piece);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aCompressedBlockBuysWhatLooseIngotsWouldAndKeepsTheRest(GameTestHelper h) {
        record Case(ItemStack gear, Item base, int tier, Item ingot) {}
        var cases = new Case[] {
            new Case(OmniToolGameTests.fresh(), Items.IRON_BLOCK, 2, Items.IRON_INGOT),
            new Case(OmniToolGameTests.fresh(), Items.IRON_BLOCK, 9, Items.IRON_INGOT),
            new Case(identified(new ItemStack(EquipmentContent.CHEST.get())), item("bronze_block"), 1, item("bronze_ingot")),
            new Case(identified(new ItemStack(FlintlockContent.PISTOL.get())), Items.COPPER_BLOCK, 3, Items.COPPER_INGOT)};
        for (var c : cases) {
            var compressed = block(c.base, c.tier);
            long value = Metalwork.payment(compressed).value();
            var ingots = new ItemStack(c.ingot, (int) Math.min(value, ToolmakingMenu.QUOTE_UNITS));
            for (boolean bulk : new boolean[] {false, true}) {
                var byIngot = ToolmakingMenu.quote(c.gear, ingots, null, true, true, bulk);
                var byBlock = ToolmakingMenu.quote(c.gear, compressed, null, true, true, bulk);
                h.assertTrue(!byIngot.result().isEmpty() && byIngot.materialUse() > 0,
                    "fixture: " + c.ingot + " should buy an upgrade for " + c.gear + ", got status " + byIngot.status());
                h.assertTrue(ItemStack.matches(byBlock.result(), byIngot.result()) && byBlock.status() == byIngot.status(),
                    "tier " + c.tier + " " + c.base + (bulk ? " in bulk" : "") + " bought something else than loose ingots");
                h.assertTrue(byBlock.materialUse() == 1 && byBlock.change() == value - byIngot.materialUse(),
                    "tier " + c.tier + " " + c.base + (bulk ? " in bulk" : "") + " used " + byBlock.materialUse()
                        + " and returned " + byBlock.change() + " of " + value + " after spending " + byIngot.materialUse());
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theBenchPaysWithACompressedBlockAndHandsBackExactChange(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = new ToolmakingMenu(7, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.broadcastChanges();
        var pistol = identified(new ItemStack(FlintlockContent.PISTOL.get()));
        var compressed = block(Items.COPPER_BLOCK, 1);
        var reference = ToolmakingMenu.planAtTable(pistol, new ItemStack(Items.COPPER_INGOT, 81), bench.p, false, false);
        h.assertTrue(!reference.result().isEmpty(), "fixture: copper should buy a pistol investment, got " + reference.status());

        // A full inventory has no room for the change: the bench asks for room and changes nothing.
        var inventory = bench.p.getInventory();
        for (int i = 0; i < inventory.items.size(); i++) inventory.items.set(i, new ItemStack(Items.DIRT, 64));
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(compressed.copy());
        h.assertTrue(menu.status() == ToolmakingMenu.CHANGE_NEEDS_ROOM && menu.preview().isEmpty(),
            "a full inventory still offered a payment with change, status " + menu.status());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(menu.getSlot(ToolmakingMenu.MATERIAL).getItem(), compressed)
                && ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(), pistol), "a refused payment changed the gear or the block");

        // Making room brings the quote back without touching the bench.
        inventory.items.set(0, ItemStack.EMPTY);
        inventory.items.set(1, ItemStack.EMPTY);
        bench.p.tickCount = 0;
        menu.broadcastChanges();
        long change = 81 - reference.materialUse();
        h.assertTrue(menu.status() == reference.status() && menu.change(false) == change && ItemStack.matches(menu.preview(), reference.result()),
            "after making room the bench quoted status " + menu.status() + " with change " + menu.change(false) + ", not " + change);

        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(ItemStack.matches(menu.getCarried(), reference.result()) && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),
            "taking the result did not spend the one compressed block");
        var returned = new java.util.ArrayList<ItemStack>();
        for (var stack : inventory.items) if (!stack.isEmpty() && !stack.is(Items.DIRT)) returned.add(stack);
        h.assertTrue(worth(returned) == change && returned.stream().noneMatch(s -> s.is(Items.COPPER_INGOT) && s.getCount() >= 9),
            "the bench returned " + returned + " for " + change + " copper of change");
        h.succeed();
    }
}
