package dev.mycraft.copperline;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.neoforged.neoforge.registries.DeferredRegister;

/** The same single-chamber weapon is developed at the ordinary Equipment bench. */
public final class FlintlockContent {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "mycraft");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "mycraft");

    public static final Supplier<Item> PISTOL = ITEMS.register("flintlock_pistol", FlintlockPistol::new);
    public static final Supplier<Item> CARTRIDGE = ITEMS.register("flintlock_cartridge", CartridgeItem::new);
    public static final Supplier<Item> BARREL = ITEMS.register("flintlock_barrel", FittingItem::new);
    public static final Supplier<Item> ACTION = ITEMS.register("flintlock_action", FittingItem::new);
    public static final Supplier<Item> SIGHT = ITEMS.register("flintlock_sight", FittingItem::new);
    public static final Supplier<EntityType<FlintlockShot>> SHOT = ENTITIES.register("flintlock_shot", () ->
        EntityType.Builder.<FlintlockShot>of(FlintlockShot::new, MobCategory.MISC)
            .sized(.18f, .18f).clientTrackingRange(8).updateInterval(1).build("mycraft:flintlock_shot"));
    public static final Supplier<RecipeSerializer<PistolRepairRecipe>> REPAIR = SERIALIZERS.register("flintlock_repair",
        () -> new SimpleCraftingRecipeSerializer<>(PistolRepairRecipe::new));

    static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SERIALIZERS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT || event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
                for (var item : List.of(PISTOL, CARTRIDGE, BARREL, ACTION, SIGHT)) event.accept(item.get());
        });
    }

    private static final class CartridgeItem extends Item {
        private CartridgeItem() { super(new Item.Properties()); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.mycraft.flintlock_cartridge.hint").withStyle(ChatFormatting.GRAY));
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
