package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * One deliberate, server-thread exchange between an open store and a single packed store item.
 * Planning uses representative items and exact quantities; even a billion-item drawer needs one edit.
 * Only named inventory fields are written. Recipes, grids, installed equipment and paid jobs stay put.
 */
public final class StorageTransfer {
    public enum Mode { IMPORT, EXPORT }
    public enum Status { MOVED, EMPTY, FULL, UNSUPPORTED, DENIED }
    public record Result(long moved, Status status) {}

    /** A live store. Its access and identity are checked again for every attempted exchange. */
    public static final class Port {
        private final Predicate<ServerPlayer> allowed;
        private final BiPredicate<ServerPlayer, ItemStack> self;
        private final Function<ServerPlayer, Endpoint> snapshot;

        private Port(Predicate<ServerPlayer> allowed, BiPredicate<ServerPlayer, ItemStack> self,
                Function<ServerPlayer, Endpoint> snapshot) {
            this.allowed = allowed;
            this.self = self;
            this.snapshot = snapshot;
        }
    }

    private StorageTransfer() {}

    /** Client-safe structural eligibility; a stack can be split into the dock's single item slot. */
    public static boolean accepts(ItemStack item) {
        if (item.isEmpty()) return false;
        return item.is(ProjectTableContent.ITEM.get()) || item.is(AdvancedWorksContent.REFINERY_ITEM.get())
            || item.is(RefinerContent.QUARRY_REFINERY.get().asItem()) || item.is(CompanionContent.COMPANION.get())
            || item.is(ArtisanGolemContent.ITEM.get())
            || item.is(BeltContent.BELT.get()) && BeltContent.pages(BeltContent.read(item)) > 0;
    }

    /** Empty workshop blocks are ordinary supplies. A carrier can still be placed in the dock deliberately. */
    public static boolean shouldAutoDock(ItemStack item) {
        return accepts(item) && !transferable(item);
    }

    /** A golem is carried intact when shift-clicking into belt storage. Explicit docking still works. */
    static boolean shouldAutoDock(ItemStack item, boolean intoBelt) {
        return !(intoBelt && (item.is(CompanionContent.COMPANION.get()) || item.getItem() instanceof GolemBlockItem)) && shouldAutoDock(item);
    }

    /** Does not move anything or decode the full counted stock. The actual exchange requires count one. */
    public static boolean canDock(ServerPlayer player, Port host, ItemStack item) {
        return player != null && player.isAlive() && !player.isSpectator() && host != null && accepts(item)
            && host.allowed.test(player) && !host.self.test(player, item) && carrierAllowed(player, item);
    }

    public static Port table(ProjectTableEntity table) {
        return new Port(player -> tableAccess(player, table),
            (player, item) -> sameTableOwner(table, item),
            player -> tableEndpoint(table));
    }

    public static Port belt(ServerPlayer owner, ItemStack belt) {
        return new Port(player -> player == owner && heldOrWorn(player, belt) && accepts(belt)
                && carrierAllowed(player, belt),
            (player, item) -> sameBelt(belt, item), player -> beltEndpoint(player, belt));
    }

    public static Port companion(CompanionGolem golem) {
        return new Port(player -> golem != null && golem.canUseWorkshop(player)
                && (golem.workshop().table() == null || tableUnlocked(player, golem.workshop().table())),
            (player, item) -> sameCompanion(golem, item), player -> companionEndpoint(golem));
    }

    public static Port artisan(ArtisanGolemEntity golem) {
        return new Port(player -> (golem.beltMounted()?golem.dockValid(player):worldAccess(player,golem)) && tableUnlocked(player, golem.buffer())
                && artisanOwnerAllows(player, golem),
            (player, item) -> sameBelt(golem.buffer().portableBelt(),item)
                || item.is(ArtisanGolemContent.ITEM.get()) && sameUuid(golem.workerId(), golemData(item), "WorkerId"),
            player -> tableEndpoint(golem.buffer()));
    }

    public static Port quarry(QuarryRefineryEntity refinery) {
        return new Port(player -> worldAccess(player, refinery), (player, item) -> false,
            player -> quarryEndpoint(refinery));
    }

    /**
     * Publish both planned inventories before notifying menus or portable-workshop caches.
     * The carrier itself is retained, including its count, name, identity and recovery ticket.
     */
    public static Result transfer(ServerPlayer player, Port host, ItemStack carrier, Mode mode) {
        if (mode == null || !accepts(carrier) || carrier.getCount() != 1)
            return new Result(0, Status.UNSUPPORTED);
        if (!canDock(player, host, carrier)) return new Result(0, Status.DENIED);

        Endpoint open;
        Endpoint packed;
        ItemStack before = carrier.copy();
        Change openChange;
        Change packedChange;
        long moved;
        try {
            open = host.snapshot.apply(player);
            packed = packedEndpoint(player, carrier);
            var source = mode == Mode.IMPORT ? packed : open;
            var target = mode == Mode.IMPORT ? open : packed;
            boolean hasStock = false;
            moved = 0;
            for (var stock : source.stock) {
                for (int slot = 0; slot < stock.counts.length; slot++) {
                    int remaining = stock.counts[slot];
                    var item = stock.types[slot];
                    if (remaining == 0 || !transferable(item)) continue;
                    hasStock = true;
                    int original = remaining;
                    for (var destination : target.stock) {
                        remaining -= destination.offer(item, remaining);
                        if (remaining == 0) break;
                    }
                    if (remaining < original) {
                        stock.remove(slot, original - remaining);
                        moved += (long) original - remaining;
                    }
                }
            }
            if (moved == 0) return new Result(0, hasStock ? Status.FULL : Status.EMPTY);
            // Validate and encode every result while the live inventories are still untouched.
            openChange = open.prepare.get();
            packedChange = packed.prepare.get();
            if (!ItemStack.matches(before, carrier) || !canDock(player, host, carrier))
                return new Result(0, Status.DENIED);
        } catch (IllegalArgumentException | IllegalStateException invalidStorage) {
            return new Result(0, Status.DENIED);
        }
        packedChange.publish.run();
        openChange.publish.run();
        packedChange.changed.run();
        openChange.changed.run();
        player.getInventory().setChanged();
        ShopDiscovery.reconcile(player);
        return new Result(moved, Status.MOVED);
    }

    private static boolean heldOrWorn(ServerPlayer player, ItemStack belt) {
        return BeltContent.equipped(player) == belt || player.getMainHandItem() == belt || player.getOffhandItem() == belt;
    }

    private static boolean worldAccess(ServerPlayer player, BlockEntity host) {
        if (host == null || host.isRemoved() || host.getLevel() != player.level()) return false;
        var pos = host.getBlockPos();
        return player.level().hasChunkAt(pos) && player.level().getBlockEntity(pos) == host
            && player.canInteractWithBlock(pos, 0) && IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND);
    }

    private static boolean tableAccess(ServerPlayer player, ProjectTableEntity table) {
        if (table == null || table.isRemoved() || table.getLevel() != player.level()
                || !tableUnlocked(player, table)) return false;
        if (table.portable()) return table.portableTransferAccessible(player)
            && (table.dockedArtisan()==null || artisanOwnerAllows(player,table.dockedArtisan()));
        var host = player.level().getBlockEntity(table.getBlockPos());
        boolean matching = host == table || host instanceof AdvancedRefineryEntity refinery && refinery.table() == table
            || host instanceof ArtisanGolemEntity golem && golem.buffer() == table;
        return matching && worldAccess(player, host)
            && (!(host instanceof ArtisanGolemEntity golem) || artisanOwnerAllows(player, golem));
    }

    private static boolean artisanOwnerAllows(ServerPlayer player, ArtisanGolemEntity golem) {
        var data = new CompoundTag();
        golem.mobility.write(data, player.registryAccess());
        return ownerAllows(player, data.getCompound("Mobility"));
    }

    private static boolean sameTableOwner(ProjectTableEntity table, ItemStack item) {
        if (table == null) return false;
        if (sameBelt(table.portableBelt(), item) || sameCompanion(table.carrier(), item)) return true;
        if (table.portable()) return table.dockedArtisan()!=null && item.is(ArtisanGolemContent.ITEM.get())
            && sameUuid(table.dockedArtisan().workerId(),golemData(item),"WorkerId");
        return table.getLevel() != null && table.getLevel().getBlockEntity(table.getBlockPos()) instanceof ArtisanGolemEntity golem
            && golem.buffer() == table && item.is(ArtisanGolemContent.ITEM.get())
            && sameUuid(golem.workerId(), golemData(item), "WorkerId");
    }

    private static boolean sameUuid(UUID id, CompoundTag tag, String key) {
        return id != null && tag.hasUUID(key) && id.equals(tag.getUUID(key));
    }

    private static boolean sameBelt(ItemStack belt, ItemStack item) {
        if (belt.isEmpty() || !item.is(BeltContent.BELT.get())) return false;
        if (belt == item) return true;
        var data = BeltContent.read(belt);
        return data.hasUUID("BeltId") && sameUuid(data.getUUID("BeltId"), BeltContent.read(item), "BeltId");
    }

    private static boolean sameCompanion(CompanionGolem golem, ItemStack item) {
        return golem != null && item.is(CompanionContent.COMPANION.get())
            && sameUuid(golem.bond(), custom(item), CompanionRecovery.BOND);
    }

    static boolean ownerAllows(ServerPlayer player, CompoundTag mobility) {
        return !mobility.hasUUID("Owner") || player.getUUID().equals(mobility.getUUID("Owner"));
    }

    private static boolean unlocked(ServerPlayer player, CompoundTag table) {
        return LockCode.fromTag(table).unlocksWith(player.getMainHandItem());
    }

    private static boolean tableUnlocked(ServerPlayer player, ProjectTableEntity table) {
        return table.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK)
            .unlocksWith(player.getMainHandItem());
    }

    private static boolean carrierAllowed(ServerPlayer player, ItemStack item) {
        if (item.is(ProjectTableContent.ITEM.get())) {
            var lock = item.getOrDefault(DataComponents.LOCK, LockCode.fromTag(blockData(item)));
            return lock.unlocksWith(player.getMainHandItem());
        }
        if (item.is(AdvancedWorksContent.REFINERY_ITEM.get())) return unlocked(player, refineryData(item).getCompound("SharedTable"));
        if (item.is(ArtisanGolemContent.ITEM.get())) {
            var data = golemData(item);
            return ownerAllows(player, data.getCompound("Mobility")) && unlocked(player, data.getCompound("Buffer"));
        }
        if (item.is(CompanionContent.COMPANION.get())) {
            if (!CompanionEquipment.canWork(item, player)) return false;
            var work = custom(item).getCompound("Workshop");
            return unlocked(player, work.contains("Refinery", Tag.TAG_COMPOUND)
                ? work.getCompound("Refinery").getCompound("SharedTable") : work.getCompound("Table"));
        }
        if (item.is(BeltContent.BELT.get())) {
            var data = BeltContent.read(item);
            return unlocked(player, BeltWorkshop.hasRefinery(data)
                ? data.getCompound("BeltRefinery").getCompound("SharedTable") : data.getCompound("BeltTable"));
        }
        return true;
    }

    static boolean transferable(ItemStack item) {
        // A packed companion's identity and workshop must never move as bulk supplies.
        return fitsContainer(item, false) && (!item.is(CompanionContent.COMPANION.get())
            || item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).isEmpty());
    }

    /** Vanilla empty container components are not a nested inventory. */
    static boolean fitsContainer(ItemStack item, boolean manualDeposit) {
        if (item.isEmpty() || !item.getItem().canFitInsideContainerItems()
                || item.is(BeltContent.BELT.get()) || item.has(DataComponents.CONTAINER_LOOT)) return false;
        var contents = item.get(DataComponents.CONTAINER);
        var bundle = item.get(DataComponents.BUNDLE_CONTENTS);
        var block = item.get(DataComponents.BLOCK_ENTITY_DATA);
        var cargo = item.get(FanModuleContent.CARGO.get());
        return (contents == null || !contents.nonEmptyItems().iterator().hasNext())
            && (bundle == null || bundle.isEmpty()) && (block == null || block.isEmpty())
            && (cargo == null || cargo.isEmpty() || thermalSettingsOnly(item,cargo)
                || manualDeposit && item.getItem() instanceof GolemBlockItem);
    }

    /** Cells and hearths use the same component as packed inventories for their scalar heat settings. */
    private static boolean thermalSettingsOnly(ItemStack item, CustomData cargo) {
        if (!(item.getItem() instanceof BlockItem block)) return false;
        boolean hearth = block.getBlock() instanceof SolarHearthBlock;
        if (!hearth && !(block.getBlock() instanceof InsulatedThermalCellBlock)) return false;
        var tag = cargo.copyTag();
        if (tag.contains("StoredJoules", Tag.TAG_LONG)) tag.remove("StoredJoules");
        if (hearth && tag.contains("Cap", Tag.TAG_STRING)) tag.remove("Cap");
        return tag.isEmpty();
    }

    private record Change(Runnable publish, Runnable changed) {}
    private record Endpoint(List<Stock> stock, Supplier<Change> prepare) {}

    /** Fixed addresses, with either one counted group per exact type or ordinary independently fillable slots. */
    private static final class Stock {
        final ItemStack[] types;
        final int[] counts;
        final boolean grouped;
        final ToIntBiFunction<Integer, ItemStack> capacity;
        final BiPredicate<Integer, ItemStack> accepts;

        Stock(int size, boolean grouped, ToIntBiFunction<Integer, ItemStack> capacity,
                BiPredicate<Integer, ItemStack> accepts) {
            types = new ItemStack[size];
            Arrays.fill(types, ItemStack.EMPTY);
            counts = new int[size];
            this.grouped = grouped;
            this.capacity = capacity;
            this.accepts = accepts;
        }

        void set(int slot, ItemStack stack, int count) {
            types[slot] = count == 0 ? ItemStack.EMPTY : stack.copyWithCount(1);
            counts[slot] = count;
        }

        void remove(int slot, int count) { set(slot, types[slot], counts[slot] - count); }

        int add(int slot, ItemStack item, int offered) {
            if (!accepts.test(slot, item)) return 0;
            int amount = (int) Math.min(offered, Math.max(0L, (long) capacity.applyAsInt(slot, item) - counts[slot]));
            if (amount > 0) set(slot, item, counts[slot] + amount);
            return amount;
        }

        int offer(ItemStack item, int amount) {
            if (amount <= 0 || !transferable(item)) return 0;
            int remaining = amount;
            for (int slot = 0; slot < types.length; slot++) {
                if (counts[slot] > 0 && ItemStack.isSameItemSameComponents(types[slot], item)) {
                    remaining -= add(slot, item, remaining);
                    if (remaining == 0 || grouped) return amount - remaining;
                }
            }
            for (int slot = 0; slot < types.length && remaining > 0; slot++) {
                if (counts[slot] == 0) {
                    int added = add(slot, item, remaining);
                    remaining -= added;
                    if (grouped && added > 0) break;
                }
            }
            return amount - remaining;
        }

        ItemStack[] stacks() {
            var result = new ItemStack[types.length];
            for (int i = 0; i < types.length; i++) result[i] = counts[i] == 0 ? ItemStack.EMPTY : types[i].copyWithCount(counts[i]);
            return result;
        }

        ListTag groups(ServerPlayer player) {
            var drawer = new CountedTableDrawer(types.length);
            drawer.validateEdits(types, counts, 0);
            drawer.applyEdits(types, counts, 0);
            return drawer.save(player.registryAccess());
        }
    }

    private static Stock counted(CountedTableDrawer drawer) {
        var stock = new Stock(drawer.size(), true, (slot, item) -> drawer.capacity(item), (slot, item) -> true);
        for (int i = 0; i < stock.types.length; i++) stock.set(i, drawer.preview(i), drawer.count(i));
        return stock;
    }

    private static Stock regular(ItemStack[] items, BiPredicate<Integer, ItemStack> accepts) {
        var stock = new Stock(items.length, false, (slot, item) -> Math.min(64, item.getMaxStackSize()), accepts);
        for (int i = 0; i < items.length; i++) stock.set(i, items[i], items[i].getCount());
        return stock;
    }

    private static Endpoint tableEndpoint(ProjectTableEntity table) {
        var drawer = table.beltStorage();
        var stock = counted(drawer);
        return new Endpoint(List.of(stock), () -> {
            if (table.beltStorage() != drawer) throw new IllegalStateException("Storage owner changed");
            drawer.validateEdits(stock.types, stock.counts, 0);
            return new Change(() -> drawer.applyEdits(stock.types, stock.counts, 0), table::setChanged);
        });
    }

    private static Endpoint beltEndpoint(ServerPlayer player, ItemStack belt) {
        var data = BeltContent.read(belt);
        var stock = counted(BeltContent.storage(data, player.registryAccess()));
        return new Endpoint(List.of(stock), () -> {
            data.put("Stock", stock.groups(player));
            var encoded = CustomData.of(data);
            return new Change(() -> belt.set(DataComponents.CUSTOM_DATA, encoded), () -> BeltWorkshop.externalChanged(belt, data));
        });
    }

    private static Endpoint companionEndpoint(CompanionGolem golem) {
        var work = golem.workshop();
        var endpoints = new ArrayList<Endpoint>();
        if (work.table() != null) endpoints.add(tableEndpoint(work.table()));
        int size = work.cargoSlots();
        var items = new ItemStack[size];
        for (int i = 0; i < size; i++) items[i] = work.cargo.getStackInSlot(i).copy();
        var cargo = regular(items, (slot, item) -> work.cargo.isItemValid(slot, item));
        endpoints.add(new Endpoint(List.of(cargo), () -> {
            var next = cargo.stacks();
            return new Change(() -> {
                for (int i = 0; i < size; i++) work.cargo.setStackInSlot(i, next[i]);
            }, () -> {});
        }));
        return combine(endpoints);
    }

    private static Endpoint quarryEndpoint(QuarryRefineryEntity refinery) {
        var stock = regular(refinery.transferStock(), (slot, item) -> slot == 0 && refinery.acceptsManual(item));
        return new Endpoint(List.of(stock), () -> {
            var next = stock.stacks();
            return new Change(() -> refinery.applyTransferStock(next), () -> { refinery.setChanged(); refinery.sendData(); });
        });
    }

    private static Endpoint combine(List<Endpoint> endpoints) {
        var stock = new ArrayList<Stock>();
        for (var endpoint : endpoints) stock.addAll(endpoint.stock);
        return new Endpoint(stock, () -> {
            var changes = endpoints.stream().map(endpoint -> endpoint.prepare.get()).toList();
            return new Change(() -> changes.forEach(change -> change.publish.run()),
                () -> changes.forEach(change -> change.changed.run()));
        });
    }

    private static CompoundTag custom(ItemStack item) { return item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(); }
    private static CompoundTag blockData(ItemStack item) { return item.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag(); }
    private static CompoundTag refineryData(ItemStack item) {
        var cargo = item.get(FanModuleContent.CARGO.get());
        return cargo == null ? blockData(item).getCompound("CopperlineRefiner") : cargo.copyTag();
    }
    private static CompoundTag golemData(ItemStack item) {
        var cargo = item.get(FanModuleContent.CARGO.get());
        return cargo == null ? blockData(item) : cargo.copyTag();
    }

    private static ProjectTableEntity detachedTable(ServerPlayer player, CompoundTag tag) {
        var table = new ProjectTableEntity(BlockPos.ZERO, ProjectTableContent.BLOCK.get().defaultBlockState());
        table.setLevel(player.level());
        table.loadAdditional(tag, player.registryAccess());
        return table;
    }

    private static void writeDrawer(CompoundTag table, ListTag groups) {
        // An explicit empty list also prevents re-importing pre-counted legacy Items on the next load.
        table.put("TableDrawerGroups", groups.copy());
        if (table.contains("Items", Tag.TAG_LIST)) {
            var grid = new ListTag();
            for (var saved : table.getList("Items", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) saved;
                if ((entry.getByte("Slot") & 255) < ProjectTableEntity.GRID) grid.add(entry.copy());
            }
            table.put("Items", grid);
        }
    }

    private static Change packedChange(ItemStack live, ItemStack staged) {
        var patch = staged.getComponentsPatch();
        return new Change(() -> live.applyComponents(patch), () -> {
            if (live.is(BeltContent.BELT.get())) BeltWorkshop.externalChanged(live, BeltContent.read(live));
        });
    }

    private static Endpoint packedEndpoint(ServerPlayer player, ItemStack carrier) {
        if (carrier.is(BeltContent.BELT.get())) return beltEndpoint(player, carrier);
        if (carrier.is(CompanionContent.COMPANION.get())) return packedCompanion(player, carrier);
        if (carrier.is(RefinerContent.QUARRY_REFINERY.get().asItem())) return packedQuarry(player, carrier);
        if (carrier.is(ArtisanGolemContent.ITEM.get())) return packedArtisan(player, carrier);
        if (carrier.is(AdvancedWorksContent.REFINERY_ITEM.get())) return packedRefinery(player, carrier);

        var data = blockData(carrier);
        var table = detachedTable(player, data);
        table.applyComponentsFromItemStack(carrier);
        var stock = counted(table.beltStorage());
        return new Endpoint(List.of(stock), () -> {
            var result = carrier.copy();
            writeDrawer(data, stock.groups(player));
            if (!data.contains("id", Tag.TAG_STRING))
                data.putString("id", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(ProjectTableContent.ENTITY.get()).toString());
            result.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
            if (carrier.has(DataComponents.CONTAINER)) {
                var grid = NonNullList.withSize(ProjectTableEntity.GRID, ItemStack.EMPTY);
                for (int i = 0; i < grid.size(); i++) grid.set(i, table.getItem(i).copy());
                result.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(grid));
            }
            return packedChange(carrier, result);
        });
    }

    /** Update both native representations when an older packed item carries both. CARGO loads last. */
    private static void editRefinery(ItemStack result, Consumer<CompoundTag> edit) {
        var module = refineryData(result);
        edit.accept(module);
        result.set(FanModuleContent.CARGO.get(), CustomData.of(module));
        if (result.has(DataComponents.BLOCK_ENTITY_DATA)) {
            var block = blockData(result);
            if (block.contains("CopperlineRefiner", Tag.TAG_COMPOUND)) {
                var old = block.getCompound("CopperlineRefiner");
                edit.accept(old);
                block.put("CopperlineRefiner", old);
                result.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(block));
            }
        }
    }

    private static Endpoint packedRefinery(ServerPlayer player, ItemStack carrier) {
        var table = detachedTable(player, refineryData(carrier).getCompound("SharedTable"));
        var stock = counted(table.beltStorage());
        return new Endpoint(List.of(stock), () -> {
            var groups = stock.groups(player);
            var result = carrier.copy();
            editRefinery(result, module -> {
                var shared = module.getCompound("SharedTable");
                writeDrawer(shared, groups);
                module.put("SharedTable", shared);
            });
            return packedChange(carrier, result);
        });
    }

    private static Endpoint packedArtisan(ServerPlayer player, ItemStack carrier) {
        var table = detachedTable(player, golemData(carrier).getCompound("Buffer"));
        var stock = counted(table.beltStorage());
        return new Endpoint(List.of(stock), () -> {
            var groups = stock.groups(player);
            var data = golemData(carrier);
            var buffer = data.getCompound("Buffer");
            writeDrawer(buffer, groups);
            data.put("Buffer", buffer);
            var result = carrier.copy();
            result.set(FanModuleContent.CARGO.get(), CustomData.of(data));
            if (carrier.has(DataComponents.BLOCK_ENTITY_DATA)) {
                var old = blockData(carrier);
                var oldBuffer = old.getCompound("Buffer");
                writeDrawer(oldBuffer, groups);
                old.put("Buffer", oldBuffer);
                result.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(old));
            }
            return packedChange(carrier, result);
        });
    }

    private static Endpoint packedCompanion(ServerPlayer player, ItemStack carrier) {
        var data = custom(carrier);
        var work = data.getCompound("Workshop");
        var stocks = new ArrayList<Stock>();
        boolean refinery = work.contains("Refinery", Tag.TAG_COMPOUND);
        var tableData = refinery ? work.getCompound("Refinery").getCompound("SharedTable") : work.getCompound("Table");
        Stock drawer = null;
        if (refinery || work.contains("Table", Tag.TAG_COMPOUND)) {
            drawer = counted(detachedTable(player, tableData).beltStorage());
            stocks.add(drawer);
        }
        int slots = Math.clamp(work.getInt("CargoPages"), 1, CompanionWorkshop.MAX_CARGO / CompanionWorkshop.CARGO_PAGE)
            * CompanionWorkshop.CARGO_PAGE;
        var savedCargo = work.getCompound("Cargo");
        var cargo = new ItemStackHandler(CompanionWorkshop.MAX_CARGO);
        if (!savedCargo.isEmpty()) {
            if (savedCargo.getInt("Size") != CompanionWorkshop.MAX_CARGO) throw new IllegalArgumentException("Invalid companion cargo");
            cargo.deserializeNBT(player.registryAccess(), savedCargo);
        }
        var items = new ItemStack[slots];
        for (int i = 0; i < slots; i++) items[i] = cargo.getStackInSlot(i).copy();
        var stock = regular(items, (slot, item) -> true);
        stocks.add(stock);
        final Stock tableStock = drawer;
        return new Endpoint(stocks, () -> {
            if (tableStock != null) {
                writeDrawer(tableData, tableStock.groups(player));
                if (refinery) {
                    var module = work.getCompound("Refinery");
                    module.put("SharedTable", tableData);
                    work.put("Refinery", module);
                } else work.put("Table", tableData);
            }
            var next = stock.stacks();
            for (int i = 0; i < slots; i++) cargo.setStackInSlot(i, next[i]);
            var encoded = cargo.serializeNBT(player.registryAccess());
            savedCargo.putInt("Size", CompanionWorkshop.MAX_CARGO);
            savedCargo.put("Items", encoded.getList("Items", Tag.TAG_COMPOUND));
            work.put("Cargo", savedCargo);
            data.put("Workshop", work);
            var result = carrier.copy();
            result.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            return packedChange(carrier, result);
        });
    }

    private static Endpoint packedQuarry(ServerPlayer player, ItemStack carrier) {
        var module = refineryData(carrier);
        var refinery = new QuarryRefineryEntity(BlockPos.ZERO, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        refinery.setLevel(player.level());
        refinery.readModule(module, player.registryAccess());
        var stock = regular(refinery.transferStock(), (slot, item) -> slot == 0 && refinery.acceptsManual(item));
        return new Endpoint(List.of(stock), () -> {
            var next = stock.stacks();
            var outputs = NonNullList.withSize(next.length - 1, ItemStack.EMPTY);
            for (int i = 1; i < next.length; i++) outputs.set(i - 1, next[i]);
            var outputTag = new CompoundTag();
            ContainerHelper.saveAllItems(outputTag, outputs, true, player.registryAccess());
            var result = carrier.copy();
            editRefinery(result, state -> {
                var first = state.getCompound("Stage0");
                if (next[0].isEmpty()) first.remove("Waiting");
                else first.put("Waiting", next[0].save(player.registryAccess()));
                state.put("Stage0", first);
                state.put("Items", outputTag.getList("Items", Tag.TAG_COMPOUND).copy());
            });
            return packedChange(carrier, result);
        });
    }
}
