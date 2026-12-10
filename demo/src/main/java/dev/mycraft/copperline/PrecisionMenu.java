package dev.mycraft.copperline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class PrecisionMenu extends AbstractContainerMenu {
    public final PrecisionExtractorEntity extractor;
    public final BlockPos pos;
    public int selected;
    private final Inventory inventory;
    public PrecisionMenu(int id,Inventory inv,PrecisionExtractorEntity e){this(id,inv,e.getBlockPos());}
    public PrecisionMenu(int id,Inventory inv,RegistryFriendlyByteBuf b){this(id,inv,b.readBlockPos());}
    private PrecisionMenu(int id,Inventory inv,BlockPos p){
        super(PrecisionContent.MENU.get(),id);pos=p;inventory=inv;
        extractor=inv.player.level().getBlockEntity(p) instanceof PrecisionExtractorEntity e?e:null;
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)palette(inv,9+row*9+col,8+col*18,170+row*18);
        for(int col=0;col<9;col++)palette(inv,col,8+col*18,228);
        addDataSlot(new DataSlot(){public int get(){return selected;}public void set(int n){selected=n;}});
    }
    private void palette(Inventory inv,int i,int x,int y){addSlot(new Slot(inv,i,x,y){@Override public boolean mayPickup(Player p){return false;}@Override public boolean mayPlace(ItemStack s){return false;}});}
    public boolean editable(Player p){return p==inventory.player&&p.containerMenu==this&&stillValid(p)&&p instanceof ServerPlayer sp&&IntegrationContent.mayModify(sp,pos,InteractionHand.MAIN_HAND);}
    @Override public boolean stillValid(Player p){return extractor!=null&&!extractor.isRemoved()&&p.canInteractWithBlock(pos,0)&&p.level().getBlockEntity(pos)==extractor;}
    @Override public void clicked(int id,int button,ClickType type,Player p){
        if(id>=0&&id<slots.size()&&editable(p)){var s=slots.get(id).getItem();if(!s.isEmpty()){extractor.policy.ghosts[selected]=s.copyWithCount(1);extractor.changed();}}
    }
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
    @Override public boolean clickMenuButton(Player p,int id){
        if(!editable(p))return false;var policy=extractor.policy;
        if(id>=100&&id<109)selected=id-100;
        else switch(id){
            case 0->policy.mode=ExtractionPolicy.Mode.values()[(policy.mode.ordinal()+1)%4];
            case 1->policy.waitForBatch=!policy.waitForBatch;
            case 2->policy.redstone=ExtractionPolicy.Redstone.values()[(policy.redstone.ordinal()+1)%4];
            case 3->policy.ghosts[selected]=ItemStack.EMPTY;
            case 4->{var s=policy.ghosts[selected];if(!s.isEmpty())s.setCount(Math.max(1,s.getCount()-1));}
            case 5->{var s=policy.ghosts[selected];if(!s.isEmpty())s.setCount(Math.min(64,s.getCount()+1));}
            case 6->policy.amount=switch(policy.amount){case 1->8;case 8->16;case 16->64;default->1;};
            case 8->extractor.releaseRoute();
            case 7->policy.stockLimit=switch(policy.stockLimit){case 0->16;case 16->32;case 32->64;default->0;};
            default->{return false;}
        }
        policy.ratioIndex=0;extractor.changed();broadcastChanges();return true;
    }
}
