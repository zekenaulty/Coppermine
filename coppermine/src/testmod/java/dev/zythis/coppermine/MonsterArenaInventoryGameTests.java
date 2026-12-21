package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual native menu cleanup, bounded overflow custody and exactly-once delivery. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MonsterArenaInventoryGameTests {
    private static ServerPlayer connected(ServerPlayer player) {
        var wire = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        return player;
    }

    private static ServerPlayer actor(GameTestHelper h) {
        var player = connected(CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "ArenaRecovery")));
        var at = h.absolutePos(new BlockPos(3, 3, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        return player;
    }

    private static void fill(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().items.size(); i++)
            player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
    }

    private static ItemStack marked(Item item, int count, String name) {
        var stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    private static ItemStack pistol() {
        var stack = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(stack);
        PistolProgression.refresh(stack);
        PistolMastery.recordKill(stack, EntityType.CREEPER);
        stack.setDamageValue(20);
        stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(FlintlockContent.CARTRIDGE.get())));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Kept arena pistol"));
        return stack;
    }

    private static long groundItems(ServerPlayer player) {
        return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4),
                entity -> !entity.isRemoved() && !entity.getItem().isEmpty()).size();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void fullInventoryCursorSurvivesNativePlayerSaveAndRecoversOnlyOnce(GameTestHelper h) {
        var player = actor(h); fill(player);
        var pistol = pistol(); var expected = pistol.copy();
        player.inventoryMenu.setCarried(pistol);
        player.giveExperiencePoints(1234);
        int total = player.totalExperience, level = player.experienceLevel;
        float progress = player.experienceProgress;
        long drops = groundItems(player);
        h.assertTrue(MonsterArenaInventory.settleMenu(player) && player.inventoryMenu.getCarried().isEmpty()
                && MonsterArenaInventory.pending(player) == 1 && groundItems(player) == drops,
                "Full-inventory native cursor cleanup lost, dropped or duplicated its real pistol");
        h.assertTrue(MonsterArenaInventory.recover(player) == 0 && MonsterArenaInventory.pending(player) == 1,
                "A full inventory consumed pending recovery");

        var saved = player.saveWithoutId(new CompoundTag());
        var restored = connected(CopperlineGameTests.actor(h.getLevel(), player.getGameProfile()));
        restored.load(saved);
        h.assertTrue(MonsterArenaInventory.pending(restored) == 1 && restored.totalExperience == total
                && restored.experienceLevel == level && restored.experienceProgress == progress,
                "Native player serialization lost the recovery receipt or changed exact experience");
        restored.getInventory().setItem(7, ItemStack.EMPTY);
        h.assertTrue(MonsterArenaInventory.recover(restored) == 1
                && ItemStack.matches(expected, restored.getInventory().getItem(7))
                && FlintlockPistol.loaded(restored.getInventory().getItem(7))
                && PistolMastery.kills(restored.getInventory().getItem(7), EntityType.CREEPER) == 1,
                "Recovery changed the physical pistol's identity, paid chamber, wear or mastery");
        h.assertTrue(MonsterArenaInventory.pending(restored) == 0 && MonsterArenaInventory.recover(restored) == 0
                && MonsterArenaInventory.settleMenu(restored) && MonsterArenaInventory.pending(restored) == 0
                && restored.getInventory().countItem(FlintlockContent.PISTOL.get()) == 1 && groundItems(restored) == drops,
                "A replayed recovery or empty menu close duplicated the pistol");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void bothCursorsAndRealEquipmentInputsReturnWithoutPreviewsOrCuriosCopies(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h); var player = connected(bench.p); fill(player);
        var helmet = marked(Items.IRON_HELMET, 1, "Worn helmet");
        var offhand = marked(Items.SHIELD, 1, "Worn shield");
        player.setItemSlot(EquipmentSlot.HEAD, helmet); player.setItemSlot(EquipmentSlot.OFFHAND, offhand);
        var belt = new ItemStack(BeltContent.BELT.get()); BeltContent.identify(belt);
        var beltData = BeltContent.read(belt); beltData.putInt("Pages", 1);
        var stock = BeltContent.storage(beltData, player.registryAccess());
        h.assertTrue(BeltContent.insert(stock, marked(Items.AMETHYST_SHARD, 19, "Belt stock")).isEmpty(), "Belt fixture rejected its stock");
        BeltContent.saveStorage(belt, beltData, stock, player.registryAccess());
        top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler worn = null;
        ItemStack cosmetic = ItemStack.EMPTY;
        if (ModList.get().isLoaded("curios")) {
            worn = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("belt").orElseThrow();
            worn.getStacks().setStackInSlot(0, belt);
            if (worn.getCosmeticStacks().getSlots() > 0) {
                cosmetic = marked(BeltContent.BELT.get(), 1, "Cosmetic belt");
                worn.getCosmeticStacks().setStackInSlot(0, cosmetic);
            }
        }
        var beltBefore = belt.copy(); var cosmeticBefore = cosmetic.copy();
        var menu = new ToolmakingMenu(44, player.getInventory(), bench.table); player.containerMenu = menu;
        var pistol = pistol(); var pistolBefore = pistol.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT, 3));
        menu.broadcastChanges();
        h.assertTrue(!menu.preview().isEmpty(), "Equipment fixture had no synthetic service preview");
        menu.setCarried(marked(Items.DIAMOND, 5, "Active cursor"));
        player.inventoryMenu.setCarried(marked(Items.EMERALD, 7, "Dormant cursor"));
        player.inventoryMenu.getSlot(1).set(new ItemStack(Items.OAK_LOG, 2));
        long drops = groundItems(player);
        h.assertTrue(MonsterArenaInventory.settleMenu(player) && player.containerMenu == player.inventoryMenu
                && menu.getCarried().isEmpty() && player.inventoryMenu.getCarried().isEmpty()
                && menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty()
                && player.inventoryMenu.getSlot(1).getItem().isEmpty()
                && MonsterArenaInventory.pending(player) == 5 && groundItems(player) == drops,
                "Native Equipment/inventory cleanup lost one cursor, copied a preview or left real input behind");
        for (int i = 0; i < 5; i++) player.getInventory().setItem(i, ItemStack.EMPTY);
        h.assertTrue(MonsterArenaInventory.recover(player) == 18 && MonsterArenaInventory.pending(player) == 0
                && player.getInventory().countItem(Items.DIAMOND) == 5 && player.getInventory().countItem(Items.EMERALD) == 7
                && player.getInventory().countItem(Items.COPPER_INGOT) == 3 && player.getInventory().countItem(Items.OAK_LOG) == 2
                && player.getInventory().countItem(Items.OAK_PLANKS) == 0 && player.getInventory().countItem(FlintlockContent.PISTOL.get()) == 1,
                "Real inputs were lost or a crafting/service preview became a paid item");
        var returned = player.getInventory().items.stream().filter(FlintlockPistol::is).findFirst().orElseThrow();
        h.assertTrue(ItemStack.matches(pistolBefore, returned) && player.getItemBySlot(EquipmentSlot.HEAD) == helmet
                && player.getOffhandItem() == offhand && ItemStack.matches(beltBefore, belt)
                && (worn == null || worn.getStacks().getStackInSlot(0) == belt
                    && (cosmeticBefore.isEmpty() || ItemStack.matches(cosmeticBefore, worn.getCosmeticStacks().getStackInSlot(0)))),
                "Cleanup altered worn gear, Curios storage, a cosmetic curio or unpaid pistol service");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void creativeFullInventoryAndPartialMergesNeverConsumeUnreturnedStock(GameTestHelper h) {
        var player = actor(h); player.setGameMode(GameType.CREATIVE); fill(player);
        var diamonds = marked(Items.DIAMOND, 12, "Recovery diamonds");
        player.getInventory().setItem(10, diamonds.copyWithCount(63));
        player.inventoryMenu.setCarried(diamonds);
        long drops = groundItems(player);
        h.assertTrue(MonsterArenaInventory.settleMenu(player) && player.getInventory().getItem(10).getCount() == 64
                && MonsterArenaInventory.pending(player) == 1 && MonsterArenaInventory.recover(player) == 0,
                "Native partial merge or full Creative recovery consumed unplaced stock");
        player.getInventory().getItem(10).shrink(4);
        h.assertTrue(MonsterArenaInventory.recover(player) == 4 && player.getInventory().getItem(10).getCount() == 64
                && MonsterArenaInventory.pending(player) == 1, "Partial recovery lost or duplicated the remaining seven diamonds");
        player.getInventory().setItem(8, ItemStack.EMPTY);
        h.assertTrue(MonsterArenaInventory.recover(player) == 7
                && ItemStack.matches(marked(Items.DIAMOND, 7, "Recovery diamonds"), player.getInventory().getItem(8))
                && MonsterArenaInventory.pending(player) == 0 && MonsterArenaInventory.recover(player) == 0
                && groundItems(player) == drops, "Final recovery discarded Creative overflow or paid it twice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void scopedNativeTossAndDirectDropRestorePriorCaptureAndIgnoreOtherPlayers(GameTestHelper h) {
        var player = actor(h); var other = actor(h); fill(player);
        var prior = new ArrayList<ItemEntity>(); player.captureDrops(prior);
        var menu = new TestMenu(player, other, false); player.containerMenu = menu;
        menu.getSlot(0).set(new ItemStack(Items.PAPER, 3));
        menu.getSlot(1).set(new ItemStack(Items.QUARTZ, 4));
        other.getInventory().setItem(0, new ItemStack(Items.BREAD, 2));
        // Even a late listener reversing cancellation cannot respawn the already transferred goods.
        Consumer<ItemTossEvent> uncancel = event -> { if (event.getPlayer() == player) event.setCanceled(false); };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, uncancel);
        try {
            h.assertTrue(MonsterArenaInventory.settleMenu(player) && player.captureDrops() == prior && prior.isEmpty()
                    && MonsterArenaInventory.pending(player) == 2 && MonsterArenaInventory.pending(other) == 0
                    && menu.outside != null && !menu.outside.isRemoved() && menu.outside.getItem().is(Items.BREAD),
                    "Scoped cleanup leaked its handler, missed the direct native drop or intercepted another player's toss");
            h.assertTrue(player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4),
                    entity -> entity.getItem().is(Items.PAPER) || entity.getItem().is(Items.QUARTZ)).isEmpty(),
                    "A late uncanceled toss spawned another copy of retained goods");
        } finally {
            NeoForge.EVENT_BUS.unregister(uncancel);
            player.captureDrops(null);
            if (menu.outside != null) menu.outside.discard();
        }
        player.getInventory().setItem(0, ItemStack.EMPTY); player.getInventory().setItem(1, ItemStack.EMPTY);
        h.assertTrue(MonsterArenaInventory.recover(player) == 7 && MonsterArenaInventory.recover(player) == 0,
                "The two native overflow paths were not recovered exactly once");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void failingMenuCleanupStillRetainsMovedGoodsAndRestoresCapture(GameTestHelper h) {
        var player = actor(h); fill(player);
        var prior = new ArrayList<ItemEntity>(); player.captureDrops(prior);
        var menu = new TestMenu(player, null, true); player.containerMenu = menu;
        menu.setCarried(marked(Items.DIAMOND, 9, "Moved before failure"));
        boolean failed = false;
        try { MonsterArenaInventory.settleMenu(player); }
        catch (IllegalStateException expected) { failed = "Fixture removal failure".equals(expected.getMessage()); }
        h.assertTrue(failed && menu.getCarried().isEmpty() && MonsterArenaInventory.pending(player) == 1
                && player.captureDrops() == prior && prior.isEmpty(),
                "Exceptional menu cleanup lost moved goods or leaked the active capture scope");
        player.containerMenu = player.inventoryMenu; player.captureDrops(null);
        player.getInventory().setItem(0, ItemStack.EMPTY);
        h.assertTrue(MonsterArenaInventory.recover(player) == 9 && MonsterArenaInventory.pending(player) == 0
                && MonsterArenaInventory.settleMenu(player) && MonsterArenaInventory.recover(player) == 0,
                "The failed scope blocked later cleanup or paid its overflow twice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void emptyReadsAreReadOnlyAndCapacityRefusalLeavesMenuOwnershipUntouched(GameTestHelper h) {
        var player = actor(h); var untouched = player.getPersistentData().copy();
        h.assertTrue(MonsterArenaInventory.pending(player) == 0 && MonsterArenaInventory.recover(player) == 0
                && untouched.equals(player.getPersistentData()), "Inspecting legacy/fresh recovery created persistent state");
        var entries = new ListTag();
        for (int i = 0; i < MonsterArenaInventory.MAX_RECOVERY_STACKS; i++)
            entries.add(new ItemStack(Items.COPPER_INGOT).save(player.registryAccess()));
        var data = new CompoundTag(); data.putInt("Version", 1); data.put("Stacks", entries);
        var persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(MonsterArenaInventory.DATA, data); player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        var menu = new TestMenu(player, null, false); player.containerMenu = menu;
        var cursor = marked(Items.DIAMOND, 5, "Still carried"); var input = new ItemStack(Items.QUARTZ, 7);
        menu.setCarried(cursor); menu.getSlot(0).set(input);
        var before = player.getPersistentData().copy();
        h.assertTrue(!MonsterArenaInventory.settleMenu(player) && player.containerMenu == menu && menu.getCarried() == cursor
                && menu.getSlot(0).getItem() == input && before.equals(player.getPersistentData()),
                "A full recovery ledger mutated the menu before refusing overflow admission");
        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }

    /** Exercises native three-argument drops and exception cleanup not used by vanilla menu fixtures. */
    private static final class TestMenu extends AbstractContainerMenu {
        final SimpleContainer inputs = new SimpleContainer(2);
        final ServerPlayer owner, other;
        final boolean fails;
        ItemEntity outside;

        TestMenu(ServerPlayer owner, ServerPlayer other, boolean fails) {
            super(MenuType.GENERIC_9x1, 45);
            this.owner = owner; this.other = other; this.fails = fails;
            addSlot(new Slot(inputs, 0, 8, 18)); addSlot(new Slot(inputs, 1, 26, 18));
        }

        @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
        @Override public boolean stillValid(Player player) { return true; }
        @Override public void removed(Player player) {
            super.removed(player);
            if (fails) throw new IllegalStateException("Fixture removal failure");
            owner.drop(inputs.removeItemNoUpdate(0), false);
            owner.drop(inputs.removeItemNoUpdate(1), false, true);
            if (other != null) outside = other.drop(other.getInventory().removeItemNoUpdate(0), false);
        }
    }
}
