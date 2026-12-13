package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;

/** Data-pack profiles share the same support and clipping rules. Each saved start keeps the actual chosen dimensions. */
record SurveyTerrainProfile(Form form,int radius,int growth) {
    enum Form implements StringRepresentable {
        RIDGE("ridge"), CRESCENT("crescent"), FINGERS("fingers");
        private final String id;
        Form(String id){this.id=id;}
        public String getSerializedName(){return id;}
        static final Codec<Form> CODEC=StringRepresentable.fromEnum(Form::values);
    }
    static final Codec<SurveyTerrainProfile> CODEC=RecordCodecBuilder.create(i->i.group(
        Form.CODEC.fieldOf("form").forGetter(SurveyTerrainProfile::form),
        Codec.intRange(14,25).fieldOf("base_radius").forGetter(SurveyTerrainProfile::radius),
        Codec.intRange(2,7).fieldOf("size_step").forGetter(SurveyTerrainProfile::growth)
    ).apply(i,SurveyTerrainProfile::new));

    static SurveyTerrainProfile read(CompoundTag tag,long seed){
        // The original v1 piece selected these three profiles directly from its terrain seed.
        if(!tag.contains("Form"))return new SurveyTerrainProfile(Form.values()[Math.floorMod(seed,3)],19,6);
        return new SurveyTerrainProfile(Form.valueOf(tag.getString("Form")),tag.getInt("Radius"),tag.getInt("SizeStep"));
    }

    void write(CompoundTag tag){tag.putString("Form",form.name());tag.putInt("Radius",radius);tag.putInt("SizeStep",growth);}
    int reach(int size){return radius+growth*size;}
}
