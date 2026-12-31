package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.fan.processing.SplashingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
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
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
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
                || !record.contains("Ground", Tag.TAG_LONG)) return;
        var family = ConstructionPlan.works(record.getString("Family"));
        var facing = Direction.byName(record.getString("Facing"));
        if (family == null || !family.workshop() || !WorkshopLot.knownLayout(family, record) || facing == null || !facing.getAxis().isHorizontal()) return;
        var lot = WorkshopLot.of(family, BlockPos.of(record.getLong("Ground")), facing, WorkshopLot.floorMill(record));
        var bounds = lot.bounds();
        if (!record.hasUUID("Builder") || !record.contains("Drive", Tag.TAG_LONG)
                || record.getLong("Drive") != lot.drive(family).asLong()
                || record.getLong("Entrance") != lot.local(WorkshopLot.ENTRY, 0, 0).asLong()
                || record.getLong("Min") != BlockPos.asLong(bounds.minX(), bounds.minY(), bounds.minZ())
                || record.getLong("Max") != BlockPos.asLong(bounds.maxX(), bounds.maxY(), bounds.maxZ())) return;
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

    static boolean metal(ItemStack stack) {
        if (stack.isEmpty() || !stack.isComponentsPatchEmpty()) return false;
        return switch (BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()) {
            case "minecraft:iron_ingot", "minecraft:iron_nugget", "minecraft:gold_ingot", "minecraft:gold_nugget",
                "minecraft:copper_ingot", "create:copper_nugget", "create:zinc_ingot", "create:zinc_nugget",
                "coppermine:tin_ingot", "coppermine:tin_nugget" -> true;
            default -> false;
        };
    }

    static boolean matchesSmelt(ItemStack input, ItemStack output) {
        if (!washed(input) || !metal(output) || output.getCount() != 1) return false;
        var path = BuiltInRegistries.ITEM.getKey(input.getItem()).getPath();
        var metal = path.substring("washed_".length(), path.indexOf("_grain"));
        var form = path.endsWith("_pile") ? "_ingot" : "_nugget";
        return BuiltInRegistries.ITEM.getKey(output.getItem()).getPath().equals(metal + form);
    }

    static boolean active(BlockEntity part) {
        return active(part, true);
    }

    private static Site installed(BlockEntity part) {
        if (!(part.getLevel() instanceof ServerLevel level) || part.isRemoved()) return null;
        var pos = part.getBlockPos();
        var site = VillageCommissions.Villages.in(level).specialists.sockets.get(pos.asLong());
        if (site == null || !site.record.getString("Dimension").equals(level.dimension().location().toString())
                || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != part) return null;
        return site;
    }

    // A failed specialist check must never bypass a registered Blast House interlock.
    static WorkshopLot blastLot(IntegratedKilnEntity kiln) {
        var site = installed(kiln);
        if (site == null || site.family != VillageBlueprint.BLAST_HOUSE
                || !kiln.getBlockPos().equals(site.lot.local(1, 3, 6))) return null;
        int stage = site.record.getInt("Stage");
        return stage == 4 || stage == 5 ? site.lot : null;
    }

    static WorkshopLot assayLot(HydraulicWashingChamberEntity washer) {
        var site = installed(washer);
        return site != null && site.family == VillageBlueprint.WASH_HOUSE && site.record.getInt("Stage") == 5
            && WorkshopPlan.valid(site.family, 5, site.record.getString("Branch"))
            && washer.getBlockPos().equals(site.lot.local(1, 5, 6)) ? site.lot : null;
    }

    static boolean active(BlockEntity part, boolean changed) {
        var site = installed(part);
        if (site == null || site.record.getInt("Stage") != 5) return false;
        var level = (ServerLevel) part.getLevel();
        if (!changed && part instanceof IntegratedKilnEntity kiln && !WorkshopTower.hasWork(level, kiln)) return false;
        var branch = site.record.getString("Branch");
        if (!WorkshopPlan.valid(site.family, 5, branch)) return false;
        // Includes unloaded cells, blast guards, actual shaft, water and crew links.
        // Mill tower sockets stay put when the front line moves between raised and floor layouts.
        var lot = site.lot;
        if (site.family == VillageBlueprint.MILL_HOUSE && lot.floorMill() != WorkshopLot.floorMill(site.record))
            lot = WorkshopLot.of(site.family, lot.ground(), lot.forward(), WorkshopLot.floorMill(site.record));
        return WorkshopTrial.check(level, lot, WorkshopPlan.of(site.family, 5, branch, lot.floorMill()), false).isEmpty();
    }

    static boolean standardRoll(List<ProcessingOutput> results, net.minecraft.resources.ResourceLocation product) {
        int guaranteed = 0;
        for (var result : results) {
            var stack = result.getStack();
            if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(product)) continue;
            if (result.getChance() != 1 || !stack.isComponentsPatchEmpty()) return false;
            guaranteed += stack.getCount();
        }
        return guaranteed == 2;
    }

    static boolean fines(ItemStack stack) {
        if (stack.isEmpty() || !stack.isComponentsPatchEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("coppermine")) return false;
        String path = id.getPath();
        String suffix = path.endsWith("_pile") ? "_fines_pile" : "_fines";
        return path.endsWith(suffix) && METALS.contains(path.substring(0, path.length() - suffix.length()));
    }

    /** Recover one extra matching grain per paid fine. Never repeat a roll or multiply byproducts.
     * A changed recipe, including an unexpected yield, keeps its datapack result. */
    static ItemStack recovery(Level level, ItemStack charge, List<ItemStack> products) {
        if (!fines(charge)) return ItemStack.EMPTY;
        String path = BuiltInRegistries.ITEM.getKey(charge.getItem()).getPath();
        String suffix = path.endsWith("_pile") ? "_pile" : "";
        String metal = path.substring(0, path.indexOf("_fines"));
        var product = Copperline.id("washed_" + metal + "_grain" + suffix);
        var selected = AllRecipeTypes.SPLASHING.find(new SingleRecipeInput(charge), level).orElse(null);
        if (selected == null || !selected.id().equals(Copperline.id("splashing/" + path))
                || !(selected.value() instanceof SplashingRecipe wash)
                || !standardRoll(wash.getRollableResults(), product)) return ItemStack.EMPTY;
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
