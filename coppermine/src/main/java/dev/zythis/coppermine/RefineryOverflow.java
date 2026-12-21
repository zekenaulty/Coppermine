package dev.zythis.coppermine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Machine-local disposal history. Neither inventory insertion nor simulation has access to XP. */
public final class RefineryOverflow {
    public enum Mode {
        STOP, EXCESS, ALL;
        public int button(){return 40+ordinal();}
        public Component label(){return Component.translatable("gui.coppermine.overflow."+name().toLowerCase(java.util.Locale.ROOT));}
        static Mode button(int id){
            for(var mode:values())if(mode.button()==id)return mode;
            return null;
        }
        boolean discards(boolean represented){return this==ALL||this==EXCESS&&represented;}
    }

    Mode mode=Mode.EXCESS;
    final Map<Item,Long> totals=new LinkedHashMap<>();
    Item last;
    int lastCount;
    long credited;
    long lastStored;
    int lastCapacity;

    boolean pristine(){return mode==Mode.EXCESS&&totals.isEmpty()&&credited==0;}
    void reset(){mode=Mode.EXCESS;totals.clear();last=null;lastCount=0;credited=0;lastStored=lastCapacity=0;}

    long record(List<ItemStack> lost){
        long count=0;
        for(var stack:lost){
            last=stack.getItem();
            lastCount=stack.getCount();
            totals.merge(last,(long)lastCount,Long::sum);
            count+=lastCount;
        }
        return count;
    }

    // Carry the fractional progress and the last payment on the player, never on a tradeable belt.
    void reclaim(ServerPlayer owner,long lost){
        if(lost<=0)return;
        var data=Copperline.child(Copperline.data(owner),"Reclamation");
        int cost=CopperlineConfig.reclamationCost();
        long progress=Math.clamp(data.getInt("Progress"),0,cost-1)+lost;
        data.putInt("Progress",(int)(progress%cost));
        long now=owner.server.overworld().getGameTime();
        if(progress<cost||data.contains("Paid")&&now-data.getLong("Paid")<CopperlineConfig.reclamationTicks())return;
        data.putLong("Paid",now);
        int before=owner.totalExperience;
        owner.giveExperiencePoints(1);
        credited+=Math.max(0,owner.totalExperience-before);
    }

    CompoundTag view(boolean module,boolean active){
        var data=new CompoundTag();
        save(data);
        data.putBoolean("Installed",module);
        data.putBoolean("Active",active);
        data.putInt("Cost",CopperlineConfig.reclamationCost());
        data.putInt("Ticks",CopperlineConfig.reclamationTicks());
        return data;
    }
    static void blocked(CompoundTag data,String line,ItemStack stack,long stored,int capacity,int slots){
        var entries=data.getList("Blocked",10);
        var row=new CompoundTag();
        row.putString("Line",line);
        row.putString("Item",BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        row.putInt("Held",stack.getCount());
        row.putLong("Stored",stored);
        row.putInt("Capacity",capacity);
        row.putInt("Slots",slots);
        entries.add(row);data.put("Blocked",entries);
    }
    /** Production views carry full-width counts and only travel when something changed. */
    public static final class View {
        CompoundTag data=new CompoundTag();
        public CompoundTag data(){return data;}
        public Mode mode(){
            for(var mode:Mode.values())if(mode.name().equals(data.getString("Overflow")))return mode;
            return Mode.STOP;
        }
        void update(ServerPlayer player,int menu,CompoundTag next){
            if(data.equals(next))return;
            data=next;
            if(player.connection!=null&&player.connection.getConnection().channel()!=null&&player.containerMenu.containerId==menu)
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,new CoordinatorMenu.View(menu,data));
        }
    }

    // A pristine item has no cargo, so a reset machine still stacks with a freshly crafted one.
    static boolean defaultOnly(CompoundTag tag){
        return tag.isEmpty()||tag.size()==1&&Mode.EXCESS.name().equals(tag.getString("Overflow"));
    }
    void save(CompoundTag tag){
        tag.putString("Overflow",mode.name());
        if(last==null)return;
        tag.putString("LastDiscard",BuiltInRegistries.ITEM.getKey(last).toString());
        tag.putInt("LastCount",lastCount);
        tag.putLong("LastStored",lastStored);
        tag.putInt("LastCapacity",lastCapacity);
        tag.putLong("RecoveredXP",credited);
        var counts=new CompoundTag();
        totals.forEach((item,count)->counts.putLong(BuiltInRegistries.ITEM.getKey(item).toString(),count));
        tag.put("Discarded",counts);
    }
    void load(CompoundTag tag){
        reset();
        mode=Mode.STOP; // old saves and unknown settings must retain every product
        for(var value:Mode.values())if(value.name().equals(tag.getString("Overflow")))mode=value;
        var counts=tag.getCompound("Discarded");
        for(var key:counts.getAllKeys()){
            var id=ResourceLocation.tryParse(key);
            if(id!=null&&counts.getLong(key)>0)BuiltInRegistries.ITEM.getOptional(id).ifPresent(item->totals.put(item,counts.getLong(key)));
        }
        var id=ResourceLocation.tryParse(tag.getString("LastDiscard"));
        if(id!=null)last=BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        lastCount=tag.getInt("LastCount");
        lastStored=tag.getLong("LastStored");
        lastCapacity=tag.getInt("LastCapacity");
        credited=tag.getLong("RecoveredXP");
    }
}
