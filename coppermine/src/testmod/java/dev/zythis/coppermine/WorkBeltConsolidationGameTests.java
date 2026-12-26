package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

/** Retired bundles must become the one Work Belt without discarding their history or supplies. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkBeltConsolidationGameTests {
    private static ServerPlayer actor(GameTestHelper helper) {
        return CopperlineGameTests.actor(helper.getLevel(), new GameProfile(UUID.randomUUID(), "BeltMigration"));
    }

    @GameTest(template = "test_room")
    public static void carriedBagKeepsSixtyFourNamedVariantsAndAllOtherComponents(GameTestHelper helper) {
        var player = actor(helper);
        var bag = new ItemStack(ExpeditionContent.BAG.get());
        bag.set(DataComponents.CUSTOM_NAME, Component.literal("First Expedition"));
        bag.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Carried across the copper hills"))));
        bag.set(DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(17));
        var metadata = new CompoundTag();
        metadata.putString("OwnerNote", "Do not lose the seed catalogue");
        metadata.putString("Stock", "A legacy note whose key overlaps belt storage");
        bag.set(DataComponents.CUSTOM_DATA, CustomData.of(metadata));
        var bundle = new BundleContents.Mutable(BundleContents.EMPTY);
        var samples = new ArrayList<ItemStack>();
        for (int index = 0; index < 64; index++) {
            var sample = new ItemStack(Items.WHEAT_SEEDS);
            sample.set(DataComponents.CUSTOM_NAME, Component.literal("Seed catalogue " + index));
            samples.add(sample.copy());
            helper.assertTrue(bundle.tryInsert(sample) == 1, "fixture bundle rejected a legal named seed");
        }
        bag.set(DataComponents.BUNDLE_CONTENTS, bundle.toImmutable());
        var original = bag.copy();
        player.getInventory().setItem(12, bag);
        bag.getItem().inventoryTick(bag, player.level(), player, 12, false);
        var belt = player.getInventory().getItem(12);
        helper.assertTrue(belt.is(BeltContent.BELT.get()) && !belt.has(DataComponents.BUNDLE_CONTENTS)
            && ItemStack.matches(bag, original), "migration replaced neither atomically nor without altering the source");
        var data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, player.registryAccess());
        helper.assertTrue(BeltContent.pages(data) == 3 && stock.size() == 81
            && stock.typeCount(Items.WHEAT_SEEDS) == 64, "sixty-four variants did not receive sufficient drawer space");
        for (var sample : samples) helper.assertTrue(stock.exactCount(sample) == 1, "a named seed variant was lost or merged");
        helper.assertTrue(data.getString("OwnerNote").equals(metadata.getString("OwnerNote")), "custom metadata was lost");
        helper.assertTrue(data.getCompound("LegacyFieldBagData").equals(metadata), "overlapping legacy metadata was not preserved");
        var expected = original.transmuteCopy(BeltContent.BELT.get(), 1);
        expected.remove(DataComponents.BUNDLE_CONTENTS);
        expected.set(DataComponents.CUSTOM_DATA, belt.get(DataComponents.CUSTOM_DATA));
        helper.assertTrue(ItemStack.matches(expected, belt), "an unrelated bag component changed");
        var id = BeltContent.identify(belt);
        var roundTrip = ItemStack.parse(player.registryAccess(), belt.save(player.registryAccess())).orElseThrow();
        helper.assertTrue(ItemStack.matches(belt, roundTrip) && id.equals(BeltContent.identify(roundTrip)),
            "converted belt identity or stored supplies failed a save/load round trip");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void rejectedContentsStayIntactAndOffhandConversionUsesTheCorrectSlot(GameTestHelper helper) {
        var player = actor(helper);
        var bag = new ItemStack(ExpeditionContent.BAG.get());
        var unusual = new ItemStack(Items.STONE);
        var entityData = new CompoundTag();
        entityData.putString("id", "minecraft:chest");
        entityData.putString("Owner", "Saved payload");
        unusual.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(entityData));
        var bundle = new BundleContents.Mutable(BundleContents.EMPTY);
        helper.assertTrue(bundle.tryInsert(unusual.copy()) == 1, "fixture bundle rejected the unusual item");
        bag.set(DataComponents.BUNDLE_CONTENTS, bundle.toImmutable());
        var original = bag.copy();
        var held = new ItemStack(Items.DIAMOND, 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setItemInHand(InteractionHand.OFF_HAND, bag);
        bag.getItem().inventoryTick(bag, player.level(), player, 0, false);
        helper.assertTrue(player.getOffhandItem() == bag && ItemStack.matches(bag, original)
            && player.getMainHandItem() == held && LegacyFieldBag.upgrade(bag, player.registryAccess()).isEmpty(),
            "a rejected payload was changed, discarded or replaced before a complete transfer");
        bag.set(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        bag.getItem().inventoryTick(bag, player.level(), player, 0, false);
        var converted = player.getOffhandItem();
        helper.assertTrue(converted.is(BeltContent.BELT.get()) && BeltContent.pages(BeltContent.read(converted)) == 1
            && player.getMainHandItem() == held, "offhand migration overwrote the unrelated selected hotbar slot");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void legacyMetadataCannotActivateBeltFittingsWorkshopsOrSharedIdentity(GameTestHelper helper) {
        var player = actor(helper);
        var bag = new ItemStack(ExpeditionContent.BAG.get());
        var oldId = UUID.randomUUID();
        var legacy = new CompoundTag();
        legacy.putString("OwnerNote", "An unrelated saved bundle record");
        legacy.putInt("BeltFormat", 99);
        legacy.putUUID("BeltId", oldId);
        legacy.putInt("Pages", 40);
        legacy.putString("Stock", "A different format of stock record");
        legacy.putInt("Depth", 1024);
        legacy.putInt("Magnet", 3);
        legacy.putBoolean("Pickup", true);
        legacy.putUUID("Tool", UUID.randomUUID());
        legacy.putInt("FilterMode", 1);
        var filter = new CompoundTag();
        filter.putString("0", "minecraft:diamond");
        legacy.put("Filter", filter);
        legacy.putBoolean("BeltSocket", true);
        legacy.put("BeltTable", new CompoundTag());
        legacy.put("BeltRefinery", new CompoundTag());
        legacy.putBoolean("BeltRunning", true);
        legacy.putString("LegacyFieldBagData", "An older unrelated archive");
        bag.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy));
        bag.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.WHEAT_SEEDS, 5))));
        var original = bag.copy();
        var second = bag.copy();
        player.getInventory().setItem(12, bag);
        player.getInventory().setItem(13, second);
        bag.getItem().inventoryTick(bag, player.level(), player, 12, false);
        second.getItem().inventoryTick(second, player.level(), player, 13, false);
        var firstBelt = player.getInventory().getItem(12);
        var secondBelt = player.getInventory().getItem(13);
        helper.assertTrue(firstBelt.is(BeltContent.BELT.get()) && secondBelt.is(BeltContent.BELT.get())
            && !BeltContent.identify(firstBelt).equals(oldId) && !BeltContent.identify(secondBelt).equals(oldId)
            && !BeltContent.identify(firstBelt).equals(BeltContent.identify(secondBelt)),
            "legacy metadata became a live or shared belt identity");
        var data = BeltContent.read(firstBelt);
        helper.assertTrue(data.getCompound("LegacyFieldBagData").equals(legacy)
            && data.getString("OwnerNote").equals(legacy.getString("OwnerNote"))
            && ItemStack.matches(bag, original), "metadata collision cleanup damaged the original or its complete archive");
        helper.assertTrue(data.getInt("BeltFormat") == 1 && BeltContent.pages(data) == 1
            && BeltContent.storage(data, player.registryAccess()).typeCount(Items.WHEAT_SEEDS) == 5,
            "legacy fields replaced the destination format or migrated supplies");
        for (var key : List.of("Depth", "Magnet", "Pickup", "Tool", "FilterMode", "Filter", "BeltTable", "BeltRefinery", "BeltRunning", "BeltSocket"))
            helper.assertTrue(!data.contains(key), "foreign metadata activated the belt field " + key);
        helper.assertTrue(!BeltWorkshop.hasTable(data) && BeltContent.fittedMagnetTier(firstBelt) == 0,
            "a converted bag acquired an unpaid workshop or magnet");
        var restored = ItemStack.parse(player.registryAccess(), firstBelt.save(player.registryAccess())).orElseThrow();
        helper.assertTrue(ItemStack.matches(firstBelt, restored), "isolated metadata failed a native save/load round trip");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void oversizedSavedBundleStacksRefuseMigrationWithoutBreakingInventoryOrMerchantStock(GameTestHelper helper) {
        var player = actor(helper);
        var bag = new ItemStack(ExpeditionContent.BAG.get());
        bag.set(DataComponents.BUNDLE_CONTENTS, new BundleContents(List.of(new ItemStack(Items.ENDER_PEARL, 17))));
        bag = ItemStack.parse(player.registryAccess(), bag.save(player.registryAccess())).orElseThrow();
        var original = bag.copy();
        player.getInventory().setItem(12, bag);
        bag.getItem().inventoryTick(bag, player.level(), player, 12, false);
        helper.assertTrue(player.getInventory().getItem(12) == bag && ItemStack.matches(bag, original)
            && LegacyFieldBag.upgrade(bag, player.registryAccess()).isEmpty(),
            "an over-limit saved stack was changed or partially converted");
        var resident = EntityType.VILLAGER.create(helper.getLevel());
        resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.CARTOGRAPHER));
        var offers = resident.getOffers();
        offers.clear();
        var legacyOffer = new MerchantOffer(new ItemCost(Items.EMERALD, 4), bag.copy(), 7, 9, .12f);
        offers.add(legacyOffer);
        VillageCommissions.stock(resident);
        helper.assertTrue(resident.getOffers().contains(legacyOffer) && ItemStack.matches(legacyOffer.getResult(), original),
            "a rejected merchant payload or its original offer was discarded");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void legacyMerchantParcelKeepsPricesDemandUsesAndRewardFlags(GameTestHelper helper) {
        var resident = EntityType.VILLAGER.create(helper.getLevel());
        resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.CARTOGRAPHER));
        var bag = new ItemStack(ExpeditionContent.BAG.get());
        bag.set(DataComponents.CUSTOM_NAME, Component.literal("Cartographer's Pouch"));
        var seedOffer = new MerchantOffer(new ItemCost(Items.EMERALD, 4), Optional.of(new ItemCost(Items.PAPER, 2)), bag, 7, 9, .12f);
        var ops = resident.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var saved = (CompoundTag) MerchantOffer.CODEC.encodeStart(ops, seedOffer).getOrThrow();
        saved.putInt("uses", 3);
        saved.putInt("specialPrice", -2);
        saved.putInt("demand", 6);
        saved.putBoolean("rewardExp", false);
        var original = MerchantOffer.CODEC.parse(ops, saved).getOrThrow();
        var offers = resident.getOffers();
        offers.clear();
        offers.add(original);
        VillageCommissions.stock(resident);
        VillageCommissions.stock(resident);
        helper.assertTrue(offers.size() == 1 && offers.getFirst().getResult().is(BeltContent.BELT.get()),
            "stock kept a duplicate Field Bag or added repeated replacement parcels");
        var after = (CompoundTag) MerchantOffer.CODEC.encodeStart(ops, offers.getFirst()).getOrThrow();
        saved.remove("sell");
        after.remove("sell");
        helper.assertTrue(saved.equals(after)
            && offers.getFirst().getResult().getHoverName().equals(bag.getHoverName()),
            "replacing the parcel rerolled prices, uses, demand, rewards or its custom name");
        var migrated = offers.getFirst();
        var cost = migrated.getCostA().getCount();
        var emeralds = new ItemStack(Items.EMERALD, cost + 3);
        var paper = new ItemStack(Items.PAPER, 1);
        helper.assertTrue(!migrated.take(emeralds, paper) && emeralds.getCount() == cost + 3 && paper.getCount() == 1,
            "migrated offer charged for incomplete secondary payment");
        paper.setCount(3);
        helper.assertTrue(migrated.take(emeralds, paper) && emeralds.getCount() == 3 && paper.getCount() == 1,
            "migrated offer did not charge its exact dynamic price and secondary cost");
        var firstPurchase = migrated.assemble();
        var secondPurchase = migrated.assemble();
        helper.assertTrue(!BeltContent.read(migrated.getResult()).hasUUID("BeltId")
            && !BeltContent.identify(firstPurchase).equals(BeltContent.identify(secondPurchase)),
            "merchant purchases inherited one shared belt identity");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void wornBeltUsesCuriosVisibilityAndChestFallbackWithoutRenderingHeldBelts(GameTestHelper helper) {
        var player = actor(helper);
        var chestBelt = new ItemStack(BeltContent.BELT.get());
        player.setItemInHand(InteractionHand.OFF_HAND, chestBelt);
        helper.assertTrue(!BeltContent.shouldRender(player), "a held belt appeared on the body");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, chestBelt);
        helper.assertTrue(BeltContent.shouldRender(player) && BeltContent.worn(player) == chestBelt,
            "the native chest fallback did not appear");
        if (ModList.get().isLoaded("curios")) {
            var slot = CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("belt").orElseThrow();
            var worn = new ItemStack(BeltContent.BELT.get());
            BeltContent.install(worn, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
            BeltContent.install(worn, new ItemStack(BeltContent.MAGNET.get()));
            BeltContent.install(worn, new ItemStack(BeltContent.FOCUSED.get()));
            slot.getStacks().setStackInSlot(0, worn);
            slot.getRenders().set(0, true);
            helper.assertTrue(BeltContent.shouldRender(player) && BeltContent.worn(player) == worn
                && BeltContent.fittedMagnetTier(worn) == 2, "Curios did not select its fitted belt over the chest fallback");
            slot.getRenders().set(0, false);
            helper.assertTrue(!BeltContent.shouldRender(player), "a hidden Curios belt rendered through the chest fallback");
            slot.getStacks().setStackInSlot(0, ItemStack.EMPTY);
            helper.assertTrue(BeltContent.shouldRender(player) && BeltContent.worn(player) == chestBelt,
                "an empty hidden Curios slot suppressed the chest fallback");
        }
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void newAcquisitionPathsProvideOnlyTheWorkBelt(GameTestHelper helper) {
        helper.assertTrue(helper.getLevel().getRecipeManager().byKey(Copperline.id("field_bag")).isEmpty()
            && MiningShop.listings().stream().noneMatch(offer -> offer.stack().is(ExpeditionContent.BAG.get()))
            && MiningShop.listings().stream().anyMatch(offer -> offer.stack().is(BeltContent.BELT.get())),
            "retired Field Bag still has a recipe/shop offer or the surviving belt disappeared");
        var resident = EntityType.VILLAGER.create(helper.getLevel());
        resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.CARTOGRAPHER));
        var priorOffers = List.copyOf(resident.getOffers());
        VillageCommissions.stock(resident);
        VillageCommissions.stock(resident);
        var actual = resident.getOffers();
        helper.assertTrue(actual.containsAll(priorOffers)
            && actual.stream().filter(offer -> offer.getResult().is(BeltContent.BELT.get())).count() == 1
            && actual.stream().noneMatch(offer -> offer.getResult().is(ExpeditionContent.BAG.get())),
            "a new cartographer acquired the retired Field Bag parcel");
        helper.succeed();
    }
}
