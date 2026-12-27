package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * Shared logical fluid inventory for an Advanced Refinery (#149) or a Project Table (#172).
 *
 * <p>With zero Create copper Fluid Tanks installed, a refinery exposes its intrinsic 1,000 mB Water and
 * 4,000 mB Lava reservoirs. Each installed Create copper Fluid Tank ({@link AllBlocks#FLUID_TANK}) adds
 * {@link #CAPACITY_PER_TANK} mB of dynamically shared aggregate volume and {@link #TYPES_PER_TANK} distinct
 * fluid-type slot, up to {@link #MAX_TANKS} tanks.
 *
 * <p>A Project Table's pool ({@link #forStation}) is the same storage without the reservoirs: it holds nothing
 * until its first tank is fitted. When the table becomes a refinery, {@link #absorb} moves its tanks and fluids
 * into the refinery's pool, so a workshop only ever has one fluid inventory.
 */
public final class RefineryFluidPool implements IFluidHandler {
    public static final int BASE_WATER = AdvancedRefineryEntity.OPERATING;
    public static final int BASE_LAVA = AdvancedRefineryEntity.LAVA_CAPACITY;
    public static final int BASE_CAPACITY = BASE_WATER + BASE_LAVA;
    public static final int BASE_TYPES = 2;
    public static final int CAPACITY_PER_TANK = 8_000;
    public static final int TYPES_PER_TANK = 1;
    public static final int MAX_TANKS = 32;

    public record Summary(int tanks, int maxTanks, int usedVolume, int totalCapacity, int usedTypes, int maxTypes) {}

    private final Runnable onChanged;
    private final boolean reservoirs;
    private final List<ItemStack> tanks = new ArrayList<>();
    private final List<FluidStack> entries = new ArrayList<>();
    private final FluidTank waterView = new ReservoirView(true);
    private final FluidTank lavaView = new ReservoirView(false);

    public RefineryFluidPool(Runnable onChanged) {
        this(onChanged, true);
    }

    private RefineryFluidPool(Runnable onChanged, boolean reservoirs) {
        this.onChanged = onChanged;
        this.reservoirs = reservoirs;
    }

    /** A Project Table's pool: no intrinsic reservoirs, so every mB of room and every fluid type comes from tanks. */
    public static RefineryFluidPool forStation(Runnable onChanged) {
        return new RefineryFluidPool(onChanged, false);
    }

    /** True for a refinery pool, which keeps the plant's Water and Lava reservoirs before any tank is fitted. */
    public boolean hasReservoirs() { return reservoirs; }
    public int baseCapacity() { return reservoirs ? BASE_CAPACITY : 0; }
    public int baseTypes() { return reservoirs ? BASE_TYPES : 0; }

    /** Identity only. An installed socket may predate the admission check. */
    static boolean isCreateTank(ItemStack stack) {
        return stack != null && !stack.isEmpty() && AllBlocks.FLUID_TANK.isIn(stack);
    }

    public static boolean isEmptyCreateTank(ItemStack stack) {
        if (!isCreateTank(stack)) return false;
        var be = stack.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        if (be == null) return true;
        // Create's item reads a direct stack, its controller a Fluid wrapper. Both write {} for empty.
        // A decode failure (including an unknown legacy shape) is not proof of emptiness.
        var content = be.copyTag().get("TankContent");
        return content == null || content instanceof CompoundTag tag && tag.isEmpty();
    }

    /** Eligibility for a new socket, including the portable and packed equipment paths. */
    public static boolean isTankItem(ItemStack stack) {
        return isEmptyCreateTank(stack);
    }

    public FluidTank waterTank() { return waterView; }
    public FluidTank lavaTank() { return lavaView; }

    public int installedTanks() { return tanks.size(); }
    public boolean expanded() { return !tanks.isEmpty(); }
    public int totalCapacity() { return baseCapacity() + tanks.size() * CAPACITY_PER_TANK; }
    public int maxDistinctTypes() { return baseTypes() + tanks.size() * TYPES_PER_TANK; }

    public int usedVolume() {
        int sum = 0;
        for (var e : entries) sum += e.getAmount();
        return sum;
    }

    public int remainingVolume() {
        return Math.max(0, totalCapacity() - usedVolume());
    }

    public int usedDistinctTypes() { return entries.size(); }
    public boolean isEmpty() { return entries.isEmpty(); }

    public List<FluidStack> storedFluids() {
        var out = new ArrayList<FluidStack>(entries.size());
        for (var e : entries) out.add(e.copy());
        return List.copyOf(out);
    }

    public Summary summary() {
        return new Summary(installedTanks(), MAX_TANKS, usedVolume(), totalCapacity(), usedDistinctTypes(), maxDistinctTypes());
    }

    /** Whether {@link #absorb} would take every tank of {@code other}; the upgrade paths refuse when it would not. */
    public boolean canAbsorb(RefineryFluidPool other) {
        return other == null || tanks.size() + other.tanks.size() <= MAX_TANKS;
    }

    /**
     * Move {@code other}'s tanks and fluids into this pool, as when a Project Table becomes a refinery. Each tank
     * brings its own volume and type slot, so everything fits unless the tank sockets run out; whatever does not fit
     * stays in {@code other}, never lost. Neither pool's change callback runs: callers are loading or rebuilding.
     */
    public boolean absorb(RefineryFluidPool other) {
        if (other == null || other == this || other.tanks.isEmpty() && other.entries.isEmpty()) return false;
        boolean moved = false;
        while (!other.tanks.isEmpty() && tanks.size() < MAX_TANKS) {
            tanks.add(other.tanks.removeFirst());
            moved = true;
        }
        for (var it = other.entries.iterator(); it.hasNext(); ) {
            var e = it.next();
            int idx = findExact(e);
            if (idx < 0 && entries.size() >= maxDistinctTypes()) continue;
            int take = Math.min(e.getAmount(), remainingVolume());
            if (take <= 0) continue;
            if (idx >= 0) entries.get(idx).grow(take);
            else entries.add(e.copyWithAmount(take));
            if (take == e.getAmount()) it.remove();
            else e.shrink(take);
            moved = true;
        }
        return moved;
    }

    private int findExact(FluidStack candidate) {
        if (candidate == null || candidate.isEmpty()) return -1;
        for (int i = 0; i < entries.size(); i++)
            if (FluidStack.isSameFluidSameComponents(entries.get(i), candidate)) return i;
        return -1;
    }

    private int findPure(Fluid fluid) {
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            if (e.getFluid() == fluid && e.isComponentsPatchEmpty()) return i;
        }
        return -1;
    }

    public int pureAmount(Fluid fluid) {
        int idx = findPure(fluid);
        return idx < 0 ? 0 : entries.get(idx).getAmount();
    }

    public int roomForPure(Fluid fluid) {
        if (!expanded()) {
            if (!reservoirs) return 0;
            if (fluid == Fluids.WATER) return Math.max(0, BASE_WATER - pureAmount(Fluids.WATER));
            if (fluid == Fluids.LAVA) return Math.max(0, BASE_LAVA - pureAmount(Fluids.LAVA));
            return 0;
        }
        int idx = findPure(fluid);
        if (idx < 0 && entries.size() >= maxDistinctTypes()) return 0;
        return remainingVolume();
    }

    public int installTanks(ItemStack stack, int maxCount) {
        if (!isTankItem(stack) || maxCount <= 0) return 0;
        int fit = Math.min(Math.min(stack.getCount(), maxCount), MAX_TANKS - tanks.size());
        if (fit <= 0) return 0;
        for (int i = 0; i < fit; i++) tanks.add(stack.copyWithCount(1));
        onChanged.run();
        return fit;
    }

    public String tankEjectBlockReason() {
        if (tanks.isEmpty()) return "No Copper Fluid Tanks installed.";
        if (tanks.size() == 1 && reservoirs) {
            for (var e : entries) {
                if (e.getFluid() == Fluids.WATER && e.isComponentsPatchEmpty()) {
                    if (e.getAmount() > BASE_WATER)
                        return "Drain Water to " + BASE_WATER + " mB or less before ejecting the last Fluid Tank.";
                } else if (e.getFluid() == Fluids.LAVA && e.isComponentsPatchEmpty()) {
                    if (e.getAmount() > BASE_LAVA)
                        return "Drain Lava to " + BASE_LAVA + " mB or less before ejecting the last Fluid Tank.";
                } else {
                    return "Drain " + e.getHoverName().getString() + " before ejecting the last Fluid Tank.";
                }
            }
            return null;
        }
        int nextCap = baseCapacity() + (tanks.size() - 1) * CAPACITY_PER_TANK;
        int nextTypes = baseTypes() + (tanks.size() - 1) * TYPES_PER_TANK;
        int used = usedVolume();
        if (used > nextCap) return "Drain " + (used - nextCap) + " mB before ejecting " + (nextCap == 0 ? "the last" : "a") + " Fluid Tank.";
        if (entries.size() > nextTypes)
            return "Drain one stored fluid type (" + entries.size() + " > " + nextTypes + ") before ejecting a Fluid Tank.";
        return null;
    }

    public ItemStack ejectTank() {
        if (tankEjectBlockReason() != null) return ItemStack.EMPTY;
        var removed = tanks.removeLast();
        onChanged.run();
        return removed;
    }

    public List<ItemStack> clearTanksForReset() {
        var out = new ArrayList<>(tanks);
        tanks.clear();
        return out;
    }

    // ---------------- IFluidHandler ----------------

    @Override
    public int getTanks() {
        if (!expanded()) return reservoirs ? 2 : 0;
        boolean hasOpenSlot = entries.size() < maxDistinctTypes() && remainingVolume() > 0;
        return Math.max(1, entries.size() + (hasOpenSlot ? 1 : 0));
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        if (!expanded()) {
            if (!reservoirs) return FluidStack.EMPTY;
            if (tank == 0) { int n = pureAmount(Fluids.WATER); return n > 0 ? new FluidStack(Fluids.WATER, n) : FluidStack.EMPTY; }
            if (tank == 1) { int n = pureAmount(Fluids.LAVA); return n > 0 ? new FluidStack(Fluids.LAVA, n) : FluidStack.EMPTY; }
            return FluidStack.EMPTY;
        }
        return tank >= 0 && tank < entries.size() ? entries.get(tank).copy() : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        if (!expanded()) return !reservoirs ? 0 : tank == 0 ? BASE_WATER : tank == 1 ? BASE_LAVA : 0;
        if (tank >= 0 && tank < entries.size()) return entries.get(tank).getAmount() + remainingVolume();
        if (tank == entries.size() && entries.size() < maxDistinctTypes()) return remainingVolume();
        return 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (!expanded()) {
            return reservoirs && stack.isComponentsPatchEmpty()
                && (tank == 0 && stack.getFluid() == Fluids.WATER || tank == 1 && stack.getFluid() == Fluids.LAVA);
        }
        if (tank >= 0 && tank < entries.size()) return FluidStack.isSameFluidSameComponents(entries.get(tank), stack);
        return tank == entries.size() && (findExact(stack) >= 0 || entries.size() < maxDistinctTypes());
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (resource == null || resource.isEmpty()) return 0;
        if (!expanded()) {
            if (!reservoirs || !resource.isComponentsPatchEmpty()) return 0;
            Fluid f = resource.getFluid();
            if (f != Fluids.WATER && f != Fluids.LAVA) return 0;
            int cap = f == Fluids.WATER ? BASE_WATER : BASE_LAVA;
            int idx = findPure(f);
            int cur = idx < 0 ? 0 : entries.get(idx).getAmount();
            int accepted = Math.min(resource.getAmount(), Math.max(0, cap - cur));
            if (accepted <= 0) return 0;
            if (action.execute()) {
                if (idx >= 0) entries.get(idx).grow(accepted);
                else entries.add(new FluidStack(f, accepted));
                onChanged.run();
            }
            return accepted;
        }
        int idx = findExact(resource);
        if (idx < 0 && entries.size() >= maxDistinctTypes()) return 0;
        int accepted = Math.min(resource.getAmount(), remainingVolume());
        if (accepted <= 0) return 0;
        if (action.execute()) {
            if (idx >= 0) entries.get(idx).grow(accepted);
            else entries.add(resource.copyWithAmount(accepted));
            onChanged.run();
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource == null || resource.isEmpty()) return FluidStack.EMPTY;
        int idx = findExact(resource);
        if (idx < 0) return FluidStack.EMPTY;
        var existing = entries.get(idx);
        int taken = Math.min(resource.getAmount(), existing.getAmount());
        if (taken <= 0) return FluidStack.EMPTY;
        var out = existing.copyWithAmount(taken);
        if (action.execute()) {
            if (taken == existing.getAmount()) entries.remove(idx);
            else existing.shrink(taken);
            onChanged.run();
        }
        return out;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain <= 0 || entries.isEmpty()) return FluidStack.EMPTY;
        int idx = 0;
        if (!expanded()) {
            int w = findPure(Fluids.WATER);
            idx = w >= 0 ? w : 0;
        }
        var existing = entries.get(idx);
        int taken = Math.min(maxDrain, existing.getAmount());
        var out = existing.copyWithAmount(taken);
        if (action.execute()) {
            if (taken == existing.getAmount()) entries.remove(idx);
            else existing.shrink(taken);
            onChanged.run();
        }
        return out;
    }

    // ---------------- Golem workstation fluid support ----------------

    /**
     * Golems may draw recipe fluid only from an expanded pool, and never a refinery's operating charge of Water or
     * Lava. A refinery without tanks keeps its reservoirs for the plant exactly as before; a Project Table has no
     * plant to feed, so its whole pool is available.
     */
    public int availableForGolem(net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient ingredient) {
        if (!expanded() || ingredient == null || ingredient.amount() <= 0) return 0;
        int best = 0;
        for (var e : entries) {
            if (!ingredient.ingredient().test(e)) continue;
            int reserve = golemReserve(e);
            best = Math.max(best, Math.max(0, e.getAmount() - reserve));
        }
        return best;
    }

    public FluidStack consumeForGolem(net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient ingredient) {
        if (!expanded() || ingredient == null || ingredient.amount() <= 0) return FluidStack.EMPTY;
        int need = ingredient.amount();
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i);
            if (!ingredient.ingredient().test(e)) continue;
            int reserve = golemReserve(e);
            if (e.getAmount() - reserve < need) continue;
            return drain(e.copyWithAmount(need), FluidAction.EXECUTE);
        }
        return FluidStack.EMPTY;
    }

    private int golemReserve(FluidStack e) {
        return reservoirs && (e.getFluid() == Fluids.WATER || e.getFluid() == Fluids.LAVA) && e.isComponentsPatchEmpty()
            ? AdvancedRefineryEntity.OPERATING : 0;
    }

    // ---------------- Persistence ----------------

    public void write(CompoundTag t, HolderLookup.Provider r) {
        int w = reservoirs ? pureAmount(Fluids.WATER) : 0;
        if (w > 0) {
            var tmp = new FluidTank(Math.max(BASE_WATER, w));
            tmp.setFluid(new FluidStack(Fluids.WATER, w));
            t.put("Water", tmp.writeToNBT(r, new CompoundTag()));
        }
        int l = reservoirs ? pureAmount(Fluids.LAVA) : 0;
        if (l > 0) {
            var tmp = new FluidTank(Math.max(BASE_LAVA, l));
            tmp.setFluid(new FluidStack(Fluids.LAVA, l));
            t.put("Lava", tmp.writeToNBT(r, new CompoundTag()));
        }
        if (!tanks.isEmpty()) {
            t.putInt("CopperFluidTanks", tanks.size());
            boolean custom = false;
            for (var s : tanks) if (!s.isComponentsPatchEmpty()) custom = true;
            if (custom) {
                var list = new ListTag();
                for (var s : tanks) list.add(s.save(r));
                t.put("CopperFluidTankItems", list);
            }
        }
        boolean nonStandard = !reservoirs || !tanks.isEmpty() || entries.stream().anyMatch(e ->
            !e.isComponentsPatchEmpty() || e.getFluid() != Fluids.WATER && e.getFluid() != Fluids.LAVA);
        if (nonStandard && !entries.isEmpty()) {
            var pool = new ListTag();
            for (var e : entries) if (!e.isEmpty()) pool.add(e.save(r, new CompoundTag()));
            t.put("FluidPool", pool);
        }
    }

    public void read(CompoundTag t, HolderLookup.Provider r) {
        tanks.clear();
        entries.clear();
        for (var entry : t.getList("CopperFluidTankItems", Tag.TAG_COMPOUND)) {
            var item = ItemStack.parseOptional(r, (CompoundTag) entry);
            // Preserve existing fittings in order. Never pad over a real item or merge its payload into the pool.
            if (isCreateTank(item) && tanks.size() < MAX_TANKS) tanks.add(item.copyWithCount(1));
        }
        int count = Math.clamp(t.getInt("CopperFluidTanks"), 0, MAX_TANKS);
        while (tanks.size() < count) tanks.add(AllBlocks.FLUID_TANK.asStack());

        if (t.contains("FluidPool", Tag.TAG_LIST)) {
            for (var raw : t.getList("FluidPool", Tag.TAG_COMPOUND)) {
                var parsed = FluidStack.parseOptional(r, (CompoundTag) raw);
                if (parsed.isEmpty()) continue;
                int existing = findExact(parsed);
                if (existing >= 0) entries.get(existing).grow(parsed.getAmount());
                else entries.add(parsed);
            }
        } else {
            if (t.contains("Water", Tag.TAG_COMPOUND)) {
                var tmp = new FluidTank(Integer.MAX_VALUE);
                tmp.readFromNBT(r, t.getCompound("Water"));
                if (!tmp.isEmpty()) entries.add(tmp.getFluid().copy());
            }
            if (t.contains("Lava", Tag.TAG_COMPOUND)) {
                var tmp = new FluidTank(Integer.MAX_VALUE);
                tmp.readFromNBT(r, t.getCompound("Lava"));
                if (!tmp.isEmpty()) entries.add(tmp.getFluid().copy());
            }
        }
    }

    public void appendView(CompoundTag view, HolderLookup.Provider r, boolean toolmakingFitted) {
        view.putInt("FluidTanks", installedTanks());
        view.putInt("MaxFluidTanks", MAX_TANKS);
        view.putInt("PoolUsed", usedVolume());
        view.putInt("PoolCapacity", totalCapacity());
        view.putInt("PoolWater", pureAmount(Fluids.WATER));
        view.putInt("PoolLava", pureAmount(Fluids.LAVA));
        view.putInt("TypesUsed", usedDistinctTypes());
        view.putInt("MaxTypes", maxDistinctTypes());
        view.putBoolean("FluidToolmaking", toolmakingFitted);
        String block = tankEjectBlockReason();
        if (block != null && installedTanks() > 0) view.putString("TankEjectBlock", block);
        if (r != null && !entries.isEmpty()) {
            var list = new ListTag();
            for (var e : entries) if (!e.isEmpty()) list.add(e.save(r, new CompoundTag()));
            view.put("PoolFluids", list);
        }
    }

    /** The key a Project Table saves its own pool under, apart from its other station data. */
    public static final String STATION_KEY = "StationFluids";

    /**
     * Read-only summary from a serialized refinery, Work Belt or Companion item stack for bench previews. A belt or
     * companion that carries only a Project Table reports that table's pool (#172).
     */
    public static Summary inspectItem(ItemStack stack, HolderLookup.Provider r) {
        if (stack == null || stack.isEmpty() || r == null) return null;
        CompoundTag refiner = null, station = null;
        if (RefineryUpgrade.isRefinery(stack)) {
            refiner = stack.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY).copyTag();
        } else if (stack.is(BeltContent.BELT.get())) {
            var data = BeltContent.read(stack);
            if (BeltWorkshop.hasRefinery(data)) refiner = data.getCompound("BeltRefinery");
            else if (data.contains("BeltTable", Tag.TAG_COMPOUND)) station = data.getCompound("BeltTable");
        } else if (stack.is(CompanionContent.COMPANION.get())) {
            var workshop = BeltContent.read(stack).getCompound("Workshop");
            if (workshop.contains("Refinery", Tag.TAG_COMPOUND)) refiner = workshop.getCompound("Refinery");
            else if (workshop.contains("Table", Tag.TAG_COMPOUND)) station = workshop.getCompound("Table");
        }
        if (refiner == null && station == null) return null;
        var tmp = refiner != null ? new RefineryFluidPool(() -> {}) : forStation(() -> {});
        tmp.read(refiner != null ? refiner : station.getCompound(STATION_KEY), r);
        return tmp.summary();
    }

    /** Apply {@code addTanks} Create copper Fluid Tanks directly to a serialized refinery/belt/companion item copy. */
    public static int fitItemCopy(ItemStack targetCopy, ItemStack tankMaterial, int maxAdd, ServerPlayer actor) {
        if (targetCopy == null || targetCopy.isEmpty() || !isTankItem(tankMaterial) || maxAdd <= 0 || actor == null) return 0;
        var regs = actor.registryAccess();
        if (RefineryUpgrade.isRefinery(targetCopy)) {
            var plant = new AdvancedRefineryEntity(net.minecraft.core.BlockPos.ZERO, AdvancedWorksContent.REFINERY.get().defaultBlockState());
            var data = targetCopy.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
            if (data != null) data.loadInto(plant, regs);
            var cargo = targetCopy.get(FanModuleContent.CARGO.get());
            if (cargo != null) plant.readModule(cargo.copyTag(), regs);
            int used = plant.fluids.installTanks(tankMaterial, maxAdd);
            if (used <= 0) return 0;
            var saved = new CompoundTag();
            plant.writeModule(saved, regs);
            targetCopy.set(FanModuleContent.CARGO.get(), CustomData.of(saved));
            return used;
        }
        if (targetCopy.is(BeltContent.BELT.get())) {
            if (!BeltWorkshop.hasTable(BeltContent.read(targetCopy))) return 0;
            return BeltWorkshop.fitTanks(targetCopy, tankMaterial, maxAdd, actor);
        }
        if (targetCopy.is(CompanionContent.COMPANION.get())) {
            var raw = BeltContent.read(targetCopy);
            var workshop = raw.getCompound("Workshop");
            if (!workshop.contains("Refinery", Tag.TAG_COMPOUND)) {
                if (!workshop.contains("Table", Tag.TAG_COMPOUND)) return 0;
                var table = new ProjectTableEntity(net.minecraft.core.BlockPos.ZERO, ProjectTableContent.BLOCK.get().defaultBlockState());
                table.loadAdditional(workshop.getCompound("Table"), regs);
                int used = table.fluids.installTanks(tankMaterial, maxAdd);
                if (used <= 0) return 0;
                workshop.put("Table", table.saveCustomOnly(regs));
                raw.put("Workshop", workshop);
                BeltContent.write(targetCopy, raw);
                return used;
            }
            var plant = new AdvancedRefineryEntity(net.minecraft.core.BlockPos.ZERO, AdvancedWorksContent.REFINERY.get().defaultBlockState());
            plant.readModule(workshop.getCompound("Refinery"), regs);
            int used = plant.fluids.installTanks(tankMaterial, maxAdd);
            if (used <= 0) return 0;
            var saved = new CompoundTag();
            plant.writeModule(saved, regs);
            workshop.put("Refinery", saved);
            raw.put("Workshop", workshop);
            BeltContent.write(targetCopy, raw);
            return used;
        }
        return 0;
    }

    public static boolean itemHasToolmaking(ItemStack stack, HolderLookup.Provider r) {
        if (stack == null || stack.isEmpty() || r == null) return false;
        CompoundTag shared = null;
        if (RefineryUpgrade.isRefinery(stack)) {
            shared = stack.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY).copyTag().getCompound("SharedTable");
        } else if (stack.is(BeltContent.BELT.get())) {
            var data = BeltContent.read(stack);
            if (BeltWorkshop.hasRefinery(data)) shared = data.getCompound("BeltRefinery").getCompound("SharedTable");
            else shared = data.getCompound("BeltTable");
        } else if (stack.is(CompanionContent.COMPANION.get())) {
            var workshop = BeltContent.read(stack).getCompound("Workshop");
            if (workshop.contains("Refinery", Tag.TAG_COMPOUND)) shared = workshop.getCompound("Refinery").getCompound("SharedTable");
            else shared = workshop.getCompound("Table");
        }
        if (shared == null || !shared.contains("StationModules", Tag.TAG_LIST)) return false;
        for (var entry : shared.getList("StationModules", Tag.TAG_COMPOUND)) {
            var m = ItemStack.parseOptional(r, (CompoundTag) entry);
            if (StationModule.of(m) == StationModule.TOOLMAKING) return true;
        }
        return false;
    }

    private final class ReservoirView extends FluidTank {
        private final boolean wet;
        ReservoirView(boolean wet) {
            super(wet ? BASE_WATER : BASE_LAVA, s -> s.getFluid() == (wet ? Fluids.WATER : Fluids.LAVA));
            this.wet = wet;
        }
        private Fluid target() { return wet ? Fluids.WATER : Fluids.LAVA; }
        @Override public FluidStack getFluid() {
            int n = pureAmount(target());
            return n > 0 ? new FluidStack(target(), n) : FluidStack.EMPTY;
        }
        @Override public int getFluidAmount() { return pureAmount(target()); }
        @Override public int getCapacity() {
            if (!expanded()) return wet ? BASE_WATER : BASE_LAVA;
            return Math.max(wet ? BASE_WATER : BASE_LAVA, pureAmount(target()) + roomForPure(target()));
        }
        @Override public boolean isEmpty() { return pureAmount(target()) <= 0; }
        @Override public int getSpace() { return roomForPure(target()); }
        @Override public boolean isFluidValid(FluidStack stack) {
            return stack != null && stack.getFluid() == target() && stack.isComponentsPatchEmpty();
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return tank == 0 && isFluidValid(stack); }
        @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? getFluid() : FluidStack.EMPTY; }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? getCapacity() : 0; }
        @Override public int fill(FluidStack resource, FluidAction action) {
            if (!isFluidValid(resource)) return 0;
            return RefineryFluidPool.this.fill(resource, action);
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!isFluidValid(resource)) return FluidStack.EMPTY;
            return RefineryFluidPool.this.drain(resource, action);
        }
        @Override public FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return FluidStack.EMPTY;
            int have = pureAmount(target());
            if (have <= 0) return FluidStack.EMPTY;
            return RefineryFluidPool.this.drain(new FluidStack(target(), Math.min(maxDrain, have)), action);
        }
        @Override public void setFluid(FluidStack stack) {
            int idx = findPure(target());
            if (idx >= 0) entries.remove(idx);
            if (stack != null && !stack.isEmpty() && stack.getFluid() == target())
                entries.add(new FluidStack(target(), stack.getAmount()));
            onChanged.run();
        }
    }
}
