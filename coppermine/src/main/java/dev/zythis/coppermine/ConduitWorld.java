package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** A paid fitting belongs to a physical arm, never to a copied rule or a virtual block face. */
final class ConduitWorld {
    static final int INTERVAL = 10;
    private static final int BATCH = 4, STACKS = 4, SAMPLE = 8, QUERIES = 64;
    private static final String ORIGIN = "CoppermineMouth";
    private static final Map<ServerLevel, Budget> budgets = new WeakHashMap<>();

    /** Rotate the admission window independently for each ten-tick phase. Never retain a level or fitting. */
    static final class Budget {
        private final int[] demand = new int[INTERVAL], first = new int[INTERVAL];
        private long tick = Long.MIN_VALUE;
        private int previous, used;

        boolean take(long now) {
            int phase = Math.floorMod(now, INTERVAL);
            if (tick != now) {
                tick = now;
                previous = demand[phase];
                first[phase] = previous > QUERIES ? (first[phase] + QUERIES) % previous : 0;
                demand[phase] = used = 0;
            }
            int index = demand[phase]++;
            if (used >= QUERIES || previous > QUERIES && index < first[phase]
                    && index + previous - first[phase] >= QUERIES) return false;
            used++;
            return true;
        }
    }

    enum Status {
        READY("Ready"), BUSY("Waiting for level budget"), PAUSED("Check direction, closed arm or signal"), FILTER("Set a nonempty Allow filter"),
        ACCESS("Check owner, claims and loaded cells"), BLOCKED("Clear the mouth and support the lane"),
        BACKING("Set opposite barrel to Insert on this colour"), FULL("Mouth congested or at stock limit"),
        WAITING("Waiting for matching stock"), DESTINATION("No permitted receiver with room"),
        CANCELLED("Release cancelled"), MOVED("Packet delivered");

        final String message;
        Status(String message) { this.message = message; }
    }

    final boolean eject;
    private final ConduitWorldAccess access;
    private long next;
    private boolean busy;
    private int sampleOffset;
    Status status = Status.READY;

    private ConduitWorld(boolean eject, ConduitWorldAccess access) {
        this.eject = eject;
        this.access = access;
    }

    boolean ownedBy(ServerPlayer player) { return access != null && access.ownedBy(player); }

    ItemStack part() { return new ItemStack(eject ? Items.DROPPER : Items.HOPPER); }

    CompoundTag save(boolean packet) {
        var tag = new CompoundTag();
        tag.putBoolean("Nozzle", eject);
        if (!packet) {
            tag.putLong("Next", next);
            if (access != null) tag.put("Access", access.save());
        }
        return tag;
    }

    static ConduitWorld load(CompoundTag tag) {
        var fitting = new ConduitWorld(tag.getBoolean("Nozzle"), ConduitWorldAccess.load(tag.getCompound("Access")));
        fitting.next = tag.getLong("Next");
        return fitting;
    }

    static boolean install(ServerPlayer owner, CopperlineConduitEntity be, Direction face, boolean eject) {
        var level = owner.serverLevel();
        var pos = be.getBlockPos();
        if (be.getLevel() != level || be.isRemoved() || be.isSideClosed(face) || be.fittings.containsKey(face)
                || be.hasAdditionalRoutes(ConduitDomain.ITEM, face) || be.port(ConduitDomain.ITEM, face).order != null
                || be.shaftOpen(face)) return false;
        var rear = face.getOpposite();
        if (be.nozzle(rear) || eject && be.fitted(rear)) return false;
        var access = ConduitWorldAccess.grant(owner, pos, face, eject);
        if (access == null || level.getBlockEntity(pos) != be || !open(level, pos.relative(face))) return false;
        be.fittings.put(face, new ConduitWorld(eject, access));
        be.portsChanged();
        return true;
    }

    /** Explicit menu action. The ghost palette and clipboard can never pay for or grant a fitting. */
    static boolean change(ServerPlayer player, CopperlineConduitEntity be, Direction face, boolean remove) {
        var fitting = be.fittings.get(face);
        if (!IntegrationContent.mayModify(player, be.getBlockPos(), InteractionHand.MAIN_HAND)) return false;
        if (remove) {
            if (fitting == null || fitting.busy || !fitting.ownedBy(player)) return false;
            be.fittings.remove(face);
            be.port(ConduitDomain.ITEM, face).insert = be.port(ConduitDomain.ITEM, face).extract = false;
            be.portsChanged();
            if (!player.isCreative()) player.getInventory().placeItemBackInInventory(fitting.part());
            return true;
        }
        var stack = player.getOffhandItem();
        boolean eject = stack.is(Items.DROPPER);
        if (fitting != null || !eject && !stack.is(Items.HOPPER)
                || !ItemStack.isSameItemSameComponents(stack, stack.getItem().getDefaultInstance())
                || !install(player, be, face, eject)) return false;
        stack.consume(1, player);
        var port = be.port(ConduitDomain.ITEM, face);
        // Cycling from Never passes Always. Keep the physical switch off until explicitly armed.
        port.insert = port.extract = false;
        port.control = ConduitPort.Control.NEVER;
        be.portsChanged();
        player.displayClientMessage(Component.literal("Fitted. Set Allow samples and a signal rule, then enable the fitting."), true);
        return true;
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        var state = level.getBlockState(at);
        // Create's working wheel gap can behave like air. Never authorize a machine as a loose outlet.
        return state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR) || state.is(Blocks.WATER);
    }

    private static boolean enabled(ServerLevel level, CopperlineConduitEntity be, Direction face, ConduitPort port, boolean eject) {
        if (be.isSideClosed(face) || be.shaftOpen(face) || port.insert != eject || port.extract == eject) return false;
        if (port.control == ConduitPort.Control.WITH_SIGNAL || port.control == ConduitPort.Control.WITHOUT_SIGNAL) {
            if (port.signalChannel < 0 ? !ConduitRedstone.signalAreaLoaded(level, be.getBlockPos())
                    : !ConduitRedstone.channelLoaded(level, be.getBlockPos())) return false;
        }
        return be.allows(level, port);
    }

    static void pulse(ServerLevel level, CopperlineConduitEntity be, Direction face) {
        var fitting = be.fittings.get(face);
        long now = level.getGameTime();
        if (fitting == null || fitting.busy || now < fitting.next || be.isRemoved() || be.getLevel() != level) return;
        fitting.busy = true;
        try {
            var port = be.port(ConduitDomain.ITEM, face);
            fitting.status = fitting.transfer(level, be, face, port, now);
            if (fitting.status == Status.MOVED) {
                fitting.next = now + (port.rate() < 8 ? 20 : INTERVAL);
                be.setChanged();
            }
        } finally {
            fitting.busy = false;
        }
    }

    private Status transfer(ServerLevel level, CopperlineConduitEntity be, Direction face, ConduitPort port, long now) {
        var hub = be.getBlockPos();
        var mouth = hub.relative(face);
        var filter = eject ? port.insertFilter : port.extractFilter;
        if (filter.deny || filter.emptyItems()) return Status.FILTER;
        var owner = access == null ? null : access.resolve(level, hub, face, eject);
        if (owner == null || level.getBlockEntity(hub) != be) return Status.ACCESS;
        if (!enabled(level, be, face, port, eject)) return Status.PAUSED;
        if (!open(level, mouth)) return Status.BLOCKED;
        if (!budgets.computeIfAbsent(level, key -> new Budget()).take(now)) return Status.BUSY;
        var loose = new ArrayList<ItemEntity>(SAMPLE);
        // Page through crowded cells. Skip earlier pages in the query, before any component or owner checks.
        int[] skipped = {0};
        level.getEntities(EntityType.ITEM, new AABB(mouth), item -> skipped[0]++ >= sampleOffset, loose, SAMPLE);
        if (!eject) sampleOffset = loose.size() < SAMPLE ? 0 : sampleOffset + SAMPLE;
        if (eject) return release(level, be, face, port, mouth, loose);
        loose.removeIf(item -> !mouth.equals(item.blockPosition()) || !eligible(item) || !filter.test(item.getItem()));
        if (loose.isEmpty()) return Status.WAITING;
        return collect(level, be, face, port, mouth, loose, owner);
    }

    private static int count(List<ItemEntity> loose, ItemStack like, boolean exact) {
        int n = 0;
        for (var item : loose) {
            if (like == null || (exact ? ItemStack.isSameItemSameComponents(like, item.getItem())
                    : ItemStack.isSameItem(like, item.getItem()))) n += item.getItem().getCount();
        }
        return n;
    }

    private static boolean supported(ServerLevel level, BlockPos mouth) {
        return level.isWaterAt(mouth) || level.getBlockState(mouth.below()).isFaceSturdy(level, mouth.below(), Direction.UP);
    }

    private static BarrelBlockEntity barrel(ServerLevel level, CopperlineConduitEntity be, Direction rear, int channel) {
        var input = be.port(ConduitDomain.ITEM, rear);
        var at = be.getBlockPos().relative(rear);
        if (be.isSideClosed(rear) || be.fitted(rear) || !input.insert || input.insertChannel != channel
                || !level.getBlockState(at).is(Blocks.BARREL) || !(level.getBlockEntity(at) instanceof BarrelBlockEntity barrel)
                || barrel.getLootTable() != null || !unlocked(barrel)) return null;
        return barrel;
    }

    private static boolean unlocked(BaseContainerBlockEntity be) {
        return be.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK).equals(LockCode.NO_LOCK);
    }

    /** The only permitted debit is a vanilla staging barrel behind this arm. A failed ordinary
     * route cannot select this nozzle, and an extract-only handler never has to accept a refund. */
    private Status release(ServerLevel level, CopperlineConduitEntity be, Direction face, ConduitPort port,
                           BlockPos mouth, List<ItemEntity> loose) {
        if (!supported(level, mouth))
            return Status.BLOCKED;
        int room = BATCH * STACKS - count(loose, null, false);
        if (loose.size() >= STACKS || room <= 0) return Status.FULL;
        var rear = face.getOpposite();
        var input = be.port(ConduitDomain.ITEM, rear);
        var barrel = barrel(level, be, rear, port.insertChannel);
        if (barrel == null) return Status.BACKING;
        var filter = port.insertFilter;
        boolean limited = false;
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            var original = barrel.getItem(slot);
            if (!filter.test(original) || !input.insertFilter.test(original)) continue;
            int n = Math.min(Math.min(port.rate(), BATCH), Math.min(room, original.getCount()));
            int cap = filter.level(original);
            if (cap >= 0) n = Math.min(n, cap - count(loose, original, filter.matchComponents));
            if (n <= 0) { limited = true; continue; }
            var packet = original.copyWithCount(n);
            var drop = new ItemEntity(level, mouth.getX() + .5, mouth.getY() + .25, mouth.getZ() + .5,
                    packet.copy(), 0, 0, 0);
            drop.setPickUpDelay(INTERVAL);
            drop.getPersistentData().putLong(ORIGIN, mouth.asLong());
            // EntityJoinLevelEvent can veto or change the world synchronously. Keep the stock in
            // its original slot until the join succeeds, then validate again before paying.
            if (!level.addFreshEntity(drop)) return Status.CANCELLED;
            if (!drop.isAlive() || !ItemStack.matches(packet, drop.getItem())
                    || access.resolve(level, be.getBlockPos(), face, true) == null
                    || be.isRemoved() || be.fittings.get(face) != this || !enabled(level, be, face, port, true)
                    || !open(level, mouth) || !supported(level, mouth) || !mouth.equals(drop.blockPosition())
                    || barrel(level, be, rear, port.insertChannel) != barrel || filter.deny || filter.emptyItems()
                    || !filter.test(packet) || !input.insertFilter.test(packet)
                    || !ItemStack.isSameItemSameComponents(packet, barrel.getItem(slot)) || barrel.getItem(slot).getCount() < n) {
                drop.discard();
                return Status.CANCELLED;
            }
            barrel.removeItem(slot, n);
            barrel.setChanged();
            return Status.MOVED;
        }
        return limited ? Status.FULL : Status.WAITING;
    }

    private static boolean eligible(ItemEntity item) {
        if (!item.isAlive() || item.hasPickUpDelay() || item.getTarget() != null || item.getOwner() != null) return false;
        var data = item.getPersistentData();
        if (data.contains(ORIGIN) && data.getLong(ORIGIN) == item.blockPosition().asLong()) return false;
        if (data.getCompound("CreateData").getCompound("Processing").getInt("Time") > 0) return false;
        // getOwner() misses a thrower who logged out. The persisted UUID is still authoritative.
        var tag = new CompoundTag();
        item.addAdditionalSaveData(tag);
        return !tag.hasUUID("Thrower");
    }

    private Status collect(ServerLevel level, CopperlineConduitEntity be, Direction face, ConduitPort port,
                           BlockPos mouth, List<ItemEntity> loose, ServerPlayer owner) {
        var hub = be.getBlockPos();
        var targets = ConduitRoutes.receivers(level, hub, ConduitDomain.ITEM, port.extractChannel, ConduitTraffic.collect(level, hub), mouth);
        var ordered = ConduitRoutes.order(targets, r -> r.port().priority, port.cursor, port.roundRobin);
        var filter = port.extractFilter;
        for (var item : loose) {
            var stack = item.getItem();
            int n = Math.min(Math.min(port.rate(), BATCH), stack.getCount());
            int reserve = filter.level(stack);
            if (reserve >= 0) n = Math.min(n, count(loose, stack, filter.matchComponents) - reserve);
            if (n <= 0) continue;
            var offer = stack.copyWithCount(n);
            for (var receiver : ordered) {
                var target = receiver(level, owner, receiver, port.extractChannel);
                if (target == null) continue;
                int room = target.room(offer);
                if (room <= 0) continue;
                int fits = room - ItemHandlerHelper.insertItemStacked(target.handler(), offer.copyWithCount(room), true).getCount();
                if (fits <= 0) continue;
                target = receiver(level, owner, receiver, port.extractChannel);
                if (target == null || access.resolve(level, hub, face, false) != owner || be.isRemoved()
                        || be.fittings.get(face) != this || !enabled(level, be, face, port, false)
                        || !open(level, mouth) || !mouth.equals(item.blockPosition()) || !eligible(item)
                        || filter.deny || filter.emptyItems() || !filter.test(offer)
                        || !ItemStack.isSameItemSameComponents(offer, item.getItem()) || item.getItem().getCount() < fits)
                    return Status.CANCELLED;
                var rest = ItemHandlerHelper.insertItemStacked(target.handler(), offer.copyWithCount(fits), false);
                int paid = fits - rest.getCount();
                if (paid <= 0) continue;
                var left = item.getItem().copyWithCount(item.getItem().getCount() - paid);
                if (left.isEmpty()) item.discard();
                else item.setItem(left);
                port.cursor++;
                be.extracted(level, face, INTERVAL);
                ConduitTraffic.moved(level, target.route(), face, offer.getItem());
                return Status.MOVED;
            }
        }
        return Status.DESTINATION;
    }

    private static ConduitItemRouting.Target receiver(ServerLevel level, ServerPlayer owner, ConduitRoutes.Receiver r, int channel) {
        if (!ConduitWorldAccess.permitted(owner, r.pos()) || !Postmark.loaded(level, r.conduit())
                || !(level.getBlockEntity(r.conduit()) instanceof CopperlineConduitEntity c)
                || c.isSideClosed(r.face()) || c.fitted(r.face()) || !r.port().insert || r.port().insertChannel != channel
                || !c.routes(ConduitDomain.ITEM, r.face()).contains(r.port()) || staging(level, r.pos())) return null;
        if (!accessible(level, r.pos())) return null;
        // NeoForge's vanilla chest capability wraps both halves, even when queried from one face.
        var state = level.getBlockState(r.pos());
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var other = r.pos().relative(ChestBlock.getConnectedDirection(state));
            if (!ConduitWorldAccess.permitted(owner, other) || !accessible(level, other)) return null;
        }
        return ConduitItemRouting.resolve(level, r);
    }

    private static boolean accessible(ServerLevel level, BlockPos pos) {
        var block = level.getBlockEntity(pos);
        if (block instanceof RandomizableContainer loot && loot.getLootTable() != null) return false;
        return !(block instanceof BaseContainerBlockEntity container) || unlocked(container);
    }

    /** Even after vanilla merges erase origin data, a catcher never feeds a nozzle's backing barrel. */
    private static boolean staging(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).is(Blocks.BARREL)) return false;
        for (var side : Direction.values()) {
            var next = pos.relative(side);
            if (!Postmark.loaded(level, next)) return true;
            if (level.getBlockEntity(next) instanceof CopperlineConduitEntity c) {
                var fitting = c.fittings.get(side);
                if (fitting != null && fitting.eject) return true;
            }
        }
        return false;
    }
}
