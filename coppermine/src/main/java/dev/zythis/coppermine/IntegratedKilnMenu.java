package dev.zythis.coppermine;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.MachineItemSides.Mode;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.event.EventHooks;

/** Only the active furnace and the current 27-slot page are sent to each viewer. */
public final class IntegratedKilnMenu extends AbstractContainerMenu {
    private final IntegratedKilnEntity kiln;
    private final Player owner;
    private final ContainerData data;
    public static final int SIDES=4, RESET_SIDES=5, PREV_PAGE=6, SET_BASE=10;
    private static final Face[] FACES=Face.values();
    private static final Mode[] MODES=Mode.values();
    public static final int HEAT_BASE=7;
    // The batch mask covers every intake index (59 when lined) in 15-bit words: container data travels as shorts.
    private static final int HEAT_MODE=7+FACES.length,HEAT_STATE=HEAT_MODE+1,BATCH_STACKS=HEAT_STATE+1,BATCH_ITEMS=BATCH_STACKS+1,
            BATCH_MASK=BATCH_ITEMS+1,MASK_WORDS=(IntegratedKilnEntity.LINED+14)/15,ELECTRIC=BATCH_MASK+MASK_WORDS,
            CHARGE=ELECTRIC+1,TIME_LOW=CHARGE+1,TIME_HIGH=TIME_LOW+1,FIELDS=TIME_HIGH+1;
    private int bank, page;
    private boolean sidePanel;
    public IntegratedKilnMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,client(buf));}
    private static IntegratedKilnEntity client(RegistryFriendlyByteBuf buf){buf.readBlockPos();return null;}
    public IntegratedKilnMenu(int id,Inventory inv,IntegratedKilnEntity kiln){
        super(IntegrationContent.KILN_MENU.get(),id);this.kiln=kiln;owner=inv.player;
        data=kiln==null?new SimpleContainerData(FIELDS):new ContainerData(){
            public int get(int i){if(i==HEAT_MODE)return kiln.heatMode().ordinal();if(i==HEAT_STATE)return kiln.heatStatus();
                if(i==BATCH_STACKS)return kiln.batchStacks();if(i==BATCH_ITEMS)return kiln.batchItems();
                if(i==ELECTRIC)return kiln.electricState().ordinal();
                if(i==CHARGE)return kiln.heaterEnergy();
                if(i==TIME_LOW)return KilnFanHeat.ticks()&0xffff;
                if(i==TIME_HIGH)return KilnFanHeat.ticks()>>>16;
                if(i>=BATCH_MASK){int word=0,base=(i-BATCH_MASK)*15;for(int b=0;b<15&&base+b<IntegratedKilnEntity.LINED;b++)if(kiln.inBatch(base+b))word|=1<<b;return word;}
                return switch(i){
                case 0->fraction(kiln.furnaceData(0),kiln.furnaceData(1));case 1->kiln.fanActive()||kiln.fanProgress()>0?fraction(kiln.fanProgress(),KilnFanHeat.ticks()):fraction(kiln.furnaceData(2),kiln.furnaceData(3));
                case 2->kiln.capacity();case 3->bank;case 4->page;case 5->sidePanel?1:0;
                case 6->kiln.front().get2DDataValue();default->kiln.sideMode(FACES[i-7]).ordinal();};}
            public void set(int i,int v){} public int getCount(){return FIELDS;}
        };
        Container lane=kiln==null?new SimpleContainer(3):kiln;
        Container view=kiln==null?new SimpleContainer(27):new Window();
        for(int i=0;i<3;i++)addSlot(new KilnSlot(lane,i,new int[]{12,55,144}[i],28,true));
        for(int i=0;i<27;i++)addSlot(new KilnSlot(view,i,8+i%9*18,86+i/9*18,false));
        for(int i=0;i<27;i++)addSlot(new Slot(inv,9+i,8+i%9*18,153+i/9*18));
        for(int i=0;i<9;i++)addSlot(new Slot(inv,i,8+i*18,211));
        addDataSlots(data);
    }
    private static int fraction(int n,int total){return total<=0?0:(int)Math.max(0,Math.min(1000,1000L*n/total));}
    public int flame(){return data.get(0);} public int progress(){return data.get(1);}
    public int heatMode(){return data.get(HEAT_MODE);} public int heatState(){return data.get(HEAT_STATE);}
    public boolean electric(){return data.get(ELECTRIC)!=0;}
    public String electricStatus(){return IntegratedKilnEntity.ElectricState.values()[data.get(ELECTRIC)].name().toLowerCase(java.util.Locale.ROOT);}
    public int charge(){return data.get(CHARGE);}
    public int chargeFraction(){return fraction(charge(),ElectricKilnHeaterEntity.CAPACITY);}
    public int stepCost(){return ElectricKilnHeaterEntity.COST;}
    public long cycleCost(){return (long)stepCost()*((data.get(TIME_LOW)&0xffff)|(data.get(TIME_HIGH)<<16));}
    public int batchStacks(){return data.get(BATCH_STACKS);} public int batchItems(){return data.get(BATCH_ITEMS);}
    /** Whether visible window slot {@code index} (0..26 on the current page of the intake bay) is cooking in the fan batch. */
    public boolean cooking(int index){
        if(bank()!=IntegratedKilnEntity.INTAKE||!onPage(index))return false;
        int at=page()*27+index;return (data.get(BATCH_MASK+at/15)>>(at%15)&1)!=0;
    }
    public int capacity(){return Math.max(IntegratedKilnEntity.BASE,data.get(2));}
    public int pages(){return (capacity()+26)/27;}
    public boolean onPage(int index){return (kiln==null||!kiln.isRemoved())&&!showingSides()&&index>=0&&index<27&&page()*27+index<capacity();}
    public int bank(){return data.get(3);} public int page(){return data.get(4);}
    public boolean showingSides(){return data.get(5)!=0;}
    public Direction front(){return Direction.from2DDataValue(data.get(6));}
    public Mode mode(Face face){return MODES[data.get(7+face.ordinal())];}
    public static int sideButton(Face face,Mode mode){return SET_BASE+face.ordinal()*MODES.length+mode.ordinal();}
    @Override public boolean stillValid(Player p){return p==owner&&(kiln==null?p.level().isClientSide:
            !kiln.isRemoved()&&Container.stillValidBlockEntity(kiln,p)&&kiln.canOpen(p));}
    @Override public boolean clickMenuButton(Player p,int button){
        if(kiln==null||!stillValid(p))return false;
        if(button>=0&&button<=2){bank=button;page=0;sidePanel=false;}
        else if(button>=HEAT_BASE&&button<HEAT_BASE+3){
            if(!(p instanceof ServerPlayer sp)||sp.containerMenu!=this||sp.isSpectator()||
                    !IntegrationContent.mayModify(sp,kiln.getBlockPos(),InteractionHand.MAIN_HAND))return false;
            kiln.setHeatMode(IntegratedKilnEntity.HeatMode.values()[button-HEAT_BASE]);
        }
        else if(button==SIDES)sidePanel=true;
        else if(button==3&&!sidePanel)page=(page+1)%pages();
        else if(button==PREV_PAGE&&!sidePanel)page=(page+pages()-1)%pages();
        else if(sidePanel && (button==RESET_SIDES || button>=SET_BASE&&button<SET_BASE+FACES.length*MODES.length)){
            if(!(p instanceof ServerPlayer sp)||sp.containerMenu!=this)return false;
            if(!IntegrationContent.mayModify(sp,kiln.getBlockPos(),InteractionHand.MAIN_HAND)){
                sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("gui.coppermine.kiln.no_edit"),true);
                return false;
            }
            if(button==RESET_SIDES)kiln.resetSides();
            else {int index=button-SET_BASE;kiln.configure(FACES[index/MODES.length],MODES[index%MODES.length]);}
        }
        else return false;
        broadcastFullState();return true;
    }
    private boolean accept(int bank,ItemStack s){
        if(bank==IntegratedKilnEntity.OUTPUT||s.isEmpty())return false;
        if(kiln!=null)return kiln.canPlaceItem(IntegratedKilnEntity.baySlot(bank,0),s);
        if(bank==IntegratedKilnEntity.FUEL)return s.is(Items.BUCKET)||AbstractFurnaceBlockEntity.isFuel(s);
        return owner.level().getRecipeManager().getRecipeFor(RecipeType.SMELTING,new SingleRecipeInput(s),owner.level()).isPresent()||KilnFanHeat.find(owner.level(),s)!=null;
    }
    private final class Window implements Container {
        private int at(int i){return IntegratedKilnEntity.baySlot(bank,page*27+i);}
        public int getContainerSize(){return 27;}
        public boolean isEmpty(){for(int i=0;i<27;i++)if(!getItem(i).isEmpty())return false;return true;}
        public ItemStack getItem(int i){return onPage(i)?kiln.getItem(at(i)):ItemStack.EMPTY;}
        public ItemStack removeItem(int i,int n){return onPage(i)?kiln.removeItem(at(i),n):ItemStack.EMPTY;}
        public ItemStack removeItemNoUpdate(int i){return onPage(i)?kiln.removeItemNoUpdate(at(i)):ItemStack.EMPTY;}
        public void setItem(int i,ItemStack s){if(onPage(i))kiln.setItem(at(i),s);}
        public void setChanged(){kiln.setChanged();}
        public boolean stillValid(Player p){return IntegratedKilnMenu.this.stillValid(p);}
        public void clearContent(){for(int i=0;i<27;i++)setItem(i,ItemStack.EMPTY);}
    }
    private final class KilnSlot extends Slot {
        private final boolean lane; private int removed;
        KilnSlot(Container c,int i,int x,int y,boolean lane){super(c,i,x,y);this.lane=lane;}
        boolean result(){return lane?getContainerSlot()==2:bank()==IntegratedKilnEntity.OUTPUT;}
        @Override public boolean isActive(){return (kiln==null||!kiln.isRemoved())&&(lane||onPage(getContainerSlot()));}
        @Override public ItemStack getItem(){return isActive()?super.getItem():ItemStack.EMPTY;}
        // Client slot packets may arrive just before the matching page/tab data packet.
        @Override public void set(ItemStack s){if(kiln==null||isActive())super.set(s);}
        @Override public boolean mayPlace(ItemStack s){return !lane&&isActive()&&accept(bank(),s);}
        @Override public boolean mayPickup(Player p){return isActive()&&super.mayPickup(p);}
        @Override public ItemStack remove(int count){if(!isActive())return ItemStack.EMPTY;var took=super.remove(count);if(result())removed+=took.getCount();return took;}
        @Override protected void onQuickCraft(ItemStack s,int n){if(result())removed+=n;}
        @Override protected void onSwapCraft(int n){if(result())removed+=n;}
        @Override public void onTake(Player p,ItemStack s){
            if(result()&&removed>0&&p instanceof ServerPlayer sp&&kiln!=null){
                s.onCraftedBy(sp.serverLevel(),sp,removed);
                kiln.awardUsedRecipesAndPopExperience(sp);
                EventHooks.firePlayerSmeltedEvent(sp,s);
            }
            removed=0;super.onTake(p,s);
        }
    }
    @Override public boolean canTakeItemForPickAll(ItemStack s,Slot slot){return !(slot instanceof KilnSlot k&&k.result())&&super.canTakeItemForPickAll(s,slot);}
    @Override public void clicked(int index,int button,net.minecraft.world.inventory.ClickType type,Player p){
        if(index>=3&&index<30&&!onPage(index-3))return;
        if(stillValid(p))super.clicked(index,button,type,p);
    }
    @Override public ItemStack quickMoveStack(Player p,int i){
        if(kiln==null||!stillValid(p)||i<0||i>=66||i>=3&&i<30&&!onPage(i-3)||showingSides()&&i>=30)return ItemStack.EMPTY;
        Slot slot=getSlot(i);var stack=slot.getItem();if(stack.isEmpty())return ItemStack.EMPTY;
        ItemStack before=stack.copy();
        if(i<30){
            if(!moveItemStackTo(stack,30,66,true))return ItemStack.EMPTY;
            if(slot instanceof KilnSlot k&&k.result())slot.onQuickCraft(stack,before);
        }else{
            int target=bank()==IntegratedKilnEntity.FUEL&&accept(1,stack)?1:accept(0,stack)?0:accept(1,stack)?1:-1;
            if(target<0||kiln.deposit(target,stack)==0)return ItemStack.EMPTY;
        }
        int moved=before.getCount()-stack.getCount();
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        slot.onTake(p,before.copyWithCount(moved));return before;
    }
}

