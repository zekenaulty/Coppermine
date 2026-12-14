package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The Omni-Tool and the Toolmaking Module, explained (their work is not a recipe JEI can draw: repair, investment and
 * added functions all keep the tool's own history). Catalysts and the material and treatment pages are in
 * {@link CopperlineJEI}.
 */
@JeiPlugin
public final class ToolmakingJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("mycraft","toolmaking");}
    @Override public void registerRecipes(IRecipeRegistration r){
        r.addItemStackInfo(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),Component.translatable("item.mycraft.omni_tool.info"));
        r.addItemStackInfo(new ItemStack(ToolmakingContent.MODULE.get()),Component.translatable("item.mycraft.toolmaking_module.info"));
        r.addItemStackInfo(new ItemStack(GridCraftingContent.MODULE.get()),Component.translatable("item.mycraft.mechanical_crafting_module.info"));
        for(var gear:java.util.List.of(EquipmentContent.HELMET,EquipmentContent.CHEST,EquipmentContent.LEGS,EquipmentContent.BOOTS))
            r.addItemStackInfo(new ItemStack(gear.get()),Component.translatable("item.mycraft.clockwork_armor.info"));
        for(var gear:java.util.List.of(EquipmentContent.ANKLET,EquipmentContent.LENS,EquipmentContent.HARNESS))
            r.addItemStackInfo(new ItemStack(gear.get()),Component.translatable("item.mycraft.clockwork_accessories.info"));
        for(var fitting:java.util.List.of(EquipmentContent.PLATE,EquipmentContent.GOVERNOR,EquipmentContent.CAPACITOR,
                EquipmentContent.DAMPER,EquipmentContent.LINING))
            r.addItemStackInfo(new ItemStack(fitting.get()),Component.translatable("item.mycraft.equipment_fittings.info"),
                ((EquipmentContent.Fitting)fitting.get()).description());
    }
}
