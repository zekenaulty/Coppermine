package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The village noticeboard (#258): its block, item and screen. */
public final class VillageBoardContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    public static final DeferredHolder<Block, BuildingPlaque> PLAQUE = BLOCKS.register("building_plaque",
        () -> new BuildingPlaque(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(0.6f)
            .noCollission().noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BuildingPlaque.Face>> FACE =
        ENTITIES.register("building_plaque", () -> BlockEntityType.Builder.of(BuildingPlaque.Face::new, PLAQUE.get()).build(null));

    public static final DeferredHolder<Block, VillageBoardBlock> BOARD = BLOCKS.register("village_noticeboard",
        () -> new VillageBoardBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(1.5f).noOcclusion()));
    public static final DeferredHolder<Item, BlockItem> BOARD_ITEM = ITEMS.register("village_noticeboard",
        () -> new BlockItem(BOARD.get(), new Item.Properties()));
    public static final DeferredHolder<MenuType<?>, MenuType<VillageBoardMenu>> MENU = MENUS.register("village_noticeboard",
        () -> IMenuTypeExtension.create(VillageBoardMenu::new));

    public static final DeferredHolder<Item, Item> BLUEPRINT = ITEMS.register("construction_blueprint", Blueprints.Sheet::new);

    private VillageBoardContent() {}

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        ITEMS.register(bus);
        Blueprints.register(bus);
        MENUS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) event.accept(BOARD_ITEM.get());
        });
    }
}
