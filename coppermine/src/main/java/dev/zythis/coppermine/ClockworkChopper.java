package dev.zythis.coppermine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A single-seat survey craft. The client's pilot sends switch positions and the server flies the hull. */
public final class ClockworkChopper extends VehicleEntity {
    public static final int FORWARD=1, BACK=2, LEFT=4, RIGHT=8, RISE=16, DESCEND=32, SHIFT_GEAR=64;
    private static final EntityDataAccessor<Integer> GEAR=SynchedEntityData.defineId(ClockworkChopper.class,EntityDataSerializers.INT);
    private static final double[] TRAVEL={.20,.43,.73};
    private static final double[] LIFT={.17,.24,.32};
    /** How long crouch is held, with a gun that uses it, before the pilot is told how to climb out. */
    private static final int CROUCH_HINT=8;
    private int keys, lastInputTick;
    private int crouchTicks;
    private boolean gunUsed;
    private double targetX,targetY,targetZ;
    private float targetYaw,targetPitch;
    private int lerpSteps;
    private float lastRotor,rotor,rotorRate;

    public ClockworkChopper(EntityType<? extends ClockworkChopper> type,Level level){
        super(type,level);
        blocksBuilding=true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder){
        super.defineSynchedData(builder);
        builder.define(GEAR,0);
    }
    public int gear(){return entityData.get(GEAR);}
    public float rotorAngle(float partial){return Mth.lerp(partial,lastRotor,rotor);}
    @Override protected void addAdditionalSaveData(CompoundTag tag){tag.putInt("FlightGear",gear());}
    @Override protected void readAdditionalSaveData(CompoundTag tag){entityData.set(GEAR,Mth.clamp(tag.getInt("FlightGear"),0,2));}
    @Override public boolean isPickable(){return isAlive();}
    @Override public boolean canBeCollidedWith(){return isAlive();}
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source){return false;}
    @Override protected Item getDropItem(){return ChopperContent.ITEM.get();}
    @Override public ItemStack getPickResult(){return new ItemStack(getDropItem());}
    @Override protected boolean canAddPassenger(Entity passenger){return passenger instanceof Player && !isVehicle();}
    @Override public InteractionResult interact(Player player,InteractionHand hand){
        if (player.isSecondaryUseActive() || isVehicle()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        return player.startRiding(this)?InteractionResult.CONSUME:InteractionResult.PASS;
    }
    @Override protected void removePassenger(Entity passenger){
        super.removePassenger(passenger);
        keys=0;crouchTicks=0;gunUsed=false;
    }
    void gunUsed(){gunUsed=true;}
    /**
     * Whether the pilot climbs out this tick, asked once a tick. Crouch is both dismount and the gun's second function (#997).
     * With such a gun in hand, holding crouch keeps the pilot aboard and letting go without using the gun climbs out.
     * With anything else in hand crouch dismounts at once.
     */
    public boolean pilotLeaves(Player pilot,boolean crouching){
        boolean gun=FlintlockPistol.crouchMatters(pilot);
        // The server decides. The client only keeps its own crouch, which vanilla clears for a rider about to leave.
        if (level().isClientSide) return crouching && !gun;
        boolean used=gunUsed || FlintlockPistol.busy(pilot);
        if (crouching){
            if (!gun && !(crouchTicks>0 && used)) return true;
            gunUsed=used;
            if (++crouchTicks==CROUCH_HINT && !used)
                pilot.displayClientMessage(Component.translatable("chopper.coppermine.crouch_gun",Component.keybind("key.sneak")),true);
            return false;
        }
        boolean leaves=crouchTicks>0 && !used;
        crouchTicks=0;gunUsed=false;
        return leaves;
    }
    void acceptControls(Player pilot,int buttons){
        if (level().isClientSide || getFirstPassenger()!=pilot) return;
        // Ignore out-of-format packets. A held switch advances the governor only on its rising edge.
        if ((buttons & ~127)!=0) return;
        if ((buttons & SHIFT_GEAR)!=0 && (keys & SHIFT_GEAR)==0){
            entityData.set(GEAR,(gear()+1)%TRAVEL.length);
            pilot.displayClientMessage(Component.translatable("chopper.coppermine.gear."+gear()),true);
        }
        keys=buttons;
        lastInputTick=tickCount;
    }
    private int axis(int positive,int negative){
        return ((keys & positive)!=0?1:0)-((keys & negative)!=0?1:0);
    }
    @Override public void tick(){
        super.tick();
        if (getHurtTime()>0) setHurtTime(getHurtTime()-1);
        if (getDamage()>0) setDamage(Math.max(0,getDamage()-1));
        if (level().isClientSide){
            if (lerpSteps>0) lerpPositionAndRotationStep(lerpSteps--,targetX,targetY,targetZ,targetYaw,targetPitch);
            float targetRate=isVehicle()?24+gear()*7:onGround() || isInWater()?0:9;
            rotorRate=Mth.approach(rotorRate,targetRate,2);
            if (rotor>=360) rotor-=360;
            lastRotor=rotor;
            rotor+=rotorRate;
            return;
        }
        Vec3 wanted;
        if (getFirstPassenger() instanceof Player pilot){
            if (tickCount-lastInputTick>12) keys=0;
            int fore=axis(FORWARD,BACK);
            float yaw=Mth.approachDegrees(getYRot(),pilot.getYRot(),9);
            float pitch=Mth.clamp(pilot.getXRot(),-60,60);
            setYRot(yaw);
            setXRot(Mth.approach(getXRot(),fore*pitch*.26f,2.25f));
            wanted=ClockworkFlight.course(keys,yaw,pitch,TRAVEL[gear()],LIFT[gear()]);
            pilot.resetFallDistance();
        }else{
            setXRot(Mth.approach(getXRot(),0,2));
            wanted=new Vec3(0,-.12,0);
        }
        if (isInWater()){
            double depth=getFluidHeight(FluidTags.WATER);
            // Keep the gunwales above the waterline, including when the rider continues to descend.
            wanted=new Vec3(wanted.x,Math.max(wanted.y,Mth.clamp((depth-.14)*.48,-.07,.20)),wanted.z);
        }
        if (getY()>=level().getMaxBuildHeight()-getBbHeight()) wanted=new Vec3(wanted.x,Math.min(0,wanted.y),wanted.z);
        Vec3 motion=getDeltaMovement().lerp(wanted,.22);
        if (motion.lengthSqr()<.000001) motion=Vec3.ZERO;
        AABB next=getBoundingBox().move(motion);
        if (!level().hasChunksAt(Mth.floor(next.minX),Mth.floor(next.minZ),Mth.floor(next.maxX),Mth.floor(next.maxZ)))
            motion=Vec3.ZERO;
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
        resetFallDistance();
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps){
        targetX=x; targetY=y; targetZ=z; targetYaw=yaw; targetPitch=pitch;
        lerpSteps=Math.max(1,steps);
    }
    @Override public double lerpTargetX(){return lerpSteps>0?targetX:getX();}
    @Override public double lerpTargetY(){return lerpSteps>0?targetY:getY();}
    @Override public double lerpTargetZ(){return lerpSteps>0?targetZ:getZ();}
    @Override public float lerpTargetYRot(){return lerpSteps>0?targetYaw:getYRot();}
    @Override public float lerpTargetXRot(){return lerpSteps>0?targetPitch:getXRot();}
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.9,1,1.9);}
}
