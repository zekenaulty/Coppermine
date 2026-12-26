package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GalleryProgressGameTests {
    private GalleryProgressGameTests() {}

    private static void enter(GameTestHelper h, ServerPlayer p) {
        p.setOnGround(true);
        var pos = p.blockPosition().south(2);
        h.getLevel().setBlockAndUpdate(pos, TieredStorageContent.barrel(StorageTier.COPPER).defaultBlockState());
        h.assertTrue(FoldGallery.enter(p, FoldGallery.source(p, pos)), "gallery entry failed");
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void walkingAndReconnectingCannotTrainTheAtlasOrArmor(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(EquipmentContent.CHEST.get()));
        var armor = p.getItemBySlot(EquipmentSlot.CHEST).copy();
        ExplorationSkill.atlas(p).putLong("Charted", 15);
        var atlas = ExplorationSkill.atlas(p).copy();
        int xp = p.totalExperience;
        enter(h, p);
        var first = p.chunkPosition();
        p.moveTo(p.getX(), p.getY(), p.getZ() + 18, 0, 0);
        h.assertFalse(first.equals(p.chunkPosition()), "walk did not cross the aisle's chunk boundary");
        ExplorationSkill.arrived(new PlayerEvent.PlayerLoggedInEvent(p));
        h.assertFalse(ExplorationSkill.discover(p, ExplorationSites.Type.VILLAGE, p.blockPosition(), "fixture"),
                "gallery accepted a landmark");
        h.assertTrue(FoldGallery.leave(p), "gallery exit failed");
        h.assertTrue(ExplorationSkill.atlas(p).equals(atlas) && p.totalExperience == xp
                && ItemStack.matches(armor, p.getItemBySlot(EquipmentSlot.CHEST)), "visit paid travel progress");
        ExplorationSkill.travel(p, 123456, 654321);
        h.assertTrue(ExplorationSkill.atlas(p).getLong("Charted") == 16 && p.totalExperience == xp + 2
                && EquipmentProgress.explorationExperience(p.getItemBySlot(EquipmentSlot.CHEST)) == 1,
                "ordinary exploration did not resume");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void endBarrelDoesNotEndTheJourneyOrRewriteItsHome(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var saved = Copperline.child(p.getPersistentData(), Player.PERSISTED_NBT_TAG);
        var home = Copperline.child(saved, "coppermine_end_home");
        home.putString("Dimension", "coppermine:prior_home");
        var before = home.copy();
        EndJourney.changed(new PlayerEvent.PlayerChangedDimensionEvent(p, Level.END, FoldGallery.DIMENSION));
        EndJourney.changed(new PlayerEvent.PlayerChangedDimensionEvent(p, FoldGallery.DIMENSION, Level.END));
        h.assertFalse(Copperline.has(p, "journey/returned"), "an End barrel completed the return journey");
        h.assertTrue(saved.getCompound("coppermine_end_home").equals(before), "the barrel replaced the End return address");
        EndJourney.changed(new PlayerEvent.PlayerChangedDimensionEvent(p, Level.END, Level.OVERWORLD));
        h.assertTrue(Copperline.has(p, "journey/returned"), "ordinary End return was suppressed");
        h.succeed();
    }

    private static void upkeep(ServerPlayer p) {
        // Exercise a due pulse without waiting for a particular world time or changing the world's clock.
        int due = Math.floorMod(-p.level().getGameTime(), 40);
        for (int slot = 9; slot <= 11; slot++) {
            var item = p.getInventory().getItem(slot);
            item.getItem().inventoryTick(item, p.level(), p, due, false);
        }
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void aFirstSiftParcelWaitsForTheReturnTrip(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var inv = p.getInventory();
        var copper = AllItems.COPPER_NUGGET.get();
        for (int slot = 0; slot < inv.items.size(); slot++) inv.setItem(slot, new ItemStack(Items.STONE, 64));
        inv.setItem(9, new ItemStack(FoldstoneContent.GRAIN.get()));
        FoldstoneContent.delivered(p);
        h.assertTrue(FoldstoneContent.discovered(p) && inv.countItem(copper) == 0, "parcel was not deferred");
        inv.setItem(0, ItemStack.EMPTY);
        inv.setItem(10, ItemStack.EMPTY);
        enter(h, p);
        h.assertTrue(!FoldstoneReward.deliver(p) && inv.countItem(copper) == 0, "the gallery delivered copper");
        h.assertTrue(FoldGallery.leave(p), "gallery exit failed");
        h.assertTrue(FoldstoneReward.deliver(p) && !FoldstoneReward.deliver(p) && inv.countItem(copper) == 4
                && inv.countItem(FoldstoneContent.GRAIN.get()) == 1, "parcel lost or repeated after returning");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void aPendingCartridgeWaitsForTheReturnTrip(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var gun = FlintlockGameTests.equip(p);
        var inventory = p.getInventory();
        inventory.setItem(1, FlintlockRound.IRON.stack());
        h.assertTrue(CartridgeConservation.load(p, gun), "fixture could not load a paid round");
        for (int slot = 1; slot < 36; slot++) inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        CartridgeConservation.discharge(p, gun, 1, 1);
        h.assertTrue(CartridgeConservation.waiting(p), "the full pack did not defer delivery");
        inventory.setItem(1, inventory.removeItemNoUpdate(0));
        enter(h, p);
        CartridgeConservation.retry(p);
        h.assertTrue(CartridgeConservation.waiting(p) && p.getMainHandItem().isEmpty(), "cartridge paid in the aisle");
        h.assertTrue(FoldGallery.leave(p), "gallery exit failed");
        CartridgeConservation.retry(p);
        CartridgeConservation.retry(p);
        h.assertTrue(!CartridgeConservation.waiting(p) && FlintlockPistol.count(p, FlintlockRound.IRON) == 1,
                "deferred cartridge was lost or paid twice");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void carriedGearCannotSpendRepairMetalOrMigrateDuringAVisit(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        var data = PistolProgression.data(pistol);
        data.putLong("Practice", PistolProgression.threshold(10));
        PistolProgression.write(pistol, data);
        var plan = PistolProgression.plan(pistol, new ItemStack(FlintlockContent.REPAIR_KIT.get()), false);
        h.assertTrue(plan.status() == ToolmakingMenu.PISTOL_FIT, "pistol repair kit fixture failed");
        var gun = plan.result();
        gun.setDamageValue(PistolProgression.repairPer(gun));
        var inv = p.getInventory();
        inv.setItem(9, gun);
        inv.setItem(10, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        inv.setItem(11, new ItemStack(ExpeditionContent.BAG.get()));
        inv.setItem(12, new ItemStack(PistolProgression.coreItem(gun)));
        var before = inv.items.stream().map(ItemStack::copy).toList();
        enter(h, p);
        h.assertTrue(PlaytestEquipment.deliver(p) == 0, "issued equipment in the aisle");
        upkeep(p);
        h.assertTrue(FoldGallery.leave(p), "gallery exit failed");
        for (int slot = 0; slot < before.size(); slot++)
            h.assertTrue(ItemStack.matches(before.get(slot), inv.getItem(slot)), "gallery changed slot " + slot);
        upkeep(p);
        h.assertTrue(!inv.getItem(9).isDamaged() && inv.getItem(12).isEmpty()
                && OmniTool.id(inv.getItem(10)) != null && inv.getItem(11).is(BeltContent.BELT.get()),
                "normal repairs and migration did not resume");
        h.succeed();
    }
}
