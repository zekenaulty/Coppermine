package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.BlockSnapshot;

/** Free site fixture. A broken or copied face confers no building rights or materials. */
public final class BuildingPlaque extends HorizontalDirectionalBlock implements EntityBlock {
    static final MapCodec<BuildingPlaque> CODEC = simpleCodec(BuildingPlaque::new);
    static final BooleanProperty STANDING = BooleanProperty.create("standing");
    static final String KEY = "Plaque";

    BuildingPlaque(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STANDING, false));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STANDING);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        // A frame lies flat on its wall. Without a wall it rests on a stand that reaches the ground.
        boolean standing = state.getValue(STANDING);
        int bottom = standing ? 0 : 1, depth = standing ? 3 : 1;
        return switch (state.getValue(FACING)) {
            case NORTH -> box(1, bottom, 16 - depth, 15, 15, 16);
            case SOUTH -> box(1, bottom, 0, 15, 15, depth);
            case EAST -> box(0, bottom, 1, depth, 15, 15);
            default -> box(16 - depth, bottom, 1, 16, 15, 15);
        };
    }

    private static boolean wall(BlockGetter level, BlockPos at, Direction front) {
        var back = at.relative(front.getOpposite());
        var support = level.getBlockState(back);
        return support.isFaceSturdy(level, back, front) || support.is(BlockTags.FENCES) || support.is(BlockTags.WALLS);
    }

    private static boolean grounded(BlockGetter level, BlockPos at) {
        return level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP);
    }

    /** The stand comes and goes with the wall behind the frame and the ground below it. */
    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                               LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        var front = state.getValue(FACING);
        if (side != Direction.DOWN && side != front.getOpposite()) return state;
        return state.setValue(STANDING, !wall(level, pos, front) && grounded(level, pos));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Face(pos, state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!(level instanceof ServerLevel server) || type != VillageBoardContent.FACE.get()) return null;
        return (world, pos, block, tile) -> {
            if ((world.getGameTime() + pos.hashCode()) % 40 == 0 && tile instanceof Face face) face.refresh(server);
        };
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                          Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) BuildingSession.plaque(sp, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static boolean bound(ServerLevel level, BlockPos pos, CompletedBuilding building) {
        return building != null && building.data().contains(KEY, Tag.TAG_LONG)
            && building.data().getLong(KEY) == pos.asLong() && level.hasChunkAt(pos)
            && level.getBlockEntity(pos) instanceof Face face && building.id().equals(face.id);
    }

    static void update(ServerLevel level, CompletedBuilding building) {
        if (building == null || !building.data().contains(KEY, Tag.TAG_LONG)) return;
        var pos = BlockPos.of(building.data().getLong(KEY));
        if (bound(level, pos, building)) ((Face) level.getBlockEntity(pos)).refresh(level);
    }

    // Never replace a sign, a plant, a fluid, reserved space or a plaque in an unloaded chunk.
    static boolean install(ServerPlayer player, CompletedBuilding building) {
        if (building == null || !building.owns(player) || !VillageCommissions.mayBuild(player)) return false;
        var level = player.serverLevel();
        if (level.captureBlockSnapshots) return false;
        if (building.data().contains(KEY, Tag.TAG_LONG)) {
            var old = BlockPos.of(building.data().getLong(KEY));
            if (!level.hasChunkAt(old)) return false;
            if (bound(level, old, building)) return true;
        }
        var front = building.facing().getOpposite();
        var corner = building.ground();
        var sites = VillageCommissions.Villages.in(level);
        var family = building.family();
        var plan = family == null ? VillageSchematics.get(building.data().getString("Family")) : null;
        // Schematics measure local X east. Authored starter plans measure right while facing south.
        int opposite = family != null ? family.layers.getFirst().getFirst().length() - 1
            : plan != null ? 1 - plan.size().getX() : 0;
        for (int height : List.of(2, 1)) for (int side : List.of(0, opposite)) {
            var back = corner.relative(building.facing().getClockWise(), side).above(height);
            var at = back.relative(front);
            if (!level.hasChunkAt(back) || !Blueprints.access(player, at, true) || !level.getBlockState(at).isAir()
                    || sites.overlaps(Set.of(at.asLong()))) continue;
            boolean wall = wall(level, at, front);
            if (!wall && (height != 1 || !grounded(level, at))) continue;
            if (!Blueprints.access(player, at) || !level.isEmptyBlock(at)) continue;
            var plaque = VillageBoardContent.PLAQUE.get().defaultBlockState().setValue(FACING, front).setValue(STANDING, !wall);
            var snapshot = BlockSnapshot.create(level.dimension(), level, at);
            boolean accepted = false;
            try {
                if (!level.setBlockAndUpdate(at, plaque)) return false;
                // Completion and replacement both need the owner's native event. A veto ends this attempt.
                if (ConstructionJob.vetoed(player, snapshot, wall ? front : Direction.UP)
                        || level.getBlockState(at) != plaque || !(level.getBlockEntity(at) instanceof Face face)) return false;
                building.data().putLong(KEY, at.asLong());
                face.id = building.id();
                face.setChanged();
                sites.setDirty();
                accepted = true;
                face.refresh(level);
                return true;
            } finally {
                if (!accepted && level.getBlockState(at).is(plaque.getBlock()))
                    snapshot.restore(snapshot.getFlags() | Block.UPDATE_CLIENTS);
            }
        }
        return false;
    }

    public static final class Face extends BlockEntity {
        UUID id;
        private CompoundTag lines = new CompoundTag();

        Face(BlockPos pos, BlockState state) { super(VillageBoardContent.FACE.get(), pos, state); }
        public CompoundTag lines() { return lines; }

        void refresh(ServerLevel level) {
            var building = id == null ? null : CompletedBuilding.find(level, id);
            var next = new CompoundTag();
            if (bound(level, worldPosition, building)) {
                var status = building.status(level, true);
                String type = status.typeFor(building);
                next.putString("Name", building.name().isBlank() ? type : building.name());
                next.putString("Type", type);
                next.putInt("Stage", building.stage());
                next.putString("Status", status.label());
                if (building.lot() != null && building.stage() < 5)
                    next.putString("Next", switch (building.stage()) {
                        case 1 -> "Water power";
                        case 2 -> "Barrel feed";
                        case 3 -> building.family() == VillageBlueprint.MILL_HOUSE ? "Ore / crush"
                            : WorkshopPlan.name(building.family(), 4, WorkshopPlan.specialty(building.family()));
                        default -> WorkshopPlan.name(building.family(), 5, building.branch());
                    });
            }
            if (!lines.equals(next)) {
                lines = next;
                setChanged();
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (id != null) tag.putUUID("Site", id);
        }

        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            id = tag.hasUUID("Site") ? tag.getUUID("Site") : null;
            lines = tag.getCompound("Letters");
        }

        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            var tag = new CompoundTag();
            tag.put("Letters", lines.copy());
            return tag;
        }

        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }
}
