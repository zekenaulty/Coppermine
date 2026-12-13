package dev.mycraft.copperline.worldedit.server.template;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** A structure template's first palette, read through its saved form. */
public record TemplateBlocks(Vec3i size, List<BlockState> palette, List<Entry> blocks) {
    /** One stored position: palette index and block-entity data without coordinates. */
    public record Entry(BlockPos pos, int state, @Nullable CompoundTag data) {
        public BlockState blockState(List<BlockState> palette) {
            return palette.get(state);
        }
    }

    public static TemplateBlocks read(ServerLevel level, StructureTemplate template) {
        return read(level.registryAccess().lookupOrThrow(Registries.BLOCK), template);
    }

    public static TemplateBlocks read(HolderGetter<Block> lookup, StructureTemplate template) {
        CompoundTag tag = template.save(new CompoundTag());
        ListTag sizeTag = tag.getList("size", Tag.TAG_INT);
        Vec3i size = sizeTag.size() == 3
                ? new Vec3i(sizeTag.getInt(0), sizeTag.getInt(1), sizeTag.getInt(2))
                : Vec3i.ZERO;
        ListTag paletteTag = tag.contains("palettes", Tag.TAG_LIST)
                ? tag.getList("palettes", Tag.TAG_LIST).getList(0)
                : tag.getList("palette", Tag.TAG_COMPOUND);
        List<BlockState> palette = new ArrayList<>(paletteTag.size());
        for (int i = 0; i < paletteTag.size(); i++) {
            palette.add(NbtUtils.readBlockState(lookup, paletteTag.getCompound(i)));
        }
        ListTag blocksTag = tag.getList("blocks", Tag.TAG_COMPOUND);
        List<Entry> blocks = new ArrayList<>(blocksTag.size());
        for (int i = 0; i < blocksTag.size(); i++) {
            CompoundTag blockTag = blocksTag.getCompound(i);
            ListTag pos = blockTag.getList("pos", Tag.TAG_INT);
            int state = blockTag.getInt("state");
            if (pos.size() != 3 || state < 0 || state >= palette.size()) {
                continue;
            }
            CompoundTag data = blockTag.contains("nbt", Tag.TAG_COMPOUND) ? blockTag.getCompound("nbt") : null;
            blocks.add(new Entry(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)), state, data));
        }
        return new TemplateBlocks(size, List.copyOf(palette), List.copyOf(blocks));
    }

    public boolean valid() {
        return size.getX() > 0 && size.getY() > 0 && size.getZ() > 0 && !palette.isEmpty();
    }
}
