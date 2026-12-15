package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;

public final class ProcessGolemMenu extends DockedWorkerMenu {
    private final ProcessGolemEntity be;
    private final BlockPos pos;
    public ProcessGolemMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),mirror(inv,buf,ProcessGolemEntity.class));}
    public ProcessGolemMenu(int id,Inventory inv,ProcessGolemEntity e){this(id,inv,e.getBlockPos(),e);}
    private ProcessGolemMenu(int id,Inventory inv,BlockPos p,ProcessGolemEntity server){
        super(ProcessGolemContent.MENU.get(),id);pos=p;be=server!=null?server:inv.player.level().getBlockEntity(p) instanceof ProcessGolemEntity e?e:null;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,137+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,195));
    }
    @Override ProcessGolemEntity subject(){return be;}
    public ProcessGolemEntity golem(){return be;}
    public BlockPos pos(){return pos;}
    @Override public boolean stillValid(Player p){if(mounted())return validDock(p);return be!=null&&!be.isRemoved()&&net.minecraft.world.Container.stillValidBlockEntity(be,p);}
    @Override public boolean clickMenuButton(Player p,int b){
        if(b>=BACK&&b<=POTS)return super.clickMenuButton(p,b);
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||!be.editable(sp))return false;
        if(b==WorkerProductionMenu.OPEN)return WorkerProductionMenu.open(sp,be);
        if(b<0||b>2)return false;
        be.commission(sp);
        if(b==0)be.select(ItemStack.EMPTY,null);else be.cycle(b==1?-1:1);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
