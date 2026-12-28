package dev.zythis.coppermine;

import static dev.zythis.coppermine.StorageTier.COPPER;
import static dev.zythis.coppermine.StorageTier.IRON;
import static dev.zythis.coppermine.StorageTier.NETHERITE;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.foundation.utility.BlockHelper;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TieredStorageUseGameTests {
    private static final String DATA = TieredStorageEntity.MATRIX_TAG;

    private static TieredStorageEntity place(GameTestHelper h, StorageTier tier, boolean barrel) {
        var at = h.absolutePos(new BlockPos(2, 2, barrel ? 2 : 4));
        var block = barrel ? TieredStorageContent.barrel(tier) : TieredStorageContent.chest(tier);
        h.getLevel().setBlockAndUpdate(at, block.defaultBlockState());
        return (TieredStorageEntity) h.getLevel().getBlockEntity(at);
    }

    private static ItemStack matrix(int n) { return new ItemStack(ProjectTableContent.STORAGE_MATRIX.get(), n); }
    private static ItemStack copper(int n) { return new ItemStack(Items.COPPER_INGOT, n); }

    private static ServerPlayer open(GameTestHelper h, TieredStorageEntity store) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "MatrixFitter"));
        var at = store.getBlockPos();
        p.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.25);
        p.setShiftKeyDown(false);
        p.containerMenu = new TieredStorageMenu(1, p.getInventory(), store);
        h.assertTrue(p.containerMenu.stillValid(p), "server menu failed to open");
        return p;
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixLegacyImportKeepsBothNativeAddresses(GameTestHelper h) {
        var reg = h.getLevel().registryAccess();
        for (boolean barrel : new boolean[]{true, false}) {
            var s = place(h, COPPER, barrel);
            s.setItem(39, copper(3));
            s.setItem(42, copper(7));
            var legacy = s.saveWithoutMetadata(reg);
            h.assertTrue(legacy.contains("Items") && !legacy.contains(DATA), "changed unfitted save");
            s.loadWithComponents(legacy, reg);
            h.assertTrue(s.getContainerSize() == 45 && s.getItem(42).getCount() == 7 && s.fit(matrix(1)) == 1,
                    "legacy import or first fitting");
            var saved = s.saveWithoutMetadata(reg);
            h.assertTrue(saved.contains(DATA) && !saved.contains("Items") && !s.getUpdateTag(reg).contains(DATA),
                    "duplicate or client-visible stock");
            s.loadWithComponents(saved, reg);
            h.assertTrue(s.quantity(39) == 3 && s.quantity(42) == 7 && s.stock().matrixCount(0) == 1
                    && s.stock().total(copper(1)) == 10, "saved duplicate addresses were moved or lost");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixUnreadableDataStaysLockedAndRecoverable(GameTestHelper h) {
        var s = place(h, COPPER, true);
        var level = h.getLevel();
        var reg = level.registryAccess();
        s.setItem(3, copper(4));
        var legacy = s.saveWithoutMetadata(reg);
        s.fit(matrix(1));
        var good = s.saveWithoutMetadata(reg);
        var bad = good.copy();
        bad.getCompound(DATA).getList("Cells", Tag.TAG_COMPOUND).getCompound(0).putLong("Count", Long.MAX_VALUE);
        var conflict = good.copy();
        conflict.put("Items", legacy.get("Items").copy());
        for (var broken : new CompoundTag[]{bad, conflict}) {
            s.loadWithComponents(broken.copy(), reg);
            h.assertTrue(s.protectedStock() && s.stock() == null && s.getContainerSize() == 0
                    && !GalleryView.readable(s)
                    && s.fit(matrix(1)) == 0 && s.refund().isEmpty()
                    && StorageUpgrade.upgrade(level, s.getBlockPos(), IRON) == StorageUpgrade.Result.FAILED
                    && level.getCapability(Capabilities.ItemHandler.BLOCK, s.getBlockPos(), Direction.UP) == null,
                    "corrupt storage remained usable");
            s.clearContent();
            var saved = s.saveWithoutMetadata(reg);
            h.assertTrue(saved.get(DATA).equals(broken.get(DATA))
                    && java.util.Objects.equals(saved.get("Items"), broken.get("Items")), "lost recovery data");
        }
        s.loadWithComponents(good, reg);
        h.assertTrue(s.stock() != null && s.quantity(3) == 4 && GalleryView.readable(s)
                && GalleryView.inspect(s).getFirst().count() == 4, "clean restore failed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixLoadedKitChainKeepsStockAndMetadata(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean barrel : new boolean[]{true, false}) {
            var s = place(h, COPPER, barrel);
            var pos = s.getBlockPos();
            s.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                    .set(DataComponents.CUSTOM_NAME, Component.literal("Foundry")).build());
            s.setFinish(StorageFinish.ZINC);
            s.setItem(44, copper(63));
            h.assertTrue(s.fit(matrix(2)) == 2, "two paid fittings");
            for (int i = 0; i < 4; i++) s.stock().insert(copper(64), false);
            for (var tier = IRON; tier != null; tier = tier.next()) {
                var finish = tier == IRON ? StorageFinish.BRASS : null;
                h.assertTrue(StorageUpgrade.upgrade(level, pos, tier, finish) == StorageUpgrade.Result.UPGRADED,
                        "refused loaded kit " + tier);
                s = (TieredStorageEntity) level.getBlockEntity(pos);
                s.loadWithComponents(s.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
                h.assertTrue(s.tier() == tier && s.slots() == tier.slots() && s.finish() == finish
                        && s.getName().getString().equals("Foundry") && s.stock().matrixCount(0) == 2
                        && s.quantity(44) == 319 && s.stock().total(copper(1)) == 319
                        && s.quantity(tier.slots() - 1) == 0, "in-place conversion " + tier);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixDeclinedUpgradeAndInvalidatedMenu(GameTestHelper h) {
        var s = place(h, COPPER, false);
        s.setItem(0, copper(4));
        s.fit(matrix(1));
        var p = open(h, s);
        var menu = p.containerMenu;
        var level = h.getLevel();
        var at = s.getBlockPos();
        h.assertTrue(StorageUpgrade.upgrade(level, at, IRON) == StorageUpgrade.Result.IN_USE
                && StorageUpgrade.upgrade(level, at, NETHERITE) == StorageUpgrade.Result.WRONG_TIER
                && level.getBlockEntity(at) == s && s.quantity(0) == 4, "declined upgrade took stock");
        s.loadWithComponents(s.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(!menu.stillValid(p) && menu.getCarried().isEmpty() && s.quantity(0) == 4
                && s.stock().matrixCount(0) == 1, "stale menu survived replacement");
        p.closeContainer();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixRefundReservesSpaceBeforeGivingBackTheFitting(GameTestHelper h) {
        var s = place(h, COPPER, false);
        s.setItem(0, copper(1));
        h.assertTrue(s.fit(matrix(2)) == 2, "paid two matrices");
        var p = open(h, s);
        var inv = p.getInventory();
        var menu = p.containerMenu;
        var item = matrix(1).getItem();
        for (int i = 0; i < 36; i++) inv.setItem(i, copper(64));
        menu.clickMenuButton(p, TieredStorageMenu.EJECT);
        h.assertTrue(s.stock().matrixCount(0) == 2 && inv.countItem(item) == 0 && inv.countItem(Items.COPPER_INGOT) == 2304,
                "refund lost a fitting or displaced a stack");
        inv.setItem(12, ItemStack.EMPTY);
        menu.clickMenuButton(p, TieredStorageMenu.EJECT);
        menu.clickMenuButton(p, TieredStorageMenu.EJECT);
        h.assertTrue(inv.countItem(item) == 1 && s.stock().matrixCount(0) == 1 && s.quantity(0) == 1,
                "last fitting came out under load");
        var prior = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, s.getBlockPos(), Direction.DOWN);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
        menu.clickMenuButton(p, TieredStorageMenu.EJECT);
        h.assertTrue(s.stock() != null && s.quantity(0) == 1, "shifted into a full bag");
        inv.setItem(13, ItemStack.EMPTY);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
        menu.clickMenuButton(p, TieredStorageMenu.EJECT);
        h.assertTrue(inv.countItem(item) == 2 && inv.countItem(Items.COPPER_INGOT) == 34 * 64 + 1
                && !s.protectedStock() && s.getContainerSize() == 45 && p.containerMenu != menu
                && prior.insertItem(0, copper(1), false).getCount() == 1 && s.isEmpty(), "refund or old port");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixScrollSortAndClickAccountForHiddenUnits(GameTestHelper h) {
        var s = place(h, NETHERITE, true);
        var mark = copper(17);
        mark.set(DataComponents.CUSTOM_NAME, Component.literal("Foundry"));
        s.setItem(0, copper(64));
        s.setItem(65, copper(64));
        s.setItem(125, mark);
        s.fit(matrix(1));
        var p = open(h, s);
        var menu = (TieredStorageMenu) p.containerMenu;
        menu.find(p, "foundry");
        h.assertTrue(menu.firstRow() == 8 && menu.quantity(53) == 17 && menu.total(53) == 17, "last row missing");
        menu.find(p, "");
        menu.clickMenuButton(p, TieredStorageMenu.SCROLL);
        menu.clickMenuButton(p, TieredStorageMenu.SORT);
        h.assertTrue(menu.quantity(0) == 128 && menu.total(0) == 128 && s.quantity(1) == 17
                && menu.slots.getFirst().getItem().getCount() == 64, "sort lost stock or merged a variant");
        menu.clicked(0, 1, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().getCount() == 32 && s.quantity(0) == 96, "right click took hidden items");
        menu.clicked(2, 0, ClickType.PICKUP, p);
        h.assertTrue(s.quantity(2) == 0 && menu.getCarried().getCount() == 32, "address bypassed matching room");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(menu.getCarried().isEmpty() && s.quantity(0) == 64 && p.getInventory().countItem(Items.COPPER_INGOT) == 64
                && ItemStack.matches(s.display(1), mark), "one shift-click drained more than an ordinary stack");
        p.closeContainer();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixFittedStoresRefuseBreakingAndContraptions(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean barrel : new boolean[]{true, false}) {
            var s = place(h, COPPER, barrel);
            var pos = s.getBlockPos();
            var state = s.getBlockState();
            if (barrel) s.setItem(0, copper(64));
            s.fit(matrix(1));
            var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "MatrixBreaker"));
            player.getAbilities().instabuild = true;
            h.assertTrue(!BlockMovementChecks.isMovementAllowed(state, level, pos)
                    && !state.canEntityDestroy(level, pos, player)
                    && !state.onDestroyedByPlayer(level, pos, player, true, Fluids.EMPTY.defaultFluidState()),
                    "protected store could be lifted or broken");
            var drops = new ArrayList<ItemStack>();
            BlockHelper.destroyBlockAs(level, pos, null, new ItemStack(Items.DIAMOND_AXE), 1, drops::add);
            h.assertTrue(drops.isEmpty() && level.getBlockEntity(pos) == s && s.stock().matrixCount(0) == 1
                    && s.quantity(0) == (barrel ? 64 : 0), "Create harvested protected storage");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_use")
    public static void matrixFullDepthReaderAndComparator(GameTestHelper h) {
        var s = place(h, COPPER, true);
        h.assertTrue(s.fit(matrix(1)) == 1 && s.signal() == 0, "wrong empty signal");
        for (int i = 0; i < 10; i++) s.stock().insert(copper(64), false);
        s.stock().insert(copper(1), false);
        var bays = GalleryView.inspect(s);
        h.assertTrue(bays.size() == 1 && bays.getFirst().count() == 641 && s.signal() == 1,
                "gallery or comparator read visible stacks only");
        for (int i = 10; i < 225; i++) s.stock().insert(copper(64), false);
        h.assertTrue(s.stock().total(copper(1)) == 14_400 && s.signal() == 15, "full depth signal");
        wideMenuCounts(h);
        h.succeed();
    }

    /** A full store crosses 32 bits. Reproduce the signed shorts used by vanilla menu updates. */
    private static void wideMenuCounts(GameTestHelper h) {
        var s = place(h, NETHERITE, false);
        var reg = h.getLevel().registryAccess();
        for (int i = 0; i < s.slots(); i++) s.setItem(i, copper(1));
        for (int grade = 0; grade < 9; grade++) {
            int sockets = StorageMatrixItem.sockets(grade);
            h.assertTrue(s.fit(new ItemStack(ProjectTableContent.MATRICES.get(grade).get(), sockets)) == sockets,
                    "maximum menu grade " + grade);
        }
        int capacity = 64 * 16_126_385;
        long total = 126L * capacity;
        var saved = s.saveWithoutMetadata(reg);
        var cells = saved.getCompound(DATA).getList("Cells", Tag.TAG_COMPOUND);
        for (int i = 0; i < cells.size(); i++) cells.getCompound(i).putLong("Count", capacity);
        s.loadWithComponents(saved, reg);
        var player = open(h, s);
        var server = (TieredStorageMenu) player.containerMenu;
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), reg);
        buf.writeVarInt(s.slots());
        var client = new TieredStorageMenu(1, player.getInventory(), buf);
        buf.release();
        server.setSynchronizer(new ContainerSynchronizer() {
            public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> slots, ItemStack held, int[] data) {
                for (int i = 0; i < data.length; i++) client.setData(i, (short) data[i]);
            }
            public void sendDataChange(AbstractContainerMenu menu, int id, int value) { client.setData(id, (short) value); }
            public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {}
            public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {}
        });
        server.sendAllDataToRemote();
        h.assertTrue(client.depth() == 16_126_385 && client.quantity(53) == capacity
                && client.total(53) == total && s.signal() == 15, "full client totals truncated");
        server.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(ItemStack.matches(server.getCarried(), copper(64)) && client.quantity(0) == capacity - 64
                && client.total(53) == total - 64 && s.signal() == 14, "hidden high-count change lost");
        server.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(server.getCarried().isEmpty() && client.total(53) == total, "wide count did not recover");
        player.closeContainer();
    }
}
