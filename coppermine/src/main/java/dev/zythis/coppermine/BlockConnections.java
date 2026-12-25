package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.mixin.TemplatePalettes;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

/** Joins fences, glass panes and iron bars in buildings the mod places, by the game's own rules (#573). */
public final class BlockConnections {
    private BlockConnections() {}

    /**
     * Corrects saved connections. Village and dungeon pieces are placed exactly as stored, without asking neighbours,
     * so a building drawn with plain fences would keep them unjoined. A side facing a cell the template doesn't hold
     * is left as saved, because only the finished world knows what stands there.
     */
    public static void connect(StructureTemplate template) {
        for (var palette : ((TemplatePalettes) template).coppermine$palettes()) connect(palette.blocks());
    }

    private static void connect(List<StructureBlockInfo> blocks) {
        if (blocks.stream().noneMatch(b -> joins(b.state()))) return;
        Map<BlockPos, BlockState> cells = new HashMap<>(blocks.size() * 2);
        for (var block : blocks) cells.put(block.pos(), built(block));
        blocks.replaceAll(block -> {
            var state = block.state();
            if (!joins(state)) return block;
            for (var side : Direction.Plane.HORIZONTAL) {
                var other = cells.get(block.pos().relative(side));
                if (other != null) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), joined(state, other, side));
            }
            return state == block.state() ? block : new StructureBlockInfo(block.pos(), state, block.nbt());
        });
    }

    /** What a cell becomes once built: a jigsaw is replaced by its final state, and a void leaves the ground alone. */
    private static BlockState built(StructureBlockInfo block) {
        if (block.state().is(Blocks.STRUCTURE_VOID)) return null;
        if (!block.state().is(Blocks.JIGSAW)) return block.state();
        if (block.nbt() == null) return null;
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), block.nbt().getString("final_state"), false).blockState();
        } catch (CommandSyntaxException unreadable) {
            return null;
        }
    }

    static boolean joins(BlockState state) {
        return state.getBlock() instanceof FenceBlock || state.getBlock() instanceof IronBarsBlock;
    }

    /** The same block with no side joined, for comparing buildings by what was built. */
    static BlockState unjoined(BlockState state) {
        if (joins(state)) for (var side : Direction.Plane.HORIZONTAL) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), false);
        return state;
    }

    private static boolean joined(BlockState state, BlockState other, Direction side) {
        boolean sturdy = other.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, side.getOpposite());
        return state.getBlock() instanceof FenceBlock fence ? fence.connectsTo(other, sturdy, side.getOpposite())
            : ((IronBarsBlock) state.getBlock()).attachsTo(other, sturdy);
    }

    /**
     * The state a builder should set. Setting a block tells its neighbours to join it but never joins it to them, so a
     * run of plain bars ends up joined on one side only.
     */
    static BlockState inPlace(LevelAccessor level, BlockPos pos, BlockState state) {
        return joins(state) || state.getBlock() instanceof WallBlock ? Block.updateFromNeighbourShapes(state, level, pos) : state;
    }

    /**
     * Joins fences and panes to whatever stands beside a site's pieces, after its last piece in this chunk. A chunk
     * still generating can't see its neighbours yet, so the game joins these when the chunk is first ready to tick. A
     * site placed into finished chunks is joined here, with one more row for a seam on the last chunk's edge.
     */
    static void joinPieces(LevelAccessor level, BoundingBox buildings, BoundingBox clip) {
        for (int cx = clip.minX() >> 4; cx <= clip.maxX() >> 4; cx++) for (int cz = clip.minZ() >> 4; cz <= clip.maxZ() >> 4; cz++) {
            var chunk = level.getChunk(cx, cz);
            boolean generating = chunk instanceof ProtoChunk && !(chunk instanceof ImposterProtoChunk);
            int edge = generating ? 0 : 1;
            int minX = Math.max(buildings.minX(), Math.max(clip.minX(), cx << 4) - edge), maxX = Math.min(buildings.maxX(), Math.min(clip.maxX(), (cx << 4) + 15) + edge);
            int minZ = Math.max(buildings.minZ(), Math.max(clip.minZ(), cz << 4) - edge), maxZ = Math.min(buildings.maxZ(), Math.min(clip.maxZ(), (cz << 4) + 15) + edge);
            int top = Math.min(clip.maxY(), chunk.getHighestSectionPosition() + 15);
            for (var pos : BlockPos.betweenClosed(minX, Math.max(clip.minY(), buildings.minY()), minZ, maxX, top, maxZ)) {
                if (!generating && !level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                var state = level.getBlockState(pos);
                if (!joins(state)) continue;
                if (generating) chunk.markPosForPostprocessing(pos.immutable());
                else level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS);
            }
        }
    }
}
