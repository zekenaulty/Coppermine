package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class FanModuleContent {
    private FanModuleContent(){}
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<DataComponentType<?>> PARTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,"coppermine");
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<CustomData>> CARGO=PARTS.register("fan_module_contents",
        ()->DataComponentType.<CustomData>builder().persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC).build());
    private static BlockBehaviour.Properties housing(){return BlockBehaviour.Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(3).noOcclusion();}
    public static final DeferredHolder<Block,HydraulicWashingChamberBlock> WASHING_CHAMBER=BLOCKS.register("hydraulic_washing_chamber",()->new HydraulicWashingChamberBlock(housing()));
    public static final DeferredHolder<Block,ThermalExchangeBlock> THERMAL_EXCHANGER=BLOCKS.register("thermal_exchanger",()->new ThermalExchangeBlock(housing().lightLevel(s->s.getValue(FanModuleBlock.ACTIVE)?11:0)));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<HydraulicWashingChamberEntity>> WASHING_ENTITY=ENTITIES.register("hydraulic_washing_chamber",()->BlockEntityType.Builder.of(HydraulicWashingChamberEntity::new,WASHING_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ThermalExchangeEntity>> THERMAL_ENTITY=ENTITIES.register("thermal_exchanger",()->BlockEntityType.Builder.of(ThermalExchangeEntity::new,THERMAL_EXCHANGER.get()).build(null));
    static{
        for(var b:List.of(WASHING_CHAMBER,THERMAL_EXCHANGER))ITEMS.register(b.getId().getPath(),()->new BlockItem(b.get(),new Item.Properties()){
            @Override public int getMaxStackSize(ItemStack s){return s.has(CARGO.get())?1:super.getMaxStackSize(s);}
            @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
                super.appendHoverText(s,c,lines,f);lines.add(Component.translatable("item.coppermine."+b.getId().getPath()+".hint"));
                if(s.has(CARGO.get()))lines.add(Component.translatable("item.coppermine.workshop.packed"));
            }
        });
    }
    public static void register(IEventBus bus){PARTS.register(bus);BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);bus.addListener(FanModuleContent::ports);bus.addListener(FanModuleContent::tab);}
    private static void tab(BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){e.accept(WASHING_CHAMBER.get());e.accept(THERMAL_EXCHANGER.get());}}
    private static void ports(RegisterCapabilitiesEvent e){
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,WASHING_ENTITY.get(),(be,d)->be.fluidPort(d));
        e.registerBlockEntity(Capabilities.FluidHandler.BLOCK,THERMAL_ENTITY.get(),(be,d)->be.fluidPort(d));
        e.registerBlockEntity(Capabilities.ItemHandler.BLOCK,WASHING_ENTITY.get(),(be,d)->be.itemPort(d));
    }
}
