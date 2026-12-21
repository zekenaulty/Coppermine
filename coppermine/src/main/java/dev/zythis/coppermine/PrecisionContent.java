package dev.zythis.coppermine;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

public final class PrecisionContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    public static final DeferredHolder<Block,PrecisionExtractorBlock> FUNNEL=BLOCKS.register("precision_funnel",()->new PrecisionExtractorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion(),false));
    public static final DeferredHolder<Block,PrecisionExtractorBlock> CHUTE=BLOCKS.register("precision_chute",()->new PrecisionExtractorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).noOcclusion(),true));
    public static final DeferredHolder<Item,PackedWorkshop.WorkshopItem> FUNNEL_ITEM=ITEMS.register("precision_funnel",()->new PackedWorkshop.WorkshopItem(FUNNEL.get(),new Item.Properties()));
    public static final DeferredHolder<Item,PackedWorkshop.WorkshopItem> CHUTE_ITEM=ITEMS.register("precision_chute",()->new PackedWorkshop.WorkshopItem(CHUTE.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<PrecisionExtractorEntity>> ENTITY=ENTITIES.register("precision_extractor",()->BlockEntityType.Builder.of(PrecisionExtractorEntity::new,FUNNEL.get(),CHUTE.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<PrecisionMenu>> MENU=MENUS.register("precision_extractor",()->IMenuTypeExtension.create(PrecisionMenu::new));
    static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MENUS.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e)->e.registrar("1").playToServer(PrecisionGhostPayload.TYPE,PrecisionGhostPayload.CODEC,PrecisionGhostPayload::handle));
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){e.accept(FUNNEL_ITEM.get());e.accept(CHUTE_ITEM.get());}});
    }
}
