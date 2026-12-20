package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The gardener's tools, work status and tallies. Each pot owns its plant request. */
public final class GardenerGolemMenu extends DockedWorkerMenu {
    public static final int TOOLS_Y=26,HOE_X=130,SHEARS_X=156,TOOLS_FIRST=36;
    private final GardenerGolemEntity golem;
    private final BlockPos pos;
    public GardenerGolemMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),mirror(inv,buf,GardenerGolemEntity.class));}
    public GardenerGolemMenu(int id,Inventory inv,GardenerGolemEntity e){this(id,inv,e.getBlockPos(),e);}
    private GardenerGolemMenu(int id,Inventory inv,BlockPos p,GardenerGolemEntity server){
        super(GardenContent.GARDENER_MENU.get(),id);pos=p;
        golem=server!=null?server:inv.player.level().getBlockEntity(p) instanceof GardenerGolemEntity e?e:null;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,137+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,195));
        var tools=golem!=null?golem.tools:new net.neoforged.neoforge.items.ItemStackHandler(2);
        for(int i=0;i<2;i++)addSlot(new net.neoforged.neoforge.items.SlotItemHandler(tools,i,i==0?HOE_X:SHEARS_X,TOOLS_Y){
            @Override public boolean mayPickup(Player p){return golem!=null&&!golem.mobility.away();}
            @Override public boolean mayPlace(ItemStack item){return golem!=null&&!golem.mobility.away()&&super.mayPlace(item);}
        });
    }
    @Override GardenerGolemEntity subject(){return golem;}
    public GardenerGolemEntity golem(){return golem;}
    @Override public boolean stillValid(Player p){if(mounted())return validDock(p);return golem!=null&&!golem.isRemoved()&&p.canInteractWithBlock(pos,4);}
    @Override public boolean clickMenuButton(Player p,int button){
        if(button==WorkerProductionMenu.OPEN&&p instanceof net.minecraft.server.level.ServerPlayer sp&&stillValid(p)
                &&p.containerMenu==this&&getCarried().isEmpty()&&(mounted()||IntegrationContent.mayModify(sp,pos,net.minecraft.world.InteractionHand.MAIN_HAND)))
            return WorkerProductionMenu.open(sp,golem);
        if(mounted())return super.clickMenuButton(p,button);
        return button==GolemMobilityMenu.OPEN&&p instanceof net.minecraft.server.level.ServerPlayer sp&&stillValid(p)&&IntegrationContent.mayModify(sp,pos,net.minecraft.world.InteractionHand.MAIN_HAND)&&GolemMobilityMenu.open(sp,golem);
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(golem==null||golem.mobility.away())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;var s=slot.getItem();var copy=s.copy();
        if(index>=TOOLS_FIRST){if(!moveItemStackTo(s,0,TOOLS_FIRST,true))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(s,TOOLS_FIRST,TOOLS_FIRST+2,false))return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}
