package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Seven read-only rows. An absolute list index keeps late edits tied to the original exact item. */
public final class DrawerReserveMenu extends AbstractContainerMenu implements StationNavigationMenu {
    public static final int ROWS=7, PREVIOUS=1, NEXT=2, BACK=3;
    private final ProjectTableEntity table;
    private final Player owner;
    private final StationNavigationState navigation;
    private final SimpleContainer samples=new SimpleContainer(ROWS);
    private final List<ItemStack> subjects=new ArrayList<>();
    private final DataSlot page=DataSlot.standalone(),more=DataSlot.standalone();
    private final Wide[] stock=new Wide[ROWS],floors=new Wide[ROWS],limits=new Wide[ROWS];
    private int serverPage;

    public static void open(ServerPlayer player,ProjectTableEntity table){
        player.openMenu(new StationMenuProvider((id,inv,p)->new DrawerReserveMenu(id,inv,table),
                Component.literal("Supply reserves")),table.getBlockPos());
    }
    public DrawerReserveMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){
        this(id,inv,(ProjectTableEntity)null);
        buf.readBlockPos();
    }
    DrawerReserveMenu(int id,Inventory inv,ProjectTableEntity table){
        super(ProjectTableContent.RESERVE_MENU.get(),id);
        this.table=table;owner=inv.player;
        if(table!=null){
            for(var s:table.reserveSubjects())addSubject(s);
            for(int i=0;i<table.drawerSlots();i++)addSubject(table.drawerPreview(ProjectTableEntity.GRID+i));
            for(var s:inv.items)addSubject(s);
        }
        for(int row=0;row<ROWS;row++){
            addSlot(new Slot(samples,row,-10000,-10000){
                @Override public boolean mayPickup(Player p){return false;}
                @Override public boolean mayPlace(ItemStack s){return false;}
                @Override public boolean isActive(){return false;}
            });
            final int r=row;
            stock[r]=new Wide(()->(int)Math.min(Integer.MAX_VALUE,table.physicalSupply(item(r))));
            floors[r]=new Wide(()->table.reserveStacks(item(r)));
            limits[r]=new Wide(()->table.maxReserveStacks(item(r)));
        }
        addDataSlot(page);addDataSlot(more);
        navigation=StationNavigationState.forTable(this,owner,()->this.table,
            ()->StationNavigationState.Destination.RESERVES,destination->destination==StationNavigationState.Destination.RESERVES);
        addDataSlots(navigation.data());
        if(table!=null)showPage(0);
    }
    private void addSubject(ItemStack s){
        if(!s.isEmpty()&&subjects.stream().noneMatch(old->ItemStack.isSameItemSameComponents(old,s)))subjects.add(s.copyWithCount(1));
    }
    private void showPage(int n){
        serverPage=n;page.set(n);more.set((n+1)*ROWS<subjects.size()?1:0);
        for(int r=0;r<ROWS;r++){
            int i=n*ROWS+r;
            samples.setItem(r,i<subjects.size()?subjects.get(i).copy():ItemStack.EMPTY);
        }
    }
    private final class Wide{
        final DataSlot lo,hi;
        Wide(IntSupplier get){
            lo=part(get,0);hi=part(get,16);
        }
        int get(){return (lo.get()&0xffff)|(hi.get()<<16);}
    }
    private DataSlot part(IntSupplier value,int offset){
        return addDataSlot(table==null?DataSlot.standalone():new DataSlot(){
            @Override public int get(){return (short)(value.getAsInt()>>>offset);}
            @Override public void set(int n){}
        });
    }
    public ItemStack item(int row){return samples.getItem(row);}
    public int stock(int row){return stock[row].get();}
    public int floor(int row){return floors[row].get();}
    public int limit(int row){return limits[row].get();}
    public int available(int row){return (int)Math.max(0,stock(row)-(long)floor(row)*item(row).getMaxStackSize());}
    public int page(){return page.get()&0xffff;}
    public boolean hasNext(){return more.get()!=0;}
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public boolean stillValid(Player p){
        return p==owner&&(table==null?p.level().isClientSide:
            (table.portable()||ProjectTableEntity.at(p.level(),table.getBlockPos())==table)&&table.stillValid(p)&&table.canOpen(p));
    }
    private boolean canEdit(ServerPlayer p){
        return p.containerMenu==this&&getCarried().isEmpty()&&stillValid(p)
                &&(table.portable()||IntegrationContent.mayModify(p,table.getBlockPos(),InteractionHand.MAIN_HAND));
    }
    boolean update(ServerPlayer p,int index,int stacks){
        if(!canEdit(p)||index<0||index>=subjects.size()||index/ROWS!=serverPage)return false;
        boolean ok=table.setReserveStacks(subjects.get(index),stacks);
        broadcastChanges();
        return ok;
    }
    @Override public boolean clickMenuButton(Player p,int button){
        if(StationNavigationState.handles(button))return navigation.click(p,button);
        if(!(p instanceof ServerPlayer sp)||p.containerMenu!=this||!stillValid(p))return false;
        if(button==BACK){sp.openMenu(table,table.getBlockPos());return true;}
        if(button==PREVIOUS&&serverPage>0)showPage(serverPage-1);
        else if(button==NEXT&&(serverPage+1)*ROWS<subjects.size())showPage(serverPage+1);
        else return false;
        broadcastChanges();return true;
    }
    @Override public void clicked(int slot,int button,ClickType type,Player p){}
    @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
}
