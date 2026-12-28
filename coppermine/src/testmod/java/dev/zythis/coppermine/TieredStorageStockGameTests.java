package dev.zythis.coppermine;

import static dev.zythis.coppermine.StorageTier.COPPER;
import static dev.zythis.coppermine.StorageTier.NETHERITE;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.MapPostProcessing;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Stock transactions and save boundaries for the physical slots of tiered chests and barrels. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TieredStorageStockGameTests {
    private static ItemStack copper(int n) { return new ItemStack(Items.COPPER_INGOT, n); }

    private static ItemStack named(ItemStack item) {
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Foundry"));
        return item;
    }

    private static ItemStack matrix(int grade, int n) {
        return new ItemStack(ProjectTableContent.MATRICES.get(grade).get(), n);
    }

    private static List<ItemStack> empty(StorageTier tier) {
        return new ArrayList<>(Collections.nCopies(tier.slots(), ItemStack.EMPTY));
    }

    private static TieredStorageStock fresh() {
        return TieredStorageStock.from(COPPER, empty(COPPER)).orElseThrow();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixLegacyAddressesAndCopies(GameTestHelper h) {
        var slots = empty(COPPER);
        slots.set(3, named(copper(7)));
        slots.set(40, copper(9));
        slots.set(44, copper(12));
        var stock = TieredStorageStock.from(COPPER, slots).orElseThrow();
        slots.get(3).setCount(1);
        named(slots.get(40));
        named(stock.view(40));
        stock.take(44, 12, true).shrink(10);
        h.assertTrue(stock.size() == 45 && ItemStack.matches(stock.view(3), named(copper(7)))
                && ItemStack.matches(stock.view(40), copper(9)) && stock.count(44) == 12,
                "import, preview or simulated withdrawal changed live slots");
        h.assertTrue(stock.insertAt(0, copper(1), false).getCount() == 1
                && stock.insertAt(3, copper(1), false).getCount() == 1
                && stock.insertAt(44, copper(2), false).isEmpty() && stock.count(44) == 14,
                "addressed insertion redirected, mixed components or opened a spare slot");
        h.assertTrue(stock.insert(copper(64), false).isEmpty() && stock.count(40) == 64 && stock.count(44) == 23
                && stock.count(0) == 0 && stock.total(copper(1)) == 87 && stock.total(named(copper(1))) == 7,
                "deposit did not refill both original matches before a vacancy");
        slots.set(44, copper(65));
        h.assertTrue(TieredStorageStock.from(COPPER, slots).isEmpty()
                && TieredStorageStock.from(COPPER, empty(StorageTier.IRON)).isEmpty()
                && TieredStorageStock.from(StorageTier.WOOD, empty(StorageTier.WOOD)).isEmpty(),
                "accepted oversized, wrong-sized or wooden inventory");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixPaidSockets(GameTestHelper h) {
        var stock = fresh();
        h.assertTrue(stock.stacksPerSlot() == 1 && stock.highestGrade() == -1 && stock.nextGrade() == 0
                && stock.install(copper(1)) == 0 && stock.install(named(matrix(0, 1))) == 0
                && stock.install(matrix(1, 1)) == 0, "base depth or matrix prerequisites");
        for (int grade = 0; grade < 9; grade++) {
            int sockets = grade < 4 ? 4 : 2;
            h.assertTrue(stock.install(matrix(grade, sockets + 1)) == sockets
                    && stock.install(matrix(grade, 1)) == 0 && stock.matrixCount(grade) == sockets
                    && stock.highestGrade() == grade && stock.nextGrade() == grade + 1, "grade " + grade);
        }
        h.assertTrue(stock.stacksPerSlot() == 16_126_385, "fully fitted depth");
        for (int grade = 8; grade >= 0; grade--) {
            for (int left = grade < 4 ? 4 : 2; left > 0; left--) {
                h.assertTrue(stock.blockedSlot() == -1 && ItemStack.matches(stock.eject(), matrix(grade, 1))
                        && stock.matrixCount(grade) == left - 1, "refund grade " + grade + " left " + left);
            }
        }
        h.assertTrue(stock.stacksPerSlot() == 1 && stock.eject().isEmpty(), "extra refund");
        h.succeed();
    }

    /** One matching slot with room for a single ingot. A negative gap leaves no vacancies. */
    private static TieredStorageStock almostFull(GameTestHelper h, int match, int gap) {
        var slots = empty(COPPER);
        for (int i = 0; i < slots.size(); i++) if (i != gap) slots.set(i, new ItemStack(Items.STONE));
        slots.set(match, copper(63));
        var stock = TieredStorageStock.from(COPPER, slots).orElseThrow();
        h.assertTrue(stock.install(matrix(0, 1)) == 1, "first socket");
        for (int i = 0; i < 4; i++) h.assertTrue(stock.insertAt(match, copper(64), false).isEmpty(), "fill");
        h.assertTrue(stock.count(match) == 319 && stock.capacity(copper(1)) == 320, "one space expected");
        return stock;
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixMatchBeforeVacancy(GameTestHelper h) {
        for (int match : new int[] {0, 44}) {
            int gap = 44 - match;
            var stock = almostFull(h, match, gap);
            var offer = stock.plan(copper(2), true);
            h.assertTrue(offer.accepted() == 2 && stock.insert(copper(2), true).isEmpty()
                    && stock.count(match) == 319 && stock.count(gap) == 0, "preview changed stock");
            h.assertTrue(offer.commit(stock, copper(2)).isEmpty() && stock.count(match) == 320
                    && ItemStack.matches(stock.view(gap), copper(1)) && stock.total(copper(1)) == 321
                    && stock.total(new ItemStack(Items.STONE)) == 43, "319 + 2 at slot " + match);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixLastSpaceExactAndPartial(GameTestHelper h) {
        var stock = almostFull(h, 44, -1);
        var exact = stock.plan(copper(2), true);
        h.assertTrue(exact.accepted() == 0 && ItemStack.matches(exact.commit(stock, copper(2)), copper(2))
                && ItemStack.matches(stock.insert(copper(2), true), copper(1)) && stock.count(44) == 319,
                "exact refusal or partial preview spent stock");
        var partial = stock.plan(copper(2), false);
        h.assertTrue(partial.accepted() == 1 && ItemStack.matches(partial.commit(stock, copper(2)), copper(1))
                && ItemStack.matches(stock.insert(copper(1), false), copper(1)) && stock.total(copper(1)) == 320,
                "partial insertion lost a remainder or overfilled the only match");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixOffersRequireLiveStock(GameTestHelper h) {
        var stock = fresh();
        var replacement = fresh();
        var retired = stock.plan(copper(4), true);
        h.assertTrue(ItemStack.matches(retired.commit(replacement, copper(4)), copper(4))
                && replacement.total(copper(1)) == 0 && stock.total(copper(1)) == 0, "replacement inherited offer");
        var wrong = stock.plan(copper(4), true);
        h.assertTrue(ItemStack.matches(wrong.commit(stock, named(copper(4))), named(copper(4)))
                && ItemStack.matches(wrong.commit(stock, copper(4)), copper(4))
                && stock.total(named(copper(1))) == 0, "component mismatch or retry after refusal");
        var resized = stock.plan(copper(4), true);
        h.assertTrue(ItemStack.matches(resized.commit(stock, copper(3)), copper(3)), "short payment");
        var beforeFitting = stock.plan(copper(4), true);
        h.assertTrue(stock.install(matrix(0, 1)) == 1
                && ItemStack.matches(beforeFitting.commit(stock, copper(4)), copper(4))
                && stock.total(copper(1)) == 0, "fitting change did not invalidate offer");
        var first = stock.plan(copper(4), true);
        var second = stock.plan(copper(4), true);
        var payment = copper(4);
        h.assertTrue(first.commit(stock, payment).isEmpty() && ItemStack.matches(payment, copper(4))
                && ItemStack.matches(first.commit(stock, copper(4)), copper(4))
                && ItemStack.matches(second.commit(stock, copper(4)), copper(4)) && stock.total(copper(1)) == 4,
                "replay or competing offer committed twice");
        named(payment);
        h.assertTrue(stock.plan(copper(4), true).commit(stock, copper(4)).isEmpty()
                && stock.total(copper(1)) == 8, "borrowed payment or stale refusal poisoned fresh offer");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixWithdrawOrdinaryStacks(GameTestHelper h) {
        var stock = fresh();
        var sword = new ItemStack(Items.IRON_SWORD);
        var invalid = sword.copy();
        invalid.set(DataComponents.MAX_STACK_SIZE, 2);
        h.assertTrue(stock.plan(invalid, true).accepted() == 0
                && ItemStack.matches(stock.insertAt(0, invalid, false), invalid) && stock.count(0) == 0,
                "damageable item with conflicting stack size entered storage");
        var pendingMap = new ItemStack(Items.FILLED_MAP);
        pendingMap.set(DataComponents.MAP_POST_PROCESSING, MapPostProcessing.LOCK);
        h.assertTrue(ItemStack.matches(stock.insert(pendingMap, false), pendingMap) && stock.count(0) == 0,
                "accepted a map operation that would disappear on save");
        h.assertTrue(stock.install(matrix(0, 1)) == 1 && stock.capacity(sword) == 5
                && stock.capacity(new ItemStack(Items.ENDER_PEARL)) == 80, "item-specific depth");
        for (int i = 0; i < 6; i++) h.assertTrue(stock.insert(sword.copy(), false).isEmpty(), "sword " + i);
        h.assertTrue(stock.count(0) == 5 && stock.count(1) == 1 && ItemStack.matches(stock.view(0), sword)
                && ItemStack.matches(stock.take(0, 64, true), sword) && stock.total(sword) == 6
                && ItemStack.matches(stock.take(0, 64, false), sword) && stock.total(sword) == 5,
                "identical tools must leave one at a time");
        var deep = almostFull(h, 0, 1);
        h.assertTrue(ItemStack.matches(deep.view(0), copper(64))
                && ItemStack.matches(deep.take(0, Integer.MAX_VALUE, false), copper(64))
                && deep.count(0) == 255, "deep count escaped through an ordinary stack");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixEjectChecksEachSlot(GameTestHelper h) {
        var stock = fresh();
        h.assertTrue(stock.install(matrix(0, 1)) == 1 && stock.insertAt(44, copper(64), false).isEmpty()
                && stock.insertAt(44, copper(1), false).isEmpty(), "seed last slot");
        h.assertTrue(stock.blockedSlot() == 44 && stock.eject().isEmpty() && stock.matrixCount(0) == 1
                && stock.count(44) == 65 && stock.count(43) == 0, "ejection redistributed or discarded stock");
        h.assertTrue(ItemStack.matches(stock.take(44, 1, false), copper(1)) && stock.blockedSlot() == -1
                && ItemStack.matches(stock.eject(), matrix(0, 1)) && stock.eject().isEmpty()
                && stock.count(44) == 64 && stock.stacksPerSlot() == 1, "refund at exact fit");
        h.succeed();
    }

    private static ListTag cells(CompoundTag tag) { return tag.getList("Cells", Tag.TAG_COMPOUND); }

    private static void reject(GameTestHelper h, CompoundTag good, String reason, Consumer<CompoundTag> edit) {
        var bad = good.copy();
        edit.accept(bad);
        h.assertTrue(TieredStorageStock.load(COPPER, bad, h.getLevel().registryAccess()).isEmpty(),
                "loaded all or part of invalid stock: " + reason);
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixRejectMalformedSaves(GameTestHelper h) {
        var registry = h.getLevel().registryAccess();
        var stock = fresh();
        h.assertTrue(stock.install(matrix(0, 1)) == 1 && stock.insertAt(2, copper(3), false).isEmpty()
                && stock.insertAt(44, named(copper(4)), false).isEmpty(), "two distinct cells");
        var good = stock.save(registry);
        var loaded = TieredStorageStock.load(COPPER, good, registry).orElseThrow();
        h.assertTrue(loaded.count(2) == 3 && ItemStack.matches(loaded.view(44), named(copper(4)))
                && loaded.matrixCount(0) == 1 && TieredStorageStock.load(StorageTier.IRON, good, registry).isEmpty(),
                "valid stock changed or loaded into a different tier");
        reject(h, good, "version", t -> t.putInt("Version", 2));
        reject(h, good, "size", t -> t.putInt("Size", 44));
        reject(h, good, "grade count", t -> t.putIntArray("Matrices", new int[] {1}));
        reject(h, good, "skipped grade", t -> t.putIntArray("Matrices", new int[] {1, 1, 0, 0, 0, 0, 0, 0, 0}));
        reject(h, good, "no fittings", t -> t.putIntArray("Matrices", new int[9]));
        reject(h, good, "duplicate", t -> cells(t).add(cells(t).getCompound(0).copy()));
        reject(h, good, "outside", t -> cells(t).getCompound(1).putInt("Slot", 45));
        reject(h, good, "slot width", t -> cells(t).getCompound(1).putByte("Slot", (byte) 44));
        reject(h, good, "count width", t -> cells(t).getCompound(1).putInt("Count", 4));
        reject(h, good, "overflow", t -> cells(t).getCompound(1).putLong("Count", (1L << 32) + 4));
        reject(h, good, "capacity", t -> cells(t).getCompound(1).putLong("Count", 321));
        reject(h, good, "missing item", t -> cells(t).getCompound(1).remove("Item"));
        reject(h, good, "item quantity", t -> cells(t).getCompound(1).put("Item", copper(2).save(registry)));
        reject(h, good, "zero item count", t -> cells(t).getCompound(1).getCompound("Item").putInt("count", 0));
        reject(h, good, "malformed item count",
                t -> cells(t).getCompound(1).getCompound("Item").putString("count", "1"));
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixUpgradeChain(GameTestHelper h) {
        var stock = almostFull(h, 44, 0);
        h.assertTrue(stock.upgrade(StorageTier.GOLD).isEmpty() && stock.upgrade(COPPER).isEmpty()
                && stock.upgrade(StorageTier.WOOD).isEmpty(), "accepted skipped, repeated or lower tier");
        for (var tier = StorageTier.IRON; tier != null; tier = tier.next()) {
            var prior = stock;
            stock = prior.upgrade(tier).orElseThrow();
            h.assertTrue(stock.size() == tier.slots() && stock.matrixCount(0) == 1 && stock.count(44) == 319
                    && stock.total(new ItemStack(Items.STONE)) == 43 && stock.count(0) == 0
                    && stock.count(stock.size() - 1) == 0, "stock moved during " + tier);
            h.assertTrue(ItemStack.matches(prior.take(44, 1, false), copper(1)) && prior.count(44) == 318
                    && stock.count(44) == 319, "upgrade consumed or shared its source at " + tier);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix")
    public static void tieredMatrixMaximumLongTotal(GameTestHelper h) {
        var registry = h.getLevel().registryAccess();
        var stock = TieredStorageStock.from(NETHERITE, empty(NETHERITE)).orElseThrow();
        for (int grade = 0; grade < 9; grade++) stock.install(matrix(grade, StorageMatrixItem.sockets(grade)));
        h.assertTrue(stock.insert(copper(1), false).isEmpty(), "seed item prototype");
        var tag = stock.save(registry);
        long perSlot = 64L * 16_126_385;
        var all = new ListTag();
        for (int slot = 0; slot < 126; slot++) {
            var cell = cells(tag).getCompound(0).copy();
            cell.putInt("Slot", slot);
            cell.putLong("Count", perSlot);
            all.add(cell);
        }
        tag.put("Cells", all);
        var full = TieredStorageStock.load(NETHERITE, tag, registry).orElseThrow();
        h.assertTrue(full.total(copper(1)) == 126 * perSlot && full.count(125) == perSlot
                && ItemStack.matches(full.insert(copper(1), false), copper(1))
                && ItemStack.matches(full.take(125, 64, false), copper(64)), "full Netherite capacity");
        var restored = TieredStorageStock.load(NETHERITE, full.save(registry), registry).orElseThrow();
        h.assertTrue(restored.total(copper(1)) == 126 * perSlot - 64 && restored.count(125) == perSlot - 64
                && ItemStack.matches(restored.view(125), copper(64)), "long total or final slot truncated");
        h.succeed();
    }
}
