package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Builder's Wand and what each wand remembers (#222). */
public final class BuildersWandContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "coppermine");

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildersWand.Selection>> SELECTION =
        COMPONENTS.register("wand_block", () -> DataComponentType.<BuildersWand.Selection>builder()
            .persistent(BuildersWand.Selection.CODEC).networkSynchronized(BuildersWand.Selection.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BuildersWand.Mode>> MODE =
        COMPONENTS.register("wand_mode", () -> DataComponentType.<BuildersWand.Mode>builder()
            .persistent(BuildersWand.Mode.CODEC).networkSynchronized(BuildersWand.Mode.STREAM_CODEC).build());
    /** How many blocks this wand has placed for a survival builder: its grade grows from this (#222). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WORK =
        COMPONENTS.register("wand_work", () -> DataComponentType.<Integer>builder()
            .persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<Item, BuildersWand> WAND = ITEMS.register("builders_wand", () -> new BuildersWand(new Item.Properties()));

    private BuildersWandContent() {}

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(BuildersWandContent::creativeTab);
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToServer(SelectMode.TYPE, SelectMode.CODEC, SelectMode::handle)
            .playToServer(AskSpots.TYPE, AskSpots.CODEC, AskSpots::handle)
            .playToClient(RefusedSpots.TYPE, RefusedSpots.CODEC, RefusedSpots::handle));
    }

    /** Crouch and the mouse wheel over a held wand: the next or previous mode. */
    public record SelectMode(int direction) implements CustomPacketPayload {
        public static final Type<SelectMode> TYPE = new Type<>(Copperline.id("builders_wand_select_mode"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SelectMode> CODEC =
            ByteBufCodecs.VAR_INT.map(SelectMode::new, SelectMode::direction).cast();
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        static void handle(SelectMode payload, IPayloadContext context) {
            context.enqueueWork(() -> BuildersWand.cycleMode(context.player(), Integer.signum(payload.direction())));
        }
    }

    private static final StreamCodec<io.netty.buffer.ByteBuf, List<BlockPos>> SPOTS =
        BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(BuildersWand.ASK_LIMIT));

    /** The preview asks which of the spots it outlines the server would refuse: only the server knows claims and spawn protection. */
    public record AskSpots(List<BlockPos> spots) implements CustomPacketPayload {
        public static final Type<AskSpots> TYPE = new Type<>(Copperline.id("builders_wand_ask_spots"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AskSpots> CODEC = SPOTS.map(AskSpots::new, AskSpots::spots).cast();
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        static void handle(AskSpots payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (!(context.player() instanceof ServerPlayer player)) return;
                for (var hand : InteractionHand.values()) {
                    if (!BuildersWand.is(player.getItemInHand(hand))) continue;
                    PacketDistributor.sendToPlayer(player, new RefusedSpots(payload.spots(), BuildersWand.refused(player, hand, payload.spots())));
                    return;
                }
            });
        }
    }

    /** The answer: the spots asked about, and a bit for each one the server would refuse. */
    public record RefusedSpots(List<BlockPos> spots, long refused) implements CustomPacketPayload {
        public static final Type<RefusedSpots> TYPE = new Type<>(Copperline.id("builders_wand_refused_spots"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RefusedSpots> CODEC = StreamCodec.composite(
            SPOTS, RefusedSpots::spots, ByteBufCodecs.VAR_LONG, RefusedSpots::refused, RefusedSpots::new);
        /** What the last answers said, for the preview. Written and read on the client's main thread. */
        private static final Set<BlockPos> KNOWN = new HashSet<>();
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        static void handle(RefusedSpots payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (KNOWN.size() > 1024) KNOWN.clear();
                for (int i = 0; i < payload.spots().size(); i++) {
                    if ((payload.refused() >>> i & 1) != 0) KNOWN.add(payload.spots().get(i));
                    else KNOWN.remove(payload.spots().get(i));
                }
            });
        }
        public static boolean contains(BlockPos at) { return KNOWN.contains(at); }
        public static void forget() { KNOWN.clear(); }
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(WAND.get());
    }
}
