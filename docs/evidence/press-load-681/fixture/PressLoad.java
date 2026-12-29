package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** One order, one cartridge, one collector space. Only the heat switch differs. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PressLoad {
    @GameTest(template = "test_room", batch = "press_load", timeoutTicks = 550)
    public static void steady(GameTestHelper h) { new PressLoad(h, false); }

    @GameTest(template = "test_room", batch = "press_load", timeoutTicks = 550)
    public static void restart(GameTestHelper h) { new PressLoad(h, true); }

    private static final int STOP = 80, OPEN = 130, RESUME = 180, END = 320;
    private final NativeBoilerGameTests.Rig rig;
    private final boolean cut;
    private final FluidTank water = new FluidTank(8_000);
    private MechanicalPressBlockEntity press;
    private HopperBlockEntity input, output;
    private IItemHandler depot;
    private long start;
    private int credit, creditAtEnable, stock, accepted, t, expectedBill;
    private int queuedBefore, rawBefore, stamped, delivered;
    private float speedBefore;
    private ItemStack collected = ItemStack.EMPTY;

    private PressLoad(GameTestHelper h, boolean cut) {
        rig = new NativeBoilerGameTests.Rig(h, false);
        this.cut = cut;
        check(IndustrialProfile.active(rig.level.getServer()) == IndustrialProfile.NORMAL, "profile");
        water.fill(new FluidStack(Fluids.WATER, water.getCapacity()), EXECUTE);
        h.startSequence().thenWaitUntil(rig::formed).thenExecute(this::mount)
                .thenWaitUntil(() -> {
                    rig.check(1, 10, 64, 16_384);
                    h.assertTrue(rig.level.getGameTime() % 10 == 5, "align between heat steps");
                }).thenExecute(this::load);
        h.onEachTick(this::tick);
    }

    private void check(boolean ok, String message) {
        if (!ok) rig.h.fail((cut ? "restart" : "steady") + " t=" + t + " " + message);
    }

    private void mount() {
        rig.mount();
        var pos = rig.bottom.getBlockPos().south(3).east(2);
        press = (MechanicalPressBlockEntity) rig.level.getBlockEntity(pos.above(2));
        depot = rig.level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.EAST);
        check(depot != null && press != null, "missing press or depot");
        rig.level.setBlockAndUpdate(pos.east(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.WEST));
        rig.level.setBlockAndUpdate(pos.below(), Blocks.HOPPER.defaultBlockState());
        input = (HopperBlockEntity) rig.level.getBlockEntity(pos.east());
        output = (HopperBlockEntity) rig.level.getBlockEntity(pos.below());
        // A real filter by available space. Neither raw ingots nor other products fit.
        output.setItem(0, new ItemStack(CopperlineGameTests.sheet(), 63));
        for (int i = 1; i < 5; i++) output.setItem(i, new ItemStack(Items.STONE, 64));
    }

    private void load() {
        start = rig.level.getGameTime();
        creditAtEnable = credit = rig.reactor.remaining();
        stock = water.getFluidAmount();
        input.setItem(0, new ItemStack(Items.COPPER_INGOT, 4));
        inspect();
    }

    private void tick() {
        if (press == null) return;
        var dose = water.drain(10, EXECUTE);
        int taken = rig.port(rig.top).fill(dose, EXECUTE);
        accepted += taken;
        check(taken == 10 && water.getCapacity() - water.getFluidAmount() == accepted, "water debit");
        if (start == 0) return;
        t = Math.toIntExact(rig.level.getGameTime() - start);
        check(stock - water.getFluidAmount() == 10 * t, "water clock");
        inspect();
        if (t == STOP && cut) rig.reactor.setEnabled(false);
        if (t == OPEN) {
            collected = output.removeItem(0, 3);
            check(collected.is(CopperlineGameTests.sheet()) && collected.getCount() == 3, "collector withdrawal");
        }
        if (t == RESUME && cut) {
            creditAtEnable = rig.reactor.remaining();
            rig.reactor.setEnabled(true);
        }
        if (t == END) rig.h.succeed();
    }

    private void checkPayment() {
        int spent = credit - rig.reactor.remaining();
        // Observe before switching. The Kindled line settles at 9 kW once per half second.
        if (rig.level.getGameTime() % 10 == 0 && (!cut || t < STOP || t > RESUME)) expectedBill += 4_500;
        check(spent == expectedBill, "expected " + expectedBill + " J, spent " + spent);
        check(rig.reactor.port.getStackInSlot(0).isEmpty() && rig.reactor.port.getStackInSlot(1).getCount() == 1
                && rig.reactor.port.getStackInSlot(1).is(CompactReactorContent.SPENT.get()), "cartridge accounting");
    }

    private void inspect() {
        checkPayment();
        int queued = input.countItem(Items.COPPER_INGOT);
        for (int i = 0; i < input.getContainerSize(); i++)
            check(input.getItem(i).isEmpty() || input.getItem(i).is(Items.COPPER_INGOT), "unexpected input");
        int raw = 0, held = 0;
        for (int i = 0; i < depot.getSlots(); i++) {
            var stack = depot.getStackInSlot(i);
            if (stack.is(Items.COPPER_INGOT)) raw += stack.getCount();
            else if (stack.is(CopperlineGameTests.sheet())) held += stack.getCount();
            else check(stack.isEmpty(), "unexpected depot cargo " + stack);
        }
        var sheets = output.getItem(0);
        check(sheets.is(CopperlineGameTests.sheet()) && output.countItem(Items.STONE) == 256, "collector filter");
        int received = sheets.getCount() + collected.getCount() - 63;
        int made = received + held;
        check(queued + raw + made == 4 && raw + held <= 1, "order conservation");
        check(rig.level.getEntitiesOfClass(ItemEntity.class, new AABB(press.getBlockPos().below(2)).inflate(2)).isEmpty(),
                "loose output");
        check(received >= delivered && made >= stamped && made <= stamped + 1, "lost or repeated work");
        if (made > stamped) {
            rig.check(1, 10, 64, 16_384);
            check(rawBefore == 1 && rig.reactor.enabled() && rig.reactor.remaining() < creditAtEnable, "unpaid stamp");
        }
        if (t % 10 == 0 || made != stamped || delivered != received
                || queued != queuedBefore || press.getSpeed() != speedBefore) {
            var meter = HydraulicRigGameTests.meter(rig.level, press.getBlockPos().west());
            LogUtils.getLogger().info("PRESS_LOAD {} t={} water={} credit={} heat={} rpm={} su={}/{} queued={} raw={} held={} bin={} out={} delivered={}",
                    cut ? "restart" : "steady", t, water.getFluidAmount(), rig.reactor.remaining(), rig.bottom.boiler.activeHeat,
                    press.getSpeed(), meter.getNetworkStress(), meter.getNetworkCapacity(), queued, raw, held,
                    sheets.getCount(), collected.getCount(), received);
        }
        speedBefore = press.getSpeed();
        queuedBefore = queued;
        rawBefore = raw;
        stamped = made;
        delivered = received;

        if (t >= STOP && t <= OPEN)
            check(delivered == 1 && held == 1 && queued == 2 && sheets.getCount() == 64, "full collector");
        if (cut && t >= OPEN - 20 && t <= RESUME) {
            rig.check(0, 10, 0, 0);
            if (t >= OPEN + 25) check(delivered == 2 && raw == 1 && queued == 1, "cold queue");
        }
        if (!cut && t == RESUME) check(delivered >= 3, "steady press did not use the opening");
        if (!cut || t <= STOP || t >= RESUME + 50) rig.check(1, 10, 64, 16_384);
        if (t >= END - 40)
            check(delivered == 4 && sheets.getCount() == 64 && input.isEmpty(), "unfinished order");
    }
}
