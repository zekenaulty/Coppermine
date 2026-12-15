package dev.mycraft.copperline;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Per-viewer item ownership and controls. Supplies move only on the server's explicit Transfer action. */
public final class TransferDock {
    public static final int TOGGLE_DIRECTION=1000, TRANSFER=1001;
    private static final int AVAILABLE=0, EXPORTING=1, READY=2, STATUS=3, MOVED_FIRST=4;
    private final AbstractContainerMenu menu;
    private final Player owner;
    private final Supplier<StorageTransfer.Port> host;
    private final BooleanSupplier enabled;
    private final SimpleContainer item=new SimpleContainer(1);
    private final ContainerData state=new SimpleContainerData(8);
    private final Slot slot;
    private ItemStack observed=ItemStack.EMPTY;

    public TransferDock(AbstractContainerMenu menu,Player owner,Supplier<StorageTransfer.Port> host,
                        BooleanSupplier enabled,int mainWidth){
        this.menu=menu;this.owner=owner;this.host=host;this.enabled=enabled;
        slot=new Slot(item,0,mainWidth+10,22){
            @Override public boolean isActive(){return available()||hasItem();}
            @Override public boolean mayPlace(ItemStack stack){return accepts(stack);}
            @Override public boolean mayPickup(Player player){return player==owner;}
            @Override public int getMaxStackSize(){return 1;}
            @Override public int getMaxStackSize(ItemStack stack){return 1;}
        };
    }

    public Slot slot(){return slot;}
    public int slotIndex(){return slot.index;}
    public ContainerData data(){return state;}
    /** Each owning menu passes this to native clearContainer on close, including navigation/death/disconnect. */
    public SimpleContainer items(){return item;}
    public boolean available(){return state.get(AVAILABLE)!=0;}
    public boolean exporting(){return state.get(EXPORTING)!=0;}
    public boolean canTransfer(){return state.get(READY)!=0;}
    public long moved(){
        long result=0;
        for(int i=0;i<4;i++)result|=(long)(state.get(MOVED_FIRST+i)&0xffff)<<(16*i);
        return result;
    }
    public Component status(){
        String key=switch(state.get(STATUS)){
            case 1->exporting()?"ready_export":"ready_import";
            case 2->"moved";case 3->"empty";case 4->"full";
            case 5->"unsupported";case 6->"denied";default->"insert";
        };
        return state.get(STATUS)==2?Component.translatable("gui.mycraft.transfer."+key,moved())
            :Component.translatable("gui.mycraft.transfer."+key);
    }
    public static boolean handles(int button){return button==TOGGLE_DIRECTION||button==TRANSFER;}

    private boolean active(Player player){
        return player==owner&&player instanceof ServerPlayer&&player.containerMenu==menu
            &&player.isAlive()&&!player.isSpectator()&&menu.stillValid(player)&&enabled.getAsBoolean();
    }
    private boolean accepts(ItemStack stack){
        if(stack.isEmpty()||!available()||!StorageTransfer.accepts(stack))return false;
        if(!(owner instanceof ServerPlayer server))return owner.level().isClientSide;
        if(!active(server))return false;
        var port=host.get();
        return port!=null&&StorageTransfer.canDock(server,port,stack.copyWithCount(1));
    }
    private void setMoved(long count){for(int i=0;i<4;i++)state.set(MOVED_FIRST+i,(int)(count>>>(16*i))&0xffff);}
    private void resetStatus(){state.set(STATUS,item.isEmpty()?0:1);setMoved(0);}

    public void refresh(){
        if(!(owner instanceof ServerPlayer))return;
        state.set(AVAILABLE,enabled.getAsBoolean()?1:0);
        if(!ItemStack.matches(observed,item.getItem(0))){
            observed=item.getItem(0).copy();resetStatus();
        }
        boolean ready=active(owner)&&menu.getCarried().isEmpty()&&item.getItem(0).getCount()==1&&accepts(item.getItem(0));
        state.set(READY,ready?1:0);
        if(!item.isEmpty()&&!StorageTransfer.accepts(item.getItem(0)))state.set(STATUS,5);
        else if(!item.isEmpty()&&!ready&&menu.getCarried().isEmpty())state.set(STATUS,6);
    }

    public boolean click(Player player,int button){
        if(!handles(button)||!active(player)||!menu.getCarried().isEmpty())return false;
        if(button==TOGGLE_DIRECTION){
            state.set(EXPORTING,exporting()?0:1);resetStatus();menu.broadcastChanges();return true;
        }
        var stack=item.getItem(0);
        if(stack.getCount()!=1||!StorageTransfer.accepts(stack))return false;
        var port=host.get();
        if(port==null)return false;
        var result=StorageTransfer.transfer((ServerPlayer)player,port,stack,
            exporting()?StorageTransfer.Mode.EXPORT:StorageTransfer.Mode.IMPORT);
        state.set(STATUS,switch(result.status()){
            case MOVED->2;case EMPTY->3;case FULL->4;case UNSUPPORTED->5;case DENIED->6;
        });
        setMoved(result.moved());
        item.setChanged();observed=stack.copy();
        menu.broadcastChanges();return result.status()!=StorageTransfer.Status.DENIED&&result.status()!=StorageTransfer.Status.UNSUPPORTED;
    }

    /** Only dedicated or packed carriers take this shortcut; empty placeable workshops follow normal stock routing. */
    public ItemStack quickMoveFrom(Player player,Slot source){
        if(!active(player)||slot.hasItem()||!source.mayPickup(player)
                ||!StorageTransfer.shouldAutoDock(source.getItem())||!accepts(source.getItem()))return ItemStack.EMPTY;
        var before=source.getItem().copy();
        var taken=source.remove(1);
        if(taken.isEmpty())return ItemStack.EMPTY;
        slot.setByPlayer(taken);source.onTake(player,taken);menu.broadcastChanges();return before;
    }

    /** Destination is the owning menu's exact 36-slot player range, never the appended dock. */
    public ItemStack quickMoveOut(Player player,Predicate<ItemStack> destination){
        if(!active(player)||!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        var stack=slot.getItem();var before=stack.copy();
        if(!destination.test(stack))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(player,stack);menu.broadcastChanges();return before;
    }
}
