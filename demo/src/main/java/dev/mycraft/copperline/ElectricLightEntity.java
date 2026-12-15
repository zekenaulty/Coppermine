package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Runs an electric light: draws its FE every tick, and while lit keeps a grid of invisible glows across its
 * radius. Each cell of the grid gets one glow in the open spot nearest its centre, so caves and rooms inside the
 * radius are lit even where the grid point itself is rock. Missing glows are put back every ten seconds.
 */
public final class ElectricLightEntity extends BlockEntity implements IHaveGoggleInformation {
    /** Glow spacing: light 15 at most two or three blocks away on each axis leaves no dark spot between glows. */
    static final int SPACING = 5;
    /** Ticks a light stays on without power, so it does not flicker between network pushes. */
    static final int GRACE = 20;
    private static final int PLACE_PER_TICK = 64;
    private static final List<BlockPos> CELL_SEARCH = cellSearch();
    private static final Map<Level, Long2LongOpenHashMap> OWNERS = new WeakHashMap<>();

    private int energy, dark = GRACE;
    private boolean lit;
    private final LongArrayList glows = new LongArrayList();
    private List<BlockPos> plan = List.of();
    private int cursor;

    private static Long2LongOpenHashMap owners(Level level) {
        return OWNERS.computeIfAbsent(level, k -> {
            var map = new Long2LongOpenHashMap();
            map.defaultReturnValue(Long.MIN_VALUE); // never a real position
            return map;
        });
    }

    public ElectricLightEntity(BlockPos pos, BlockState state) {
        super(LightingContent.LIGHT_ENTITY.get(), pos, state);
    }

    private ElectricLightBlock.Kind kind() { return ((ElectricLightBlock) getBlockState().getBlock()).kind; }
    private int buffer() { return kind().fePerTick * FeNetwork.STEP * 8; }
    public boolean lit() { return lit; }
    public int glowCount() { return glows.size(); }
    public LongArrayList glows() { return glows; }

    private static List<BlockPos> cellSearch() {
        var list = new ArrayList<BlockPos>();
        int h = SPACING / 2;
        for (int x = -h; x <= h; x++) for (int y = -h; y <= h; y++) for (int z = -h; z <= h; z++) list.add(new BlockPos(x, y, z));
        list.sort(Comparator.comparingInt(p -> p.getX() * p.getX() + p.getY() * p.getY() + p.getZ() * p.getZ()));
        return List.copyOf(list);
    }

    /** True while the glow at {@code pos} belongs to a light that is lit, or whose chunk is not loaded. */
    static boolean ownedAndLit(ServerLevel level, BlockPos pos) {
        var owners = OWNERS.get(level);
        if (owners == null || !owners.containsKey(pos.asLong())) return false;
        var owner = BlockPos.of(owners.get(pos.asLong()));
        if (!level.isLoaded(owner)) return true;
        return level.getBlockEntity(owner) instanceof ElectricLightEntity light && light.lit && light.glows.contains(pos.asLong());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ElectricLightEntity be) {
        if (!(level instanceof ServerLevel server)) return;
        boolean switchedOn = !level.hasNeighborSignal(pos);
        int need = be.kind().fePerTick;
        if (switchedOn && be.energy >= need) { be.energy -= need; be.dark = 0; }
        else if (be.dark < GRACE) be.dark++;
        boolean shouldLight = switchedOn && be.dark < GRACE;
        if (shouldLight != be.lit) {
            be.lit = shouldLight;
            level.setBlock(pos, state.setValue(ElectricLightBlock.LIT, shouldLight), Block.UPDATE_ALL);
            if (shouldLight) be.replan(server); else be.clearGlows();
            be.setChanged();
        }
        if (be.lit) {
            if (be.plan.isEmpty() || (level.getGameTime() + pos.asLong()) % 200 == 0) { if (be.plan.isEmpty()) be.replan(server); be.cursor = 0; }
            be.place(server);
        }
    }

    private void replan(ServerLevel level) {
        var at = worldPosition;
        int r = kind().radius, cells = r / SPACING + 1;
        var found = new ArrayList<BlockPos>();
        for (int cx = -cells; cx <= cells; cx++) for (int cy = -cells; cy <= cells; cy++) for (int cz = -cells; cz <= cells; cz++) {
            if (cx == 0 && cy == 0 && cz == 0) continue; // the light itself shines here
            var centre = at.offset(cx * SPACING, cy * SPACING, cz * SPACING);
            for (var d : CELL_SEARCH) {
                var p = centre.offset(d);
                if (p.distSqr(at) > (double) r * r || !level.isLoaded(p) || level.isOutsideBuildHeight(p)) continue;
                var s = level.getBlockState(p);
                if (s.isAir() || s.is(LightingContent.GLOW.get())) { found.add(p); break; }
            }
        }
        plan = List.copyOf(found);
        cursor = 0;
    }

    private void place(ServerLevel level) {
        var owners = owners(level);
        for (int n = 0; n < PLACE_PER_TICK && cursor < plan.size(); n++, cursor++) {
            var p = plan.get(cursor);
            if (!level.isLoaded(p)) continue;
            var s = level.getBlockState(p);
            if (s.is(LightingContent.GLOW.get())) {
                if (!owners.containsKey(p.asLong())) owners.put(p.asLong(), worldPosition.asLong());
                if (!glows.contains(p.asLong())) glows.add(p.asLong());
                continue;
            }
            if (!s.isAir()) continue;
            level.setBlock(p, LightingContent.GLOW.get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            owners.put(p.asLong(), worldPosition.asLong());
            if (!glows.contains(p.asLong())) glows.add(p.asLong());
            setChanged();
        }
    }

    /** Takes away every glow this light placed. */
    void clearGlows() {
        if (!(level instanceof ServerLevel server)) return;
        var owners = OWNERS.get(server);
        for (long g : glows) {
            var p = BlockPos.of(g);
            if (owners != null && owners.get(g) == worldPosition.asLong()) owners.remove(g);
            if (server.isLoaded(p) && server.getBlockState(p).is(LightingContent.GLOW.get()))
                server.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        glows.clear();
        plan = List.of();
        cursor = 0;
        setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            var owners = owners(server);
            for (long g : glows) owners.put(g, worldPosition.asLong());
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        var owners = level == null ? null : OWNERS.get(level);
        if (owners != null) for (long g : glows) if (owners.get(g) == worldPosition.asLong()) owners.remove(g);
    }

    public final IEnergyStorage port = new IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean simulate) {
            int n = Math.min(max, buffer() - energy);
            if (n <= 0) return 0;
            if (!simulate) { energy += n; setChanged(); }
            return n;
        }
        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return buffer(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    public Component status() {
        var k = kind();
        String state = level != null && level.hasNeighborSignal(worldPosition) ? "switched off by redstone"
                : lit ? "lit · " + glows.size() + " glows across " + k.radius + " blocks" : "no power";
        return Component.literal(getBlockState().getBlock().getName().getString() + " • " + k.fePerTick + " FE/t • " + state);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        var k = kind();
        tooltip.add(Component.literal("    " + getBlockState().getBlock().getName().getString()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    " + (lit ? "Lit · radius " + k.radius : "Dark · needs " + k.fePerTick + " FE/t"))
                .withStyle(lit ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        if (energy > 0) tag.putInt("Energy", energy);
        if (lit) tag.putBoolean("Lit", true);
        if (!glows.isEmpty()) tag.putLongArray("Glows", glows.toLongArray());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        energy = Math.max(0, tag.getInt("Energy"));
        lit = tag.getBoolean("Lit");
        dark = lit ? 0 : GRACE;
        glows.clear();
        for (long g : tag.getLongArray("Glows")) glows.add(g);
    }
}
