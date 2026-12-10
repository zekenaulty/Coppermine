package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** An enclosed single-fan kiln cooks ordinary furnace recipes without Create's burn-to-nothing outcome. */
final class KilnFanHeat {
    private KilnFanHeat(){}
    // Depot initialization, native countdown through zero, completion. A kiln has one physical charge in flight.
    static int ticks(){return Math.max(1,(int)Math.min(Integer.MAX_VALUE,3L+AllConfigs.server().kinetics.fanProcessingTime.get()));}
    record Job(ResourceLocation recipe,ItemStack output){}
    static Job find(Level level,ItemStack s){
        if(s.isEmpty()||level==null||s.has(DataComponents.BLOCK_ENTITY_DATA)||s.has(DataComponents.CONTAINER_LOOT)
                ||s.has(DataComponents.BUNDLE_CONTENTS)||s.has(FanModuleContent.CARGO.get())||PackedWorkshop.isPacked(s)
                ||s.has(DataComponents.CONTAINER)&&s.get(DataComponents.CONTAINER).nonEmptyItems().iterator().hasNext())return null;
        var input=new SingleRecipeInput(s);
        var rm=level.getRecipeManager();
        RecipeHolder<? extends AbstractCookingRecipe> recipe=rm.getRecipeFor(RecipeType.SMELTING,input,level)
                .filter(AllRecipeTypes.CAN_BE_AUTOMATED).orElse(null);
        if(recipe==null)recipe=rm.getRecipeFor(RecipeType.BLASTING,input,level).filter(AllRecipeTypes.CAN_BE_AUTOMATED).orElse(null);
        if(recipe==null)return null;
        var r=recipe.value();var id=recipe.id();
        var serializer=BuiltInRegistries.RECIPE_SERIALIZER.getKey(r.getSerializer());
        if(!serializer.equals(ResourceLocation.withDefaultNamespace("smelting"))&&!serializer.equals(ResourceLocation.withDefaultNamespace("blasting")))return null;
        var out=r.assemble(input,level.registryAccess());
        if(out.isEmpty()||ItemStack.isSameItem(s,out)||out.getCount()>out.getMaxStackSize())return null;
        return new Job(id,out);
    }
}

