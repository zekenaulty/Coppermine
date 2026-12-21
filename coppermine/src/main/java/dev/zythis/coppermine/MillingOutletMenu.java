package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.RegisterEvent;

/** A read-only inventory palette. Button packets select a server-owned inventory index, never a client item. */
@EventBusSubscriber(modid="coppermine",bus=EventBusSubscriber.Bus.MOD)
public final class MillingOutletMenu extends AbstractContainerMenu {
    public static final MenuType<MillingOutletMenu> TYPE=IMenuTypeExtension.create(MillingOutletMenu::new);
    public static final int CLEAR=6,SAMPLE=16;
    @SubscribeEvent public static void register(RegisterEvent event){
        event.register(Registries.MENU,ResourceLocation.fromNamespaceAndPath("coppermine","milling_outlet"),()->TYPE);
    }
    private final MillingColumnEntity mill;
    private final Inventory inv;
    private final BlockPos at;
    private final ContainerData state;
    public MillingOutletMenu(int id,Inventory inv,MillingColumnEntity mill){this(id,inv,mill.getBlockPos(),mill);}
    public MillingOutletMenu(int id,Inventory inv,RegistryFriendlyByteBuf wire){this(id,inv,wire.readBlockPos(),null);}
    private MillingOutletMenu(int id,Inventory inv,BlockPos at,MillingColumnEntity mill){
        super(TYPE,id);this.inv=inv;this.at=at.immutable();this.mill=mill;
        state=mill==null?new SimpleContainerData(4):new ContainerData(){
            public int get(int n){return switch(n){
                case 0->mill.productionOrder();case 1->inv.player instanceof ServerPlayer sp&&editable(sp)?1:0;
                case 2->mill.bottomItemId()&65535;case 3->(mill.bottomItemId()>>>16)&65535;default->0;};}
            public void set(int i,int value){}
            public int getCount(){return 4;}
        };
        addDataSlots(state);
        for(int row=0;row<4;row++)for(int col=0;col<9;col++){
            int index=row==3?col:9+9*row+col;
            addSlot(new DisplaySlot(inv,index,12+18*col,111+18*row+(row==3?3:0)));
        }
    }
    private static class DisplaySlot extends Slot {
        DisplaySlot(net.minecraft.world.Container inv,int id,int x,int y){super(inv,id,x,y);}
        @Override public boolean mayPickup(Player p){return false;}
        @Override public boolean mayPlace(ItemStack stack){return false;}
    }
    @Override public void clicked(int id,int btn,ClickType type,Player p){} // inspection only, no item or cursor transfers
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    public int order(){return state.get(0);}
    public boolean mayEdit(){return state.get(1)!=0;}
    public ItemStack sample(){int id=(state.get(2)&0xffff)|((state.get(3)&0xffff)<<16);
        return id==0?ItemStack.EMPTY:new ItemStack(BuiltInRegistries.ITEM.byId(id));}
    private boolean present(Player p){return p==inv.player&&p.level()==mill.getLevel()&&!mill.isRemoved()&&p.canInteractWithBlock(at,0)
            &&p.level().hasChunkAt(at)&&p.level().getBlockEntity(at)==mill;}
    private boolean editable(ServerPlayer sp){return present(sp)&&IntegrationContent.mayModify(sp,at,InteractionHand.MAIN_HAND);}
    @Override public boolean stillValid(Player p){return mill==null?p==inv.player:present(p)&&p instanceof ServerPlayer sp&&Copperline.canUse(sp,at,InteractionHand.MAIN_HAND);}
    @Override public boolean clickMenuButton(Player p,int id){
        if(mill==null||!(p instanceof ServerPlayer sp)||sp.containerMenu!=this||!stillValid(sp)||!editable(sp))return false;
        boolean changed;
        if(id>=1&&id<=5)changed=mill.setOrder(id);
        else if(id==CLEAR)changed=mill.setBottomSample(ItemStack.EMPTY);
        else if(id>=SAMPLE&&id<SAMPLE+36){
            var stack=inv.getItem(id-SAMPLE);if(stack.isEmpty())return false;
            changed=mill.setBottomSample(stack);
        }else return false;
        if(changed)broadcastChanges();return changed;
    }
}
