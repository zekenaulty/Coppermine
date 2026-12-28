package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.steamEngine.PoweredShaftBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Opt-in measurement. The fixture operates the ports and moves one removable coupling. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BurnerQuarry {
    @GameTest(template = "works_lot", batch = "burner_quarry", timeoutTicks = 12000)
    public static void threeCoal(GameTestHelper h) { new BurnerQuarry(h, false); }

    @GameTest(template = "works_lot", batch = "burner_quarry", timeoutTicks = 12000)
    public static void sealedMill(GameTestHelper h) { new BurnerQuarry(h, true); }

    private enum Phase { FORM, START, DRILL, SWITCH, FEED, WAIT, HOLD, COLLECT, CRAFT }
    private final GameTestHelper h;
    private final ServerLevel level;
    private final boolean mill;
    private final BlockPos axis, base, fire;
    private final CobbleCrucibleEntity drill;
    private final RollCrusherEntity[] rolls = new RollCrusherEntity[4];
    private final FluidTank water = new FluidTank(120_000);
    private final Item dust = BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
    private final Map<String, Integer> products = new TreeMap<>();
    private final List<ArrayDeque<ItemStack>> expected = new ArrayList<>();
    private final List<CompoundTag> held = new ArrayList<>();
    private final long[] loaded = new long[4];
    private final boolean[] ready = new boolean[4];
    private final ItemStack seed;
    private ItemStack bank = ItemStack.EMPTY, staged = ItemStack.EMPTY;
    private final long built;
    private BlazeBurnerBlockEntity burner;
    private FluidTankBlockEntity bottom;
    private KineticBlockEntity motor;
    private Phase phase = Phase.FORM;
    private long start, now, heldAt, switched, lastTick = -1;
    private int order = 1, pass = 1, lane, offered, inserted, crafted, transfers, switches;

    private BurnerQuarry(GameTestHelper h, boolean mill) {
        this.h = h;
        this.mill = mill;
        level = h.getLevel();
        built = level.getGameTime();
        check(IndustrialProfile.active(level.getServer()) == IndustrialProfile.NORMAL, "profile");
        axis = h.absolutePos(new BlockPos(9, 5, 12));
        base = axis.west(3).below(2);
        fire = base.below();
        seed = mill ? ItemStack.EMPTY : new ItemStack(Items.COAL, 3);
        if (mill) {
            level.setBlockAndUpdate(axis, WaterMillContent.INDUSTRIAL_COMPACT.get().defaultBlockState()
                    .setValue(HORIZONTAL_AXIS, Direction.Axis.Z));
        } else {
            water.fill(new FluidStack(Fluids.WATER, water.getCapacity()), EXECUTE);
            level.setBlockAndUpdate(fire, AllBlocks.BLAZE_BURNER.getDefaultState()
                    .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
            burner = (BlazeBurnerBlockEntity) level.getBlockEntity(fire);
            for (int i = 0; i < 4; ++i)
                level.setBlockAndUpdate(base.above(i), AllBlocks.FLUID_TANK.getDefaultState());
            bottom = (FluidTankBlockEntity) level.getBlockEntity(base);
        }
        for (var side : List.of(Direction.NORTH, Direction.SOUTH)) {
            if (mill) shaft(axis.relative(side));
            else level.setBlockAndUpdate(axis.relative(side), CompoundGearboxContent.TIERS.get(1).get()
                    .defaultBlockState().setValue(CompoundGearboxBlock.FACING, side));
        }
        level.setBlockAndUpdate(axis.north(3), FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                .setValue(CobbleCrucibleBlock.FACING, Direction.EAST)
                .setValue(CobbleCrucibleBlock.CORE, CrucibleCore.DEEPSLATE));
        drill = (CobbleCrucibleEntity) level.getBlockEntity(axis.north(3));
        for (int i = 0; i < 4; ++i) {
            var pos = axis.south(3 + i);
            level.setBlockAndUpdate(pos, RefinerContent.ROLL_CRUSHER.get().defaultBlockState()
                    .setValue(RollCrusherBlock.INTEGRATED, true).setValue(RollCrusherBlock.FACING, Direction.EAST));
            rolls[i] = (RollCrusherEntity) level.getBlockEntity(pos);
            expected.add(new ArrayDeque<>());
            for (int n = 1; n <= 3; ++n) level.setBlockAndUpdate(tray(i, n), Blocks.BARREL.defaultBlockState());
        }
        h.onEachTick(this::tick);
    }

    private void shaft(BlockPos pos) {
        check(level.setBlockAndUpdate(pos, AllBlocks.SHAFT.getDefaultState().setValue(AXIS, Direction.Axis.Z)),
                "occupied coupling");
    }

    private void check(boolean ok, String detail) {
        if (!ok) {
            log("STOP " + detail);
            h.fail(detail + " " + phase + " at " + now);
        }
    }

    private void log(String event) {
        var net = motor != null && motor.hasNetwork() ? motor.getOrCreateNetwork() : null;
        LogUtils.getLogger().info("BURNER_QUARRY {} t={} order={} pass={} phase={} {} coal={} burn={} water={} bank={} "
                        + "rpm={} load={} cap={} drill={} rock={} progress={} moves={} switches={}",
                mill ? "mill" : "fire", now, order, pass, phase, event, inserted,
                burner == null ? 0 : burner.getRemainingBurnTime(), offered, bank.getCount(),
                motor == null ? 0 : motor.getSpeed(), net == null ? 0 : net.calculateStress(),
                net == null ? 0 : net.calculateCapacity(), drill == null ? 0 : drill.getSpeed(),
                drill == null ? 0 : drill.totalCobble(), drill == null ? 0 : drill.drillProgress(), transfers, switches);
    }

    private void fuel(ItemStack item, boolean initial) {
        int count = item.getCount(), before = burner.getRemainingBurnTime();
        check(item.is(Items.COAL) && count > 0 && !burner.isCreative(), "unpaid coal");
        var result = BlazeBurnerBlock.tryInsert(level.getBlockState(fire), level, fire, item, false, initial, false);
        check(result.getResult().consumesAction() && result.getObject().isEmpty()
                && item.getCount() == count - 1 && burner.getRemainingBurnTime() == before + 1600, "fuel transfer");
        inserted++;
        if (!initial) log("earned-refill");
    }

    private void start() {
        if (!mill) {
            var top = (FluidTankBlockEntity) level.getBlockEntity(base.above(3));
            if (!bottom.isController() || top.getControllerBE() != bottom || bottom.getTotalTankSize() != 4) return;
            shaft(axis);
            level.setBlockAndUpdate(base.above(2).east(), AllBlocks.STEAM_ENGINE.getDefaultState()
                    .setValue(ATTACH_FACE, AttachFace.WALL).setValue(HORIZONTAL_FACING, Direction.EAST));
            check(level.getBlockEntity(axis) instanceof PoweredShaftBlockEntity, "no engine shaft");
            for (int n = 0; n < 3; ++n) fuel(seed, true);
        }
        motor = (KineticBlockEntity) level.getBlockEntity(axis);
        start = level.getGameTime();
        phase = Phase.START;
        log("start formationTicks=" + (start - built));
    }

    private void supply() {
        check(burner.getRemainingBurnTime() > 0 && burner.getRemainingBurnTime() == 1600 * inserted - now,
                "fuel elapsed");
        var inlet = level.getCapability(Capabilities.FluidHandler.BLOCK, base.above(3), Direction.UP);
        var sample = water.drain(10, SIMULATE);
        check(inlet != null && sample.getAmount() == 10 && inlet.fill(sample, SIMULATE) == 10, "water unavailable");
        int accepted = inlet.fill(water.drain(10, EXECUTE), EXECUTE);
        offered += accepted;
        check(accepted == 10 && water.getFluidAmount() + offered == water.getCapacity(), "water loss");
        if (burner.getRemainingBurnTime() <= 500 && !bank.isEmpty()) fuel(bank, false);
    }

    private boolean running() {
        if (!motor.hasNetwork() || Math.abs(motor.getSpeed()) != (mill ? 256 : 64)) return false;
        var net = motor.getOrCreateNetwork();
        return net.sources.size() == 1 && net.sources.containsKey(motor) && net.calculateCapacity() == 16384
                && !motor.isOverStressed() && (mill || bottom.boiler.attachedEngines == 1
                && bottom.boiler.activeHeat == 1 && bottom.boiler.waterSupply == 10);
    }

    private BlockPos tray(int i, int n) { return axis.offset(6 + i, -1, n); }

    private IItemHandler port(BlockPos pos, Direction side) {
        var p = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        check(p != null, "missing port at " + pos);
        return p;
    }

    private IItemHandler bin(int i) { return port(tray(i, order), Direction.UP); }
    private IItemHandler out(int i) { return port(rolls[i].getBlockPos(), Direction.DOWN); }
    private CompoundTag stock(int i) {
        return rolls[i].saveWithoutMetadata(level.registryAccess()).getCompound("RollStock");
    }

    private void switchTo(boolean crushing) {
        if (switches > 0) check(level.removeBlock(crushing ? axis.north(2) : axis.south(2), false), "missing shaft");
        switched = now;
        shaft(crushing ? axis.south(2) : axis.north(2));
        switches++;
        phase = crushing ? Phase.SWITCH : Phase.DRILL;
        log("couple");
    }

    private void tick() {
        long time = level.getGameTime();
        if (phase == Phase.FORM) {
            start();
            return;
        }
        now = time - start;
        check(lastTick < 0 || now == lastTick + 1, "missing observation");
        lastTick = now;
        if (!mill) supply();
        if (phase == Phase.START) {
            if (running()) switchTo(false);
            else check(now < 160, "no startup");
            return;
        }
        check(running(), "source lost capacity");
        if (phase == Phase.DRILL) {
            if (Math.abs(drill.getSpeed()) != 256) {
                check(now - switched < 20, "no drill");
                return;
            }
            if (drill.totalCobble() == 0 && drill.drillProgress() == 256) log("first-drill-step");
            check(drill.installedCore() == CrucibleCore.DEEPSLATE && motor.network.equals(drill.network)
                    && motor.getOrCreateNetwork().calculateStress() == drill.calculateStressApplied() * 256, "drill load");
            for (var roll : rolls) check(roll.getSpeed() == 0, "idle rolls moving");
            check(now - switched < 3100, "short rock feed");
            if (drill.totalCobble() < 256) return;
            check(drill.totalCobble() == 256 && drill.drillProgress() == 0, "extra rock");
            log("rock-ready");
            switchTo(true);
            return;
        }
        if (phase == Phase.SWITCH) {
            check(now - switched < 20, "switch stalled");
            for (var roll : rolls) if (Math.abs(roll.getSpeed()) != 256) return;
            log("rolls-ready");
            phase = Phase.FEED;
        }
        check(drill.getSpeed() == 0 && drill.drillProgress() == 0 && motor.getOrCreateNetwork().calculateStress() == 16384,
                "not an exclusive full load");
        for (var roll : rolls)
            check(roll.drive().equals("inward") && motor.network.equals(roll.network)
                    && motor.getOrCreateNetwork().getActualStressOf(roll) == 4096, "wrong roll");
        switch (phase) {
            case FEED -> feed();
            case WAIT -> waitForRolls();
            case HOLD -> hold();
            case COLLECT -> collect();
            case CRAFT -> craft();
            default -> throw new IllegalStateException();
        }
    }

    private int find(IItemHandler inv, Item item) {
        for (int n = 0; n < inv.getSlots(); ++n) if (inv.getStackInSlot(n).is(item)) return n;
        return -1;
    }

    private void feed() {
        var src = pass == 1 ? port(drill.getBlockPos(), Direction.DOWN) : bin(lane);
        var item = pass == 1 ? Items.COBBLED_DEEPSLATE : Items.GRAVEL;
        var dst = port(rolls[lane].getBlockPos(), Direction.UP);
        int slot = find(src, item);
        check(slot >= 0, "no input stack");
        var test = src.extractItem(slot, 64, true);
        check(test.getCount() == 64 && test.is(item) && dst.insertItem(0, test, true).isEmpty(), "short feed");
        var taken = src.extractItem(slot, 64, false);
        check(ItemStack.matches(test, taken) && dst.insertItem(0, taken, false).isEmpty(), "feed mismatch");
        if (pass == 2) products.merge(key(test), -64, Integer::sum);
        transfers++;
        ready[lane] = false;
        loaded[lane] = now;
        if (lane == 0) log("first-in");
        if (++lane < 4) return;
        check(drill.totalCobble() == 0, "drill not empty");
        lane = 0;
        phase = Phase.WAIT;
    }

    private void waitForRolls() {
        boolean all = true;
        for (int i = 0; i < 4; i++) {
            if (ready[i]) continue;
            var head = out(i).extractItem(0, 64, true);
            check(now - loaded[i] < 90, "roll stuck " + i);
            if (head.isEmpty()) { all = false; continue; }
            check(now - loaded[i] == 69, "release duration " + (now - loaded[i]));
            ready[i] = true;
        }
        if (!all) return;
        held.clear();
        for (int i = 0; i < 4; i++) {
            var saved = stock(i);
            held.add(saved);
            for (var tag : saved.getList("Products", Tag.TAG_COMPOUND))
                expected.get(i).add(ItemStack.parseOptional(level.registryAccess(), (CompoundTag) tag));
            check(!expected.get(i).isEmpty(), "no output");
        }
        log("released");
        if (order == 2 && pass == 1) {
            var bin = bin(0);
            for (int i = 0; i < bin.getSlots(); i++)
                check(bin.insertItem(i, new ItemStack(Items.GRANITE, 64), false).isEmpty(), "block tray");
            heldAt = now;
            phase = Phase.HOLD;
            hold();
        } else phase = Phase.COLLECT;
    }

    private void hold() {
        var bin = bin(0);
        var head = out(0).extractItem(0, 64, true);
        check(!head.isEmpty() && ItemStack.matches(head, ItemHandlerHelper.insertItemStacked(bin, head.copy(), true)),
                "tray not full");
        for (int i = 0; i < 4; ++i) check(held.get(i).equals(stock(i)), "roll changed during refusal");
        if (now - heldAt < 100) return;
        for (int i = 0; i < bin.getSlots(); i++)
            check(ItemStack.matches(bin.extractItem(i, 64, false), new ItemStack(Items.GRANITE, 64)), "blocker loss");
        log("reopen");
        phase = Phase.COLLECT;
    }

    private static String key(ItemStack s) { return BuiltInRegistries.ITEM.getKey(s.getItem()).toString(); }

    private void collect() {
        var port = out(lane);
        var dst = bin(lane);
        var due = expected.get(lane).removeFirst();
        check(ItemStack.matches(port.extractItem(0, 64, true), due)
                && ItemHandlerHelper.insertItemStacked(dst, due.copy(), true).isEmpty(), "output blocked");
        var paid = port.extractItem(0, 64, false);
        check(ItemStack.matches(paid, due) && ItemHandlerHelper.insertItemStacked(dst, paid, false).isEmpty(),
                "delivery changed");
        products.merge(key(due), due.getCount(), Integer::sum);
        transfers++;
        if (!expected.get(lane).isEmpty()) return;
        check(port.extractItem(0, 64, false).isEmpty() && stock(lane).isEmpty(), "hidden or extra output");
        if (++lane < 4) return;
        lane = 0;
        verifyBins();
        log("products=" + products);
        if (pass == 1) {
            check(products.getOrDefault("minecraft:gravel", 0) == 256, "wrong gravel");
            pass = 2;
            phase = Phase.FEED;
        } else {
            check(products.getOrDefault("minecraft:gravel", -1) == 0, "reused gravel");
            phase = Phase.CRAFT;
        }
    }

    private void verifyBins() {
        Map<String, Integer> live = new TreeMap<>();
        for (int i = 0; i < 4; ++i) {
            var dst = bin(i);
            for (int n = 0; n < dst.getSlots(); ++n) {
                var s = dst.getStackInSlot(n);
                if (!s.isEmpty()) live.merge(key(s), s.getCount(), Integer::sum);
            }
        }
        var due = new TreeMap<>(products);
        due.values().removeIf(n -> n == 0);
        check(live.equals(due), "barrel totals " + live + " expected " + due);
    }

    private void craft() {
        check(products.getOrDefault("coppermine:coal_dust", 0) >= 8, "short dust");
        var inputs = new ArrayList<ItemStack>();
        for (int i = 0; i < 4 && inputs.size() < 8; ++i) {
            var dst = bin(i);
            int slot = find(dst, dust);
            while (slot >= 0 && inputs.size() < 8) {
                var paid = dst.extractItem(slot, 1, false);
                check(paid.is(dust) && paid.getCount() == 1, "missing dust");
                inputs.add(paid);
                slot = find(dst, dust);
            }
        }
        check(inputs.size() == 8, "missing crafting inputs");
        inputs.add(ItemStack.EMPTY);
        var grid = CraftingInput.of(3, 3, inputs);
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var coal = recipe.value().assemble(grid, level.registryAccess());
        check(recipe.id().equals(Copperline.id("coal_from_dust")) && coal.is(Items.COAL) && coal.getCount() == 1
                && recipe.value().getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty), "coal recipe");
        // Keep this order's coal out of supply() until the barrels reconcile.
        if (staged.isEmpty()) staged = coal;
        else staged.grow(1);
        products.merge("coppermine:coal_dust", -8, Integer::sum);
        if (++crafted % 3 != 0) return;
        verifyBins();
        check(staged.getCount() == 3 && crafted == order * 3, "wrong batch");
        if (bank.isEmpty()) bank = staged;
        else bank.grow(staged.getCount());
        staged = ItemStack.EMPTY;
        check(bank.getCount() == crafted - (mill ? 0 : inserted - 3), "coal custody");
        log("finish dustLeft=" + products.get("coppermine:coal_dust"));
        if (order == 3) {
            check(mill || (seed.isEmpty() && offered == 10 * now && inserted > 3
                    && burner.getRemainingBurnTime() == inserted * 1600 - now), "unmeasured inputs");
            log("remainingWater=" + water.getFluidAmount() + " crafted=" + crafted);
            h.succeed();
            return;
        }
        products.clear();
        order++;
        pass = 1;
        switchTo(false);
    }
}
