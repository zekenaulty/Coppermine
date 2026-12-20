package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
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

/** One editor for a placed worker, a Work Belt dock or a companion. Each total spans four vanilla short slots. */
public final class WorkerProductionMenu extends AbstractContainerMenu {
    public static final int OPEN=8, BACK=0, PREVIOUS=1, NEXT=2, CLEAR=3, AUTO=4;
    private final AbstractMechanicalGolemEntity worker;
    private final CompanionGolem companion;
    private final ContainerData counts;
    private final int companionId;
    private final String initialStatus;
    public final ProductionSettings initialSettings;
    public final ItemStack target;
    public final RecipeChoice recipe;
    /** The server refreshes the editor on each target or recipe change. Automatic choices can change each batch. */
    public record RecipeChoice(int total,int index,ResourceLocation pinned){
        static RecipeChoice of(ServerPlayer player,CompanionGolem companion){
            if(companion==null)return new RecipeChoice(0,-1,null);
            var order=companion.workshop().production;
            var choices=order.recipes(player.serverLevel());
            var pinned=order.recipePinned()?order.selectedRecipe():null;
            return new RecipeChoice(choices.size(),pinned==null?-1:choices.indexOf(pinned),pinned);
        }
    }
    public final BlockPos pos;
    public final boolean onBelt,selectsTarget;

    public static boolean open(ServerPlayer player, AbstractMechanicalGolemEntity worker){
        return open(player,worker,null,worker.personalProduction(),worker.productionTarget().copy());
    }
    static boolean open(ServerPlayer player,CompanionGolem companion){
        if(!companion.canUseWorkshop(player))return false;
        var order=companion.workshop().production;
        return open(player,null,companion,order.settings(),order.target());
    }
    private static boolean open(ServerPlayer player,AbstractMechanicalGolemEntity worker,CompanionGolem companion,
                                ProductionSettings settings,ItemStack sample){
        var title=Component.literal(companion==null?"Production order":"Companion production");
        var recipe=RecipeChoice.of(player,companion);
        return player.openMenu(new SimpleMenuProvider((id,inv,p)->new WorkerProductionMenu(id,inv,worker,companion,settings,sample,recipe),title),buf->{
            buf.writeBlockPos(worker==null?BlockPos.ZERO:worker.getBlockPos());
            buf.writeInt(companion==null?-1:companion.getId());
            buf.writeBoolean(worker!=null&&worker.beltMounted());
            buf.writeBoolean(companion!=null||worker instanceof GardenerGolemEntity);
            buf.writeUtf(companion==null?worker.reportAction():companion.workshop().production.status());
            buf.writeEnum(settings.policy());buf.writeVarInt(settings.quantity());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,sample);
            buf.writeVarInt(recipe.total());buf.writeVarInt(recipe.index()+1);
            buf.writeNullable(recipe.pinned(),(b,value)->b.writeResourceLocation(value));
        }).isPresent();
    }
    public WorkerProductionMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        worker=null;companion=null;
        pos=buf.readBlockPos();companionId=buf.readInt();onBelt=buf.readBoolean();
        selectsTarget=buf.readBoolean();initialStatus=buf.readUtf();
        initialSettings=new ProductionSettings(buf.readEnum(ProductionPolicy.class),buf.readVarInt());
        target=ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        recipe=new RecipeChoice(buf.readVarInt(),buf.readVarInt()-1,buf.readNullable(b->b.readResourceLocation()));
        counts=new SimpleContainerData(12);addDataSlots(counts);
    }
    private WorkerProductionMenu(int id,Inventory inv,AbstractMechanicalGolemEntity golem,CompanionGolem mobile,
                                 ProductionSettings settings,ItemStack sample,RecipeChoice recipe){
        super(GolemContent.PRODUCTION_MENU.get(),id);
        this.recipe=recipe;
        worker=golem;companion=mobile;initialSettings=settings;target=sample;
        pos=golem==null?BlockPos.ZERO:golem.getBlockPos();companionId=mobile==null?-1:mobile.getId();
        onBelt=golem!=null&&golem.beltMounted();selectsTarget=mobile!=null||golem instanceof GardenerGolemEntity;
        initialStatus=mobile==null?golem.reportAction():mobile.workshop().production.status();
        counts=new ContainerData(){
            private long physical,pending,checkedAt=Long.MIN_VALUE;
            public int get(int index){
                var level=inv.player.level();
                if(checkedAt!=level.getGameTime()){
                    checkedAt=level.getGameTime();
                    if(companion!=null){
                        var order=companion.workshop().production;
                        physical=order.physical();pending=order.pending();
                    }else{
                        var at=onBelt?null:worker.locateCandidateWorkstationPos();
                        var station=onBelt?worker.docks.host.refinery():at!=null&&level.hasChunkAt(at)
                                &&level.getBlockEntity(at) instanceof GolemWorkstation ws&&ws.holdsWorkerLease(worker.workerId())?ws:null;
                        physical=ProductionSettings.physical(station,level,target);
                        pending=ProductionSettings.pending(station,level,target);
                    }
                }
                long total=index<4?physical:index<8?pending:companion==null?worker.remainingCrafts():companion.workshop().production.remaining();
                return (int)(total >>> (16*(index%4)))&0xffff;
            }
            public void set(int i,int value){}
            public int getCount(){return 12;}
        };
        addDataSlots(counts);
    }
    public boolean companion(){return companionId>=0;}
    public String status(Player player){
        if(companion()&&player.level().getEntity(companionId) instanceof CompanionGolem golem)return golem.productionStatus();
        if(!companion()&&!onBelt&&player.level().getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity golem)return golem.reportAction();
        return initialStatus;
    }
    public long remaining(){return total(8);}
    public long units(boolean pending){return total(pending?4:0);}
    private long total(int start){
        long result=0;
        for(int i=0;i<4;i++)result|=(long)(counts.get(start+i)&0xffff)<<(16*i);
        return result;
    }
    @Override public boolean stillValid(Player player){
        if(companion!=null)return companion.canUseWorkshop(player);
        return worker==null?player.level().isClientSide:onBelt?worker.dockValid(player):!worker.isRemoved()&&Container.stillValidBlockEntity(worker,player);
    }
    boolean editable(ServerPlayer player){
        return player.containerMenu==this&&stillValid(player)
                &&(companion!=null||onBelt||IntegrationContent.mayModify(player,pos,InteractionHand.MAIN_HAND));
    }
    void selectTarget(ServerPlayer player,ItemStack sample,ResourceLocation recipe){
        if(!selectsTarget||!editable(player))return;
        // A ghost only selects a type. Never retain components supplied by the client.
        var target=sample.isEmpty()?ItemStack.EMPTY:sample.getItem().getDefaultInstance();
        if(companion!=null){
            companion.workshop().production.select(player,target,recipe);
            open(player,companion);
        }else if(worker instanceof GardenerGolemEntity gardener){
            gardener.commission(player);gardener.selectHarvest(target);open(player,gardener);
        }
    }
    void apply(ServerPlayer player,ProductionSettings settings){
        if(!editable(player))return;
        if(companion!=null)companion.workshop().production.configure(settings);
        else worker.configureProduction(settings);
        reopenWorker(player);
    }
    private void reopenWorker(ServerPlayer player){
        if(companion!=null){companion.openControls(player);return;}
        if(onBelt){DockedWorkerMenu.open(player,worker.docks,-1,worker.dockSlot);return;}
        if(worker.getBlockState().getBlock() instanceof AbstractMechanicalGolemBlock block)
            block.openGolemMenu(player,pos,worker);
    }
    @Override public boolean clickMenuButton(Player player,int button){
        if(!(player instanceof ServerPlayer sp)||!editable(sp))return false;
        if(button==BACK)reopenWorker(sp);
        else if(button==CLEAR&&selectsTarget)selectTarget(sp,ItemStack.EMPTY,null);
        else if(button==AUTO&&companion!=null&&companion.workshop().production.recipePinned())
            selectTarget(sp,companion.workshop().production.target(),null);
        else if(companion!=null&&(button==PREVIOUS||button==NEXT)){
            companion.workshop().production.cycle(sp.serverLevel(),button==PREVIOUS?-1:1);
            open(sp,companion);
        }else if(companion==null&&!onBelt&&button==GolemMobilityMenu.OPEN)return GolemMobilityMenu.open(sp,worker);
        else return false;
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player,int slot){return ItemStack.EMPTY;}
}
