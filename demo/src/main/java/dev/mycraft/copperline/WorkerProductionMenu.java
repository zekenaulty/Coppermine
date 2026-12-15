package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** All workers use the same stock editor. Full-width item totals travel in four vanilla short data slots. */
public final class WorkerProductionMenu extends AbstractContainerMenu {
    public static final int OPEN=8;
    private final AbstractMechanicalGolemEntity worker;
    private final ContainerData counts;
    public final ProductionSettings initialSettings;
    public final ItemStack target;
    public final BlockPos pos;
    public final boolean onBelt;

    public static boolean open(ServerPlayer player, AbstractMechanicalGolemEntity worker){
        var settings=worker.personalProduction();
        var sample=worker.productionTarget().copy();
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new WorkerProductionMenu(id,inv,worker,settings,sample),
            Component.literal("Production order")),buf->{
                buf.writeBlockPos(worker.getBlockPos());buf.writeBoolean(settings.policy()==ProductionPolicy.KEEP_STOCK);
                buf.writeVarInt(settings.quantity());ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,sample);buf.writeBoolean(worker.beltMounted());
            });
        return true;
    }
    public WorkerProductionMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        pos=buf.readBlockPos();worker=null;
        initialSettings=new ProductionSettings(buf.readBoolean()?ProductionPolicy.KEEP_STOCK:ProductionPolicy.CONTINUOUS,buf.readVarInt());
        target=ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);onBelt=buf.readBoolean();
        counts=new SimpleContainerData(8);addDataSlots(counts);
    }
    private WorkerProductionMenu(int id,Inventory inv,AbstractMechanicalGolemEntity golem,ProductionSettings settings,ItemStack sample){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        worker=golem;onBelt=golem.beltMounted();pos=golem.getBlockPos();initialSettings=settings;target=sample;
        counts=new ContainerData(){
            private long physical,pending,checkedAt=Long.MIN_VALUE;
            public int get(int index){
                var level=inv.player.level();
                if(checkedAt!=level.getGameTime()){
                    checkedAt=level.getGameTime();var at=worker.locateCandidateWorkstationPos();
                    var station=onBelt?worker.docks.host.refinery():at!=null&&level.getBlockEntity(at) instanceof GolemWorkstation ws&&ws.holdsWorkerLease(worker.workerId())?ws:null;
                    physical=ProductionSettings.physical(station,level,target);
                    pending=ProductionSettings.pending(station,level,target);
                }
                return (int)((index<4?physical:pending) >>> (16*(index%4)))&0xffff;
            }
            public void set(int i,int value){}
            public int getCount(){return 8;}
        };
        addDataSlots(counts);
    }
    public long units(boolean pending){
        int start=pending?4:0;long result=0;
        for(int i=0;i<4;i++)result|=(long)(counts.get(start+i)&0xffff)<<(16*i);
        return result;
    }
    @Override public boolean stillValid(Player player){
        return worker==null?player.level().isClientSide:onBelt?worker.dockValid(player):!worker.isRemoved()&&Container.stillValidBlockEntity(worker,player);
    }
    boolean editable(ServerPlayer player){
        return player.containerMenu==this&&stillValid(player)&&(onBelt||IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND));
    }
    void apply(ServerPlayer player,ProductionSettings settings){
        if(!editable(player))return;
        worker.configureProduction(settings);
        reopenWorker(player);
    }
    private void reopenWorker(ServerPlayer player){
        if(onBelt){DockedWorkerMenu.open(player,worker.docks,-1,worker.dockSlot);return;}
        if(worker.getBlockState().getBlock() instanceof AbstractMechanicalGolemBlock block)
            block.openGolemMenu(player,pos,worker);
    }
    @Override public boolean clickMenuButton(Player player,int button){
        if(!onBelt&&button==GolemMobilityMenu.OPEN&&player instanceof ServerPlayer sp&&editable(sp))return GolemMobilityMenu.open(sp,worker);
        if(button!=0||!(player instanceof ServerPlayer sp)||!editable(sp))return false;
        reopenWorker(sp);return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}
