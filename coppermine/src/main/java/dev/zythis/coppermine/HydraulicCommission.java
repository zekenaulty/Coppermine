package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.mixin.KineticNetworkAccess;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import net.createmod.catnip.math.VecHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Read Create's connected sources only on inspection or on the first successful hydraulic batch. */
public final class HydraulicCommission {
    static final String TURN="hydraulics/first_turn", GEARED="hydraulics/geared_line", HEAVY="hydraulics/heavy_line",
        FIELD_WORK="hydraulics/field_work", BATCH="CopperlineHydraulicSand";
    private HydraulicCommission(){}
    static boolean target(BlockState s){
        return AllBlocks.WATER_WHEEL.has(s)||AllBlocks.LARGE_WATER_WHEEL.has(s)
            ||AllBlocks.SPEEDOMETER.has(s)||AllBlocks.STRESSOMETER.has(s)||AllBlocks.MILLSTONE.has(s);
    }
    // A native wheel also accepts lava. Use Create's paddle positions and tangent test, restricted
    // to water; peeking at water anywhere near the axle can credit a dry or lava-driven wheel.
    static boolean waterDriven(WaterWheelBlockEntity wheel){
        if(!(wheel.getLevel() instanceof ServerLevel l)||wheel.getSpeed()==0||wheel.getGeneratedSpeed()==0)return false;
        var state=wheel.getBlockState();
        var axis=((IRotate)state.getBlock()).getRotationAxis(state);
        var offsets=(AllBlocks.LARGE_WATER_WHEEL.has(state)?WaterWheelBlockEntity.LARGE_OFFSETS:WaterWheelBlockEntity.SMALL_OFFSETS).get(axis);
        int score=0;
        for(var offset:offsets){
            var at=wheel.getBlockPos().offset(offset);
            if(!l.hasChunkAt(at))return false;
            var fluid=l.getFluidState(at);
            if(fluid.isEmpty())continue;
            if(!fluid.is(FluidTags.WATER))return false;
            for(var d:Direction.Plane.HORIZONTAL)if(!l.hasChunkAt(at.relative(d)))return false;
            var v=wheel.getFlowVectorAtPosition(at).multiply(axis==Direction.Axis.X?0:1,axis==Direction.Axis.Y?0:1,axis==Direction.Axis.Z?0:1).normalize();
            double t=v.dot(VecHelper.rotate(Vec3.atLowerCornerOf(offset).normalize(),90,axis));
            if(Math.abs(t)>.5)score+=(int)Math.signum(t);
        }
        return score!=0 && Integer.signum(score)==Integer.signum(wheel.flowScore);
    }
    static boolean running(KineticBlockEntity part){
        return part.hasNetwork() && part.getSpeed()!=0 && !part.isOverStressed();
    }
    static boolean sourcesVisible(KineticBlockEntity part){
        // A sleeping length of shaft does not invalidate the rest of a factory.
        return ((KineticNetworkAccess)part.getOrCreateNetwork()).copperline$unloadedCapacity()<=0;
    }
    static boolean compactPower(KineticBlockEntity part){return powerProblem(part)==null;}
    /**
     * Why {@code part} is not running on water mills alone, or null when it is. Every mill tier counts: Compact, Heavy,
     * and the sealed Advanced and Industrial mills all share one block entity.
     */
    static String powerProblem(KineticBlockEntity part){
        if(!running(part))return "This millstone isn't turning. Drive it from a water mill and relieve any overload.";
        if(!sourcesVisible(part))return "A generator on this drive is unloaded. Load its chunk so the drive can be checked.";
        boolean active=false;
        for(var src:part.getOrCreateNetwork().sources.keySet()){
            if(src.getGeneratedSpeed()==0)continue;
            if(src.isRemoved() || !(src instanceof CompactWaterMillEntity) || src.getSpeed()==0)
                return "Something other than a water mill is turning this millstone: "+src.getBlockState().getBlock().getName().getString()
                    +" at "+Copperline.coords(src.getBlockPos())+". Any Compact, Heavy, Advanced or Industrial mill counts; take the other source off this drive.";
            active=true;
        }
        return active?null:"No water mill is driving this millstone.";
    }
    public static boolean hasSample(MillstoneBlockEntity mill){return mill.getPersistentData().getBoolean(BATCH);}
    /** Any finished milling batch counts: cobblestone to sand, sand to gravel, gravel to fines. */
    public static void finishBatch(MillstoneBlockEntity mill){
        if(!hasSample(mill) && compactPower(mill)){
            mill.getPersistentData().putBoolean(BATCH,true);
            mill.setChanged();
        }
    }
    /** What a Hub exhibit's reading adds (#387): the lesson is signed on the player's own build. */
    static final String EXHIBIT="Hub exhibits are demonstrations and sign no lessons. Build and inspect your own drive outside the Hub.";
    static void inspect(ServerPlayer p,BlockPos at){
        var l=p.serverLevel();
        if(!Copperline.inspector(p.getMainHandItem()) || !l.hasChunkAt(at)
            || !ServerClaimHubAccess.mayInspect(p,at) && !Copperline.canUse(p,at,InteractionHand.MAIN_HAND))return;
        var be=l.getBlockEntity(at);
        // Hub exhibits give the same reading but sign nothing (#387): lessons come from the player's own drives.
        boolean exhibit=HubContent.exhibit(l,at);
        if(be instanceof WaterWheelBlockEntity wheel){
            if(waterDriven(wheel)&&exhibit){
                Copperline.say(p,"Hub exhibit · water wheel turning at "+Math.round(Math.abs(wheel.getGeneratedSpeed()))+" RPM. "+EXHIBIT);
            }else if(waterDriven(wheel)){
                Copperline.record(p,TURN);
                Copperline.say(p,"Water wheel witnessed at "+Math.round(Math.abs(wheel.getGeneratedSpeed()))+" RPM. Claim your gauges in The Millwright’s Ledger.");
            }else Copperline.say(p,"Give the paddles a net water current and relieve any overload. A wheel turned by its neighbour alone cannot sign this reading.");
            return;
        }
        if(be instanceof MillstoneBlockEntity mill){
            var problem=powerProblem(mill);
            if(problem!=null)Copperline.say(p,problem);
            else if(exhibit)Copperline.say(p,"Hub exhibit · this millstone runs on its water mill"+(hasSample(mill)?" and has milled a batch. ":". ")+EXHIBIT);
            else if(!hasSample(mill))Copperline.say(p,"The drive checks out. Now feed this millstone something to mill (cobblestone makes sand) and inspect it again once a batch finishes.");
            else{
                Copperline.record(p,FIELD_WORK);
                Copperline.say(p,"Work for the works. Ada has entered this millstone’s first water-mill batch in your folio.");
            }
            return;
        }
        if(!(be instanceof KineticBlockEntity gauge)||!(AllBlocks.SPEEDOMETER.has(gauge.getBlockState())||AllBlocks.STRESSOMETER.has(gauge.getBlockState())))return;
        if(!running(gauge)){Copperline.say(p,"The gauge has stopped. Check the water, gear mesh and stress load.");return;}
        if(!sourcesVisible(gauge)){Copperline.say(p,"A generator on this drive is unloaded. Load the wheel bank so its capacity can be accounted for.");return;}
        // Any drive can teach the two-stage gear train (#268). The water-wheel reading below is unchanged; it stays quiet
        // after a new lesson unless this same reading also signs it.
        boolean taught=false;
        if(!exhibit&&!Copperline.has(p,GearTrain.LESSON)){
            var train=GearTrain.find(gauge);
            if(train!=null){
                Copperline.record(p,GearTrain.LESSON);taught=true;
                Copperline.say(p,train.reading()+" The Compound Gearbox plans are open at your Project Table.");
            }
        }
        int wheels=0,large=0;float su=0;
        var net=gauge.getOrCreateNetwork();
        for(var src:net.sources.keySet()){
            if(src.getGeneratedSpeed()==0)continue;
            if(src.isRemoved() || !(src instanceof WaterWheelBlockEntity wheel) || !waterDriven(wheel)){
                if(!taught)Copperline.say(p,"Isolate the water wheels for the reading. Another source is driving this network.");return;
            }
            wheels++;if(AllBlocks.LARGE_WATER_WHEEL.has(src.getBlockState()))large++;
            su+=net.getActualCapacityOf(src);
        }
        int target=CompactWaterMillEntity.outputRpm(false);
        float rpm=Math.abs(gauge.getSpeed());
        String reading=Math.round(rpm)+" RPM, "+Math.round(su)+" SU from "+wheels+" working water wheel"+(wheels==1?"":"s")+" ("+large+" large). ";
        if(exhibit){Copperline.say(p,"Hub exhibit · "+reading+EXHIBIT);return;}
        if(wheels<4||rpm!=target){if(!taught)Copperline.say(p,reading+"Measure the output at "+target+" RPM with at least four water wheels on this drive.");return;}
        Copperline.record(p,TURN); Copperline.record(p,GEARED);
        if(large>=4)Copperline.record(p,HEAVY);
        Copperline.say(p,reading+(large>=4?"Both water mill plans are open at your Project Table.":"The Compact Water Mill plan is open. Four large wheels earn the heavy plan."));
    }
}
