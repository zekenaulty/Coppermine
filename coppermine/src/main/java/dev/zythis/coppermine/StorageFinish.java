package dev.zythis.coppermine;

import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

/**
 * The metal a Copper, Iron or Gold chest, barrel or kit was made from when that is not the tier's anchor metal (#426):
 * a ring of eight bronze ingots makes a bronze-trimmed Iron chest. Anchor-metal and mixed rings record nothing, so they
 * keep the tier's own look and still stack together. Capacity, costs and automation never depend on it.
 */
public enum StorageFinish implements StringRepresentable {
    ZINC(StorageTier.COPPER, 0xB4C7C4), TIN(StorageTier.COPPER, 0xCDD3DA),
    BRONZE(StorageTier.IRON, 0xC98A3E), BRASS(StorageTier.IRON, 0xE6C25A),
    ROSE_GOLD(StorageTier.GOLD, 0xE9A08C), STEEL(StorageTier.GOLD, 0x8E979E);

    public static final StringRepresentable.EnumCodec<StorageFinish> CODEC = StringRepresentable.fromEnum(StorageFinish::values);
    public static final StreamCodec<ByteBuf, StorageFinish> STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> values()[i], StorageFinish::ordinal);

    private final StorageTier tier;
    private final int color;
    private final TagKey<Item> ingots;

    StorageFinish(StorageTier tier, int color) {
        this.tier = tier;
        this.color = color;
        ingots = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ingots/" + id()));
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    @Override public String getSerializedName() { return id(); }
    public StorageTier tier() { return tier; }
    public int color() { return color; }
    public Component displayName() { return Component.translatable("storage_finish.coppermine." + id()); }

    /** The finish an ingot gives a tier, or null for the anchor metal and anything else. */
    public static StorageFinish of(StorageTier tier, ItemStack ingot) {
        for (var finish : values()) if (finish.tier == tier && ingot.is(finish.ingots)) return finish;
        return null;
    }

    /**
     * The finish of a crafted ring: every slot but the centre holds the same item and that item is one of the tier's
     * other metals. Mixed rings and anchor rings give null.
     */
    public static StorageFinish ofRing(StorageTier tier, CraftingInput input) {
        if (input.width() != 3 || input.height() != 3) return null;
        ItemStack first = input.getItem(0);
        for (int i = 0; i < 9; i++) {
            if (i == 4) continue;
            var stack = input.getItem(i);
            if (stack.isEmpty() || !stack.is(first.getItem())) return null;
        }
        return of(tier, first);
    }

    /** Only a finish of this tier counts; anything else falls back to the tier's own look. */
    public static StorageFinish forTier(StorageTier tier, StorageFinish finish) {
        return finish != null && finish.tier == tier ? finish : null;
    }

    /** The trim colour: the finish when it belongs to this tier, else the tier's anchor colour. */
    public static int color(StorageTier tier, StorageFinish finish) {
        var own = forTier(tier, finish);
        return own != null ? own.color : tier.color();
    }
}
