package dev.zythis.coppermine;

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
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");
    public static final DeferredHolder<Block, ProjectTableBlock> BLOCK = BLOCKS.register(NAME,
            () -> new ProjectTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion()));
    public static final DeferredHolder<Item, BlockItem> ITEM = ITEMS.register(NAME,
            () -> new PackedWorkshop.WorkshopItem(BLOCK.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> BARREL_DRAWER = ITEMS.register("barrel_drawer",
            () -> new DrawerFitting(ProjectTableEntity.PAGE));
    public static final DeferredHolder<Item, Item> PACKED_BARREL_DRAWER = ITEMS.register("packed_barrel_drawer",
            () -> new DrawerFitting(ProjectTableEntity.PAGE*ProjectTableEntity.PACKED_UNITS));
    private static DeferredHolder<Item, StorageMatrixItem> matrix(String id,int tier){
        return ITEMS.register(id,() -> new StorageMatrixItem(tier));
    }
    public static final DeferredHolder<Item, StorageMatrixItem> STORAGE_MATRIX = matrix("storage_matrix",0);
    public static final DeferredHolder<Item, StorageMatrixItem> ANDESITE_STORAGE_MATRIX = matrix("andesite_storage_matrix",1);
    public static final DeferredHolder<Item, StorageMatrixItem> BRASS_STORAGE_MATRIX = matrix("brass_storage_matrix",2);
    public static final DeferredHolder<Item, StorageMatrixItem> PRECISION_STORAGE_MATRIX = matrix("precision_storage_matrix",3);
    public static final DeferredHolder<Item, StorageMatrixItem> STEEL_STORAGE_MATRIX = matrix("steel_storage_matrix",4);
    public static final DeferredHolder<Item, StorageMatrixItem> ROSE_GOLD_STORAGE_MATRIX = matrix("rose_gold_storage_matrix",5);
    public static final DeferredHolder<Item, StorageMatrixItem> RESONANT_STORAGE_MATRIX = matrix("resonant_storage_matrix",6);
    public static final DeferredHolder<Item, StorageMatrixItem> CRYSTALLINE_STORAGE_MATRIX = matrix("crystalline_storage_matrix",7);
    public static final DeferredHolder<Item, StorageMatrixItem> INDUSTRIAL_STORAGE_MATRIX = matrix("industrial_storage_matrix",8);
    /** Installation order, from the barrel frame to the industrial matrix. */
    public static final java.util.List<DeferredHolder<Item, StorageMatrixItem>> MATRICES = java.util.List.of(
            STORAGE_MATRIX, ANDESITE_STORAGE_MATRIX, BRASS_STORAGE_MATRIX, PRECISION_STORAGE_MATRIX, STEEL_STORAGE_MATRIX,
            ROSE_GOLD_STORAGE_MATRIX, RESONANT_STORAGE_MATRIX, CRYSTALLINE_STORAGE_MATRIX, INDUSTRIAL_STORAGE_MATRIX);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProjectTableEntity>> ENTITY = ENTITIES.register(NAME,
            () -> BlockEntityType.Builder.of(ProjectTableEntity::new, BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<ProjectTableMenu>> MENU = MENUS.register(NAME,
            () -> IMenuTypeExtension.create(ProjectTableMenu::new));

    public static final DeferredHolder<MenuType<?>,MenuType<DrawerReserveMenu>> RESERVE_MENU=MENUS.register("drawer_reserves",
            ()->IMenuTypeExtension.create(DrawerReserveMenu::new));
    public static final DeferredHolder<MenuType<?>,MenuType<StationComponentsMenu>> COMPONENTS_MENU=MENUS.register("station_components",
            ()->IMenuTypeExtension.create(StationComponentsMenu::new));
    public static final DeferredHolder<MenuType<?>,MenuType<StationFluidsMenu>> FLUIDS_MENU=MENUS.register("station_fluids",
            ()->IMenuTypeExtension.create(StationFluidsMenu::new));
    public static final DeferredHolder<MenuType<?>,MenuType<StationChannelsMenu>> CHANNELS_MENU=MENUS.register("station_channels",
            ()->IMenuTypeExtension.create(StationChannelsMenu::new));
    private ProjectTableContent() {}
    private static final class DrawerFitting extends Item {
        private final int slots;
        DrawerFitting(int slots) { super(new Item.Properties()); this.slots=slots; }
        @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
                java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            super.appendHoverText(stack,context,lines,flag);
            lines.add(net.minecraft.network.chat.Component.translatable("item.coppermine.drawer_fitting.hint",slots)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
    static void register(IEventBus bus) {
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event)->
            event.registrar("1").playToServer(DrawerViewPayload.TYPE,DrawerViewPayload.CODEC,DrawerViewPayload::handle)
                .playToServer(StationRecipeRequest.TYPE,StationRecipeRequest.CODEC,StationRecipeRequest::handle)
                // #232 adds a navigation cursor to both directions. Reject incompatible peers before play.
                .versioned("4")
                .playToServer(StationExplorer.Request.TYPE,StationExplorer.Request.CODEC,StationExplorer.Request::handle)
                // #232 adds Routing to the scene flags and the direct proposal's field enum.
                .versioned("6")
                .playToClient(StationExplorer.Snapshot.TYPE,StationExplorer.Snapshot.CODEC,StationExplorer.Snapshot::handle)
                .versioned("4")
                .playToServer(StationExplorerSupply.Cancel.TYPE,StationExplorerSupply.Cancel.CODEC,StationExplorerSupply.Cancel::handle)
                .playToClient(StationExplorerSupply.Report.TYPE,StationExplorerSupply.Report.CODEC,StationExplorerSupply.Report::handle)
                .versioned("4")
                .playToServer(StationExplorerEdit.Apply.TYPE,StationExplorerEdit.Apply.CODEC,StationExplorerEdit.Apply::handle)
                .versioned("2")
                .playToClient(StationExplorerEdit.Result.TYPE,StationExplorerEdit.Result.CODEC,StationExplorerEdit.Result::handle)
                .versioned("1")
                .playToServer(StationExplorerClipboard.Request.TYPE,StationExplorerClipboard.Request.CODEC,StationExplorerClipboard.Request::handle)
                .playToClient(StationExplorerClipboard.Reply.TYPE,StationExplorerClipboard.Reply.CODEC,StationExplorerClipboard.Reply::handle)
                // #750 extends the Equipment screen's native station inventory layout. Reject mismatched peers
                // before opening a menu with more slots and data than an older client can address.
                .versioned("2")
                .playToClient(DrawerCountsPayload.TYPE,DrawerCountsPayload.CODEC,DrawerCountsPayload::handle)
                .versioned("1")
                .playToServer(DrawerReserveViewPayload.TYPE,DrawerReserveViewPayload.CODEC,DrawerReserveViewPayload::handle)
                .playToServer(DrawerReservePayload.TYPE,DrawerReservePayload.CODEC,DrawerReservePayload::handle)
                .playToServer(StationChannelsMenu.Label.TYPE,StationChannelsMenu.Label.CODEC,StationChannelsMenu.Label::handle)
                .playToServer(StationChannelsMenu.Operate.TYPE,StationChannelsMenu.Operate.CODEC,StationChannelsMenu.Operate::handle)
                .playToServer(ProjectTableReturnPayload.TYPE,ProjectTableReturnPayload.CODEC,ProjectTableReturnPayload::handle)
                .playToClient(ProjectTableReturnClosedPayload.TYPE,ProjectTableReturnClosedPayload.CODEC,ProjectTableReturnClosedPayload::handle));
        bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            // #692 adds tank refusal ordinals. Reject clients that cannot decode these notices before play.
            event.registrar("3")
                .playToClient(StationNotice.TYPE,StationNotice.CODEC,StationNotice::handle)
                .versioned("2")
                .playToServer(StationChannelsMenu.Bind.TYPE,StationChannelsMenu.Bind.CODEC,StationChannelsMenu.Bind::handle)
                .playToServer(StationChannelsMenu.Configure.TYPE,StationChannelsMenu.Configure.CODEC,StationChannelsMenu.Configure::handle));
        if (StationUpgradeOrder.enabled()) {
            bus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
                event.registrar("1")
                    .playToServer(StationUpgradeOrder.Request.TYPE,StationUpgradeOrder.Request.CODEC,StationUpgradeOrder.Request::handle)
                    .playToClient(StationUpgradeOrder.Report.TYPE,StationUpgradeOrder.Report.CODEC,StationUpgradeOrder.Report::handle));
        }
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
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), (table, side) -> table.fluidPort());
    }
    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ITEM.get()); event.accept(BARREL_DRAWER.get()); event.accept(PACKED_BARREL_DRAWER.get()); for (var m : MATRICES) event.accept(m.get());
        }
    }
}
