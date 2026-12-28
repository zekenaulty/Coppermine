package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.EmptyFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** #681 test fixture. The only balances are in the reserve and the drive. */
@EventBusSubscriber(modid = "coppermine", bus = EventBusSubscriber.Bus.MOD)
public final class SteamQuarryTransfer {
    private static final FluidType TYPE = new FluidType(FluidType.Properties.create());
    private static Fluid marker;

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        var id = Copperline.id("qa_quarry_transfer");
        event.register(NeoForgeRegistries.Keys.FLUID_TYPES, id, () -> TYPE);
        // A distinct identity for the scheduled typed drain. Inherit air for both block and bucket.
        event.register(Registries.FLUID, id, () -> marker = new EmptyFluid() {
            @Override public FluidType getFluidType() { return TYPE; }
            @Override protected boolean isEmpty() { return false; }
            @Override public boolean isSource(FluidState state) { return true; }
            @Override public int getAmount(FluidState state) { return 8; }
        });
    }

    private static boolean clean(FluidStack stack) {
        return !stack.isEmpty() && stack.is(marker) && stack.isComponentsPatchEmpty();
    }

    private final ServerLevel level;
    private final BlockPos source, sink;
    private final SteamReserve reserve;
    private final SteamTrialDrive.Drive drive;
    private final CopperlineConduitEntity near, far;
    private final Outlet outlet = new Outlet();
    private final Intake intake = new Intake();
    private FluidStack ticket;
    private boolean receiving;
    private boolean closed = true;
    private int limit = Integer.MAX_VALUE;
    private int attempts, lastOffer, received;

    static SteamQuarryTransfer connect(ServerLevel level, BlockPos source, SteamReserve reserve, SteamTrialDrive.Drive drive) {
        return new SteamQuarryTransfer(level, source.immutable(), reserve, drive, false);
    }

    static boolean canReattach(ServerLevel level, BlockPos source, SteamCheckpoint lot) {
        var from = level.getCapability(Capabilities.FluidHandler.BLOCK, source, Direction.EAST);
        var to = level.getCapability(Capabilities.FluidHandler.BLOCK, source.east(14), Direction.WEST);
        // A reloaded endpoint has no transient handler. Never overwrite a different attachment.
        return (from == null || from instanceof Outlet out && lot.replaces(out.owner()))
                && (to == null || to instanceof Intake in && lot.replaces(in.owner()));
    }

    static SteamQuarryTransfer reattach(ServerLevel level, BlockPos source, SteamReserve reserve, SteamTrialDrive.Drive drive) {
        return new SteamQuarryTransfer(level, source.immutable(), reserve, drive, true);
    }

    private SteamQuarryTransfer(ServerLevel level, BlockPos source, SteamReserve reserve, SteamTrialDrive.Drive drive,
                                boolean reattach) {
        this.level = level;
        this.source = source;
        this.sink = source.east(14);
        this.reserve = reserve;
        this.drive = drive;
        if (reattach) {
            // The checkpoint has already verified both attachments and the original pair.
            near = (CopperlineConduitEntity) level.getBlockEntity(source.east());
            far = (CopperlineConduitEntity) level.getBlockEntity(sink.west());
            ConduitTestEndpoint.place(level, source, 1, 1).receiver = outlet;
            ConduitTestEndpoint.place(level, sink, 1, 1).receiver = intake;
            limit = 0;
            closed = false;
            return;
        }
        ConduitTestEndpoint.place(level, source, 1, 1).receiver = outlet;
        ConduitTestEndpoint.place(level, sink, 1, 1).receiver = intake;
        near = remote(source.east());
        far = remote(sink.west());
        RemotePair.connect(level, near, far, true);
        var pull = near.port(ConduitDomain.FLUID, Direction.WEST);
        pull.extract = true;
        pull.speed = 0; // 125 mB per scheduled five-tick opportunity.
        far.port(ConduitDomain.FLUID, Direction.EAST).insert = true;
        far.portsChanged();
        near.portsChanged();
        closed = false;
    }

    private CopperlineConduitEntity remote(BlockPos pos) {
        if (!level.setBlockAndUpdate(pos, SolarThermalContent.REMOTE.get().defaultBlockState())
                || !(level.getBlockEntity(pos) instanceof CopperlineConduitEntity node))
            throw new IllegalStateException("Expected a fresh remote conduit at " + pos);
        return node;
    }

    private boolean paired() {
        return !near.isRemoved() && !far.isRemoved() && level.hasChunkAt(near.getBlockPos())
                && level.getBlockEntity(near.getBlockPos()) == near && far.getBlockPos().equals(RemotePair.peer(near))
                && level.getBlockEntity(far.getBlockPos()) == far;
    }

    boolean live() {
        // A new attachment can replace a handler even on the same block entity.
        return !closed && drive.accepts(this) && paired() && level.hasChunkAt(source) && level.hasChunkAt(sink)
                && drive.getLevel() == level && !drive.isRemoved() && level.hasChunkAt(drive.getBlockPos())
                && level.getBlockEntity(drive.getBlockPos()) == drive
                && level.getCapability(Capabilities.FluidHandler.BLOCK, source, Direction.EAST) == outlet
                && level.getCapability(Capabilities.FluidHandler.BLOCK, sink, Direction.WEST) == intake;
    }

    void disconnect() {
        boolean attached = live();
        closed = true;
        if (attached) RemotePair.connect(level, near, far, false);
    }

    void limit(int maxPerCommit) { limit = Math.max(0, maxPerCommit); }
    boolean receiving() { return receiving; }
    int received() { return received; }
    int attempts() { return attempts; }
    int lastOffer() { return lastOffer; }

    // ConduitTestEndpoint exposes a FluidTank. Project the actual balance instead of copying it into storage.
    private abstract class Port extends FluidTank {
        Port() { super(SteamReserve.CAPACITY, SteamQuarryTransfer::clean); }
        SteamCheckpoint owner() { return drive.checkpoint(); }
        abstract int balance();
        @Override public int getFluidAmount() { return live() ? balance() : 0; }
        @Override public FluidStack getFluid() { return stack(getFluidAmount()); }
        @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? getFluid() : FluidStack.EMPTY; }
        @Override public boolean isEmpty() { return getFluidAmount() == 0; }
        @Override public int getSpace() { return getCapacity() - getFluidAmount(); }
        @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    }

    private static FluidStack stack(int amount) {
        return amount <= 0 ? FluidStack.EMPTY : new FluidStack(marker, amount);
    }

    private final class Outlet extends Port implements ConduitFluidOutlet {
        @Override int balance() { return reserve.steam(); }

        @Override public FluidStack drain(FluidStack request, FluidAction action) {
            return clean(request) ? drain(request.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override public FluidStack drain(int amount, FluidAction action) {
            return action.simulate() && ticket == null ? stack(Math.min(amount, getFluidAmount())) : FluidStack.EMPTY;
        }

        @Override public int deliverTo(FluidStack request, IFluidHandler receiver) {
            if (receiver != intake || ticket != null || !clean(request) || request.getAmount() > getFluidAmount()) return 0;
            int used = reserve.supply(request.getAmount(), offer -> {
                // Only the exact stack passed down this synchronous call can reach the drive.
                ticket = stack(offer);
                try {
                    return receiver.fill(ticket, EXECUTE);
                } finally {
                    ticket = null;
                }
            });
            received += used;
            if (used > 0) drive.recordPayment();
            return used;
        }
    }

    private final class Intake extends Port {
        @Override int balance() { return drive.remaining(); }

        @Override public int fill(FluidStack request, FluidAction action) {
            if (!clean(request) || !live()) return 0;
            if (action.simulate()) return Math.min(request.getAmount(), drive.room());
            if (request != ticket) return 0;
            ticket = null;
            attempts++;
            lastOffer = request.getAmount();
            receiving = true;
            try {
                return drive.fill(Math.min(lastOffer, limit));
            } finally {
                receiving = false;
            }
        }
    }

    /** Exercise the retained handles before or after disconnect, without advancing the scheduler. */
    void checkGuards(GameTestHelper h, boolean connected) {
        h.assertTrue(live() == connected, "unexpected endpoint liveness");
        int stock = reserve.steam(), balance = drive.remaining(), count = attempts;
        var one = stack(1);
        var named = one.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("unpaid"));
        var other = new FluidTank(1);
        h.assertTrue(marker != Fluids.EMPTY && marker.getBucket() == Items.AIR
                && marker.defaultFluidState().createLegacyBlock().isAir(), "marker can enter the world");
        h.assertTrue(outlet.drain(one, EXECUTE).isEmpty() && outlet.drain(1, EXECUTE).isEmpty()
                && outlet.fill(one, EXECUTE) == 0 && intake.fill(one, EXECUTE) == 0
                && intake.drain(one, EXECUTE).isEmpty() && intake.drain(1, EXECUTE).isEmpty()
                && intake.fill(new FluidStack(Fluids.WATER, 1), SIMULATE) == 0
                && outlet.deliverTo(one, other) == 0 && other.isEmpty()
                && outlet.deliverTo(named, intake) == 0 && outlet.deliverTo(stack(stock + 1), intake) == 0,
                "unpaid or foreign transfer");
        if (live()) h.assertTrue(outlet.drain(one, SIMULATE).getAmount() == Math.min(stock, 1)
                && intake.fill(one, SIMULATE) == Math.min(drive.room(), 1), "probe changed the offer");
        else h.assertTrue(outlet.drain(one, SIMULATE).isEmpty() && intake.fill(one, SIMULATE) == 0
                && outlet.deliverTo(one, intake) == 0, "stale handlers still connected");
        h.assertTrue(reserve.steam() == stock && drive.remaining() == balance && attempts == count, "probe changed payment");
    }
}
