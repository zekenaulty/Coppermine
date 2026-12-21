package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** One open menu is bound to one physical block entity and one player. No stock or ingredients are involved. */
public final class CompactWaterMillMenu extends AbstractContainerMenu {
    private static final int MIN=0,MAX=1,TARGET=2,ACTUAL_LO=3,ACTUAL_HI=4,SU_LO=5,SU_HI=6,WET=7,STALL=8,EDIT=9,
            DEMAND_LO=10,DEMAND_HI=11,NETWORK_LO=12,NETWORK_HI=13,SEALED=14,REVERSED=15,N=16;
    /** Gear buttons are 2..8 (log2 of RPM); this one flips a sealed mill's direction. */
    public static final int REVERSE_BUTTON=9;
    private final Player viewer;
    private final BlockPos pos;
    private final CompactWaterMillEntity mill;
    private final ContainerData data;
    public CompactWaterMillMenu(int id,Inventory inv,CompactWaterMillEntity mill){this(id,inv,mill.getBlockPos(),mill);}
    public CompactWaterMillMenu(int id,Inventory inv,RegistryFriendlyByteBuf wire){this(id,inv,wire.readBlockPos(),null);}
    private CompactWaterMillMenu(int id,Inventory inv,BlockPos pos,CompactWaterMillEntity target){
        super(WaterMillContent.MENU.get(),id);
        this.viewer=inv.player;this.pos=pos.immutable();this.mill=target;
        this.data=target==null?new SimpleContainerData(N):new ContainerData(){
            @Override public int get(int i){return switch(i){
                case MIN->mill.minimumRpm();case MAX->mill.maximumRpm();case TARGET->mill.selectedRpm();
                case ACTUAL_LO->part(mill.getSpeed(),false);case ACTUAL_HI->part(mill.getSpeed(),true);
                case SU_LO->part(mill.availableBudget(),false);case SU_HI->part(mill.availableBudget(),true);
                case DEMAND_LO->part(mill.networkDemand(),false);case DEMAND_HI->part(mill.networkDemand(),true);
                case NETWORK_LO->part(mill.networkBudget(),false);case NETWORK_HI->part(mill.networkBudget(),true);
                case WET->mill.getGeneratedSpeed()!=0?1:0;case STALL->mill.isOverStressed()?1:0;
                case SEALED->mill.sealed()?1:0;case REVERSED->mill.reversed()?1:0;
                case EDIT->viewer instanceof ServerPlayer sp&&canEdit(sp)?1:0;
                default->0;};}
            @Override public void set(int i,int value){}
            @Override public int getCount(){return N;}
        };
        addDataSlots(data);
    }
    // Preserve fractional RPM and large configurable budgets even on a 16-bit container-data transport.
    private static int part(float v,boolean high){return (Float.floatToIntBits(v)>>>(high?16:0))&0xffff;}
    private float value(int lo){return Float.intBitsToFloat((data.get(lo)&0xffff)|((data.get(lo+1)&0xffff)<<16));}
    public int minimumRpm(){return data.get(MIN);}
    public int maximumRpm(){return data.get(MAX);}
    public int selectedRpm(){return data.get(TARGET);}
    public float actualRpm(){return value(ACTUAL_LO);}
    public float availableBudget(){return value(SU_LO);}
    public float networkDemand(){return value(DEMAND_LO);}
    public float networkBudget(){return value(NETWORK_LO);}
    public boolean hasDriveWater(){return data.get(WET)!=0;}
    public boolean stalled(){return data.get(STALL)!=0;}
    public boolean mayEdit(){return data.get(EDIT)!=0;}
    public boolean sealed(){return data.get(SEALED)!=0;}
    public boolean reversed(){return data.get(REVERSED)!=0;}
    public static int buttonFor(int rpm){return Integer.numberOfTrailingZeros(rpm);}
    private boolean present(Player p){
        return p==viewer && p.level()==mill.getLevel() && !mill.isRemoved() && p.canInteractWithBlock(pos,0)
                && p.level().hasChunkAt(pos) && p.level().getBlockEntity(pos)==mill;
    }
    private boolean canEdit(ServerPlayer p){return present(p)&&IntegrationContent.mayModify(p,pos,InteractionHand.MAIN_HAND);}
    @Override public boolean stillValid(Player p){
        return mill==null?p==viewer:present(p)&&p instanceof ServerPlayer sp&&Copperline.canUse(sp,pos,InteractionHand.MAIN_HAND);
    }
    @Override public boolean clickMenuButton(Player p,int id){
        if(mill==null||!(p instanceof ServerPlayer sp)||sp.containerMenu!=this||!stillValid(sp)||id<2||id>REVERSE_BUTTON)return false;
        if(!canEdit(sp)){sp.displayClientMessage(Component.translatable("gui.coppermine.water_mill.denied"),true);return false;}
        if(id==REVERSE_BUTTON){
            boolean applied=mill.sealed()&&mill.setReversed(!mill.reversed());
            if(applied)broadcastChanges();
            return applied;
        }
        int rpm=1<<id;
        if(rpm<minimumRpm()||rpm>maximumRpm())return false;
        boolean applied=mill.setSelectedRpm(rpm);
        if(applied)broadcastChanges();
        return applied;
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
}
