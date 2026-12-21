package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** Four lifetime work counters. No ticker, inventory, per-hit packets or comparator notifications. */
public final class CobbleforgeEntity extends BlockEntity {
    enum Track {
        FORGING("forging"), SCREENING("screening"), HONING("honing"), FLYWHEEL("flywheel");
        final String key;
        Track(String key) { this.key = key; }
        Component title() { return Component.translatable("block.coppermine.cobbleforge." + key); }
    }

    private static final Track[] TRACKS = Track.values();
    private final long[] work = new long[TRACKS.length];

    CobbleforgeEntity(BlockPos pos, BlockState state) {
        super(StartContent.COBBLEFORGE_ENTITY.get(), pos, state);
    }

    long xp(Track track) { return work[track.ordinal()]; }

    private long advance(Track track, ServerPlayer player) {
        long old = xp(track);
        long next = Math.min(Long.MAX_VALUE - 1, old) + 1;
        work[track.ordinal()] = next;
        if (player != null && OmniTool.level(old) != OmniTool.level(next))
            player.displayClientMessage(Component.translatable("block.coppermine.cobbleforge.level",
                    track.title(), OmniTool.level(next)).withStyle(ChatFormatting.GOLD), false);
        return next;
    }

    // Regular payouts, including after level 20. Saving or moving the forge never rerolls a cut.
    static boolean pays(long xp, int unlock, int initialPeriod, int finalPeriod) {
        int level = OmniTool.level(xp);
        if (level < unlock) return false;
        int period = initialPeriod - (initialPeriod - finalPeriod) * (level - unlock) / (OmniTool.MAX_LEVEL - unlock);
        return xp % period == 0;
    }

    static void harvest(BlockDropsEvent event) {
        if (!(event.getBlockEntity() instanceof CobbleforgeEntity forge) || forge.isRemoved()
                || !(event.getBreaker() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.isCreative() || player.isSpectator() || event.getDrops().isEmpty()
                || !event.getTool().isCorrectToolForDrops(event.getState())) return;
        var tool = event.getTool();
        if (!tool.is(ItemTags.PICKAXES) && !tool.is(StartContent.STONE_HAMMER.get())) return;

        long cuts = forge.advance(Track.FORGING, player);
        if (pays(cuts, 1, 16, 6)) bonus(event, Items.GRAVEL);
        if (pays(cuts, 2, 24, 8)) bonus(event, Items.SAND);
        if (pays(cuts, 3, 32, 12)) player.giveExperiencePoints(1);
        if (tool.is(StartContent.STONE_HAMMER.get())) {
            if (pays(forge.advance(Track.SCREENING, player), 1, 12, 4)) bonus(event, Items.SAND);
        } else if (OmniTool.is(tool) && pays(forge.advance(Track.HONING, player), 1, 16, 5)
                && OmniTool.usable(player.getMainHandItem())) {
            // The drop event holds a pre-wear copy. Train the actual tool through its normal rate and traits.
            OmniTool.grant(player.getMainHandItem(), OmniTool.Function.MINING, 1, player, player.getRandom());
        }
        event.getLevel().blockEntityChanged(event.getPos());
        CobbleforgeBlock.moveDropsOutside(event);
    }

    /**
     * One companion cut with its fitted Omni-Tool: the forge's own loot and the FORGING and HONING tracks and bonus cuts a
     * player earns here, without the player's experience orb. Nothing changes unless {@code store} takes the whole cut;
     * {@code honed} runs when the honing track pays the tool.
     */
    boolean companionCut(ServerLevel level, LivingEntity worker, ItemStack tool, ServerPlayer witness,
                         Predicate<List<ItemStack>> store, Runnable honed) {
        if (isRemoved() || !OmniTool.is(tool) || !level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) return false;
        var cut = new ArrayList<>(Block.getDrops(getBlockState(), level, worldPosition, this, worker, tool));
        long cuts = Math.min(Long.MAX_VALUE - 1, xp(Track.FORGING)) + 1;
        if (pays(cuts, 1, 16, 6)) cut.add(new ItemStack(Items.GRAVEL));
        if (pays(cuts, 2, 24, 8)) cut.add(new ItemStack(Items.SAND));
        if (cut.isEmpty() || !store.test(cut)) return false;
        advance(Track.FORGING, witness);
        if (pays(advance(Track.HONING, witness), 1, 16, 5)) honed.run();
        level.blockEntityChanged(worldPosition);
        return true;
    }

    private static void bonus(BlockDropsEvent event, Item item) {
        for (var existing : event.getDrops()) {
            var stack = existing.getItem();
            if (stack.is(item) && stack.getCount() < stack.getMaxStackSize()) {
                stack.grow(1);
                return;
            }
        }
        var first = event.getDrops().getFirst();
        var drop = new ItemEntity(event.getLevel(), first.getX(), first.getY(), first.getZ(), new ItemStack(item));
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    int nextDrillYield() {
        return pays(Math.min(Long.MAX_VALUE - 1, xp(Track.FLYWHEEL)) + 1, 1, 16, 5) ? 2 : 1;
    }

    void drilled() {
        advance(Track.FLYWHEEL, null);
        level.blockEntityChanged(worldPosition);
    }

    private CompoundTag progress() {
        var tag = new CompoundTag();
        for (var track : TRACKS) if (xp(track) > 0) tag.putLong(track.key, xp(track));
        return tag;
    }

    private void restore(CompoundTag tag) {
        for (var track : TRACKS) work[track.ordinal()] = Math.max(0, tag.getLong(track.key));
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Progress", progress());
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag.getCompound("Progress"));
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        var progress = progress();
        if (!progress.isEmpty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(progress));
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null) restore(data.copyTag());
    }

    void inspect(ServerPlayer player) {
        for (var track : TRACKS) player.sendSystemMessage(line(track, xp(track)));
    }

    static void tooltip(ItemStack stack, List<Component> lines) {
        var data = stack.get(FanModuleContent.CARGO.get());
        if (data == null) return;
        var tag = data.copyTag();
        for (var track : TRACKS) if (tag.getLong(track.key) > 0) lines.add(line(track, tag.getLong(track.key)));
    }

    private static Component line(Track track, long xp) {
        int level = OmniTool.level(xp);
        String next = level == OmniTool.MAX_LEVEL ? "MAX" : xp + "/" + OmniTool.LEVELS[level + 1];
        return Component.translatable("block.coppermine.cobbleforge.progress", track.title(), level, next,
                Component.translatable("block.coppermine.cobbleforge." + track.key + ".effect")).withStyle(ChatFormatting.AQUA);
    }
}
