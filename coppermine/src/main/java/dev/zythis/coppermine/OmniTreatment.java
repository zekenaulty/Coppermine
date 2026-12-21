package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;

/**
 * A treatment worked into an Omni-Tool in the Project Table's Equipment view, as data: {@code coppermine:omni_treatment}
 * ({@code data/<ns>/data_maps/item/omni_treatment.json}). Each entry names the treatment the item applies and how many
 * of the item one level takes, so several items can give the same treatment (redstone dust, or fewer redstone blocks).
 *
 * <p>Materials change what a tool is made of; treatments are what is done to it. Each level of a treatment takes one
 * slot of the tool's capacity, and capacity comes from levelling (see {@link OmniTool#capacity}).
 */
public record OmniTreatment(Treatment treatment,int count){
    /** What a treatment does. Each is implemented where it applies; {@code maxLevel} caps how far it can be worked in. */
    public enum Treatment implements StringRepresentable{
        /** Faster at every function: +6% speed a level. */
        HASTE(5),
        /** Wears less: a further 8% of wear shrugged off a level. */
        REINFORCED(5),
        /** A keener edge: +0.5 attack damage a level. */
        HONED(5),
        /** Broken-block drops left after linked-belt collection go straight into the player's inventory. */
        GATHERING(1),
        /** What the tool breaks comes out as it would from a furnace. */
        SEARING(1),
        IMPACT(1),
        COUNTERBALANCE(2),
        GEARED_DRIVE(2),
        SAW_ARBOR(1),
        CLOCKWORK_BLADE(1);
        public final int maxLevel;
        Treatment(int maxLevel){this.maxLevel=maxLevel;}
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Treatment> CODEC=StringRepresentable.fromEnum(Treatment::values);
    }

    public static final Codec<OmniTreatment> CODEC=RecordCodecBuilder.create(i->i.group(
        Treatment.CODEC.fieldOf("treatment").forGetter(OmniTreatment::treatment),
        ExtraCodecs.POSITIVE_INT.optionalFieldOf("count",1).forGetter(OmniTreatment::count)
    ).apply(i,OmniTreatment::new));

    public static final DataMapType<Item,OmniTreatment> MAP=DataMapType.builder(Copperline.id("omni_treatment"),Registries.ITEM,CODEC).synced(CODEC,true).build();

    /** The treatment {@code stack} applies, or null. */
    public static OmniTreatment of(ItemStack stack){
        if(stack.isEmpty())return null;
        @SuppressWarnings("deprecation") var holder=stack.getItem().builtInRegistryHolder();
        return holder.getData(MAP);
    }
}
