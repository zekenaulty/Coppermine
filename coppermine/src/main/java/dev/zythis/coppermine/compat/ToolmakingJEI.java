package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.*;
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
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","toolmaking");}
    @Override public void registerRecipes(IRecipeRegistration r){
        r.addItemStackInfo(java.util.List.of(new ItemStack(BeltContent.BELT.get()),new ItemStack(FoldstoneContent.FITTING.get())),
                Component.translatable("item.coppermine.foldstone_fitting.info"));
        r.addItemStackInfo(new ItemStack(BeltContent.RECLAMATION.get()),Component.translatable("item.coppermine.reclamation_module.info"));
        r.addItemStackInfo(new ItemStack(BeltContent.COUPLER.get()),Component.translatable("item.coppermine.solar_coupler.info"));
        r.addItemStackInfo(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),Component.translatable("item.coppermine.omni_tool.info"));
        r.addItemStackInfo(new ItemStack(FlintlockContent.PISTOL.get()),Component.translatable("item.coppermine.flintlock_pistol.info"));
        r.addItemStackInfo(new ItemStack(FlintlockContent.SHOTGUN.get()),Component.translatable("item.coppermine.clockwork_shotgun.info"));
        var metalRounds=new java.util.ArrayList<ItemStack>();var specialRounds=new java.util.ArrayList<ItemStack>();
        for(var round:FlintlockRound.values()){
            if(round.laser())continue;
            (round.special()?specialRounds:metalRounds).add(round.stack());
        }
        r.addItemStackInfo(metalRounds,Component.translatable("item.coppermine.flintlock_cartridge.info"));
        r.addItemStackInfo(specialRounds,Component.translatable("item.coppermine.special_cartridges.info"));
        r.addItemStackInfo(FlintlockRound.SOLAR.stack(),Component.translatable("item.coppermine.solar_charge.info"));
        for(var fitting:FlintlockContent.FITTINGS)
            r.addItemStackInfo(new ItemStack(fitting.get()),Component.translatable(fitting.get().getDescriptionId()+".info"));
        for(var bow:java.util.List.of(net.minecraft.world.item.Items.BOW,net.minecraft.world.item.Items.CROSSBOW))
            r.addItemStackInfo(new ItemStack(bow),Component.translatable("skill.coppermine.marksmanship.info"));
        r.addItemStackInfo(new ItemStack(ToolmakingContent.MODULE.get()),Component.translatable("item.coppermine.toolmaking_module.info"));
        r.addItemStackInfo(new ItemStack(GridCraftingContent.MODULE.get()),Component.translatable("item.coppermine.mechanical_crafting_module.info"));
        for(var gear:java.util.List.of(EquipmentContent.HELMET,EquipmentContent.CHEST,EquipmentContent.LEGS,EquipmentContent.BOOTS))
            r.addItemStackInfo(new ItemStack(gear.get()),Component.translatable("item.coppermine.clockwork_armor.info"));
        for(var gear:java.util.List.of(EquipmentContent.ANKLET,EquipmentContent.LENS,EquipmentContent.HARNESS))
            r.addItemStackInfo(new ItemStack(gear.get()),Component.translatable("item.coppermine.clockwork_accessories.info"));
        for(var fitting:java.util.List.of(EquipmentContent.PLATE,EquipmentContent.GOVERNOR,EquipmentContent.CAPACITOR,
                EquipmentContent.DAMPER,EquipmentContent.LINING))
            r.addItemStackInfo(new ItemStack(fitting.get()),Component.translatable("item.coppermine.equipment_fittings.info"),
                ((EquipmentContent.Fitting)fitting.get()).description());
    }
}
