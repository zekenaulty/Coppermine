package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Native shaped crafting with charged constituents and source components retained on the manufactured item. */
public final class EquipmentAssemblyRecipe extends ShapedRecipe {
    private EquipmentAssemblyRecipe(ShapedRecipe shape){
        super(shape.getGroup(),shape.category(),shape.pattern,shape.getResultItem(null),shape.showNotification());
    }
    @Override public boolean matches(CraftingInput input,Level level){return super.matches(input,level)&&!assemble(input,level.registryAccess()).isEmpty();}
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries){
        var result=super.assemble(input,registries);
        var sources=input.items().stream().filter(s->s.is(ChopperContent.ITEM.get())||s.getItem() instanceof EquipmentContent.BatteryItem).toList();
        if(sources.isEmpty())return ItemStack.EMPTY;
        var primary=sources.stream().filter(s->s.is(ChopperContent.ITEM.get())).findFirst().orElse(sources.getFirst());
        result=primary.transmuteCopy(result.getItem(),1);
        long charge=sources.stream().mapToLong(DriveBattery::charge).sum();
        if(charge>DriveBattery.capacity(result))return ItemStack.EMPTY;
        var lineage=new ListTag();
        for(var source:sources)lineage.add(source.save(registries));
        var data=DriveBattery.data(result);data.put("IntegratedParts",lineage);
        result.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(data));
        DriveBattery.set(result,(int)charge);
        if(EquipmentProgress.is(result))EquipmentProgress.identity(result);
        return result;
    }
    @Override public RecipeSerializer<?> getSerializer(){return EquipmentContent.ASSEMBLY.get();}
    public static final class Serializer implements RecipeSerializer<EquipmentAssemblyRecipe>{
        private static final MapCodec<EquipmentAssemblyRecipe> CODEC=ShapedRecipe.Serializer.CODEC.xmap(EquipmentAssemblyRecipe::new,r->r);
        private static final StreamCodec<RegistryFriendlyByteBuf,EquipmentAssemblyRecipe> STREAM=ShapedRecipe.Serializer.STREAM_CODEC.map(EquipmentAssemblyRecipe::new,r->r);
        public MapCodec<EquipmentAssemblyRecipe> codec(){return CODEC;}
        public StreamCodec<RegistryFriendlyByteBuf,EquipmentAssemblyRecipe> streamCodec(){return STREAM;}
    }
}
