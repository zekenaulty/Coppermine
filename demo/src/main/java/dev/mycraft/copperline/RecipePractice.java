package dev.mycraft.copperline;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/** Local to a worker. Repeating a cheap recipe can improve only that recipe. */
final class RecipePractice {
    private static final int MAX=100;
    private final Map<ResourceLocation,Integer> runs=new HashMap<>();
    private ResourceLocation last;
    int count(ResourceLocation id){return id==null?0:runs.getOrDefault(id,0);}
    int percent(ResourceLocation id){return (int)Math.sqrt(count(id));}
    ResourceLocation last(){return last;}
    boolean empty(){return runs.isEmpty();}
    void finish(ResourceLocation id,int paid){
        if(id==null||paid<1||CopperlineConfig.golemSkillXpRate()<=0)return;
        last=id;
        runs.put(id,Math.min(MAX,count(id)+Math.min(paid,MAX)));
    }
    void write(CompoundTag tag){
        if(empty())return;
        var data=new CompoundTag();
        runs.forEach((id,n)->data.putInt(id.toString(),n));
        tag.put("RecipePractice",data);
        if(last!=null)tag.putString("LastPractice",last.toString());
    }
    void read(CompoundTag tag){
        runs.clear();merge(tag);
        last=ResourceLocation.tryParse(tag.getString("LastPractice"));
    }
    void merge(CompoundTag tag){
        var data=tag.getCompound("RecipePractice");
        for(var key:data.getAllKeys()){
            var id=ResourceLocation.tryParse(key);
            int n=data.getInt(key);
            if(id!=null&&n>0)runs.merge(id,Math.min(n,MAX),Math::max);
        }
        var recent=ResourceLocation.tryParse(tag.getString("LastPractice"));
        if(recent!=null)last=recent;
    }
}
