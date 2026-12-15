package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Production order and explicit supplies transfer; running jobs remain owned by the refinery. */
@EventBusSubscriber(modid="mycraft",bus=EventBusSubscriber.Bus.MOD)
public final class QuarryOrderMenu extends AbstractContainerMenu implements StorageTransferMenu {
    public static final MenuType<QuarryOrderMenu> TYPE=IMenuTypeExtension.create(QuarryOrderMenu::new);
    @SubscribeEvent public static void register(RegisterEvent event){event.register(Registries.MENU,Copperline.id("quarry_order"),()->TYPE);}
    private final QuarryRefineryEntity refinery;
    public final RefineryOverflow.View overflow=new RefineryOverflow.View();
    private final Player owner;
    private final BlockPos at;
    private final ContainerData state;
    private final TransferDock transferDock;
    public QuarryOrderMenu(int id,Inventory inv,QuarryRefineryEntity machine){this(id,inv,machine.getBlockPos(),machine);}
    public QuarryOrderMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    private QuarryOrderMenu(int id,Inventory inv,BlockPos at,QuarryRefineryEntity machine){
        super(TYPE,id);owner=inv.player;this.at=at.immutable();refinery=machine;
        state=machine==null?new SimpleContainerData(2):new ContainerData(){
            public int get(int n){return n==0?machine.productionOrder():owner instanceof ServerPlayer sp&&editable(sp)?1:0;}
            public void set(int i,int v){}
            public int getCount(){return 2;}
        };addDataSlots(state);
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,28+18*col,149+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,28+18*col,207));
        transferDock=new TransferDock(this,owner,()->refinery==null?null:StorageTransfer.quarry(refinery),
            ()->refinery!=null&&!refinery.isRemoved(),218);
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
    }
    public int order(){return state.get(0);}
    public boolean mayEdit(){return state.get(1)!=0;}
    private boolean present(Player p){return p==owner&&(refinery==null||p.level()==refinery.getLevel()&&!refinery.isRemoved()
            &&p.canInteractWithBlock(at,0)&&p.level().hasChunkAt(at)&&p.level().getBlockEntity(at)==refinery);}
    private boolean editable(ServerPlayer p){return present(p)&&IntegrationContent.mayModify(p,at,InteractionHand.MAIN_HAND);}
    @Override public boolean stillValid(Player p){return present(p)&&(refinery==null||p instanceof ServerPlayer sp&&Copperline.canUse(sp,at,InteractionHand.MAIN_HAND));}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public void broadcastChanges(){transferDock.refresh();super.broadcastChanges();
        if(refinery!=null&&owner instanceof ServerPlayer sp&&sp.containerMenu==this)
            overflow.update(sp,containerId,refinery.overflowView());
    }
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide)clearContainer(player,transferDock.items());}
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(i==transferDock.slotIndex())return transferDock.quickMoveOut(p,s->moveItemStackTo(s,0,36,true));
        if(i>=0&&i<36&&transferDock.available()&&StorageTransfer.shouldAutoDock(getSlot(i).getItem()))return transferDock.quickMoveFrom(p,getSlot(i));
        return ItemStack.EMPTY;
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(TransferDock.handles(id))return transferDock.click(p,id);
        if(refinery==null||!(p instanceof ServerPlayer sp)||p.containerMenu!=this||!stillValid(p)||!editable(sp))return false;
        var mode=RefineryOverflow.Mode.button(id);
        if(mode!=null&&(!getCarried().isEmpty()||sp.isSpectator()||!sp.isAlive()))return false;
        if(mode!=null?refinery.setOverflow(mode):refinery.setOrder(id)){broadcastChanges();return true;}return false;
    }
}
