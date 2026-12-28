package dev.zythis.coppermine;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Tiered chests and barrels and the kits that upgrade them in place (#392). See docs/tiered-storage.md. */
public final class TieredStorageContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, "coppermine");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, "coppermine");

    /** The metal a chest, barrel or kit was made from, when it isn't the tier's anchor metal (#426). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StorageFinish>> FINISH = COMPONENTS.register("storage_finish",
            () -> DataComponentType.<StorageFinish>builder().persistent(StorageFinish.CODEC).networkSynchronized(StorageFinish.STREAM_CODEC).build());
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<TieredStorageRecipe>> RECIPE =
            SERIALIZERS.register("tiered_storage_shaped", () -> TieredStorageRecipe.SERIALIZER);

    public static final Map<StorageTier, DeferredHolder<Block, TieredChestBlock>> CHESTS = new EnumMap<>(StorageTier.class);
    public static final Map<StorageTier, DeferredHolder<Block, TieredBarrelBlock>> BARRELS = new EnumMap<>(StorageTier.class);
    public static final Map<StorageTier, DeferredHolder<Item, StorageUpgrade.Kit>> KITS = new EnumMap<>(StorageTier.class);

    static {
        for (StorageTier tier : StorageTier.UPGRADES) {
            boolean netherite = tier == StorageTier.NETHERITE;
            var chest = BLOCKS.register(tier.id() + "_chest", () -> new TieredChestBlock(properties(Blocks.CHEST, tier), tier));
            var barrel = BLOCKS.register(tier.id() + "_barrel", () -> new TieredBarrelBlock(properties(Blocks.BARREL, tier), tier));
            CHESTS.put(tier, chest);
            BARRELS.put(tier, barrel);
            ITEMS.register(tier.id() + "_chest", () -> new StorageItem(chest.get(), itemProperties(netherite)));
            ITEMS.register(tier.id() + "_barrel", () -> new StorageItem(barrel.get(), itemProperties(netherite)));
            KITS.put(tier, ITEMS.register(tier.id() + "_storage_upgrade", () -> new StorageUpgrade.Kit(itemProperties(netherite), tier)));
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TieredStorageEntity>> CHEST_ENTITY =
            ENTITIES.register("tiered_chest", () -> BlockEntityType.Builder.<TieredStorageEntity>of(
                    (pos, state) -> new TieredStorageEntity(TieredStorageContent.CHEST_ENTITY.get(), pos, state),
                    CHESTS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TieredStorageEntity>> BARREL_ENTITY =
            ENTITIES.register("tiered_barrel", () -> BlockEntityType.Builder.<TieredStorageEntity>of(
                    (pos, state) -> new TieredStorageEntity(TieredStorageContent.BARREL_ENTITY.get(), pos, state),
                    BARRELS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<TieredStorageMenu>> MENU =
            MENUS.register("tiered_storage", () -> IMenuTypeExtension.create(TieredStorageMenu::new));

    private TieredStorageContent() {}

    public static TieredChestBlock chest(StorageTier tier) { return CHESTS.get(tier).get(); }
    public static TieredBarrelBlock barrel(StorageTier tier) { return BARRELS.get(tier).get(); }
    public static StorageUpgrade.Kit kit(StorageTier tier) { return KITS.get(tier).get(); }

    /** The tier of a tiered chest, barrel or kit item, or null for anything else. */
    public static StorageTier tierOf(ItemStack stack) {
        if (stack.getItem() instanceof StorageUpgrade.Kit kit) return kit.tier();
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof TieredStorageBlock block ? block.tier() : null;
    }

    /** The finish line of a tooltip, when the stack has one for its tier. */
    static void finishLine(ItemStack stack, List<Component> lines) {
        var tier = tierOf(stack);
        var finish = tier == null ? null : StorageFinish.forTier(tier, stack.get(FINISH.get()));
        if (finish != null)
            lines.add(Component.translatable("tooltip.coppermine.tiered_storage.finish", finish.displayName()).withStyle(ChatFormatting.GRAY));
    }

    /** Vanilla's wood strength and sounds; Netherite also shrugs off explosions, like its other blocks. */
    private static BlockBehaviour.Properties properties(Block base, StorageTier tier) {
        var properties = BlockBehaviour.Properties.ofFullCopy(base);
        return tier == StorageTier.NETHERITE ? properties.explosionResistance(1200) : properties;
    }

    private static Item.Properties itemProperties(boolean netherite) {
        return netherite ? new Item.Properties().fireResistant() : new Item.Properties();
    }

    /** Shows capacity and the next step on chests and barrels. */
    static final class StorageItem extends BlockItem {
        StorageItem(Block block, Properties properties) { super(block, properties); }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            StorageTier tier = ((TieredStorageBlock) getBlock()).tier();
            lines.add(Component.translatable("tooltip.coppermine.tiered_storage.slots", tier.slots()).withStyle(ChatFormatting.AQUA));
            finishLine(stack, lines);
            StorageTier next = tier.next();
            lines.add((next == null ? Component.translatable("tooltip.coppermine.tiered_storage.top")
                    : Component.translatable("tooltip.coppermine.tiered_storage.next", StorageUpgrade.tierName(next), next.slots()))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        SERIALIZERS.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(TieredStorageMovement::register));
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
                .playToServer(TieredStorageFindPayload.TYPE, TieredStorageFindPayload.CODEC, TieredStorageFindPayload::handle));
        bus.addListener((RegisterCapabilitiesEvent event) -> {
            for (var type : List.of(CHEST_ENTITY.get(), BARREL_ENTITY.get()))
                event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (storage, side) -> TieredStoragePort.of(storage));
        });
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                CHESTS.values().forEach(chest -> event.accept(chest.get()));
                BARRELS.values().forEach(barrel -> event.accept(barrel.get()));
            } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                KITS.values().forEach(kit -> event.accept(kit.get()));
            }
        });
    }
}
