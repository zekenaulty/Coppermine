package dev.mycraft.copperline;

import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.common.inventory.CurioSlot;
import top.theillusivec4.curios.common.inventory.DynamicStackHandler;

/** Optional Curios boundary: native handlers retain validators, curses, equipment events and render state. */
final class StationPlayerCurios {
    private StationPlayerCurios(){}

    static Slot slot(Player owner,String identifier,int x,int y,Predicate<Slot> locked){
        var view=new View(owner,identifier);
        return new CurioSlot(owner,view,0,identifier,x,y,NonNullList.withSize(1,true),NonNullList.withSize(1,true),false,false,false){
            @Override public boolean isActive(){var handler=view.current();return handler!=null&&handler.isVisible()&&handler.getSlots()>0;}
            @Override public boolean isActiveState(){var handler=view.current();return handler!=null&&handler.getActiveStates().size()>0&&handler.getActiveStates().get(0);}
            @Override public boolean getRenderStatus(){var handler=view.current();return handler==null||handler.getRenders().isEmpty()||handler.getRenders().get(0);}
            @Override public boolean mayPlace(ItemStack stack){return isActive()&&!locked.test(this)&&super.mayPlace(stack);}
            @Override public boolean mayPickup(Player player){return player==owner&&isActive()&&!locked.test(this)&&super.mayPickup(player);}
            @Override public ItemStack remove(int count){return isActive()&&!locked.test(this)?super.remove(count):ItemStack.EMPTY;}
        };
    }

    /** Resolves the real handler on every operation so late client sync and slot reloads cannot strand a stale handler. */
    private static final class View extends DynamicStackHandler {
        private final Player owner;
        private final String identifier;
        View(Player owner,String identifier){super(1,index->new SlotContext(identifier,owner,index,false,true));this.owner=owner;this.identifier=identifier;}
        ICurioStacksHandler current(){return CuriosApi.getCuriosInventory(owner).flatMap(inv->inv.getStacksHandler(identifier)).orElse(null);}
        private IDynamicStackHandler stacks(){var handler=current();return handler==null||handler.getSlots()==0?null:handler.getStacks();}
        @Override public ItemStack getStackInSlot(int index){var handler=stacks();return handler==null?ItemStack.EMPTY:handler.getStackInSlot(0);}
        @Override public void setStackInSlot(int index,ItemStack stack){var handler=stacks();if(handler!=null)handler.setStackInSlot(0,stack);}
        @Override public ItemStack insertItem(int index,ItemStack stack,boolean simulate){var handler=stacks();return handler==null?stack:handler.insertItem(0,stack,simulate);}
        @Override public ItemStack extractItem(int index,int amount,boolean simulate){var handler=stacks();return handler==null?ItemStack.EMPTY:handler.extractItem(0,amount,simulate);}
        @Override public boolean isItemValid(int index,ItemStack stack){var handler=stacks();return handler!=null&&handler.isItemValid(0,stack);}
        @Override public int getSlotLimit(int index){var handler=stacks();return handler==null?1:handler.getSlotLimit(0);}
        @Override public ItemStack getPreviousStackInSlot(int index){var handler=stacks();return handler==null?ItemStack.EMPTY:handler.getPreviousStackInSlot(0);}
        @Override public void setPreviousStackInSlot(int index,ItemStack stack){var handler=stacks();if(handler!=null)handler.setPreviousStackInSlot(0,stack);}
    }
}
