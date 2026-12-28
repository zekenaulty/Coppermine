package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** Shared selection and reservation rules for visible transport and conduit endpoints. */
public final class ExtractionPolicy {
    public enum Mode { FIRST_MATCH, SLOT_ROUND_ROBIN, ITEM_ROUND_ROBIN, RECIPE_RATIO }
    public enum Redstone { ALWAYS, WITH_SIGNAL, WITHOUT_SIGNAL, ONE_BATCH_PER_PULSE }
    public final ItemStack[] ghosts=new ItemStack[9];
    public Mode mode=Mode.FIRST_MATCH;
    public Redstone redstone=Redstone.ALWAYS;
    public boolean waitForBatch=true;
    public int amount=1, stockLimit=0, cursor=0, ratioIndex=0;
    private ItemStack lastType=ItemStack.EMPTY;
    public ExtractionPolicy(){Arrays.fill(ghosts,ItemStack.EMPTY);}
    public boolean matches(ItemStack stack){
        boolean any=false;
        for(var g:ghosts)if(!g.isEmpty()){any=true;if(ItemStack.isSameItemSameComponents(g,stack))return true;}
        return !any;
    }
    public static boolean same(ItemStack a,ItemStack b){return !a.isEmpty()&&!b.isEmpty()&&ItemStack.isSameItemSameComponents(a,b);}
    private record Take(int slot,ItemStack stack){}
    /** Source stays untouched when a complete recipe is unavailable. Extracted items are owned by caller. */
    public List<ItemStack> reserve(IItemHandler source){
        var plan=new ArrayList<Take>();
        if(mode==Mode.RECIPE_RATIO){
            var needs=new ArrayList<ItemStack>();
            for(var g:ghosts)if(!g.isEmpty())needs.add(g);
            if(needs.isEmpty())return List.of();
            if(!waitForBatch)needs=new ArrayList<>(List.of(needs.get(Math.floorMod(ratioIndex,needs.size()))));
            int[] used=new int[source.getSlots()];
            for(var need:needs){
                int remaining=need.getCount();
                for(int i=0;i<source.getSlots()&&remaining>0;i++){
                    var available=source.extractItem(i,Math.min(64,remaining+used[i]),true);
                    if(!same(need,available))continue;
                    if(source instanceof TieredStoragePort){
                        // A successful preview exposes at most one ordinary stack. Later ghosts
                        // can reserve more from the same cell, paid as separate ordinary takes.
                        int units=TieredStoragePort.quantity(source,i,available)-used[i];
                        while(units>0&&remaining>0){
                            int n=Math.min(Math.min(remaining,units),available.getMaxStackSize());
                            plan.add(new Take(i,available.copyWithCount(n)));
                            used[i]+=n;remaining-=n;units-=n;
                        }
                        continue;
                    }
                    int n=Math.min(remaining,available.getCount()-used[i]);
                    if(n>0){plan.add(new Take(i,available.copyWithCount(n)));used[i]+=n;remaining-=n;}
                }
                if(remaining>0)return List.of();
            }
        }else{
            int slots=source.getSlots();if(slots==0)return List.of();
            var types=new ArrayList<ItemStack>();
            if(mode==Mode.ITEM_ROUND_ROBIN){
                for(int i=0;i<slots;i++){
                    var s=source.extractItem(i,1,true);
                    if(!s.isEmpty()&&matches(s)&&types.stream().noneMatch(t->same(t,s)))types.add(s.copyWithCount(1));
                }
                if(types.isEmpty())return List.of();
                int last=-1;for(int i=0;i<types.size();i++)if(same(types.get(i),lastType))last=i;
                var wanted=types.get((last+1)%types.size());
                for(int i=0;i<slots;i++){
                    var s=source.extractItem(i,amount,true);
                    if(same(wanted,s)){plan.add(new Take(i,s));break;}
                }
            }else{
                int start=mode==Mode.SLOT_ROUND_ROBIN?Math.floorMod(cursor,slots):0;
                for(int n=0;n<slots;n++){
                    int i=(start+n)%slots;var s=source.extractItem(i,amount,true);
                    if(!s.isEmpty()&&matches(s)){plan.add(new Take(i,s));break;}
                }
            }
        }
        var paid=new ArrayList<ItemStack>();
        for(var t:plan){
            var actual=source.extractItem(t.slot,t.stack.getCount(),false);
            if(!actual.isEmpty())paid.add(actual);
            // Capabilities are expected to honour simulation. Roll back a changed source before emitting.
            if(!same(actual,t.stack)||actual.getCount()!=t.stack.getCount()){
                var recover=new ArrayList<ItemStack>();
                for(var s:paid){
                    var left=net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(source,s,false);
                    if(!left.isEmpty())recover.add(left);
                }
                return recover;
            }
        }
        if(!paid.isEmpty()){
            cursor=plan.getLast().slot+1;lastType=paid.getLast().copyWithCount(1);
            if(mode==Mode.RECIPE_RATIO&&!waitForBatch){
                int count=0;for(var g:ghosts)if(!g.isEmpty())count++;
                ratioIndex=(ratioIndex+1)%Math.max(1,count);
            }
        }
        return paid;
    }
    public CompoundTag save(HolderLookup.Provider r){
        var t=new CompoundTag();t.putInt("Mode",mode.ordinal());t.putInt("Redstone",redstone.ordinal());
        t.putBoolean("Wait",waitForBatch);t.putInt("Amount",amount);t.putInt("StockLimit",stockLimit);
        t.putInt("Cursor",cursor);t.putInt("RatioIndex",ratioIndex);
        if(!lastType.isEmpty())t.put("LastType",lastType.save(r));
        var list=new ListTag();for(int i=0;i<9;i++)if(!ghosts[i].isEmpty()){var g=new CompoundTag();g.putInt("Slot",i);g.put("Stack",ghosts[i].save(r));list.add(g);}t.put("Ghosts",list);return t;
    }
    public void load(CompoundTag t,HolderLookup.Provider r){
        mode=Mode.values()[Math.clamp(t.getInt("Mode"),0,3)];redstone=Redstone.values()[Math.clamp(t.getInt("Redstone"),0,3)];
        waitForBatch=!t.contains("Wait")||t.getBoolean("Wait");amount=Math.clamp(t.getInt("Amount"),1,64);
        stockLimit=Math.clamp(t.getInt("StockLimit"),0,4096);cursor=t.getInt("Cursor");ratioIndex=t.getInt("RatioIndex");
        lastType=ItemStack.parseOptional(r,t.getCompound("LastType"));Arrays.fill(ghosts,ItemStack.EMPTY);
        for(var v:t.getList("Ghosts",Tag.TAG_COMPOUND)){var g=(CompoundTag)v;int i=g.getInt("Slot");if(i>=0&&i<9){var s=ItemStack.parseOptional(r,g.getCompound("Stack"));if(!s.isEmpty())ghosts[i]=s.copyWithCount(Math.clamp(s.getCount(),1,64));}}
    }
}
