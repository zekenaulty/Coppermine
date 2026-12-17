package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** The four displayed stacks are icons only. Pickup exchanges one actual, fully packed dock with the cursor. */
public final class BeltDockMenu extends AbstractContainerMenu implements StationNavigationMenu, StationPlayerMenu {
    private final BeltDocks docks;
    private final Player owner;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    private final SimpleContainer icons=new SimpleContainer(4);
    public final int garden;
    public CompoundTag snapshot=new CompoundTag();
    private long nextView;

    static boolean open(ServerPlayer player,BeltDocks docks,int garden){
        if(docks==null||!docks.valid(player)||!player.containerMenu.getCarried().isEmpty()
                ||garden!=-1&&!(docks.worker(garden) instanceof GardenerGolemEntity))return false;
        return player.openMenu(new StationMenuProvider((id,inv,p)->new BeltDockMenu(id,inv,docks,garden),
            Component.literal(garden<0?"Golems":"Garden pots")),buf->buf.writeInt(garden)).isPresent();
    }
    public BeltDockMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,null,buf.readInt());}
    BeltDockMenu(int id,Inventory inv,BeltDocks host,int garden){
        super(CoordinatorContent.DOCKS.get(),id);docks=host;owner=inv.player;this.garden=garden;
        for(int i=0;i<4;i++)addSlot(new Slot(icons,i,8,24+i*23){
            @Override public boolean mayPlace(ItemStack stack){return false;}
            @Override public boolean mayPickup(Player player){return false;}
        });
        for(int i=0;i<36;i++)addSlot(StationPlayerInventory.playerSlot(inv,(i+9)%36,25+18*(i%9),
            i<27?148+18*(i/9):206,this::playerInventory));
        personal=new StationPlayerInventory(this,inv,4,new StationPlayerInventory.Layout(212,25,148,206,94),
            ()->host==null?ItemStack.EMPTY:host.host.belt(),this::installFirst);
        for(var slot:personal.slots())addSlot(slot);
        addDataSlots(personal.data());
        navigation=StationNavigationState.forTable(this,owner,()->host==null?null:host.host.table(),
            ()->StationNavigationState.Destination.GOLEMS,d->false);
        addDataSlots(navigation.data());
    }
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public StationPlayerInventory playerInventory(){return personal;}
    @Override public boolean stillValid(Player player){
        return player==owner&&(docks==null?player.level().isClientSide:docks.valid(player)
            &&(garden<0||docks.worker(garden) instanceof GardenerGolemEntity));
    }
    void request(ServerPlayer sp,ItemStack sample){
        if(sp.containerMenu==this&&stillValid(sp)&&garden<0&&getCarried().isEmpty())
            CoordinatorContent.open(sp,docks.host.table(),sample.isEmpty()?ItemStack.EMPTY:sample.getItem().getDefaultInstance());
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(!stillValid(p)||p.containerMenu!=this||!(p instanceof ServerPlayer sp))return false;
        if(StationNavigationState.handles(action))return navigation.click(p,action);
        if(StationPlayerInventory.handlesAction(action))return personal.click(p,action);
        if(!getCarried().isEmpty())return false;
        if(action==0)return garden<0?CoordinatorContent.open(sp,docks.host.table()):open(sp,docks,-1);
        if(action>=1&&action<=4)return DockedWorkerMenu.open(sp,docks,garden,action-1);
        if(action>=5&&action<=8&&garden<0)return open(sp,docks,action-5);
        return false;
    }
    private boolean installFirst(ItemStack stack){
        if(docks==null||!stillValid(owner)||docks.host.refinery().engines.empty())return false;
        for(int i=0;i<4;i++)if(docks.mount(garden,i,stack)){stack.shrink(1);nextView=0;return true;}
        return false;
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){
        if(!stillValid(player)||player.containerMenu!=this||slot>=slots.size())return;
        if(slot>=0&&slot<4){
            if(docks==null||type!=ClickType.PICKUP||button<0||button>1)return;
            var stack=getCarried();
            if(stack.isEmpty())setCarried(docks.remove(garden,slot));
            else if(!docks.host.refinery().engines.empty()&&docks.mount(garden,slot,stack))stack.shrink(1);
            nextView=0;broadcastChanges();return;
        }
        if(slot>=0&&!getSlot(slot).isActive()||personal.clicked(slot,button,type,player))return;
        super.clicked(slot,button,type,player);
    }
    @Override public boolean canDragTo(Slot slot){return slot.index>=4&&slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.index>=4&&slot.isActive()&&super.canTakeItemForPickAll(stack,slot);}
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(docks==null||i<4||i>=slots.size()||p.containerMenu!=this||!stillValid(p)||!getSlot(i).isActive())return ItemStack.EMPTY;
        if(personal.handlesQuickMove(i))return personal.quickMove(p,i,s->moveItemStackTo(s,4,40,true));
        var slot=getSlot(i);if(!slot.mayPickup(p)||!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var old=stack.copy();
        if(!installFirst(stack)&&(!personal.showingBelt()||!personal.moveToBelt(stack)))return ItemStack.EMPTY;
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        return old;
    }
    @Override public void broadcastChanges(){
        personal.refresh();
        if(docks!=null&&owner instanceof ServerPlayer sp&&sp.containerMenu==this&&stillValid(sp)&&sp.level().getGameTime()>=nextView){
            nextView=sp.level().getGameTime()+5;
            var data=new CompoundTag();data.putInt("RPM",docks.rpm);data.putBoolean("Running",docks.host.running());
            data.putBoolean("Engine",!docks.host.refinery().engines.empty());
            data.putBoolean("Hub",HubContent.isHub(owner.level()));
            data.putBoolean("Coordinator",docks.host.table().hasModule(StationModule.COORDINATOR));
            var book=docks.host.table().coordinator();
            data.putInt("Queued",book.size());data.putInt("Capacity",book.limit());
            for(int i=0;i<4;i++){
                var icon=docks.icon(garden,i);
                if(!ItemStack.matches(icon,icons.getItem(i)))icons.setItem(i,icon);
                if(icon.isEmpty())continue;
                if(garden<0){
                    var w=docks.worker(i);
                    var job=w.stationJob();
                    String state=job!=null?"#"+job.orderId()+" · "+w.reportAction():w.dispatchAvailability();
                    if(w.hasPersonalOrder()||w.dispatchPaid())state=w.reportAction();
                    if(w instanceof GardenerGolemEntity&&state.equals(GardenerGolemEntity.RIPENING))state="Tending pots";
                    if(!docks.canRemove(-1,i))data.putString("Removal"+i,w instanceof GardenerGolemEntity
                            ?"Remove the pots before undocking this Gardener.":"Finish or cancel the order before undocking.");
                    data.putString("Row"+i,state);
                }else data.putString("Row"+i,docks.pot(garden,i).status());
            }
            if(!data.equals(snapshot)){snapshot=data;PacketDistributor.sendToPlayer(sp,new CoordinatorMenu.View(containerId,data));}
        }
        super.broadcastChanges();
    }
}
