package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Supplier;

public final class ExpeditionContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "mycraft");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"mycraft");
    public static final Supplier<FlaxCrop> FLAX = BLOCKS.register("flax", () ->
        new FlaxCrop(BlockBehaviour.Properties.ofFullCopy(Blocks.WHEAT)));
    public static final Supplier<SurveyVault> VAULT = BLOCKS.register("survey_vault", () ->
        new SurveyVault(BlockBehaviour.Properties.ofFullCopy(Blocks.CHISELED_COPPER).strength(-1, 3600000)
            .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).noLootTable()));
    public static final Supplier<BlockEntityType<SurveyVaultEntity>> VAULT_ENTITY=ENTITIES.register("survey_vault",
        ()->BlockEntityType.Builder.of(SurveyVaultEntity::new,VAULT.get()).build(null));
    public static final Supplier<Item> SEEDS = ITEMS.register("flax_seeds", () -> new ItemNameBlockItem(FLAX.get(), new Item.Properties()));
    public static final Supplier<Item> FIBRE = ITEMS.register("flax_fibre", () -> new Item(new Item.Properties()));
    public static final Supplier<Item> UNCURED_LEATHER = ITEMS.register("uncured_leather", () -> new Item(new Item.Properties()));
    public static final Supplier<Item> BAG = ITEMS.register("field_bag", () -> new BundleItem(
            new Item.Properties().stacksTo(1).component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY)) {
        @Override public boolean canFitInsideContainerItems() { return false; }
        @Override public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, ctx, lines, flags);
            lines.add(Component.translatable("item.mycraft.field_bag.hint"));
        }
    });
    public static final Supplier<SurveyCompass> COMPASS = ITEMS.register("survey_compass", SurveyCompass::new);

    public static final class FlaxCrop extends CropBlock {
        public static final MapCodec<FlaxCrop> CODEC = simpleCodec(FlaxCrop::new);
        FlaxCrop(BlockBehaviour.Properties props) { super(props); }
        @Override public MapCodec<FlaxCrop> codec() { return CODEC; }
        @Override protected ItemLike getBaseSeedId() { return SEEDS.get(); }
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(COMPASS.get());
                event.accept(BAG.get());
            }
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
                event.accept(SEEDS.get());
                event.accept(FIBRE.get());
                event.accept(UNCURED_LEATHER.get());
            }
        });
    }
    private ExpeditionContent() {}
}
