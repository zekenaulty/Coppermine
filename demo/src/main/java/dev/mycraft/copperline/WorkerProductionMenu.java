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
    private final CompanionGolem companion;
    public final int companionId;
    public final String initialStatus;
    public final boolean selectsTarget;
    private final ContainerData counts;
    public final ProductionSettings initialSettings;
    public final ItemStack target;
    public final BlockPos pos;

    public static boolean open(ServerPlayer player, AbstractMechanicalGolemEntity worker){
        var settings=worker.personalProduction();
        var sample=worker.productionTarget().copy();
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new WorkerProductionMenu(id,inv,worker,settings,sample),
            Component.literal("Production order")),buf->{
                buf.writeBlockPos(worker.getBlockPos());buf.writeInt(-1);buf.writeBoolean(worker instanceof GardenerGolemEntity);buf.writeUtf(worker.reportAction());buf.writeEnum(settings.policy());
                buf.writeVarInt(settings.quantity());ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,sample);
            });
        return true;
    }
    static boolean open(ServerPlayer player,CompanionGolem companion){
        if(!companion.canUseWorkshop(player))return false;
        var order=companion.workshop().production;var settings=order.settings();var sample=order.target();
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new WorkerProductionMenu(id,inv,null,companion,settings,sample),
                Component.literal("Companion production")),buf->{
            buf.writeBlockPos(BlockPos.ZERO);buf.writeInt(companion.getId());buf.writeBoolean(true);buf.writeUtf(order.status());buf.writeEnum(settings.policy());
            buf.writeVarInt(settings.quantity());ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,sample);
        });return true;
    }
    public WorkerProductionMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        pos=buf.readBlockPos();worker=null;companion=null;companionId=buf.readInt();selectsTarget=buf.readBoolean();initialStatus=buf.readUtf();
        initialSettings=new ProductionSettings(buf.readEnum(ProductionPolicy.class),buf.readVarInt());
        target=ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        counts=new SimpleContainerData(12);addDataSlots(counts);
    }
    private WorkerProductionMenu(int id,Inventory inv,AbstractMechanicalGolemEntity golem,ProductionSettings settings,ItemStack sample){
        this(id,inv,golem,null,settings,sample);
    }
    private WorkerProductionMenu(int id,Inventory inv,AbstractMechanicalGolemEntity golem,CompanionGolem mobile,ProductionSettings settings,ItemStack sample){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        worker=golem;companion=mobile;companionId=mobile==null?-1:mobile.getId();initialStatus=mobile==null?golem.reportAction():mobile.workshop().production.status();
        selectsTarget=mobile!=null||golem instanceof GardenerGolemEntity;
        pos=golem==null?BlockPos.ZERO:golem.getBlockPos();initialSettings=settings;target=sample;
        counts=new ContainerData(){
            private long physical,pending,checkedAt=Long.MIN_VALUE;
            public int get(int index){
                if(index>=8){long left=companion==null?worker.remainingCrafts():companion.workshop().production.remaining();return (int)(left >>> (16*(index-8)))&0xffff;}
                var level=inv.player.level();
                if(checkedAt!=level.getGameTime()){
                    checkedAt=level.getGameTime();
                    if(companion!=null){physical=companion.workshop().production.physical();pending=companion.workshop().production.pending();}
                    else {var at=worker.locateCandidateWorkstationPos();
                    var station=at!=null&&level.getBlockEntity(at) instanceof GolemWorkstation ws&&ws.holdsWorkerLease(worker.workerId())?ws:null;
                    physical=ProductionSettings.physical(station,level,target);
                    pending=ProductionSettings.pending(station,level,target);
                    }
                }
                return (int)((index<4?physical:pending) >>> (16*(index%4)))&0xffff;
            }
            public void set(int i,int value){}
            public int getCount(){return 12;}
        };
        addDataSlots(counts);
    }
    public long remaining(){long n=0;for(int i=0;i<4;i++)n|=(long)(counts.get(8+i)&0xffff)<<(16*i);return n;}
    public String status(Player player){
        if(companion!=null)return companion.workshop().production.status();
        return companionId>=0&&player.level().getEntity(companionId) instanceof CompanionGolem golem?golem.productionStatus():initialStatus;
    }
    boolean companion(){return companion!=null;}
    void selectCompanion(ServerPlayer player,ItemStack sample,net.minecraft.resources.ResourceLocation recipe){
        if(!editable(player))return;
        if(companion!=null){companion.workshop().production.select(player,sample,recipe);open(player,companion);}
        else if(worker instanceof GardenerGolemEntity gardener){gardener.commission(player);gardener.selectHarvest(sample);open(player,gardener);}
    }
    public long units(boolean pending){
        int start=pending?4:0;long result=0;
        for(int i=0;i<4;i++)result|=(long)(counts.get(start+i)&0xffff)<<(16*i);
        return result;
    }
    @Override public boolean stillValid(Player player){
        return companion!=null?companion.canUseWorkshop(player):worker==null?player.level().isClientSide:!worker.isRemoved()&&Container.stillValidBlockEntity(worker,player);
    }
    boolean editable(ServerPlayer player){
        return player.containerMenu==this&&stillValid(player)&&(companion!=null||IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND));
    }
    void apply(ServerPlayer player,ProductionSettings settings){
        if(!editable(player))return;
        if(companion!=null)companion.workshop().production.configure(settings);else worker.configureProduction(settings);
        reopenWorker(player);
    }
    private void reopenWorker(ServerPlayer player){
        if(companion!=null){companion.openControls(player);return;}
        if(worker.getBlockState().getBlock() instanceof AbstractMechanicalGolemBlock block)
            block.openGolemMenu(player,pos,worker);
    }
    @Override public boolean clickMenuButton(Player player,int button){
        if(companion!=null){
            if(!(player instanceof ServerPlayer sp)||!editable(sp))return false;
            if(button==0)reopenWorker(sp);
            else if(button==1||button==2){companion.workshop().production.cycle(sp.serverLevel(),button==1?-1:1);open(sp,companion);}
            else if(button==3)selectCompanion(sp,ItemStack.EMPTY,null);
            else return false;
            return true;
        }
        if(button==GolemMobilityMenu.OPEN&&player instanceof ServerPlayer sp&&editable(sp))return GolemMobilityMenu.open(sp,worker);
        if(button!=0||!(player instanceof ServerPlayer sp)||!editable(sp))return false;
        reopenWorker(sp);return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}
