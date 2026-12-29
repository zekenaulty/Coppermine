package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopFittingGameTests {
    private static ServerPlayer builder(GameTestHelper h, boolean full) {
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(3, 2, 3)));
        if (full) for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        return p;
    }

    @GameTest(template = "test_room", batch = "workshop_tiers")
    public static void aNamedPartAndAnOffhandSpareCannotCoverTheSecondComparator(GameTestHelper h) {
        var p = builder(h, false);
        var inv = p.getInventory();
        inv.setItem(9, new ItemStack(AllBlocks.BRASS_FUNNEL.get(), 2));
        inv.setItem(10, new ItemStack(AllItems.BRASS_SHEET.get(), 2));
        inv.setItem(11, new ItemStack(Items.COMPARATOR));
        inv.setItem(12, ProjectTableGameTests.marked(Items.COMPARATOR, "Keep this", 1));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COMPARATOR));
        var before = new ProjectPlayerIngredients(p);
        h.assertFalse(WorkshopFitting.pay(p), "used a named part or reached into the offhand");
        h.assertTrue(before.matches() && p.getOffhandItem().is(Items.COMPARATOR), "missing part changed stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "workshop_tiers")
    public static void aFullPackCanReuseSlotsFreedBySplitPayment(GameTestHelper h) {
        var p = builder(h, true);
        var inv = p.getInventory();
        var book = p.getMainHandItem();
        var tool = new ItemStack(Items.IRON_PICKAXE);
        var helmet = new ItemStack(Items.IRON_HELMET);
        inv.setItem(1, tool);
        p.setItemSlot(EquipmentSlot.HEAD, helmet);
        for (int i : new int[]{2, 14}) inv.setItem(i, new ItemStack(AllBlocks.BRASS_FUNNEL.get()));
        for (int i : new int[]{3, 35}) inv.setItem(i, new ItemStack(AllItems.BRASS_SHEET.get()));
        inv.setItem(12, new ItemStack(Items.COMPARATOR));
        inv.setItem(13, new ItemStack(Items.COMPARATOR));
        h.assertTrue(WorkshopFitting.pay(p), "split payment did not open room for the pair");
        h.assertTrue(inv.countItem(PrecisionContent.FUNNEL_ITEM.get()) == 2
                && inv.countItem(AllBlocks.BRASS_FUNNEL.get().asItem()) == 0 && inv.countItem(AllItems.BRASS_SHEET.get()) == 0
                && inv.countItem(Items.COMPARATOR) == 0,
            "wrong plain parts or output count");
        h.assertTrue(p.getMainHandItem() == book && inv.getItem(1) == tool && p.getItemBySlot(EquipmentSlot.HEAD) == helmet,
            "fitting replaced the book, tool or armor");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "workshop_tiers")
    public static void roomForOnlyOneFunnelRefusesTheWholeExchange(GameTestHelper h) {
        var p = builder(h, true);
        var inv = p.getInventory();
        inv.setItem(9, new ItemStack(AllBlocks.BRASS_FUNNEL.get(), 3));
        inv.setItem(10, new ItemStack(AllItems.BRASS_SHEET.get(), 3));
        inv.setItem(11, new ItemStack(Items.COMPARATOR, 3));
        inv.setItem(13, new ItemStack(PrecisionContent.FUNNEL_ITEM.get(), 63));
        var before = new ProjectPlayerIngredients(p);
        h.assertFalse(WorkshopFitting.pay(p), "paid with room for only half the result");
        h.assertTrue(before.matches() && p.getOffhandItem().isEmpty(), "failed fitting changed inventory");
        inv.getItem(13).shrink(1);
        h.assertTrue(WorkshopFitting.pay(p) && inv.getItem(13).getCount() == 64, "could not retry into a partial stack");
        for (int i = 9; i <= 11; i++) h.assertTrue(inv.getItem(i).getCount() == 1, "overpaid from slot " + i);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "workshop_tiers")
    public static void fittingUsesWornCountedStockWithoutChangingBeltControls(GameTestHelper h) {
        var p = builder(h, true);
        p.getInventory().setItem(9, new ItemStack(AllBlocks.BRASS_FUNNEL.get(), 3));
        var belt = new ItemStack(BeltContent.BELT.get());
        var id = BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 2);
        data.putInt("Depth", 8);
        data.putInt("FilterMode", 1);
        data.putBoolean("Pickup", false);
        Copperline.child(data, "Filter").putString("0", "minecraft:stone");
        var stock = BeltContent.storage(data, p.registryAccess());
        for (int i = 0; i < 2; i++) stock.deposit(27, new ItemStack(AllItems.BRASS_SHEET.get(), 64), false);
        stock.deposit(28, new ItemStack(AllItems.ELECTRON_TUBE.get()), false);
        stock.deposit(29, new ItemStack(Items.STONE, 16), false);
        stock.deposit(30, new ItemStack(Items.COMPARATOR), false);
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        p.setItemSlot(EquipmentSlot.CHEST, belt);
        var before = new ProjectPlayerIngredients(p);
        h.assertTrue(!WorkshopFitting.pay(p) && before.matches(), "missing second comparator deducted counted stock");
        stock.deposit(30, new ItemStack(Items.COMPARATOR), false);
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        h.assertTrue(WorkshopFitting.pay(p), "could not use the worn belt for parts and output");
        var saved = BeltContent.read(belt);
        var after = BeltContent.storage(saved, p.registryAccess());
        h.assertTrue(BeltContent.worn(p) == belt && id.equals(saved.getUUID("BeltId"))
                && saved.getInt("FilterMode") == 1 && !saved.getBoolean("Pickup")
                && saved.getCompound("Filter").equals(data.getCompound("Filter"))
                && saved.getInt("Pages") == 2 && saved.getInt("Depth") == 8, "belt settings changed");
        h.assertTrue(p.getInventory().getItem(9).getCount() == 1 && after.typeCount(AllItems.BRASS_SHEET.get()) == 126
                && after.typeCount(AllItems.ELECTRON_TUBE.get()) == 1 && after.typeCount(Items.COMPARATOR) == 0
                && after.typeCount(Items.STONE) == 16 && after.typeCount(PrecisionContent.FUNNEL_ITEM.get()) == 2,
            "incorrect fitting balance across the belt and inventory");
        h.succeed();
    }
}
