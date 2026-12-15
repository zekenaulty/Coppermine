package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Both the operating server and JEI use this exact recipe. The installed mesh is a reusable tool. */
public record SiftingRecipe(Item input, Item mesh, List<Drop> results) implements Recipe<SiftingRecipe.Input> {
    /** A full inherited screen fits both JEI pages and the quarry's persisted product queue. */
    public static final int MAX_RESULTS=16;
    public SiftingRecipe { results=List.copyOf(results); }
    public record Drop(Item item, int count, int chance) {
        static final Codec<Drop> CODEC=RecordCodecBuilder.<Drop>create(i->i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Drop::item),
                Codec.intRange(1,64).optionalFieldOf("count",1).forGetter(Drop::count),
                Codec.intRange(1,100).optionalFieldOf("chance_percent",100).forGetter(Drop::chance)
        ).apply(i,Drop::new)).validate(drop -> drop.item == net.minecraft.world.item.Items.AIR || drop.count>drop.item.getDefaultMaxStackSize()
                ? DataResult.error(()->"Invalid refinery result or stack count") : DataResult.success(drop));
        public ItemStack stack(){return new ItemStack(item,count);}
    }
    public record Input(ItemStack feed,ItemStack tool) implements RecipeInput {
        public ItemStack getItem(int i){return switch(i){case 0->feed;case 1->tool;default->throw new IndexOutOfBoundsException(i);};}
        public int size(){return 2;}
    }
    public static Optional<RecipeHolder<SiftingRecipe>> find(Level level,ItemStack feed,ItemStack mesh){
        return level.getRecipeManager().getRecipeFor(IntegrationContent.SIFTING.get(),new Input(feed,mesh),level);
    }
    public String definitionKey(){
        StringBuilder key=new StringBuilder().append(BuiltInRegistries.ITEM.getKey(input)).append('/').append(BuiltInRegistries.ITEM.getKey(mesh));
        for(Drop d:results)key.append('|').append(BuiltInRegistries.ITEM.getKey(d.item)).append('*').append(d.count).append('@').append(d.chance);
        return key.toString();
    }
    public List<ItemStack> roll(RandomSource rng){
        List<ItemStack> earned=new ArrayList<>(results.size());
        for(Drop drop:results)if(drop.chance==100||rng.nextInt(100)<drop.chance)earned.add(drop.stack());
        return earned;
    }
    public boolean matches(Input in, Level level){return in.feed.is(input)&&in.tool.is(mesh);}
    public ItemStack assemble(Input in, HolderLookup.Provider registries){return getResultItem(registries);}
    public ItemStack getResultItem(HolderLookup.Provider registries){return results.getFirst().stack();}
    public boolean canCraftInDimensions(int w,int h){return false;}
    public boolean isSpecial(){return true;}
    public RecipeType<?> getType(){return IntegrationContent.SIFTING.get();}
    public RecipeSerializer<?> getSerializer(){return IntegrationContent.SIFTING_SERIALIZER.get();}
    static final class Serializer implements RecipeSerializer<SiftingRecipe>{
        private static final MapCodec<SiftingRecipe> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("input").forGetter(SiftingRecipe::input),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("mesh").forGetter(SiftingRecipe::mesh),
            Drop.CODEC.listOf(1,MAX_RESULTS).fieldOf("results").forGetter(SiftingRecipe::results)
        ).apply(i,SiftingRecipe::new));
        public MapCodec<SiftingRecipe> codec(){return CODEC;}
        public StreamCodec<RegistryFriendlyByteBuf,SiftingRecipe> streamCodec(){return ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());}
    }
}
