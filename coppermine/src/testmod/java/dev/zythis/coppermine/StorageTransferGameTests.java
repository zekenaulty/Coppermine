package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Packed storage moves real counted supplies; grids, jobs, paid fittings and companion custody stay put. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StorageTransferGameTests {
    /** Keep native close/return behavior while replacing the absent network transport. */
    private static void localConnection(ServerPlayer player) {
        var wire = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
        };
    }

    private static ProjectTableEntity detached(GameTestHelper h) {
        var table = new ProjectTableEntity(BlockPos.ZERO, ProjectTableContent.BLOCK.get().defaultBlockState());
        table.setLevel(h.getLevel());
        return table;
    }

    private static void counted(ProjectTableEntity table, int ordinal, ItemStack type, int amount) {
        var types = new ItemStack[ProjectTableEntity.GRID + table.drawerSlots()];
        var counts = new int[types.length];
        types[ProjectTableEntity.GRID + ordinal] = amount == 0 ? ItemStack.EMPTY : type.copyWithCount(1);
        counts[ProjectTableEntity.GRID + ordinal] = amount;
        table.commitCounted(types, counts, null);
    }

    private static void deepen(ProjectTableEntity table) {
        for (var matrix : ProjectTableContent.MATRICES)
            table.feedMatrices(new ItemStack(matrix.get(), StorageMatrixItem.sockets(matrix.get().tier)));
    }

    private static ItemStack packed(GameTestHelper h, ProjectTableEntity table) {
        var item = new ItemStack(ProjectTableContent.ITEM.get());
        table.saveToItem(item, h.getLevel().registryAccess());
        return item;
    }

    private static ProjectTableEntity unpack(GameTestHelper h, ItemStack item) {
        var table = detached(h);
        var data = item.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data != null) data.loadInto(table, h.getLevel().registryAccess());
        table.applyComponentsFromItemStack(item);
        return table;
    }

    private static ItemStack belt(ServerPlayer player, Item item, int quantity) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data = BeltContent.read(belt);
        data.putBoolean("Pickup", true);
        var stock = BeltContent.storage(data, player.registryAccess());
        if (quantity > 0) {
            var left = BeltContent.insert(stock, new ItemStack(item, quantity));
            if (!left.isEmpty()) throw new IllegalStateException("Fixture belt was full");
        }
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        return belt;
    }

    private static long beltCount(ServerPlayer player, ItemStack belt, Item item) {
        return BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(item);
    }

    private static CompanionGolem companion(GameTestHelper h, ServerPlayer owner) {
        var golem = CompanionContent.TYPE.get().create(h.getLevel());
        if (golem == null) throw new IllegalStateException("Missing companion type");
        golem.moveTo(owner.getX(), owner.getY(), owner.getZ(), 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        return golem;
    }

    private static CompanionWorkshop unpackCompanion(GameTestHelper h, ItemStack packed) {
        var body = CompanionContent.TYPE.get().create(h.getLevel());
        if (body == null) throw new IllegalStateException("Missing companion type");
        body.workshop().load(packed.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound("Workshop"));
        return body.workshop();
    }

    private static long companionCount(CompanionWorkshop kit, Item item) {
        long count = kit.table() == null ? 0 : kit.table().physicalSupplyType(item);
        for (int i = 0; i < kit.cargoSlots(); i++) {
            var stack = kit.cargo.getStackInSlot(i);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void bulkDirectionsPreserveExactGroupsAndPackedWorkshopState(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var donor = detached(h);
        donor.installDrawer(false);
        donor.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        donor.setItem(0, new ItemStack(Items.OAK_PLANKS, 2));
        donor.setPinned(true);
        deepen(donor);
        deepen(bench.table);
        var named = ProjectTableGameTests.marked(Items.COPPER_INGOT, "Western seam", 1);
        counted(donor, 35, named, 1_000_000_000);
        counted(donor, 0, new ItemStack(Items.COPPER_INGOT), 17);
        var item = packed(h, donor);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Travelling workshop"));
        var port = StorageTransfer.table(bench.table);

        var imported = StorageTransfer.transfer(bench.p, port, item, StorageTransfer.Mode.IMPORT);
        var empty = unpack(h, item);
        h.assertTrue(imported.moved() == 1_000_000_017L
                && bench.table.physicalSupply(named) == 1_000_000_000L
                && bench.table.physicalSupply(new ItemStack(Items.COPPER_INGOT)) == 17
                && empty.physicalSupplyType(Items.COPPER_INGOT) == 0,
                "bulk import clipped the count, confused components or retained duplicated supply");
        h.assertTrue(empty.isPinned() && empty.getItem(0).getCount() == 2
                && empty.hasModule(StationModule.TOOLMAKING) && empty.drawerSlots() == 54
                && empty.stacksPerSlot() == donor.stacksPerSlot()
                && item.getHoverName().getString().equals("Travelling workshop"),
                "import changed the packed grid, pin, fitting, depth or custom name");

        var exported = StorageTransfer.transfer(bench.p, port, item, StorageTransfer.Mode.EXPORT);
        var restored = unpack(h, item);
        h.assertTrue(exported.moved() == 1_000_000_017L && bench.table.physicalSupplyType(Items.COPPER_INGOT) == 0
                && restored.physicalSupply(named) == 1_000_000_000L
                && restored.physicalSupply(new ItemStack(Items.COPPER_INGOT)) == 17,
                "bulk export did not reverse the exact paid quantities");
        h.assertTrue(item.getCount() == 1 && restored.getItem(0).getCount() == 2 && restored.isPinned(),
                "export consumed the carrier or its crafting ingredients");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void partialCapacityLeavesEveryUnmovedOrNestedItemInItsSource(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var key = ProjectTableGameTests.marked(Items.COBBLESTONE, "Keep components", 1);
        counted(bench.table, 0, key, bench.table.capacity(key) - 3);
        for (int i = 1; i < bench.table.drawerSlots(); i++)
            counted(bench.table, i, ProjectTableGameTests.marked(Items.DIRT, "Occupied " + i, 1), 1);
        var donor = detached(h);
        counted(donor, 0, key, 130);
        counted(donor, 1, new ItemStack(Items.EMERALD), 12);
        var nested = belt(bench.p, Items.OBSIDIAN, 9);
        counted(donor, 2, nested, 1);
        var item = packed(h, donor);
        var result = StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), item, StorageTransfer.Mode.IMPORT);
        var left = unpack(h, item);
        h.assertTrue(result.moved() == 3 && bench.table.physicalSupply(key) == bench.table.capacity(key)
                && left.physicalSupply(key) == 127 && left.physicalSupplyType(Items.EMERALD) == 12
                && left.physicalSupply(nested) == 1,
                "partial import discarded overflow, overfilled a group or moved a nested carrier");
        var snapshot = item.copy();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), item, StorageTransfer.Mode.IMPORT).moved() == 0
                && ItemStack.matches(snapshot, item), "repeating a blocked transfer changed the carrier");
        counted(bench.table, 1, ItemStack.EMPTY, 0);
        counted(bench.table, 2, ItemStack.EMPTY, 0);
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), item, StorageTransfer.Mode.IMPORT).moved() == 12
                && bench.table.physicalSupplyType(Items.EMERALD) == 12
                && bench.table.physicalSupply(nested) == 0 && unpack(h, item).physicalSupply(nested) == 1,
                "free space let nested storage through or blocked ordinary remaining supply");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void refineryBeltAndCompanionCarriersKeepTheirPaidNonStockState(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var port = StorageTransfer.table(bench.table);
        var plant = new AdvancedRefineryEntity(BlockPos.ZERO, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        plant.setLevel(h.getLevel());
        counted(plant.table(), 0, new ItemStack(Items.IRON_INGOT), 129);
        plant.table().setItem(0, new ItemStack(Items.OAK_LOG, 2));
        plant.trayIn.setStackInSlot(0, new ItemStack(Items.RAW_IRON, 5));
        plant.trayOut.setStackInSlot(0, new ItemStack(Items.BRICK, 3));
        plant.meshes.setStackInSlot(0, RefineryMesh.FIBER.sample());
        var refinery = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        plant.saveToItem(refinery, bench.p.registryAccess());
        h.assertTrue(StorageTransfer.transfer(bench.p, port, refinery, StorageTransfer.Mode.IMPORT).moved() == 129,
                "refinery carrier did not expose exactly its drawer stock");
        var restored = new AdvancedRefineryEntity(BlockPos.ZERO, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        restored.setLevel(h.getLevel());
        var refineryData = refinery.get(DataComponents.BLOCK_ENTITY_DATA);
        if (refineryData != null) refineryData.loadInto(restored, bench.p.registryAccess());
        restored.applyComponentsFromItemStack(refinery);
        h.assertTrue(restored.table().physicalSupplyType(Items.IRON_INGOT) == 0
                && restored.table().getItem(0).getCount() == 2
                && restored.trayIn.getStackInSlot(0).getCount() == 5
                && restored.trayOut.getStackInSlot(0).getCount() == 3
                && RefineryMesh.of(restored.meshes.getStackInSlot(0)) == RefineryMesh.FIBER,
                "refinery transfer moved its grid, smelting trays or mesh");
        h.assertTrue(StorageTransfer.transfer(bench.p, port, refinery, StorageTransfer.Mode.EXPORT).moved() == 129,
                "refinery carrier could not receive its supply back");

        var belt = belt(bench.p, Items.GOLD_INGOT, 37);
        var beltId = BeltContent.identify(belt);
        h.assertTrue(StorageTransfer.transfer(bench.p, port, belt, StorageTransfer.Mode.IMPORT).moved() == 37
                && beltCount(bench.p, belt, Items.GOLD_INGOT) == 0,
                "belt carrier did not transfer its one stored group");
        h.assertTrue(StorageTransfer.transfer(bench.p, port, belt, StorageTransfer.Mode.EXPORT).moved() == 37
                && beltCount(bench.p, belt, Items.GOLD_INGOT) == 37
                && BeltContent.identify(belt).equals(beltId) && BeltContent.read(belt).getBoolean("Pickup"),
                "belt round trip changed identity, settings or supply");

        var golem = companion(h, bench.p);
        golem.setCustomName(Component.literal("Porter"));
        var kit = golem.workshop();
        kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        kit.fit(OmniToolGameTests.fresh(), false);
        kit.cargo.setStackInSlot(0, new ItemStack(Items.BREAD, 7));
        counted(kit.table(), 0, new ItemStack(Items.DIAMOND), 11);
        var body = CompanionRecovery.pack(h.getLevel(), golem);
        var identity = body.get(DataComponents.CUSTOM_DATA).copyTag();
        h.assertTrue(StorageTransfer.transfer(bench.p, port, body, StorageTransfer.Mode.IMPORT).moved() == 18,
                "companion carrier did not expose cargo and workshop stock together");
        var emptyKit = unpackCompanion(h, body);
        h.assertTrue(companionCount(emptyKit, Items.BREAD) == 0 && companionCount(emptyKit, Items.DIAMOND) == 0
                && ItemStack.matches(emptyKit.tool(), kit.tool()), "companion import touched its fitted tool or retained supply");
        h.assertTrue(StorageTransfer.transfer(bench.p, port, body, StorageTransfer.Mode.EXPORT).moved() == 18,
                "companion carrier refused returned ordinary supply");
        var saved = body.get(DataComponents.CUSTOM_DATA).copyTag();
        var finalKit = unpackCompanion(h, body);
        h.assertTrue(companionCount(finalKit, Items.BREAD) == 7 && companionCount(finalKit, Items.DIAMOND) == 11
                && saved.getUUID(CompanionRecovery.BOND).equals(identity.getUUID(CompanionRecovery.BOND))
                && saved.getUUID(CompanionRecovery.TICKET).equals(identity.getUUID(CompanionRecovery.TICKET))
                && saved.getUUID("Operator").equals(identity.getUUID("Operator"))
                && CompanionRecovery.mayDeploy(bench.p, body), "companion transfer changed its supply or owner/recovery identity");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void lockedForeignAndStaleCarriersCannotTransfer(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var donor = detached(h);
        counted(donor, 0, new ItemStack(Items.DIAMOND), 23);
        var item = packed(h, donor);
        item.set(DataComponents.LOCK, new LockCode("Port key"));
        var locked = item.copy();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), item, StorageTransfer.Mode.IMPORT).moved() == 0
                && ItemStack.matches(locked, item) && bench.table.physicalSupplyType(Items.DIAMOND) == 0,
                "a locked carrier was opened without its key");
        bench.p.setItemInHand(InteractionHand.MAIN_HAND, ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK, "Port key", 1));
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), item, StorageTransfer.Mode.IMPORT).moved() == 23
                && item.get(DataComponents.LOCK).equals(locked.get(DataComponents.LOCK)), "valid key failed or the transfer erased the lock");

        var stranger = bench.viewer("ForeignPorter");
        var golem = companion(h, stranger);
        golem.workshop().cargo.setStackInSlot(0, new ItemStack(Items.EMERALD, 19));
        var body = CompanionRecovery.pack(h.getLevel(), golem);
        var untouched = body.copy();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), body, StorageTransfer.Mode.IMPORT).moved() == 0
                && ItemStack.matches(body, untouched), "a different owner emptied a packed companion");
        golem.deploy(stranger, body);
        CompanionRecovery.deployed(h.getLevel(), golem);
        var renewed = CompanionRecovery.pack(h.getLevel(), golem);
        h.assertTrue(!CompanionRecovery.mayDeploy(stranger, body) && CompanionRecovery.mayDeploy(stranger, renewed),
                "fixture did not revoke the old companion ticket");
        h.assertTrue(StorageTransfer.transfer(stranger, StorageTransfer.table(bench.table), body, StorageTransfer.Mode.IMPORT).moved() == 0
                && ItemStack.matches(body, untouched), "an obsolete packed companion drained duplicated cargo");
        h.succeed();
    }

    private static void placeInDock(GameTestHelper h, AbstractContainerMenu menu, ServerPlayer player, ItemStack carrier) {
        var dock = ((StorageTransferMenu) menu).transferDock();
        menu.setCarried(carrier);
        menu.clicked(dock.slotIndex(), 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && menu.getSlot(dock.slotIndex()).getItem().getCount() == 1,
                "the native transfer slot did not accept one eligible carrier");
    }

    private static void directions(GameTestHelper h, ServerPlayer player, AbstractContainerMenu menu,
                                   java.util.function.LongSupplier stored) {
        player.containerMenu = menu;
        menu.broadcastChanges();
        var dock = ((StorageTransferMenu) menu).transferDock();
        if (menu instanceof StationPlayerMenu station) {
            var panel = station.playerInventory();
            h.assertTrue(dock.slot().x == panel.layout().mainWidth() + 10 && dock.slot().y == 22
                    && dock.slot().x == panel.equipmentSlots().getFirst().slot().x,
                    "transfer slot escaped its card or shifted out of the worn gear column in " + menu.getClass().getSimpleName());
        }
        h.assertTrue(dock.available() && !dock.exporting(), "a new eligible menu did not default to Import");
        placeInDock(h, menu, player, belt(player, Items.COBBLESTONE, 7));
        h.assertTrue(stored.getAsLong() == 0, "inserting the carrier silently started a transfer");
        h.assertTrue(menu.clickMenuButton(player, TransferDock.TRANSFER) && stored.getAsLong() == 7
                && dock.moved() == 7 && beltCount(player, menu.getSlot(dock.slotIndex()).getItem(), Items.COBBLESTONE) == 0,
                "native Import did not move exactly the carrier's seven units");
        h.assertTrue(menu.clickMenuButton(player, TransferDock.TOGGLE_DIRECTION) && dock.exporting(),
                "native direction control did not select Export");
        h.assertTrue(menu.clickMenuButton(player, TransferDock.TRANSFER) && stored.getAsLong() == 0
                && beltCount(player, menu.getSlot(dock.slotIndex()).getItem(), Items.COBBLESTONE) == 7,
                "native Export did not send the seven units back into the carrier");
        menu.removed(player);
        player.containerMenu = player.inventoryMenu;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void allSixStorageMenusDefaultToImportAndRequireAnExplicitTransfer(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        localConnection(player);
        directions(h, player, bench.open(player), () -> bench.table.physicalSupplyType(Items.COBBLESTONE));

        var refineryAt = bench.at.east(2);
        h.getLevel().setBlockAndUpdate(refineryAt, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(refineryAt);
        player.setPos(refineryAt.getX() + .5, refineryAt.getY(), refineryAt.getZ() + 1.5);
        directions(h, player, new AdvancedRefineryMenu(3, player.getInventory(), refinery),
                () -> refinery.table().physicalSupplyType(Items.COBBLESTONE));

        var hostBelt = belt(player, Items.COBBLESTONE, 0);
        player.setItemInHand(InteractionHand.OFF_HAND, hostBelt);
        directions(h, player, new BeltMenu(4, player.getInventory(), BeltContent.identify(hostBelt), InteractionHand.OFF_HAND, null),
                () -> beltCount(player, hostBelt, Items.COBBLESTONE));

        var golem = companion(h, player);
        golem.workshop().fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        directions(h, player, new CompanionMenu(5, player.getInventory(), golem),
                () -> companionCount(golem.workshop(), Items.COBBLESTONE));

        var artisanAt = bench.at.west(2);
        h.getLevel().setBlockAndUpdate(artisanAt, ArtisanGolemContent.BLOCK.get().defaultBlockState());
        var artisan = (ArtisanGolemEntity) h.getLevel().getBlockEntity(artisanAt);
        player.setPos(artisanAt.getX() + .5, artisanAt.getY(), artisanAt.getZ() + 1.5);
        directions(h, player, new ArtisanGolemMenu(6, player.getInventory(), artisan),
                () -> artisan.buffer().physicalSupplyType(Items.COBBLESTONE));

        var quarryAt = bench.at.south(2);
        h.getLevel().setBlockAndUpdate(quarryAt, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        var quarry = (QuarryRefineryEntity) h.getLevel().getBlockEntity(quarryAt);
        player.setPos(quarryAt.getX() + .5, quarryAt.getY(), quarryAt.getZ() + 1.5);
        directions(h, player, new QuarryOrderMenu(7, player.getInventory(), quarry),
                () -> quarry.itemPort(Direction.UP).getStackInSlot(0).getCount());
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void closingDockReturnsItsCarrierOnceEvenWhenInventoryIsFull(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        localConnection(bench.p);
        var donor = detached(h);
        counted(donor, 0, new ItemStack(Items.GOLD_INGOT), 83);
        var carrier = packed(h, donor);
        var first = bench.open(bench.p);
        placeInDock(h, first, bench.p, carrier.copy());
        first.removed(bench.p);
        first.removed(bench.p);
        long returned = bench.p.getInventory().items.stream().filter(s -> ItemStack.matches(s, carrier)).count();
        h.assertTrue(returned == 1 && first.getSlot(first.transferDock().slotIndex()).getItem().isEmpty(),
                "closing duplicated or retained the docked carrier");

        bench.p.getInventory().clearContent();
        var second = bench.open(bench.p);
        placeInDock(h, second, bench.p, carrier.copy());
        for (int i = 0; i < 36; i++) bench.p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        second.removed(bench.p);
        second.removed(bench.p);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(bench.at).inflate(5),
                e -> ItemStack.matches(e.getItem(), carrier));
        h.assertTrue(drops.size() == 1 && unpack(h, drops.getFirst().getItem()).physicalSupplyType(Items.GOLD_INGOT) == 83,
                "full inventory lost or duplicated the returned carrier's exact contents");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void forgedStaleAndSelfTransfersCannotChangeEitherInventory(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = bench.open(bench.p);
        var dock = menu.transferDock();
        h.assertTrue(!menu.getSlot(dock.slotIndex()).mayPlace(new ItemStack(Items.STONE))
                && !menu.getSlot(dock.slotIndex()).mayPlace(new ItemStack(Items.CHEST)),
                "dock admitted unsupported item families");
        var plainBelt = new ItemStack(BeltContent.BELT.get());
        h.assertTrue(!StorageTransfer.accepts(plainBelt), "a belt without paid storage was accepted");
        var source = belt(bench.p, Items.IRON_INGOT, 17);
        placeInDock(h, menu, bench.p, source);
        var before = menu.getSlot(dock.slotIndex()).getItem().copy();
        bench.p.containerMenu = bench.p.inventoryMenu;
        h.assertTrue(!menu.clickMenuButton(bench.p, TransferDock.TRANSFER)
                && !menu.clickMenuButton(bench.p, TransferDock.TOGGLE_DIRECTION)
                && ItemStack.matches(before, menu.getSlot(dock.slotIndex()).getItem())
                && bench.table.physicalSupplyType(Items.IRON_INGOT) == 0,
                "a stale menu accepted forged transfer controls");
        var other = bench.viewer("OtherViewer");
        other.containerMenu = menu;
        h.assertTrue(!menu.clickMenuButton(other, TransferDock.TRANSFER)
                && ItemStack.matches(before, menu.getSlot(dock.slotIndex()).getItem()),
                "another viewer used this player's dock");
        bench.p.containerMenu = menu;
        menu.removed(bench.p);

        var host = belt(bench.p, Items.DIAMOND, 31);
        bench.p.setItemInHand(InteractionHand.OFF_HAND, host);
        var sameIdentity = host.copy();
        var original = host.copy();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.belt(bench.p, host), sameIdentity,
                StorageTransfer.Mode.EXPORT).moved() == 0
                && ItemStack.matches(host, original) && ItemStack.matches(sameIdentity, original),
                "a belt transferred into another representation of itself");
        var wrongCount = belt(bench.p, Items.COPPER_INGOT, 5);
        wrongCount.setCount(2);
        var wrongBefore = wrongCount.copy();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), wrongCount,
                StorageTransfer.Mode.IMPORT).moved() == 0 && ItemStack.matches(wrongBefore, wrongCount),
                "a forged stack of filled carriers transferred duplicated storage");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void appendedDockPreservesShiftClickRangesAndCannotActAsAClientMirror(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        localConnection(bench.p);
        var menu = bench.open(bench.p);
        var dock = menu.transferDock();
        var carrier = belt(bench.p, Items.COPPER_INGOT, 29);
        bench.p.getInventory().setItem(9, carrier.copy());
        menu.clicked(37, 0, ClickType.QUICK_MOVE, bench.p);
        h.assertTrue(dock.items().isEmpty() && bench.p.getInventory().getItem(9).isEmpty()
                && bench.table.physicalSupply(carrier) == 1, "loaded belt did not reach ordinary storage intact");
        for (int i = ProjectTableEntity.GRID; i < bench.table.getContainerSize(); i++) {
            if (ItemStack.isSameItemSameComponents(bench.table.drawerPreview(i), carrier)) {
                menu.setCarried(bench.table.withdrawDrawer(i, 1, false));
                break;
            }
        }
        menu.clicked(dock.slotIndex(), 0, ClickType.PICKUP, bench.p);
        h.assertTrue(ItemStack.matches(dock.slot().getItem(),carrier), "manual docking failed");
        bench.p.getInventory().setItem(9, new ItemStack(Items.COBBLESTONE, 64));
        menu.clicked(37, 0, ClickType.QUICK_MOVE, bench.p);
        h.assertTrue(bench.table.physicalSupplyType(Items.COBBLESTONE) == 64
                && bench.p.getInventory().getItem(9).isEmpty()
                && ItemStack.matches(menu.getSlot(dock.slotIndex()).getItem(), carrier),
                "ordinary shift-click stock entered the appended dock or stopped using the normal drawer");

        for (int i = 0; i < 36; i++) bench.p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        menu.clicked(dock.slotIndex(), 0, ClickType.QUICK_MOVE, bench.p);
        h.assertTrue(ItemStack.matches(menu.getSlot(dock.slotIndex()).getItem(), carrier)
                && bench.table.physicalSupplyType(BeltContent.BELT.get()) == 0,
                "dock withdrawal overflowed a full backpack into another menu slot");
        bench.p.getInventory().setItem(29, ItemStack.EMPTY);
        menu.clicked(dock.slotIndex(), 0, ClickType.QUICK_MOVE, bench.p);
        h.assertTrue(menu.getSlot(dock.slotIndex()).getItem().isEmpty()
                && ItemStack.matches(bench.p.getInventory().getItem(29), carrier),
                "dock withdrawal did not use the actual free player slot exactly once");

        var wire = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), bench.p.registryAccess());
        wire.writeBlockPos(bench.at);
        var mirror = new ProjectTableMenu(12, bench.p.getInventory(), wire);
        bench.p.containerMenu = mirror;
        mirror.getSlot(mirror.transferDock().slotIndex()).set(carrier.copy());
        h.assertTrue(!mirror.clickMenuButton(bench.p, TransferDock.TRANSFER)
                && !mirror.clickMenuButton(bench.p, TransferDock.TOGGLE_DIRECTION)
                && ItemStack.matches(mirror.getSlot(mirror.transferDock().slotIndex()).getItem(), carrier)
                && bench.table.physicalSupplyType(Items.COPPER_INGOT) == 0,
                "a client-only inventory mirror executed authoritative transfer work");
        wire.release();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void quarryAndArtisanMoveOnlyAvailableSuppliesOutsidePaidWork(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var quarry = new QuarryRefineryEntity(BlockPos.ZERO, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        quarry.setLevel(h.getLevel());
        var module = new CompoundTag();
        module.put("Mesh", RefineryMesh.COPPER.sample().save(bench.p.registryAccess()));
        module.putInt("Order", QuarryRefineryEntity.GRAVEL);
        var finished = NonNullList.withSize(9, ItemStack.EMPTY);
        finished.set(0, new ItemStack(Items.FLINT, 9));
        ContainerHelper.saveAllItems(module, finished, bench.p.registryAccess());
        var first = new CompoundTag();
        first.put("Waiting", new ItemStack(Items.COBBLESTONE, 13).save(bench.p.registryAccess()));
        first.put("Working", new ItemStack(Items.COBBLESTONE).save(bench.p.registryAccess()));
        first.putString("Recipe", "create:milling/cobblestone");
        first.putInt("Duration", 80);
        first.putFloat("Remaining", 37);
        module.put("Stage0", first);
        var middle = new CompoundTag();
        middle.put("Waiting", new ItemStack(Items.SAND, 4).save(bench.p.registryAccess()));
        middle.putInt("WaitingOrder", QuarryRefineryEntity.GRAVEL);
        module.put("Stage1", middle);
        var last = new CompoundTag();
        last.putBoolean("Rolled", true);
        var pending = new ListTag();
        var product = new CompoundTag();
        product.put("Stack", new ItemStack(Items.CLAY_BALL, 2).save(bench.p.registryAccess()));
        pending.add(product);
        last.put("Products", pending);
        module.put("Stage2", last);
        quarry.readModule(module, bench.p.registryAccess());
        var carrier = new ItemStack(RefinerContent.QUARRY_REFINERY.get().asItem());
        quarry.saveToItem(carrier, bench.p.registryAccess());
        var before = carrier.get(FanModuleContent.CARGO.get()).copyTag();
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), carrier,
                StorageTransfer.Mode.IMPORT).moved() == 22,
                "quarry carrier did not limit imports to waiting inlet and finished discharge");
        var after = carrier.get(FanModuleContent.CARGO.get()).copyTag();
        var initialWork = before.getCompound("Stage0").copy();
        initialWork.remove("Waiting");
        h.assertTrue(after.getCompound("Stage0").equals(initialWork)
                && after.getCompound("Stage1").equals(before.getCompound("Stage1"))
                && after.getCompound("Stage2").equals(before.getCompound("Stage2"))
                && after.getCompound("Mesh").equals(before.getCompound("Mesh"))
                && after.getInt("Order") == QuarryRefineryEntity.GRAVEL,
                "quarry transfer touched work timers, intermediate stock, paid rolls, mesh or order");
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), carrier,
                StorageTransfer.Mode.EXPORT).moved() == 13
                && bench.table.physicalSupplyType(Items.FLINT) == 9,
                "quarry export accepted a non-cobblestone item or changed output stock");

        var artisan = new ArtisanGolemEntity(BlockPos.ZERO, ArtisanGolemContent.BLOCK.get().defaultBlockState());
        artisan.setLevel(h.getLevel());
        counted(artisan.buffer(), 0, new ItemStack(Items.REDSTONE), 67);
        artisan.tool.setStackInSlot(0, OmniToolGameTests.fresh());
        var artisanItem = new ItemStack(ArtisanGolemContent.ITEM.get());
        artisan.saveToItem(artisanItem, bench.p.registryAccess());
        var cargo = artisanItem.get(FanModuleContent.CARGO.get()).copyTag();
        cargo.putBoolean("ArtisanCommitted", true);
        cargo.put("ArtisanTarget", new ItemStack(Items.GOLD_INGOT).save(bench.p.registryAccess()));
        cargo.putFloat("Remaining", 29);
        cargo.putFloat("Total", 40);
        var outputs = new ListTag();
        outputs.add(new ItemStack(Items.GOLD_INGOT, 3).save(bench.p.registryAccess()));
        cargo.put("ArtisanProducts", outputs);
        artisanItem.set(FanModuleContent.CARGO.get(), CustomData.of(cargo));
        var original = cargo.copy();
        original.remove("Buffer");
        h.assertTrue(StorageTransfer.transfer(bench.p, StorageTransfer.table(bench.table), artisanItem,
                StorageTransfer.Mode.IMPORT).moved() == 67,
                "Artisan carrier did not expose its general buffer stock");
        var changed = artisanItem.get(FanModuleContent.CARGO.get()).copyTag();
        changed.remove("Buffer");
        h.assertTrue(changed.equals(original) && bench.table.physicalSupplyType(Items.GOLD_INGOT) == 0,
                "Artisan transfer moved a fitted tool, active workpiece or paid undelivered output");
        h.succeed();
    }
}
