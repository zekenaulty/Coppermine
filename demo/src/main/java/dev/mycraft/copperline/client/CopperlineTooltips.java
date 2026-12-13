package dev.mycraft.copperline.client;

import dev.mycraft.copperline.GardenContent;
import dev.mycraft.copperline.GardenPotEntity;
import dev.mycraft.copperline.OmniMaterial;
import dev.mycraft.copperline.OmniTool;
import dev.mycraft.copperline.OmniTreatment;
import dev.mycraft.copperline.PackedContents;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * Tooltip lines that say what an item is for in Copperline: what a material or treatment does for an Omni-Tool,
 * what a packed machine is carrying, and how fast a garden pot grows. The first line of each is short; details wait
 * for Shift so ordinary ingots stay readable.
 */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT)
public final class CopperlineTooltips {
    private CopperlineTooltips(){}
    /** How many kinds of packed stock to name before summing up the rest. */
    static final int PACKED_SHOWN=6;

    @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
        var s=e.getItemStack();
        if(s.isEmpty())return;
        var lines=e.getToolTip();
        if(OmniTool.is(s)){
            if(Screen.hasShiftDown())OmniTool.appendFunctionTips(s,lines);
            else hint(lines,"shift");
            if(Screen.hasControlDown())OmniTool.appendWorkshopTips(s,lines);
            else hint(lines,"control");
            return;
        }
        controls(s,lines);
        material(s,lines);
        treatment(s,lines);
        packed(s,lines,e.getContext().registries());
        pots(s,lines);
    }

    private static void hint(List<Component> lines,String key){
        var hint=Component.translatable("tooltip.mycraft."+key).withStyle(ChatFormatting.DARK_GRAY);
        if(!lines.contains(hint))lines.add(hint);
    }

    private static void controls(ItemStack stack,List<Component> lines){
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(!id.getNamespace().equals("mycraft"))return;
        String path=id.getPath();
        if(List.of("sky_gate","stone_gate","ocean_gate","wilds_home_gate","hub_gate","dungeon_gate").contains(path)){
            if(Screen.hasShiftDown()){
                lines.add(Component.translatable("guide.mycraft.gate.use"));
                lines.add(Component.translatable("guide.mycraft.gate.move"));
            }else hint(lines,"shift");
            return;
        }
        if(path.equals("hearthstone")){
            if(Screen.hasShiftDown())lines.add(Component.translatable("item.mycraft.hearthstone.passage"));
            else hint(lines,"shift");
            return;
        }
        if(!List.of("project_table","advanced_refinery","freight_station","transit_node").contains(path))return;
        String key="tooltip.mycraft."+path;
        if(Screen.hasShiftDown())lines.add(Component.translatable(key+".controls").withStyle(ChatFormatting.GRAY));
        else hint(lines,"shift");
        if(Screen.hasControlDown())lines.add(Component.translatable(key+".ports").withStyle(ChatFormatting.GRAY));
        else hint(lines,"control");
    }

    static void material(ItemStack s,List<Component> lines){
        var m=OmniMaterial.of(s);if(m==null)return;
        var name=Component.translatable("material.mycraft."+m.material()).withStyle(st->st.withColor(m.color()));
        lines.add(Component.translatable("tooltip.mycraft.omni_material",name).withStyle(ChatFormatting.GRAY));
        if(!Screen.hasShiftDown()){lines.add(Component.translatable("tooltip.mycraft.shift").withStyle(ChatFormatting.DARK_GRAY));return;}
        lines.add(Component.translatable("jei.mycraft.omni_tool.invest",m.durability(),Math.round(m.speed()*100),m.enchantability()).withStyle(ChatFormatting.DARK_GRAY));
        m.trait().ifPresent(t->lines.add(Component.translatable("jei.mycraft.omni_tool.trait",OmniMaterial.TRAIT_UNITS,
            Component.translatable("trait.mycraft."+t.getSerializedName()),Component.translatable("trait.mycraft."+t.getSerializedName()+".hint")).withStyle(ChatFormatting.DARK_GRAY)));
        m.core().ifPresent(c->lines.add(Component.translatable("jei.mycraft.omni_tool.core",c.units(),c.miningLevel()).withStyle(ChatFormatting.DARK_GRAY)));
    }

    static void treatment(ItemStack s,List<Component> lines){
        var t=OmniTreatment.of(s);if(t==null)return;
        var name=t.treatment().getSerializedName();
        lines.add(Component.translatable("tooltip.mycraft.omni_treatment",Component.translatable("treatment.mycraft."+name).withStyle(ChatFormatting.LIGHT_PURPLE),
            t.count()).withStyle(ChatFormatting.GRAY));
        if(Screen.hasShiftDown())lines.add(Component.translatable("treatment.mycraft."+name+".hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    static void packed(ItemStack s,List<Component> lines,net.minecraft.core.HolderLookup.Provider regs){
        if(!"mycraft".equals(BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace()))return;
        if(regs==null&&Minecraft.getInstance().level!=null)regs=Minecraft.getInstance().level.registryAccess();
        var stock=PackedContents.of(s,regs);if(stock.isEmpty())return;
        lines.add(Component.translatable("tooltip.mycraft.packed_summary",stock.size()).withStyle(ChatFormatting.GOLD));
        if(!Screen.hasShiftDown()&&!Screen.hasControlDown()){hint(lines,"control");return;}
        int shown=Screen.hasControlDown()?stock.size():Math.min(PACKED_SHOWN,stock.size());
        for(int i=0;i<shown;i++){var it=stock.get(i);
            lines.add(Component.literal("  "+it.getCount()+" × ").append(it.getHoverName()).withStyle(ChatFormatting.GRAY));}
        if(shown<stock.size())lines.add(Component.translatable("tooltip.mycraft.packed_more",stock.size()-shown).withStyle(ChatFormatting.DARK_GRAY));
    }

    static void pots(ItemStack s,List<Component> lines){
        boolean crop=s.is(GardenContent.CROP_POT_ITEM.get()),tree=s.is(GardenContent.TREE_POT_ITEM.get());
        if(!crop&&!tree)return;
        lines.add(Component.translatable(tree?"tooltip.mycraft.tree_pot.rate":"tooltip.mycraft.crop_pot.rate",
            seconds(GardenPotEntity.ripenTicks(tree,1,false)),seconds(GardenPotEntity.ripenTicks(tree,2,false)),
            seconds(GardenPotEntity.ripenTicks(tree,2,true))).withStyle(ChatFormatting.GRAY));
    }
    static String seconds(int ticks){return (ticks+19)/20+" s";}
}
