package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native retrieval and final event cancellation guard rod practice and its separate, safe Harvest finds. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class HarvestFishingGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "FishingTester"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {}
        };
        player.setGameMode(GameType.SURVIVAL); player.setNoGravity(true); player.setShiftKeyDown(false);
        var at = h.absolutePos(new BlockPos(3, 4, 2)); player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setYRot(0); player.setXRot(0); player.setOnGround(true); player.getFoodData().setFoodLevel(17);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
        return player;
    }

    private static final class TestHook extends FishingHook {
        private TestHook(ServerPlayer player, ServerLevel level) { super(player, level, 0, 0); }
        private void catchEntity(Entity entity) { super.onHitEntity(new EntityHitResult(entity)); }
    }

    private static TestHook hook(GameTestHelper h, ServerPlayer player, boolean bite) {
        var hook = new TestHook(player, h.getLevel()); hook.setPos(player.position().add(0, .5, 3));
        hook.setNoGravity(true); hook.setOnGround(false); hook.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(h.getLevel().addFreshEntity(hook), "fishing hook did not enter the native world");
        if (bite) {
            // Prepare only the waiting timer. Native retrieval still rolls loot, posts the actual event,
            // respects cancellation, spawns its real item entities, and removes the used hook.
            try {
                var nibble = FishingHook.class.getDeclaredField("nibble"); nibble.setAccessible(true); nibble.setInt(hook, 20);
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError("cannot prepare a native ready-to-reel bite", failure);
            }
        }
        return hook;
    }

    private static List<ItemStack> inventory(ServerPlayer player) {
        var result = new ArrayList<ItemStack>();
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) result.add(player.getInventory().getItem(i).copy());
        return result;
    }

    private static int itemCount(ServerPlayer player) {
        return inventory(player).stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void sameInventory(GameTestHelper h, ServerPlayer player, List<ItemStack> expected, String message) {
        var actual = inventory(player);
        h.assertTrue(actual.size() == expected.size(), message);
        for (int i = 0; i < expected.size(); i++) h.assertTrue(ItemStack.matches(actual.get(i), expected.get(i)), message + " at slot " + i);
    }

    private static boolean safeFind(ItemStack stack) {
        return stack.is(Items.COD) || stack.is(Items.SALMON) || stack.is(Items.TROPICAL_FISH)
            || stack.is(Items.PUFFERFISH) || stack.is(Items.KELP) || stack.is(Items.CLAY_BALL);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void nativeCatchPickedUpBeforeTickStillPaysPracticeAndOnlyOneSeparateFind(GameTestHelper h) {
        var player = actor(h); var hook = hook(h, player, true);
        Copperline.child(Copperline.data(player), "Harvest").putInt("Dry", 9);
        var box = player.getBoundingBox().inflate(8);
        var before = h.getLevel().getEntitiesOfClass(ItemEntity.class, box).stream().map(Entity::getUUID).collect(Collectors.toSet());
        ItemFishedEvent[] captured = {null};
        Consumer<ItemFishedEvent> observe = event -> { if (event.getHookEntity() == hook) captured[0] = event; };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        int rodDamage;
        try { rodDamage = hook.retrieve(player.getMainHandItem()); }
        finally { NeoForge.EVENT_BUS.unregister(observe); }
        var event = captured[0];
        h.assertTrue(event != null && !event.isCanceled() && !event.getDrops().isEmpty() && rodDamage == 1 && hook.isRemoved(),
            "native ready bite did not finish its ordinary loot transaction");
        h.assertTrue(HarvestSkill.marks(player) == 0, "Harvest paid before final fishing cancellation was known");
        var nativeLoot = event.getDrops().stream().map(ItemStack::copy).toList();
        var spawned = h.getLevel().getEntitiesOfClass(ItemEntity.class, box, item -> !before.contains(item.getUUID()));
        h.assertTrue(spawned.size() == nativeLoot.size(), "native fishing loot was suppressed or duplicated");
        for (var expected : nativeLoot) h.assertTrue(spawned.stream().anyMatch(item -> ItemStack.matches(item.getItem(), expected)),
            "spawned native loot lost its original count or components");
        NeoForge.EVENT_BUS.post(event); // Duplicate dispatch before settlement must still describe one hook/catch.
        int beforePickup = itemCount(player);
        for (var item : spawned) {
            item.setNoPickUpDelay(); item.setPos(player.position()); item.playerTouch(player);
            h.assertTrue(item.isRemoved() || item.getItem().isEmpty(), "native loot pickup fixture did not consume its item entity");
        }
        int afterPickup = itemCount(player);
        // playerTouch restores a removed stack's count for pickup statistics. Successful native pickup
        // is proved by the removed entities and exact inventory transfer, not by an emptied event list.
        h.assertTrue(afterPickup - beforePickup == nativeLoot.stream().mapToInt(ItemStack::getCount).sum(),
            "native pickup failed to transfer exactly its original fishing loot");
        h.runAfterDelay(2, () -> {
            h.assertTrue(HarvestSkill.marks(player) == 2, "early pickup lost rod practice or duplicate dispatch paid twice");
            int added = itemCount(player) - afterPickup;
            h.assertTrue(added >= 1 && added <= 2 && Copperline.child(Copperline.data(player), "Harvest").getBoolean("Found"),
                "guaranteed first Harvest find did not pay one bounded separate reward");
            var paidInventory = inventory(player); int paidXp = player.totalExperience;
            // A fresh nonempty event must still be rejected after this hook's first catch settles.
            NeoForge.EVENT_BUS.post(new ItemFishedEvent(nativeLoot.stream().map(ItemStack::copy).toList(), 1, hook));
            h.runAfterDelay(2, () -> {
                h.assertTrue(HarvestSkill.marks(player) == 2 && player.totalExperience == paidXp, "credited hook paid practice or XP again");
                sameInventory(h, player, paidInventory, "credited hook duplicated a fishing reward"); h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void deferredCatchSnapshotSurvivesNativeStackMerge(GameTestHelper h) {
        var player = actor(h); var hook = hook(h, player, false); var catchStack = new ItemStack(Items.SALMON);
        Copperline.child(Copperline.data(player), "Harvest").putInt("Dry", 9);
        var event = new ItemFishedEvent(List.of(catchStack), 1, hook); NeoForge.EVENT_BUS.post(event);
        // This is a snapshot-contract regression: native item merging drains its source stack without
        // pickup's statistics restoration. Use the real merge algorithm on the event's shared stack.
        var merged = ItemEntity.merge(new ItemStack(Items.SALMON, 2), catchStack, 64);
        h.assertTrue(catchStack.isEmpty() && event.getDrops().getFirst().isEmpty()
                && merged.is(Items.SALMON) && merged.getCount() == 3 && HarvestSkill.marks(player) == 0,
            "fixture did not merge the shared catch stack before deferred settlement");
        hook.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(HarvestSkill.marks(player) == 2, "native stack merge erased a successful catch before settlement");
            int supplies = 0;
            for (var item : inventory(player)) {
                if (item.isEmpty() || item.is(Items.FISHING_ROD)) continue;
                h.assertTrue(safeFind(item), "snapshot-based fishing find produced unrelated loot");
                supplies += item.getCount();
            }
            h.assertTrue(supplies >= 1 && supplies <= 2 && merged.getCount() == 3,
                "snapshot settlement changed merged native loot or exceeded its separate supply allowance");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void laterLowestFishingCancellationPreservesRodCostWithoutPracticeOrLoot(GameTestHelper h) {
        var player = actor(h); var hook = hook(h, player, true); var before = inventory(player);
        var box = player.getBoundingBox().inflate(8);
        var itemsBefore = h.getLevel().getEntitiesOfClass(ItemEntity.class, box).stream().map(Entity::getUUID).collect(Collectors.toSet());
        Consumer<ItemFishedEvent> cancel = event -> {
            if (event.getHookEntity() == hook) { event.damageRodBy(7); event.setCanceled(true); }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        int damage;
        try { damage = hook.retrieve(player.getMainHandItem()); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        h.assertTrue(damage == 7 && hook.isRemoved(), "native canceled catch ignored the final rod cost or kept its hook");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, box, item -> !itemsBefore.contains(item.getUUID())).isEmpty(),
            "canceled native catch spawned loot");
        var initiallyCanceledHook = hook(h, player, false);
        var initiallyCanceled = new ItemFishedEvent(List.of(new ItemStack(Items.SALMON)), 1, initiallyCanceledHook);
        initiallyCanceled.setCanceled(true); NeoForge.EVENT_BUS.post(initiallyCanceled); initiallyCanceledHook.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(HarvestSkill.marks(player) == 0 && player.totalExperience == 0, "canceled catch awarded Harvest practice or XP");
            sameInventory(h, player, before, "canceled catch produced a bonus item"); h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void emptyEntityCreativeAndFakeFishingNeverAwardHarvestPractice(GameTestHelper h) {
        var player = actor(h); int[] nativeEvents = {0};
        Consumer<ItemFishedEvent> observe = event -> { if (event.getEntity() == player) nativeEvents[0]++; };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        var idle = hook(h, player, false); var animal = EntityType.COW.create(h.getLevel());
        animal.setPos(player.position().add(0, 0, 3)); animal.setNoAi(true); h.getLevel().addFreshEntity(animal);
        try {
            h.assertTrue(idle.retrieve(player.getMainHandItem()) == 0, "idle reel fabricated a bite");
            var entityHook = hook(h, player, false); entityHook.catchEntity(animal);
            h.assertTrue(entityHook.getHookedIn() == animal && entityHook.retrieve(player.getMainHandItem()) == 5,
                "fixture did not execute native hooked-entity retrieval");
            h.assertTrue(nativeEvents[0] == 0, "idle or hooked-entity retrieval fabricated a fishing-loot event");
        } finally { NeoForge.EVENT_BUS.unregister(observe); animal.discard(); idle.discard(); }
        var emptyHook = hook(h, player, false);
        NeoForge.EVENT_BUS.post(new ItemFishedEvent(List.of(ItemStack.EMPTY), 1, emptyHook)); emptyHook.discard();
        var creative = actor(h); creative.setGameMode(GameType.CREATIVE); var creativeHook = hook(h, creative, false);
        NeoForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(Items.COD)), 1, creativeHook)); creativeHook.discard();
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "FakeFisher"));
        fake.setGameMode(GameType.SURVIVAL); fake.setPos(player.position());
        fake.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD)); var fakeHook = hook(h, fake, false);
        NeoForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(Items.COD)), 1, fakeHook)); fakeHook.discard();
        var changed = actor(h); var changedHook = hook(h, changed, false);
        NeoForge.EVENT_BUS.post(new ItemFishedEvent(List.of(new ItemStack(Items.COD)), 1, changedHook));
        changed.setGameMode(GameType.SPECTATOR); changedHook.discard();
        h.runAfterDelay(2, () -> {
            for (var ineligible : List.of(player, creative, fake, changed))
                h.assertTrue(HarvestSkill.marks(ineligible) == 0 && ineligible.totalExperience == 0 && itemCount(ineligible) == 1,
                    "empty, non-fishing, creative, automated or no-longer-eligible catch awarded practice or rewards");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void harvestFindNeverCopiesAnEnchantedFishingTreasureOrItsComponents(GameTestHelper h) {
        var player = actor(h); var hook = hook(h, player, false);
        var treasure = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(
            player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1));
        treasure.set(DataComponents.CUSTOM_NAME, Component.literal("Native fishing treasure"));
        var original = treasure.copy();
        h.assertTrue(treasure.has(DataComponents.STORED_ENCHANTMENTS), "treasure fixture has no stored enchantment");
        Copperline.child(Copperline.data(player), "Harvest").putInt("Dry", 9);
        var event = new ItemFishedEvent(List.of(treasure), 1, hook);
        NeoForge.EVENT_BUS.post(event); NeoForge.EVENT_BUS.post(event); hook.discard();
        h.assertTrue(HarvestSkill.marks(player) == 0 && itemCount(player) == 1, "fishing rewards settled before the event finished");
        h.runAfterDelay(2, () -> {
            h.assertTrue(HarvestSkill.marks(player) == 2 && ItemStack.matches(treasure, original)
                    && event.getDrops().size() == 1 && ItemStack.matches(event.getDrops().getFirst(), original),
                "Harvest changed native enchanted treasure or counted its catch twice");
            int supplies = 0;
            for (var item : inventory(player)) {
                if (item.isEmpty() || item.is(Items.FISHING_ROD)) continue;
                h.assertTrue(safeFind(item) && !item.has(DataComponents.STORED_ENCHANTMENTS)
                        && !item.has(DataComponents.CUSTOM_NAME), "Harvest copied a treasure or its components into the bonus find");
                supplies += item.getCount();
            }
            h.assertTrue(supplies >= 1 && supplies <= 2, "base fishing find exceeded its ordinary fish/supply allowance");
            var paid = inventory(player); int xp = player.totalExperience;
            NeoForge.EVENT_BUS.post(new ItemFishedEvent(List.of(original.copy()), 1, hook));
            h.runAfterDelay(2, () -> {
                h.assertTrue(HarvestSkill.marks(player) == 2 && player.totalExperience == xp, "replayed treasure catch paid again");
                sameInventory(h, player, paid, "replayed treasure duplicated supplies"); h.succeed();
            });
        });
    }
}
