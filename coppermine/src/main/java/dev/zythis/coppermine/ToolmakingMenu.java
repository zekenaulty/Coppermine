package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;

/**
 * The Project Table's Equipment bench. Basic repairs and fittings need only the table;
 * advanced metallurgy and powered work require its Toolmaking Module. Put equipment on the left and a material on the right:
 * <ul>
 *   <li>its core material mends it (when worn), as many units as it needs;</li>
 *   <li>any other tool material ({@link OmniMaterial}) is invested, one unit at a time, each costing a little more
 *       than the last, and reforges the core when the tool qualifies;</li>
 *   <li>a hoe adds tilling and shears add shearing, for a player of high enough Harvest rank;</li>
 *   <li>a treatment item ({@link OmniTreatment}) works in one more level of its treatment, if the tool has room.</li>
 * </ul>
 * The result shows on the right with a line saying what taking it does; taking it spends exactly that.
 */
public final class ToolmakingMenu extends StationInventoryMenu implements StationNavigationMenu {
    public static final int TOOL=0,MATERIAL=1,INPUTS=2,RESULT=2,PLAYER_FIRST=3,PLAYER_END=39;
    public static final int TARGET_VIEW=PLAYER_END;
    public static final int BACK_TO_WORKBENCH=0, CHOOSE_REPAIR=1, CHOOSE_INVEST=2;
    public static final int SELECT_PLACED=3,SELECT_EQUIPPED=4,SELECT_TARGET_BASE=32;
    /** Native button packets carry a VarInt. Apply actions include the quoted revision above the fixed actions. */
    public static final int APPLY_EQUIPPED=64;
    private static final int BULK=1<<29,PLACED=1<<30;
    private static final int MAX_QUOTE_REVISION=BULK-1-APPLY_EQUIPPED;
    /** What the bench would do, for the screen's status line. */
    public static final int EMPTY=0,REPAIR=1,INVEST=2,REFORGE=3,ADD_TILLING=4,NEEDS_RANK=5,NEEDS_MORE=6,NOT_MATERIAL=7,CORE_NEEDS_LEVEL=8,ADD_SHEARING=9,NOT_TOOL=10,NOTHING_TO_DO=11,TREAT=12,NEEDS_ROOM=13,AT_MAX=14,ADD_ENGINEERING=15,NEEDS_BUILD_RANK=16,PREPAID_CORE=17,CHARGE=18;
    public static final int ATTACH=19,BELT_FIT=20,NEEDS_MODULE=21,SERVICE_FIT=22,GOLEM_FIT=23,GOLEM_DENIED=24;
    public static final int PISTOL_FIT=25,PISTOL_RANK=26;
    public static final int PISTOL_CORE=27,PISTOL_TREATED=28,PISTOL_CORE_INVEST=29,PISTOL_CORE_RANK=30;
    public static final int TARGET_CHANGED=31,RECLAMATION_NEEDS_REFINERY=37,RECLAMATION_INSTALLED=38;
    public static final int TANK_FIT=39,TANK_NEEDS_REFINERY=40,TANK_NOT_EMPTY=41,PISTOL_WRONG_GUN=42;
    /** The change from a storage-form payment does not fit the player's inventory (#379); detail is its stack count. */
    public static final int CHANGE_NEEDS_ROOM=43;
    /** A material that only mends this equipment, such as its nuggets, with nothing to mend (#379, #425). */
    public static final int NOTHING_TO_MEND=44;
    public static final int SOCKET_NEEDED=45,SOCKET_INSTALLED=46;
    /**
     * The most loose units a quote looks at in one go. A compressed block can be worth billions of ingots; a bulk
     * upgrade never spends more than a few thousand, and whatever it does not spend comes back as change.
     */
    static final int QUOTE_UNITS=1<<24;
    // Flat-price, non-decaying server configs can give millions of useful steps per compressed
    // stack. Bound work per click, never the piece or the metal. Subsequent clicks resume exactly.
    // Firearms and accessories share the armor ledger, so they share this bound too.
    static final int ARMOR_BATCH=256;
    public static final int PISTOL_LOWER_CORE=32,PISTOL_NO_SLOT=33,PISTOL_NO_SLOT_CORE=34,PISTOL_NOT_CORE=35,PISTOL_NOT_TREATMENT=36;
    private ProjectTableEntity table;
    private final Player player;
    private final StationPlayerInventory playerInventory;
    private final StationNavigationState navigation;
    private final SimpleContainer inputs=new SimpleContainer(INPUTS){
        @Override public void setChanged(){super.setChanged();slotsChanged(this);}
    };
    private final SimpleContainer result=new SimpleContainer(1);
    private final SimpleContainer equippedView=new SimpleContainer(1);
    private Plan plan=Plan.NONE,batch=Plan.NONE;
    // The client predicts clicks in the physical inputs. These read-only copies follow only the server.
    private static final int BULK_VIEW=0,PLACED_VIEW=1,MATERIAL_VIEW=2;
    private final SimpleContainer quoteView=new SimpleContainer(3);
    private int displaySequence;
    private Display displayed;
    private final DataSlot batchCost=DataSlot.standalone();
    /** Change in loose units can pass a short, so each figure syncs as three 16-bit parts (#379). */
    private final DataSlot[] batchChange=longSlots(),singleChange=longSlots();
    private final DataSlot batchNuggets=DataSlot.standalone(),singleNuggets=DataSlot.standalone();
    private final DataSlot stationAvailable=DataSlot.standalone();
    private ItemStack plannedMaterial=ItemStack.EMPTY;
    private final DataSlot status=DataSlot.standalone(),detail=DataSlot.standalone(),investCore=DataSlot.standalone();
    private final DataSlot target=DataSlot.standalone(),targetValid=DataSlot.standalone(),materialCost=DataSlot.standalone();
    private final DataSlot quoteLow=DataSlot.standalone(),quoteHigh=DataSlot.standalone();
    private EquippedWorkpiece.Selection selection;
    private ItemStack plannedWorkpiece=ItemStack.EMPTY;
    private WorkQuote quoted;
    private int issuedQuotes;
    private boolean applying;
    private long lastChargeTick=Long.MIN_VALUE;
    private boolean plannedAdvanced;
    private boolean plannedCompanionAllowed;

    /** What taking the result does: the tool afterwards, what it uses of the material, and the status line. */
    /**
     * {@code change} is in loose units of what the material pays; {@code nuggets} (0 to 8) is the extra a repair priced to
     * the nugget hands back (#379).
     */
    public record Plan(ItemStack result,int materialUse,int status,int detail,long change,int nuggets){
        public Plan(ItemStack result,int materialUse,int status,int detail,long change){this(result,materialUse,status,detail,change,0);}
        public Plan(ItemStack result,int materialUse,int status,int detail){this(result,materialUse,status,detail,0,0);}
        /** What this plan hands back for {@code material}, in the fewest items. */
        public java.util.List<ItemStack> changeFor(ItemStack material){return Metalwork.change(material,change,nuggets);}
        boolean givesChange(){return change>0||nuggets>0;}
        static final Plan NONE=new Plan(ItemStack.EMPTY,0,EMPTY,0);
        static Plan says(int status,int detail){return new Plan(ItemStack.EMPTY,0,status,detail);}
    }

    /** Belt stock and processing can change in place. Developing gear also binds its component snapshot. */
    private record WorkQuote(EquippedWorkpiece.Source source,ItemStack item,int mainHandSlot,boolean valid,
                             int operation,int detail,int cost,ItemStack material,ItemStack before,boolean advanced,
                             boolean bulkAvailable,boolean toBelt,ArmorInvestments.Terms armorTerms){
        boolean sameAs(WorkQuote other){
            return other!=null&&source==other.source&&item==other.item&&mainHandSlot==other.mainHandSlot
                &&valid==other.valid&&operation==other.operation&&detail==other.detail&&cost==other.cost
                &&advanced==other.advanced&&bulkAvailable==other.bulkAvailable&&toBelt==other.toBelt
                &&java.util.Objects.equals(armorTerms,other.armorTerms)
                &&ItemStack.matches(material,other.material)&&ItemStack.matches(before,other.before);
        }
    }

    public ToolmakingMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,(ProjectTableEntity)null);buf.readBlockPos();}
    public ToolmakingMenu(int id,Inventory inv,ProjectTableEntity table){
        super(ToolmakingContent.MENU.get(),id);this.table=table;this.player=inv.player;
        if(table!=null && table.getLevel()!=null && !table.getLevel().isClientSide
                && table.getLevel().getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery && refinery.hasNetwork())
            refinery.getOrCreateNetwork().updateStressFor(refinery,refinery.calculateStressApplied());
        addSlot(new Slot(inputs,TOOL,35,75){
            @Override public boolean isActive(){return !equippedMode();}
            @Override public boolean mayPickup(Player p){return !equippedMode()&&super.mayPickup(p);}
            @Override public boolean mayPlace(ItemStack s){return !equippedMode()&&equipment(s);}
            @Override public int getMaxStackSize(){return 1;}
        });
        addSlot(new Slot(inputs,MATERIAL,71,75){
            @Override public boolean mayPlace(ItemStack stack){return acceptsMaterial(gear(),stack)||OmniTool.repairValue(gear(),stack)>0;}
        });
        addSlot(new Slot(result,0,134,75){
            @Override public boolean isActive(){return quoteReady();}
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return !equippedMode()&&!plan.result().isEmpty()&&stillValid(p)&&validInputs(p)
                &&(!inputs.getItem(TOOL).is(CompanionContent.COMPANION.get())
                    ||p instanceof ServerPlayer server&&CompanionEquipment.canWork(inputs.getItem(TOOL),server))
                &&(advanced()||!requiresModule(inputs.getItem(TOOL),inputs.getItem(MATERIAL),investingCore()));}
            @Override public void onTake(Player p,ItemStack taken){take(p);super.onTake(p,taken);}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(StationPlayerInventory.playerSlot(inv,
            9+row*9+col,8+18*col,142+18*row,this::playerInventory));
        for(int col=0;col<9;col++)addSlot(StationPlayerInventory.playerSlot(inv,col,8+18*col,200,this::playerInventory));
        // This mirror has its own stable slot ID and never enters inputs or removed() item returns.
        addSlot(new Slot(equippedView,0,35,75){
            @Override public boolean isActive(){return equippedMode();}
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return false;}
            @Override public ItemStack remove(int count){return ItemStack.EMPTY;}
        });
        addDataSlot(status);addDataSlot(detail);addDataSlot(investCore);
        addDataSlot(target);addDataSlot(targetValid);addDataSlot(materialCost);
        addDataSlot(quoteLow);addDataSlot(quoteHigh);
        playerInventory=new StationPlayerInventory(this,inv,PLAYER_FIRST,
            new StationPlayerInventory.Layout(184,8,142,200,92),
            ()->this.table==null?ItemStack.EMPTY:this.table.portableBelt(),this::storeInInputs);
        for(var slot:playerInventory.slots())addSlot(slot);
        addDataSlots(playerInventory.data());
        navigation=StationNavigationState.forTable(this,player,()->this.table,
            ()->StationNavigationState.Destination.EQUIPMENT,destination->destination==StationNavigationState.Destination.EQUIPMENT);
        addDataSlots(navigation.data());
        // Append after all addressable slots. None of these copies can be picked up, paid or returned on close.
        for(int i=0;i<quoteView.getContainerSize();i++)addSlot(new Slot(quoteView,i,-1000,-1000){
            @Override public boolean isActive(){return false;}
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public boolean mayPickup(Player p){return false;}
            @Override public ItemStack remove(int n){return ItemStack.EMPTY;}
        });
        addDataSlot(batchCost);for(var s:batchChange)addDataSlot(s);for(var s:singleChange)addDataSlot(s);addDataSlot(stationAvailable);
        addDataSlot(batchNuggets);addDataSlot(singleNuggets);
        // Vanilla sends slots first, then data in registration order. Keep this marker LAST, including on a
        // full resync. It commits the display only. The existing non-reused revision still authorizes payment.
        addDataSlot(new DataSlot(){
            @Override public int get(){return displaySequence;}
            @Override public void set(int value){displaySequence=value;displayed=new Display(ToolmakingMenu.this);}
        });
    }

    @Override public void initializeContents(int stateId,List<ItemStack> items,ItemStack carried){
        displayed=null;
        super.initializeContents(stateId,items,carried);
    }

    /** A locally predicted swap can precede every server packet. Even a valid new material must not borrow
     * the old result, price or change. During delivery the raw mirrors can also be at different revisions. */
    private record Display(int revision,int status,int detail,boolean invest,int target,int valid,
                           ItemStack placed,ItemStack material,ItemStack equipped,ItemStack single,ItemStack bulk,
                           int cost,int batchCost,long change,long batchChange,int nuggets,int batchNuggets){
        Display(ToolmakingMenu m){
            this(m.quoteRevision(),m.status(),m.detail(),m.investingCore(),m.target.get(),m.targetValid.get(),
                m.quoteView.getItem(PLACED_VIEW).copy(),m.quoteView.getItem(MATERIAL_VIEW).copy(),m.equippedView.getItem(0).copy(),
                m.result.getItem(0).copy(),m.quoteView.getItem(BULK_VIEW).copy(),m.cost(false),m.cost(true),
                m.change(false),m.change(true),m.changeNuggets(false),m.changeNuggets(true));
        }
        boolean matches(ToolmakingMenu m){
            var source=m.selectedTarget();
            if(valid!=0&&source!=EquippedWorkpiece.Source.PLACED&&source!=EquippedWorkpiece.Source.STATION
                    &&!ItemStack.matches(equipped,source.stack(m.player)))return false;
            return revision==m.quoteRevision()&&status==m.status()&&detail==m.detail()&&invest==m.investingCore()
                &&target==m.target.get()&&valid==m.targetValid.get()&&cost==m.cost(false)&&batchCost==m.cost(true)
                &&change==m.change(false)&&batchChange==m.change(true)
                &&nuggets==m.changeNuggets(false)&&batchNuggets==m.changeNuggets(true)
                &&ItemStack.matches(material,m.inputs.getItem(MATERIAL))&&ItemStack.matches(placed,m.inputs.getItem(TOOL))
                &&ItemStack.matches(material,m.quoteView.getItem(MATERIAL_VIEW))&&ItemStack.matches(placed,m.quoteView.getItem(PLACED_VIEW))
                &&ItemStack.matches(equipped,m.equippedView.getItem(0))&&ItemStack.matches(single,m.result.getItem(0))
                &&ItemStack.matches(bulk,m.quoteView.getItem(BULK_VIEW));
        }
    }

    public boolean quoteReady(){return player instanceof ServerPlayer||displayed!=null&&displayed.matches(this);}
    public int displaySequence(){return displaySequence;}
    /** A reply can finish after the last frame but before a click. Never confirm its new price sight unseen. */
    public boolean canConfirm(int renderedRevision,boolean bulk){
        return renderedRevision>0&&renderedRevision==quoteRevision()&&!preview(bulk).isEmpty();
    }
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public StationPlayerInventory playerInventory(){return playerInventory;}
    public ItemStack preview(){return preview(false);}
    public ItemStack preview(boolean bulk){
        if(!quoteReady())return ItemStack.EMPTY;
        return (bulk?quoteView.getItem(BULK_VIEW):result.getItem(0)).copy();
    }
    public int cost(boolean bulk){return bulk?batchCost.get():materialCost();}
    /** The change a quote returns, in loose units of what the material pays. */
    public long change(boolean bulk){return read(bulk?batchChange:singleChange);}
    /** The nuggets a repair priced to the nugget returns on top of {@link #change} (#379). */
    public int changeNuggets(boolean bulk){return (bulk?batchNuggets:singleNuggets).get();}
    private static DataSlot[] longSlots(){return new DataSlot[]{DataSlot.standalone(),DataSlot.standalone(),DataSlot.standalone()};}
    private static void write(DataSlot[] slots,long value){
        if(value<0||value>=1L<<48)throw new IllegalStateException("Change out of range: "+value);
        for(int i=0;i<3;i++)slots[i].set((int)(value>>>16*i&0xffff));
    }
    private static long read(DataSlot[] slots){
        long value=0;
        for(int i=0;i<3;i++)value|=(slots[i].get()&0xffffL)<<16*i;
        return value;
    }
    public int action(boolean bulk){return applyAction()|(bulk?BULK:0)|(equippedMode()?0:PLACED);}
    public int status(){return status.get();}
    public int detail(){return detail.get();}
    public boolean investingCore(){return investCore.get()!=0;}
    public boolean equippedMode(){return selectedTarget()!=EquippedWorkpiece.Source.PLACED;}
    public EquippedWorkpiece.Source selectedTarget(){return EquippedWorkpiece.Source.byId(target.get());}
    public ItemStack workpiece(){return (equippedMode()?equippedView.getItem(0):inputs.getItem(TOOL)).copy();}
    public int materialCost(){return materialCost.get();}
    /** Two native signed-short data values carry one positive revision without truncating or cycling it. */
    public int quoteRevision(){return (quoteLow.get()&0xffff)|((quoteHigh.get()&0x7fff)<<16);}
    public int applyAction(){return APPLY_EQUIPPED+quoteRevision();}
    public boolean hasStationRefinery(){
        if(table!=null)return !table.portable()&&table.owningRefinery()!=null&&!table.owningRefinery().isRemoved();
        return stationAvailable.get()!=0;
    }
    private ItemStack stationMirror=ItemStack.EMPTY;
    private long stationMirrorKey=Long.MIN_VALUE;
    /** Everything a tank quote reads from the placed refinery. The drawer is deliberately left out. */
    private long stationKey(AdvancedRefineryEntity plant){
        var pool=plant.fluids;
        return ((long)pool.installedTanks()<<48)^((long)pool.usedDistinctTypes()<<40)^pool.usedVolume()
            ^(table.hasModule(StationModule.TOOLMAKING)?1L<<62:0)^((long)System.identityHashCode(plant)<<20);
    }
    /**
     * A packed copy of this placed refinery for quoting. Serializing the whole station (drawer included) is expensive,
     * so the copy is rebuilt only when the fluid pool or Toolmaking gate changes and is otherwise the same object,
     * which lets the per-tick change check short-circuit on identity.
     */
    private ItemStack stationMirror(){
        if(table==null||!hasStationRefinery())return ItemStack.EMPTY;
        var plant=table.owningRefinery();
        long key=stationKey(plant);
        if(key!=stationMirrorKey||stationMirror.isEmpty()){
            var mirror=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
            mirror.applyComponents(plant.collectComponents());
            stationMirror=mirror;stationMirrorKey=key;
        }
        return stationMirror;
    }
    private boolean stationSelected(){return selection!=null&&selection.source()==EquippedWorkpiece.Source.STATION;}
    public List<EquippedWorkpiece.Source> availableTargets(){
        var list=new java.util.ArrayList<>(Arrays.stream(EquippedWorkpiece.Source.values())
            .filter(source->source!=EquippedWorkpiece.Source.PLACED&&source!=EquippedWorkpiece.Source.STATION)
            .filter(source->{var stack=source.stack(player);return stack.getCount()==1&&equipment(stack);}).toList());
        if(hasStationRefinery())list.add(EquippedWorkpiece.Source.STATION);
        return List.copyOf(list);
    }
    public boolean canSelectTarget(EquippedWorkpiece.Source source){
        if(source==null||!player.isAlive()||player.isSpectator()||!stillValid(player)
                ||!getCarried().isEmpty()||!player.inventoryMenu.getCarried().isEmpty())return false;
        if(source==EquippedWorkpiece.Source.PLACED)return true;
        if(source==EquippedWorkpiece.Source.STATION)return inputs.getItem(TOOL).isEmpty()&&hasStationRefinery();
        var stack=source.stack(player);
        return inputs.getItem(TOOL).isEmpty()&&stack.getCount()==1&&equipment(stack);
    }
    public boolean canApply(){
        return equippedMode()&&quoteRevision()>0&&targetValid.get()!=0&&!preview().isEmpty()&&inputs.getItem(TOOL).isEmpty()
            &&player.isAlive()&&!player.isSpectator()&&stillValid(player)
            &&getCarried().isEmpty()&&player.inventoryMenu.getCarried().isEmpty();
    }
    private boolean selectedItemValid(){
        if(selection!=null&&selection.source()==EquippedWorkpiece.Source.STATION)return hasStationRefinery();
        return selection!=null&&selection.valid(player)&&equipment(selection.item());
    }
    private ItemStack gear(){
        if(!equippedMode())return inputs.getItem(TOOL);
        if(player.level().isClientSide)return equippedView.getItem(0);
        if(!selectedItemValid())return ItemStack.EMPTY;
        return selection.source()==EquippedWorkpiece.Source.STATION?stationMirror():selection.item();
    }
    private boolean advanced(){return table!=null&&table.hasModule(StationModule.TOOLMAKING);}
    private static boolean equipment(ItemStack stack){return BuildersWand.is(stack)||OmniTool.is(stack)||EquipmentProgress.is(stack)||FlintlockPistol.is(stack)
        ||stack.is(BeltContent.BELT.get())||stack.is(CompanionContent.COMPANION.get())
        ||RefineryUpgrade.isRefinery(stack)||stack.getItem() instanceof EquipmentContent.BatteryItem;}
    public boolean canChooseCoreWork(){
        var tool=gear();
        var material=inputs.getItem(MATERIAL);
        var payment=Metalwork.payment(material);
        return tool.isDamaged()&&develops(tool)&&payment!=null&&payment.item()==Metalwork.core(tool);
    }

    private static boolean develops(ItemStack tool){
        return OmniTool.is(tool)||EquipmentProgress.is(tool)||PistolProgression.is(tool);
    }
    private static boolean beltFitting(ItemStack stack){
        return BeltWorkshop.fitting(stack);
    }
    private static boolean acceptsMaterial(ItemStack tool,ItemStack stack){
        return BuildersWand.is(tool)&&stack.is(com.simibubi.create.AllItems.COPPER_NUGGET.get())
            || Metalwork.payment(stack)!=null || OmniTreatment.of(stack)!=null || stack.is(net.minecraft.world.item.Items.COPPER_INGOT)
            || stack.getItem() instanceof EquipmentContent.Fitting
            || stack.getItem() instanceof HoeItem || stack.getItem() instanceof ShearsItem
            || stack.is(com.simibubi.create.AllItems.WRENCH.get())||beltFitting(stack)
            ||OmniAttachments.kindOf(stack)!=null||OmniMaintenance.isFitting(stack)
            ||PistolProgression.fittingFor(stack)!=null
            ||com.simibubi.create.AllBlocks.FLUID_TANK.isIn(stack)
            ||tool.is(CompanionContent.COMPANION.get())&&CompanionWorkshop.fitting(stack);
    }

    /** Shared by server fitting checks and JEI: basic hand work is early; precision/material work keeps its gate. */
    public static boolean requiresModule(ItemStack tool,ItemStack material,boolean investCore){
        var payment=Metalwork.payment(material);
        if(develops(tool)&&payment!=null){
            if(!investCore&&tool.isDamaged()&&payment.item()==Metalwork.core(tool))return false;
            if(payment.item()==net.minecraft.world.item.Items.COPPER_INGOT||OmniMaterial.of(payment.item()).material().equals("tin"))return false;
            if(payment.value()>1)material=new ItemStack(payment.item());
        }
        if(com.simibubi.create.AllBlocks.FLUID_TANK.isIn(material))return true;
        if(FlintlockPistol.is(tool))return PistolProgression.requiresModule(tool,material);
        if(tool.is(BeltContent.BELT.get()))return BeltWorkshop.requiresModule(material);
        if(tool.is(CompanionContent.COMPANION.get()))return RefineryUpgrade.isRefinery(material);
        if(RefineryUpgrade.isRefinery(tool))return true;
        if(material.isEmpty())return tool.is(EquipmentContent.HARNESS.get())||tool.getItem() instanceof EquipmentContent.BatteryItem;
        if(EquipmentProgress.is(tool)){
            if(material.is(net.minecraft.world.item.Items.COPPER_INGOT))return false;
            if(material.getItem() instanceof EquipmentContent.Fitting fitting)
                return !(fitting.kind().equals("lining")
                    ||tool.getItem() instanceof EquipmentContent.Armor&&fitting.kind().equals("laminate"));
            return OmniMaterial.of(material)!=null;
        }
        if(!OmniTool.is(tool))return false;
        if(!investCore&&tool.isDamaged()&&OmniTool.repairValue(tool,material)>0)return false;
        if(OmniAttachments.kindOf(material)!=null||OmniMaintenance.isFitting(material)
                ||material.getItem() instanceof HoeItem||material.getItem() instanceof ShearsItem
                ||material.is(com.simibubi.create.AllItems.WRENCH.get()))return false;
        var treatment=OmniTreatment.of(material);
        if(treatment!=null)return switch(treatment.treatment()){
            case HASTE,REINFORCED,HONED,GATHERING->false;
            default->true;
        };
        var metal=OmniMaterial.of(material);
        return metal!=null&&!material.is(net.minecraft.world.item.Items.COPPER_INGOT)&&!metal.material().equals("tin");
    }

    /** The station capability check and its workshop-only copper service benefit are applied on the server. */
    public static Plan planAtTable(ItemStack tool,ItemStack material,ServerPlayer who,boolean investCore,boolean advanced){
        return quote(tool,material,who,investCore,advanced,false);
    }
    /** Resolve storage forms once. Pool their value across the whole batch, then return loose change. */
    static Plan quote(ItemStack tool,ItemStack material,ServerPlayer who,boolean investCore,boolean advanced,boolean bulk){
        boolean targetHasToolmaking=who!=null&&com.simibubi.create.AllBlocks.FLUID_TANK.isIn(material)
            &&RefineryFluidPool.itemHasToolmaking(tool,who.registryAccess());
        if(!advanced&&!targetHasToolmaking&&requiresModule(tool,material,investCore))return Plan.says(NEEDS_MODULE,0);
        if(com.simibubi.create.AllBlocks.FLUID_TANK.isIn(material))return quoteFluidTank(tool,material,who,bulk);
        // Only the manual bench services wands. They have no core investment or batch upgrade.
        if(BuildersWand.is(tool))return repairWand(tool,material);
        if(!develops(tool))return single(tool,material,who,investCore);
        var payment=Metalwork.payment(material);
        long value=payment==null?1:payment.value();
        // Value the whole stack once, with checked arithmetic, and quote from loose units of the paid material.
        long units=Math.multiplyExact(value,(long)material.getCount());
        var loose=value==1?material.copy():new ItemStack(payment.item(),(int)Math.min(units,QUOTE_UNITS));
        var first=single(tool,loose,who,investCore);
        if(first.result().isEmpty()){
            if(first.status()==NEEDS_MORE&&value>1)return Plan.says(NEEDS_MORE,(int)Math.ceilDiv((long)first.detail(),value));
            return first;
        }
        if(first.status()==REPAIR&&payment!=null){
            var exact=repairToTheNugget(tool,payment,units,who,investCore);
            if(exact!=null)return exact;
        }
        int spent=first.materialUse();
        var result=first.result();
        // Never turn a paid investment into a repair mid-batch or charge for an explicit prepaid swap.
        if(bulk&&spent>0&&first.status()!=REPAIR&&(payment!=null||first.status()==TREAT)){
            int limit=Metalwork.independent(tool)?ARMOR_BATCH:Integer.MAX_VALUE;
            for(int steps=1;steps<limit&&spent<loose.getCount();steps++){
                var next=single(result,loose.copyWithCount(loose.getCount()-spent),who,true);
                if(next.result().isEmpty()||next.materialUse()<=0||next.status()==REPAIR)break;
                spent+=next.materialUse();result=next.result();
            }
        }
        int count=(int)Math.ceilDiv((long)spent,value);
        long change=Math.subtractExact(Math.multiplyExact(value,(long)count),spent);
        int detail=switch(first.status()){
            case INVEST,REFORGE,REPAIR,TREAT->count;
            default->first.detail();
        };
        return new Plan(result,count,first.status(),detail,change);
    }
    /**
     * A block or ingot that mends an Omni-Tool is priced to the nugget (#379): the repair takes exactly the nuggets' worth it
     * needs, as it would from loose nuggets, and every nugget's worth it doesn't need comes back as ingots and nuggets. A fully
     * spent ingot gives nothing back. Null when the metal has no nugget that mends this tool, which keeps the whole-item price.
     */
    private static Plan repairToTheNugget(ItemStack tool,Metalwork.Payment payment,long units,ServerPlayer who,boolean investCore){
        var nugget=Metalwork.nugget(payment.item());
        if(nugget==null||!OmniTool.is(tool)||OmniTool.repairValue(tool,new ItemStack(nugget))!=1)return null;
        var fine=single(tool,new ItemStack(nugget,(int)Math.min(Math.multiplyExact(units,9L),QUOTE_UNITS)),who,investCore);
        if(fine.status()!=REPAIR||fine.materialUse()<=0)return null;
        return pricedRepair(fine.result(),fine.materialUse(),Math.multiplyExact(payment.value(),9L));
    }
    private static Plan repairWand(ItemStack wand,ItemStack material){
        if(material.isEmpty())return Plan.NONE;
        long perItem=1;
        if(!material.is(com.simibubi.create.AllItems.COPPER_NUGGET.get())){
            var payment=Metalwork.payment(material);
            if(payment==null||payment.item()!=Items.COPPER_INGOT)return Plan.says(NOT_MATERIAL,0);
            perItem=Math.multiplyExact(payment.value(),9L);
        }
        if(!wand.isDamaged())return Plan.says(NOTHING_TO_MEND,0);
        int perIngot=OmniMaintenance.copperBenchRepairPer(wand);
        long needed=Math.ceilDiv(9L*wand.getDamageValue(),perIngot);
        long spent=Math.min(needed,Math.multiplyExact(perItem,(long)material.getCount()));
        long restored=spent*perIngot/9;
        if(restored==0)return Plan.says(NEEDS_MORE,Math.ceilDiv(9,perIngot));
        var result=wand.copyWithCount(1);
        result.setDamageValue((int)Math.max(0,wand.getDamageValue()-restored));
        return pricedRepair(result,spent,perItem);
    }
    private static Plan pricedRepair(ItemStack result,long spent,long perItem){
        int count=Math.toIntExact(Math.ceilDiv(spent,perItem));
        long back=Math.subtractExact(Math.multiplyExact(perItem,(long)count),spent);
        return new Plan(result,count,REPAIR,count,back/9,(int)(back%9));
    }
    private static Plan quoteFluidTank(ItemStack tool,ItemStack material,ServerPlayer who,boolean bulk){
        if(tool.isEmpty())return Plan.says(NOT_TOOL,0);
        if(!RefineryUpgrade.isRefinery(tool)&&!tool.is(BeltContent.BELT.get())&&!tool.is(CompanionContent.COMPANION.get()))
            return Plan.says(NOT_MATERIAL,0);
        if(tool.is(CompanionContent.COMPANION.get())&&(who==null||!CompanionEquipment.canWork(tool,who)))
            return Plan.says(GOLEM_DENIED,0);
        if(!RefineryFluidPool.isTankItem(material))return Plan.says(TANK_NOT_EMPTY,0);
        if(who==null)return Plan.says(NOT_MATERIAL,0);
        var summary=RefineryFluidPool.inspectItem(tool,who.registryAccess());
        if(summary==null)return Plan.says(TANK_NEEDS_REFINERY,0);
        if(summary.tanks()>=RefineryFluidPool.MAX_TANKS)return Plan.says(AT_MAX,RefineryFluidPool.MAX_TANKS);
        var copy=tool.copyWithCount(1);
        int want=bulk?material.getCount():1;
        int used=RefineryFluidPool.fitItemCopy(copy,material,want,who);
        return used<=0?Plan.says(NOTHING_TO_DO,0):new Plan(copy,used,TANK_FIT,summary.tanks()+used);
    }
    private static Plan single(ItemStack tool,ItemStack material,ServerPlayer who,boolean investCore){
        if(tool.is(BeltContent.BELT.get())){
            if(material.isEmpty())return Plan.NONE;
            if(!beltFitting(material))return Plan.says(NOT_MATERIAL,0);
            if(material.is(FoldstoneContent.FITTING.get())&&BeltWorkshop.hasSocket(BeltContent.read(tool)))
                return Plan.says(SOCKET_INSTALLED,0);
            if(BeltWorkshop.donor(material)&&!BeltWorkshop.hasSocket(BeltContent.read(tool)))
                return Plan.says(SOCKET_NEEDED,0);
            if(material.is(BeltContent.RECLAMATION.get())){
                var data=BeltContent.read(tool);
                if(!BeltWorkshop.hasRefinery(data))return Plan.says(RECLAMATION_NEEDS_REFINERY,0);
                if(data.getCompound("BeltRefinery").getBoolean("Reclamation"))return Plan.says(RECLAMATION_INSTALLED,0);
            }
            var fitted=tool.copyWithCount(1);
            int used=BeltWorkshop.previewFit(fitted,material,who);
            return used<=0?Plan.says(NOTHING_TO_DO,0):new Plan(fitted,used,BELT_FIT,used);
        }
        if(tool.is(CompanionContent.COMPANION.get())){
            if(material.isEmpty())return Plan.NONE;
            if(!CompanionEquipment.canWork(tool,who))return Plan.says(GOLEM_DENIED,0);
            if(!CompanionWorkshop.fitting(material))return Plan.says(NOT_MATERIAL,0);
            var fitted=tool.copyWithCount(1);
            int used=CompanionEquipment.fit(fitted,material,who);
            return used<=0?Plan.says(NOTHING_TO_DO,0):new Plan(fitted,used,GOLEM_FIT,used);
        }
        if(RefineryUpgrade.isRefinery(tool)){
            if(material.isEmpty())return Plan.NONE;
            return com.simibubi.create.AllBlocks.FLUID_TANK.isIn(material)
                ?quoteFluidTank(tool,material,who,false):Plan.says(NOT_MATERIAL,0);
        }
        if(OmniTool.is(tool)){
            var attachment=OmniAttachments.kindOf(material);
            if(attachment!=null){
                if(OmniAttachments.has(tool,attachment))return Plan.says(NOTHING_TO_DO,0);
                if(who==null)return Plan.says(NOT_MATERIAL,0);
                var fitted=OmniAttachments.install(tool,material,who.registryAccess());
                return fitted.isEmpty()?Plan.says(NOT_MATERIAL,0):new Plan(fitted,1,ATTACH,attachment.ordinal());
            }
            if(OmniMaintenance.isFitting(material))return OmniMaintenance.installed(tool)?Plan.says(NOTHING_TO_DO,0)
                :new Plan(OmniMaintenance.install(tool),1,SERVICE_FIT,0);
            if(!investCore&&tool.isDamaged()&&OmniTool.core(tool)==net.minecraft.world.item.Items.COPPER_INGOT
                    &&OmniTool.repairValue(tool,material)>0){
                int count=OmniMaintenance.copperBenchRepairCount(tool,material);
                if(count>0)return new Plan(OmniMaintenance.copperBenchRepair(tool,material,count),count,REPAIR,count);
                // An insufficient fractional batch must neither consume material nor use the field rate instead.
                long per=(long)OmniMaintenance.copperBenchRepairPer(tool)*OmniTool.repairValue(tool,material);
                return Plan.says(NEEDS_MORE,(int)((9+per-1)/per));
            }
        }
        return plan(tool,material,who,investCore);
    }

    /** The same physical fitting and Harvest lesson apply at the bench and to an instructed gardener. */
    static Plan gardenHead(ItemStack tool,ItemStack material,int harvestRank){
        if(!OmniTool.is(tool))return Plan.NONE;
        OmniTool.Function f;
        if(material.getItem() instanceof HoeItem)f=OmniTool.Function.TILLING;
        else if(material.getItem() instanceof ShearsItem)f=OmniTool.Function.SHEARING;
        else return Plan.NONE;
        if(OmniTool.has(tool,f))return Plan.says(NOTHING_TO_DO,0);
        int need=f==OmniTool.Function.TILLING?CopperlineConfig.tillingRank():CopperlineConfig.shearingRank();
        if(harvestRank<need)return Plan.says(NEEDS_RANK,need);
        return new Plan(OmniTool.add(tool,f),1,f==OmniTool.Function.TILLING?ADD_TILLING:ADD_SHEARING,0);
    }

    /** Work out what the bench does with {@code tool} and {@code material} for {@code who} (null: a golem). */
    public static Plan plan(ItemStack tool,ItemStack material,ServerPlayer who){
        if(develops(tool)&&Metalwork.payment(material)!=null&&Metalwork.payment(material).value()>1)
            return quote(tool,material,who,false,true,false);
        return plan(tool,material,who,false);
    }
    private static Plan plan(ItemStack tool,ItemStack material,ServerPlayer who,boolean investCore){
        if(tool.isEmpty())return material.isEmpty()?Plan.NONE:Plan.says(NOT_TOOL,0);
        if(material.isEmpty()&&(tool.is(EquipmentContent.HARNESS.get()) || tool.getItem() instanceof EquipmentContent.BatteryItem))
            return Plan.says(CHARGE,(int)(100L*DriveBattery.charge(tool)/DriveBattery.capacity(tool)));
        if(FlintlockPistol.is(tool))return PistolProgression.plan(tool,material,investCore);
        if(EquipmentProgress.is(tool))return EquipmentProgress.plan(tool,material,investCore);
        if(!OmniTool.is(tool))return Plan.says(NOT_TOOL,0);
        if(material.isEmpty())return Plan.NONE;
        int repairCount=OmniTool.repairMaterialCount(tool,material);
        if(repairCount>0){
            if(investCore&&material.is(OmniTool.core(tool)))return investment(tool,material);
            return new Plan(OmniTool.repairByValue(tool,repairCount*OmniTool.repairValue(tool,material)),repairCount,REPAIR,repairCount);
        }
        if(material.getItem() instanceof HoeItem||material.getItem() instanceof ShearsItem){
            return gardenHead(tool,material,who==null?0:HarvestSkill.rank(who));
        }
        if(material.is(com.simibubi.create.AllItems.WRENCH.get())){
            if(OmniTool.has(tool,OmniTool.Function.ENGINEERING))return Plan.says(NOTHING_TO_DO,0);
            int need=CopperlineConfig.engineeringRank();
            if(who==null||BuilderSkill.rank(who)<need)return Plan.says(NEEDS_BUILD_RANK,need);
            return new Plan(OmniTool.add(tool,OmniTool.Function.ENGINEERING),1,ADD_ENGINEERING,0);
        }
        var treatment=OmniTreatment.of(material);
        if(treatment!=null){
            var t=treatment.treatment();
            if(OmniTool.treatment(tool,t)>=t.maxLevel)return Plan.says(AT_MAX,t.maxLevel);
            // Room comes from levelling: say how many more levels the next slot needs.
            if(OmniTool.room(tool)<=0){
                int next=OmniTool.upgrades(tool).treated()*CopperlineConfig.levelsPerSlot();
                return Plan.says(NEEDS_ROOM,Math.max(1,next-OmniTool.masteryLevels(tool)));
            }
            if(material.getCount()<treatment.count())return Plan.says(NEEDS_MORE,treatment.count());
            return new Plan(OmniTool.treat(tool,t),treatment.count(),TREAT,treatment.count());
        }
        return investment(tool,material);
    }
    private static Plan investment(ItemStack tool,ItemStack material){
        var m=OmniMaterial.of(material);
        if(m==null)return Plan.says(OmniTool.repairValue(tool,material)>0?NOTHING_TO_MEND:NOT_MATERIAL,0);
        if(OmniTool.prepaidCore(tool,material.getItem()))
            return new Plan(OmniTool.reforgePrepaid(tool,material.getItem()),0,PREPAID_CORE,0);
        int cost=OmniTool.investCost(tool,material.getItem());
        var out=OmniTool.invest(tool,material.getItem());
        int paid=OmniTool.upgrades(tool).units(material.getItem());
        boolean progressing=Metalwork.candidate(tool,material.getItem())&&paid<m.core().get().units()
            ||m.trait().isPresent()&&paid<OmniMaterial.TRAIT_UNITS&&!OmniTool.traits(tool).contains(m.trait().get());
        if(!progressing&&!Metalwork.improved(tool,out))return Plan.says(NOTHING_TO_DO,0);
        if(material.getCount()<cost)return Plan.says(NEEDS_MORE,cost);
        if(OmniTool.reforges(tool,material.getItem()))return new Plan(out,cost,REFORGE,cost);
        // A better core the tool has not grown into yet: say what it is missing.
        if(m.core().isPresent()&&material.getItem()!=OmniTool.core(tool)&&m.core().get().tier()>=OmniTool.coreSpec(tool).tier()
                &&OmniTool.upgrades(tool).units(material.getItem())+1>=m.core().get().units()
                &&OmniTool.level(tool,OmniTool.Function.MINING)<m.core().get().miningLevel())
            return new Plan(out,cost,CORE_NEEDS_LEVEL,m.core().get().miningLevel());
        return new Plan(out,cost,INVEST,cost);
    }
    @Override public void slotsChanged(Container c){
        super.slotsChanged(c);
        if(applying||c!=inputs||!(player instanceof ServerPlayer sp))return;
        replan(sp);broadcastChanges();
    }
    private void replan(ServerPlayer sp){
        if(applying)return;
        var tool=gear();
        stationAvailable.set(table!=null&&!table.portable()&&table.owningRefinery()!=null&&!table.owningRefinery().isRemoved()?1:0);
        boolean valid=!equippedMode()||selectedItemValid();
        targetValid.set(valid?1:0);
        equippedView.setItem(0,equippedMode()?(selectedTarget()==EquippedWorkpiece.Source.STATION?tool.copy():selectedTarget().stack(player).copy()):ItemStack.EMPTY);
        if(!canChooseCoreWork())investCore.set(0);
        plannedAdvanced=advanced();
        plannedCompanionAllowed=CompanionEquipment.canWork(tool,sp);
        // The cached station copy is never mutated, so keeping its identity makes the per-tick check free.
        plannedWorkpiece=equippedMode()&&stationSelected()?tool:tool.copy();
        plannedMaterial=inputs.getItem(MATERIAL).copy();
        plan=valid?planAtTable(tool,inputs.getItem(MATERIAL),sp,investingCore(),plannedAdvanced):Plan.says(TARGET_CHANGED,0);
        batch=!plan.result().isEmpty()&&plan.materialUse()>0
            &&(plan.status()==TANK_FIT||develops(tool)&&(Metalwork.payment(plannedMaterial)!=null||plan.status()==TREAT)&&plan.status()!=REPAIR)
            ?quote(tool,plannedMaterial,sp,investingCore(),plannedAdvanced,true):plan;
        plan=roomForChange(sp,plan,false);
        batch=roomForChange(sp,batch,bulkToBag());
        quoteView.setItem(PLACED_VIEW,equippedMode()?ItemStack.EMPTY:plannedWorkpiece.copy());
        quoteView.setItem(MATERIAL_VIEW,plannedMaterial.copy());
        quoteView.setItem(BULK_VIEW,batch.result().copy());batchCost.set(batch.materialUse());
        write(batchChange,batch.change());write(singleChange,plan.change());
        batchNuggets.set(batch.nuggets());singleNuggets.set(plan.nuggets());
        result.setItem(0,plan.result().copy());status.set(plan.status());detail.set(plan.detail());
        materialCost.set(plan.materialUse());
        var next=new WorkQuote(selectedTarget(),tool,selectedTarget()==EquippedWorkpiece.Source.MAIN_HAND?player.getInventory().selected:-1,
            valid,plan.status(),plan.detail(),plan.materialUse(),plannedMaterial,develops(tool)?plannedWorkpiece:ItemStack.EMPTY,plannedAdvanced,
            !batch.result().isEmpty(),bulkToBelt(),ArmorInvestments.terms(tool,plannedMaterial));
        if(!next.sameAs(quoted)){
            // Never reuse a token during one menu visit; exhausting the numeric range requires reopening the bench.
            int revision=issuedQuotes<MAX_QUOTE_REVISION?++issuedQuotes:0;
            quoteLow.set(revision&0xffff);quoteHigh.set(revision>>>16);quoted=next;
        }
        // An unchanged space refusal is polled every ten ticks. Only mark actual display changes.
        if(displayed==null||!displayed.matches(this)){
            displayed=new Display(this);
            displaySequence=(displaySequence+1)&0x7fff;
        }
    }
    private boolean bulkToBelt(){return !equippedMode()&&playerInventory.showingBelt();}
    private boolean bulkToBag(){return !equippedMode()&&!playerInventory.showingBelt();}
    private boolean armorTermsChanged(){
        return quoted!=null&&!java.util.Objects.equals(quoted.armorTerms(),ArmorInvestments.terms(gear(),plannedMaterial));
    }
    private boolean changeNeedsRefresh(ServerPlayer sp){
        // Bag clicks and pickups can both free and consume room without changing either bench input.
        return plan.status()==CHANGE_NEEDS_ROOM||batch.status()==CHANGE_NEEDS_ROOM
                ||!changeFits(sp,plan,false)||!changeFits(sp,batch,bulkToBag());
    }
    @Override public void broadcastChanges(){
        stationAvailable.set(table!=null&&!table.portable()&&table.owningRefinery()!=null&&!table.owningRefinery().isRemoved()?1:0);
        if(!applying&&player instanceof ServerPlayer sp&&(plannedAdvanced!=advanced()
                ||quoted!=null&&quoted.toBelt()!=bulkToBelt()
                ||plannedCompanionAllowed!=CompanionEquipment.canWork(gear(),sp)
                ||equippedMode()&&targetValid.get()!=(selectedItemValid()?1:0)
                ||!ItemStack.matches(plannedWorkpiece,gear())||!ItemStack.matches(plannedMaterial,inputs.getItem(MATERIAL))
                ||sp.tickCount%10==0&&(armorTermsChanged()||changeNeedsRefresh(sp))))replan(sp);
        // Automatic winding remains a physical-bench operation; choosing equipped gear is read-only until Apply.
        if(!equippedMode() && advanced() && table.getLevel() instanceof net.minecraft.server.level.ServerLevel level && lastChargeTick!=level.getGameTime()
                && level.getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery
                && !refinery.isOverStressed() && Math.abs(refinery.getSpeed())>=32){
            lastChargeTick=level.getGameTime();
            var stack=inputs.getItem(TOOL);
            if(stack.is(EquipmentContent.HARNESS.get()) || stack.getItem() instanceof EquipmentContent.BatteryItem)
                if(DriveBattery.receive(stack,(int)Math.min(256,Math.abs(refinery.getSpeed())*CopperlineConfig.windingRate()))>0)inputs.setChanged();
        }
        super.broadcastChanges();
    }
    private boolean validInputs(Player p){
        if(!(p instanceof ServerPlayer sp))return true;
        if(quoted==null||quoted.item()!=gear()||!ItemStack.matches(gear(),plannedWorkpiece)||!ItemStack.matches(inputs.getItem(MATERIAL),plannedMaterial)
                ||armorTermsChanged()
                ||plannedAdvanced!=advanced()||plan.materialUse()>plannedMaterial.getCount()){
            replan(sp);broadcastChanges();return false;
        }
        // The inventory can fill after the quote, from a pickup or a command. Ask for room again, as the quote does,
        // rather than take the work and drop its change at the player's feet (#379).
        if(!changeFits(sp,plan,false)){replan(sp);broadcastChanges();return false;}
        return true;
    }
    private boolean changeFits(ServerPlayer sp,Plan used,boolean resultInBag){
        return roomForChange(sp,used,resultInBag)==used;
    }
    private void pay(ServerPlayer sp,Plan used){
        // Resolve the change from the material before it is spent; it never exceeds what the spent items were worth.
        var back=used.changeFor(inputs.getItem(MATERIAL));
        if(used.materialUse()>0)inputs.removeItem(MATERIAL,used.materialUse());
        // The final capacity check accounted for the result before any physical transfer.
        for(var stack:back)sp.getInventory().placeItemBackInInventory(stack);
    }
    /** The physical result arrives first. Reserve its space in the same simulation as every denomination
     * of change (#749). Cursor pickup, equipped Apply and belt delivery leave all bag space for change. */
    private Plan roomForChange(ServerPlayer sp,Plan used,boolean resultInBag){
        if(used.result().isEmpty()||!used.givesChange())return used;
        var back=used.changeFor(inputs.getItem(MATERIAL));
        var delivery=new ArrayList<ItemStack>();
        if(resultInBag)delivery.add(used.result());
        delivery.addAll(back);
        return fits(sp.getInventory().items,delivery)?used:Plan.says(CHANGE_NEEDS_ROOM,back.size());
    }
    /** Whether {@code stacks} all fit into {@code slots}, merging as the inventory does, without changing either. */
    static boolean fits(List<ItemStack> slots,List<ItemStack> stacks){
        var room=new ArrayList<ItemStack>();
        for(var slot:slots)room.add(slot.copy());
        for(var stack:stacks){
            int left=stack.getCount();
            for(int i=0;i<room.size()&&left>0;i++){
                var slot=room.get(i);
                if(slot.isEmpty())continue;
                if(!ItemStack.isSameItemSameComponents(slot,stack))continue;
                int add=Math.min(left,slot.getMaxStackSize()-slot.getCount());
                if(add>0){slot.grow(add);left-=add;}
            }
            for(int i=0;i<room.size()&&left>0;i++){
                if(!room.get(i).isEmpty())continue;
                int add=Math.min(left,stack.getMaxStackSize());
                room.set(i,stack.copyWithCount(add));left-=add;
            }
            if(left>0)return false;
        }
        return true;
    }
    private void take(Player p){
        if(equippedMode()||!(p instanceof ServerPlayer sp))return;
        var used=plan;if(used.result().isEmpty())return;
        applying=true;
        try{
            inputs.removeItem(TOOL,1);
            pay(sp,used);
            witness(sp,used);
        }finally{applying=false;}
        replan(sp);worked(sp);
    }
    private void witness(ServerPlayer sp,Plan used){
        if(used.status()==BELT_FIT)BeltWorkshop.witness(sp,plannedMaterial);
        if(OmniTool.is(used.result()))switch(used.status()){
            case INVEST,REFORGE,PREPAID_CORE,CORE_NEEDS_LEVEL->OmniTool.witness(sp,OmniTool.INVESTED);
            case TREAT,SERVICE_FIT->OmniTool.witness(sp,OmniTool.TREATED);
            case ATTACH->OmniTool.witness(sp,OmniTool.ADDED);
            case ADD_TILLING,ADD_SHEARING->OmniTool.witness(sp,OmniTool.ADDED);
            case ADD_ENGINEERING->OmniTool.witness(sp,OmniTool.ENGINEER);
            default->{}
        }
    }
    private static void worked(Player p){
        p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,net.minecraft.sounds.SoundSource.BLOCKS,.6f,1.2f);
    }

    private boolean select(ServerPlayer sp,EquippedWorkpiece.Source source){
        if(!canSelectTarget(source))return false;
        target.set(source.ordinal());
        selection=source==EquippedWorkpiece.Source.PLACED?null
            :source==EquippedWorkpiece.Source.STATION?new EquippedWorkpiece.Selection(source,stationMirror(),sp.getInventory().selected)
            :EquippedWorkpiece.Selection.of(sp,source);
        replan(sp);broadcastChanges();return true;
    }

    /** The preview is a quote, not a saved copy to overwrite live equipment with later. */
    private boolean applyEquipped(ServerPlayer sp,int expectedQuote,boolean bulk){
        // A click can arrive after a newer broadcast. Only the quote actually sent by the client can authorize payment.
        replan(sp);
        if(expectedQuote!=quoteRevision()||!canApply()||!selectedItemValid()){
            broadcastChanges();return false;
        }
        if(selection.source()==EquippedWorkpiece.Source.STATION){
            if(!hasStationRefinery()||!IntegrationContent.mayModify(sp,table.getBlockPos(),net.minecraft.world.InteractionHand.MAIN_HAND)){
                replan(sp);broadcastChanges();return false;
            }
            var material=inputs.getItem(MATERIAL);
            var fresh=bulk?batch:plan;
            if(fresh.status()!=TANK_FIT||fresh.result().isEmpty()||fresh.materialUse()<=0||fresh.materialUse()>material.getCount()
                    ||!RefineryFluidPool.isTankItem(material)){
                replan(sp);broadcastChanges();return false;
            }
            var plant=table.owningRefinery();
            applying=true;
            try{
                int installed=plant.fluids.installTanks(material,fresh.materialUse());
                if(installed<=0)return false;
                pay(sp,new Plan(fresh.result(),installed,fresh.status(),fresh.detail(),0));
                plant.setChanged();plant.sendData();
            }finally{applying=false;}
            selection=new EquippedWorkpiece.Selection(EquippedWorkpiece.Source.STATION,stationMirror(),sp.getInventory().selected);
            quoted=null;
            replan(sp);broadcastChanges();worked(sp);return true;
        }
        var actual=selection.item();
        var material=inputs.getItem(MATERIAL);
        var fresh=bulk?batch:plan; // replan above read the current item, material and station capabilities on this server thread.
        if(fresh.result().isEmpty()||fresh.materialUse()<0||fresh.materialUse()>material.getCount()
                ||fresh.result().getCount()!=1||fresh.result().getItem()!=actual.getItem()){
            replan(sp);broadcastChanges();return false;
        }
        boolean self=table!=null&&table.portableBelt()==actual;
        var replacement=actual.is(BeltContent.BELT.get())?BeltWorkshop.prepareReplacement(sp,actual,fresh.result()):null;
        if(self&&(replacement==null||replacement.table()==null))return false;
        var components=EquippedWorkpiece.replacementPatch(actual,fresh.result());
        // Everything that can refuse the operation was resolved above, on this server thread.
        applying=true;
        try{
            pay(sp,fresh);
            actual.applyComponents(components);
            if(replacement!=null){
                replacement.publishReplacement();
                if(self)table=replacement.table();
            }
            selection.source().changed(sp,actual);
            witness(sp,fresh);
        }finally{applying=false;}
        quoted=null; // A successful purchase consumes its token even when the next rank has the same price.
        replan(sp);broadcastChanges();worked(sp);return true;
    }
    @Override public boolean stillValid(Player p){
        return p==player&&(table==null?p.level().isClientSide:!table.isRemoved()&&table.stillValid(p)&&table.canOpen(p));
    }
    @Override public void removed(Player p){super.removed(p);if(!p.level().isClientSide)clearContainer(p,inputs);}
    @Override public boolean clickMenuButton(Player p,int button){
        if(StationNavigationState.handles(button))return !applying&&navigation.click(p,button);
        if(StationPlayerInventory.handlesAction(button))return playerInventory.click(p,button);
        if(!(p instanceof ServerPlayer sp)||p.containerMenu!=this
                ||!p.isAlive()||p.isSpectator()||!stillValid(p)||!getCarried().isEmpty()||!p.inventoryMenu.getCarried().isEmpty())return false;
        if(button==SELECT_PLACED)return select(sp,EquippedWorkpiece.Source.PLACED);
        if(button==SELECT_EQUIPPED){
            var options=availableTargets();
            var host=table==null?ItemStack.EMPTY:table.portableBelt();
            var preferred=options.stream().filter(source->source.stack(player)==host&&!host.isEmpty()).findFirst()
                .orElse(options.isEmpty()?EquippedWorkpiece.Source.PLACED:options.getFirst());
            return preferred!=EquippedWorkpiece.Source.PLACED&&select(sp,preferred);
        }
        if(button>=SELECT_TARGET_BASE&&button<SELECT_TARGET_BASE+EquippedWorkpiece.Source.values().length)
            return select(sp,EquippedWorkpiece.Source.byId(button-SELECT_TARGET_BASE));
        if(button>=APPLY_EQUIPPED){
            boolean bulk=(button&BULK)!=0;
            if((button&PLACED)==0)return applyEquipped(sp,(button&~BULK)-APPLY_EQUIPPED,bulk);
            if(equippedMode()||quoteRevision()<=0||button!=action(bulk)||!getSlot(RESULT).mayPickup(sp))return false;
            if(bulk)return !quickMoveStack(sp,RESULT).isEmpty();
            setCarried(plan.result().copy());take(sp);broadcastChanges();return true;
        }
        if(button==CHOOSE_REPAIR||button==CHOOSE_INVEST){
            if(!canChooseCoreWork())return false;
            investCore.set(button==CHOOSE_INVEST?1:0);
            replan(sp);broadcastChanges();return true;
        }
        if(button!=BACK_TO_WORKBENCH)return false;
        // The ordinary removed() path returns this bench's two physical inputs before the shared table opens.
        sp.openMenu(table,table.getBlockPos());
        return true;
    }
    @Override public void clicked(int index,int button,ClickType type,Player p){
        // Neither the equipped workpiece mirror nor its quoted result is a physical item to extract.
        if(index==TARGET_VIEW||equippedMode()&&(index==TOOL||index==RESULT))return;
        if(!stillValid(p)||p instanceof ServerPlayer&&p.containerMenu!=this||index>=slots.size()
                ||index>=0&&!getSlot(index).isActive())return;
        if(playerInventory.clicked(index,button,type,p))return;
        // Vanilla also places a single result in an empty number-key slot before calling onTake.
        if(index==RESULT&&type==ClickType.SWAP&&button>=0&&button<9&&p instanceof ServerPlayer sp
                &&sp.getInventory().getItem(button).isEmpty()&&!changeFits(sp,plan,true)){
            replan(sp);broadcastFullState();return;
        }
        super.clicked(index,button,type,p);
    }
    @Override public boolean canDragTo(Slot slot){return slot.isActive()&&super.canDragTo(slot);}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){
        return slot.isActive()&&super.canTakeItemForPickAll(stack,slot);
    }
    private boolean storeInInputs(ItemStack stack){
        var target=gear();
        boolean fitting=target.is(BeltContent.BELT.get())&&beltFitting(stack)
                ||target.is(CompanionContent.COMPANION.get())&&CompanionWorkshop.fitting(stack)
                ||RefineryUpgrade.isRefinery(target)&&com.simibubi.create.AllBlocks.FLUID_TANK.isIn(stack);
        int to=equipment(stack)&&!fitting?TOOL:MATERIAL;
        return moveItemStackTo(stack,to,to+1,false);
    }
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(!(p instanceof ServerPlayer)||p.containerMenu!=this||!stillValid(p)||index<0||index>=slots.size()
                ||index==TARGET_VIEW||!getSlot(index).isActive())return ItemStack.EMPTY;
        if(playerInventory.handlesQuickMove(index))
            return playerInventory.quickMove(p,index,s->moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true));
        var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
        var s=slot.getItem();var copy=s.copy();
        if(index==RESULT){
            if(p instanceof ServerPlayer sp&&(quoted.toBelt()!=bulkToBelt()||!changeFits(sp,batch,bulkToBag()))){
                replan(sp);broadcastChanges();return ItemStack.EMPTY;
            }
            var output=batch.result().copy();
            if(output.isEmpty()||!(playerInventory.showingBelt()?playerInventory.moveToBelt(output):moveItemStackTo(output,PLAYER_FIRST,PLAYER_END,true)))return ItemStack.EMPTY;
            plan=batch;
            slot.onTake(p,copy);
            broadcastChanges();
            return copy;
        }else if(index<INPUTS){
            if(!(playerInventory.showingBelt()?playerInventory.moveToBelt(s):moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true)))return ItemStack.EMPTY;
        }else{
            if(!(playerInventory.showingBelt()?playerInventory.moveToBelt(s):storeInInputs(s)))return ItemStack.EMPTY;
        }
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return copy;
    }
    public BlockPos pos(){return table==null?BlockPos.ZERO:table.getBlockPos();}
}
