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

/** Changes only the server's next admission order and the visible output ports. No inventory is transferred. */
@EventBusSubscriber(modid="mycraft",bus=EventBusSubscriber.Bus.MOD)
public final class QuarryOrderMenu extends AbstractContainerMenu {
    public static final MenuType<QuarryOrderMenu> TYPE=IMenuTypeExtension.create(QuarryOrderMenu::new);
    @SubscribeEvent public static void register(RegisterEvent event){event.register(Registries.MENU,Copperline.id("quarry_order"),()->TYPE);}
    private final QuarryRefineryEntity refinery;
    private final Player owner;
    private final BlockPos at;
    private final ContainerData state;
    public QuarryOrderMenu(int id,Inventory inv,QuarryRefineryEntity machine){this(id,inv,machine.getBlockPos(),machine);}
    public QuarryOrderMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    private QuarryOrderMenu(int id,Inventory inv,BlockPos at,QuarryRefineryEntity machine){
        super(TYPE,id);owner=inv.player;this.at=at.immutable();refinery=machine;
        state=machine==null?new SimpleContainerData(2):new ContainerData(){
            public int get(int n){return n==0?machine.productionOrder():owner instanceof ServerPlayer sp&&editable(sp)?1:0;}
            public void set(int i,int v){}
            public int getCount(){return 2;}
        };addDataSlots(state);
    }
    public int order(){return state.get(0);}
    public boolean mayEdit(){return state.get(1)!=0;}
    private boolean present(Player p){return p==owner&&(refinery==null||p.level()==refinery.getLevel()&&!refinery.isRemoved()
            &&p.canInteractWithBlock(at,0)&&p.level().hasChunkAt(at)&&p.level().getBlockEntity(at)==refinery);}
    private boolean editable(ServerPlayer p){return present(p)&&IntegrationContent.mayModify(p,at,InteractionHand.MAIN_HAND);}
    @Override public boolean stillValid(Player p){return present(p)&&(refinery==null||p instanceof ServerPlayer sp&&Copperline.canUse(sp,at,InteractionHand.MAIN_HAND));}
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player p,int id){
        if(refinery==null||!(p instanceof ServerPlayer sp)||p.containerMenu!=this||!stillValid(p)||!editable(sp))return false;
        if(refinery.setOrder(id)){broadcastChanges();return true;}return false;
    }
}
