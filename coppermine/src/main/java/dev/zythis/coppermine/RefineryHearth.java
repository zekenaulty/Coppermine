package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** An actual paid hearth, including its stored heat and cap, hosted on the refinery's thermal node. */
public final class RefineryHearth implements ThermalReceiver,ThermalStore {
    private final AdvancedRefineryEntity host;
    private ItemStack fitted=ItemStack.EMPTY;
    private long joules;
    private HeatLevel cap=HeatLevel.SEETHING,heat=HeatLevel.NONE;
    RefineryHearth(AdvancedRefineryEntity host){this.host=host;}
    public static boolean accepts(ItemStack stack){return stack.getItem() instanceof BlockItem b&&b.getBlock() instanceof SolarHearthBlock;}
    private SolarHearthBlock block(){return accepts(fitted)?(SolarHearthBlock)((BlockItem)fitted.getItem()).getBlock():null;}
    public boolean empty(){return fitted.isEmpty();}
    public int watts(){var b=block();return b==null?0:b.kilowatts*1000;}
    private int cells(){var b=block();return b==null?0:b.cells;}
    public ItemStack sample(){return fitted.copy();}
    public HeatLevel heatLevel(){return empty()||isPaused()?HeatLevel.NONE:heat;}
    boolean install(ItemStack stack){
        if(!empty()||!accepts(stack))return false;
        fitted=stack.copyWithCount(1);
        var data=fitted.getOrDefault(FanModuleContent.CARGO.get(),CustomData.EMPTY).copyTag();
        joules=Math.clamp(data.getLong("StoredJoules"),0,capacity());cap=ThermalReceiver.readCap(data.getString("Cap"));
        changed();return true;
    }
    /** Returns the hearth with its heat. A ThermoCell rack (#161) holds it in place: its cells sit on this node. */
    public ItemStack remove(){
        if(empty()||!host.thermalCells.empty())return ItemStack.EMPTY;
        var result=fitted.copy();var data=result.getOrDefault(FanModuleContent.CARGO.get(),CustomData.EMPTY).copyTag();
        data.remove("StoredJoules");data.remove("Cap");
        if(joules>0)data.putLong("StoredJoules",joules);
        if(cap!=HeatLevel.SEETHING)data.putString("Cap",cap.getSerializedName());
        if(data.isEmpty())result.remove(FanModuleContent.CARGO.get());else result.set(FanModuleContent.CARGO.get(),CustomData.of(data));
        fitted=ItemStack.EMPTY;joules=0;cap=HeatLevel.SEETHING;heat=HeatLevel.NONE;changed();return result;
    }
    private void changed(){host.setChanged();if(!host.portable()&&host.getLevel()!=null&&!host.getLevel().isClientSide){SolarThermalNetwork.markDirty(host.getLevel(),host.getBlockPos());host.sendData();}}
    /** The refinery's pause holds the hearth too: block redstone, or the pause's channel endpoint (#162). */
    @Override public boolean isPaused(){return host.isRemoved()||host.getLevel()==null||host.redstonePaused();}
    /** Off the heat network the hearth runs its own loop. Its ThermoCell rack (#161) stores and returns heat with it. */
    void portableTick(int solarWatts){portableTick(solarWatts,null);}
    /**
     * {@code coupler}, when there is one, is offered each tick's spare joules and returns what it took. Heat is spare only
     * while the kiln already has the best level its cap allows, so the kiln and any level it could still reach come first.
     */
    void portableTick(int solarWatts,java.util.function.LongUnaryOperator coupler){
        if(empty())return;
        var rack=host.thermalCells;
        int supplied=watts()+solarWatts;
        // Each store gives at most its own rate, and only from heat it holds.
        long available=Math.min(maxDischargeWatts(),joules*20)+rack.dischargeWatts();
        HeatLevel next=HeatLevel.NONE;
        for(var candidate:new HeatLevel[]{HeatLevel.SEETHING,HeatLevel.KINDLED,HeatLevel.SMOULDERING}){
            int demand=SolarThermalNetwork.wattsForLevel(candidate);
            if(candidate.isAtLeast(cap)&&candidate!=cap)continue;
            if(supplied+available<demand)continue;
            next=candidate;
            long difference=(supplied-demand)/20L;
            if(coupler!=null&&difference>0&&!isPaused()&&(next==cap||next==HeatLevel.SEETHING))
                difference-=Math.clamp(coupler.applyAsLong(difference),0,difference);
            if(difference>0){long kept=insertJoules(Math.min(difference,maxChargeWatts()/20));rack.insert(difference-kept);}
            else if(difference<0){long got=extractJoules(-difference);if(got<-difference)rack.extract(-difference-got);}
            break;
        }
        applyNetworkResult(next,null);
    }
    @Override public HeatLevel heatCap(){return cap;}
    @Override public void applyNetworkResult(HeatLevel next,SolarThermalNetwork.Summary summary){if(heat!=next){heat=next;host.setChanged();host.sendData();}}
    @Override public long storedJoules(){return joules;}
    @Override public long capacity(){return SolarThermalNetwork.CELL_CAPACITY_JOULES*cells();}
    @Override public long maxChargeWatts(){return (long)SolarThermalNetwork.CELL_MAX_CHARGE_WATTS*cells();}
    @Override public long maxDischargeWatts(){return (long)SolarThermalNetwork.CELL_MAX_DISCHARGE_WATTS*cells();}
    @Override public long standbyLossJoules(){return SolarThermalNetwork.CELL_STANDBY_LOSS_JOULES*cells();}
    @Override public boolean isHoldingReserve(){return isPaused();}
    @Override public long insertJoules(long amount){long n=Math.min(Math.max(0,amount),capacity()-joules);joules+=n;if(n>0)host.setChanged();return n;}
    @Override public long extractJoules(long amount){long n=Math.min(Math.max(0,amount),joules);joules-=n;if(n>0)host.setChanged();return n;}
    @Override public void applyNetworkSummary(SolarThermalNetwork.Summary summary){}
    void write(CompoundTag tag,HolderLookup.Provider regs){
        if(empty())return;var data=new CompoundTag();data.put("Item",fitted.save(regs));data.putLong("Joules",joules);data.putString("Cap",cap.getSerializedName());data.putString("Heat",heat.getSerializedName());tag.put("InstalledHearth",data);
    }
    void read(CompoundTag tag,HolderLookup.Provider regs){
        var data=tag.getCompound("InstalledHearth");var item=ItemStack.parseOptional(regs,data.getCompound("Item"));
        fitted=accepts(item)?item.copyWithCount(1):ItemStack.EMPTY;joules=Math.clamp(data.getLong("Joules"),0,capacity());cap=ThermalReceiver.readCap(data.getString("Cap"));
        // Heat is telemetry, recalculated by the thermal graph before any server production tick.
        heat=HeatLevel.NONE;for(var h:HeatLevel.values())if(h.getSerializedName().equals(data.getString("Heat")))heat=h;
    }
}
