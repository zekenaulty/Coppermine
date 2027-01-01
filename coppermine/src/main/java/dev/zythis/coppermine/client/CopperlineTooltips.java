package dev.zythis.coppermine.client;

import dev.zythis.coppermine.EquipmentContent;
import dev.zythis.coppermine.EquipmentGuide;
import dev.zythis.coppermine.EquipmentProgress;
import dev.zythis.coppermine.OmniAttachments;
import dev.zythis.coppermine.OmniMaintenance;
import dev.zythis.coppermine.PistolProgression;
import dev.zythis.coppermine.ToolmakingContent;
import dev.zythis.coppermine.GardenContent;
import dev.zythis.coppermine.GardenPotEntity;
import dev.zythis.coppermine.OmniTool;
import dev.zythis.coppermine.OmniTreatment;
import dev.zythis.coppermine.PackedContents;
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
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT)
public final class CopperlineTooltips {
    private CopperlineTooltips(){}
    /** How many kinds of packed stock to name before summing up the rest. */
    static final int PACKED_SHOWN=6;

    @SubscribeEvent public static void tooltip(ItemTooltipEvent e){
        var s=e.getItemStack();
        if(s.isEmpty())return;
        var lines=e.getToolTip();
        if(OmniTool.is(s)){
            if(Screen.hasControlDown())OmniTool.appendWorkshopTips(s,lines);
            else if(Screen.hasShiftDown()){
                OmniTool.appendFunctionTips(s,lines);
                recipe(s,lines);
            }else lines.add(Component.literal("Shift • Functions and crafting   Ctrl • Metal history").withStyle(ChatFormatting.GRAY));
            return;
        }
        if(EquipmentProgress.is(s)||PistolProgression.is(s)){
            if(Screen.hasControlDown())EquipmentGuide.history(s,lines);
            else lines.add(Component.literal("Ctrl • Metal history   Shift • Crafting").withStyle(ChatFormatting.DARK_GRAY));
            if(Screen.hasShiftDown())recipe(s,lines);
            return;
        }
        var function=EquipmentGuide.functionFitting(s);
        if(!function.isEmpty()){
            lines.add(Component.literal("Omni-Tool • "+function).withStyle(ChatFormatting.GRAY));
            if(Screen.hasShiftDown()){
                lines.add(Component.literal("Project Table → Equipment • 1 item • No slot"));
                recipe(s,lines);
            }else hint(lines,"shift");
        }
        var attachment=OmniAttachments.kindOf(s);
        if(attachment!=null)lines.add(Component.literal("Omni-Tool • Equipment • 1 utility fitting, no slot").withStyle(ChatFormatting.GRAY));
        if(s.is(ToolmakingContent.MODULE.get())||s.getItem() instanceof EquipmentContent.Fitting||s.getItem() instanceof EquipmentContent.BatteryItem
                ||PistolProgression.fittingFor(s)!=null||OmniMaintenance.isFitting(s)||attachment!=null){
            if(Screen.hasShiftDown())recipe(s,lines);
            else hint(lines,"shift");
        }
        workshopRoute(s,lines);
        controls(s,lines);
        material(s,lines);
        treatment(s,lines);
        packed(s,lines,e.getContext().registries());
        pots(s,lines);
    }

    private static void workshopRoute(ItemStack stack, List<Component> lines) {
        String item = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String step = switch (item) {
            case "create:precision_mechanism" -> "One optional route to this part.";
            case "create:mechanical_arm" -> "Needs a Precision Mechanism.";
            case "coppermine:mechanical_assembly_golem" -> "Its Arm needs a Precision Mechanism.";
            case "coppermine:artisan_golem" -> "The Assembly Golem’s Arm needs a Precision Mechanism.";
            default -> null;
        };
        if (step == null) return;
        lines.add(Component.literal(Screen.hasShiftDown() ? "Pressing House II" : "Pressing House II · Shift").withStyle(ChatFormatting.GOLD));
        if (!Screen.hasShiftDown()) return;
        lines.add(Component.literal(step).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Finish II. Open Workshop → Clockmaker.").withStyle(ChatFormatting.GRAY));
        if (!item.equals("create:precision_mechanism")) return;
        lines.add(Component.literal("1 Golden Sheet, 5 of each cog").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("size and 5 Iron Nuggets per try.").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Salvage is possible.").withStyle(ChatFormatting.GRAY));
    }

    private static void hint(List<Component> lines,String key){
        var hint=Component.translatable("tooltip.coppermine."+key).withStyle(ChatFormatting.DARK_GRAY);
        if(!lines.contains(hint))lines.add(hint);
    }

    private static void controls(ItemStack stack,List<Component> lines){
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(!id.getNamespace().equals("coppermine"))return;
        String path=id.getPath();
        if(List.of("sky_gate","stone_gate","ocean_gate","wilds_home_gate","hub_gate","dungeon_gate").contains(path)){
            if(Screen.hasShiftDown()){
                lines.add(Component.translatable("guide.coppermine.gate.use"));
                lines.add(Component.translatable("guide.coppermine.gate.move"));
            }else hint(lines,"shift");
            return;
        }
        if(path.equals("hearthstone")){
            if(Screen.hasShiftDown())lines.add(Component.translatable("item.coppermine.hearthstone.passage"));
            else hint(lines,"shift");
            return;
        }
        if(!List.of("project_table","advanced_refinery","freight_station","transit_node").contains(path))return;
        String key="tooltip.coppermine."+path;
        if(Screen.hasShiftDown())lines.add(Component.translatable(key+".controls").withStyle(ChatFormatting.GRAY));
        else hint(lines,"shift");
        if(Screen.hasControlDown())lines.add(Component.translatable(key+".ports").withStyle(ChatFormatting.GRAY));
        else hint(lines,"control");
    }

    /** Read the active recipe, including replacements from a pack. Keep normal hover short. */
    private static void recipe(ItemStack stack,List<Component> lines){
        var level=Minecraft.getInstance().level;
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(level==null)return;
        var holder=level.getRecipeManager().byKey(id).orElse(null);
        if(holder==null||!(holder.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe recipe)
                ||!recipe.getResultItem(level.registryAccess()).is(stack.getItem())){
            lines.add(Component.literal("See JEI for recipes and sources.").withStyle(ChatFormatting.GRAY));
            return;
        }
        var counts=new java.util.LinkedHashMap<String,Integer>();
        for(var ingredient:recipe.getIngredients()){
            var choices=ingredient.getItems();
            if(choices.length>0)counts.merge(choices[0].getHoverName().getString(),1,Integer::sum);
        }
        lines.add(Component.literal("Crafting grid • See JEI for layout and alternatives").withStyle(ChatFormatting.GOLD));
        var parts=counts.entrySet().stream().map(e->e.getValue()+" × "+e.getKey()).toList();
        for(int i=0;i<parts.size();i+=2)lines.add(Component.literal(String.join(" • ",parts.subList(i,Math.min(i+2,parts.size())))).withStyle(ChatFormatting.GRAY));
    }

    static void material(ItemStack s,List<Component> lines){
        boolean details=Screen.hasShiftDown();
        var info=EquipmentGuide.materialHover(s,details);
        if(info.isEmpty())return;
        lines.addAll(info);
        if(!details)hint(lines,"shift");
    }

    static void treatment(ItemStack s,List<Component> lines){
        var t=OmniTreatment.of(s);if(t==null)return;
        boolean pistol=PistolProgression.pistolTreatment(t.treatment());
        lines.add(Component.literal(pistol?"Fits Omni-Tool and Clockwork Flintlock":"Fits Omni-Tool").withStyle(ChatFormatting.LIGHT_PURPLE));
        if(!Screen.hasShiftDown()){hint(lines,"shift");return;}
        var info=EquipmentGuide.treatment(s,false);
        for(var line:info)if(lines.stream().noneMatch(l->l.getString().equals(line.getString())))lines.add(line.copy().withStyle(ChatFormatting.GRAY));
        if(pistol)for(var line:EquipmentGuide.treatment(s,true).subList(2,4))lines.add(line.copy().withStyle(ChatFormatting.AQUA));
        String source=switch(t.treatment()){
            case HASTE->"Mine redstone ore or craft blocks from 9 dust.";
            case REINFORCED->"Crush obsidian in Crushing Wheels.";
            case HONED->"Polish rose quartz with sand paper.";
            case SEARING->"Spout lava onto a Blaze Cake Base.";
            case GATHERING->s.is(net.minecraft.world.item.Items.HOPPER)?"Craft 5 iron ingots around a chest.":"Craft an iron ingot between two iron sheets.";

            default->"";
        };
        if(source.isEmpty())recipe(s,lines);
        else lines.add(Component.literal(source).withStyle(ChatFormatting.GOLD));
    }

    static void packed(ItemStack s,List<Component> lines,net.minecraft.core.HolderLookup.Provider regs){
        if(!"coppermine".equals(BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace()))return;
        if(regs==null&&Minecraft.getInstance().level!=null)regs=Minecraft.getInstance().level.registryAccess();
        var stock=PackedContents.of(s,regs);if(stock.isEmpty())return;
        lines.add(Component.translatable("tooltip.coppermine.packed_summary",stock.size()).withStyle(ChatFormatting.GOLD));
        if(!Screen.hasShiftDown()&&!Screen.hasControlDown()){hint(lines,"control");return;}
        int shown=Screen.hasControlDown()?stock.size():Math.min(PACKED_SHOWN,stock.size());
        for(int i=0;i<shown;i++){var it=stock.get(i);
            lines.add(Component.literal("  "+it.getCount()+" × ").append(it.getHoverName()).withStyle(ChatFormatting.GRAY));}
        if(shown<stock.size())lines.add(Component.translatable("tooltip.coppermine.packed_more",stock.size()-shown).withStyle(ChatFormatting.DARK_GRAY));
    }

    static void pots(ItemStack s,List<Component> lines){
        boolean crop=s.is(GardenContent.CROP_POT_ITEM.get()),tree=s.is(GardenContent.TREE_POT_ITEM.get());
        if(!crop&&!tree)return;
        lines.add(Component.translatable(tree?"tooltip.coppermine.tree_pot.rate":"tooltip.coppermine.crop_pot.rate",
            seconds(GardenPotEntity.ripenTicks(tree,1,false)),seconds(GardenPotEntity.ripenTicks(tree,2,false)),
            seconds(GardenPotEntity.ripenTicks(tree,2,true))).withStyle(ChatFormatting.GRAY));
    }
    static String seconds(int ticks){return (ticks+19)/20+" s";}
}
