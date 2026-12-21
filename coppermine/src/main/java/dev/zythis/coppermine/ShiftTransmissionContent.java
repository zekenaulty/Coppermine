package dev.zythis.coppermine;

import java.util.List;
import com.simibubi.create.api.stress.BlockStressValues;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

public final class ShiftTransmissionContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    public static final DeferredHolder<Block,ShiftTransmissionBlock> INVERTED=part("inverted_gearshift",false,true);
    public static final DeferredHolder<Block,ShiftTransmissionBlock> GEARBOX=part("gearshift_gearbox",true,false);
    public static final DeferredHolder<Block,ShiftTransmissionBlock> INVERTED_GEARBOX=part("inverted_gearshift_gearbox",true,true);
    public static final DeferredHolder<Block,ShiftTransmissionBlock> OMNI=part("omni_gearbox",true,false,true,false);
    public static final DeferredHolder<Block,ShiftTransmissionBlock> OMNI_SHIFT=part("omni_gearshift_gearbox",true,false,true,true);
    public static final DeferredHolder<Item,VerticalShiftGearboxItem> VERTICAL_GEARBOX=ITEMS.register("vertical_gearshift_gearbox",
        ()->new VerticalShiftGearboxItem(GEARBOX.get(),new Item.Properties(),"vertical_gearshift_gearbox"));
    public static final DeferredHolder<Item,VerticalShiftGearboxItem> VERTICAL_INVERTED_GEARBOX=ITEMS.register("vertical_inverted_gearshift_gearbox",
        ()->new VerticalShiftGearboxItem(INVERTED_GEARBOX.get(),new Item.Properties(),"vertical_inverted_gearshift_gearbox"));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ShiftTransmissionEntity>> ENTITY=
        ENTITIES.register("shift_transmission",()->BlockEntityType.Builder.of(ShiftTransmissionEntity::new,INVERTED.get(),GEARBOX.get(),INVERTED_GEARBOX.get(),OMNI.get(),OMNI_SHIFT.get()).build(null));
    private static DeferredHolder<Block,ShiftTransmissionBlock> part(String id,boolean box,boolean inverted){
        return part(id,box,inverted,false,true);
    }
    private static DeferredHolder<Block,ShiftTransmissionBlock> part(String id,boolean box,boolean inverted,boolean omni,boolean shifting){
        var b=BLOCKS.register(id,()->new ShiftTransmissionBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.ANDESITE).strength(2).noOcclusion(),box,inverted,omni,shifting));
        ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties()){
            @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
                super.appendHoverText(s,c,lines,f);
                lines.add(Component.translatable("block.coppermine."+id+".hint").withStyle(ChatFormatting.GRAY));
                if(box)lines.add(Component.translatable(omni?"block.coppermine.omni_gearbox.ports":"block.coppermine.gearshift_gearbox.ports").withStyle(ChatFormatting.AQUA));
            }
        });
        return b;
    }
    static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){e.accept(INVERTED.get());e.accept(GEARBOX.get());e.accept(INVERTED_GEARBOX.get());e.accept(VERTICAL_GEARBOX.get());e.accept(VERTICAL_INVERTED_GEARBOX.get());e.accept(OMNI.get());e.accept(OMNI_SHIFT.get());}});
        bus.addListener((FMLCommonSetupEvent e)->e.enqueueWork(()->{
            for(var b:List.of(INVERTED.get(),GEARBOX.get(),INVERTED_GEARBOX.get(),OMNI.get(),OMNI_SHIFT.get()))BlockStressValues.IMPACTS.register(b,()->0.0);
        }));
    }
}
