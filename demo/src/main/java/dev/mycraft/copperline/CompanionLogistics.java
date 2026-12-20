package dev.mycraft.copperline;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.mycraft.copperline.ProjectTableEntity.GRID;

/** Storage work runs on the server thread after ownership, range and claim checks. */
final class CompanionLogistics {
    private static final int UNLOAD_STACKS = 4;
    private int compressionCursor, unloadCursor;

    /** Save the last free address for a new kind of find. A held batch can request a trip sooner. */
    static boolean needsRoom(CompanionWorkshop kit) {
        var table = kit.table();
        int free = table == null ? 0 : table.drawerSlots() - table.occupiedDrawerGroups();
        for (int i = 0; i < kit.cargoSlots() && free < 2; i++)
            if (kit.cargo.getStackInSlot(i).isEmpty()) free++;
        return free < 2;
    }

    /** An unattended companion has no key. This includes the shared table of a placed refinery. */
    static boolean accepts(ProjectTableEntity dest) {
        return dest != null && !dest.isRemoved() && !dest.portable()
                && dest.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK).unlocksWith(ItemStack.EMPTY);
    }

    /**
     * Walk one lap over cargo, then the installed drawer, skipping vacant pages. Keep separate cursors so a
     * blocked conversion or a full group at the receiving end cannot monopolize future attempts.
     */
    private static final class Scan {
        final ProjectTableEntity travel, drawer;
        final int size;
        int offset, remaining, probes = CompanionWorkshop.MAX_CARGO + ProjectTableEntity.PAGE;
        ProjectTableEntity source;
        int slot;

        Scan(ProjectTableEntity travel, ProjectTableEntity drawer, int start) {
            this.travel = travel;
            this.drawer = drawer;
            size = remaining = travel.drawerSlots() + (drawer == null ? 0 : drawer.drawerSlots());
            offset = start % size;
        }

        boolean next() {
            while (remaining > 0 && probes > 0) {
                source = offset < travel.drawerSlots() ? travel : drawer;
                int from = GRID + (source == travel ? offset : offset - travel.drawerSlots());
                slot = source.nextSupplySlot(from);
                int advance = (slot < 0 ? source.getContainerSize() : slot + 1) - from;
                if (advance > remaining) return false;
                remaining -= advance;
                offset = (offset + advance) % size;
                if (slot >= 0) {
                    probes--;
                    return true;
                }
            }
            return false;
        }

        long available(ItemStack item, CompanionWorkshop kit, boolean compressing) {
            var other = source == drawer ? travel : drawer;
            long n = (long) source.automationCount(slot) + (other == null ? 0 : other.availableSupply(item));
            if (kit.production.protectedForWork(item)) {
                var order = kit.production.settings();
                if (compressing) return 0;
                if (order.policy() == ProductionPolicy.KEEP_STOCK && kit.production.target().is(item.getItem())) {
                    // Count staged inventories so a split transfer cannot spend the stock floor twice.
                    long have = travel.physicalSupplyType(item.getItem())
                            + (drawer == null ? 0 : drawer.physicalSupplyType(item.getItem()));
                    n = Math.min(n, have - order.quantity());
                } else {
                    // Leave working ingredients but allow surplus to leave. Otherwise a load of logs
                    // can strand a paid plank batch with nowhere to go.
                    n -= item.getMaxStackSize();
                }
            }
            // Keep one full repair of each material the tool can use automatically. Oversized blocks
            // are never spent automatically, so let them compress with the other metal blocks.
            int repair = OmniTool.repairValue(kit.tool(), item);
            if (repair > 0) {
                int points = OmniTool.repairPoints(kit.tool(), repair);
                if (points < kit.tool().getMaxDamage()) n -= Math.ceilDiv(kit.tool().getMaxDamage(), points);
            }
            return Math.max(0, n - gardenSupplies(kit, item));
        }
    }

    /** A loaded pot needs a seed and soil only until planted. Its produce can then leave freely. */
    private static int gardenSupplies(CompanionWorkshop kit, ItemStack item) {
        if (!kit.hasProfession(CompanionWorkshop.GARDENER) || !item.getComponentsPatch().isEmpty()) return 0;
        if (item.is(Items.BONE_MEAL) || item.is(Items.WATER_BUCKET)) return item.getMaxStackSize();
        var soil = GardenPotEntity.soilOf(item);
        boolean seed = GardenPotEntity.cropPlant(item) || GardenPotEntity.treePlant(item);
        if (kit.golem().work() == null) return kit.gardening && (seed || soil != null || item.is(Items.GRAVEL)) ? 1 : 0;
        if (!seed && soil == null) return 0;
        int needed = 0;
        var level = kit.golem().level();
        for (var job : kit.golem().links()) {
            if (job.site != CompanionWork.POT || !job.dimension.equals(level.dimension()) || !level.isLoaded(job.pos)
                    || !(level.getBlockEntity(job.pos) instanceof GardenPotEntity pot)) continue;
            var plant = pot.intendedPlant();
            if (plant.isEmpty()) continue;
            if (!pot.planted() && plant.is(item.getItem())) needed++;
            var soils = GardenPotEntity.needs(plant).soils();
            if (soil != null && soils.contains(soil) && !soils.contains(GardenPotEntity.soilOf(pot.soil()))) needed++;
        }
        return needed;
    }

    /** Up to one output stack per turn. Pay for every group of nine before publishing either inventory. */
    static boolean compress(CompanionWorkshop kit) {
        var scan = new Scan(kit.cargoStock(), kit.table(), kit.logistics.compressionCursor);
        var order = kit.production;
        // Never repack a product a running order could immediately unpack again.
        var target = order.settings().policy() == ProductionPolicy.CRAFT_COUNT && order.remaining() == 0
                ? ItemStack.EMPTY : order.target();
        while (scan.next()) {
            var item = scan.source.drawerPreview(scan.slot);
            var next = ResourceCompression.compress(item);
            if (next.isEmpty() || target.is(item.getItem())) continue;
            int groups = (int) Math.min(next.getMaxStackSize(), scan.available(item, kit, true) / 9);
            if (groups == 0) continue;
            kit.logistics.compressionCursor = scan.offset;
            return kit.transact(stores -> {
                int needed = groups * 9;
                // Consume the loose travel stacks first and put the result back in supplies first.
                for (var store : stores.reversed()) {
                    for (int s = store.nextSupplySlot(GRID); needed > 0 && s >= 0; s = store.nextSupplySlot(s + 1)) {
                        if (!ItemStack.isSameItemSameComponents(item, store.drawerPreview(s))) continue;
                        while (needed > 0) {
                            var part = store.withdrawAutomated(s, needed, false);
                            if (part.isEmpty()) break;
                            needed -= part.getCount();
                        }
                        break;
                    }
                }
                if (needed != 0) return false;
                var rest = next.copyWithCount(groups);
                for (var store : stores) {
                    rest = store.depositDrawer(-1, rest, false);
                    if (rest.isEmpty()) return true;
                }
                return false;
            }, false);
        }
        kit.logistics.compressionCursor = scan.offset;
        return false;
    }

    /** Stage both sides. A partial deposit removes exactly what the destination accepted. */
    static boolean unload(CompanionWorkshop kit, ProjectTableEntity dest) {
        if (!accepts(dest) || dest == kit.table()) return false;
        var staged = dest.scratch();
        boolean moved = kit.transact(stores -> {
            var scan = new Scan(stores.getLast(), stores.size() == 1 ? null : stores.getFirst(), kit.logistics.unloadCursor);
            int batches = 0;
            while (batches < UNLOAD_STACKS && scan.next()) {
                var item = scan.source.drawerPreview(scan.slot);
                if (!StorageTransfer.transferable(item)) continue;
                long available = Math.min(scan.source.automationCount(scan.slot), scan.available(item, kit, false));
                while (available > 0 && batches < UNLOAD_STACKS) {
                    int offered = (int) Math.min(available, item.getMaxStackSize());
                    int accepted = offered - staged.depositDrawer(-1, item.copyWithCount(offered), false).getCount();
                    if (accepted <= 0) break;
                    var payment = scan.source.withdrawAutomated(scan.slot, accepted, false);
                    if (payment.getCount() != accepted || !ItemStack.isSameItemSameComponents(item, payment)) return false;
                    batches++;
                    available -= accepted;
                    if (accepted < offered) break;
                }
            }
            kit.logistics.unloadCursor = scan.offset;
            return batches > 0;
        }, false);
        if (moved) dest.applySupply(staged);
        return moved;
    }
}
