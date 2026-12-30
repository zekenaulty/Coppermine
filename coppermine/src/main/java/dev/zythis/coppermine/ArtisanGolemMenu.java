package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Buttons: 0 clear, 1/2 previous/next recipe, 3 next mode, 4 open the buffer, 5 prepare missing sheets for this personal order. Slot 0 is the tool. */
public final class ArtisanGolemMenu extends DockedWorkerMenu implements StorageTransferMenu {
    public static final int CLEAR=0,PREV=1,NEXT=2,MODE=3,BUFFER=4,MAKE_HERE=5;
    private final ArtisanGolemEntity be;
    private final BlockPos pos;
    private final TransferDock transferDock;
    private final Player viewer;
    private final DataSlot makeHere = DataSlot.standalone();
    private ArtisanGolemEntity.PressChoice offered;
    public boolean canMakeHere() { return makeHere.get()!=0; }

    private final DataSlot pickup = DataSlot.standalone();
    public ArtisanGolemMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,buf.readBlockPos(),mirror(inv,buf,ArtisanGolemEntity.class));}
    public ArtisanGolemMenu(int id,Inventory inv,ArtisanGolemEntity e){this(id,inv,e.getBlockPos(),e);}
    private ArtisanGolemMenu(int id,Inventory inv,BlockPos p,ArtisanGolemEntity server){
        super(ArtisanGolemContent.MENU.get(),id);pos=p;
        be=server!=null?server:inv.player.level().getBlockEntity(p) instanceof ArtisanGolemEntity e?e:null;
        var tool=be!=null?be.tool:new net.neoforged.neoforge.items.ItemStackHandler(1);
        addSlot(new SlotItemHandler(tool,0,152,26){
            @Override public boolean mayPlace(ItemStack s){return (be==null||!be.toolSlotLocked())&&(ArtisanGolemEntity.isTool(s)||OmniTool.is(s));}
            @Override public boolean mayPickup(Player player){return be==null||!be.toolSlotLocked();}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,12+18*col,137+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,12+18*col,195));
        transferDock=new TransferDock(this,inv.player,()->be==null?null:StorageTransfer.artisan(be),
            ()->be!=null&&!be.isRemoved(),186);
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
        viewer = inv.player;
        refreshFeedback();
        addDataSlot(pickup);
        addDataSlot(makeHere);
    }
    @Override ArtisanGolemEntity subject(){return be;}
    public ArtisanGolemEntity golem(){return be;}
    public BlockPos pos(){return pos;}
    @Override public boolean stillValid(Player p){if(mounted())return validDock(p);return be!=null&&!be.isRemoved()&&net.minecraft.world.Container.stillValidBlockEntity(be,p);}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public void broadcastChanges(){transferDock.refresh();refreshFeedback();super.broadcastChanges();}

    private void refreshFeedback() {
        if (!(viewer instanceof ServerPlayer player)) return;
        var choice = be==null || mounted() ? null : be.offerPressing();
        if (offered==null) offered=choice;
        makeHere.set(choice!=null && choice==offered ? 1 : 0);
        var last = be == null || mounted() ? null : be.recentPickup();
        if (last == null || !stillValid(player) || player.level() != be.getLevel()
                || !player.level().isLoaded(last.pos())
                || !Copperline.canUse(player, pos, InteractionHand.MAIN_HAND)
                || !Copperline.canUse(player, last.pos(), InteractionHand.MAIN_HAND)) {
            pickup.set(0);
            return;
        }
        // NeoForge sends a full int per slot. Keep the pair atomic, with no stacks or coordinates.
        int item = BuiltInRegistries.ITEM.getId(last.item());
        int block = BuiltInRegistries.BLOCK.getId(last.source());
        pickup.set(item > 0 && item <= 0xffff && block > 0 && block < 0xffff ? block << 16 | item : 0);
    }

    public List<Component> workReport() {
        var lines = be.workReport();
        int item = pickup.get() & 0xffff;
        int block = pickup.get() >>> 16;
        // A short-only connection would zero- or sign-extend the low word. Suppress either case.
        if (item > 0 && block > 0 && block < 0xffff) {
            lines.add(Component.literal("Last direct pickup · ")
                    .append(Component.translatable(BuiltInRegistries.ITEM.byId(item).getDescriptionId()))
                    .append(" from ").append(BuiltInRegistries.BLOCK.byId(block).getName()));
        }
        return lines;
    }
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide)clearContainer(player,transferDock.items());}
    @Override public boolean clickMenuButton(Player p,int b){
        if(b>=BACK&&b<=POTS)return super.clickMenuButton(p,b);
        if(TransferDock.handles(b))return transferDock.click(p,b);
        if(!(p instanceof ServerPlayer sp)||!stillValid(p)||!be.editable(sp))return false;
        if(b==WorkerProductionMenu.OPEN)return WorkerProductionMenu.open(sp,be);
        if(b==CLEAR||b==PREV||b==NEXT||b==MODE)be.commission(sp);
        switch(b){
            case CLEAR->be.select(ItemStack.EMPTY,null);
            case PREV,NEXT->be.cycle(b==PREV?-1:1);
            case MODE->be.nextMode();
            case MAKE_HERE->{
                if (!mounted() && be.makeSheetsHere(offered)) return true;
                sp.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Check the press line and put enough spare Brass Ingots in the Artisan’s buffer."),true);
                return false;
            }
            case BUFFER->sp.openMenu(be.buffer(),pos);
            default->{return false;}
        }
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!stillValid(p)||index<0||index>=slots.size())return ItemStack.EMPTY;
        if(index==transferDock.slotIndex())return transferDock.quickMoveOut(p,s->moveItemStackTo(s,1,37,true));
        if(be.toolSlotLocked())return ItemStack.EMPTY;
        var slot=slots.get(index);var s=slot.getItem();if(s.isEmpty())return ItemStack.EMPTY;var copy=s.copy();
        if(index==0){if(!moveItemStackTo(s,1,37,true))return ItemStack.EMPTY;}
        else if((!ArtisanGolemEntity.isTool(s)&&!OmniTool.is(s))||!moveItemStackTo(s,0,1,false))return ItemStack.EMPTY;
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();return copy;
    }
}
