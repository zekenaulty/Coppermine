package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.List;

/** Two survey readings and an on-demand read-only receiver check. No ticks or chunk tickets. */
@EventBusSubscriber(modid = "mycraft")
public final class Postmark {
    static final String COPPER = "copper", AMETHYST = "amethyst", SIGNAL = "postmark/signal";
    private static final String NOTES = "postmarkSamples";
    private Postmark() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void click(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND
                || e.getUseBlock() == TriState.FALSE || e.getUseItem() == TriState.FALSE
                || !p.isShiftKeyDown() || !SurveyCompass.canReadPostmarks(e.getItemStack())) return;
        if (inspect(p, e.getPos(), e.getHand())) {
            e.setCancellationResult(InteractionResult.CONSUME);
            e.setCanceled(true);
        }
    }

    static boolean loaded(ServerLevel level, BlockPos at) {
        return level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) != null;
    }

    static String sample(BlockState state) {
        if (state.is(Blocks.COPPER_ORE) || state.is(Blocks.DEEPSLATE_COPPER_ORE)) return COPPER;
        if (state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST)
                || state.is(Blocks.AMETHYST_CLUSTER)) return AMETHYST;
        return null;
    }

    static boolean inspect(ServerPlayer p, BlockPos pos, InteractionHand hand) {
        var level = p.serverLevel();
        if (hand != InteractionHand.MAIN_HAND
                || !p.isShiftKeyDown() || !SurveyCompass.canReadPostmarks(p.getItemInHand(hand))
                || !loaded(level, pos)) return false;
        var state = level.getBlockState(pos);
        String kind = sample(state);
        if (kind != null) {
            if (!Copperline.canUse(p, pos, hand)) return false;
            observe(p, pos, state, kind);
            return true;
        }
        if (!StationEndpoint.isBlock(state) || !Copperline.has(p, SIGNAL)) return false;
        var d = Copperline.data(p);
        for (var local : List.of(Copperline.HOME, Copperline.FIELD)) {
            if (Copperline.isSite(p, d, local, pos)) {
                if (!Copperline.canUse(p, pos, hand)) return false;
                var source = Copperline.signed(p, local);
                if (source == null || !StationEndpoint.canOperate(p,source)) return false;
                Copperline.say(p, diagnostic(p, local));
                return true;
            }
        }
        return false; // Leave ordinary barrels and vanilla compass behavior alone.
    }

    private static void observe(ServerPlayer p, BlockPos pos, BlockState state, String kind) {
        CompoundTag notes = Copperline.child(Copperline.data(p), NOTES);
        boolean first = !notes.contains(kind, 10);
        if (first) {
            var note = new CompoundTag();
            note.putLong("pos", pos.asLong());
            note.putString("block", BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            notes.put(kind, note);
            Copperline.record(p, "postmark/" + kind);
            Copperline.ring(p.serverLevel(), pos, kind.equals(COPPER) ? 0.75f : 1.35f);
        }
        var saved = notes.getCompound(kind);
        BlockPos seen = BlockPos.of(saved.getLong("pos"));
        Copperline.say(p, (first ? "The needle made a mark. " : "The first mark is still legible. ")
                + blockName(saved).getString() + " at " + Copperline.coords(seen) + ".");
        if (notes.contains(COPPER, 10) && notes.contains(AMETHYST, 10) && !Copperline.has(p, SIGNAL)) {
            Copperline.record(p, SIGNAL);
            Copperline.say(p, "Two marks make a return address. Crouch and use your compass on either of your signed stations to check the far barrel.");
        }
    }

    // Called after verifying the player is at their own protected origin.
    static String diagnostic(ServerPlayer p, String local) {
        var d = Copperline.data(p);
        String peer = local.equals(Copperline.HOME) ? Copperline.FIELD : Copperline.HOME;
        if (!d.contains(peer)) return "No paired address is recorded yet.";
        var pos = Copperline.site(d, peer);
        if (!Copperline.inSiteWorld(p, d, peer))
            return "Paired " + peer + " address is in the " + Copperline.worldName(Copperline.siteDimension(d, peer)) + ". Both ends of a line share a world.";
        String address = "Paired " + peer + " address " + Copperline.coords(pos) + ". ";
        if (!loaded(p.serverLevel(), pos)) return address + "Signal unknown. The destination chunk is unloaded.";
        if (!Copperline.canUse(p, pos, InteractionHand.MAIN_HAND))
            return address + "Receiving slots unknown. The destination does not grant access.";
        var barrel = Copperline.signed(p, peer);
        if (barrel == null) return address + "The signed receiver did not answer. Check the station and any barrel's upright rod.";
        if (!StationEndpoint.canOperate(p,barrel) || barrel.getLootTable() != null)
            return address + "The signed receiver answered. Its inventory cannot be inspected.";
        int empty = 0;
        for (int i = 0; i < barrel.getContainerSize(); i++) if (barrel.getItem(i).isEmpty()) empty++;
        return address + "Receiver signed. " + empty + " of " + barrel.getContainerSize()
                + " slots empty. Line tuning recorded: " + (d.getBoolean("attuned") ? "yes." : "no.");
    }

    private static Component blockName(CompoundTag note) {
        var id = ResourceLocation.tryParse(note.getString("block"));
        if (id == null) return Component.literal("sample");
        return BuiltInRegistries.BLOCK.getOptional(id).map(block -> (Component) block.getName())
                .orElseGet(() -> Component.literal(id.toString()));
    }

    static void appendPages(ServerPlayer p, List<Filterable<Component>> pages) {
        var notes = Copperline.data(p).getCompound(NOTES);
        for (String kind : List.of(COPPER, AMETHYST)) {
            if (!notes.contains(kind, 10) || !Copperline.has(p, "postmark/" + kind)) continue;
            var note = notes.getCompound(kind);
            // Keep the exact observed block and position. Moving/placing a block never rewrites history.
            pages.add(Filterable.passThrough(Component.translatableWithFallback(
                    "book.mycraft.copperline.postmark_sample", "POSTMARK REGISTER\n\n%1$s\nOverworld\n%2$s\n\nThe first place my compass read this mark.",
                    blockName(note), Copperline.coords(BlockPos.of(note.getLong("pos"))))));
        }
    }
}
