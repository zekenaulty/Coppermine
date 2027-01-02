package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Durable state belongs to the dock. A body never owns a second copy of the shipment or fittings. */
final class BuilderTrip {
    private final ArtisanGolemEntity dock;
    private final GolemMobility drive;
    private ItemStack rotor = ItemStack.EMPTY;
    private ItemStack load = ItemStack.EMPTY;
    private BlockPos exit, target, last;
    private Direction heading;
    private long retry;
    private String delay = "";

    BuilderTrip(ArtisanGolemEntity dock) {
        this.dock = dock;
        drive = dock.mobility;
    }

    boolean active() { return exit != null; }
    boolean packed() { return !load.isEmpty() || !rotor.isEmpty(); }
    boolean fitted() { return !rotor.isEmpty(); }
    ItemStack load() { return load.copy(); }
    BlockPos target() { return target; }
    BlockPos exit() { return exit; }

    void fit(ServerPlayer player, ItemStack held) {
        if (drive.away()) {
            Copperline.say(player, "Wait for the Construction Golem to dock.");
            return;
        }
        if (fitted()) {
            player.getInventory().placeItemBackInInventory(rotor);
            rotor = ItemStack.EMPTY;
            Copperline.say(player, "Companion Rotor removed.");
        } else {
            if (!held.is(CompanionContent.ROTOR.get())) return;
            rotor = held.copyWithCount(1);
            held.consume(1, player);
            Copperline.say(player, "Companion Rotor fitted. Fit a Spring Cell and assign with paper.");
        }
        restart();
        dock.setChanged();
        dock.sendData();
    }

    void cancel() {
        if (!active()) return;
        if (drive.recallBuilder()) exit = target = null;
    }

    void restart() {
        retry = 0;
        last = null;
        heading = null;
    }

    int priority(BlockPos pos) {
        var from = last == null ? dock.getBlockPos() : last;
        if (heading != null && pos.equals(from.relative(heading))) return 0;
        if (heading != null && pos.equals(from.relative(heading.getClockWise()))) return 1;
        return 2 + from.distManhattan(pos);
    }

    boolean unload(GolemWorkstation ws) {
        if (load.isEmpty()) return true;
        var table = ws.drawer(dock.getLevel());
        if (table != null) {
            load = table.depositDrawer(-1, load, false);
            dock.setChanged();
        }
        return load.isEmpty();
    }

    String dispatch(ProjectTableEntity table, BlockPos pos, ItemStack sample, int count) { return dispatch(table, pos, sample, 1, count); }

    /** Never leave with less than the first position takes. */
    String dispatch(ProjectTableEntity table, BlockPos pos, ItemStack sample, int least, int count) {
        var level = dock.getLevel();
        if (level.getGameTime() < retry) return delay;
        if (drive.fittings.getStackInSlot(0).isEmpty()) return "Refit the Spring Cell";
        if (drive.charge() < drive.reserve(pos)) return "Winding Spring Cell · need " + drive.reserve(pos) + " DU";
        if (!load.isEmpty() || drive.away()) return "Return supplies to the station first";
        var face = dock.facing();
        for (var side : new Direction[]{face, face.getClockWise(), face.getCounterClockWise(), face.getOpposite()}) {
            var start = dock.getBlockPos().relative(side);
            if (BuilderMotion.walkable(level, start)) {
                exit = start;
                break;
            }
        }
        if (exit == null) return "Clear a level path beside the dock";
        // One drawer may hold less than the total spendable quantity. Take at most one normal courier load.
        for (int n = Math.min(16, count); n >= least && load.isEmpty(); n--)
            load = table.tryWithdrawMatching(s -> ItemStack.isSameItemSameComponents(s, sample), n);
        if (load.isEmpty() || !drive.launchBuilder(exit)) {
            exit = null;
            unload(table);
            return "Check stock and clear the dock exit";
        }
        aim(pos);
        return drive.status();
    }

    void aim(BlockPos pos) {
        target = pos;
        drive.state("Construction Golem · " + load.getCount() + " × " + load.getHoverName().getString()
                + " → " + pos.toShortString());
        dock.setChanged();
    }

    void spent(BlockPos pos) { spent(pos, 1, ItemStack.EMPTY); }

    /** An emptied bucket or a replaced part rides home in the same custody as the load it came from. */
    void spent(BlockPos pos, int count, ItemStack back) {
        load.shrink(count);
        if (!back.isEmpty()) load = back.copy();
        if (last != null && last.distManhattan(pos) == 1 && last.getY() == pos.getY())
            heading = Direction.fromDelta(pos.getX() - last.getX(), 0, pos.getZ() - last.getZ());
        last = pos;
        target = null;
        dock.setChanged();
    }

    private void pause(String reason) {
        delay = reason;
        retry = dock.getLevel().getGameTime() + 120;
        drive.returnHome(reason + " · returning");
    }

    void step(MobileGolem body) {
        boolean outbound = drive.phase() == GolemMobility.Phase.OUTBOUND;
        var job = dock.buildOrder();
        var owner = job == null ? null : GolemOperator.at((net.minecraft.server.level.ServerLevel) body.level(), job.owner());
        if (outbound && (owner == null || !job.mobile()
                || !job.current(job.plot(owner))
                || dock.isPausedByRedstone() || dock.workRpm() == 0 || dock.isOverStressed()
                || target == null || load.isEmpty())) {
            drive.returnHome("Construction paused · returning with supplies");
            outbound = false;
        }
        if (body.tripTicks() % 40 == 1 && owner != null && !(owner instanceof GolemOperator))
            owner.displayClientMessage(Component.literal(drive.status()), true);
        if (body.tripTicks() % 20 == 1) body.refreshEquipment(dock);
        body.showBuilder(fitted(), load);
        var goal = outbound ? target : exit;
        var motion = body.buildMotion;
        switch (motion.travelTo(body, goal, outbound, fitted())) {
            case MOVING -> { }
            case BLOCKED -> {
                if (outbound) pause("No route to " + target.toShortString()
                        + (fitted() ? " · clear flight path" : " · clear a path or fit a Companion Rotor"));
                else drive.state("Return blocked · clear " + exit.toShortString() + " or pack the dock");
            }
            case ARRIVED -> {
                if (!outbound) {
                    exit = target = null;
                    drive.dockBuilder(body);
                    return;
                }
                var ws = dock.resolveWorkstation();
                if (ws == null) {
                    pause("Check station connection");
                    return;
                }
                String result = job.advance(owner, dock, ws, body);
                if (result != null && target == null && !load.isEmpty())
                    result = job.advance(owner, dock, ws, body);
                if (result == null) {
                    dock.endBuild();
                    drive.returnHome("Construction ended · returning");
                } else if (load.isEmpty()) drive.returnHome("Returning for supplies");
                else if (target == null) drive.returnHome(result);
                else if (goal.equals(target)) pause(result);
            }
        }
    }

    void saveCargo(CompoundTag tag, HolderLookup.Provider regs) {
        if (!rotor.isEmpty()) tag.put("BuilderRotor", rotor.save(regs));
        if (!load.isEmpty()) tag.put("BuilderLoad", load.save(regs));
    }

    void readCargo(CompoundTag tag, HolderLookup.Provider regs) {
        rotor = ItemStack.parseOptional(regs, tag.getCompound("BuilderRotor"));
        load = ItemStack.parseOptional(regs, tag.getCompound("BuilderLoad"));
    }

    void save(CompoundTag tag) {
        if (exit != null) tag.putLong("BuilderExit", exit.asLong());
        if (target != null) tag.putLong("BuilderTarget", target.asLong());
        if (last != null) tag.putLong("BuilderLast", last.asLong());
        if (heading != null) tag.putString("BuilderHeading", heading.getName());
    }

    void read(CompoundTag tag) {
        exit = tag.contains("BuilderExit") ? BlockPos.of(tag.getLong("BuilderExit")) : null;
        target = tag.contains("BuilderTarget") ? BlockPos.of(tag.getLong("BuilderTarget")) : null;
        last = tag.contains("BuilderLast") ? BlockPos.of(tag.getLong("BuilderLast")) : null;
        heading = Direction.byName(tag.getString("BuilderHeading"));
    }
}
