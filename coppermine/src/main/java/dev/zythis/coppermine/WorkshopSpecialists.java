package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A specialist is a working installation, never a property carried by a packed machine. */
final class WorkshopSpecialists {
    private record Site(CompoundTag record, WorkshopLot lot, VillageBlueprint family) {}
    private final Map<Long, Site> sockets = new HashMap<>();
    private static final Set<String> METALS = Set.of("iron", "copper", "zinc", "gold", "tin");

    // Derived from immutable lots on load and establishment. The stage lives in the original
    // record so promotion needs no scan, serialized capability or update to unrelated machines.
    void index(String key, CompoundTag record) {
        if (!record.hasUUID("BuildingId") || !record.getUUID("BuildingId").toString().equals(key)
                || !record.contains("Ground", Tag.TAG_LONG) || record.getInt("LayoutVersion") != 1) return;
        var family = ConstructionPlan.works(record.getString("Family"));
        var facing = Direction.byName(record.getString("Facing"));
        if (family == null || !family.workshop() || facing == null || !facing.getAxis().isHorizontal()) return;
        var lot = WorkshopLot.of(family, BlockPos.of(record.getLong("Ground")), facing);
        var site = new Site(record, lot, family);
        switch (family) {
            case MILL_HOUSE -> { socket(site, 5, 5, 5); socket(site, 5, 3, 5); }
            case WASH_HOUSE, BLAST_HOUSE -> { socket(site, 1, 5, 6); socket(site, 1, 3, 6); }
            case PRESS_HOUSE, MIX_HOUSE, SAWMILL -> { socket(site, 0, 1, 7); socket(site, -1, 1, 6); }
            default -> {}
        }
    }

    private void socket(Site site, int x, int y, int z) {
        long pos = site.lot.local(x, y, z).asLong();
        // Corrupt overlapping records must not let either lot confer a benefit.
        sockets.put(pos, sockets.containsKey(pos) ? null : site);
    }

    static boolean washed(ItemStack stack) {
        if (stack.isEmpty() || !stack.isComponentsPatchEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("coppermine")) return false;
        String name = id.getPath();
        if (!name.startsWith("washed_")) return false;
        String suffix = name.endsWith("_grain_pile") ? "_grain_pile" : "_grain";
        return name.endsWith(suffix) && name.length() > 7 + suffix.length()
            && METALS.contains(name.substring(7, name.length() - suffix.length()));
    }

    static boolean active(BlockEntity part) {
        if (!(part.getLevel() instanceof ServerLevel level) || part.isRemoved()) return false;
        var site = VillageCommissions.Villages.in(level).specialists.sockets.get(part.getBlockPos().asLong());
        if (site == null || site.record.getInt("Stage") != 5
                || !site.record.getString("Dimension").equals(level.dimension().location().toString())
                || !level.hasChunkAt(part.getBlockPos()) || level.getBlockEntity(part.getBlockPos()) != part) return false;
        var branch = site.record.getString("Branch");
        if (!WorkshopPlan.valid(site.family, 5, branch)) return false;
        // Includes unloaded cells, blast guards, actual shaft, water and crew links.
        return WorkshopTrial.check(level, site.lot, WorkshopPlan.of(site.family, 5, branch), false).isEmpty();
    }

    /** Recover one extra matching grain per paid fine. Never repeat a roll or multiply byproducts.
     * A changed recipe, including an unexpected yield, keeps its datapack result. */
    static ItemStack recovery(ItemStack charge, List<ItemStack> products) {
        var id = BuiltInRegistries.ITEM.getKey(charge.getItem());
        if (!id.getNamespace().equals("coppermine")) return ItemStack.EMPTY;
        String path = id.getPath();
        String suffix = path.endsWith("_pile") ? "_pile" : "";
        int split = path.indexOf("_fines");
        if (split < 0 || !path.substring(split).equals("_fines" + suffix)) return ItemStack.EMPTY;
        String metal = path.substring(0, split);
        if (!METALS.contains(metal)) return ItemStack.EMPTY;
        var product = Copperline.id("washed_" + metal + "_grain" + suffix);
        int count = 0;
        ItemStack sample = ItemStack.EMPTY;
        for (var stack : products) {
            if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(product)) continue;
            if (!stack.getComponentsPatch().isEmpty()) return ItemStack.EMPTY;
            count += stack.getCount();
            sample = stack;
        }
        return !sample.isEmpty() && count == 2 * charge.getCount() ? sample.copyWithCount(charge.getCount()) : ItemStack.EMPTY;
    }
}
