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
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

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
 *     the clicked face. <b>Surface</b> extends the clicked face across neighbours of the same block.</li>
 * <li>Each wand has a {@link Grade} grown from the blocks it has placed: longer Lines and Columns and wider Surfaces. The
 *     grade belongs to that wand, not to the player's Building practice, and survives copper repairs in Equipment or on an anvil.</li>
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
        SINGLE, LINE, COLUMN, SURFACE;
        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        public static final StreamCodec<io.netty.buffer.ByteBuf, Mode> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
        public Mode previous() { return values()[(ordinal() + values().length - 1) % values().length]; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * What a wand has grown to from the blocks it has placed for a survival builder (#222). Each wand keeps its own, so a
     * well-worn wand reaches further than a new one. Creative building does not count.
     */
    public enum Grade {
        I(0, 5, 9), II(500, 9, 25), III(2000, 16, 49);
        /** Blocks the wand must have placed to reach this grade. */
        public final int work;
        /** The most blocks a Line or Column places. */
        public final int line;
        /** The most blocks a Surface places. */
        public final int surface;
        Grade(int work, int line, int surface) { this.work = work; this.line = line; this.surface = surface; }
        public static Grade of(int work) {
            var grade = I;
            for (var g : values()) if (work >= g.work) grade = g;
            return grade;
        }
        /** The grade after this one, or null at the highest. */
        public Grade next() { return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null; }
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
    /** Keep the last usable point on existing wands. Only a full damage bar prevents building. */
    public static boolean exhausted(ItemStack wand) {
        return wand.isDamageableItem() && wand.getDamageValue() >= wand.getMaxDamage();
    }
    /** The chosen block's item, or empty. */
    public static ItemStack selected(ItemStack wand) {
        var s = wand.get(BuildersWandContent.SELECTION.get());
        return s == null ? ItemStack.EMPTY : s.item().copy();
    }
    public static Mode mode(ItemStack wand) { return wand.getOrDefault(BuildersWandContent.MODE.get(), Mode.SINGLE); }
    /** Blocks this wand has placed for a survival builder. */
    public static int work(ItemStack wand) { return wand.getOrDefault(BuildersWandContent.WORK.get(), 0); }
    public static Grade grade(ItemStack wand) { return Grade.of(work(wand)); }
    /** The most blocks one use of this wand places in a mode. */
    public static int limit(ItemStack wand, Mode mode) {
        var grade = grade(wand);
        return switch (mode) {
            case SINGLE -> 1;
            case LINE, COLUMN -> grade.line;
            case SURFACE -> grade.surface;
        };
    }
    /** A mode's name with this wand's reach, such as "Line of 9". */
    public static Component modeName(ItemStack wand, Mode mode) {
        return Component.translatable("item.coppermine.builders_wand.mode." + mode.getSerializedName(), limit(wand, mode));
    }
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
        if (exhausted(wand)) {
            if (!level.isClientSide) player.displayClientMessage(wornMessage(), true);
            return InteractionResult.FAIL;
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
        if (!level.isClientSide && !choose(player, wand, other)) setMode(player, wand, mode(wand).next());
        return InteractionResultHolder.sidedSuccess(wand, level.isClientSide);
    }

    /**
     * Crouch and scroll over a held wand: the next mode for a scroll down, the previous for a scroll up (#222). The main
     * hand's wand goes first, as for a click.
     */
    public static void cycleMode(Player player, int direction) {
        var wand = player.getMainHandItem();
        if (!is(wand)) wand = player.getOffhandItem();
        if (!is(wand) || direction == 0 || player.isSpectator()) return;
        setMode(player, wand, direction > 0 ? mode(wand).next() : mode(wand).previous());
    }
    private static void setMode(Player player, ItemStack wand, Mode mode) {
        wand.set(BuildersWandContent.MODE.get(), mode);
        player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.mode_changed",
            modeName(wand, mode), Component.translatable("item.coppermine.builders_wand.mode_help." + mode.getSerializedName())), true);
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
        if (exhausted(wand) || selected(wand).isEmpty()) return out;
        var mode = mode(wand);
        switch (mode) {
            case SINGLE -> { if (free(level, clicked.relative(face))) out.add(clicked.relative(face)); }
            case LINE, COLUMN -> {
                var way = mode == Mode.LINE ? lineWay(face, facing) : columnWay(face, lookingDown);
                var start = clicked.relative(face);
                for (int i = 0, limit = limit(wand, mode); i < limit; i++) {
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
                int limit = limit(wand, mode);
                while (!queue.isEmpty() && out.size() < limit) {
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
    // BlockItem.place notifies neighbours. Even a loaded target on a chunk edge can synchronously
    // load the next chunk, so keep the immediate update area loaded for both the plan and the reply.
    private static boolean placementLoaded(Level level, BlockPos at) {
        int x = at.getX(), z = at.getZ();
        return level.isInWorldBounds(at) && level.hasChunksAt(x - 1, z - 1, x + 1, z + 1);
    }
    private static boolean free(Level level, BlockPos at) {
        return placementLoaded(level, at) && level.getBlockState(at).canBeReplaced();
    }

    /** The most spots one preview asks about; more than any plan holds, and no more than a long has bits. */
    static final int ASK_LIMIT = Long.SIZE;
    static final int ASK_RANGE = 64;

    /** Which spots the builder may not build at, as bits in list order. It says nothing to the builder and loads no chunk. */
    static long refused(ServerPlayer player, InteractionHand hand, List<BlockPos> spots) {
        long refused = 0;
        for (int i = 0; i < spots.size() && i < ASK_LIMIT; i++) {
            var at = spots.get(i);
            if (!at.closerThan(player.blockPosition(), ASK_RANGE) || !placementLoaded(player.level(), at)
                || !IntegrationContent.mightModify(player, at, hand)) refused |= 1L << i;
        }
        return refused;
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
        if (placed > 0 && !player.getAbilities().instabuild) {
            grow(player, wand, placed);
            // Keep vanilla Unbreaking and durability criteria, but never shrink the stack that owns the work.
            if (wand.isDamageableItem() && EnchantmentHelper.processDurabilityChange(level, wand, 1) > 0) {
                int damage = wand.getDamageValue() + 1;
                net.minecraft.advancements.CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(player, wand, damage);
                wand.setDamageValue(damage);
                if (exhausted(wand)) player.displayClientMessage(wornMessage(), true);
            }
        }
        if (!exhausted(wand) && (short_ || placed == 0 && Supply.find(player, item) == null))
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

    /** Counts a survival use's blocks toward the wand's grade, and says so when the grade rises. */
    static void grow(ServerPlayer player, ItemStack wand, int placed) {
        var before = grade(wand);
        int work = (int) Math.min(Integer.MAX_VALUE, (long) work(wand) + placed);
        wand.set(BuildersWandContent.WORK.get(), work);
        var after = Grade.of(work);
        if (after == before) return;
        player.displayClientMessage(Component.translatable("item.coppermine.builders_wand.graded", after.name(), after.line, after.surface)
            .withStyle(ChatFormatting.GOLD), false);
        Copperline.ring(player.serverLevel(), player.blockPosition(), 1.5f);
    }

    // A worn wand is worth keeping: copper ingots repair it on an anvil, and the wand keeps its grade, block and mode.
    @Override public boolean isValidRepairItem(ItemStack wand, ItemStack repair) {
        return repair.is(net.neoforged.neoforge.common.Tags.Items.INGOTS_COPPER);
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

    public static Component wornMessage() {
        return Component.translatable("item.coppermine.builders_wand.worn").withStyle(ChatFormatting.RED);
    }

    @Override public void appendHoverText(ItemStack wand, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var item = selected(wand);
        if (exhausted(wand)) lines.add(wornMessage());
        lines.add(Component.translatable("item.coppermine.builders_wand.repair").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.coppermine.builders_wand.mode", modeName(wand, mode(wand))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.coppermine.builders_wand.mode_help." + mode(wand).getSerializedName()).withStyle(ChatFormatting.DARK_GRAY));
        var grade = grade(wand);
        lines.add(Component.translatable("item.coppermine.builders_wand.grade", grade.name(), grade.line, grade.surface).withStyle(ChatFormatting.GRAY));
        var next = grade.next();
        lines.add((next == null
            ? Component.translatable("item.coppermine.builders_wand.grade_top", String.format(Locale.ROOT, "%,d", work(wand)))
            : Component.translatable("item.coppermine.builders_wand.grade_progress", String.format(Locale.ROOT, "%,d", work(wand)),
                String.format(Locale.ROOT, "%,d", next.work), next.name(), next.line, next.surface)).withStyle(ChatFormatting.DARK_GRAY));
        if (item.isEmpty()) lines.add(Component.translatable("item.coppermine.builders_wand.none").withStyle(ChatFormatting.DARK_GRAY));
        else {
            lines.add(Component.translatable("item.coppermine.builders_wand.block", item.getHoverName()).withStyle(ChatFormatting.GOLD));
            var player = net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? ClientAccess.player() : null;
            if (player != null && !exhausted(wand)) lines.add(Component.translatable("item.coppermine.builders_wand.available",
                String.format(Locale.ROOT, "%,d", available(player, item))).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("item.coppermine.builders_wand.hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** The client's player, kept apart so the server never loads client classes. */
    static final class ClientAccess {
        static Player player() { return net.minecraft.client.Minecraft.getInstance().player; }
    }
}
