package dev.mycraft.copperline;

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
    private int keys, lastInputTick;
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
        keys=0;
    }
    void acceptControls(Player pilot,int buttons){
        if (level().isClientSide || getFirstPassenger()!=pilot) return;
        // Ignore out-of-format packets. A held switch advances the governor only on its rising edge.
        if ((buttons & ~127)!=0) return;
        if ((buttons & SHIFT_GEAR)!=0 && (keys & SHIFT_GEAR)==0){
            entityData.set(GEAR,(gear()+1)%TRAVEL.length);
            pilot.displayClientMessage(Component.translatable("chopper.mycraft.gear."+gear()),true);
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
            int fore=axis(FORWARD,BACK), side=axis(RIGHT,LEFT), vertical=axis(RISE,DESCEND);
            float yaw=Mth.approachDegrees(getYRot(),pilot.getYRot(),9);
            float pitch=Mth.clamp(pilot.getXRot(),-60,60);
            setYRot(yaw);
            setXRot(Mth.approach(getXRot(),fore*pitch*.26f,2.25f));
            Vec3 nose=Vec3.directionFromRotation(pitch,yaw);
            Vec3 starboard=Vec3.directionFromRotation(0,yaw+90);
            Vec3 course=nose.scale(fore).add(starboard.scale(side));
            if (course.lengthSqr()>1) course=course.normalize();
            wanted=new Vec3(course.x*TRAVEL[gear()],(vertical==0?course.y:vertical)*LIFT[gear()],course.z*TRAVEL[gear()]);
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
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(1.9,.6,1.9);}
}
