package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PlaytestEquipmentGameTests {
    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = CopperlineGameTests.actor(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var pos = helper.absolutePos(new BlockPos(2, 3, 2));
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        player.setShiftKeyDown(false);
        return player;
    }

    private static void fillInventory(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().items.size(); slot++)
            player.getInventory().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
    }

    private static ItemStack establishedEquipment(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        var chest = new ItemStack(Items.IRON_CHESTPLATE);
        chest.set(DataComponents.CUSTOM_NAME, Component.literal("Existing chestplate"));
        chest.setDamageValue(37);
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.identify(belt);
        belt.set(DataComponents.CUSTOM_NAME, Component.literal("Established belt"));
        var data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, player.registryAccess());
        BeltContent.insert(stock, new ItemStack(Items.COPPER_INGOT, 17));
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        player.setItemSlot(EquipmentSlot.OFFHAND, belt);
        return belt;
    }

    @GameTest(template = "test_room")
    public static void existingPlayersReceiveOneUsableKitWithoutExperienceOrCraftCredit(GameTestHelper helper) {
        var player = player(helper, "ExistingPlaytester");
        Copperline.data(player).putBoolean("issued", true);
        player.giveExperiencePoints(187);
        long wallet = MiningShop.points(player);
        long building = BuilderSkill.marks(player), mining = MiningSkill.marks(player), harvest = HarvestSkill.marks(player);

        helper.assertTrue(PlaytestEquipment.deliver(player) == 5 && PlaytestEquipment.complete(player),
            "an existing player did not receive all five kit pieces");
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD).is(EquipmentContent.HELMET.get())
            && player.getItemBySlot(EquipmentSlot.CHEST).is(EquipmentContent.CHEST.get())
            && player.getItemBySlot(EquipmentSlot.LEGS).is(EquipmentContent.LEGS.get())
            && player.getItemBySlot(EquipmentSlot.FEET).is(EquipmentContent.BOOTS.get()),
            "empty armor slots were not equipped with the base Clockwork set");
        var belt = BeltContent.equipped(player);
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, player.registryAccess());
        helper.assertTrue(belt.is(BeltContent.BELT.get()) && drawer.size() == 27
            && BeltContent.tier(data) == 0 && data.getInt("Depth") == 0,
            "starter belt lacks its drawer or received an advanced upgrade");
        helper.assertTrue(BeltContent.insert(drawer, new ItemStack(Items.COBBLESTONE, 64)).isEmpty(),
            "starter belt cannot store its first material stack");
        BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
        var beltBefore = belt.copy();
        var inventoryBefore = player.getInventory().save(new ListTag());
        for (int n = 0; n < 3; n++) helper.assertTrue(PlaytestEquipment.deliver(player) == 0, "kit was issued twice");
        helper.assertTrue(inventoryBefore.equals(player.getInventory().save(new ListTag()))
            && ItemStack.matches(beltBefore, BeltContent.equipped(player)), "repeat delivery changed existing gear or storage");
        helper.assertTrue(MiningShop.points(player) == wallet && BuilderSkill.marks(player) == building
            && MiningSkill.marks(player) == mining && HarvestSkill.marks(player) == harvest,
            "the testing allowance minted XP or personal skill/crafting credit");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void fullInventoryDefersEachPieceAndKeepsOldArmorAndBelt(GameTestHelper helper) {
        var player = player(helper, "FullPlaytester");
        var oldBelt = establishedEquipment(player);
        var beltBefore = oldBelt.copy();
        var chestBefore = player.getItemBySlot(EquipmentSlot.CHEST).copy();
        fillInventory(player);
        var bounds = player.getBoundingBox().inflate(2);
        int drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds).size();
        helper.assertTrue(PlaytestEquipment.deliver(player) == 0 && !PlaytestEquipment.complete(player),
            "a full inventory falsely claimed the allowance");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, bounds).size() == drops,
            "full-inventory delivery dropped equipment into the world");
        helper.assertTrue(BeltContent.equipped(player) == oldBelt
            && ItemStack.matches(chestBefore, player.getItemBySlot(EquipmentSlot.CHEST)),
            "an existing belt or worn chestplate was displaced");

        player.getInventory().setItem(7, ItemStack.EMPTY);
        helper.assertTrue(PlaytestEquipment.deliver(player) == 1
            && player.getInventory().getItem(7).is(EquipmentContent.HELMET.get()),
            "a single free slot did not receive exactly one outstanding piece");
        var saved = player.saveWithoutId(new CompoundTag());
        var restored = CopperlineGameTests.actor(helper.getLevel(), player.getGameProfile());
        restored.load(saved);
        restored.getInventory().setItem(7, ItemStack.EMPTY);
        helper.assertTrue(PlaytestEquipment.deliver(restored) == 1
            && restored.getInventory().getItem(7).is(EquipmentContent.CHEST.get()),
            "save/load forgot the delivered helmet or discarded the pending chestplate");
        helper.assertTrue(PlaytestEquipment.deliver(restored) == 0, "retry issued into a full inventory");
        for (int slot : List.of(8, 9, 10)) restored.getInventory().setItem(slot, ItemStack.EMPTY);
        helper.assertTrue(PlaytestEquipment.deliver(restored) == 3 && PlaytestEquipment.complete(restored),
            "remaining pieces were lost or previously delivered pieces were reissued");
        helper.assertTrue(restored.getInventory().getItem(8).is(EquipmentContent.LEGS.get())
            && restored.getInventory().getItem(9).is(EquipmentContent.BOOTS.get())
            && restored.getInventory().getItem(10).is(BeltContent.BELT.get()), "partial delivery ordering lost an item");
        helper.assertTrue(ItemStack.matches(chestBefore, restored.getItemBySlot(EquipmentSlot.CHEST))
            && ItemStack.matches(beltBefore, BeltContent.equipped(restored)),
            "the final retry replaced or emptied established equipment");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void deathAndEndClonesKeepDeliveredPiecesClaimed(GameTestHelper helper) {
        var original = player(helper, "KitCloneSource");
        establishedEquipment(original);
        fillInventory(original);
        original.getInventory().setItem(4, ItemStack.EMPTY);
        helper.assertTrue(PlaytestEquipment.deliver(original) == 1, "partial allowance setup failed");
        var clone = CopperlineGameTests.actor(helper.getLevel(), original.getGameProfile());
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(clone, original, true));
        helper.assertTrue(PlaytestEquipment.deliver(clone) == 4 && PlaytestEquipment.complete(clone)
            && clone.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
            "death regenerated the already delivered helmet or lost pending pieces");

        // A later clone callback carrying an older partial receipt must never reduce completion.
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(clone, original, false));
        helper.assertTrue(PlaytestEquipment.complete(clone) && PlaytestEquipment.deliver(clone) == 0,
            "an older clone receipt rolled back delivered items");
        var returned = CopperlineGameTests.actor(helper.getLevel(), clone.getGameProfile());
        NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(returned, clone, false));
        helper.assertTrue(PlaytestEquipment.complete(returned) && PlaytestEquipment.deliver(returned) == 0
            && returned.getInventory().isEmpty(), "an End-return clone recreated a claimed kit");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void savedReceiptSurvivesReloadAndDimensionChangesPerPlayer(GameTestHelper helper) {
        var original = player(helper, "SavedPlaytester");
        PlaytestEquipment.deliver(original);
        var saved = original.saveWithoutId(new CompoundTag());
        var restored = CopperlineGameTests.actor(helper.getLevel(), original.getGameProfile());
        restored.load(saved);
        var before = restored.getInventory().save(new ListTag());
        helper.assertTrue(PlaytestEquipment.complete(restored) && PlaytestEquipment.deliver(restored) == 0,
            "a player reload reset the allowance");
        var nether = restored.server.getLevel(Level.NETHER);
        restored.setServerLevel(nether);
        helper.assertTrue(PlaytestEquipment.deliver(restored) == 0, "a dimension change reset the allowance");
        restored.setServerLevel(helper.getLevel());
        helper.assertTrue(before.equals(restored.getInventory().save(new ListTag())),
            "reload or dimension transition added more inventory equipment");
        var second = player(helper, "OtherPlaytester");
        helper.assertTrue(PlaytestEquipment.deliver(second) == 5 && PlaytestEquipment.complete(second),
            "one player's receipt prevented another player's allowance");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void disabledTestingAndNonPlayerActorsCannotClaimEquipment(GameTestHelper helper) {
        var player = player(helper, "PausedPlaytester");
        boolean enabled = CopperlineConfig.PLAYTEST_EQUIPMENT_KIT.get();
        try {
            CopperlineConfig.PLAYTEST_EQUIPMENT_KIT.set(false);
            helper.assertTrue(PlaytestEquipment.deliver(player) == 0 && player.getInventory().isEmpty()
                && !PlaytestEquipment.complete(player), "disabled allowance still issued or claimed equipment");
            CopperlineConfig.PLAYTEST_EQUIPMENT_KIT.set(true);
            var fake = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "KitAutomation"));
            helper.assertTrue(PlaytestEquipment.deliver(fake) == 0, "an automation actor received a player kit");
            player.setGameMode(GameType.SPECTATOR);
            helper.assertTrue(PlaytestEquipment.deliver(player) == 0, "a spectator claimed a kit");
            player.setGameMode(GameType.SURVIVAL);
            helper.assertTrue(PlaytestEquipment.deliver(player) == 5 && PlaytestEquipment.complete(player),
                "re-enabling the allowance failed to deliver the waiting player's kit");
        } finally {
            CopperlineConfig.PLAYTEST_EQUIPMENT_KIT.set(enabled);
        }
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void automaticRetriesIgnoreUnregisteredTestAndWorkerActors(GameTestHelper helper) {
        var player = player(helper, "UnregisteredActor");
        player.tickCount = 40;
        PlaytestEquipment.tick(new PlayerTickEvent.Post(player));
        PlaytestEquipment.login(new PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(player.getInventory().isEmpty() && !PlaytestEquipment.complete(player),
            "a synthetic player object received an automatic login or tick allowance");
        helper.succeed();
    }
}
