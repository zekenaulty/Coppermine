package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.pathfinder.PathType;

/** Native ground navigation and collision. The dock's revocable trip owns every paid item and all energy. */
public class MobileGolem extends PathfinderMob {
    private static final net.minecraft.network.syncher.EntityDataAccessor<String> ROLE=net.minecraft.network.syncher.SynchedEntityData.defineId(MobileGolem.class,net.minecraft.network.syncher.EntityDataSerializers.STRING);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> PAINT=net.minecraft.network.syncher.SynchedEntityData.defineId(MobileGolem.class,net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> POWER=net.minecraft.network.syncher.SynchedEntityData.defineId(MobileGolem.class,net.minecraft.network.syncher.EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> MATERIAL =
            SynchedEntityData.defineId(MobileGolem.class, EntityDataSerializers.ITEM_STACK);
    final BuilderMotion buildMotion = new BuilderMotion();
    public ItemStack buildMaterial() { return entityData.get(MATERIAL); }
    public boolean builderFlying() { return (powerBits() & 16) != 0; }
    void showBuilder(boolean rotor, ItemStack load) {
        if (!ItemStack.isSameItemSameComponents(buildMaterial(), load))
            entityData.set(MATERIAL, load.copyWithCount(1));
        showPower((powerBits() & 7) | (rotor ? 8 : 0) | (builderFlying() ? 16 : 0));
    }
    void flightForBuild(boolean active) {
        showPower(active ? powerBits() | 16 : powerBits() & ~16);
        setNoGravity(active);
    }
    @Override public void travel(Vec3 input) {
        if (level() instanceof ServerLevel && builderFlying()) {
            move(MoverType.SELF, getDeltaMovement());
            resetFallDistance();
        } else super.travel(input);
    }
    private BlockPos home=BlockPos.ZERO;
    private UUID worker,trip;
    private int tripTicks,failures;
    private int pathAttempts;
    private long pathNanos;
    private String pathBlocker="";
    private long nextPath;
    private BlockPos lastTarget;
    private BlockPos inactiveStep;
    public MobileGolem(EntityType<? extends MobileGolem> type,Level level){
        super(type,level);setPersistenceRequired();setPathfindingMalus(PathType.WATER,-1);setPathfindingMalus(PathType.LAVA,-1);
        getNavigation().setCanFloat(false);
    }
    public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.MOVEMENT_SPEED,.25).add(Attributes.FOLLOW_RANGE,32).add(Attributes.STEP_HEIGHT,1).add(Attributes.KNOCKBACK_RESISTANCE,.9);}
    @Override protected void registerGoals(){}
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(ROLE,"artisan");b.define(PAINT,-1);b.define(POWER,0);b.define(MATERIAL,ItemStack.EMPTY);}
    public int powerBits(){return entityData.get(POWER);}
    protected void showPower(int bits){entityData.set(POWER,bits);}
    void refreshEquipment(AbstractMechanicalGolemEntity dock){
        var battery=dock.mobility.fittings.getStackInSlot(0);int tier=battery.getItem() instanceof EquipmentContent.BatteryItem cell?cell.tier:0;
        entityData.set(POWER,(powerBits() & 24) | tier | (dock.mobility.fittings.getStackInSlot(1).isEmpty()?0:4));
    }
    public String role(){return entityData.get(ROLE);}
    public net.minecraft.world.item.DyeColor paint(){int color=entityData.get(PAINT);return color<0?null:net.minecraft.world.item.DyeColor.byId(color);}
    protected void appearance(String role, net.minecraft.world.item.DyeColor paint) {
        entityData.set(ROLE, role);
        entityData.set(PAINT, paint == null ? -1 : paint.getId());
    }
    void bind(AbstractMechanicalGolemEntity dock,UUID trip){home=dock.getBlockPos();worker=dock.workerId();this.trip=trip;setCustomName(dock.getName());entityData.set(ROLE,dock.workerRole());entityData.set(PAINT,dock.paintColor()==null?-1:dock.paintColor().getId());refreshEquipment(dock);}
    public UUID worker(){return worker;}
    public UUID trip(){return trip;}
    public BlockPos home(){return home;}
    public int tripTicks(){return tripTicks;}
    public int pathAttempts(){return pathAttempts;}
    public long pathNanos(){return pathNanos;}
    public String pathBlocker(){return pathBlocker;}
    int pathFailures(){return failures;}
    void resetFailures(){failures=0;nextPath=0;}
    public AbstractMechanicalGolemEntity dock(){
        return level().isLoaded(home)&&level().getBlockEntity(home) instanceof AbstractMechanicalGolemEntity d&&d.workerId().equals(worker)?d:null;
    }
    // Native navigation reads FOLLOW_RANGE plus eight blocks in every direction.
    // Check the margin before paying for a walking tick. A missing chunk is not a path failure.
    boolean routeLoaded(ServerLevel level, BlockPos target) {
        // stop() drops the native path. Remember the missing step so we don't pay for
        // another attempt on every tick. A recall has a different target and can proceed.
        if (inactiveStep != null) {
            if (target.equals(lastTarget) && !GolemOperator.ticking(level, inactiveStep)) return false;
            inactiveStep = null;
        }
        var path = getNavigation().getPath();
        if (target.equals(lastTarget) && path != null && !path.isDone()) {
            if (!GolemOperator.ticking(level, path.getNextNodePos())) {
                inactiveStep = path.getNextNodePos();
                return false;
            }
            if (level.getGameTime() < nextPath) return true;
        }
        var p = blockPosition();
        int margin = CopperlineConfig.mobileRange() + 8;
        return level.hasChunksAt(p.offset(-margin,-1,-margin), p.offset(margin,1,margin));
    }

    void route(BlockPos target){
        if(level().getGameTime()<nextPath&&target.equals(lastTarget))return;
        // Low charge or a changed order may have redirected this trip since the preflight.
        if (!routeLoaded((ServerLevel) level(), target)) { getNavigation().stop(); return; }
        lastTarget=target;nextPath=level().getGameTime()+40;
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(CopperlineConfig.mobileRange());
        long began=System.nanoTime();pathAttempts++;
        var path=getNavigation().createPath(target,0);
        // The mobility controller supplies a standing cell on the registered face, never the solid inventory block.
        pathNanos+=System.nanoTime()-began;
        if(path==null||!path.canReach()){pathBlocker="no walkable path to "+target.toShortString();failures++;getNavigation().stop();return;}
        pathBlocker="";
        failures=0;getNavigation().moveTo(path,1);
    }
    @Override public void tick(){
        if (level() instanceof ServerLevel server && !serverStep(server)) return;
        super.tick();
    }
    protected boolean serverStep(ServerLevel server) {
        if(isDeadOrDying()){getNavigation().stop();return true;}
        if(!GolemOperator.ticking(server, home)){getNavigation().stop();setDeltaMovement(0,getDeltaMovement().y,0);return true;}
        var dock=dock();if(dock==null||!dock.mobility.owns(this)){discard();return false;}
        if (!dock.mobility.routeTicking(this)) {
            getNavigation().stop();
            // Preserve ground contact. Zeroing gravity makes native navigation reject
            // the first path on resume and spend a whole retry interval standing still.
            setDeltaMovement(0, builderFlying() ? 0 : getDeltaMovement().y, 0);
            nextPath = 0;
            dock.mobility.state(GolemMobility.ROUTE_PAUSED);
            return true;
        }
        tripTicks++;dock.mobility.step(this);
        return !isRemoved();
    }
    @Override public void die(net.minecraft.world.damagesource.DamageSource source){
        if(!level().isClientSide){var dock=dock();if(dock!=null&&dock.mobility.owns(this))dock.mobility.state("Worker disabled at "+blockPosition().toShortString()+" · pack the dock to recover its battery, tools and cargo");}
        super.die(source);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        var dock=dock();if(dock==null)return InteractionResult.PASS;
        if(player instanceof ServerPlayer p)p.displayClientMessage(Component.literal(dock.mobility.status()+" · "+dock.mobility.charge()+" drive units"),true);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){super.addAdditionalSaveData(tag);tag.putLong("Dock",home.asLong());if(worker!=null)tag.putUUID("Worker",worker);if(trip!=null)tag.putUUID("Trip",trip);tag.putInt("TripTicks",tripTicks);if(builderFlying())tag.putBoolean("BuilderFlying",true);tag.putString("Role",role());tag.putInt("Paint",entityData.get(PAINT));}
    @Override public void readAdditionalSaveData(CompoundTag tag){super.readAdditionalSaveData(tag);home=BlockPos.of(tag.getLong("Dock"));worker=tag.hasUUID("Worker")?tag.getUUID("Worker"):null;trip=tag.hasUUID("Trip")?tag.getUUID("Trip"):null;if(tag.getBoolean("BuilderFlying"))flightForBuild(true);tripTicks=Math.max(0,tag.getInt("TripTicks"));entityData.set(ROLE,tag.getString("Role"));entityData.set(PAINT,tag.contains("Paint")?tag.getInt("Paint"):-1);}
}
