package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The Toolmaking Module's bench. Put a head, handle and binding in to make a tool; put a tool in with a different part
 * to swap that part, and its head's metal to repair it. The result shows on the right; taking it spends exactly what
 * it used, and a part that comes off goes back to the player (a worn head does not: the wear was in it).
 */
public final class ToolmakingMenu extends AbstractContainerMenu {
    public static final int TOOL=0,HEAD=1,HANDLE=2,BINDING=3,MATERIAL=4,INPUTS=5,RESULT=5,PLAYER_FIRST=6,PLAYER_END=42;
    private final ProjectTableEntity table;
    private final Player player;
    private final SimpleContainer inputs=new SimpleContainer(INPUTS){
        @Override public void setChanged(){super.setChanged();slotsChanged(this);}
    };
    private final SimpleContainer result=new SimpleContainer(1);
    private Plan plan=Plan.NONE;

    /** What taking the result does: what it uses from each input slot, and what comes back. */
    record Plan(ItemStack result,int[] uses,List<ItemStack> returned){
        static final Plan NONE=new Plan(ItemStack.EMPTY,new int[INPUTS],List.of());
    }

    public ToolmakingMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,(ProjectTableEntity)null);buf.readBlockPos();}
    public ToolmakingMenu(int id,Inventory inv,ProjectTableEntity table){
        super(ToolmakingContent.MENU.get(),id);this.table=table;this.player=inv.player;
        addSlot(new Slot(inputs,TOOL,26,35){@Override public boolean mayPlace(ItemStack s){return ModularTools.isModular(s);}});
        addSlot(new Slot(inputs,HEAD,62,17){@Override public boolean mayPlace(ItemStack s){return ToolPart.is(s,ToolPart.Slot.HEAD);}});
        addSlot(new Slot(inputs,HANDLE,62,35){@Override public boolean mayPlace(ItemStack s){return ToolPart.is(s,ToolPart.Slot.HANDLE);}});
        addSlot(new Slot(inputs,BINDING,62,53){@Override public boolean mayPlace(ItemStack s){return ToolPart.is(s,ToolPart.Slot.BINDING);}});
        addSlot(new Slot(inputs,MATERIAL,98,53));
        addSlot(new Slot(result,0,134,35){
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public void onTake(Player p,ItemStack taken){take(p);super.onTake(p,taken);}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,8+18*col,84+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,8+18*col,142));
    }
    public ItemStack preview(){return plan.result().copy();}

    /** Work out what the inputs make. */
    static Plan plan(Container in){
        var tool=in.getItem(TOOL);int[] uses=new int[INPUTS];var back=new ArrayList<ItemStack>();
        if(tool.isEmpty()){
            var made=ModularTools.assemble(in.getItem(HEAD),in.getItem(HANDLE),in.getItem(BINDING));
            if(made.isEmpty())return Plan.NONE;
            uses[HEAD]=uses[HANDLE]=uses[BINDING]=1;
            return new Plan(made,uses,back);
        }
        if(!ModularTools.isModular(tool)||ModularTools.parts(tool)==null)return Plan.NONE;
        var out=tool.copyWithCount(1);
        int[] slots={HEAD,HANDLE,BINDING};
        for(int i:slots){
            var part=in.getItem(i);if(part.isEmpty()||!ModularTools.fits(out,part))continue;
            var slot=ToolPart.of(part).slot();var old=ModularTools.parts(out).part(slot);
            // The wear is in the head: a worn one is scrap, an unworn one comes back.
            if(slot!=ToolPart.Slot.HEAD||!out.isDamaged())back.add(new ItemStack(old));
            out=ModularTools.modify(out,part);uses[i]=1;
        }
        var metal=in.getItem(MATERIAL);
        if(!metal.isEmpty()&&ModularTools.repairsWith(out,metal)&&out.isDamaged()){
            int units=Math.min(metal.getCount(),ModularTools.repairUnits(out));
            out=ModularTools.repair(out,units);uses[MATERIAL]=units;
        }
        uses[TOOL]=1;
        boolean changed=false;for(int i=HEAD;i<INPUTS;i++)if(uses[i]>0)changed=true;
        return changed?new Plan(out,uses,back):Plan.NONE;
    }
    @Override public void slotsChanged(Container c){
        super.slotsChanged(c);
        if(c!=inputs)return;
        plan=plan(inputs);result.setItem(0,plan.result().copy());
        broadcastChanges();
    }
    private void take(Player p){
        var used=plan;
        for(int i=0;i<INPUTS;i++)if(used.uses()[i]>0)inputs.removeItem(i,used.uses()[i]);
        if(!p.level().isClientSide)for(var s:used.returned())p.getInventory().placeItemBackInInventory(s.copy());
        plan=plan(inputs);result.setItem(0,plan.result().copy());
        p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,net.minecraft.sounds.SoundSource.BLOCKS,.6f,1.2f);
    }
    @Override public boolean stillValid(Player p){
        if(table==null)return p.level().isClientSide;
        return !table.isRemoved()&&table.stillValid(p)&&table.hasModule(StationModule.TOOLMAKING);
    }
    @Override public void removed(Player p){super.removed(p);if(!p.level().isClientSide)clearContainer(p,inputs);}
    @Override public ItemStack quickMoveStack(Player p,int index){
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var s=slot.getItem();var copy=s.copy();
        if(index==RESULT){
            if(!moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true))return ItemStack.EMPTY;
            slot.onTake(p,copy);
        }else if(index<INPUTS){
            if(!moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true))return ItemStack.EMPTY;
        }else{
            int to=ModularTools.isModular(s)?TOOL:ToolPart.is(s,ToolPart.Slot.HEAD)?HEAD:ToolPart.is(s,ToolPart.Slot.HANDLE)?HANDLE
                :ToolPart.is(s,ToolPart.Slot.BINDING)?BINDING:MATERIAL;
            if(!moveItemStackTo(s,to,to+1,false))return ItemStack.EMPTY;
        }
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return copy;
    }
    public BlockPos pos(){return table==null?BlockPos.ZERO:table.getBlockPos();}
}
