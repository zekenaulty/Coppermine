package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CompactReactorContent {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, "coppermine");

    public static final DeferredHolder<Block, CompactReactorBlock> BLOCK = BLOCKS.register("compact_reactor",
        () -> new CompactReactorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK)
            .strength(4).lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 10 : 0)));
    public static final DeferredHolder<Item, BlockItem> ITEM = ITEMS.register("compact_reactor",
        () -> new BlockItem(BLOCK.get(), new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<Block, ReactorHeaderBlock> HEADER = BLOCKS.register("reactor_header",
        () -> new ReactorHeaderBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(4).noOcclusion()));
    public static final DeferredHolder<Block, Block> FIN = BLOCKS.register("reactor_fin",
        () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(4).noOcclusion()));
    public static final DeferredHolder<Item, BlockItem> HEADER_ITEM = ITEMS.register("reactor_header",
        () -> new BlockItem(HEADER.get(), new Item.Properties()));
    public static final DeferredHolder<Item, BlockItem> FIN_ITEM = ITEMS.register("reactor_fin",
        () -> new BlockItem(FIN.get(), new Item.Properties()));
    public static final DeferredHolder<Item, Item> FLECK = part("uranium_fleck");
    public static final DeferredHolder<Item, Item> FUEL = part("verdant_cartridge");
    public static final DeferredHolder<Item, Item> SPENT = part("spent_verdant_cartridge");
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompactReactorEntity>> ENTITY =
        ENTITIES.register("compact_reactor", () -> BlockEntityType.Builder.of(CompactReactorEntity::new, BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<CompactReactorMenu>> MENU =
        MENUS.register("compact_reactor", () -> IMenuTypeExtension.create(CompactReactorMenu::new));

    private static DeferredHolder<Item,Item> part(String id) {
        return ITEMS.register(id, () -> new Item(new Item.Properties()));
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        bus.addListener(CompactReactorContent::ports);
        bus.addListener(CompactReactorContent::creative);
    }

    private static void ports(RegisterCapabilitiesEvent e) {
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ENTITY.get(), (be, side) -> be.port);
    }

    private static void creative(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            e.accept(ITEM.get());
            e.accept(HEADER_ITEM.get());
            e.accept(FIN_ITEM.get());
            e.accept(FLECK.get());
            e.accept(FUEL.get());
            e.accept(SPENT.get());
        }
    }
}
