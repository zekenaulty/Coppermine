package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import dev.zythis.coppermine.worldedit.common.network.WorldEditNetwork;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.server.WorldEditLimits;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.template.WorldEditTemplates;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Survey markers and the Schematic Table, after BuildCraft's land marks and architect table. Markers stand one block
 * outside the corners of a building; linked markers frame a box between them, which starts {@code down} layers below
 * the markers and rises {@code height} layers from them, or to the tallest block. A linked group shares one schematic
 * name. The table's screen selects, exports and publishes the framed box without commands. See docs/proving-ground.md.
 */
public final class SurveyContent {
    private SurveyContent() {}

    /** How far a marker looks along each axis for another to link with, and how far up or down. */
    public static final int REACH = 64, RISE = 16;
    /** How far a table looks for the markers it frames. */
    public static final int TABLE_REACH = 16;
    public static final int MIN_DOWN = -16, MAX_DOWN = 64, MAX_HEIGHT = 64;
    static final int MAX_GROUP = 32;

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");

    public static final DeferredHolder<Block, MarkerBlock> MARKER = BLOCKS.register("survey_marker", () -> new MarkerBlock(
        BlockBehaviour.Properties.of().mapColor(MapColor.LAPIS).instabreak().noOcclusion().noCollission().sound(SoundType.WOOD)
            .lightLevel(s -> 8).pushReaction(PushReaction.DESTROY)));
    public static final DeferredHolder<Block, TableBlock> TABLE = BLOCKS.register("schematic_table", () -> new TableBlock(
        BlockBehaviour.Properties.ofFullCopy(Blocks.CARTOGRAPHY_TABLE)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MarkerEntity>> MARKER_ENTITY = ENTITIES.register("survey_marker",
        () -> BlockEntityType.Builder.of(MarkerEntity::new, MARKER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TableEntity>> TABLE_ENTITY = ENTITIES.register("schematic_table",
        () -> BlockEntityType.Builder.of(TableEntity::new, TABLE.get()).build(null));
    public static final DeferredHolder<Item, BlockItem> MARKER_ITEM = ITEMS.register("survey_marker", () -> described(MARKER.get(), "survey_marker"));
    public static final DeferredHolder<Item, BlockItem> TABLE_ITEM = ITEMS.register("schematic_table", () -> described(TABLE.get(), "schematic_table"));

    private static BlockItem described(Block block, String key) {
        return new BlockItem(block, new Item.Properties()) {
            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                super.appendHoverText(stack, context, lines, flag);
                lines.add(Component.translatable("guide.coppermine." + key).withStyle(ChatFormatting.AQUA));
            }
        };
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                e.accept(MARKER_ITEM.get());
                e.accept(TABLE_ITEM.get());
            }
        });
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("2")
            // The client handler lives in the client package; this lambda only runs on a physical client.
            .playToClient(StatePayload.TYPE, StatePayload.CODEC, (payload, context) -> context.enqueueWork(
                () -> dev.zythis.coppermine.client.SurveyClient.open(payload)))
            .playToServer(ActionPayload.TYPE, ActionPayload.CODEC, ActionPayload::handle));
    }

    // ---------------------------------------------------------------- the marker

    public static final class MarkerBlock extends BaseEntityBlock {
        private static final MapCodec<MarkerBlock> CODEC = simpleCodec(MarkerBlock::new);
        private static final VoxelShape SHAPE = Block.box(6, 0, 6, 10, 13, 10);
        public MarkerBlock(Properties properties) { super(properties); }
        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MarkerEntity(pos, state); }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp) show(sp, pos, "");
            return InteractionResult.CONSUME;
        }
        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MarkerEntity marker) unlink(level, marker);
            super.onRemove(state, level, pos, next, moved);
        }
    }

    /** A marker's links and the settings its whole group shares. */
    public static final class MarkerEntity extends BlockEntity {
        final List<BlockPos> links = new ArrayList<>();
        String name = "";
        int down = 1, height = 16;
        boolean auto = true;

        public MarkerEntity(BlockPos pos, BlockState state) { super(MARKER_ENTITY.get(), pos, state); }
        public List<BlockPos> links() { return List.copyOf(links); }
        public String name() { return name; }
        public int down() { return down; }
        public int height() { return height; }
        public boolean auto() { return auto; }

        void changed() {
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            var list = new net.minecraft.nbt.ListTag();
            links.forEach(p -> list.add(LongTag.valueOf(p.asLong())));
            tag.put("Links", list);
            tag.putString("Name", name);
            tag.putInt("Down", down);
            tag.putInt("Height", height);
            tag.putBoolean("Auto", auto);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            links.clear();
            for (var link : tag.getList("Links", Tag.TAG_LONG)) links.add(BlockPos.of(((LongTag) link).getAsLong()));
            name = tag.getString("Name");
            down = tag.contains("Down") ? tag.getInt("Down") : 1;
            height = tag.contains("Height") ? tag.getInt("Height") : 16;
            auto = !tag.contains("Auto") || tag.getBoolean("Auto");
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
        @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }

    // ---------------------------------------------------------------- the table

    public static final class TableBlock extends BaseEntityBlock {
        private static final MapCodec<TableBlock> CODEC = simpleCodec(TableBlock::new);
        public TableBlock(Properties properties) { super(properties); }
        @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new TableEntity(pos, state); }
        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof TableEntity table) table.linkNearest();
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp) show(sp, pos, "");
            return InteractionResult.CONSUME;
        }
    }

    /** The marker group a table frames, by one of its markers. */
    public static final class TableEntity extends BlockEntity {
        @Nullable BlockPos anchor;
        String last = "";

        public TableEntity(BlockPos pos, BlockState state) { super(TABLE_ENTITY.get(), pos, state); }
        public @Nullable BlockPos anchor() { return anchor; }

        /** Frames the group of the nearest marker within reach. False when there is none. */
        public boolean linkNearest() {
            if (level == null) return false;
            var nearest = nearestMarker(level, worldPosition, TABLE_REACH);
            anchor = nearest.orElse(null);
            setChanged();
            return nearest.isPresent();
        }
        public void link(@Nullable BlockPos marker) {
            anchor = marker;
            setChanged();
        }
        @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (anchor != null) tag.putLong("Anchor", anchor.asLong());
            tag.putString("Last", last);
        }
        @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            anchor = tag.contains("Anchor") ? BlockPos.of(tag.getLong("Anchor")) : null;
            last = tag.getString("Last");
        }
    }

    // ---------------------------------------------------------------- linking and the framed box

    static Optional<BlockPos> nearestMarker(Level level, BlockPos from, int reach) {
        BlockPos best = null;
        double distance = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(from.offset(-reach, -RISE, -reach), from.offset(reach, RISE, reach))) {
            if (!level.getBlockState(pos).is(MARKER.get())) continue;
            double d = pos.distSqr(from);
            if (d < distance) {
                distance = d;
                best = pos.immutable();
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Links a marker along each horizontal axis to the nearer of the first markers in line either way, both ways. Each
     * marker takes one link per axis, as BuildCraft's did, so four corners make one ring and a framed plot never reaches
     * out to its neighbour. Returns how many links were made.
     */
    public static int linkAligned(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof MarkerEntity marker)) return 0;
        int linked = 0;
        for (var axis : List.of(Direction.Axis.X, Direction.Axis.Z)) {
            if (linkedAlong(marker, axis)) continue;
            MarkerEntity best = null;
            int bestDistance = Integer.MAX_VALUE;
            for (var direction : List.of(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE),
                    Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE))) {
                var other = firstInLine(level, pos, direction);
                if (other == null || linkedAlong(other, axis)) continue;
                int distance = other.getBlockPos().distManhattan(pos);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = other;
                }
            }
            if (best != null && link(marker, best)) linked++;
        }
        return linked;
    }

    /** The first marker straight out from a position, up to {@link #REACH} away and {@link #RISE} up or down. */
    static @Nullable MarkerEntity firstInLine(Level level, BlockPos pos, Direction direction) {
        for (int d = 1; d <= REACH; d++)
            for (int dy = 0; dy <= RISE; dy = dy <= 0 ? -dy + 1 : -dy) {
                var at = pos.relative(direction, d).above(dy);
                if (level.getBlockState(at).is(MARKER.get()) && level.getBlockEntity(at) instanceof MarkerEntity other) return other;
            }
        return null;
    }

    /** Whether a marker already has its link along an axis: to a marker that shares its other horizontal coordinate. */
    static boolean linkedAlong(MarkerEntity marker, Direction.Axis axis) {
        var pos = marker.getBlockPos();
        for (var link : marker.links)
            if (axis == Direction.Axis.X ? link.getZ() == pos.getZ() && link.getX() != pos.getX() : link.getX() == pos.getX() && link.getZ() != pos.getZ())
                return true;
        return false;
    }

    /** Links two markers both ways. False when they already were. */
    public static boolean link(MarkerEntity a, MarkerEntity b) {
        if (a == b || a.links.contains(b.getBlockPos())) return false;
        a.links.add(b.getBlockPos());
        b.links.add(a.getBlockPos());
        // A newly joined marker takes on the group's settings.
        if (a.name.isEmpty() && !b.name.isEmpty()) copy(b, a);
        else copy(a, b);
        a.changed();
        b.changed();
        return true;
    }

    private static void copy(MarkerEntity from, MarkerEntity to) {
        to.name = from.name;
        to.down = from.down;
        to.height = from.height;
        to.auto = from.auto;
    }

    /** Removes every link to and from a marker. */
    public static void unlink(Level level, MarkerEntity marker) {
        for (var other : marker.links)
            if (level.getBlockEntity(other) instanceof MarkerEntity linked && linked.links.remove(marker.getBlockPos())) linked.changed();
        marker.links.clear();
        marker.changed();
    }

    /** Every marker linked to this one, directly or through others, this one first. */
    public static List<MarkerEntity> group(Level level, BlockPos start) {
        var out = new ArrayList<MarkerEntity>();
        if (!(level.getBlockEntity(start) instanceof MarkerEntity first)) return out;
        var seen = new LinkedHashSet<BlockPos>();
        var queue = new ArrayDeque<MarkerEntity>();
        seen.add(start);
        queue.add(first);
        while (!queue.isEmpty() && out.size() < MAX_GROUP) {
            var marker = queue.poll();
            out.add(marker);
            for (var link : marker.links)
                if (seen.add(link) && level.getBlockEntity(link) instanceof MarkerEntity next && next.links.contains(marker.getBlockPos()))
                    queue.add(next);
        }
        return out;
    }

    /** A group's shared settings and the box its markers frame, which is null until they span both axes. */
    public record Survey(List<BlockPos> markers, String name, int down, int height, boolean auto, @Nullable BoundingBox box) {}

    public static Survey survey(Level level, @Nullable BlockPos anchor) {
        var group = anchor == null ? List.<MarkerEntity>of() : group(level, anchor);
        if (group.isEmpty()) return new Survey(List.of(), "", 1, 16, true, null);
        var lead = group.get(0);
        var positions = group.stream().map(BlockEntity::getBlockPos).toList();
        int minX = positions.stream().mapToInt(BlockPos::getX).min().orElseThrow(), maxX = positions.stream().mapToInt(BlockPos::getX).max().orElseThrow();
        int minZ = positions.stream().mapToInt(BlockPos::getZ).min().orElseThrow(), maxZ = positions.stream().mapToInt(BlockPos::getZ).max().orElseThrow();
        int base = positions.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        BoundingBox box = null;
        if (maxX - minX >= 2 && maxZ - minZ >= 2) {
            int bottom = base - lead.down;
            int top = lead.auto ? tallest(level, minX + 1, maxX - 1, minZ + 1, maxZ - 1, base) : base + lead.height - 1;
            if (top >= bottom) box = new BoundingBox(minX + 1, bottom, minZ + 1, maxX - 1, top, maxZ - 1);
        }
        return new Survey(positions, lead.name, lead.down, lead.height, lead.auto, box);
    }

    /** The highest layer from the markers' level up that holds a block, or the layer below them when all is air. */
    static int tallest(Level level, int minX, int maxX, int minZ, int maxZ, int base) {
        var at = new BlockPos.MutableBlockPos();
        for (int y = Math.min(base + MAX_HEIGHT - 1, level.getMaxBuildHeight() - 1); y >= base; y--)
            for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
                var state = level.getBlockState(at.set(x, y, z));
                if (!state.isAir() && !state.is(Blocks.STRUCTURE_VOID) && !state.is(MARKER.get())) return y;
            }
        return base - 1;
    }

    /** Gives every marker in a group the same name and extent, clamped. Returns how many markers the group has. */
    public static int apply(Level level, BlockPos anchor, String name, int down, int height, boolean auto) {
        var group = group(level, anchor);
        for (var marker : group) {
            marker.name = name;
            marker.down = Math.max(MIN_DOWN, Math.min(MAX_DOWN, down));
            marker.height = Math.max(0, Math.min(MAX_HEIGHT, height));
            marker.auto = auto;
            marker.changed();
        }
        return group.size();
    }

    /** Places four linked markers one block outside a box's corners, at {@code y}, set to frame exactly that box. */
    public static void frame(ServerLevel level, BoundingBox box, int y, String name) {
        var corners = List.of(new BlockPos(box.minX() - 1, y, box.minZ() - 1), new BlockPos(box.maxX() + 1, y, box.minZ() - 1),
            new BlockPos(box.maxX() + 1, y, box.maxZ() + 1), new BlockPos(box.minX() - 1, y, box.maxZ() + 1));
        var markers = new ArrayList<MarkerEntity>();
        for (var corner : corners) {
            level.setBlock(corner, MARKER.get().defaultBlockState(), Block.UPDATE_ALL);
            if (level.getBlockEntity(corner) instanceof MarkerEntity marker) {
                marker.links.clear();
                markers.add(marker);
            }
        }
        for (int i = 0; i < markers.size(); i++) link(markers.get(i), markers.get((i + 1) % markers.size()));
        if (!markers.isEmpty()) apply(level, corners.get(0), name, y - box.minY(), box.maxY() - y + 1, false);
    }

    /** A table framing a box's markers, named after the template. */
    public static void table(ServerLevel level, BlockPos pos, BlockPos marker) {
        level.setBlock(pos, TABLE.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof TableEntity table) table.link(marker);
    }

    // ---------------------------------------------------------------- the screen's packets

    /** What a marker or table screen shows. */
    public record StatePayload(BlockPos pos, boolean table, String name, int down, int height, boolean auto, int markers,
                               Optional<BoundingBox> box, boolean live, boolean plot, boolean dungeon, boolean exports, String message) implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE = new Type<>(Copperline.id("survey_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeBoolean(p.table);
            b.writeUtf(p.name, 256);
            b.writeVarInt(p.down);
            b.writeVarInt(p.height);
            b.writeBoolean(p.auto);
            b.writeVarInt(p.markers);
            b.writeBoolean(p.box.isPresent());
            p.box.ifPresent(box -> {
                b.writeBlockPos(new BlockPos(box.minX(), box.minY(), box.minZ()));
                b.writeBlockPos(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
            });
            b.writeBoolean(p.live);
            b.writeBoolean(p.plot);
            b.writeBoolean(p.dungeon);
            b.writeBoolean(p.exports);
            b.writeUtf(p.message, 1024);
        }, b -> new StatePayload(b.readBlockPos(), b.readBoolean(), b.readUtf(256), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readVarInt(),
            b.readBoolean() ? Optional.of(BoundingBox.fromCorners(b.readBlockPos(), b.readBlockPos())) : Optional.empty(),
            b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readUtf(1024)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** A button pressed on a marker or table screen, with the fields as typed. */
    public record ActionPayload(BlockPos pos, String action, String name, int down, int height, boolean auto) implements CustomPacketPayload {
        public static final Type<ActionPayload> TYPE = new Type<>(Copperline.id("survey_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeUtf(p.action, 32);
            b.writeUtf(p.name, 256);
            b.writeVarInt(p.down);
            b.writeVarInt(p.height);
            b.writeBoolean(p.auto);
        }, b -> new ActionPayload(b.readBlockPos(), b.readUtf(32), b.readUtf(256), b.readVarInt(), b.readVarInt(), b.readBoolean()));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        static void handle(ActionPayload p, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) act(player, p.pos, p.action, p.name, p.down, p.height, p.auto);
            });
        }
    }

    /** The anchor marker of a marker or table. */
    static @Nullable BlockPos anchor(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MarkerEntity) return pos;
        if (level.getBlockEntity(pos) instanceof TableEntity table && table.anchor != null && level.getBlockEntity(table.anchor) instanceof MarkerEntity)
            return table.anchor;
        return null;
    }

    /** A typed name as a template id: Copperline's namespace unless another is given. */
    public static Optional<ResourceLocation> templateId(String name) {
        var text = name.trim().toLowerCase(java.util.Locale.ROOT);
        if (text.isEmpty()) return Optional.empty();
        var id = text.contains(":") ? ResourceLocation.tryParse(text) : ResourceLocation.tryBuild("coppermine", text);
        if (id == null || WorldEditTemplates.safePath(id.getPath()).isEmpty()) return Optional.empty();
        return Optional.of(id);
    }

    /** Sends the screen for a marker or table, with an optional result line. */
    public static void show(ServerPlayer player, BlockPos pos, String message) {
        var level = player.serverLevel();
        boolean table = level.getBlockEntity(pos) instanceof TableEntity;
        var survey = survey(level, anchor(level, pos));
        var id = templateId(survey.name());
        boolean live = id.isPresent() && ProvingGroundTemplates.liveFiles(player.server).containsKey(id.get());
        boolean dungeon = roomTable(level, pos).isPresent();
        boolean plot = id.isPresent() && ProvingGround.inside(player) && ProvingGroundSite.State.of(level).plot(id.get()).isPresent();
        var payload = new StatePayload(pos, table, survey.name(), survey.down(), survey.height(), survey.auto(), survey.markers().size(),
            Optional.ofNullable(survey.box()), live, plot || dungeon, dungeon, ProvingGround.allowed(player), message);
        if (player.connection != null && player.connection.getConnection().channel() != null && player.connection.hasChannel(payload))
            PacketDistributor.sendToPlayer(player, payload);
    }

    /** Carries out a screen button: the typed fields are saved first, then the action runs. Returns the result line. */
    public static String act(ServerPlayer player, BlockPos pos, String action, String name, int down, int height, boolean auto) {
        var level = player.serverLevel();
        if (!player.canInteractWithBlock(pos, 4) || !(level.getBlockEntity(pos) instanceof MarkerEntity || level.getBlockEntity(pos) instanceof TableEntity))
            return "";
        if (action.equals("library") || action.equals("archive") || action.equals("print") || action.equals("void_lost"))
            return SchematicShelf.act(player, pos, action, name);
        String message = run(player, pos, action, name, down, height, auto);
        if (level.getBlockEntity(pos) instanceof TableEntity table && !message.isEmpty()) {
            table.last = message;
            table.setChanged();
        }
        if (!action.equals("tryout") && player.serverLevel() == level && player.canInteractWithBlock(pos, 4)) show(player, pos, message);
        else if (!message.isEmpty()) player.sendSystemMessage(Component.literal(message));
        return message;
    }

    private static Optional<ProvingGroundSite.Plot> roomTable(ServerLevel level, BlockPos pos) {
        if (level.dimension() != ProvingGround.DIMENSION || !(level.getBlockEntity(pos) instanceof TableEntity)) return Optional.empty();
        int floor = ProvingGroundSite.floor(level);
        return ProvingGroundSite.State.of(level).plotAt(pos, floor).filter(p -> p.dungeon() && p.table(floor).equals(pos));
    }

    private static String run(ServerPlayer player, BlockPos pos, String action, String name, int down, int height, boolean auto) {
        var level = player.serverLevel();
        switch (action) {
            case "link" -> {
                if (level.getBlockEntity(pos) instanceof TableEntity table)
                    return table.linkNearest() ? "Framing the markers nearest the table." : "No survey marker within " + TABLE_REACH + " blocks.";
                int linked = linkAligned(level, pos);
                return linked == 0 ? "No new marker in line within " + REACH + " blocks." : "Linked " + linked + (linked == 1 ? " marker." : " markers.");
            }
            case "unlink" -> {
                if (level.getBlockEntity(pos) instanceof MarkerEntity marker) unlink(level, marker);
                return "Unlinked.";
            }
            default -> {}
        }
        var anchor = anchor(level, pos);
        if (action.equals("rebuild")) {
            var exhibit = roomTable(level, pos);
            if (exhibit.isPresent()) {
                if (!ProvingGround.allowed(player)) return "On this server only operators rebuild templates.";
                if (ProvingGroundSite.rebuildPlot(level, exhibit.get().template()).isEmpty())
                    return "Room unavailable or resized. Your plot was preserved. Check the enabled draft pack.";
                return "Rebuilding the room and restoring its survey frame.";
            }
        }
        if (anchor == null) return "Link this table to survey markers first.";
        if (!name.isBlank() && templateId(name).isEmpty()) return "Names are template ids: lowercase letters, digits, _ - . and / for folders.";
        apply(level, anchor, name.trim().toLowerCase(java.util.Locale.ROOT), down, height, auto);
        var survey = survey(level, anchor);
        if (action.equals("save")) return "Saved.";
        if (survey.box() == null) return "The markers do not frame a box yet: link markers along both axes, at least two blocks apart.";
        var box = survey.box();
        if (action.equals("select")) {
            var selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
            selection.setMode(SelectionMode.CUBOID);
            selection.getCuboid().setPos1(new BlockPos(box.minX(), box.minY(), box.minZ()));
            selection.getCuboid().setPos2(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
            WorldEditNetwork.sendSelection(player, selection);
            return "Selected the framed box.";
        }
        if (!ProvingGround.allowed(player)) return "On this server only operators export and publish templates.";
        var id = templateId(survey.name());
        if (id.isEmpty()) return "Name the schematic first, for example village/homes/my_cottage.";
        var plot = ProvingGround.inside(player) ? ProvingGroundSite.State.of(level).plot(id.get()).orElse(null) : null;
        switch (action) {
            case "tryout" -> {
                var source = roomTable(level, pos).orElse(null);
                if (source == null) return "Use the Schematic Table at a dungeon exhibit to try the room.";
                var size = new Vec3i(box.getXSpan(), box.getYSpan(), box.getZSpan());
                if (!WorldEditLimits.allow(player.createCommandSourceStack(), (long) size.getX()*size.getY()*size.getZ(), "The framed room"))
                    return "The framed room is too large for a tryout.";
                var min = new BlockPos(box.minX(), box.minY(), box.minZ());
                var shipped = ProvingGroundTemplates.shipped(player.server, source.template()).orElse(null);
                var draft = ProvingGroundTemplates.capture(level, min, size, shipped, min.subtract(source.origin()),
                    ProvingGroundSite.floor(level), player.getGameProfile().getName());
                try {
                    DungeonRoomEdits.validate(draft, true);
                    return DungeonRehearsal.start(player, source, draft);
                } catch (java.io.IOException invalid) {
                    return invalid.getMessage();
                }
            }
            case "export", "live" -> {
                var size = new Vec3i(box.getXSpan(), box.getYSpan(), box.getZSpan());
                if (!WorldEditLimits.allow(player.createCommandSourceStack(), (long) size.getX() * size.getY() * size.getZ(), "The framed box")) return "The box is too large to export.";
                try {
                    var result = ProvingGroundTemplates.export(player, id.get(), new BlockPos(box.minX(), box.minY(), box.minZ()), size, plot, action.equals("live"));
                    return (action.equals("live") ? "Published " : "Exported ") + id.get() + ": " + result.changes() + " blocks differ from the shipped template.";
                } catch (java.io.IOException failed) {
                    return "Export failed: " + failed.getMessage();
                }
            }
            case "revert" -> {
                try {
                    if (!ProvingGroundTemplates.revert(player.server, id.get())) return id.get() + " has no live template in this save.";
                } catch (java.io.IOException failed) {
                    return "Revert failed: " + failed.getMessage();
                }
                boolean rebuilt = plot != null && ProvingGroundSite.rebuildPlot(level, id.get()).isPresent();
                return "Reverted " + id.get() + " to the shipped template." + (rebuilt ? " Its plot is being rebuilt." : "");
            }
            case "rebuild" -> {
                if (plot == null) return "Only showcase plots in the Proving Ground can be rebuilt.";
                ProvingGroundSite.rebuildPlot(level, plot.template());
                return "Rebuilding the plot from the current template.";
            }
            default -> {
                return "";
            }
        }
    }

}
