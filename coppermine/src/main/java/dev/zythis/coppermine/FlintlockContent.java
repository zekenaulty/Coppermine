package dev.zythis.coppermine;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The same weapons are developed at the ordinary Equipment bench; their rounds and fittings are ordinary crafted items. */
public final class FlintlockContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "coppermine");

    public static final Supplier<Item> PISTOL = ITEMS.register("flintlock_pistol", FlintlockPistol::new);
    public static final Supplier<Item> SHOTGUN = ITEMS.register("clockwork_shotgun", ClockworkShotgun::new);
    private static final Map<FlintlockRound, Supplier<Item>> ROUNDS = new EnumMap<>(FlintlockRound.class);
    static {
        for (var round : FlintlockRound.values())
            ROUNDS.put(round, ITEMS.register(round.path, () -> new CartridgeItem(round)));
    }
    /** The iron round every pistol has always used. */
    public static final Supplier<Item> CARTRIDGE = ROUNDS.get(FlintlockRound.IRON);
    public static final Supplier<Item> BARREL = ITEMS.register("flintlock_barrel", FittingItem::new);
    public static final Supplier<Item> ACTION = ITEMS.register("flintlock_action", FittingItem::new);
    public static final Supplier<Item> SIGHT = ITEMS.register("flintlock_sight", FittingItem::new);
    public static final Supplier<Item> REPAIR_KIT = ITEMS.register("flintlock_repair_kit", FittingItem::new);
    public static final Supplier<Item> LOADER = ITEMS.register("flintlock_loader", FittingItem::new);
    public static final Supplier<Item> MAGAZINE = ITEMS.register("flintlock_magazine", FittingItem::new);
    public static final Supplier<Item> FOCUS = ITEMS.register("flintlock_solar_focus", FittingItem::new);
    public static final Supplier<Item> DOUBLE_BARREL = ITEMS.register("shotgun_double_barrel", FittingItem::new);
    public static final List<Supplier<Item>> FITTINGS = List.of(BARREL, ACTION, SIGHT, REPAIR_KIT, LOADER, MAGAZINE, FOCUS, DOUBLE_BARREL);
    public static final Supplier<EntityType<FlintlockShot>> SHOT = ENTITIES.register("flintlock_shot", () ->
        EntityType.Builder.<FlintlockShot>of(FlintlockShot::new, MobCategory.MISC)
            .sized(.18f, .18f).clientTrackingRange(8).updateInterval(1).build("coppermine:flintlock_shot"));
    public static final Supplier<RecipeSerializer<PistolRepairRecipe>> REPAIR = SERIALIZERS.register("flintlock_repair",
        () -> new SimpleCraftingRecipeSerializer<>(PistolRepairRecipe::new));

    public static Item round(FlintlockRound round) { return ROUNDS.get(round).get(); }

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SERIALIZERS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() != CreativeModeTabs.COMBAT && event.getTabKey() != CreativeModeTabs.TOOLS_AND_UTILITIES) return;
            event.accept(PISTOL.get());
            event.accept(SHOTGUN.get());
            for (var round : FlintlockRound.values()) if (round.carried()) event.accept(round.item());
            for (var fitting : FITTINGS) event.accept(fitting.get());
        });
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToServer(SelectRound.TYPE, SelectRound.CODEC, SelectRound::handle));
    }

    /** Shift and the mouse wheel over a held pistol: the next or previous kind of round it can load. */
    public record SelectRound(int direction) implements CustomPacketPayload {
        public static final Type<SelectRound> TYPE = new Type<>(Copperline.id("flintlock_select_round"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SelectRound> CODEC =
            ByteBufCodecs.VAR_INT.map(SelectRound::new, SelectRound::direction).cast();
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
        static void handle(SelectRound payload, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) FlintlockPistol.cycleRound(player, Integer.signum(payload.direction()));
            });
        }
    }

    private static final class CartridgeItem extends Item {
        private final FlintlockRound round;
        private CartridgeItem(FlintlockRound round) { super(new Item.Properties()); this.round = round; }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            round.tooltip(lines);
        }
    }

    private static final class FittingItem extends Item {
        private FittingItem() { super(new Item.Properties()); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            PistolProgression.fittingTooltip(stack, lines);
        }
    }

    private FlintlockContent() {}
}
