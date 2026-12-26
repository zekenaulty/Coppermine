package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;

/** The only owner of the casting and its reserved supplies. End supports never mirror this stock. */
public final class FoundryEntity extends KineticBlockEntity {
    public enum Status { UNFORMED, STRUCTURE, SIGNAL, DRIVE, COLD, DRY, MOLD, IRON, WATER, READY, MELT, TIP, QUENCH, OUTPUT, FAULT }

    private UUID owner;
    private FoundryCharge charge = new FoundryCharge();
    private float dry;
    // Receipts belong to this particular hearth, controller and ten-tick window. Never persist them.
    private SolarHearthEntity source;
    private long delivery = Long.MIN_VALUE;
    private long lastStep = Long.MIN_VALUE;
    private Status status = Status.UNFORMED;

    FoundryEntity(BlockPos pos, BlockState state) {
        super(FoundryContent.ENTITY.get(), pos, state);
    }

    @Override public float calculateStressApplied() {
        return lastStressApplied = (float) BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get());
    }

    boolean formed() { return owner != null; }
    UUID owner() { return owner; }
    Direction front() { return getBlockState().getValue(FoundryBlock.FACING); }
    FoundryCharge charge() { return charge; }
    Status status() { return status; }
    boolean commissioned() { return dry >= FoundryCharge.TURN; }

    private boolean access(ServerPlayer player, InteractionHand hand) {
        if (level != player.serverLevel() || isRemoved() || level.getBlockEntity(worldPosition) != this) return false;
        var fault = FoundryStructure.access(player, worldPosition, front(), hand);
        return report(player, fault);
    }

    private static boolean report(ServerPlayer player, FoundryStructure.Fault fault) {
        if (fault != null) {
            var at = fault.pos();
            player.serverLevel().sendParticles(player, net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, false,
                    at.getX() + .5, at.getY() + .5, at.getZ() + .5, 28, .35, .35, .35, .035);
            player.displayClientMessage(fault.message(), true);
        }
        return fault == null;
    }

    private boolean valid(ServerPlayer player, InteractionHand hand) {
        if (!access(player, hand)) return false;
        var fault = FoundryStructure.check(player.serverLevel(), worldPosition, front(), owner == null ? player.getUUID() : owner);
        return report(player, fault);
    }

    boolean form(ServerPlayer player) {
        if (formed() || !valid(player, InteractionHand.MAIN_HAND)) return false;
        owner = player.getUUID();
        dry = 0;
        status = Status.DRY;
        setChanged();
        return true;
    }

    void unform() {
        owner = null;
        dry = 0;
        source = null;
        status = Status.UNFORMED;
        DryRefinerControls.setActive(this, false);
        setChanged();
    }

    boolean release(ServerPlayer player) {
        if (!formed() || !access(player, InteractionHand.MAIN_HAND)) return false;
        unform();
        return true;
    }

    boolean pour(ServerPlayer player) {
        if (!formed() || !commissioned() || !valid(player, InteractionHand.MAIN_HAND)
                || !served() || !charge.pour()) return false;
        // A receipt that enabled the button predates this job.
        lastStep = level.getGameTime();
        status = Status.MELT;
        setChanged();
        return true;
    }

    boolean mold(ServerPlayer player, InteractionHand hand) {
        if (!formed() || !valid(player, hand)) return false;
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            var mold = charge.unfit();
            if (mold.isEmpty()) return false;
            player.setItemInHand(hand, mold);
        } else {
            if (!charge.fit(held)) return false;
            held.consume(1, player);
        }
        setChanged();
        return true;
    }

    boolean service(ServerPlayer player, InteractionHand hand, BlockPos end) {
        if (!formed() || !player.canInteractWithBlock(end, 0) || !valid(player, hand)) return false;
        boolean input = end.equals(FoundryStructure.support(worldPosition, front(), true));
        if (!input && !end.equals(FoundryStructure.support(worldPosition, front(), false))) return false;
        var held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            var stack = charge.take(!input);
            if (stack.isEmpty()) return false;
            player.setItemInHand(hand, stack);
        } else if (input && held.is(Items.IRON_BLOCK)) {
            int n = charge.addIron(held);
            if (n == 0) return false;
            held.consume(n, player);
        } else if (input && (held.is(Items.WATER_BUCKET) || held.is(Items.BUCKET))) {
            boolean fill = held.is(Items.WATER_BUCKET);
            if (held.getCount() != 1 || !ItemStack.isSameItemSameComponents(held, new ItemStack(held.getItem()))
                    || !charge.bucket(fill)) return false;
            if (!player.isCreative()) player.setItemInHand(hand, new ItemStack(fill ? Items.BUCKET : Items.WATER_BUCKET));
        } else return false;
        setChanged();
        return true;
    }

    void paidHeat(SolarHearthEntity hearth) {
        if (!formed() || isRemoved() || hearth.getLevel() != level || !hearth.getBlockPos().equals(worldPosition.below())) return;
        source = hearth;
        delivery = level.getGameTime();
    }

    boolean hot() {
        return source != null && !source.isRemoved() && level.getBlockEntity(worldPosition.below()) == source
                && delivery <= level.getGameTime() && level.getGameTime() - delivery < SolarThermalNetwork.STEP_TICKS
                && source.suppliesHeat();
    }

    private boolean served() {
        return getSpeed() != 0 && hot() && !SolarThermalNetwork.redstoneHold(level, worldPosition);
    }

    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        if (!formed()) {
            DryRefinerControls.setActive(this, false);
            return;
        }
        long now = server.getGameTime();
        // Same paid network window whichever endpoint ticks first. The network coalesces these calls.
        if (now % SolarThermalNetwork.STEP_TICKS == 0 && server.getBlockEntity(worldPosition.below()) instanceof SolarHearthEntity)
            SolarThermalNetwork.tickEndpoint(server, worldPosition.below());

        // Once commissioned, idle machines have no work to credit. Check at the thermal cadence for
        // display only. Every mutation still revalidates synchronously, including the Pour button.
        if (commissioned() && charge.idle() && now % SolarThermalNetwork.STEP_TICKS != 0) return;
        if (charge.phase() == FoundryCharge.Phase.FAULT) status = Status.FAULT;
        else if (FoundryStructure.check(server, worldPosition, front(), owner) != null) status = Status.STRUCTURE;
        else if (charge.full()) status = Status.OUTPUT;
        else if (SolarThermalNetwork.redstoneHold(server, worldPosition)) status = Status.SIGNAL;
        else if (getSpeed() == 0) status = Status.DRIVE;
        else if (!hot()) status = Status.COLD;
        else if (!commissioned()) {
            dry = Math.min(FoundryCharge.TURN, dry + Math.abs(getSpeed()));
            status = Status.DRY;
            setChanged();
        } else if (!charge.idle()) {
            if (now > lastStep) {
                lastStep = now;
                if (charge.phase() != FoundryCharge.Phase.MELT || delivery == now) {
                    charge.advance(getSpeed(), delivery == now);
                    setChanged();
                }
            }
            status = switch (charge.phase()) {
                case MELT -> Status.MELT;
                case TIP -> Status.TIP;
                case QUENCH -> Status.QUENCH;
                case IDLE -> Status.OUTPUT;
                case FAULT -> Status.FAULT;
            };
        } else if (!charge.fitted()) status = Status.MOLD;
        else if (charge.iron() < FoundryCharge.BLOCKS) status = Status.IRON;
        else if (charge.water() < FoundryCharge.WATER) status = Status.WATER;
        else status = Status.READY;
        DryRefinerControls.setActive(this, status == Status.MELT || status == Status.TIP || status == Status.QUENCH);
    }

    int progress() {
        if (!commissioned()) return Math.round(100 * dry / FoundryCharge.TURN);
        return switch (charge.phase()) {
            case MELT -> 100 * charge.heat() / FoundryCharge.HEAT_STEPS;
            case TIP -> Math.round(100 * charge.travel() / (2 * FoundryCharge.TURN));
            case QUENCH -> 100 - 100 * charge.water() / FoundryCharge.WATER;
            default -> charge.full() ? 100 : 0;
        };
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.write(tag, regs, packet);
        tag.put("Charge", charge.save(regs));
        if (formed()) {
            tag.putUUID("Operator", owner);
            tag.putFloat("DryTurn", dry);
        }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.read(tag, regs, packet);
        charge = FoundryCharge.load(tag.getCompound("Charge"), regs);
        owner = tag.hasUUID("Operator") ? tag.getUUID("Operator") : null;
        dry = formed() ? net.minecraft.util.Mth.clamp(tag.getFloat("DryTurn"), 0, FoundryCharge.TURN) : 0;
        source = null;
        lastStep = Long.MIN_VALUE;
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (level != null && charge.loaded())
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(charge.save(level.registryAccess())));
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null && level != null) {
            charge = FoundryCharge.load(data.copyTag(), level.registryAccess());
            setChanged();
        }
    }
}
