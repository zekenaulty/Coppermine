package dev.mycraft.copperline;

import net.minecraft.core.registries.Registries;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ProjectTableContent {
    private static final String NAME = "project_table";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "mycraft");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "mycraft");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "mycraft");
    public static final DeferredHolder<Block, ProjectTableBlock> BLOCK = BLOCKS.register(NAME,
            () -> new ProjectTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion()));
    public static final DeferredHolder<Item, BlockItem> ITEM = ITEMS.register(NAME,
            () -> new PackedWorkshop.WorkshopItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> BARREL_DRAWER = ITEMS.register("barrel_drawer",
            () -> new DrawerFitting(ProjectTableEntity.PAGE));
    public static final DeferredHolder<Item, Item> PACKED_BARREL_DRAWER = ITEMS.register("packed_barrel_drawer",
            () -> new DrawerFitting(ProjectTableEntity.PAGE*ProjectTableEntity.PACKED_UNITS));
    public static final DeferredHolder<Item, StorageMatrixItem> STORAGE_MATRIX = ITEMS.register("storage_matrix",
            () -> new StorageMatrixItem(StorageMatrixItem.TIER_STACKS[0]));
    public static final DeferredHolder<Item, StorageMatrixItem> ANDESITE_STORAGE_MATRIX = ITEMS.register("andesite_storage_matrix",
            () -> new StorageMatrixItem(StorageMatrixItem.TIER_STACKS[1]));
    public static final DeferredHolder<Item, StorageMatrixItem> BRASS_STORAGE_MATRIX = ITEMS.register("brass_storage_matrix",
            () -> new StorageMatrixItem(StorageMatrixItem.TIER_STACKS[2]));
    public static final DeferredHolder<Item, StorageMatrixItem> PRECISION_STORAGE_MATRIX = ITEMS.register("precision_storage_matrix",
            () -> new StorageMatrixItem(StorageMatrixItem.TIER_STACKS[3]));
    /** Tiers I to IV, smallest first. */
    public static final java.util.List<DeferredHolder<Item, StorageMatrixItem>> MATRICES =
            java.util.List.of(STORAGE_MATRIX, ANDESITE_STORAGE_MATRIX, BRASS_STORAGE_MATRIX, PRECISION_STORAGE_MATRIX);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProjectTableEntity>> ENTITY = ENTITIES.register(NAME,
            () -> BlockEntityType.Builder.of(ProjectTableEntity::new, BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<ProjectTableMenu>> MENU = MENUS.register(NAME,
            () -> IMenuTypeExtension.create(ProjectTableMenu::new));

    private ProjectTableContent() {}
    private static final class DrawerFitting extends Item {
        private final int slots;
        DrawerFitting(int slots) { super(new Item.Properties()); this.slots=slots; }
        @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
                java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(net.minecraft.network.chat.Component.translatable("item.mycraft.drawer_fitting.hint",slots)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
    static void register(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event)->
            event.registrar("1").playToServer(DrawerViewPayload.TYPE,DrawerViewPayload.CODEC,DrawerViewPayload::handle));
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(ProjectTableContent::capabilities);
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) ->
                e.registrar("1").playToServer(CraftingGridPayload.TYPE, CraftingGridPayload.CODEC, CraftingGridPayload::handle));
        bus.addListener(ProjectTableContent::creativeTab);
    }
    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(),
                (table, side) -> new ProjectTableItemPort(table, side == null ? Direction.UP : side));
    }
    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ITEM.get()); event.accept(BARREL_DRAWER.get()); event.accept(PACKED_BARREL_DRAWER.get()); for (var m : MATRICES) event.accept(m.get());
        }
    }
}
