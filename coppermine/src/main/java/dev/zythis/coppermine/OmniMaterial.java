package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * Material effects shared by the Omni-Tool, Clockwork Armor and Clockwork Flintlock: the item data map {@code coppermine:omni_material}
 * ({@code data/<ns>/data_maps/item/omni_material.json}). Any item listed there can be invested in a tool at a
 * Toolmaking Module; a datapack can rebalance a material or add another mod's metal without code.
 *
 * <ul>
 *   <li>Every unit invested adds {@code durability}, {@code speed} and {@code enchantability}, each unit of the same
 *       material a little less than the last (see {@link CopperlineConfig#investFalloff}).</li>
 *   <li>A {@code trait} comes with the material once {@link #TRAIT_UNITS} of it are invested.</li>
 *   <li>A material with a {@code core} can become the tool's core once {@code core.units} are invested and the tool's
 *       mining level has reached {@code core.mining_level}. The core sets the harvest tier, the base stats, and the
 *       material that repairs the tool.</li>
 * </ul>
 */
public record OmniMaterial(String material,int color,int durability,float speed,int enchantability,float damage,float armor,float toughness,Optional<Trait> trait,Optional<Core> core){
    /** Units of one material that bring its trait. */
    public static final int TRAIT_UNITS=4;

    /** Distinct behaviour a material brings beyond its numbers. Each is implemented where it applies. */
    public enum Trait implements StringRepresentable{
        /** Bronze: a further fifth of all wear is shrugged off, for players and golems alike. */
        ENDURING,
        /** Iron: a golem working with the tool gets a further quarter of its speed. */
        KEEN,
        /** Rose gold: the tool learns a quarter faster from all its work. */
        ATTUNED;
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Trait> CODEC=StringRepresentable.fromEnum(Trait::values);
    }
    /**
     * A material the tool can be built around. {@code tier} orders cores: a tool is only ever reforged to a core of
     * the same tier or higher.
     */
    public record Core(int tier,TagKey<Block> incorrectFor,int durability,float speed,float attack,int enchantability,int units,int miningLevel){
        public static final Codec<Core> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.INT.fieldOf("tier").forGetter(Core::tier),
            TagKey.codec(Registries.BLOCK).fieldOf("incorrect_for").forGetter(Core::incorrectFor),
            Codec.INT.fieldOf("durability").forGetter(Core::durability),
            Codec.FLOAT.fieldOf("speed").forGetter(Core::speed),
            Codec.FLOAT.optionalFieldOf("attack",2f).forGetter(Core::attack),
            Codec.INT.optionalFieldOf("enchantability",10).forGetter(Core::enchantability),
            Codec.INT.optionalFieldOf("units",4).forGetter(Core::units),
            Codec.INT.optionalFieldOf("mining_level",0).forGetter(Core::miningLevel)
        ).apply(i,Core::new));
    }

    private static final Codec<Integer> COLOR=Codec.STRING.comapFlatMap(s->{
        try{return DataResult.success(Integer.parseInt(s.startsWith("#")?s.substring(1):s,16));}
        catch(NumberFormatException e){return DataResult.error(()->"Not a hex colour: "+s);}
    },c->String.format(Locale.ROOT,"#%06x",c));
    public static final Codec<OmniMaterial> CODEC=RecordCodecBuilder.create(i->i.group(
        Codec.STRING.fieldOf("material").forGetter(OmniMaterial::material),
        COLOR.optionalFieldOf("color",0xd8d8d8).forGetter(OmniMaterial::color),
        Codec.INT.optionalFieldOf("durability",0).forGetter(OmniMaterial::durability),
        Codec.FLOAT.optionalFieldOf("speed",0f).forGetter(OmniMaterial::speed),
        Codec.INT.optionalFieldOf("enchantability",0).forGetter(OmniMaterial::enchantability),
        Codec.FLOAT.optionalFieldOf("damage",0f).forGetter(OmniMaterial::damage),
        Codec.FLOAT.optionalFieldOf("armor",0f).forGetter(OmniMaterial::armor),
        Codec.FLOAT.optionalFieldOf("toughness",0f).forGetter(OmniMaterial::toughness),
        Trait.CODEC.optionalFieldOf("trait").forGetter(OmniMaterial::trait),
        Core.CODEC.optionalFieldOf("core").forGetter(OmniMaterial::core)
    ).apply(i,OmniMaterial::new));

    public static final DataMapType<Item,OmniMaterial> MAP=DataMapType.builder(Copperline.id("omni_material"),Registries.ITEM,CODEC).synced(CODEC,true).build();

    /**
     * The copper core every tool starts on, used when the data map is missing (a broken datapack must not make tools
     * unusable). Keep it equal to the copper entry the generator writes.
     */
    static final OmniMaterial COPPER=new OmniMaterial("copper",0xe07a4a,12,0.05f,1,.1f,.05f,0,Optional.empty(),
        Optional.of(new Core(0,net.minecraft.tags.BlockTags.INCORRECT_FOR_STONE_TOOL,180,4.5f,2.5f,12,0,0)));

    /** The material data for {@code stack}, or null when it is not a tool material. */
    public static OmniMaterial of(ItemStack stack){return stack.isEmpty()?null:of(stack.getItem());}
    public static OmniMaterial of(Item item){
        @SuppressWarnings("deprecation") var holder=item.builtInRegistryHolder();
        return holder.getData(MAP);
    }
}
