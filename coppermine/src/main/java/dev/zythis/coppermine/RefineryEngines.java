package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** The four racks retain the actual mill items, including their standalone gearbox settings. */
@EventBusSubscriber(modid="coppermine")
public final class RefineryEngines {
    public static final List<WaterMillTier> TIERS=List.of(WaterMillTier.ADVANCED_COMPACT,WaterMillTier.ADVANCED_HEAVY,
        WaterMillTier.INDUSTRIAL_COMPACT,WaterMillTier.INDUSTRIAL_HEAVY);
    public static final int LIMIT=16;
    private final List<ArrayList<ItemStack>> racks=TIERS.stream().map(t->new ArrayList<ItemStack>()).toList();
    private boolean enabled=true, reversed;
    private int rpm;

    static int tier(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof CompactWaterMillBlock mill && !mill.dynamo
                ? TIERS.indexOf(mill.tier) : -1;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fitMill(PlayerInteractEvent.RightClickBlock event) {
        var held=event.getItemStack();
        int tier=tier(held);
        if(tier<0 || !event.getEntity().isShiftKeyDown()
            || event.getUseItem()==TriState.FALSE || event.getUseBlock()==TriState.FALSE
            || !(event.getLevel().getBlockEntity(event.getPos()) instanceof AdvancedRefineryEntity refinery))return;
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        if(!player.canInteractWithBlock(event.getPos(),0)||!IntegrationContent.mayModify(player,event.getPos(),event.getHand())
            ||!refinery.table().canOpen(player))return;
        var label=held.getHoverName();
        if(!refinery.installEngine(held)) {
            player.displayClientMessage(Component.translatable("message.coppermine.engine_rack_full",label,LIMIT),true);
            return;
        }
        held.consume(1,player);
        player.displayClientMessage(Component.translatable("message.coppermine.engine_fitted",label,refinery.engines.count(tier),LIMIT),true);
    }
    public int count(int tier){return racks.get(tier).size();}
    public boolean empty(){return racks.stream().allMatch(List::isEmpty);}
    public int minimumRpm(){return empty()||count(0)>0||count(2)>0?8:4;}
    public int maximumRpm(){return CompactWaterMillEntity.outputRpm(minimumRpm()==4);}
    public int selectedRpm(){return rpm==0?maximumRpm():Math.clamp(rpm,minimumRpm(),maximumRpm());}
    public boolean enabled(){return enabled;}
    public boolean reversed(){return reversed;}
    public float ratedCapacity(){
        float su=0;
        for(int i=0;i<TIERS.size();i++)if(count(i)>0)su+=count(i)*CompactWaterMillEntity.ratedCapacity(TIERS.get(i));
        return su;
    }
    boolean install(ItemStack mill) {
        int index=tier(mill);
        if(index<0 || count(index)>=LIMIT) return false;
        if(empty()){rpm=CompactWaterMillEntity.carriedRpm(mill);reversed=CompactWaterMillEntity.carriedReverse(mill);}
        racks.get(index).add(mill.copyWithCount(1));
        return true;
    }
    ItemStack remove(int tier) {
        if(tier<0 || tier>=racks.size() || count(tier)==0) return ItemStack.EMPTY;
        var item=racks.get(tier).removeLast();
        if(empty()){rpm=0;enabled=true;reversed=false;}
        return item;
    }
    boolean controls(boolean on,boolean reverse,int speed) {
        if(empty()||Integer.bitCount(speed)!=1||speed<minimumRpm()||speed>maximumRpm())return false;
        if(enabled==on&&reversed==reverse&&selectedRpm()==speed)return false;
        enabled=on;reversed=reverse;rpm=speed;return true;
    }
    void write(CompoundTag tag,HolderLookup.Provider regs) {
        if(empty())return;
        var data=new CompoundTag();
        var items=new ListTag();
        for(var rack:racks)for(var item:rack)items.add(item.save(regs));
        data.put("Mills",items);
        if(rpm!=0)data.putInt("Rpm",rpm);
        if(reversed)data.putBoolean("Reverse",true);
        if(!enabled)data.putBoolean("Off",true);
        tag.put("WaterEngines",data);
    }
    void read(CompoundTag tag,HolderLookup.Provider regs) {
        racks.forEach(List::clear);
        var data=tag.getCompound("WaterEngines");
        for(var entry:data.getList("Mills",Tag.TAG_COMPOUND)){
            var item=ItemStack.parseOptional(regs,(CompoundTag)entry);
            int index=tier(item);
            if(index>=0&&count(index)<LIMIT)racks.get(index).add(item.copyWithCount(1));
        }
        int setting=data.getInt("Rpm");rpm=Integer.bitCount(setting)==1&&setting>=4&&setting<=256?setting:0;
        enabled=!data.getBoolean("Off");reversed=data.getBoolean("Reverse");
    }
}
