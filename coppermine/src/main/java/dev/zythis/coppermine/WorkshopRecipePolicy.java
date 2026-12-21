package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/** Reloadable preferences apply to automatic routes. An explicitly selected recipe stays selectable. */
public record WorkshopRecipePolicy(List<ResourceLocation> recipes, List<ResourceLocation> types, boolean waitForPreferred) {
    public static final Codec<WorkshopRecipePolicy> CODEC=RecordCodecBuilder.create(i->i.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("recipes",List.of()).forGetter(WorkshopRecipePolicy::recipes),
            ResourceLocation.CODEC.listOf().optionalFieldOf("types",List.of()).forGetter(WorkshopRecipePolicy::types),
            Codec.BOOL.optionalFieldOf("wait_for_preferred",true).forGetter(WorkshopRecipePolicy::waitForPreferred)
    ).apply(i,WorkshopRecipePolicy::new));
    public static final DataMapType<Item,WorkshopRecipePolicy> MAP=DataMapType
            .builder(Copperline.id("workshop_recipe_policy"),Registries.ITEM,CODEC).synced(CODEC,true).build();
    private static final WorkshopRecipePolicy DEFAULT=new WorkshopRecipePolicy(List.of(),List.of(),false);
    @SuppressWarnings("deprecation")
    static WorkshopRecipePolicy of(ItemStack target) {
        var policy=target.getItem().builtInRegistryHolder().getData(MAP);
        return policy==null?DEFAULT:policy;
    }
    static int priority(Level level, ResourceLocation id, ItemStack target) {
        var policy=of(target);
        int recipe=policy.recipes.indexOf(id);
        if(recipe>=0)return recipe;
        var holder=level.getRecipeManager().byKey(id).orElse(null);
        var type=holder==null?null:BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
        int rank=type==null?-1:policy.types.indexOf(type);
        if(rank>=0)return policy.recipes.size()+rank;
        // A one-slot unpack otherwise wins the planner's "fewest inputs" tie-break for every compressed tier.
        // Prefer making the requested item from raw supplies. Keep unpacking as a payable fallback or manual choice.
        boolean unpack=id.getNamespace().equals("coppermine")&&id.getPath().startsWith("compression/unpack/");
        return policy.recipes.size()+policy.types.size()+(unpack?1:0);
    }
    static boolean consumesGoal(WorkshopPlanner.Producer producer,ItemStack goal) {
        return !goal.isEmpty() && producer.inputs().stream().anyMatch(in->in.test(goal));
    }
}
