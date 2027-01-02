package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A choice belongs to one drawing. Keep never gives a worker authority to remove a block. */
record WorkshopDriveChoices(List<Fit> fits, List<Line> kept, List<Line> wheels, boolean direct) {
    static final String KEY = "DriveFits";
    static final WorkshopDriveChoices NONE = new WorkshopDriveChoices(List.of(), List.of(), List.of(), false);

    enum Preset {
        CRUISE("C", WaterMillTier.ADVANCED_COMPACT, 64),
        FAST("F", WaterMillTier.ADVANCED_COMPACT, 256),
        HEAVY("H", WaterMillTier.ADVANCED_HEAVY, 256);

        final String code;
        final WaterMillTier tier;
        final int rpm;

        Preset(String code, WaterMillTier tier, int rpm) {
            this.code = code;
            this.tier = tier;
            this.rpm = rpm;
        }

        Block block() {
            return tier == WaterMillTier.ADVANCED_HEAVY ? WaterMillContent.ADVANCED_HEAVY.get()
                : WaterMillContent.ADVANCED_COMPACT.get();
        }

        boolean supports(double stress) {
            return rpm <= CompactWaterMillEntity.outputRpm(tier.large)
                && rpm * stress <= CompactWaterMillEntity.ratedCapacity(tier);
        }
    }

    record Line(String name, BlockPos hub, Direction.Axis axis, BlockPos consumer, Block stock,
                double stress, List<Preset> options, String limit) {
        BlockPos at(WorkshopLot lot, BlockPos offset) {
            return lot.local(-offset.getX(), offset.getY(), offset.getZ());
        }
        boolean wheel() { return stock == AllBlocks.WATER_WHEEL.get(); }
        Direction.Axis axis(WorkshopLot lot) {
            return (axis == Direction.Axis.X ? lot.forward().getCounterClockWise() : lot.forward()).getAxis();
        }
        boolean reverse(WorkshopLot lot) {
            return wheel() && lot.forward().getCounterClockWise().getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        }
        double load(ServerLevel level, WorkshopLot lot) {
            if (lot != null && level.getBlockEntity(at(lot, consumer)) instanceof AbstractMechanicalGolemEntity worker)
                return stress + worker.mobility.stress();
            return stress;
        }
    }

    // Save the exact prior hub separately from the requested fit. A changed part is never implicit swap stock.
    static String prior(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return "";
        String key = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        if (AllBlocks.WATER_WHEEL.has(state)) return key + "/" + state.getValue(BlockStateProperties.FACING).getName();
        if (state.getBlock() instanceof CompactWaterMillBlock)
            key += "/" + state.getValue(BlockStateProperties.HORIZONTAL_AXIS).getName();
        return level.getBlockEntity(pos) instanceof CompactWaterMillEntity mill
            ? key + "/" + mill.selectedRpm() + "/" + mill.reversed() : key;
    }

    record Fit(Line line, Preset preset, String before) {
        BlockPos at(WorkshopLot lot) { return line.at(lot, line.hub); }

        String label() { return line.name + " · " + preset.block().getName().getString() + " · " + preset.rpm + " RPM"; }

        String guide(WorkshopLot lot) {
            return label() + " at " + at(lot).toShortString() + " · " + coupling(lot) + " Sealed, no water needed.";
        }

        String coupling(WorkshopLot lot) {
            return "axle " + line.axis(lot) + (line.reverse(lot) ? ", reverse" : ", normal") + ". Set before coupling.";
        }

        ConstructionPlan.Cell cell() {
            var block = preset.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS, line.axis);
            return new ConstructionPlan.Cell(line.hub, (char) 0, block, Set.of("axis"), label());
        }

        boolean correct(Level level, WorkshopLot lot) {
            var pos = at(lot);
            return level.getBlockState(pos).is(preset.block())
                && level.getBlockState(pos).getValue(BlockStateProperties.HORIZONTAL_AXIS) == line.axis(lot)
                && level.getBlockEntity(pos) instanceof CompactWaterMillEntity mill
                && mill.selectedRpm() == preset.rpm && mill.reversed() == line.reverse(lot);
        }

        boolean authorized(ServerLevel level, WorkshopLot lot) {
            var pos = at(lot);
            return !before.isEmpty() && level.hasChunkAt(pos) && level.hasChunkAt(line.at(lot, line.consumer))
                && before.equals(prior(level, pos))
                && permitted(level, lot, line, preset);
        }

        // A paid hub already in place owes only the explicitly selected gear. Never reconfigure a
        // substitute, a later player setting, or an additional unit on the same network.
        boolean tune(ServerLevel level, WorkshopLot lot) {
            var pos = at(lot);
            if (!level.getBlockState(pos).is(preset.block()) || !authorized(level, lot)
                    || !(level.getBlockEntity(pos) instanceof CompactWaterMillEntity mill)) return false;
            return mill.setSelectedRpm(preset.rpm) && mill.setReversed(line.reverse(lot)) && correct(level, lot);
        }

        // A free setting change cannot turn into a parts order when this hub goes missing.
        boolean settingOnly() {
            return before.startsWith(BuiltInRegistries.BLOCK.getKey(preset.block()) + "/");
        }

        boolean installable(ServerLevel level, WorkshopLot lot) {
            if (settingOnly()) return false;
            var pos = at(lot);
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(line.at(lot, line.consumer))) return false;
            return level.isEmptyBlock(pos) ? permitted(level, lot, line, preset) : swap(level, lot);
        }

        boolean swap(ServerLevel level, WorkshopLot lot) {
            return !level.getBlockState(at(lot)).is(preset.block()) && authorized(level, lot);
        }

        ItemStack prepared(WorkshopLot lot, ItemStack part) {
            var result = part.copyWithCount(1);
            result.set(MillGearing.OUTPUT_RPM.get(), preset.rpm);
            result.set(MillGearing.REVERSED.get(), line.reverse(lot));
            return result;
        }

        ItemStack recovered(ServerLevel level, WorkshopLot lot) {
            var pos = at(lot);
            var result = new ItemStack(level.getBlockState(pos).getBlock());
            var installed = level.getBlockEntity(pos);
            if (installed != null) result.applyComponents(installed.collectComponents());
            return result;
        }
    }

    static List<Line> lines(WorkshopPlan plan) {
        return plan != null && plan.family() == VillageBlueprint.SAWMILL && plan.stage() == 5
            ? SawmillDrives.lines() : List.of();
    }

    static boolean supported(WorkshopPlan plan) { return !lines(plan).isEmpty(); }

    // Replacing a shared axle, dynamo or stronger drive would destroy a player choice beyond this order.
    private static boolean permitted(ServerLevel level, WorkshopLot lot, Line line, Preset preset) {
        if (!line.options.contains(preset) || !preset.supports(line.load(level, lot))) return false;
        if (lot == null) return true;
        if (!SawmillDrives.independent(level, lot, line)) return false;
        var pos = line.at(lot, line.hub);
        var state = level.getBlockState(pos);
        if (state.isAir()) return true;
        if (line.wheel() && AllBlocks.WATER_WHEEL.has(state))
            return state.getValue(BlockStateProperties.FACING).getAxis() == line.axis(lot);
        return state.getBlock() instanceof CompactWaterMillBlock mill && !mill.dynamo
            && state.getValue(BlockStateProperties.HORIZONTAL_AXIS) == line.axis(lot)
            && level.getBlockEntity(pos) instanceof CompactWaterMillEntity
            && (state.is(preset.block()) || CompactWaterMillEntity.ratedCapacity(mill.tier)
                < CompactWaterMillEntity.ratedCapacity(preset.tier));
    }

    /** The client chooses only codes from these rows. Counts, coordinates and settings never come from it. */
    record Quote(WorkshopDriveChoices selection, String codes, ListTag lines, List<String> prior, String summary) {
        boolean canOrder(ServerLevel level, WorkshopLot lot, WorkshopPlan base, boolean refit) {
            // A refit is only a change of drive on a standing hall. It cannot buy a second tier
            // or authorize construction at an unrelated hole in the building.
            return !refit || base.ready(level, lot) && selection.fits.stream().anyMatch(f -> !f.correct(level, lot));
        }

        void describe(CompoundTag data) {
            data.put("Drives", lines);
            data.putString("DriveCodes", codes);
            data.putString("SelectedDrives", summary);
        }
    }

    static Quote quote(ServerLevel level, WorkshopLot lot, WorkshopPlan plan, String requested) {
        var lines = lines(plan);
        if (lines.isEmpty() || !requested.isEmpty() && requested.length() != lines.size()) return null;
        var fits = new ArrayList<Fit>();
        var kept = new ArrayList<Line>();
        var wheels = new ArrayList<Line>();
        var rows = new ListTag();
        var before = new ArrayList<String>();
        var codes = new StringBuilder();
        var summary = new java.util.StringJoiner(" · ");
        for (var line : lines) {
            var pos = lot == null ? null : line.at(lot, line.hub);
            if (pos != null && (!level.hasChunkAt(pos) || !level.hasChunkAt(line.at(lot, line.consumer)))) return null;
            var state = pos == null ? Blocks.AIR.defaultBlockState() : level.getBlockState(pos);
            String old = pos == null ? "" : prior(level, pos);
            before.add(old);
            boolean stock = state.isAir();
            if (stock && line.wheel() && lot != null && !SawmillDrives.separate(level, lot, line)) return null;
            var code = requested.isEmpty() ? stock && !line.wheel() ? "C" : "K"
                : requested.substring(codes.length(), codes.length() + 1);
            var row = new CompoundTag();
            row.putString("Line", line.name);
            row.putString("Hub", pos == null ? "Right " + -line.hub.getX() + " · up " + line.hub.getY()
                + " · depth " + line.hub.getZ() : pos.toShortString());
            var installed = state.getBlock();
            var kinetic = pos != null && level.getBlockEntity(pos) instanceof KineticBlockEntity k ? k : null;
            row.putString("Now", stock ? "No drive yet" : installed.getName().getString()
                + (kinetic == null ? "" : " · " + Math.round(kinetic.getSpeed()) + " RPM"));
            row.putString("Limit", line.limit);
            var options = new ListTag();
            if (!stock || line.wheel()) {
                if (code.equals("K")) (stock ? wheels : kept).add(line);
                String part = stock ? "1 × Water Wheel" : "Keep installed · free";
                var keep = new CompoundTag();
                keep.putString("Code", "K");
                keep.putString("Label", stock ? "Wheel 8" : "Keep");
                keep.putString("Part", part);
                String power = "Keep your train. Check its actual speed and load.";
                if (stock || AllBlocks.WATER_WHEEL.has(state) && SawmillDrives.standardTrain(level, lot))
                    power = "Wheel 8 → saw 8 RPM · " + Math.round(8 * line.stress) + " / "
                        + Math.round(8 * BlockStressValues.getCapacity(AllBlocks.WATER_WHEEL.get()))
                        + " SU. Flow toward the door.";
                else if (kinetic instanceof CompactWaterMillEntity mill)
                    power = "Set " + mill.selectedRpm() + " RPM. Live network " + Math.round(mill.networkDemand())
                        + " / " + Math.round(mill.networkBudget()) + " SU.";
                keep.putString("Power", power);
                keep.putString("How", stock ? "Supply the drawn water source. Check the cut reaches the Depot."
                    : "No change to the hub, gears or current.");
                options.add(keep);
            }
            for (var preset : line.options) {
                if (!permitted(level, lot, line, preset)) continue;
                var fit = new Fit(line, preset, old);
                if (preset.code.equals(code)) fits.add(fit);
                boolean reuse = state.is(preset.block());
                var option = new CompoundTag();
                option.putString("Code", preset.code);
                option.putString("Label", preset.tier.large ? "Heavy " + preset.rpm : preset.rpm + " RPM");
                option.putString("Part", (reuse ? "Set installed · " : "1 × ") + preset.block().getName().getString());
                double load = line.load(level, lot);
                String cell = line.wheel() ? "" : load == line.stress
                    ? " · +" + 4 * preset.rpm + " with Spring Cell" : " · Spring Cell included";
                option.putString("Power", "Hub and " + line.name + " at " + preset.rpm + " RPM\n"
                    + Math.round(preset.rpm * load) + " / "
                    + Math.round(CompactWaterMillEntity.ratedCapacity(preset.tier)) + " SU" + cell);
                String axis = lot != null ? line.axis(lot) + (line.reverse(lot) ? ", reverse" : ", normal")
                    : line.wheel() ? "across. Reverse facing north or east" : line.axis == Direction.Axis.X ? "across" : "along";
                String supply = reuse ? "Free." : (stock ? "" : "Recover the old hub. ")
                    + "Builder uses plain mills. Fit preset mills by hand.";
                option.putString("How", supply + " No water. Set before coupling. Axle " + axis + ".");
                options.add(option);
            }
            var selected = options.stream().map(CompoundTag.class::cast)
                .filter(o -> o.getString("Code").equals(code)).findFirst().orElse(null);
            if (selected == null) return null;
            summary.add(line.name + " " + selected.getString("Label"));
            if (options.size() == 1 && code.equals("K"))
                row.putString("Limit", "Shared, geared or stronger drive. Keep it or restore the stock train before changing it.");
            row.put("Options", options);
            codes.append(code);
            rows.add(row);
        }
        return new Quote(new WorkshopDriveChoices(List.copyOf(fits), List.copyOf(kept), List.copyOf(wheels), lot == null),
            codes.toString(), rows, List.copyOf(before), summary.toString());
    }

    Fit at(WorkshopLot lot, BlockPos pos) {
        for (var fit : fits) if (fit.at(lot).equals(pos)) return fit;
        return null;
    }

    // Bind the alternative to the working unit the player saw. The caller checks the offer, site
    // and owner again before dropping just this one replacement from the saved guide.
    record Keep(Fit fit, String installed) {}

    Keep keep(ServerLevel level, WorkshopLot lot, WorkshopPlan base) {
        if (direct) return null;
        for (var fit : fits) {
            var pos = fit.at(lot);
            if (!level.hasChunkAt(pos) || fit.correct(level, lot)) continue;
            var line = fit.line;
            var machine = line.at(lot, line.consumer);
            if (!level.hasChunkAt(machine) || !(level.getBlockEntity(machine) instanceof KineticBlockEntity consumer)
                    || !HydraulicCommission.running(consumer)) continue;
            var socket = base.oriented(lot).stream().filter(cell -> lot.ground().offset(cell.offset()).equals(pos))
                .findFirst().orElseThrow();
            if (!socket.fitsWorkshop(level, pos, false)) continue;
            if (line.wheel() ? !WorkshopDrive.issue(level, lot, base.family()).isEmpty()
                    : !pos.equals(consumer.source) || !HydraulicCommission.compactPower(consumer)) continue;
            return new Keep(fit, prior(level, pos));
        }
        return null;
    }

    WorkshopDriveChoices retaining(Keep choice) {
        var remaining = fits.stream().filter(f -> !f.equals(choice.fit)).toList();
        var preserved = new ArrayList<>(kept);
        preserved.add(choice.fit.line);
        return new WorkshopDriveChoices(remaining, List.copyOf(preserved), wheels, direct);
    }

    // Only call for an unmet cell. Keep still accepts any compatible working setup supplied by hand.
    String creditIssue(WorkshopLot lot, BlockPos pos) {
        for (var line : kept) if (line.at(lot, line.hub).equals(pos)) return restore(pos);
        var fit = at(lot, pos);
        return fit != null && fit.settingOnly() ? restore(pos) : "";
    }

    private static String restore(BlockPos at) {
        return "Restore the drive at " + at.toShortString() + ". No replacement ordered. Cancel and review the bill to change it.";
    }

    WorkshopPlan apply(WorkshopPlan base) {
        if (fits.isEmpty() && kept.isEmpty() && wheels.isEmpty()) return base;
        var cells = new ArrayList<>(base.plan().cells());
        for (var fit : fits) {
            cells.replaceAll(c -> c.offset().equals(fit.line.hub) ? fit.cell() : c);
            // A fresh sealed front has an empty race. A retrofit leaves both ends of the existing race alone.
            if (direct && fit.line.wheel()) cells.replaceAll(c -> c.drive() != null && (c.symbol() == 'f' || c.symbol() == 'U')
                ? new ConstructionPlan.Cell(c.offset(), 'A', Blocks.AIR.defaultBlockState(), Set.of()) : c);
        }
        return new WorkshopPlan(base.family(), base.stage(), base.branch(),
            new ConstructionPlan(base.plan().title(), List.copyOf(cells)), base.proofs(), base.floorMill(), base.routes(), this);
    }

    String issue(ServerLevel level, WorkshopLot lot) {
        for (var line : kept) {
            var pos = line.at(lot, line.hub);
            if (!level.hasChunkAt(pos)) return "Load " + pos.toShortString() + ".";
            if (level.isEmptyBlock(pos)) return restore(pos);
        }
        for (var fit : fits) {
            if (!level.hasChunkAt(fit.at(lot))) return "Load " + fit.at(lot).toShortString() + ".";
            if (fit.settingOnly() && !level.getBlockState(fit.at(lot)).is(fit.preset.block())) return restore(fit.at(lot));
            if (!fit.correct(level, lot)) {
                var pos = fit.at(lot);
                if (!level.isEmptyBlock(pos) && !fit.before.equals(prior(level, pos)))
                    return "Check " + fit.line.name + " hub at " + pos.toShortString()
                        + ". Changed since order. Check the bill before adjusting or replacing it.";
                // Keep the two-line bill header short. How to includes the full part and water advice.
                return fit.line.name + " at " + pos.toShortString() + " · " + fit.preset.rpm + " RPM · " + fit.coupling(lot);
            }
            if (!SawmillDrives.independent(level, lot, fit.line))
                return fit.line.name + " · check the 1:1 shafts and disconnect extra loads at " + fit.at(lot).toShortString() + ".";
        }
        return "";
    }

    void save(CompoundTag tag) {
        if (fits.isEmpty() && kept.isEmpty() && wheels.isEmpty()) {
            tag.remove(KEY);
            return;
        }
        var entries = new ListTag();
        for (var fit : fits) {
            var entry = new CompoundTag();
            entry.putLong("Hub", fit.line.hub.asLong());
            entry.putString("Preset", fit.preset.code);
            entry.putString("Before", fit.before);
            entries.add(entry);
        }
        for (var line : kept) {
            var entry = new CompoundTag();
            entry.putLong("Hub", line.hub.asLong());
            entry.putString("Preset", "K");
            entries.add(entry);
        }
        // An explicit new wheel owes a part and a water source. An absent front entry must
        // never turn an ordered sealed motor into this cheaper, different drawing.
        for (var line : wheels) {
            var entry = new CompoundTag();
            entry.putLong("Hub", line.hub.asLong());
            entry.putString("Preset", "W");
            entries.add(entry);
        }
        tag.put(KEY, entries);
    }

    static WorkshopDriveChoices read(WorkshopPlan base, CompoundTag tag, boolean direct) {
        if (!tag.contains(KEY)) return NONE;
        var entries = tag.getList(KEY, Tag.TAG_COMPOUND);
        var lines = lines(base);
        if (entries.isEmpty() || entries.size() != lines.size() || tag.contains(WorkshopDesign.KEY)) return null;
        var fits = new ArrayList<Fit>();
        var kept = new ArrayList<Line>();
        var wheels = new ArrayList<Line>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            var line = lines.stream().filter(l -> l.hub.asLong() == entry.getLong("Hub")).findFirst().orElse(null);
            if (!entry.contains("Hub", Tag.TAG_LONG) || line == null || kept.contains(line) || wheels.contains(line)
                    || fits.stream().anyMatch(f -> f.line == line)) return null;
            if (line.wheel() && entry.getString("Preset").equals("W") && !entry.contains("Before")) {
                wheels.add(line);
                continue;
            }
            if (!direct && entry.getString("Preset").equals("K") && !entry.contains("Before")) {
                kept.add(line);
                continue;
            }
            if (!entry.contains("Before", Tag.TAG_STRING)) return null;
            var preset = line.options.stream().filter(p -> p.code.equals(entry.getString("Preset"))).findFirst().orElse(null);
            if (preset == null || direct && !entry.getString("Before").isEmpty()) return null;
            fits.add(new Fit(line, preset, entry.getString("Before")));
        }
        return new WorkshopDriveChoices(List.copyOf(fits), List.copyOf(kept), List.copyOf(wheels), direct);
    }
}
