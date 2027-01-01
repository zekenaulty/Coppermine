package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** A quote is local to one building session. Re-read the loaded site on save. */
record WorkshopCapture(boolean markers, CompoundTag drawing, CompoundTag revisions, String issue) {
    private static WorkshopCapture fail(String issue) {
        return new WorkshopCapture(false, new CompoundTag(), new CompoundTag(), issue);
    }

    // The minimum remains one solid support at each authored position. A dry decorative cube
    // may stand in for a post, floor, roof or solid trim, never a gap, light, fitting or drive.
    static boolean fits(Level level, BlockPos pos, ConstructionPlan.Cell cell, boolean mill) {
        if (cell.matches(level, pos)) return true;
        if ("FPR".indexOf(cell.symbol()) < 0 && !(cell.architectural() && cell.symbol() == 0
                && cell.sample().isCollisionShapeFullBlock(level, pos))) return false;
        // Other workshops accept covers only through the authored match above. Preserve
        // existing mill drawings that use a decorative facade as a structural finish.
        var material = mill ? VillageBlueprint.materialAt(level, pos, cell.architectural()) : level.getBlockState(pos);
        return support(level, pos, material);
    }

    static boolean support(Level level, BlockPos pos, BlockState material) {
        return decoration(material) && material.getFluidState().isEmpty()
            && material.isCollisionShapeFullBlock(level, pos) && material.isFaceSturdy(level, pos, Direction.UP);
    }

    private static boolean decoration(BlockState s) {
        return !s.hasBlockEntity() && !(s.getBlock() instanceof FallingBlock) && !s.isSignalSource()
            && s.getBlock().asItem() instanceof BlockItem && s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) >= 0;
    }

    static WorkshopCapture inspect(ServerPlayer player, CompletedBuilding site, boolean markers) {
        var level = player.serverLevel();
        var lot = site.lot();
        var family = site.family();
        if (lot == null || !site.owns(player) || !VillageCommissions.mayBuild(player)
                || !player.canInteractWithBlock(site.machine(), 1) || !MillUpgrade.matchesLot(site.data(), lot)
                || !Blueprints.sameWorld(player, site.data()) || !WorkshopPlan.valid(family, site.stage(), site.branch())
                || !site.loaded(level) || !site.id().equals(CompletedBuilding.idOf(MillUpgrade.registered(level, site.machine())))
                || lot.accessible(player, false) == null)
            return fail("Visit your own completed workshop. Check access and load the entire lot.");
        var drawing = new CompoundTag();
        var shape = new CompoundTag();
        drawing.put(WorkshopDesign.KEY, shape);
        var print = new WorkshopPrint(family, site.stage(), site.branch());
        drawing.putString("Design", print.design());
        drawing.putInt("LayoutVersion", lot.version());
        shape.putString("Source", site.stage() == 1 ? print.design() : print.key());
        var base = ConstructionPlan.preset(print.design(), false, false, lot.floorMill());
        if (site.stage() > 1) {
            drawing.putString(WorkshopPrint.KEY, print.key());
            var target = print.target(lot.floorMill());
            String problem = WorkshopTrial.check(level, lot, target, false);
            if (!problem.isEmpty()) return fail(problem);
            base = target.plan();
        }
        String lock = WorkshopDesign.lock(player, drawing);
        if (!lock.isEmpty()) return fail(lock);
        var required = new HashMap<BlockPos, ConstructionPlan.Cell>();
        for (var cell : base.oriented(lot.forward())) {
            var pos = lot.ground().offset(cell.offset());
            if (!fits(level, pos, cell, family == VillageBlueprint.MILL_HOUSE)) return fail("Check " + pos.toShortString() + " · " + cell.guide(level, pos));
            required.put(pos, cell);
        }
        var box = markers ? frame(player, lot) : BoundingBox.encapsulatingPositions(required.keySet()).orElseThrow();
        if (box == null) return fail("Link one frame just outside the footprint, one above ground. Keep the interior inside the lot.");
        for (var pos : required.keySet()) if (!box.isInside(pos)) return fail("Include " + pos.toShortString() + " inside the markers.");

        var cells = new ArrayList<Integer>();
        var palette = new ListTag();
        var indices = new IdentityHashMap<BlockState, Integer>();
        var inverse = VillageSchematics.rotation(lot.forward().getAxis() == Direction.Axis.X
            ? lot.forward().getOpposite() : lot.forward());
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            var state = level.getBlockState(pos);
            var cell = required.get(pos);
            // The automatic outline does not bill terrain between isolated foundations.
            if (cell == null && !markers && pos.getY() == lot.ground().getY()) continue;
            if (state.is(SurveyContent.MARKER.get()) || BuildingPlaque.bound(level, pos, site)) {
                if (cell != null && !cell.clearance()) return fail("Move the marker at " + pos.toShortString());
                state = Blocks.AIR.defaultBlockState();
            }
            if (state.isAir() && cell == null) continue;
            boolean utility = state.getBlock() instanceof CopperlineConduitBlock;
            if (cell == null && !utility && !decoration(state)
                    || cell != null && cell.clearance() && !state.isAir() && !decoration(state))
                return fail("Exclude " + state.getBlock().getName().getString() + " at " + pos.toShortString() + " with markers.");
            var half = state.getOptionalValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            if (half.isPresent()) {
                var partner = half.get() == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
                if (!box.isInside(partner) || !level.getBlockState(partner).is(state.getBlock())
                        || level.getBlockState(partner).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == half.get())
                    return fail("Include both halves of " + state.getBlock().getName().getString() + " at " + pos.toShortString());
            }
            int cover = -1;
            if (utility) {
                if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity)) return fail("Check conduit " + pos.toShortString());
                var face = ConduitFacade.at(level, pos);
                if (face != null && !ConduitFacade.allowed(face, level, pos)) return fail("Check cover " + pos.toShortString());
                cover = index(indices, palette, face == null ? Blocks.AIR.defaultBlockState() : shape(face).rotate(inverse));
            }
            var relative = new ConstructionPlan.Cell(pos.subtract(lot.ground()), (char) 0, shape(state),
                Set.of(), "Fit").rotate(inverse);
            var offset = relative.offset();
            cells.add(offset.getX());
            cells.add(offset.getY());
            cells.add(offset.getZ());
            cells.add(index(indices, palette, relative.sample()));
            cells.add(cover);
            if (palette.size() > 256) return fail("Use at most 256 different block states.");
        }
        shape.put("Palette", palette);
        shape.putIntArray("Cells", cells);
        return new WorkshopCapture(markers, drawing, WorkshopDesign.revisions(player), "");
    }

    private static int index(IdentityHashMap<BlockState, Integer> indices, ListTag palette, BlockState state) {
        return indices.computeIfAbsent(state, value -> {
            palette.add(NbtUtils.writeBlockState(value));
            return palette.size() - 1;
        });
    }

    // Start with defaults. Never carry power, neighbor links, port configuration or entity tags.
    private static BlockState shape(BlockState state) {
        if (state.isAir()) return Blocks.AIR.defaultBlockState();
        if (state.is(Blocks.WATER)) return state;
        var result = state.getBlock().defaultBlockState();
        var props = WorkshopDesign.properties(state);
        for (var property : state.getProperties())
            if (props.contains(property.getName())) result = copy(result, state, property);
        return result;
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState to, BlockState from, Property<T> property) {
        return to.setValue(property, from.getValue(property));
    }

    CompoundTag preview(ServerPlayer player) {
        var tag = new CompoundTag();
        var plan = WorkshopDesign.read(player.level(), drawing);
        tag.put("Drawing", drawing);
        tag.putString("Type", WorkshopDesign.description(drawing));
        tag.putBoolean("Markers", markers);
        tag.put("Revisions", revisions);
        tag.put("Bill", WorkshopDesign.bill(plan));
        var manual = new ArrayList<Integer>();
        for (int i = 0; i < plan.cells().size(); i++) {
            var cell = plan.cells().get(i);
            if (!cell.clearance() && (!ConstructionJob.safe(cell.sample().getBlock().asItem())
                    || cell.sample().getOptionalValue(BlockStateProperties.SLAB_TYPE).orElse(SlabType.BOTTOM) != SlabType.BOTTOM
                    || cell.sample().getOptionalValue(BlockStateProperties.HANGING).orElse(false)
                    || !cell.sample().getFluidState().isEmpty())) manual.add(i);
        }
        tag.putIntArray("Manual", manual);
        return tag;
    }

    // Do not use an unrestricted nearest-marker or auto-height scan at a chunk boundary.
    private static BoundingBox frame(ServerPlayer player, WorkshopLot lot) {
        var level = player.serverLevel();
        var area = lot.bounds();
        int y = area.minY() + 1;
        var ring = new BoundingBox(area.minX() - 1, y, area.minZ() - 1, area.maxX() + 1, y, area.maxZ() + 1);
        var points = new HashSet<BlockPos>();
        for (var pos : BlockPos.betweenClosed(ring.minX(), y, ring.minZ(), ring.maxX(), y, ring.maxZ())) {
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof SurveyContent.MarkerEntity marker
                    && !marker.links.isEmpty()) points.add(pos.immutable());
        }
        if (points.size() < 3 || points.size() > SurveyContent.MAX_GROUP) return null;
        var todo = new ArrayDeque<BlockPos>();
        var start = points.iterator().next();
        todo.add(start);
        var lead = (SurveyContent.MarkerEntity) level.getBlockEntity(start);
        var visited = new HashSet<BlockPos>();
        while (!todo.isEmpty()) {
            var at = todo.removeFirst();
            if (!visited.add(at)) continue;
            if (!Blueprints.access(player, at) || !(level.getBlockEntity(at) instanceof SurveyContent.MarkerEntity marker)
                    || marker.down != lead.down || marker.height != lead.height || marker.auto != lead.auto) return null;
            for (var link : marker.links) {
                if (!points.contains(link) || !(level.getBlockEntity(link) instanceof SurveyContent.MarkerEntity neighbor)
                        || !neighbor.links.contains(at)) return null;
                todo.add(link);
            }
        }
        if (!visited.equals(points)) return null;
        var bounds = BoundingBox.encapsulatingPositions(points).orElseThrow();
        if (bounds.getXSpan() < 3 || bounds.getZSpan() < 3 || lead.down != 1) return null;
        int top = lead.auto ? area.maxY() : y + lead.height - 1;
        if (top < y || top > area.maxY()) return null;
        return new BoundingBox(bounds.minX() + 1, area.minY(), bounds.minZ() + 1,
            bounds.maxX() - 1, top, bounds.maxZ() - 1);
    }
}
