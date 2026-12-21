package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

public final class ArtisanGolemContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final DeferredHolder<Block,ArtisanGolemBlock> BLOCK=BLOCKS.register("artisan_golem",
        ()->new ArtisanGolemBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(3).noOcclusion()));
    public static final DeferredHolder<Item,BlockItem> ITEM=ITEMS.register("artisan_golem",()->new GolemBlockItem(BLOCK.get()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ArtisanGolemEntity>> ENTITY=ENTITIES.register("artisan_golem",
        ()->BlockEntityType.Builder.of(ArtisanGolemEntity::new,BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ArtisanGolemMenu>> MENU=MENUS.register("artisan_golem",()->IMenuTypeExtension.create(ArtisanGolemMenu::new));
    private ArtisanGolemContent(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);
        bus.addListener(ArtisanGolemContent::ports);bus.addListener(ArtisanGolemContent::creative);
    }
    private static void ports(RegisterCapabilitiesEvent e){e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,ENTITY.get(),(be,d)->new WorkshopFluidPort(be,be.tank));e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,ENTITY.get(),(be,d)->be.workstationIntake());}
    private static void creative(BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)e.accept(ITEM.get());}
}
