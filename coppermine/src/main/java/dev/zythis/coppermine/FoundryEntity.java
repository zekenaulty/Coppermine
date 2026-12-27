package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
    private long evaluated = Long.MIN_VALUE;
    private long lastStep = Long.MIN_VALUE;
    private Status status = Status.UNFORMED;
    private FoundryScene scene = FoundryScene.LOOSE;
    private float previousTip;
    private long received;

    FoundryEntity(BlockPos pos, BlockState state) {
        super(FoundryContent.ENTITY.get(), pos, state);
    }

    @Override public float calculateStressApplied() {
        return lastStressApplied = (float) BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get());
    }

    boolean formed() {
        return level != null && level.isClientSide ? scene.stage() != FoundryScene.Stage.LOOSE : owner != null;
    }
    UUID owner() { return owner; }
    public Direction front() { return getBlockState().getValue(FoundryBlock.FACING); }
    public FoundryScene scene() { return scene; }

    /** Interpolate only between two paid readings. A stop snaps to the last accepted position. */
    public float tip(float partialTick) {
        if (!scene.pouring() || level == null) return scene.tipped();
        float elapsed = level.getGameTime() - received + partialTick;
        return net.minecraft.util.Mth.clampedLerp(previousTip, scene.tipped(), elapsed / 4);
    }

    private void show() {
        var next = FoundryScene.of(charge, status, dry);
        if (!next.equals(scene)) {
            scene = next;
            sendData();
        }
    }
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
        show();
        level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, .65f, .72f);
        return true;
    }

    void unform() {
        owner = null;
        dry = 0;
        source = null;
        status = Status.UNFORMED;
        DryRefinerControls.setActive(this, false);
        setChanged();
        show();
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
        show();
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
        show();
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
        show();
        return true;
    }

    void paidHeat(SolarHearthEntity hearth) {
        if (!formed() || isRemoved() || hearth.getLevel() != level || !hearth.getBlockPos().equals(worldPosition.below())) return;
        source = hearth;
        delivery = level.getGameTime();
    }

    boolean hot() {
        return source != null && paidAt(level.getGameTime());
    }

    // Player menus can broadcast before this tick's block entities. On that one boundary
    // display the last completed reading. Admission and all motion still require hot().
    boolean menuHot() {
        if (source == null) return false;
        long now = level.getGameTime();
        boolean pending = delivery != now && evaluated != now && now % SolarThermalNetwork.STEP_TICKS == 0;
        return paidAt(pending ? now - 1 : now);
    }

    private boolean paidAt(long tick) {
        return delivery <= tick && tick - delivery < SolarThermalNetwork.STEP_TICKS
                && !source.isRemoved() && level.getBlockEntity(worldPosition.below()) == source && source.suppliesHeat();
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
        if (now % SolarThermalNetwork.STEP_TICKS == 0) {
            if (server.getBlockEntity(worldPosition.below()) instanceof SolarHearthEntity)
                SolarThermalNetwork.tickEndpoint(server, worldPosition.below());
            evaluated = now;
        }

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
                    var before = charge.phase();
                    charge.advance(getSpeed(), delivery == now);
                    effects(server, before);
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
        // Service changes must reach the aisle immediately. Only moving parts need periodic updates.
        if (status != scene.status() || status == Status.MELT && delivery == now
                || now % 4 == 0 && (status == Status.DRY || status == Status.TIP || status == Status.QUENCH)) show();
    }

    private void effects(ServerLevel server, FoundryCharge.Phase before) {
        var right = front().getCounterClockWise();
        var mold = worldPosition.relative(right).above();
        if (before != charge.phase()) {
            var sound = switch (charge.phase()) {
                case TIP -> SoundEvents.LAVA_POP;
                case QUENCH -> SoundEvents.FIRE_EXTINGUISH;
                default -> SoundEvents.ANVIL_LAND;
            };
            server.playSound(null, mold, sound, SoundSource.BLOCKS, .5f, 1.25f);
        }
        if (before == FoundryCharge.Phase.QUENCH && charge.water() % 100 == 0) {
            double along = .35 + 1.9 * (1 - (double) charge.water() / FoundryCharge.WATER);
            var bed = worldPosition.getCenter().add(front().getStepX() * 11.25 / 16, .75,
                    front().getStepZ() * 11.25 / 16);
            server.sendParticles(ParticleTypes.CLOUD,
                    bed.x + along * right.getStepX(), bed.y, bed.z + along * right.getStepZ(),
                    3, .09, .05, .09, .018);
        }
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
        if (packet) {
            tag.put("Aisle", FoundryScene.of(charge, status, dry).write());
            return;
        }
        tag.put("Charge", charge.save(regs));
        // Creative pick-block can serialize a client entity. Only the server knows the operator.
        if (owner != null) {
            tag.putUUID("Operator", owner);
            tag.putFloat("DryTurn", dry);
        }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.read(tag, regs, packet);
        if (packet) {
            var next = FoundryScene.read(tag.getCompound("Aisle"));
            if (!scene.equals(next)) {
                previousTip = scene.pouring() && next.pouring() ? scene.tipped() : next.tipped();
                received = level == null ? 0 : level.getGameTime();
                scene = next;
            }
            return;
        }
        charge = FoundryCharge.load(tag.getCompound("Charge"), regs);
        owner = tag.hasUUID("Operator") ? tag.getUUID("Operator") : null;
        dry = owner == null ? 0 : net.minecraft.util.Mth.clamp(tag.getFloat("DryTurn"), 0, FoundryCharge.TURN);
        status = owner == null ? Status.UNFORMED : Status.STRUCTURE;
        scene = FoundryScene.of(charge, status, dry);
        source = null;
        evaluated = Long.MIN_VALUE;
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
