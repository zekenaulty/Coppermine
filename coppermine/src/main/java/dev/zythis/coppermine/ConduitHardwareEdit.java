package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.neoforge.capabilities.Capabilities;

import static dev.zythis.coppermine.ConduitHardware.Key;

/** One server-side quote for one stage. Menus own selection, reachability and the current quote. */
final class ConduitHardwareEdit {
    private ConduitHardwareEdit() {}

    enum Action { INSTALL, RECOVER }
    enum Verdict { READY, CHANGED, UNCHANGED, STALE, DENIED, INELIGIBLE, UNAVAILABLE, MISSING_STAGE, NO_SPACE }

    @FunctionalInterface
    interface Access {
        /** Live server checks for the selected local arm or the station's current path and authority. */
        boolean allows(ServerPlayer actor, AbstractContainerMenu menu, CopperlineConduitEntity node, Key key);
    }

    // Source capability and control only. A usable source says nothing about actual delivery or demand.
    record Reading(Key key, int installed, boolean configured, boolean usable, boolean signalUnknown) {
        Reading(Key key, int installed, boolean configured, boolean usable) {
            this(key, installed, configured, usable, false);
        }
    }

    /** Keep an installation bound to the quoted source without retaining an unloaded machine or chunk. */
    private record Endpoint(BlockPos at, BlockState state, WeakReference<?> owner) {
        static Endpoint of(ServerLevel level, BlockPos at) {
            var chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
            if (chunk == null) return null;
            var state = level.getBlockState(at);
            var entity = level.getBlockEntity(at);
            // Some sources (including Springs) expose the capability on the block itself.
            if (entity == null && state.hasBlockEntity()) return null;
            return new Endpoint(at, state, new WeakReference<>(entity == null ? chunk : entity));
        }

        boolean current(ServerLevel level) {
            var original = owner.get();
            if (original == null || !Postmark.loaded(level, at)) return false;
            if (original instanceof BlockEntity be)
                return !be.isRemoved() && level.getBlockEntity(at) == be
                        && level.getBlockState(at).is(state.getBlock())
                        && (!(state.getBlock() instanceof ChestBlock) || level.getBlockState(at) == state);
            return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == original
                    && level.getBlockState(at) == state && level.getBlockEntity(at) == null;
        }
    }

    // NeoForge resolves the other side of a double chest from a capability query on either half.
    static final class Source {
        private final Endpoint near, other;

        private Source(Endpoint near, Endpoint other) {
            this.near = near;
            this.other = other;
        }

        BlockPos near() { return near.at(); }
        BlockPos other() { return other == null ? null : other.at(); }

        private static Source capture(ServerLevel level, BlockPos at, ServerPlayer actor) {
            if (actor != null && (actor.serverLevel() != level || !ConduitWorldAccess.permitted(actor, at))) return null;
            var near = Endpoint.of(level, at);
            if (near == null) return null;
            var state = near.state();
            if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
                return new Source(near, null);
            var far = at.relative(ChestBlock.getConnectedDirection(state));
            if (actor == null || !ConduitWorldAccess.permitted(actor, far)) return null;
            var other = Endpoint.of(level, far);
            if (other == null || !other.state().is(state.getBlock())
                    || other.state().getValue(ChestBlock.TYPE) != state.getValue(ChestBlock.TYPE).getOpposite()
                    || other.state().getValue(ChestBlock.FACING) != state.getValue(ChestBlock.FACING)) return null;
            return new Source(near, other);
        }

        private boolean current(ServerLevel level) {
            return near.current(level) && (other == null || other.current(level));
        }

        /** Identity and silent permissions only. The station separately guards tracking, path and order. */
        boolean current(ServerPlayer actor, CopperlineConduitEntity node, Key key) {
            var at = node.getBlockPos();
            var level = actor.serverLevel();
            return near().equals(at.relative(key.arm())) && node.getLevel() == level && !node.isRemoved()
                    && ConduitWorldAccess.permitted(actor, at) && level.getBlockEntity(at) == node
                    && ConduitWorldAccess.permitted(actor, near())
                    && (other == null || ConduitWorldAccess.permitted(actor, other()))
                    && current(level);
        }
    }

    /**
     * Capture endpoint identity without resolving a handler. This is not an authorization token.
     * A delayed order must bind its viewer, menu, node, port revision, key and path separately.
     * Check tracking of both addresses, guard reads on both sides and include the original
     * Source.current in installation Access. A return does not depend on a source.
     */
    static Source source(ServerPlayer actor, CopperlineConduitEntity node, Key key) {
        var at = node.getBlockPos();
        var level = actor.serverLevel();
        if (node.getLevel() != level || node.isRemoved() || !ConduitWorldAccess.permitted(actor, at)
                || level.getBlockEntity(at) != node) return null;
        return Source.capture(level, at.relative(key.arm()), actor);
    }

    /** A missing or stale pin suppresses capability queries. It cannot establish that a source is idle. */
    static Reading inspect(ServerPlayer actor, CopperlineConduitEntity node, Key key, Source pin) {
        return inspect(actor.serverLevel(), node, key, pin != null && pin.current(actor, node, key) ? pin : null);
    }

    static Reading inspect(ServerPlayer actor, CopperlineConduitEntity node, Key key) {
        return inspect(actor.serverLevel(), node, key, source(actor, node, key));
    }

    static Reading inspect(ServerLevel level, CopperlineConduitEntity node, Key key) {
        return inspect(level, node, key, node.getLevel() == level
                ? Source.capture(level, node.getBlockPos().relative(key.arm()), null) : null);
    }

    private static Reading inspect(ServerLevel level, CopperlineConduitEntity node, Key key, Source source) {
        return examine(level, node, key, source).reading();
    }

    private static int signal(ServerLevel level, BlockPos at, ConduitPort port) {
        if (port.control == ConduitPort.Control.ALWAYS) return 0;
        if (port.signalChannel >= 0) return ConduitRedstone.sampledLevel(level, at, port.signalChannel);
        return !ConduitRedstone.signalAreaLoaded(level, at) ? -1 : level.hasNeighborSignal(at) ? 15 : 0;
    }

    // Only used synchronously. Keep the rule that provided a usable handler, not a
    // sibling of the same color with a different target face.
    private record Inspection(Reading reading, ConduitPort rule) {}

    private static Inspection examine(ServerLevel level, CopperlineConduitEntity node, Key key, Source source) {
        var at = node.getBlockPos();
        var from = at.relative(key.arm());
        boolean configured = false, unknown = false;
        boolean open = node.getLevel() == level && !node.isRemoved() && Postmark.loaded(level, at)
                && level.getBlockEntity(at) == node && Postmark.loaded(level, from) && node.supportsDomain(key.domain())
                && !node.isSideClosed(key.arm()) && !(key.domain() == ConduitDomain.ITEM && node.fitted(key.arm()));
        for (var port : node.routes(key.domain(), key.arm())) {
            if (!port.extract || key.domain() != ConduitDomain.ENERGY && port.extractChannel != key.color()) continue;
            configured = true;
            if (!open || source == null || port.control == ConduitPort.Control.NEVER) continue;
            int sample = signal(level, at, port);
            if (sample < 0) {
                unknown = true;
                continue;
            }
            if (!port.allows(sample)) continue;
            if (!source.current(level)) break;
            boolean usable = switch (key.domain()) {
                case ITEM -> allowsItemOutput(level, from, port.target)
                        && level.getCapability(Capabilities.ItemHandler.BLOCK, from, port.target) != null;
                case FLUID -> !(level.getBlockEntity(from) instanceof GardenPotEntity)
                        && level.getCapability(Capabilities.FluidHandler.BLOCK, from, port.target) != null;
                case ENERGY -> {
                    var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, from, port.target);
                    yield power != null && power.canExtract();
                }
                default -> false;
            };
            if (usable) {
                if (!source.current(level)) break;
                return new Inspection(new Reading(key, node.hardware().count(key), true, true), port);
            }
        }
        return new Inspection(new Reading(key, node.hardware().count(key), configured, false, unknown), null);
    }

    // Some handlers are present for insertion only. Check known roles on the rule's target
    // face, without looking for stock or simulating extraction. An empty output is still valid.
    private static boolean allowsItemOutput(ServerLevel level, BlockPos from, Direction target) {
        var table = ProjectTableEntity.at(level, from);
        if (table != null) return StationItemTransfer.sends(table.sideMode(target));
        var machine = level.getBlockEntity(from);
        if (machine instanceof IntegratedKilnEntity kiln) return kiln.sideMode(target) == MachineItemSides.Mode.OUTPUT;
        if (machine instanceof AbstractMechanicalGolemEntity) return false;
        if (level.getBlockState(from).is(Blocks.COMPOSTER)) return target == Direction.DOWN;
        return target != Direction.UP || !(machine instanceof FuelGeneratorEntity || machine instanceof RollCrusherEntity
                || machine instanceof HydraulicWashingChamberEntity || machine instanceof DryRefinerEntity);
    }

    record Offer(Verdict verdict, Preview preview) {}

    static Offer offer(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node,
                       Key key, Action action, Access access) {
        if (!node.getBlockState().is(SolarThermalContent.CONDUIT.get())) return new Offer(Verdict.INELIGIBLE, null);
        var preview = new Preview(player, menu, node, key, action, access);
        var verdict = preview.check(player, menu, node, false);
        return new Offer(verdict, verdict == Verdict.READY ? preview : null);
    }

    static final class Preview {
        private final WeakReference<ServerPlayer> actor;
        private final WeakReference<AbstractContainerMenu> session;
        private final WeakReference<CopperlineConduitEntity> conduit;
        private final WeakReference<ServerLevel> world;
        private final long revision, expires;
        private final Key key;
        private final int installed;
        private final Action action;
        private final Access access;
        private Source source;
        private boolean used;

        private Preview(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node,
                        Key key, Action action, Access access) {
            actor = new WeakReference<>(player);
            session = new WeakReference<>(menu);
            conduit = new WeakReference<>(node);
            world = new WeakReference<>(player.serverLevel());
            revision = node.portRevision();
            expires = player.serverLevel().getGameTime() + 200;
            this.key = key;
            installed = node.hardware().count(key);
            this.action = java.util.Objects.requireNonNull(action);
            this.access = access;
        }

        Key key() { return key; }
        int installed() { return installed; }
        Action action() { return action; }

        Verdict commit(ServerPlayer player, AbstractContainerMenu menu) {
            if (used) return Verdict.STALE;
            used = true;
            return check(player, menu, conduit.get(), true);
        }

        private boolean current(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node,
                                ServerLevel level) {
            if (node == null || node.isRemoved() || node.getLevel() != level || actor.get() != player
                    || world.get() != level || session.get() != menu || player.containerMenu != menu
                    || !player.isAlive() || player.isRemoved() || !menu.getCarried().isEmpty()
                    || level.getGameTime() > expires || node.portRevision() != revision
                    || source != null && !source.current(level)
                    || node.hardware().count(key) != installed) return false;
            var at = node.getBlockPos();
            return Postmark.loaded(level, at) && Postmark.loaded(level, at.relative(key.arm()))
                    && level.getBlockEntity(at) == node && level.getBlockState(at).is(SolarThermalContent.CONDUIT.get());
        }

        private boolean permitted(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node) {
            var at = node.getBlockPos();
            return ConduitWorldAccess.permitted(player, at)
                    && ConduitWorldAccess.permitted(player, at.relative(key.arm()))
                    && (source == null || source.other() == null || ConduitWorldAccess.permitted(player, source.other()))
                    && ConduitMenu.mayEditArm(player, node, key.arm(), key.domain())
                    && access.allows(player, menu, node, key) && menu.stillValid(player);
        }

        private Verdict check(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node, boolean apply) {
            var level = player.serverLevel();
            if (!current(player, menu, node, level)) return Verdict.STALE;
            if (!permitted(player, menu, node)) return Verdict.DENIED;
            if (!current(player, menu, node, level)) return Verdict.STALE;
            boolean buying = action == Action.INSTALL;
            // Never charge for a stage that would do nothing. Fluid and FE extraction have no stage service.
            if (buying && key.domain() != ConduitDomain.ITEM) return Verdict.INELIGIBLE;
            if (buying ? installed == ConduitHardware.MAX : installed == 0) return Verdict.UNCHANGED;
            ConduitPort rule = null;
            if (buying) {
                if (!apply) source = Source.capture(level, node.getBlockPos().relative(key.arm()), player);
                if (source == null) return Verdict.UNAVAILABLE;
                rule = examine(level, node, key, source).rule();
                if (rule == null) return Verdict.UNAVAILABLE;
                // A capability provider can invalidate reach or a station path without changing this block.
                if (!current(player, menu, node, level)) return Verdict.STALE;
                if (!permitted(player, menu, node)) return Verdict.DENIED;
            }
            if (apply) {
                var at = node.getBlockPos();
                if (!IntegrationContent.mayModify(player, at, InteractionHand.MAIN_HAND)
                        || !IntegrationContent.mayModify(player, at.relative(key.arm()), InteractionHand.MAIN_HAND)
                        || buying && source.other() != null
                        && !IntegrationContent.mayModify(player, source.other(), InteractionHand.MAIN_HAND))
                    return Verdict.DENIED;
            }
            if (!current(player, menu, node, level)) return Verdict.STALE;
            if (apply && rule != null && rule.control != ConduitPort.Control.ALWAYS) {
                // Capability and permission calls can change power without editing the arm.
                int sample = signal(level, node.getBlockPos(), rule);
                if (sample < 0 || !rule.allows(sample)) return Verdict.UNAVAILABLE;
                if (!current(player, menu, node, level)) return Verdict.STALE;
            }
            var part = ConduitHardware.stage();
            var inventory = player.getInventory();
            int slot = -1;
            for (int i = 0; i < inventory.items.size(); i++) {
                var stack = inventory.items.get(i);
                if (stack.isEmpty()) {
                    if (!buying && slot < 0) slot = i;
                } else if (ItemStack.isSameItemSameComponents(stack, part)
                        && (buying || stack.getCount() < inventory.getMaxStackSize(stack))) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) return buying ? Verdict.MISSING_STAGE : Verdict.NO_SPACE;
            if (!apply) return Verdict.READY;
            int change = buying ? 1 : -1;
            var next = node.hardware().with(key, installed + change);
            int remaining = inventory.items.get(slot).getCount() - change;
            // Both values are prepared before the first write. No handler calls, insertion tails or floor fallback.
            inventory.items.set(slot, remaining == 0 ? ItemStack.EMPTY : part.copyWithCount(remaining));
            node.hardwareChanged(next);
            inventory.setChanged();
            return Verdict.CHANGED;
        }
    }
}
