package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * A Copper, Iron or Gold chest, barrel or kit ring (#426). It matches exactly like the shaped recipe it wraps; only
 * the crafted item changes, gaining the ring's {@link StorageFinish} when all eight ingots are one non-anchor metal.
 * Crafting tables, crafters and Create's mechanical crafters all call {@link #assemble}, so they agree.
 */
public final class TieredStorageRecipe extends ShapedRecipe {
    public static final MapCodec<TieredStorageRecipe> CODEC = ShapedRecipe.Serializer.CODEC.xmap(TieredStorageRecipe::new, r -> r);
    public static final StreamCodec<RegistryFriendlyByteBuf, TieredStorageRecipe> STREAM_CODEC =
            ShapedRecipe.Serializer.STREAM_CODEC.map(TieredStorageRecipe::new, r -> r);
    public static final RecipeSerializer<TieredStorageRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override public MapCodec<TieredStorageRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, TieredStorageRecipe> streamCodec() { return STREAM_CODEC; }
    };

    private TieredStorageRecipe(ShapedRecipe shaped) {
        super(shaped.getGroup(), shaped.category(), shaped.pattern, shaped.getResultItem(null), shaped.showNotification());
    }

    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack made = super.assemble(input, registries);
        var tier = TieredStorageContent.tierOf(made);
        var finish = tier == null ? null : StorageFinish.ofRing(tier, input);
        if (finish != null) made.set(TieredStorageContent.FINISH.get(), finish);
        return made;
    }

    @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }
}
