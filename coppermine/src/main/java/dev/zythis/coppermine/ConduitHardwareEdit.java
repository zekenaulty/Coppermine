package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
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
    record Reading(Key key, int installed, boolean configured, boolean usable) {}

    static Reading inspect(ServerLevel level, CopperlineConduitEntity node, Key key) {
        var at = node.getBlockPos();
        var from = at.relative(key.arm());
        boolean configured = false, usable = false;
        boolean open = node.getLevel() == level && !node.isRemoved() && Postmark.loaded(level, at)
                && level.getBlockEntity(at) == node && Postmark.loaded(level, from) && node.supportsDomain(key.domain())
                && !node.isSideClosed(key.arm()) && !(key.domain() == ConduitDomain.ITEM && node.fitted(key.arm()));
        for (var port : node.routes(key.domain(), key.arm())) {
            if (!port.extract || key.domain() != ConduitDomain.ENERGY && port.extractChannel != key.color()) continue;
            configured = true;
            if (!open || !enabled(level, node, port)) continue;
            usable = switch (key.domain()) {
                case ITEM -> level.getCapability(Capabilities.ItemHandler.BLOCK, from, port.target) != null;
                case FLUID -> level.getCapability(Capabilities.FluidHandler.BLOCK, from, port.target) != null;
                case ENERGY -> {
                    var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, from, port.target);
                    yield power != null && power.canExtract();
                }
                default -> false;
            };
            if (usable) break;
        }
        return new Reading(key, node.hardware().count(key), configured, usable);
    }

    private static boolean enabled(ServerLevel level, CopperlineConduitEntity node, ConduitPort port) {
        if (port.control == ConduitPort.Control.ALWAYS) return true;
        if (port.control == ConduitPort.Control.NEVER) return false;
        var at = node.getBlockPos();
        if (port.signalChannel < 0) {
            if (!ConduitRedstone.signalAreaLoaded(level, at)) return false;
        } else {
            // Never refresh a signal network for inspection. Refresh can emit power into the world.
            if (!ConduitRedstone.channelLoaded(level, at)
                    || ConduitRedstone.refreshedAt(level, at) != level.getGameTime()) return false;
        }
        return node.allows(level, port);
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
                    || node.hardware().count(key) != installed) return false;
            var at = node.getBlockPos();
            return Postmark.loaded(level, at) && Postmark.loaded(level, at.relative(key.arm()))
                    && level.getBlockEntity(at) == node && level.getBlockState(at).is(SolarThermalContent.CONDUIT.get());
        }

        private boolean permitted(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node) {
            var at = node.getBlockPos();
            return ConduitWorldAccess.permitted(player, at)
                    && ConduitWorldAccess.permitted(player, at.relative(key.arm()))
                    && ConduitMenu.mayEditArm(player, node, key.arm(), key.domain())
                    && access.allows(player, menu, node, key) && menu.stillValid(player);
        }

        private Verdict check(ServerPlayer player, AbstractContainerMenu menu, CopperlineConduitEntity node, boolean apply) {
            var level = player.serverLevel();
            if (!current(player, menu, node, level)) return Verdict.STALE;
            if (!permitted(player, menu, node)) return Verdict.DENIED;
            if (!current(player, menu, node, level)) return Verdict.STALE;
            boolean buying = action == Action.INSTALL;
            if (buying ? installed == ConduitHardware.MAX : installed == 0) return Verdict.UNCHANGED;
            if (buying) {
                if (!inspect(level, node, key).usable()) return Verdict.UNAVAILABLE;
                // A capability provider can invalidate reach or a station path without changing this block.
                if (!current(player, menu, node, level)) return Verdict.STALE;
                if (!permitted(player, menu, node)) return Verdict.DENIED;
            }
            if (apply) {
                var at = node.getBlockPos();
                if (!IntegrationContent.mayModify(player, at, InteractionHand.MAIN_HAND)
                        || !IntegrationContent.mayModify(player, at.relative(key.arm()), InteractionHand.MAIN_HAND))
                    return Verdict.DENIED;
            }
            if (!current(player, menu, node, level)) return Verdict.STALE;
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
