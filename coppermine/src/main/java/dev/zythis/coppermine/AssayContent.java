package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Assay materials do not join common raw ore, dust, nugget or crushed metal ingredient tags. */
public final class AssayContent {
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final List<DeferredHolder<Item,Item>> MATERIALS=new ArrayList<>();
    private AssayContent(){}
    static void register(IEventBus bus){
        for(String metal:List.of("iron","copper","zinc","gold","tin")){
            MATERIALS.add(material(metal+"_fines","fines"));
            MATERIALS.add(material("washed_"+metal+"_grain","grain"));
            MATERIALS.add(material(metal+"_fines_pile","fines_pile"));
            MATERIALS.add(material("washed_"+metal+"_grain_pile","grain_pile"));
        }
        MATERIALS.add(material("coal_dust","coal_source","coal_wheels","coal_dust"));
        MATERIALS.add(material("redstone_grit","redstone_grit"));
        MATERIALS.add(material("clay_dust","clay_dust"));
        MATERIALS.add(material("quartz_chips","quartz_chips"));
        MATERIALS.add(material("luminous_grit","luminous_grit"));
        for(String name:List.of("lapis_concentrate","carbon_pellet"))MATERIALS.add(material(name,name));
        MATERIALS.add(material("fired_carbon_pellet","fired_carbon_pellet",DIAMOND_FILTER_HINT));
        ITEMS.register(bus);
        bus.addListener(AssayContent::creative);
    }
    /** Owner decision on #399: Create still compacts nine diamonds in an unfiltered basin, so tell players to filter. */
    static final String DIAMOND_FILTER_HINT="diamond_filter";
    static final String DIAMOND_FILTER_KEY="item.coppermine.assay."+DIAMOND_FILTER_HINT;
    static final String DIAMOND_FILTER="Set the basin's output filter to Diamond. Otherwise, a running press can compact nine diamonds into a Diamond Block.";
    private static DeferredHolder<Item,Item> material(String id,String... hints){
        return ITEMS.register(id,()->new Item(new Item.Properties()){
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
                super.appendHoverText(stack,context,lines,flag);
                for(String hint:hints)
                    lines.add((hint.equals(DIAMOND_FILTER_HINT)?Component.translatableWithFallback(DIAMOND_FILTER_KEY,DIAMOND_FILTER)
                            :Component.translatable("item.coppermine.assay."+hint)).withStyle(ChatFormatting.GRAY));
            }
        });
    }
    private static void creative(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.INGREDIENTS)for(var material:MATERIALS)event.accept(material.get());
    }
}
