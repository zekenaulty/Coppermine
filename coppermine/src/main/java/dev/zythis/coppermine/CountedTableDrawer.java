package dev.zythis.coppermine;

import java.util.HashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A representative is always count one. Only ordinary stacks pass the Container/IItemHandler boundary.
 *
 * <p>Each group's capacity comes from its table (stacks per slot, raised by Storage Matrices). Capacity only limits
 * what may be added: a group already above it (an older save, or a table whose matrices were reset) keeps every
 * item and can be drawn down, but takes no more until it is back under its capacity.
 */
final class CountedTableDrawer {
    private final ItemStack[] type, exposed;
    private final int[] quantity, shown;
    private final java.util.BitSet occupied=new java.util.BitSet(), borrowed=new java.util.BitSet();
    private java.util.function.ToIntFunction<ItemStack> capacity=s->Integer.MAX_VALUE;
    CountedTableDrawer(int slots){
        type=new ItemStack[slots];java.util.Arrays.fill(type,ItemStack.EMPTY);
        exposed=new ItemStack[slots];quantity=new int[slots];shown=new int[slots];
    }
    /** Sets how many of an item one group may be filled to. */
    CountedTableDrawer limit(java.util.function.ToIntFunction<ItemStack> capacity){this.capacity=capacity;return this;}
    int capacity(ItemStack s){return s.isEmpty()?0:Math.max(0,capacity.applyAsInt(s));}
    /** Items of this group's type that still fit; zero or less when it is full or grandfathered over capacity. */
    private long room(int i,ItemStack s){return (long)capacity(s)-quantity[i];}
    long exactCount(ItemStack item){
        if(item.isEmpty())return 0;
        flush();int slot=find(item);
        return slot<0?0:quantity[slot];
    }
    long typeCount(Item item){
        flush();
        long total=0;
        for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1))
            if(type[i].is(item))total+=quantity[i];
        return total;
    }
    CountedTableDrawer availableCopy(java.util.function.ToIntFunction<ItemStack> protectedUnits){
        flush();var copy=new CountedTableDrawer(size()).limit(capacity);
        for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1)){
            int free=quantity[i]-protectedUnits.applyAsInt(type[i]);
            if(free>0)copy.write(i,type[i],free);
        }
        return copy;
    }
    /** Dense planning-only stock. A companion may carry thousands of mostly empty drawer addresses. */
    CountedTableDrawer compactAvailableCopy(java.util.function.ToIntFunction<ItemStack> protectedUnits) {
        flush();
        var copy = new CountedTableDrawer(Math.min(size(), occupied.cardinality() + ProjectTableEntity.PAGE)).limit(capacity);
        int next = 0;
        for (int i = occupied.nextSetBit(0); i >= 0; i = occupied.nextSetBit(i + 1)) {
            int free = quantity[i] - protectedUnits.applyAsInt(type[i]);
            if (free > 0) copy.write(next++, type[i], free);
        }
        return copy;
    }
    int size(){return type.length;}
    /** A read-only planning copy holding both drawers' groups side by side. */
    static CountedTableDrawer concat(CountedTableDrawer a,CountedTableDrawer b){
        a.flush();b.flush();var d=new CountedTableDrawer(a.size()+b.size()).limit(a.capacity);
        for(int i=0;i<a.size();i++)if(a.quantity[i]!=0)d.write(i,a.type[i],a.quantity[i]);
        for(int i=0;i<b.size();i++)if(b.quantity[i]!=0)d.write(a.size()+i,b.type[i],b.quantity[i]);
        return d;
    }
    private boolean valid(int i){return i>=0&&i<size();}
    static boolean same(ItemStack a,ItemStack b){return !a.isEmpty()&&!b.isEmpty()&&ItemStack.isSameItemSameComponents(a,b);}
    private int find(ItemStack s){for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1))if(same(type[i],s))return i;return -1;}
    private int vacant(){int i=occupied.nextClearBit(0);return i<size()?i:-1;}
    private static void checkTotal(int n){if(n<0)throw new IllegalArgumentException("Invalid Project Table group count: "+n);}
    static void legal(ItemStack s){
        if(!s.isEmpty()&&s.getCount()>s.getMaxStackSize())throw new IllegalArgumentException("Expected a legal transfer stack: "+s);
    }
    private void write(int i,ItemStack s,int n){
        checkTotal(n);
        type[i]=n==0?ItemStack.EMPTY:s.copyWithCount(1);quantity[i]=n;exposed[i]=null;shown[i]=0;
        occupied.set(i,n>0);borrowed.clear(i);
    }
    /** Replace just the exposed slice. Deep reserve survives even a legacy raw Container.setItem swap.
     * An impossible swap (no room for a second type) must fail before changing either stock. */
    private void replace(int i,ItemStack s,int oldWindow){
        int kept=quantity[i]-oldWindow;
        if(kept<0)throw new IllegalStateException("Invalid drawer window");
        if(s.isEmpty()){write(i,type[i],kept);return;}
        if(same(type[i],s)){write(i,s,Math.addExact(kept,s.getCount()));return;}
        int found=find(s);
        if(found>=0){
            int n=Math.addExact(quantity[found],s.getCount());checkTotal(n);
            write(i,type[i],kept);write(found,s,n);return;
        }
        int free=kept==0?-1:vacant();
        if(kept!=0&&free<0)throw new IllegalStateException("Cannot replace a counted drawer group while its reserve has no free address");
        checkTotal(s.getCount());
        if(free>=0)write(free,type[i],kept);
        write(i,s,s.getCount());
    }
    /** Vanilla's raw hopper rollback and Container callers mutate getItem's live stack. Reconcile
     * just that exposed window; quantity behind it cannot be cleared by replacing a vanilla stack. */
    private void flush(int i){
        var view=exposed[i];if(view==null)return;
        if(!view.isEmpty()&&same(type[i],view)&&view.getCount()==shown[i])return;
        if(view.isEmpty()&&shown[i]==0)return;
        if(!view.isEmpty()&&!same(type[i],view)){settleEditedComponents();return;}
        int old=shown[i];replace(i,view,old);
        if(!view.isEmpty()&&same(type[i],view)){exposed[i]=view;shown[i]=view.getCount();borrowed.set(i);}
    }
    // A raw Container consumer can edit components on two borrowed stacks before calling setChanged.
    // Settle all visible edits together: merging into another edited group must not erase its delta.
    private void settleEditedComponents(){
        var next=new CountedTableDrawer(size());var renamed=new java.util.BitSet();
        for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1)){
            var v=exposed[i];int n=quantity[i];
            if(v!=null){
                n-=shown[i];
                if(!v.isEmpty()&&!same(type[i],v))renamed.set(i);else n+=v.getCount();
            }
            if(n!=0)next.write(i,type[i],n);
        }
        for(int i=renamed.nextSetBit(0);i>=0;i=renamed.nextSetBit(i+1)){
            var v=exposed[i];int to=next.find(v);if(to<0)to=next.quantity[i]==0?i:next.vacant();
            if(to<0)throw new IllegalStateException("No space for edited drawer components");
            next.write(to,v,Math.addExact(next.quantity[to],v.getCount()));
        }
        for(int i=0;i<size();i++){
            var v=exposed[i];write(i,next.type[i],next.quantity[i]);
            if(v!=null&&same(type[i],v)&&v.getCount()<=quantity[i]){exposed[i]=v;shown[i]=v.getCount();borrowed.set(i);}
        }
    }
    void flush(){for(int i=borrowed.nextSetBit(0);i>=0;i=borrowed.nextSetBit(i+1))flush(i);}
    int count(int i){if(!valid(i))return 0;flush(i);return quantity[i];}
    ItemStack view(int i){
        if(!valid(i))return ItemStack.EMPTY;flush(i);
        if(quantity[i]==0)return ItemStack.EMPTY;
        int n=Math.min(quantity[i],type[i].getMaxStackSize());
        if(exposed[i]==null)exposed[i]=type[i].copyWithCount(n);else exposed[i].setCount(n);
        shown[i]=n;borrowed.set(i);return exposed[i];
    }
    ItemStack preview(int i){
        if(!valid(i))return ItemStack.EMPTY;flush(i);
        return quantity[i]==0?ItemStack.EMPTY:type[i].copyWithCount(Math.min(quantity[i],type[i].getMaxStackSize()));
    }
    void setView(int i,ItemStack s){
        if(!valid(i))throw new IndexOutOfBoundsException(i);
        legal(s);boolean sameReference=s==exposed[i];flush();if(sameReference)return;
        int n=exposed[i]!=null?shown[i]:Math.min(quantity[i],type[i].getMaxStackSize());
        replace(i,s,n);
    }
    ItemStack removeLive(int i,int amount){
        var live=view(i);if(live.isEmpty()||amount<=0)return ItemStack.EMPTY;
        // Keep the actual reference alive in case vanilla rolls back a blocked transfer by restoring its count.
        return live.split(Math.min(amount,live.getCount()));
    }
    ItemStack deposit(int prefer,ItemStack s,boolean simulate){
        if(s.isEmpty())return ItemStack.EMPTY;legal(s);flush();
        int i=find(s);if(i<0)i=valid(prefer)&&quantity[prefer]==0?prefer:vacant();
        if(i<0)return s;
        long room=room(i,s);if(room<=0)return s;
        int n=(int)Math.min(s.getCount(),room);
        if(!simulate)write(i,s,quantity[i]+n);
        return n==s.getCount()?ItemStack.EMPTY:s.copyWithCount(s.getCount()-n);
    }
    boolean rawCanPlace(int i,ItemStack stack){
        if(!valid(i)||stack.isEmpty()||stack.getCount()>stack.getMaxStackSize())return false;
        flush();int group=find(stack);
        if(!type[i].isEmpty()&&!same(type[i],stack))return false;
        // Vanilla may put the entire offered stack straight into an apparently vacant position.
        // Refuse it if redirecting to its existing group would overflow that group.
        return group<0 ? stack.getCount()<=capacity(stack) : group==i ? room(i,stack)>0 : stack.getCount()<=room(group,stack);
    }
    ItemStack withdraw(int i,int n,boolean simulate){
        if(!valid(i)||n<=0)return ItemStack.EMPTY;flush(i);if(quantity[i]==0)return ItemStack.EMPTY;
        n=Math.min(n,Math.min(quantity[i],type[i].getMaxStackSize()));
        var result=type[i].copyWithCount(n);if(!simulate)write(i,type[i],quantity[i]-n);return result;
    }
    /** What a right-click with an empty cursor takes: half of one ordinary stack, rounded up (#536). */
    ItemStack withdrawHalf(int i){
        int count=count(i);return count==0?ItemStack.EMPTY:withdraw(i,(Math.min(count,type[i].getMaxStackSize())+1)/2,false);
    }
    boolean empty(){flush();return occupied.isEmpty();}
    /** Skip empty pages when a portable worker visits a bounded number of supply groups. */
    int nextOccupied(int from){flush();return occupied.nextSetBit(from);}
    int occupiedGroups(){flush();return occupied.cardinality();}
    /** Shrinks the drawer only when all occupied groups fit; compacts high-index groups into free lower slots without loss. */
    CountedTableDrawer shrinkLossless(int newSlots){
        flush();
        if(newSlots<0||occupied.cardinality()>newSlots)return null;
        var d=new CountedTableDrawer(newSlots).limit(capacity);
        int direct=Math.min(size(),newSlots);
        for(int i=0;i<direct;i++)if(quantity[i]>0)d.write(i,type[i],quantity[i]);
        for(int i=direct;i<size();i++)if(quantity[i]>0){
            int free=d.vacant();
            if(free<0)return null;
            d.write(free,type[i],quantity[i]);
        }
        return d;
    }
    /** First occupied item representative whose stored quantity exceeds {@code nextLimit}, or empty if all fit. */
    ItemStack firstExceedingCapacity(java.util.function.ToIntFunction<ItemStack> nextLimit){
        flush();
        for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1))
            if(quantity[i]>Math.max(0,nextLimit.applyAsInt(type[i])))return type[i].copyWithCount(1);
        return ItemStack.EMPTY;
    }
    /** The same groups packed from the first slot in the given order; stable, so component variants keep their order. */
    CountedTableDrawer sorted(java.util.Comparator<ItemStack> byType,boolean largestFirst){
        flush();var groups=new java.util.ArrayList<Integer>();
        for(int i=0;i<size();i++)if(quantity[i]>0)groups.add(i);
        java.util.Comparator<Integer> order=largestFirst
                ?java.util.Comparator.<Integer>comparingInt(i->quantity[i]).reversed().thenComparing(i->type[i],byType)
                :java.util.Comparator.comparing(i->type[i],byType);
        groups.sort(order);
        var d=new CountedTableDrawer(size()).limit(capacity);
        for(int k=0;k<groups.size();k++){int i=groups.get(k);d.write(k,type[i],quantity[i]);}
        return d;
    }
    CountedTableDrawer resize(int n){flush();var d=new CountedTableDrawer(n).limit(capacity);for(int i=0;i<size();i++)if(quantity[i]!=0)d.write(i,type[i],quantity[i]);return d;}
    /** Combine paid portable inventories without splitting large groups into thousands of vanilla stacks. */
    CountedTableDrawer merge(CountedTableDrawer other,int slots){
        var result=resize(slots);other.flush();
        for(int i=0;i<other.size();i++)if(other.quantity[i]>0){
            int target=result.find(other.type[i]);if(target<0)target=result.vacant();
            if(target<0)throw new IllegalArgumentException("No room for portable workshop stock");
            result.write(target,other.type[i],Math.addExact(result.quantity[target],other.quantity[i]));
        }
        return result;
    }
    /** For packed legacy CONTAINER or old world Items. Merge duplicates at the first old slot. */
    void migrate(int i,ItemStack s){
        if(s.isEmpty())return;
        int target=find(s);if(target<0)target=quantity[i]==0?i:vacant();
        if(target<0)throw new IllegalArgumentException("No room for legacy table stock");
        write(target,s,Math.addExact(quantity[target],s.getCount()));
    }
    ListTag save(HolderLookup.Provider r){
        flush();var out=new ListTag();
        for(int i=0;i<size();i++)if(quantity[i]>0){var entry=new CompoundTag();entry.putInt("Slot",i);
            entry.putInt("Quantity",quantity[i]);entry.put("Type",type[i].save(r));out.add(entry);}
        return out;
    }
    void load(ListTag list,HolderLookup.Provider r){
        var keys=new HashSet<Key>();
        for(int i=occupied.nextSetBit(0);i>=0;i=occupied.nextSetBit(i+1))keys.add(new Key(type[i]));
        for(int j=0;j<list.size();j++){var entry=list.getCompound(j);int i=entry.getInt("Slot"),n=entry.getInt("Quantity");
            if(!valid(i)||n<=0)throw new IllegalArgumentException("Invalid counted drawer record"); // over capacity is kept
            var s=ItemStack.parse(r,entry.getCompound("Type")).orElseThrow(()->new IllegalArgumentException("Unreadable counted drawer item"));
            if(quantity[i]!=0||!keys.add(new Key(s)))throw new IllegalArgumentException("Repeated counted drawer key/address");
            write(i,s,n);}
    }
    private record Key(ItemStack value) {
        @Override public boolean equals(Object o){return o instanceof Key k&&same(value,k.value);}
        @Override public int hashCode(){return ItemStack.hashItemAndComponents(value);}
    }
    void validateEdits(ItemStack[] s,int[] n,int offset){
        flush();var keys=new HashSet<Key>();
        for(int i=0;i<size();i++){
            var edit=s[i+offset];var proposed=edit!=null?edit:type[i];int q=edit!=null?n[i+offset]:quantity[i];checkTotal(q);
            if((q==0)!=proposed.isEmpty() || q>0&&!keys.add(new Key(proposed)))
                throw new IllegalArgumentException("Inconsistent or duplicated table group in atomic edit");
        }
    }
    void applyEdits(ItemStack[] s,int[] n,int offset){
        for(int i=0;i<size();i++)if(s[i+offset]!=null)write(i,s[i+offset],n[i+offset]);
    }
}
