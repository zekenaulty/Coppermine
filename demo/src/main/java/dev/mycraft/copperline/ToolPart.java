package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * What a tool part is, as data: the item data map {@code mycraft:tool_part}
 * ({@code data/<ns>/data_maps/item/tool_part.json}). Any item listed there is a part; a datapack can rebalance the
 * stats or add another mod's metal without code. Stats are copied onto a tool when it is assembled, so a tool keeps
 * the stats it was made with.
 *
 * <ul>
 *   <li><b>head</b>: which tool it makes, its durability, mining speed, attack damage, the tier of blocks it cannot
 *       harvest ({@code incorrect_for}), enchantability, the item that repairs it, and an optional trait.</li>
 *   <li><b>handle</b> and <b>binding</b>: a durability multiplier and an optional trait.</li>
 * </ul>
 */
public record ToolPart(Slot slot,Optional<Kind> tool,String material,int color,int durability,float durabilityMultiplier,
                       float speed,float attack,Optional<TagKey<Block>> incorrectFor,int enchantability,Optional<Item> repair,
                       Optional<Trait> trait){
    public enum Slot implements StringRepresentable{HEAD,HANDLE,BINDING;
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Slot> CODEC=StringRepresentable.fromEnum(Slot::values);}
    /** The tool a head makes. */
    public enum Kind implements StringRepresentable{
        PICKAXE(BlockTags.MINEABLE_WITH_PICKAXE,-2.8f),AXE(BlockTags.MINEABLE_WITH_AXE,-3.1f),HOE(BlockTags.MINEABLE_WITH_HOE,-1f);
        public final TagKey<Block> mines;public final float attackSpeed;
        Kind(TagKey<Block> mines,float attackSpeed){this.mines=mines;this.attackSpeed=attackSpeed;}
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Kind> CODEC=StringRepresentable.fromEnum(Kind::values);}
    /**
     * Distinct behaviour a material brings, beyond its numbers. Each is implemented explicitly where it applies;
     * nothing reads a trait generically.
     */
    public enum Trait implements StringRepresentable{
        /** Bronze: each use has an even chance of costing no durability, for players and golems alike. */
        ENDURING,
        /** Iron: a golem working with it gets a further quarter of its speed. */
        KEEN;
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Trait> CODEC=StringRepresentable.fromEnum(Trait::values);}

    private static final Codec<Integer> COLOR=Codec.STRING.comapFlatMap(s->{
        try{return DataResult.success(Integer.parseInt(s.startsWith("#")?s.substring(1):s,16));}
        catch(NumberFormatException e){return DataResult.error(()->"Not a hex colour: "+s);}
    },c->String.format(Locale.ROOT,"#%06x",c));
    public static final Codec<ToolPart> CODEC=RecordCodecBuilder.create(i->i.group(
        Slot.CODEC.fieldOf("slot").forGetter(ToolPart::slot),
        Kind.CODEC.optionalFieldOf("tool").forGetter(ToolPart::tool),
        Codec.STRING.fieldOf("material").forGetter(ToolPart::material),
        COLOR.optionalFieldOf("color",0xffffff).forGetter(ToolPart::color),
        Codec.INT.optionalFieldOf("durability",0).forGetter(ToolPart::durability),
        Codec.FLOAT.optionalFieldOf("durability_multiplier",1f).forGetter(ToolPart::durabilityMultiplier),
        Codec.FLOAT.optionalFieldOf("speed",1f).forGetter(ToolPart::speed),
        Codec.FLOAT.optionalFieldOf("attack",0f).forGetter(ToolPart::attack),
        TagKey.codec(Registries.BLOCK).optionalFieldOf("incorrect_for").forGetter(ToolPart::incorrectFor),
        Codec.INT.optionalFieldOf("enchantability",0).forGetter(ToolPart::enchantability),
        BuiltInRegistries.ITEM.byNameCodec().optionalFieldOf("repair").forGetter(ToolPart::repair),
        Trait.CODEC.optionalFieldOf("trait").forGetter(ToolPart::trait)
    ).apply(i,ToolPart::new));

    public static final DataMapType<Item,ToolPart> MAP=DataMapType.builder(Copperline.id("tool_part"),Registries.ITEM,CODEC).synced(CODEC,true).build();

    /** The part data for {@code stack}, or null when it is not a tool part. */
    public static ToolPart of(ItemStack stack){return stack.isEmpty()?null:of(stack.getItem());}
    public static ToolPart of(Item item){
        @SuppressWarnings("deprecation") var holder=item.builtInRegistryHolder();
        return holder.getData(MAP);
    }
    public static boolean is(ItemStack stack,Slot slot){var p=of(stack);return p!=null&&p.slot()==slot;}
}
