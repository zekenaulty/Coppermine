package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.*;

public final class GolemMobilityMenu extends AbstractContainerMenu {
    public static final int OPEN=9;
    private final AbstractMechanicalGolemEntity worker;
    private final net.minecraft.world.level.Level view;
    public final BlockPos pos;
    public static boolean open(ServerPlayer player,AbstractMechanicalGolemEntity worker){
        worker.mobility.owner(player);
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new GolemMobilityMenu(id,inv,worker.getBlockPos()),Component.literal("Golem power and routes")),worker.getBlockPos());return true;
    }
    public GolemMobilityMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos());}
    public GolemMobilityMenu(int id,Inventory inv,BlockPos pos){
        super(MobileGolemContent.MENU.get(),id);this.pos=pos;view=inv.player.level();
        worker=inv.player.level().getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity d?d:null;
        var fittings=worker==null?new ItemStackHandler(2):worker.mobility.fittings;
        for(int i=0;i<2;i++)addSlot(new SlotItemHandler(fittings,i,20+i*60,35){
            @Override public boolean mayPickup(Player p){var d=worker();return d!=null&&!d.mobility.away();}
            @Override public boolean mayPlace(ItemStack item){var d=worker();return d!=null&&!d.mobility.away()&&d.mobility.fittings.isItemValid(getSlotIndex(),item);}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,158+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,216));
    }
    public AbstractMechanicalGolemEntity worker(){return worker!=null?worker:view.getBlockEntity(pos) instanceof AbstractMechanicalGolemEntity d?d:null;}
    @Override public boolean stillValid(Player p){return worker!=null&&!worker.isRemoved()&&Container.stillValidBlockEntity(worker,p)&&(!(p instanceof ServerPlayer sp)||IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND));}
    @Override public boolean clickMenuButton(Player p,int button){
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
        switch(button){
            case 0->{if(worker.getBlockState().getBlock() instanceof AbstractMechanicalGolemBlock b)b.openGolemMenu(sp,pos,worker);}
            case 1->worker.mobility.configure(sp);
            case 2->worker.mobility.nextMode();
            case 3->worker.mobility.recall();
            case 4->worker.mobility.clearPorts();
            case 5->worker.mobility.sample(p.getMainHandItem());
            case 6->worker.mobility.sample(ItemStack.EMPTY);
            default->{return false;}
        }
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=slots.size()||worker.mobility.away())return ItemStack.EMPTY;
        var slot=slots.get(index);var item=slot.getItem();if(item.isEmpty())return ItemStack.EMPTY;var copy=item.copy();
        if(index<2){if(!moveItemStackTo(item,2,38,true))return ItemStack.EMPTY;}
        else if(!moveItemStackTo(item,0,2,false))return ItemStack.EMPTY;
        if(item.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}
