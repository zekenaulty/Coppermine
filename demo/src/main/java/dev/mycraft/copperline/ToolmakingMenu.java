package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;

/**
 * The Toolmaking Module's bench, where an Omni-Tool is developed. Put the tool on the left and a material on the right:
 * <ul>
 *   <li>its core material mends it (when worn), as many units as it needs;</li>
 *   <li>any other tool material ({@link OmniMaterial}) is invested, one unit at a time, each costing a little more
 *       than the last, and reforges the core when the tool qualifies;</li>
 *   <li>a hoe adds tilling and shears add shearing, for a player of high enough Harvest rank;</li>
 *   <li>a treatment item ({@link OmniTreatment}) works in one more level of its treatment, if the tool has room.</li>
 * </ul>
 * The result shows on the right with a line saying what taking it does; taking it spends exactly that.
 */
public final class ToolmakingMenu extends AbstractContainerMenu {
    public static final int TOOL=0,MATERIAL=1,INPUTS=2,RESULT=2,PLAYER_FIRST=3,PLAYER_END=39;
    public static final int BACK_TO_WORKBENCH=0, CHOOSE_REPAIR=1, CHOOSE_INVEST=2;
    /** What the bench would do, for the screen's status line. */
    public static final int EMPTY=0,REPAIR=1,INVEST=2,REFORGE=3,ADD_TILLING=4,NEEDS_RANK=5,NEEDS_MORE=6,NOT_MATERIAL=7,CORE_NEEDS_LEVEL=8,ADD_SHEARING=9,NOT_TOOL=10,NOTHING_TO_DO=11,TREAT=12,NEEDS_ROOM=13,AT_MAX=14,ADD_ENGINEERING=15,NEEDS_BUILD_RANK=16,PREPAID_CORE=17,CHARGE=18;
    private final ProjectTableEntity table;
    private final Player player;
    private final SimpleContainer inputs=new SimpleContainer(INPUTS){
        @Override public void setChanged(){super.setChanged();slotsChanged(this);}
    };
    private final SimpleContainer result=new SimpleContainer(1);
    private Plan plan=Plan.NONE;
    private final DataSlot status=DataSlot.standalone(),detail=DataSlot.standalone(),investCore=DataSlot.standalone();
    private long lastChargeTick=Long.MIN_VALUE;

    /** What taking the result does: the tool afterwards, what it uses of the material, and the status line. */
    public record Plan(ItemStack result,int materialUse,int status,int detail){
        static final Plan NONE=new Plan(ItemStack.EMPTY,0,EMPTY,0);
        static Plan says(int status,int detail){return new Plan(ItemStack.EMPTY,0,status,detail);}
    }

    public ToolmakingMenu(int id,Inventory inv,RegistryFriendlyByteBuf buf){this(id,inv,(ProjectTableEntity)null);buf.readBlockPos();}
    public ToolmakingMenu(int id,Inventory inv,ProjectTableEntity table){
        super(ToolmakingContent.MENU.get(),id);this.table=table;this.player=inv.player;
        if(table!=null && table.getLevel()!=null && !table.getLevel().isClientSide
                && table.getLevel().getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery && refinery.hasNetwork())
            refinery.getOrCreateNetwork().updateStressFor(refinery,refinery.calculateStressApplied());
        addSlot(new Slot(inputs,TOOL,35,35){
            @Override public boolean mayPlace(ItemStack s){return OmniTool.is(s)||EquipmentProgress.is(s)||s.getItem() instanceof EquipmentContent.BatteryItem;}
            @Override public int getMaxStackSize(){return 1;}
        });
        addSlot(new Slot(inputs,MATERIAL,71,35){
            @Override public boolean mayPlace(ItemStack stack){return acceptsMaterial(stack)||OmniTool.repairValue(inputs.getItem(TOOL),stack)>0;}
        });
        addSlot(new Slot(result,0,134,35){
            @Override public boolean mayPlace(ItemStack s){return false;}
            @Override public void onTake(Player p,ItemStack taken){take(p);super.onTake(p,taken);}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inv,9+row*9+col,8+18*col,84+18*row));
        for(int col=0;col<9;col++)addSlot(new Slot(inv,col,8+18*col,142));
        addDataSlot(status);addDataSlot(detail);addDataSlot(investCore);
    }
    public ItemStack preview(){return result.getItem(0).copy();}
    public int status(){return status.get();}
    public int detail(){return detail.get();}
    public boolean investingCore(){return investCore.get()!=0;}
    public boolean canChooseCoreWork(){
        var tool=inputs.getItem(TOOL);
        var material=inputs.getItem(MATERIAL);
        return tool.isDamaged()&&OmniMaterial.of(material)!=null
                && (OmniTool.is(tool)&&material.is(OmniTool.core(tool))
                    ||EquipmentProgress.is(tool)&&material.is(net.minecraft.world.item.Items.COPPER_INGOT));
    }

    private static boolean acceptsMaterial(ItemStack stack){
        return OmniMaterial.of(stack)!=null || OmniTreatment.of(stack)!=null || stack.is(net.minecraft.world.item.Items.COPPER_INGOT)
            || stack.getItem() instanceof EquipmentContent.Fitting
            || stack.getItem() instanceof HoeItem || stack.getItem() instanceof ShearsItem
            || stack.is(com.simibubi.create.AllItems.WRENCH.get());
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
        return plan(tool,material,who,false);
    }
    private static Plan plan(ItemStack tool,ItemStack material,ServerPlayer who,boolean investCore){
        if(tool.isEmpty())return material.isEmpty()?Plan.NONE:Plan.says(NOT_TOOL,0);
        if(material.isEmpty()&&(tool.is(EquipmentContent.HARNESS.get()) || tool.getItem() instanceof EquipmentContent.BatteryItem))
            return Plan.says(CHARGE,(int)(100L*DriveBattery.charge(tool)/DriveBattery.capacity(tool)));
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
                return Plan.says(NEEDS_ROOM,Math.max(1,next-OmniTool.totalLevels(tool)));
            }
            if(material.getCount()<treatment.count())return Plan.says(NEEDS_MORE,treatment.count());
            return new Plan(OmniTool.treat(tool,t),treatment.count(),TREAT,treatment.count());
        }
        return investment(tool,material);
    }
    private static Plan investment(ItemStack tool,ItemStack material){
        var m=OmniMaterial.of(material);
        if(m==null)return Plan.says(NOT_MATERIAL,0);
        if(OmniTool.prepaidCore(tool,material.getItem()))
            return new Plan(OmniTool.reforgePrepaid(tool,material.getItem()),0,PREPAID_CORE,0);
        int cost=OmniTool.investCost(tool,material.getItem());
        if(material.getCount()<cost)return Plan.says(NEEDS_MORE,cost);
        if(OmniTool.reforges(tool,material.getItem()))return new Plan(OmniTool.invest(tool,material.getItem()),cost,REFORGE,cost);
        // A better core the tool has not grown into yet: say what it is missing.
        if(m.core().isPresent()&&material.getItem()!=OmniTool.core(tool)&&m.core().get().tier()>=OmniTool.coreSpec(tool).tier()
                &&OmniTool.upgrades(tool).units(material.getItem())+1>=m.core().get().units()
                &&OmniTool.level(tool,OmniTool.Function.MINING)<m.core().get().miningLevel())
            return new Plan(OmniTool.invest(tool,material.getItem()),cost,CORE_NEEDS_LEVEL,m.core().get().miningLevel());
        return new Plan(OmniTool.invest(tool,material.getItem()),cost,INVEST,cost);
    }
    @Override public void slotsChanged(Container c){
        super.slotsChanged(c);
        if(c!=inputs||!(player instanceof ServerPlayer sp))return;
        replan(sp);broadcastChanges();
    }
    private void replan(ServerPlayer sp){
        if(!canChooseCoreWork())investCore.set(0);
        plan=plan(inputs.getItem(TOOL),inputs.getItem(MATERIAL),sp,investingCore());
        result.setItem(0,plan.result().copy());status.set(plan.status());detail.set(plan.detail());
    }
    @Override public void broadcastChanges(){
        if(table!=null && table.getLevel() instanceof net.minecraft.server.level.ServerLevel level && lastChargeTick!=level.getGameTime()
                && level.getBlockEntity(table.getBlockPos()) instanceof AdvancedRefineryEntity refinery
                && !refinery.isOverStressed() && Math.abs(refinery.getSpeed())>=32){
            lastChargeTick=level.getGameTime();
            var stack=inputs.getItem(TOOL);
            if(stack.is(EquipmentContent.HARNESS.get()) || stack.getItem() instanceof EquipmentContent.BatteryItem)
                if(DriveBattery.receive(stack,(int)Math.min(256,Math.abs(refinery.getSpeed())*CopperlineConfig.windingRate()))>0)inputs.setChanged();
        }
        super.broadcastChanges();
    }
    private void take(Player p){
        if(!(p instanceof ServerPlayer sp))return;
        var used=plan;if(used.result().isEmpty())return;
        inputs.removeItem(TOOL,1);
        if(used.materialUse()>0)inputs.removeItem(MATERIAL,used.materialUse());
        if(OmniTool.is(used.result()))switch(used.status()){
            case INVEST,REFORGE,PREPAID_CORE,CORE_NEEDS_LEVEL->OmniTool.witness(sp,OmniTool.INVESTED);
            case TREAT->OmniTool.witness(sp,OmniTool.TREATED);
            case ADD_TILLING,ADD_SHEARING->OmniTool.witness(sp,OmniTool.ADDED);
            case ADD_ENGINEERING->OmniTool.witness(sp,OmniTool.ENGINEER);
            default->{}
        }
        replan(sp);
        p.level().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,net.minecraft.sounds.SoundSource.BLOCKS,.6f,1.2f);
    }
    @Override public boolean stillValid(Player p){
        if(table==null)return p.level().isClientSide;
        return !table.isRemoved()&&table.stillValid(p)&&(table.carrier()==null||table.canOpen(p))&&table.hasModule(StationModule.TOOLMAKING);
    }
    @Override public void removed(Player p){super.removed(p);if(!p.level().isClientSide)clearContainer(p,inputs);}
    @Override public boolean clickMenuButton(Player p,int button){
        if(!(p instanceof ServerPlayer sp)||p.containerMenu!=this
                ||!stillValid(p)||!getCarried().isEmpty())return false;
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
    @Override public ItemStack quickMoveStack(Player p,int index){
        if(index<0||index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(p))return ItemStack.EMPTY;
        var s=slot.getItem();var copy=s.copy();
        if(index==RESULT){
            if(!moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true))return ItemStack.EMPTY;
            slot.onTake(p,copy);
        }else if(index<INPUTS){
            if(!moveItemStackTo(s,PLAYER_FIRST,PLAYER_END,true))return ItemStack.EMPTY;
        }else{
            int to=OmniTool.is(s)||EquipmentProgress.is(s)||s.getItem() instanceof EquipmentContent.BatteryItem?TOOL:MATERIAL;
            if(!moveItemStackTo(s,to,to+1,false))return ItemStack.EMPTY;
        }
        if(s.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
        return copy;
    }
    public BlockPos pos(){return table==null?BlockPos.ZERO:table.getBlockPos();}
}
