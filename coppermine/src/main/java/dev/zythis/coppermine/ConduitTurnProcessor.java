package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

/**
 * {@code "processor_type": "coppermine:conduit_turn"}. A conduit saves its ports and closed sides by face, and a template
 * copies block entity data as it is, so a turned building would point every port the wrong way. This turns the saved
 * faces with the template, the way the template turns block states: mirror first, then rotation.
 */
public final class ConduitTurnProcessor extends StructureProcessor {
    public static final ConduitTurnProcessor INSTANCE = new ConduitTurnProcessor();
    public static final MapCodec<ConduitTurnProcessor> CODEC = MapCodec.unit(INSTANCE);

    private ConduitTurnProcessor() {}

    @Override
    public @Nullable StructureBlockInfo processBlock(LevelReader level, BlockPos offset, BlockPos pos, StructureBlockInfo original,
                                                     @Nullable StructureBlockInfo current, StructurePlaceSettings settings) {
        if (current == null || current.nbt() == null || !(current.state().getBlock() instanceof CopperlineConduitBlock)) return current;
        return new StructureBlockInfo(current.pos(), current.state(), turn(current.nbt(), settings.getMirror(), settings.getRotation()));
    }

    static Direction turn(Direction face, Mirror mirror, Rotation rotation) {
        return rotation.rotate(mirror.mirror(face));
    }

    /** The conduit's saved data with every face-keyed entry moved to the face it now looks along. */
    static CompoundTag turn(CompoundTag tag, Mirror mirror, Rotation rotation) {
        var out = tag.copy();
        ConduitHardware.turn(out, mirror, rotation);
        if (tag.contains("ShaftEnds")) {
            // Never carry a source position or a stress-network identifier into a template copy.
            for (var key : new String[]{"Source", "Network", "Speed", "Sequence"}) out.remove(key);
            out.putBoolean("NeedsSpeedUpdate", true);
        }
        var rules = out.getList("BlockFaces", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < rules.size(); i++) {
            var rule = rules.getCompound(i);
            rule.remove(ConduitOrder.KEY);
            for (var key : new String[]{"Arm", "Target"}) {
                var side = Direction.byName(rule.getString(key));
                if (side != null) rule.putString(key, turn(side, mirror, rotation).getName());
            }
        }
        if (tag.contains("Ports")) {
            var all = tag.getCompound("Ports");
            var turned = new CompoundTag();
            for (var domain : all.getAllKeys()) {
                var faces = all.getCompound(domain);
                var moved = new CompoundTag();
                for (var name : faces.getAllKeys()) {
                    var face = Direction.byName(name);
                    var entry = faces.get(name);
                    if (entry instanceof CompoundTag port) {
                        var settings = port.copy();
                        settings.remove(ConduitOrder.KEY);
                        entry = settings;
                    }
                    if (entry != null) moved.put(face == null ? name : turn(face, mirror, rotation).getName(), entry.copy());
                }
                turned.put(domain, moved);
            }
            out.put("Ports", turned);
        }
        for (var key : new String[]{"ClosedSides", "ItemOutlets", "ShaftEnds"})
            if (tag.contains(key)) out.putInt(key, bits(tag.getInt(key), 1, mirror, rotation));
        if (tag.contains("ItemModes")) out.putInt("ItemModes", bits(tag.getInt("ItemModes"), 2, mirror, rotation));
        return out;
    }

    /** A mask of {@code width} bits a face, by face ordinal, with each face's bits moved to its turned face. */
    private static int bits(int mask, int width, Mirror mirror, Rotation rotation) {
        int field = (1 << width) - 1, out = 0;
        for (var face : Direction.values()) {
            int value = (mask >> (width * face.ordinal())) & field;
            out |= value << (width * turn(face, mirror, rotation).ordinal());
        }
        return out;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return dev.zythis.coppermine.palette.Palettes.CONDUIT_TURN.get();
    }
}
