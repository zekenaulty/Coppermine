package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class AdvancedRefineryMenu extends AbstractContainerMenu {
    private final AdvancedRefineryEntity plant;
    private final BlockPos pos;
    private final ContainerData data;
    /** Client-side view switch. The kiln bay slots are read-only, so the server needs no copy of it. */
    public boolean kilnView;
    public static final int BAY_FIRST=39,BAY_COLUMNS=8;
    public AdvancedRefineryMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),null);}
    public AdvancedRefineryMenu(int id,Inventory inv,AdvancedRefineryEntity be){this(id,inv,be.getBlockPos(),be);}
    private AdvancedRefineryMenu(int id,Inventory inv,BlockPos at,AdvancedRefineryEntity be){
        super(AdvancedWorksContent.PLANT_MENU.get(),id);pos=at;plant=be;
        var mesh=be==null?new net.neoforged.neoforge.items.ItemStackHandler(3):be.meshes;
        for(int i=0;i<3;i++)addSlot(new SlotItemHandler(mesh,i,24+56*i,32){
            @Override public boolean mayPlace(ItemStack s){return be==null?RefineryMesh.of(s)!=RefineryMesh.NONE:super.mayPlace(s);}
            @Override public boolean isActive(){return !kilnView;}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,142+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,200));
        // The batch in the installed kiln: shown, never handled. Results return to the shared drawer.
        var bay=be==null?new net.neoforged.neoforge.items.ItemStackHandler(AdvancedRefineryEntity.KILN_BAY):be.kilnBay;
        for(int i=0;i<AdvancedRefineryEntity.KILN_BAY;i++)addSlot(new SlotItemHandler(bay,i,21+18*(i%BAY_COLUMNS),20+18*(i/BAY_COLUMNS)){
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return false;}
            @Override public boolean isActive(){return kilnView;}
        });
        data=be==null?new SimpleContainerData(14):new ContainerData(){
            public int get(int i){return switch(i){case 13->be.andesiteEnabled?1:0;case 10->be.kilnStacks();case 11->be.kilnItems();case 12->be.kilnProgress();case 0->be.water.getFluidAmount();case 1->be.lava.getFluidAmount();case 2->Math.round(Math.abs(be.getSpeed()));case 3->be.cobbleEnabled?1:0;case 4->be.deepslateEnabled?1:0;case 5->be.refiningEnabled?1:0;case 6->be.heatTicks();case 7->be.table().drawerSlots();case 8->be.isOverStressed()?1:0;default->be.getLevel().hasNeighborSignal(at)?1:0;};}
            public void set(int i,int v){}public int getCount(){return 14;}
        };addDataSlots(data);
    }
    public int value(int i){return data.get(i);}
    @Override public boolean stillValid(Player p){return plant==null?p.level().isClientSide:!plant.isRemoved()&&net.minecraft.world.Container.stillValidBlockEntity(plant,p)&&plant.table().canOpen(p);}
    @Override public boolean clickMenuButton(Player p,int button){
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||p.containerMenu!=this||!getCarried().isEmpty()||!IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND))return false;
        if(button==0){sp.openMenu(plant.table(),pos);return true;}
        if(button==4){if(plant.canResetMachine())plant.resetMachine(sp);else sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Empty the drawer, finish pending work and drain both reservoirs before resetting. Fitted parts are returned."),true);broadcastChanges();return true;}
        if((button<1||button>3)&&button!=5)return false;plant.control(button);broadcastChanges();return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=BAY_FIRST)return ItemStack.EMPTY;var slot=slots.get(index);var s=slot.getItem();if(s.isEmpty())return ItemStack.EMPTY;var copy=s.copy();
        if(index<3){if(!moveItemStackTo(s,3,39,true))return ItemStack.EMPTY;}else if(!moveItemStackTo(s,0,3,false))return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}
