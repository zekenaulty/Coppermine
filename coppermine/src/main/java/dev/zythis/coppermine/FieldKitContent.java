package dev.zythis.coppermine;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.List;

/** Kitchen supplies work in an ordinary survival world, independent of the station ledger. */
public final class FieldKitContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final ResourceLocation FIRST_SUPPER = Copperline.id("field/first_supper");
    public static final DeferredHolder<Item, Item> SEED_PATTY = ITEMS.register("seed_patty", () ->
            supply("seed_patty", new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(1).saturationModifier(0.1f).build())));
    public static final DeferredHolder<Item, Item> TOASTED_SEEDCAKE = ITEMS.register("toasted_seedcake", () ->
            supply("toasted_seedcake", new Item.Properties().food(new FoodProperties.Builder()
                    .nutrition(3).saturationModifier(0.25f).build())));
    public static final DeferredHolder<Item, Item> MESS_TIN = ITEMS.register("mess_tin", () ->
            supply("mess_tin", new Item.Properties().stacksTo(16)));
    public static final DeferredHolder<Item, Item> PORTERS_SUPPER = ITEMS.register("porters_supper", () ->
            supply("porters_supper", new Item.Properties().stacksTo(8).food(new FoodProperties.Builder()
                    .nutrition(9).saturationModifier(0.7f).usingConvertsTo(MESS_TIN.get()).build())));
    public static final DeferredHolder<Item, SurveyCordItem> SURVEY_CORD = ITEMS.register("survey_cord", () ->
            new SurveyCordItem(new Item.Properties().stacksTo(1)));

    private FieldKitContent() {}
    private static Item supply(String key, Item.Properties props) {
        return new Item(props) {
            @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("item.coppermine." + key + ".hint").withStyle(ChatFormatting.GRAY));
            }
        };
    }
    static void register(IEventBus bus) {
        ITEMS.register(bus);
        bus.addListener(FieldKitContent::creativeTabs);
        NeoForge.EVENT_BUS.addListener(FieldKitContent::earned);
    }
    private static void creativeTabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            e.accept(SEED_PATTY.get()); e.accept(TOASTED_SEEDCAKE.get()); e.accept(PORTERS_SUPPER.get());
        }
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            e.accept(MESS_TIN.get()); e.accept(SURVEY_CORD.get());
        }
    }
    private static void earned(AdvancementEvent.AdvancementEarnEvent e) {
        if (e.getAdvancement().id().equals(FIRST_SUPPER) && e.getEntity() instanceof ServerPlayer p) Journal.refresh(p);
    }
}
