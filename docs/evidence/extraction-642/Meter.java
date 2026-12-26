package qa642;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Disposable standalone server fixture. No imports, patches or hooks into Coppermine. */
@Mod("meter642")
public final class Meter {
    private static final int MAX = 100_000_000;
    private static final Store source = new Store(0), near = new Store(1), far = new Store(2);
    private static final List<Pull> pulls = new ArrayList<>();
    private static Pull last;
    private static int slots = 1;
    private long start, before;
    private final PrintWriter log;

    public Meter(IEventBus bus) throws IOException {
        if (!Files.exists(Path.of(".mcbotty-disposable"))) throw new IOException("Disposable QA only");
        log = new PrintWriter(Files.newBufferedWriter(Path.of("meter642.tsv")));
        bus.addListener(this::register);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::pre);
        NeoForge.EVENT_BUS.addListener(this::post);
    }

    private void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("meter642").requires(s -> s.hasPermission(4))
            .then(Commands.argument("s", IntegerArgumentType.integer(-1, MAX))
            .then(Commands.argument("a", IntegerArgumentType.integer(-1, MAX))
            .then(Commands.argument("b", IntegerArgumentType.integer(-1, MAX))
            .then(Commands.argument("slots", IntegerArgumentType.integer(1, 2)).executes(c -> {
                if (!c.getSource().getServer().tickRateManager().isFrozen()) return 0;
                // Direct ledger changes only. No level, block, capability or neighbour notification.
                source.set(c.getArgument("s", Integer.class));
                near.set(c.getArgument("a", Integer.class));
                far.set(c.getArgument("b", Integer.class));
                slots = c.getArgument("slots", Integer.class);
                c.getSource().sendSuccess(() -> Component.literal("stock " + source.n + " " + near.n + " " + far.n), false);
                return 1;
            }))))));
    }

    private void register(RegisterCapabilitiesEvent e) {
        e.registerBlock(Capabilities.ItemHandler.BLOCK,
            (l, p, state, be, face) -> resolve(p, face, 'i'), Blocks.GOLD_BLOCK);
        e.registerBlock(Capabilities.FluidHandler.BLOCK,
            (l, p, state, be, face) -> resolve(p, face, 'f'), Blocks.DIAMOND_BLOCK);
    }

    private static Store resolve(BlockPos p, Direction face, char domain) {
        if (p.getY() != -60) return null;
        if (p.getX() == 8 && p.getZ() == 8 && (face == Direction.WEST || face == Direction.NORTH)) {
            last = new Pull(domain, face == Direction.NORTH ? 'N' : 'W');
            pulls.add(last);
            return source;
        }
        if (p.getX() == 5 && p.getZ() == 6 && face == Direction.SOUTH) {
            if (last != null) last.lookupA++;
            return near;
        }
        if (p.getX() == 2 && p.getZ() == 7 && face == Direction.EAST) {
            if (last != null) last.lookupB++;
            return far;
        }
        return null;
    }

    private void pre(ServerTickEvent.Pre e) {
        pulls.clear();
        last = null;
        before = e.getServer().overworld().getGameTime();
        start = System.nanoTime();
    }

    private void post(ServerTickEvent.Post e) {
        long elapsed = System.nanoTime() - start;
        long now = e.getServer().overworld().getGameTime();
        if (now == before) return;
        log.print(now + "\t" + elapsed + "\t" + source.n + "\t" + near.n + "\t" + far.n);
        for (Pull p : pulls) log.print("\t" + p);
        log.println();
        log.flush();
    }

    private static final class Pull {
        final char domain, side;
        int lookupA, lookupB, probes, simulatedDrains, taken, a, b, commits;
        Pull(char domain, char side) { this.domain = domain; this.side = side; }
        public String toString() {
            return "" + domain + side + "," + lookupA + "," + lookupB + "," + probes + "," +
                simulatedDrains + "," + taken + "," + a + "," + b + "," + commits;
        }
    }

    /** A deep single-resource store. Two-slot mode exposes half stacks for the fairness control. */
    private static final class Store implements IItemHandler, IFluidHandler {
        final int id;
        int n;
        Store(int id) { this.id = id; }
        void set(int value) { if (value >= 0) n = value; }

        private int put(int offered, boolean simulate) {
            if (id == 0) return 0;
            int accepted = Math.min(MAX - n, offered);
            if (!simulate && accepted > 0) {
                n += accepted;
                if (id == 1) last.a += accepted;
                else last.b += accepted;
                last.commits++;
            }
            return accepted;
        }

        private int take(int requested, boolean simulate) {
            if (id != 0) return 0;
            int taken = Math.min(n, requested);
            if (!simulate && taken > 0) {
                n -= taken;
                last.taken += taken;
            }
            return taken;
        }

        public int getSlots() { return id == 0 ? slots : 1; }
        public int getSlotLimit(int slot) { return MAX; }
        public boolean isItemValid(int slot, ItemStack item) { return id != 0 && item.is(Items.IRON_INGOT); }
        public ItemStack getStackInSlot(int slot) {
            return n == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, n / getSlots());
        }
        public ItemStack insertItem(int slot, ItemStack item, boolean simulate) {
            if (!isItemValid(slot, item)) return item;
            int rest = item.getCount() - put(item.getCount(), simulate);
            return rest == 0 ? ItemStack.EMPTY : item.copyWithCount(rest);
        }
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (simulate && id == 0) last.probes++;
            int result = take(Math.min(64 / slots, amount), simulate);
            return result == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, result);
        }

        public int getTanks() { return 1; }
        public int getTankCapacity(int tank) { return MAX; }
        public boolean isFluidValid(int tank, FluidStack fluid) { return fluid.is(Fluids.WATER); }
        public FluidStack getFluidInTank(int tank) {
            if (id == 0) last.probes++;
            return n == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, n);
        }
        public int fill(FluidStack fluid, FluidAction action) {
            return isFluidValid(0, fluid) ? put(fluid.getAmount(), action.simulate()) : 0;
        }
        public FluidStack drain(FluidStack fluid, FluidAction action) {
            return isFluidValid(0, fluid) ? drain(fluid.getAmount(), action) : FluidStack.EMPTY;
        }
        public FluidStack drain(int amount, FluidAction action) {
            if (action.simulate() && id == 0) last.simulatedDrains++;
            int result = take(amount, action.simulate());
            return result == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, result);
        }
    }
}
