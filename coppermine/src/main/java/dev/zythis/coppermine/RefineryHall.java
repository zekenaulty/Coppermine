package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

/** One placed drive over the existing compact plant. Only the paid job belongs in portable cargo. */
public final class RefineryHall {
    public enum Status { LOOSE, FRAME, SIGNAL, DRIVE, COLD, DRY, READY, DRAWING, RETURN, HELD, STOCK, RECIPE, FAULT }
    final RefineryHallJob job = new RefineryHallJob();
    private final AdvancedRefineryEntity plant;
    private UUID operator;
    private String dimension;
    private Direction facing;
    private float dry;
    private boolean repeat;
    private long lastStep = Long.MIN_VALUE;
    private Status status = Status.LOOSE;
    private int missing = -1;

    RefineryHall(AdvancedRefineryEntity plant) { this.plant = plant; }
    boolean formed() {
        return operator != null && !plant.portable() && plant.getLevel() != null
                && plant.getLevel().dimension().location().toString().equals(dimension);
    }
    boolean repeating() { return formed() && repeat; }
    boolean hot() { return plant.workshopHeat().isAtLeast(HeatLevel.KINDLED); }
    boolean commissioned() { return dry >= RefineryHallJob.TURN; }
    Status status() { return job.fault() ? Status.FAULT : formed() ? status : Status.LOOSE; }
    int missing() { return missing; }
    int dryPercent() { return formed() ? (int)(100 * dry / RefineryHallJob.TURN) : 0; }
    Direction front() { return formed() ? facing : plant.getBlockState().getValue(DryRefinerBlock.FACING); }
    RefineryHallFrame frame(ServerLevel level) { return new RefineryHallFrame(level, plant.getBlockPos(), front()); }

    float stress() {
        // Create's goggles call calculateStressApplied on the client, which only gets the coupling flag.
        return plant.hallCoupled() ? 2 * (float)BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get()) : 0;
    }

    private boolean live(ServerLevel level) {
        return !plant.portable() && !plant.isRemoved() && plant.getLevel() == level
                && Postmark.loaded(level, plant.getBlockPos()) && level.getBlockEntity(plant.getBlockPos()) == plant;
    }

    private boolean service(ServerLevel level) {
        if (job.fault()) status = Status.FAULT;
        else if (frame(level).inspect(operator, null) != null) status = Status.FRAME;
        else if (plant.table().signals.readPause(level)) status = Status.SIGNAL;
        else if (plant.getSpeed() == 0 || plant.isOverStressed()) status = Status.DRIVE;
        else if (!hot()) status = Status.COLD;
        else return true;
        return false;
    }

    void inspect(ServerPlayer player) {
        var frame = frame(player.serverLevel());
        var fault = frame.inspect(formed() ? operator : player.getUUID(), player);
        if (fault == null) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Draw rail clear · "
                    + "Check shaft and Kindled heat at " + plant.getBlockPos().toShortString()), true);
            return;
        }
        var at = fault.pos();
        player.serverLevel().sendParticles(player, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, false,
                at.getX() + .5, at.getY() + .5, at.getZ() + .5, 28, .35, .35, .35, .035);
        player.displayClientMessage(fault.message(), true);
    }

    boolean action(ServerPlayer player, int action) {
        var level = player.serverLevel();
        if (!live(level) || !plant.table().canOpen(player)) return false;
        var frame = frame(level);
        if (action == RefineryHallMenu.RELEASE && formed() && frame.access(player) == null) {
            operator = null;
            dry = 0;
            repeat = false;
            status = Status.LOOSE;
            changed(level, true);
            return true;
        }
        if (action == RefineryHallMenu.STOP) {
            if (!repeating() || frame.access(player) != null) return false;
            repeat = false;
            plant.setChanged();
            return true;
        }
        var fault = frame.inspect(formed() ? operator : player.getUUID(), player);
        if (fault != null) {
            player.displayClientMessage(fault.message(), true);
            return false;
        }
        if (action == RefineryHallMenu.FORM && !formed()) {
            facing = front();
            dimension = level.dimension().location().toString();
            operator = player.getUUID();
            dry = 0;
            repeat = false;
            lastStep = level.getGameTime();
            status = Status.DRY;
            changed(level, true);
            return true;
        }
        if (!formed() || !commissioned() || !service(level)) return false;
        if (action == RefineryHallMenu.REPEAT) {
            if (repeat) return false;
            repeat = true;
            plant.setChanged();
            return true;
        }
        if (action != RefineryHallMenu.DRAW || !job.empty() || repeat) return false;
        start(level);
        changed(level, false);
        return !job.empty();
    }

    private void start(ServerLevel level) {
        List<ItemStack> bill = RefineryHallBill.inputs(IndustrialProfile.active(level.getServer()));
        if (!RefineryHallBill.matchesRecipe(level, bill)) {
            status = Status.RECIPE;
            return;
        }
        missing = job.start(plant.table(), bill);
        status = missing < 0 ? Status.DRAWING : Status.STOCK;
        lastStep = level.getGameTime();
        if (missing < 0) level.playSound(null, frame(level).left(), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, .4f, .8f);
    }

    /** Clear a previous one-shot refusal after a refill without paying for a new draw. */
    private void refreshShortage(ServerLevel level) {
        var bill = RefineryHallBill.inputs(IndustrialProfile.active(level.getServer()));
        if (status == Status.RECIPE && !RefineryHallBill.matchesRecipe(level, bill)) return;
        for (int i = 0; i < bill.size(); i++) {
            var stack = bill.get(i);
            if (plant.table().availableSupply(stack) < stack.getCount()) {
                missing = i;
                status = Status.STOCK;
                return;
            }
        }
        missing = -1;
        status = Status.READY;
    }

    void tick(ServerLevel level) {
        if (!formed()) return;
        long now = level.getGameTime();
        if (now <= lastStep || !live(level)) return;
        // Check stopped stock and a full drawer twice per second. A moving carriage revalidates every step.
        if (commissioned() && (job.empty() && (!repeat || status == Status.STOCK || status == Status.RECIPE)
                || job.ready()) && now % 10 != 0) return;
        lastStep = now;
        var previous = status;
        if (service(level)) {
            if (!commissioned()) {
                dry = Math.min(RefineryHallJob.TURN, dry + Math.min(256, Math.abs(plant.getSpeed())));
                status = Status.DRY;
                plant.setChanged();
            } else if (job.empty()) {
                if (repeat) start(level);
                else if (status == Status.STOCK || status == Status.RECIPE) refreshShortage(level);
                else status = Status.READY;
            } else {
                job.turn(plant.getSpeed());
                status = job.progress() < 75 ? Status.DRAWING : Status.RETURN;
                if (job.ready()) {
                    if (job.deliver(plant.table())) {
                        status = Status.READY;
                        level.playSound(null, frame(level).right(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, .25f, 1.4f);
                    } else status = Status.HELD;
                }
                plant.setChanged();
            }
        }
        if (previous != status || now % 4 == 0 && (status == Status.DRAWING || status == Status.RETURN || status == Status.DRY))
            show(level);
    }

    private void changed(ServerLevel level, boolean coupling) {
        if (coupling) {
            plant.hallStressChanged();
            level.playSound(null, plant.getBlockPos(), formed() ? SoundEvents.IRON_TRAPDOOR_CLOSE
                    : SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, .65f, .75f);
        } else plant.setChanged();
        show(level);
    }

    private void show(ServerLevel level) {
        var left = frame(level).left();
        if (Postmark.loaded(level, left) && level.getBlockEntity(left) instanceof FoundrySupportEntity support)
            support.refreshHall();
    }

    void saveWorld(CompoundTag tag) {
        if (!formed()) return;
        var data = new CompoundTag();
        data.putUUID("Operator", operator);
        data.putLong("Anchor", plant.getBlockPos().asLong());
        data.putString("Dimension", dimension);
        data.putString("Front", facing.getName());
        data.putFloat("DryTurn", dry);
        data.putBoolean("Repeat", repeat);
        tag.put("RefineryHall", data);
    }

    void loadWorld(CompoundTag tag) {
        var data = tag.getCompound("RefineryHall");
        facing = Direction.byName(data.getString("Front"));
        dimension = data.getString("Dimension");
        operator = data.hasUUID("Operator") && data.contains("Anchor") && data.getLong("Anchor") == plant.getBlockPos().asLong()
                && !dimension.isEmpty() && facing != null && facing.getAxis().isHorizontal()
                ? data.getUUID("Operator") : null;
        float prior = data.getFloat("DryTurn");
        // Disk load may run before setLevel. Delay the dimension check until a world is attached.
        dry = operator != null && Float.isFinite(prior) ? Math.clamp(prior, 0f, (float)RefineryHallJob.TURN) : 0;
        repeat = operator != null && data.getBoolean("Repeat");
        lastStep = Long.MIN_VALUE;
        missing = -1;
        status = operator != null ? Status.FRAME : Status.LOOSE;
    }
}
