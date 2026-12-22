package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;

/**
 * The Builder's Wand (#222) places a chosen block straight from the equipped Work Belt's storage, so building does not
 * mean drawing stacks out to the hotbar first. Each wand remembers its own block and mode.
 *
 * <ul>
 * <li><b>Choose</b> a block by Shift-using it in the world, by Shift-using the wand in the air with the block in the other
 *     hand, or by right-clicking the block in an inventory or the belt with the wand on the cursor. The exact item is kept,
 *     components and all. Shift-use in the air with an empty other hand changes the mode.</li>
 * <li><b>Single</b> places one block against the clicked face. <b>Line</b> places a horizontal row: straight out from a
 *     side face, or the way the builder faces from a top or bottom face. <b>Column</b> places a vertical one: up from a
 *     top face, down from a bottom face, and from a side face up unless the builder looks steeply down. Both start against
 *     the clicked face. <b>Surface</b> extends the clicked face across up to {@link Mode#SURFACE} neighbours of the same
 *     block.</li>
 * <li>Blocks come from the equipped belt first, never below its fitted station's supply reserves, then from the
 *     inventory. Creative players pay nothing. Each block goes through its item's own placement, so stairs, logs and
 *     slabs face as they would by hand, and is paid only once it is in place: nothing is lost when a spot is blocked.</li>
 * <li>Each spot must be one the player may build at (spawn protection, FTB claims, the hub). Unloaded spots are never
 *     loaded. A click that places anything wears the wand by one point.</li>
 * </ul>
 */
public final class BuildersWand extends Item {
    public static final int DURABILITY = 384;

    public enum Mode implements StringRepresentable {
        SINGLE(1), LINE(5), COLUMN(5), SURFACE(9);
        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        public static final StreamCodec<io.netty.buffer.ByteBuf, Mode> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
        /** The most blocks one click places. */
        public final int limit;
        Mode(int limit) { this.limit = limit; }
        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** The chosen block's item, one of it, compared with its components so a wand never pays with a different item. */
    public record Selection(ItemStack item) {
        public static final Codec<Selection> CODEC = ItemStack.SINGLE_ITEM_CODEC.xmap(Selection::new, Selection::item);
        public static final StreamCodec<net.minecraft.network.RegistryFriendlyByteBuf, Selection> STREAM_CODEC =
            ItemStack.STREAM_CODEC.map(Selection::new, Selection::item);
        public Selection { item = item.copyWithCount(1); }
        @Override public boolean equals(Object other) {
            return other instanceof Selection s && ItemStack.isSameItemSameComponents(item, s.item);
        }
        @Override public int hashCode() { return ItemStack.hashItemAndComponents(item); }
    }

    public BuildersWand(Properties properties) { super(properties.stacksTo(1).durability(DURABILITY)); }

    public static boolean is(ItemStack stack) { return stack.getItem() instanceof BuildersWand; }
    /** The chosen block's item, or empty. */
    public static ItemStack selected(ItemStack wand) {
        var s = wand.get(BuildersWandContent.SELECTION.get());
        return s == null ? ItemStack.EMPTY : s.item().copy();
    }
    public static Mode mode(ItemStack wand) { return wand.getOrDefault(BuildersWandContent.MODE.get(), Mode.SINGLE); }
    /** Whether an item can be chosen: a block item that places a block. */
    public static boolean placeable(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem block && !block.getBlock().defaultBlockState().isAir()
            && !is(stack);
    }
    static boolean select(ItemStack wand, ItemStack item) {
        if (!placeable(item)) return false;
        wand.set(BuildersWandContent.SELECTION.get(), new Selection(item));
        return true;
    }
    /** Chooses an item for a player's wand and says so. False, changing nothing, when the item cannot be built with. */
    public static boolean choose(Player player, ItemStack wand, ItemStack item) {
        if (!is(wand) || !select(wand, item)) return false;
        if (!player.level().isClientSide)
            player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.chose", item.getHoverName()), true);
        return true;
    }

    // With the wand on the cursor, right-click a block item in any inventory to choose it. Nothing moves.
    @Override public boolean overrideStackedOnOther(ItemStack wand, Slot slot, ClickAction action, Player player) {
        return action == ClickAction.SECONDARY && slot.hasItem() && choose(player, wand, slot.getItem());
    }
    // Or right-click the wand with a block item on the cursor; the cursor keeps it.
    @Override public boolean overrideOtherStackedOnMe(ItemStack wand, ItemStack other, Slot slot, ClickAction action, Player player,
            SlotAccess access) {
        return action == ClickAction.SECONDARY && choose(player, wand, other);
    }

    // Use on a block: Shift chooses it, otherwise the wand builds against the clicked face.
    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var wand = context.getItemInHand();
        var level = context.getLevel();
        if (player == null) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            var pos = context.getClickedPos();
            var state = level.getBlockState(pos);
            var pick = state.getCloneItemStack(new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, false),
                level, pos, player);
            if (!placeable(pick)) {
                if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.cannot_choose",
                    state.getBlock().getName()), true);
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide) choose(player, wand, pick);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (selected(wand).isEmpty()) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.none"), true);
            return InteractionResult.FAIL;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        var hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside());
        int placed = build(sp, context.getHand(), wand, hit);
        return placed > 0 ? InteractionResult.SUCCESS : InteractionResult.FAIL;
    }

    // Shift-use in the air: choose the other hand's block, or with an empty other hand change the mode.
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var wand = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) return InteractionResultHolder.pass(wand);
        var other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!level.isClientSide) {
            if (!choose(player, wand, other)) {
                var next = mode(wand).next();
                wand.set(BuildersWandContent.MODE.get(), next);
                player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.mode_changed",
                    Component.translatable("item.coppermine.builders_wand.mode." + next.getSerializedName()),
                    Component.translatable("item.coppermine.builders_wand.mode_help." + next.getSerializedName())), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(wand, level.isClientSide);
    }

    /** How far below the horizon a builder must look for a Column on a side face to run down (#222). */
    public static final float LOOK_DOWN = 45f;

    /**
     * The spots one click would fill, nearest first: where the chosen block would go, before checking stock or rights.
     * Client previews and the server use the same plan, with the builder's facing and pitch.
     */
    public static List<BlockPos> plan(Level level, ItemStack wand, BlockPos clicked, Direction face, Entity builder) {
        return plan(level, wand, clicked, face, builder == null ? Direction.NORTH : builder.getDirection(),
            builder != null && builder.getXRot() > LOOK_DOWN);
    }
    /** The plan for a builder facing {@code facing} (horizontal) and looking steeply down or not. */
    public static List<BlockPos> plan(Level level, ItemStack wand, BlockPos clicked, Direction face, Direction facing, boolean lookingDown) {
        var out = new ArrayList<BlockPos>();
        if (selected(wand).isEmpty()) return out;
        var mode = mode(wand);
        switch (mode) {
            case SINGLE -> { if (free(level, clicked.relative(face))) out.add(clicked.relative(face)); }
            case LINE, COLUMN -> {
                var way = mode == Mode.LINE ? lineWay(face, facing) : columnWay(face, lookingDown);
                var start = clicked.relative(face);
                for (int i = 0; i < mode.limit; i++) {
                    var at = start.relative(way, i);
                    if (!free(level, at)) break;
                    out.add(at);
                }
            }
            case SURFACE -> {
                // Spread across the clicked block's face plane over neighbours of the same block, nearest first.
                var block = level.getBlockState(clicked).getBlock();
                var seen = new HashSet<BlockPos>();
                var queue = new ArrayDeque<BlockPos>();
                queue.add(clicked);
                seen.add(clicked);
                while (!queue.isEmpty() && out.size() < mode.limit) {
                    var base = queue.poll();
                    var at = base.relative(face);
                    if (!free(level, at)) continue;
                    out.add(at);
                    for (var d : Direction.values()) {
                        if (d.getAxis() == face.getAxis()) continue;
                        var next = base.relative(d);
                        if (seen.add(next) && level.isLoaded(next) && level.getBlockState(next).getBlock() == block) queue.add(next);
                    }
                }
            }
        }
        return out;
    }
    /** A Line runs straight out from a side face, or the way the builder faces from a top or bottom face. */
    public static Direction lineWay(Direction face, Direction facing) {
        return face.getAxis().isHorizontal() ? face : facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
    }
    /** A Column runs up from a top face and down from a bottom face. From a side face it runs up unless the builder looks steeply down. */
    public static Direction columnWay(Direction face, boolean lookingDown) {
        return face == Direction.UP ? Direction.UP : face == Direction.DOWN ? Direction.DOWN : lookingDown ? Direction.DOWN : Direction.UP;
    }
    private static boolean free(Level level, BlockPos at) {
        return level.isLoaded(at) && level.isInWorldBounds(at) && level.getBlockState(at).canBeReplaced();
    }

    /** Places the planned blocks for a player and pays for each one placed. Returns how many were placed. */
    static int build(ServerPlayer player, InteractionHand hand, ItemStack wand, BlockHitResult hit) {
        var item = selected(wand);
        if (!(item.getItem() instanceof BlockItem blockItem)) return 0;
        var level = player.serverLevel();
        var face = hit.getDirection();
        int placed = 0;
        boolean short_ = false;
        BlockPos first = null;
        // Each block fires its own place event below and is paid only once it stands. NeoForge's item-use hook would also
        // capture these placements and fire one more event for the first of them afterwards, crediting it twice (#222).
        boolean capturing = level.captureBlockSnapshots;
        level.captureBlockSnapshots = false;
        try {
            for (var at : plan(level, wand, hit.getBlockPos(), face, player)) {
                if (!IntegrationContent.mayModify(player, at, hand)) continue;
                var supply = Supply.find(player, item);
                if (supply == null) { short_ = true; break; }
                var against = at.relative(face.getOpposite());
                var click = hit.getLocation().add(Vec3.atLowerCornerOf(against.subtract(hit.getBlockPos())));
                var context = new BlockPlaceContext(level, player, hand, item.copyWithCount(1), new BlockHitResult(click, face, against, false));
                // A Line across open ground or a Column past the top of a wall has nothing behind the spot along the clicked
                // face. Place it as if it had, with the same face and click point, so it faces the same way as the rest (#222).
                if (!context.getClickedPos().equals(at))
                    context = new BlockPlaceContext(level, player, hand, item.copyWithCount(1), new BlockHitResult(click, face, at, false));
                if (!context.getClickedPos().equals(at)) continue;
                var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, at);
                if (!blockItem.place(context).consumesAction()) continue;
                if (net.neoforged.neoforge.event.EventHooks.onBlockPlace(player, snapshot, face)) {
                    snapshot.restore(snapshot.getFlags() | net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                    continue;
                }
                supply.take(player);
                if (first == null) first = at;
                placed++;
            }
        } finally {
            level.captureBlockSnapshots = capturing;
        }
        if (placed > 0 && !player.getAbilities().instabuild)
            wand.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        if (short_ || placed == 0 && Supply.find(player, item) == null)
            player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.out", item.getHoverName())
                .withStyle(ChatFormatting.GOLD), true);
        else if (first != null) {
            // The item's own placement plays its sound to everyone but the player, whose client placed nothing itself.
            var sound = level.getBlockState(first).getSoundType(level, first, player);
            player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound.getPlaceSound()), SoundSource.BLOCKS, first.getX() + .5, first.getY() + .5,
                first.getZ() + .5, (sound.getVolume() + 1f) / 2f, sound.getPitch() * .8f, level.random.nextLong()));
        }
        return placed;
    }

    /** Where one block is paid from. Found and taken in the same server step, so nothing else moves in between. */
    record Supply(ItemStack belt, int slot, ItemStack stack) {
        /** The first source holding the item: the belt above its reserve, then the off hand and inventory. Null when none. */
        static Supply find(ServerPlayer player, ItemStack want) {
            if (player.getAbilities().instabuild) return new Supply(ItemStack.EMPTY, -1, ItemStack.EMPTY);
            var belt = BeltContent.equipped(player);
            if (!belt.isEmpty()) {
                var data = BeltContent.read(belt);
                var stock = BeltContent.storage(data, player.registryAccess());
                if (stock.exactCount(want) > reserve(data, want, player.registryAccess()))
                    for (int slot = 0; slot < stock.size(); slot++)
                        if (ItemStack.isSameItemSameComponents(stock.preview(slot), want)) return new Supply(belt, slot, ItemStack.EMPTY);
            }
            var inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (stack != belt && !is(stack) && ItemStack.isSameItemSameComponents(stack, want)) return new Supply(ItemStack.EMPTY, -1, stack);
            }
            return null;
        }
        void take(ServerPlayer player) {
            if (player.getAbilities().instabuild) return;
            if (!stack.isEmpty()) { stack.shrink(1); return; }
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, player.registryAccess());
            if (!stock.withdraw(slot, 1, false).isEmpty()) BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        }
    }

    /** Items of one kind a belt's fitted station holds back as supply reserves. */
    static long reserve(CompoundTag data, ItemStack want, HolderLookup.Provider registries) {
        var table = data.contains("BeltRefinery", 10) ? data.getCompound("BeltRefinery").getCompound("SharedTable") : data.getCompound("BeltTable");
        if (!table.contains("SupplyReserves")) return 0;
        var reserves = new DrawerReserves();
        reserves.read(table, registries);
        return (long) reserves.stacks(want) * want.getMaxStackSize();
    }

    /** How many of the chosen block a player could place now: the belt above its reserve, then the inventory. */
    public static long available(Player player, ItemStack want) {
        if (want.isEmpty()) return 0;
        long n = 0;
        var belt = BeltContent.equipped(player);
        if (!belt.isEmpty()) {
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, player.registryAccess());
            n += Math.max(0, stock.exactCount(want) - reserve(data, want, player.registryAccess()));
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack != belt && ItemStack.isSameItemSameComponents(stack, want)) n += stack.getCount();
        }
        return n;
    }

    @Override public void appendHoverText(ItemStack wand, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var item = selected(wand);
        lines.add(Component.translatable("item.coppermine.builders_wand.mode",
            Component.translatable("item.coppermine.builders_wand.mode." + mode(wand).getSerializedName())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.coppermine.builders_wand.mode_help." + mode(wand).getSerializedName()).withStyle(ChatFormatting.DARK_GRAY));
        if (item.isEmpty()) lines.add(Component.translatable("item.coppermine.builders_wand.none").withStyle(ChatFormatting.DARK_GRAY));
        else {
            lines.add(Component.translatable("item.coppermine.builders_wand.block", item.getHoverName()).withStyle(ChatFormatting.GOLD));
            var player = net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? ClientAccess.player() : null;
            if (player != null) lines.add(Component.translatable("item.coppermine.builders_wand.available",
                String.format(Locale.ROOT, "%,d", available(player, item))).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("item.coppermine.builders_wand.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** The client's player, kept apart so the server never loads client classes. */
    static final class ClientAccess {
        static Player player() { return net.minecraft.client.Minecraft.getInstance().player; }
    }
}
