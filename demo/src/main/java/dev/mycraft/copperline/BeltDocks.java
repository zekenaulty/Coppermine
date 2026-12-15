package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;

/** Live contents of one belt. No block is installed, scanned, powered or notified in the world. */
final class BeltDocks {
    static final int SIZE=4;
    final BeltWorkshop host;
    private final AbstractMechanicalGolemEntity[] crew=new AbstractMechanicalGolemEntity[SIZE];
    private final ItemStack[] frames=new ItemStack[SIZE];
    private final GardenPotEntity[][] gardens=new GardenPotEntity[SIZE][SIZE];
    private final ItemStack[][] pots=new ItemStack[SIZE][SIZE];
    private boolean moving;
    int rpm;

    BeltDocks(BeltWorkshop host){this.host=host;}
    boolean available(){return host.refinery()!=null&&(!host.refinery().engines.empty()||occupied());}
    boolean occupied(){for(var worker:crew)if(worker!=null)return true;return false;}
    boolean valid(Player p){return available()&&host.accessible(p)&&BeltContent.equipped(p)==host.belt()&&host.table().canOpen(p);}
    AbstractMechanicalGolemEntity worker(int slot){return slot>=0&&slot<SIZE?crew[slot]:null;}
    AbstractMechanicalGolemEntity worker(UUID id){
        for(var w:crew)if(w!=null&&w.workerId().equals(id))return w;
        return null;
    }
    int index(AbstractMechanicalGolemEntity worker){
        for(int i=0;i<SIZE;i++)if(crew[i]==worker)return i;
        return -1;
    }
    GardenPotEntity pot(int dock,int slot){return gardens[dock][slot];}
    List<GardenPotEntity> pots(int dock){
        var list=new ArrayList<GardenPotEntity>();
        for(var pot:gardens[dock])if(pot!=null)list.add(pot);
        return list;
    }
    boolean contains(GardenPotEntity pot){
        for(var row:gardens)for(var p:row)if(p==pot)return true;
        return false;
    }
    void changed(){if(!moving)host.changed();}
    float stress(){
        float cost=0;
        for(var w:crew)if(w!=null)cost+=w.calculateStressApplied();
        return cost;
    }
    void tick(int speed){
        rpm=speed;
        if(speed==0)return;
        for(int i=0;i<SIZE;i++){
            var w=crew[i];if(w==null)continue;
            for(var p:gardens[i])if(p!=null)GardenPotEntity.tick(p.getLevel(),p.getBlockPos(),p.getBlockState(),p);
            w.tick();
        }
    }
    List<GolemWorkstation.Lease> leases(){
        var out=new ArrayList<GolemWorkstation.Lease>();
        for(var w:crew)if(w!=null){
            var pending=new java.util.HashMap<net.minecraft.resources.ResourceLocation,Long>();
            for(var s:w.paidOutputs())if(!s.isEmpty())pending.merge(
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()),(long)s.getCount(),Long::sum);
            out.add(new GolemWorkstation.Lease(w.workerId(),w.getBlockPos(),w.workerRole(),pending));
        }
        return List.copyOf(out);
    }
    // Coordinates are local slot identifiers used for ordering only. All lookups use this host.
    static AbstractMechanicalGolemEntity create(Level level,ItemStack item,int slot){
        if(!(item.getItem() instanceof BlockItem block)||!(block.getBlock() instanceof AbstractMechanicalGolemBlock)
                ||!(block.getBlock() instanceof EntityBlock factory))return null;
        var entity=factory.newBlockEntity(new BlockPos(slot+1,0,0),block.getBlock().defaultBlockState());
        if(!(entity instanceof AbstractMechanicalGolemEntity w))return null;
        w.setLevel(level);
        return w;
    }
    static GardenPotEntity createPot(Level level,ItemStack item,int slot){
        if(!item.is(GardenContent.CROP_POT_ITEM.get())&&!item.is(GardenContent.TREE_POT_ITEM.get()))return null;
        var pot=new GardenPotEntity(new BlockPos(slot+1,1,0),((BlockItem)item.getItem()).getBlock().defaultBlockState());
        pot.setLevel(level);return pot;
    }
    boolean mount(int dock,int slot,ItemStack item){
        if(item.isEmpty()||slot<0||slot>=SIZE||dock< -1||dock>=SIZE)return false;
        var player=host.player();
        moving=true;
        try{
            if(dock<0){
                if(crew[slot]!=null||item.has(DataComponents.BLOCK_ENTITY_DATA))return false;
                var w=create(player.level(),item,slot);
                if(w==null)return false;
                w.bindDock(this,slot);
                w.applyComponentsFromItemStack(item);
                if(worker(w.workerId())!=null)return false;
                crew[slot]=w;
                frames[slot]=item.copyWithCount(1);
                frames[slot].remove(FanModuleContent.CARGO.get());
                if(w instanceof GardenerGolemEntity gardener)gardener.learnFittings(player);
            }else{
                if(!(crew[dock] instanceof GardenerGolemEntity)||gardens[dock][slot]!=null)return false;
                var p=createPot(player.level(),item,slot);if(p==null)return false;
                p.bindDock(this,dock);
                var data=item.get(DataComponents.BLOCK_ENTITY_DATA);
                if(data!=null&&!data.loadInto(p,player.registryAccess()))return false;
                gardens[dock][slot]=p;pots[dock][slot]=item.copyWithCount(1);
                pots[dock][slot].remove(DataComponents.BLOCK_ENTITY_DATA);
            }
        }finally{moving=false;}
        changed();return true;
    }
    ItemStack icon(int dock,int slot){
        var stack=dock<0?frames[slot]:pots[dock][slot];
        return stack==null?ItemStack.EMPTY:stack.copy();
    }
    ItemStack pack(int dock,int slot){
        var item=icon(dock,slot);
        if(item.isEmpty())return item;
        if(dock<0)item.applyComponents(crew[slot].collectComponents());
        else{
            var p=gardens[dock][slot];
            BlockItem.setBlockEntityData(item,p.getType(),p.saveCustomOnly(host.player().registryAccess()));
        }
        return item;
    }
    boolean canRemove(int dock,int slot){
        if(dock>=0)return true;
        var w=crew[slot];
        return pots(slot).isEmpty()&&(w==null||!w.dispatchPaid()||w.stationJob()==null||!w.stationJob().once()
                ||!host.table().coordinator().owns(w.stationJob()));
    }
    ItemStack remove(int dock,int slot){
        if(!canRemove(dock,slot))return ItemStack.EMPTY;
        var item=pack(dock,slot);if(item.isEmpty())return item;
        if(dock<0){
            var id=crew[slot].workerId();
            host.table().coordinator().cancelSupply(id);
            host.refinery().requestIngredientSmelting(id,List.of());
            crew[slot]=null;frames[slot]=null;
        }else{gardens[dock][slot]=null;pots[dock][slot]=null;}
        changed();return item;
    }
    void write(CompoundTag belt){
        var list=new ListTag();
        for(int i=0;i<SIZE;i++)if(crew[i]!=null){
            var row=new CompoundTag();row.putInt("Dock",i);
            row.put("Worker",pack(-1,i).save(host.player().registryAccess()));
            for(int j=0;j<SIZE;j++)if(gardens[i][j]!=null)
                row.put("Pot"+j,pack(i,j).save(host.player().registryAccess()));
            list.add(row);
        }
        if(list.isEmpty())belt.remove("BeltDocks");else belt.put("BeltDocks",list);
    }
    void read(CompoundTag belt){
        for(var tag:belt.getList("BeltDocks",10)){
            var row=(CompoundTag)tag;int i=row.getInt("Dock");
            if(!mount(-1,i,ItemStack.parseOptional(host.player().registryAccess(),row.getCompound("Worker"))))continue;
            for(int j=0;j<SIZE;j++)if(row.contains("Pot"+j))
                mount(i,j,ItemStack.parseOptional(host.player().registryAccess(),row.getCompound("Pot"+j)));
        }
    }
}
