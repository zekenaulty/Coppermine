package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Player ledger only. The shelf points at the latest revision. Each paid paper pins its own drawing. */
final class WorkshopDesign {
    // Keep the existing ledger, packet and issued sheet keys, including pre-family mill drawings.
    static final String KEY = "PersonalMill";
    private static final String SHELF = "PersonalMills";
    static final String PREFIX = "mill@";
    private static final Set<String> GEOMETRY = Set.of("facing", "axis", "horizontal_axis", "half",
        "axis_along_first", "hanging", "waterlogged", "rotation", "face", "attachment", "hinge");
    private static final List<IntegerProperty> STACKS = List.of(BlockStateProperties.CANDLES,
        BlockStateProperties.PICKLES, BlockStateProperties.LAYERS, BlockStateProperties.EGGS, BlockStateProperties.FLOWER_AMOUNT);

    private WorkshopDesign() {}

    static Set<String> properties(BlockState state) {
        if (state.is(Blocks.WATER) && state.getFluidState().isSource()) return Set.of("level");
        return state.getProperties().stream()
            .filter(p -> GEOMETRY.contains(p.getName()) || p == BlockStateProperties.SLAB_TYPE || STACKS.contains(p))
            .map(p -> p.getName()).collect(Collectors.toUnmodifiableSet());
    }

    private static VillageBlueprint family(CompoundTag design) {
        var family = WorkshopLot.family(design);
        if (family == null || !family.workshop() || !design.contains(KEY) || design.contains("Job")
                || design.contains("Palette") || design.contains(MillUpgrade.KEY)
                || !WorkshopLot.knownLayout(family, design)) return null;
        var tier = WorkshopPrint.read(design);
        if (design.contains(WorkshopPrint.KEY) && tier == null) return null;
        var shape = design.getCompound(KEY);
        if (!shape.contains("Source")) return family == VillageBlueprint.MILL_HOUSE ? family : null;
        String source = tier == null ? design.getString("Design") : tier.key();
        return source.equals(shape.getString("Source")) ? family : null;
    }

    static String lock(ServerPlayer player, CompoundTag design) {
        var family = family(design);
        if (family == null) return "Unknown workshop drawing.";
        var tier = WorkshopPrint.read(design);
        if (tier != null) return tier.lock(player);
        if (family.needsCoolerWorld(player.level())) return VillageBlueprint.WATER_WARNING;
        return VillageCommissions.ledger(player).getCompound(Blueprints.LEARNED).getBoolean(design.getString("Design"))
            ? "" : "Learn the " + family.title + " first.";
    }

    static CompoundTag revisions(ServerPlayer player) {
        var shelf = VillageCommissions.ledger(player).getCompound(SHELF);
        var tag = new CompoundTag();
        for (var name : shelf.getAllKeys()) tag.putInt(name, shelf.getCompound(name).getInt("Revision"));
        return tag;
    }

    static String save(ServerPlayer player, String name, CompoundTag drawing) {
        name = name.strip();
        if (name.isEmpty() || name.length() > BuildingSession.NAME_LIMIT || name.codePoints().anyMatch(c ->
                c == 167 || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT))
            return "Choose a short, plain design name.";
        var shelf = Copperline.child(VillageCommissions.ledger(player), SHELF);
        if (shelf.size() >= 16 && !shelf.contains(name)) return "Design shelf full. Reuse a name to revise it.";
        int revision = shelf.getCompound(name).getInt("Revision") + 1;
        var saved = drawing.copy();
        saved.putString("Title", name + " · r" + revision);
        saved.putInt("Revision", revision);
        saved.putString("Key", PREFIX + UUID.randomUUID());
        shelf.put(name, saved);
        return "Saved " + saved.getString("Title") + ". Print at Schematic Table → Blueprints.";
    }

    static CompoundTag find(CompoundTag ledger, String key) {
        var shelf = ledger.getCompound(SHELF);
        for (var name : shelf.getAllKeys()) {
            var saved = shelf.getCompound(name);
            if (saved.getString("Key").equals(key)) return saved;
        }
        return new CompoundTag();
    }

    static void catalog(ServerPlayer player, ListTag rows) {
        var shelf = VillageCommissions.ledger(player).getCompound(SHELF);
        for (var name : shelf.getAllKeys().stream().sorted().toList()) {
            var saved = shelf.getCompound(name);
            var plan = read(player.level(), saved);
            if (plan == null) continue;
            var row = new CompoundTag();
            row.putString("Key", saved.getString("Key"));
            row.putString("Title", plan.title());
            row.putBoolean(KEY, true);
            row.putString("Lock", lock(player, saved));
            row.putString("Height", description(saved));
            var lines = bill(plan);
            for (var cell : plan.cells()) {
                if (cell.cover() != null) lines.add(StringTag.valueOf(location(cell) + " " + cell.instruction()));
            }
            row.put("Materials", lines);
            row.putString("Hint", "A supplied Artisan can place every part. Set up power, water and filters here.");
            rows.add(row);
        }
    }

    static String description(CompoundTag design) {
        var tier = WorkshopPrint.read(design);
        return tier == null ? WorkshopLot.family(design).title + " I" : tier.title();
    }

    static String location(ConstructionPlan.Cell cell) {
        var p = cell.offset();
        return -p.getX() + "," + p.getY() + "," + p.getZ();
    }

    static ListTag bill(ConstructionPlan plan) {
        var counts = new TreeMap<String, Integer>();
        for (var cell : plan.cells()) {
            var state = cell.sample();
            if (cell.clearance()) continue;
            if (state.getFluidState().isSource() || state.is(FanModuleContent.WASHING_CHAMBER.get()))
                counts.merge("Water bucket", 1, Integer::sum);
            if (!state.is(Blocks.WATER) && state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    .orElse(null) != DoubleBlockHalf.UPPER) counts.merge(item(state), units(state), Integer::sum);
            if (cell.cover() != null && !cell.cover().isAir()) counts.merge(item(cell.cover()), 1, Integer::sum);
        }
        var lines = new ListTag();
        counts.forEach((name, count) -> lines.add(StringTag.valueOf(count + " × " + name)));
        return lines;
    }

    // Count placed items, independent of transient settings such as a candle's flame.
    static int units(BlockState state) {
        if (state.getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(null) == SlabType.DOUBLE) return 2;
        for (var count : STACKS) if (state.hasProperty(count)) return state.getValue(count);
        return 1;
    }

    private static String item(BlockState state) {
        var item = WorkshopBuilder.placedItem(state);
        return item == Items.AIR ? state.getBlock().getName().getString() : item.getDescription().getString();
    }

    static ConstructionPlan read(Level level, CompoundTag design) {
        var family = family(design);
        if (family == null) return null;
        var bounds = WorkshopLot.preview(design, BlockPos.ZERO, Direction.SOUTH).bounds();
        var tag = design.getCompound(KEY);
        var palette = tag.getList("Palette", 10);
        if (palette.isEmpty() || palette.size() > 256) return null;
        var lookup = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        var states = new ArrayList<BlockState>();
        for (int i = 0; i < palette.size(); i++) {
            var entry = palette.getCompound(i);
            var state = NbtUtils.readBlockState(lookup, entry);
            if (state.isAir() && !entry.getString("Name").equals("minecraft:air")) return null;
            states.add(state);
        }
        var cells = new ArrayList<ConstructionPlan.Cell>();
        var data = tag.getIntArray("Cells");
        if (data.length == 0 || data.length % 5 != 0 || data.length > 5 * WorkshopLot.WIDTH * WorkshopLot.WIDTH * bounds.getYSpan()) return null;
        var seen = new HashSet<BlockPos>();
        for (int i = 0; i < data.length; i += 5) {
            var at = new BlockPos(data[i], data[i + 1], data[i + 2]);
            int index = data[i + 3], facade = data[i + 4];
            if (index < 0 || index >= states.size() || facade < -1 || facade >= states.size()
                    || !seen.add(at) || !bounds.isInside(at)) return null;
            var state = states.get(index);
            var cover = facade < 0 ? null : states.get(facade);
            if ((cover != null) != (state.getBlock() instanceof CopperlineConduitBlock)) return null;
            String label = state.isAir() ? "Clear passage" : state.is(Blocks.WATER)
                ? state.getFluidState().isSource() ? "Water source" : "Flowing water" : item(state);
            if (cover != null) label += cover.isAir() ? " · uncovered" : " + " + item(cover) + " cover";
            cells.add(new ConstructionPlan.Cell(at, (char) 0, state, properties(state), label, List.of(), null, false, cover));
        }
        var tier = WorkshopPrint.read(design);
        boolean floor = WorkshopLot.floorMill(design);
        var required = tier == null ? ConstructionPlan.preset(family.name(), false, false, floor)
            : tier.target(floor).plan();
        for (var cell : required.cells()) if (!seen.contains(cell.offset())) return null;
        return new ConstructionPlan(design.getString("Title"), List.copyOf(cells));
    }
}
