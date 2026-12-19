package dev.mycraft.copperline;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class CompanionGolem extends MobileGolem {
    private static final int LEASH = 10;
    private static final int RECALL_DISTANCE = 14;
    private static final EntityDataAccessor<Byte> ROTOR_STATE =
            SynchedEntityData.defineId(CompanionGolem.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<ItemStack> HELD_TOOL =
            SynchedEntityData.defineId(CompanionGolem.class,EntityDataSerializers.ITEM_STACK);
    private static final TagKey<net.minecraft.world.level.block.Block> KEY_BLOCKS =
            TagKey.create(Registries.BLOCK, Copperline.id("companion_survey"));
    static final String ASSIST_DROP = "mycraft:companion_assist";
    private static final List<BlockPos> SCAN = BlockPos.withinManhattanStream(BlockPos.ZERO, 6, 3, 6)
            .map(BlockPos::immutable).filter(pos -> pos.distSqr(BlockPos.ZERO) <= 36).toList();

    enum Mode {
        ASSIST("Assist"), DEFEND("Defend"), EXPLORE("Explore");
        final String label;
        Mode(String label) { this.label = label; }
    }

    private UUID owner;
    private UUID bond, ticket;
    private Mode mode = Mode.ASSIST;
    private ItemStack radio = ItemStack.EMPTY;
    private final WorkshopSurvey pending = new WorkshopSurvey();
    private final CompanionWorkshop workshop=new CompanionWorkshop(this);
    private final java.util.LinkedHashSet<WorkshopSurvey.Address> practiced=new java.util.LinkedHashSet<>();
    private BlockPos lastTrail;
    private BlockPos scoutTarget;
    private int sampleCursor;
    private int nextStrike;
    private long nextReport;
    private boolean tendingWorkshop;
    private CompanionWork work;

    public CompanionGolem(EntityType<? extends MobileGolem> type, Level level) {
        super(type, level);
        appearance("companion", DyeColor.LIGHT_GRAY);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROTOR_STATE, (byte) 0);
        builder.define(HELD_TOOL,ItemStack.EMPTY);
    }

    CompanionWorkshop workshop(){return workshop;}
    public ItemStack renderedTool(){return entityData.get(HELD_TOOL);}
    /** A full hammer blow (#288): raised, struck at {@link #IMPACT_TICKS}, and recovered. Combat strikes use it too. */
    public static final int SWING_TICKS = 10, IMPACT_TICKS = 6;
    @Override public int getCurrentSwingDuration(){return SWING_TICKS;}
    void syncTool(ItemStack stack){entityData.set(HELD_TOOL,stack.copy());}
    boolean canUseWorkshop(Player player){
        return isAlive()&&player.isAlive()&&!player.isSpectator()&&player.level()==level()
                &&player.getUUID().equals(owner)&&distanceToSqr(player)<36;
    }
    int modeIndex(){return mode.ordinal();}
    void selectMode(int index){
        mode=Mode.values()[index];
        scoutTarget=null;
        // Picking a mode is an explicit call back from assigned work.
        if(work!=null&&level() instanceof ServerLevel server){
            var user=owner==null?null:server.getServer().getPlayerList().getPlayer(owner);
            if(user!=null)Copperline.say(user,getDisplayName().getString()+" left the "+work.where()+" and is following you again.");
            release(server);
        }
        getNavigation().stop();
    }
    CompanionWork work(){return work;}
    int workState(){return work==null?0:work.status.ordinal()+1;}
    void assign(CompanionWork job){
        if(work!=null&&level() instanceof ServerLevel server)work.idle(server,this);
        work=job;
        scoutTarget=null;
        getNavigation().stop();
    }
    void release(ServerLevel level){
        if(work==null)return;
        work.idle(level,this);
        work=null;
        getNavigation().stop();
    }
    /** One tick of assigned work; ends the job with a message to the owner when it cannot continue. */
    void workStep(ServerLevel level,ServerPlayer player){
        var job=work;
        var status=job.step(this,level,player);
        if(!status.ends())return;
        if(player!=null)Copperline.say(player,CompanionWork.ending(status,this,job));
        release(level);
    }
    void openControls(ServerPlayer player){
        if(!canUseWorkshop(player))return;
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (id,inv,p)->new CompanionMenu(id,inv,this),getDisplayName()),buf->{});
        tendingWorkshop=true;
    }
    void openWorkbench(ServerPlayer player){
        if(workshop.table()!=null&&canUseWorkshop(player)){
            player.openMenu(workshop.table(),BlockPos.ZERO);
            tendingWorkshop=true;
        }
    }

    public boolean rotorFitted() { return entityData.get(ROTOR_STATE) != 0; }
    public boolean rotorFlying() { return entityData.get(ROTOR_STATE) == 2; }

    private void flight(boolean active) {
        if (!rotorFitted()) return;
        entityData.set(ROTOR_STATE, active ? (byte) 2 : (byte) 1);
        setNoGravity(active);
        if (active) resetFallDistance();
    }

    boolean assists(ServerPlayer player) {
        return player.getUUID().equals(owner) && mode == Mode.ASSIST && isAlive();
    }

    UUID operator() { return owner; }
    UUID bond() { return bond; }
    UUID ticket() { return ticket; }
    void ensureBond() {
        if (bond == null) bond = getUUID();
        if (ticket == null) renewTicket();
    }
    void renewTicket() { ticket = UUID.randomUUID(); }

    private void readBond(CompoundTag tag) {
        bond = tag.hasUUID(CompanionRecovery.BOND) ? tag.getUUID(CompanionRecovery.BOND) : null;
        ticket = tag.hasUUID(CompanionRecovery.TICKET) ? tag.getUUID(CompanionRecovery.TICKET) : null;
    }

    void deploy(ServerPlayer player, ItemStack item) {
        owner = player.getUUID();
        var packed = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        readBond(packed);
        readWorkshopData(packed);
        if (packed.hasUUID("Operator") && !owner.equals(packed.getUUID("Operator"))) pending.clear();
        if (item.has(DataComponents.CUSTOM_NAME)) setCustomName(item.get(DataComponents.CUSTOM_NAME));
    }

    @Override protected boolean serverStep(ServerLevel level) {
        if (isDeadOrDying()) { flight(false); getNavigation().stop(); return true; }
        if (!CompanionRecovery.active(level, this)) { discard(); return false; }
        catchFall(level);
        if (tickCount % 20 == 0) stride();
        var player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            if (work != null) work.idle(level, this);
            getNavigation().stop();
            if (rotorFlying()) setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (work != null && !rotorFlying()) {
            // An assigned companion stays at its work while its owner is online, wherever the owner goes.
            workshop.tick(level);
            boolean near = player.level() == level;
            if (!near || player.containerMenu == player.inventoryMenu || distanceToSqr(player) >= 36) tendingWorkshop = false;
            if (tendingWorkshop) { work.idle(level, this); getNavigation().stop(); }
            else workStep(level, player);
            if (near) report(level, player, distanceToSqr(player));
            return true;
        }
        if (player.level() != level) {
            if (work == null && tickCount % 20 == 0 && joinOwner(player) != null) return false;
            if (rotorFlying()) setDeltaMovement(Vec3.ZERO);
            getNavigation().stop();
            return true;
        }

        double separation = distanceToSqr(player);
        workshop.tick(level);
        if(player.containerMenu==player.inventoryMenu||separation>=36)tendingWorkshop=false;
        if (rotorFitted() && (ownerFlying(player) || rotorFlying())) {
            flyWith(player);
            report(level, player, distanceToSqr(player));
            return true;
        }
        if (separation > LEASH * LEASH && scoutTarget != null) {
            scoutTarget = null;
            getNavigation().stop();
        }
        if (tickCount % 10 == 0) {
            if (separation > RECALL_DISTANCE * RECALL_DISTANCE) {
                var target = landing(player);
                if (target != null) {
                    teleportTo(target.getX() + .5, target.getY(), target.getZ() + .5);
                    scoutTarget = null;
                    setDeltaMovement(Vec3.ZERO);
                    return true;
                }
            }
            if (separation > LEASH * LEASH) navigate(player.blockPosition(), 1.25);
            else if (mode == Mode.DEFEND && defend(player)) scoutTarget = null;
            else if (mode == Mode.ASSIST && assist(player, level)) scoutTarget = null;
            else if(tendingWorkshop)getNavigation().stop();
            else if (mode == Mode.EXPLORE) explore(player);
            else follow(player);
        }
        report(level, player, separation);
        return true;
    }

    void catchFall(ServerLevel level) {
        if (rotorFitted() && !rotorFlying() && !onGround() && getDeltaMovement().y < -.08
                && (fallDistance >= 2 || getY() < level.getMinBuildHeight() + 8)) {
            flight(true);
            setDeltaMovement(Vec3.ZERO);
        }
    }

    private void report(ServerLevel level, ServerPlayer player, double separation) {
        if ((!radio.isEmpty()||workshop.table()!=null) && separation <= LEASH * LEASH) {
            if (tickCount % 10 == 0) survey(level, player);
            if (!radio.isEmpty()&&level.getGameTime() >= nextReport) {
                nextReport = level.getGameTime() + 40;
                GolemRadio.transmit(player, radio, pending);
            }
        }
    }

    CompanionGolem joinOwner(ServerPlayer player) {
        if (!player.getUUID().equals(owner) || player.level()==level() || isRemoved()) return null;
        var ground = landing(player);
        var target = ground == null && rotorFitted() && ownerFlying(player) ? flightPosition(player)
                : ground == null ? null : Vec3.atBottomCenterOf(ground);
        if (target == null) return null;
        var moved = (CompanionGolem) changeDimension(new DimensionTransition(player.serverLevel(), target,
                Vec3.ZERO, getYRot(), 0, DimensionTransition.DO_NOTHING));
        if (moved != null) moved.flight(ground == null);
        return moved;
    }

    private static boolean water(ServerPlayer player) {
        return player.isInWater() || player.serverLevel().getFluidState(player.blockPosition()).is(net.minecraft.tags.FluidTags.WATER);
    }

    private boolean ownerFlying(ServerPlayer player) {
        return water(player) || player.getAbilities().flying || player.isFallFlying()
                || player.getVehicle() instanceof ClockworkChopper && !player.getVehicle().onGround()
                || !player.onGround() && player.getY() > getY() + 3;
    }

    void flyWith(ServerPlayer player) {
        getNavigation().stop();
        scoutTarget = null;
        boolean airborne = ownerFlying(player);
        Vec3 target;
        if (airborne) {
            target = flightPosition(player);
        } else {
            var ground = landing(player);
            target = ground == null ? flightPosition(player) : Vec3.atBottomCenterOf(ground);
            if (ground != null && distanceToSqr(target) < .16) {
                flight(false);
                setDeltaMovement(Vec3.ZERO);
                return;
            }
        }
        flight(true);
        if (target == null) { setDeltaMovement(Vec3.ZERO); return; }
        var delta = target.subtract(position());
        // A chopper at full throttle travels .73 blocks per tick. Leave room to gain on it.
        double speed = Math.min(1.05, delta.length() * .34);
        var motion = delta.normalize().scale(speed);
        motion = new Vec3(motion.x, Math.clamp(motion.y, -.46, .58), motion.z);
        // Keep clearance over the final water block until directly over the dry landing.
        if (!airborne && motion.y<0 && delta.horizontalDistanceSqr()>.09) motion = new Vec3(motion.x,0,motion.z);
        if (distanceToSqr(player) > LEASH * LEASH && tickCount % 5 == 0) {
            teleportTo(target.x, target.y, target.z);
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (!free(player.serverLevel(), getBoundingBox().expandTowards(motion))) {
            // Rise before crossing a bank, or clear its lip horizontally before descending.
            var slide = motion.y>0 ? new Vec3(0,motion.y,0) : new Vec3(motion.x,0,motion.z);
            motion = free(player.serverLevel(),getBoundingBox().expandTowards(slide)) ? slide : Vec3.ZERO;
        }
        if (motion.horizontalDistanceSqr() > .002) {
            float yaw = (float) Math.toDegrees(Math.atan2(-motion.x, motion.z));
            setYRot(yaw);
            setYBodyRot(yaw);
        }
        setDeltaMovement(motion);
    }

    private Vec3 flightPosition(ServerPlayer player) {
        var level = player.serverLevel();
        boolean swimming = water(player);
        if (swimming) {
            var above=player.blockPosition().above();
            // Never follow a dive or route around a solid roof into a submerged pocket.
            if (!level.hasChunkAt(above) || !level.getFluidState(above).isEmpty()
                    || !level.getBlockState(above).getCollisionShape(level,above).isEmpty()) return null;
        }
        double yaw = Math.toRadians(player.getYRot());
        var side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        var behind = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
        var near = player.position().add(behind.scale(2.1)).add(0, swimming ? 1.6 : .65, 0);
        for (var target : List.of(near.add(side.scale(2)), near.subtract(side.scale(2)), near.add(0, 1, 0))) {
            var box = getBoundingBox().move(target.subtract(position()));
            if (free(level, box)
                    && level.clip(new ClipContext(player.getEyePosition(), target.add(0, .4, 0),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return target;
        }
        return null;
    }

    private boolean free(ServerLevel level, AABB box) {
        var min = BlockPos.containing(box.minX, box.minY, box.minZ);
        var max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
        return !level.isOutsideBuildHeight(min) && !level.isOutsideBuildHeight(max) && level.getWorldBorder().isWithinBounds(box)
                && level.hasChunksAt(min, max) && level.noCollision(this, box) && !level.containsAnyLiquid(box);
    }

    @Override public void travel(Vec3 input) {
        if (level() instanceof ServerLevel && rotorFlying()) {
            move(MoverType.SELF, getDeltaMovement());
            resetFallDistance();
        } else super.travel(input);
    }

    BlockPos landing(ServerPlayer player) {
        var level = player.serverLevel();
        var origin = HubContent.arrivalAt(player.position());
        for (var pos : BlockPos.withinManhattan(origin, 2, 1, 2)) {
            if (!pos.equals(origin) && walkable(level, pos) && level.getEntities(this,
                    new AABB(pos).deflate(.2, 0, .2), entity -> entity != player
                            && entity.isAlive() && !(entity instanceof ItemEntity)).isEmpty()) return pos.immutable();
        }
        return null;
    }

    private static boolean walkable(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos.above()) && !level.isOutsideBuildHeight(pos.below())
                && level.getWorldBorder().isWithinBounds(pos) && HubContent.safeHome(level, pos)
                && !level.getBlockState(pos).is(net.minecraft.tags.BlockTags.FIRE)
                && !level.getBlockState(pos.above()).is(net.minecraft.tags.BlockTags.FIRE);
    }

    private void follow(ServerPlayer player) {
        if (water(player) || player.isInLava()) getNavigation().stop();
        else if (distanceToSqr(player) > 9) navigate(player.blockPosition(), 1.15);
        else getNavigation().stop();
    }

    private void navigate(BlockPos to, double speed) {
        var here = blockPosition();
        if (!level().isLoaded(to) || !to.closerThan(here, 25)
                || !level().hasChunksAt(here.offset(-25, -1, -25), here.offset(25, 1, 25))) {
            getNavigation().stop();
            return;
        }
        getNavigation().moveTo(to.getX() + .5, to.getY(), to.getZ() + .5, speed);
    }

    private boolean defend(ServerPlayer player) {
        if (HubContent.isHub(player.serverLevel())) return false;
        LivingEntity enemy = player.getLastHurtByMob();
        if (!threat(player, enemy) || player.tickCount - player.getLastHurtByMobTimestamp() > 120) {
            enemy = level().getNearestEntity(level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(7),
                    mob -> mob.getTarget() == player && threat(player, mob)),
                    net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(LEASH),
                    this, getX(), getY(), getZ());
        }
        if (enemy == null) return false;
        if (distanceToSqr(enemy) < 3.25 && hasLineOfSight(enemy)) {
            getNavigation().stop();
            getLookControl().setLookAt(enemy);
            if (tickCount >= nextStrike) {
                nextStrike = tickCount + Math.max(10,Math.round(20/(1+workshop.skills.speedBonus(GolemSkills.Discipline.GUARDING))));
                swing(InteractionHand.MAIN_HAND);
                var tool=workshop.tool();
                var attack=getAttribute(Attributes.ATTACK_DAMAGE);
                boolean armed=OmniTool.is(tool)&&!OmniTool.broken(tool)&&attack!=null;
                double base=attack==null?0:attack.getBaseValue();
                boolean hit;
                if(attack!=null)attack.setBaseValue((base+(armed?OmniTool.attack(tool):0))*strike(enemy));
                try{hit=doHurtTarget(enemy);}
                finally{if(attack!=null)attack.setBaseValue(base);}
                if(hit){
                    workshop.skills.award(GolemSkills.Discipline.GUARDING,3);
                    if(armed)workshop.gear.setStackInSlot(CompanionWorkshop.TOOL,OmniTool.golemCombatWear(tool,player.serverLevel()));
                }
            }
        } else navigate(enemy.blockPosition(), 1.23);
        return true;
    }

    /** Monster Slayer, and Finishing Blow against a monster at or below 35% health, as bought from Guarding practice. */
    double strike(LivingEntity enemy) {
        var skills = workshop.skills;
        boolean finishing = enemy.getHealth() <= enemy.getMaxHealth() * .35f;
        return 1 + skills.talent("combat_slayer") + (finishing ? skills.talent("combat_execution") : 0);
    }

    /** Battle Guard: less damage from hostile monsters, within the player's shared 50% limit. */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Enemy) amount *= (float) (1 - Math.min(.5, workshop.skills.talent("combat_guard")));
        return super.hurt(source, amount);
    }

    private static final net.minecraft.resources.ResourceLocation STRIDE = Copperline.id("golem_trail_stride");
    /** Trail Stride: extra walking speed, bought from Scouting practice. */
    void stride() {
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        double value = workshop.skills.talent("exploration_stride");
        var current = speed.getModifier(STRIDE);
        if (value <= 0) { if (current != null) speed.removeModifier(STRIDE); return; }
        if (current == null || current.amount() != value)
            speed.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(STRIDE, value,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    private static boolean threat(ServerPlayer player, LivingEntity entity) {
        return entity instanceof Enemy && entity.isAlive() && entity.level() == player.level()
                && entity.distanceToSqr(player) < 64 && !player.isAlliedTo(entity);
    }

    private boolean assist(ServerPlayer player, ServerLevel level) {
        ItemEntity closest = null;
        double best = 64;
        for (var drop : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(7))) {
            var marks = drop.getPersistentData();
            if (drop.hasPickUpDelay() || !marks.hasUUID(ASSIST_DROP) || !marks.getUUID(ASSIST_DROP).equals(owner)
                    || drop.distanceToSqr(player) >= 64) continue;
            var item=drop.getItem();
            if(player.getInventory().getSlotWithRemainingSpace(item)<0&&player.getInventory().getFreeSlot()<0
                    &&workshop.stow(item.copy(),true).getCount()==item.getCount())continue;
            double distance = distanceToSqr(drop);
            if (distance < best) { best = distance; closest = drop; }
        }
        if (closest == null) return false;
        // Navigation accepts a point near the target block center. A scattered drop can rest near its far edge.
        if (best <= 4 && visible(level, closest.getBoundingBox().getCenter(), null)) {
            int original=closest.getItem().getCount();
            closest.playerTouch(player);
            int rest=closest.isAlive()?closest.getItem().getCount():0;
            if(rest>0&&closest.getOwner()==null){
                var uncollected=workshop.stow(closest.getItem().copy(),false);
                rest=uncollected.getCount();
                if(rest==0)closest.discard();else closest.setItem(uncollected);
            }
            if(rest<original)workshop.skills.award(GolemSkills.Discipline.SALVAGE,1);
            follow(player);
        } else navigate(closest.blockPosition(), 1.14+workshop.skills.speedBonus(GolemSkills.Discipline.SALVAGE)*.4);
        return true;
    }

    private void explore(ServerPlayer player) {
        var level = player.serverLevel();
        if (scoutTarget == null || !scoutTarget.closerThan(player.blockPosition(), LEASH - 1)
                || getNavigation().isDone() || distanceToSqr(Vec3.atBottomCenterOf(scoutTarget)) < 2) {
            scoutTarget = null;
            for (int i = 0; i < 6; i++) {
                var next = player.blockPosition().offset(random.nextInt(13) - 6, random.nextInt(3) - 1, random.nextInt(13) - 6);
                if (!walkable(level, next) || !next.closerThan(player.blockPosition(), 8)
                        || next.closerThan(player.blockPosition(), 3)) continue;
                scoutTarget = next;
                break;
            }
        }
        if (scoutTarget == null) follow(player);
        else navigate(scoutTarget, .9);
    }

    boolean sees(ServerLevel level, Vec3 target, BlockPos expected) { return visible(level, target, expected); }
    private boolean visible(ServerLevel level, Vec3 target, BlockPos expected) {
        var hit = level.clip(new ClipContext(getEyePosition(), target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(expected);
    }

    private void survey(ServerLevel level, ServerPlayer player) {
        if (HubContent.isHub(level)||workshop.table()==null&&!GolemRadio.paired(radio,player))return;
        long now = WorkshopSurvey.now(level);
        var here = blockPosition();
        if (mode == Mode.EXPLORE && onGround() && (lastTrail == null || !lastTrail.closerThan(here, 16))) {
            lastTrail = here.immutable();
            record(WorkshopSurvey.landmark(level,here,WorkshopSurvey.Kind.TRAIL,"Trail point"),now);
        }
        int budget = mode == Mode.EXPLORE ? 80+4*workshop.skills.level(GolemSkills.Discipline.SCOUTING) : 32;
        int rays = 0;
        for (int i = 0; i < budget && rays < 8; i++) {
            var pos = here.offset(SCAN.get(sampleCursor));
            sampleCursor = (sampleCursor + 1) % SCAN.size();
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(KEY_BLOCKS) || !Copperline.canUse(player, pos, InteractionHand.MAIN_HAND)) continue;
            rays++;
            if (visible(level, Vec3.atCenterOf(pos), pos)){
                var observation=WorkshopSurvey.glimpse(level,pos,state);
                record(observation,now);
                if(practiced.add(observation.address())){
                    if(practiced.size()>256)practiced.removeFirst();
                    workshop.skills.award(GolemSkills.Discipline.SCOUTING,1);
                }
            }
        }
    }
    private void record(WorkshopSurvey.Observation observation,long now){
        if(!radio.isEmpty())pending.put(observation,WorkshopSurvey.GOLEM_LIMIT,now);
        var table=workshop.table();
        if(table!=null&&table.survey.put(observation,WorkshopSurvey.STATION_LIMIT,now))table.setChanged();
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        boolean control = stack.isEmpty() || stack.is(CompanionContent.RADIO.get()) || stack.is(Items.COMPASS)
                || stack.is(CompanionContent.ROTOR.get()) || stack.getItem() instanceof DyeItem
                || CompanionWorkshop.fitting(stack)||OmniTool.repairValue(workshop.tool(),stack)>0
                ||stack.getItem() instanceof net.minecraft.world.item.BucketItem||stack.is(Items.BOOK);
        if (!control || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer user)) return InteractionResult.SUCCESS;
        if (!user.getUUID().equals(owner)) {
            Copperline.say(user, "This companion follows another surveyor.");
            return InteractionResult.CONSUME;
        }
        if(!canUseWorkshop(user))return InteractionResult.CONSUME;
        if (OmniTool.is(stack) && user.isShiftKeyDown()) {
            // Shift selects the companion for work; without Shift an Omni-Tool still fits an empty tool slot.
            CompanionWork.select(user, this);
            return InteractionResult.CONSUME;
        }
        if (stack.is(CompanionContent.ROTOR.get())) {
            if (rotorFitted()) Copperline.say(user, "A rotor is already fitted.");
            else {
                entityData.set(ROTOR_STATE, (byte) 1);
                if (!user.getAbilities().instabuild) stack.shrink(1);
                Copperline.say(user, "Rotor fitted. Your companion can now follow your flight.");
            }
        } else if (stack.is(CompanionContent.RADIO.get())) {
            if (!GolemRadio.paired(stack, user)) Copperline.say(user, "Pair the radio at your workshop receiver first.");
            else {
                var old = radio;
                radio = stack.copyWithCount(1);
                lastTrail = null;
                if (!user.getAbilities().instabuild) stack.shrink(1);
                if (!old.isEmpty()) user.getInventory().placeItemBackInInventory(old);
                Copperline.say(user, "Radio fitted. The companion will report sightings to the paired workshop.");
            }
        } else if (stack.is(Items.COMPASS)) {
            if (HubContent.isHub(user.serverLevel())) Copperline.say(user, "Mark survey waypoints outside the public Exchange.");
            else if (workshop.table()==null&&!GolemRadio.paired(radio,user))Copperline.say(user,"Fit a Project Table or pair a radio before recording waypoints.");
            else {
                var level = user.serverLevel();
                var name = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "Waypoint";
                record(WorkshopSurvey.landmark(level,user.blockPosition(),WorkshopSurvey.Kind.WAYPOINT,name),WorkshopSurvey.now(level));
                Copperline.say(user, "Waypoint marked at " + user.blockPosition().toShortString() + ".");
            }
        } else if (stack.getItem() instanceof DyeItem dye) {
            if (paint() != dye.getDyeColor()) {
                appearance("companion", dye.getDyeColor());
                if (!user.getAbilities().instabuild) stack.shrink(1);
            }
        } else if(CompanionWorkshop.fitting(stack)){
            int count=workshop.fit(stack,user.isShiftKeyDown());
            if(count>0){
                Copperline.say(user,"Fitted "+stack.getHoverName().getString()+".");
                stack.consume(count,user);
            }else Copperline.say(user,"Cannot fit this part. Check the companion's sockets, upgrades, or existing workshop.");
        } else if(OmniTool.repairValue(workshop.tool(),stack)>0){
            if(workshop.mend(stack))stack.consume(1,user);
            else Copperline.say(user,"The fitted Omni-Tool is fully repaired.");
        } else if(stack.is(Items.BOOK)){
            if(workshop.table()==null)Copperline.say(user,"Fit a Project Table to collect your companion's local survey.");
            else GolemRadio.collect(user,workshop.table().survey,stack);
        } else if(!stack.isEmpty()){
            if(!workshop.transferFluid(user,hand))Copperline.say(user,"Fit a refinery with room in its reservoirs.");
        } else if (user.isShiftKeyDown()) {
            var level = user.serverLevel();
            var item = CompanionRecovery.pack(level, this);
            if (!item.isEmpty() && !user.getInventory().add(item) && user.drop(item, false) == null)
                CompanionRecovery.failedDrop(level, this, item);
            discard();
        } else {
            openControls(user);
        }
        return InteractionResult.CONSUME;
    }

    ItemStack packedSnapshot() {
        var item = new ItemStack(CompanionContent.COMPANION.get());
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(workshopData()));
        if (getCustomName() != null) item.set(DataComponents.CUSTOM_NAME, getCustomName());
        return item;
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource damage, boolean recentHit) {
        var item = CompanionRecovery.pack(level, this);
        if (!item.isEmpty() && spawnAtLocation(item) == null) CompanionRecovery.failedDrop(level, this, item);
    }

    private CompoundTag workshopData() {
        var tag = new CompoundTag();
        if (owner != null) tag.putUUID("Operator", owner);
        if (bond != null && ticket != null) {
            tag.putUUID(CompanionRecovery.BOND, bond);
            tag.putUUID(CompanionRecovery.TICKET, ticket);
        }
        tag.putString("Mode", mode.name());
        if (paint() != null) tag.putInt("Paint", paint().getId());
        if (!radio.isEmpty()) tag.put("Radio", radio.save(registryAccess()));
        if (rotorFitted()) tag.putBoolean("Rotor", true);
        if (rotorFlying()) tag.putBoolean("Flying", true);
        tag.put("Pending", pending.save());
        var learned=new net.minecraft.nbt.ListTag();
        for(var address:practiced){
            var key=new CompoundTag();
            key.putString("Dimension",address.dimension().toString());
            key.putLong("Pos",address.position().asLong());
            learned.add(key);
        }
        if(!learned.isEmpty())tag.put("Scouted",learned);
        tag.put("Workshop",workshop.save());
        return tag;
    }

    private void readWorkshopData(CompoundTag tag) {
        mode = Mode.ASSIST;
        try { mode = Mode.valueOf(tag.getString("Mode")); }
        catch (IllegalArgumentException ignored) {}
        appearance("companion", tag.contains("Paint", Tag.TAG_INT) ? DyeColor.byId(tag.getInt("Paint")) : DyeColor.LIGHT_GRAY);
        radio = ItemStack.parseOptional(registryAccess(), tag.getCompound("Radio"));
        entityData.set(ROTOR_STATE, tag.getBoolean("Rotor") ? (byte) 1 : (byte) 0);
        pending.load(tag.getCompound("Pending"), WorkshopSurvey.GOLEM_LIMIT);
        practiced.clear();
        var learned=tag.getList("Scouted",Tag.TAG_COMPOUND);
        for(int i=0;i<Math.min(learned.size(),256);i++){
            var key=learned.getCompound(i);
            var dimension=net.minecraft.resources.ResourceLocation.tryParse(key.getString("Dimension"));
            if(dimension!=null)practiced.add(new WorkshopSurvey.Address(dimension,BlockPos.of(key.getLong("Pos")),WorkshopSurvey.Kind.BLOCK));
        }
        workshop.load(tag.getCompound("Workshop"));
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Companion", workshopData());
        // Kept beside the packed workshop data: packing or recovering a companion ends its job.
        if (work != null) tag.put("CompanionWork", work.save());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var data = tag.getCompound("Companion");
        owner = data.hasUUID("Operator") ? data.getUUID("Operator") : null;
        readBond(data);
        readWorkshopData(data);
        flight(data.getBoolean("Flying"));
        work = CompanionWork.load(tag.getCompound("CompanionWork"));
    }
}
