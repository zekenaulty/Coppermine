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
    private static final EntityDataAccessor<String> PRODUCTION_STATE =
            SynchedEntityData.defineId(CompanionGolem.class,EntityDataSerializers.STRING);
    private static final TagKey<net.minecraft.world.level.block.Block> KEY_BLOCKS =
            TagKey.create(Registries.BLOCK, Copperline.id("companion_survey"));
    static final String ASSIST_DROP = "mycraft:companion_assist";
    private static final List<BlockPos> SCAN = BlockPos.withinManhattanStream(BlockPos.ZERO, 6, 3, 6)
            .map(BlockPos::immutable).filter(pos -> pos.distSqr(BlockPos.ZERO) <= 36).toList();

    enum Mode {
        ASSIST("Assist"), DEFEND("Defend"), EXPLORE("Explore"), FOLLOW("Follow");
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
    private boolean mining;
    private BlockPos miningTarget;
    private float miningWork;
    boolean mining(){return mining;}
    void toggleMining(){mining=!mining;miningTarget=null;miningWork=0;}

    public CompanionGolem(EntityType<? extends MobileGolem> type, Level level) {
        super(type, level);
        appearance("companion", DyeColor.LIGHT_GRAY);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROTOR_STATE, (byte) 0);
        builder.define(HELD_TOOL,ItemStack.EMPTY);
        builder.define(PRODUCTION_STATE,"Choose a recipe");
    }

    CompanionWorkshop workshop(){return workshop;}
    public ItemStack renderedTool(){return entityData.get(HELD_TOOL);}
    public String productionStatus(){return entityData.get(PRODUCTION_STATE);}
    void syncTool(ItemStack stack){entityData.set(HELD_TOOL,stack.copy());}
    boolean canUseWorkshop(Player player){
        return isAlive()&&player.isAlive()&&!player.isSpectator()&&player.level()==level()
                &&player.getUUID().equals(owner)&&distanceToSqr(player)<36;
    }
    int modeIndex(){return mode.ordinal();}
    void selectMode(int index){
        mode=Mode.values()[index];
        scoutTarget=null;
        getNavigation().stop();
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
        var player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            getNavigation().stop();
            if (rotorFlying()) setDeltaMovement(Vec3.ZERO);
            return true;
        }
        if (player.level() != level) {
            if (tickCount % 20 == 0) {
                var ground = landing(player);
                var target = ground == null && rotorFitted() && ownerFlying(player) ? flightPosition(player)
                        : ground == null ? null : Vec3.atBottomCenterOf(ground);
                if (target != null) {
                    var transition = new DimensionTransition(player.serverLevel(), target,
                            Vec3.ZERO, getYRot(), 0, DimensionTransition.DO_NOTHING);
                    if (changeDimension(transition) != null) return false;
                }
            }
            getNavigation().stop();
            return true;
        }

        double separation = distanceToSqr(player);
        workshop.tick(level);
        if(tickCount%10==0)entityData.set(PRODUCTION_STATE,workshop.production.status());
        boolean defending=defend(player);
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
            if (defending)scoutTarget=null;
            else if (separation > LEASH * LEASH) navigate(player.blockPosition(), 1.25);
            else if(mining&&mine(player,level))scoutTarget=null;
            else if(workshop.gardening&&workshop.hasProfession(CompanionWorkshop.GARDENER)&&garden(player,level))scoutTarget=null;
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

    private boolean ownerFlying(ServerPlayer player) {
        return player.getAbilities().flying || player.isFallFlying()
                || player.getVehicle() instanceof ClockworkChopper && !player.getVehicle().onGround()
                || !player.onGround() && player.getY() > getY() + 3;
    }

    private void flyWith(ServerPlayer player) {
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
        if (distanceToSqr(player) > LEASH * LEASH && tickCount % 5 == 0) {
            teleportTo(target.x, target.y, target.z);
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (!free(player.serverLevel(), getBoundingBox().expandTowards(motion))) motion = Vec3.ZERO;
        if (motion.horizontalDistanceSqr() > .002) {
            float yaw = (float) Math.toDegrees(Math.atan2(-motion.x, motion.z));
            setYRot(yaw);
            setYBodyRot(yaw);
        }
        setDeltaMovement(motion);
    }

    private Vec3 flightPosition(ServerPlayer player) {
        var level = player.serverLevel();
        double yaw = Math.toRadians(player.getYRot());
        var side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        var behind = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
        var near = player.position().add(behind.scale(2.1)).add(0, .65, 0);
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

    private BlockPos landing(ServerPlayer player) {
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
        if (distanceToSqr(player) > 9) navigate(player.blockPosition(), 1.15);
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

    boolean defend(ServerPlayer player) {
        if (HubContent.isHub(player.serverLevel())) return false;
        LivingEntity enemy = player.getLastHurtByMob();
        if (!threat(player, enemy) || player.tickCount - player.getLastHurtByMobTimestamp() > 120) {
            enemy = level().getNearestEntity(level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(7),
                    mob -> threat(player, mob)),
                    net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(LEASH),
                    this, getX(), getY(), getZ());
        }
        if (enemy == null) return false;
        getLookControl().setLookAt(enemy);
        boolean ranged=enemy instanceof net.minecraft.world.entity.monster.AbstractSkeleton
                ||enemy instanceof net.minecraft.world.entity.monster.Creeper;
        if(ranged&&hasLineOfSight(enemy)&&distanceToSqr(enemy)<=144){
            if(!rotorFlying())getNavigation().stop();
            if(tickCount>=nextStrike&&workshop.spendHeat(200)){
                nextStrike=tickCount+20;
                beam(player.serverLevel(),enemy.getEyePosition());
                if(enemy.hurt(damageSources().mobAttack(this),8))workshop.skills.award(GolemSkills.Discipline.GUARDING,3);
                return true;
            }
            if(tickCount<nextStrike)return true;
        }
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
                if(armed)attack.setBaseValue(base+OmniTool.attack(tool));
                try{hit=doHurtTarget(enemy);}
                finally{if(armed)attack.setBaseValue(base);}
                if(hit){
                    workshop.skills.award(GolemSkills.Discipline.GUARDING,3);
                    if(armed)workshop.gear.setStackInSlot(CompanionWorkshop.TOOL,OmniTool.golemCombatWear(tool,player.serverLevel()));
                }
            }
        } else navigate(enemy.blockPosition(), 1.23);
        return true;
    }

    private void beam(ServerLevel level,Vec3 target){
        var from=getEyePosition();var delta=target.subtract(from);int points=Math.max(2,(int)(delta.length()*8));
        for(int i=0;i<=points;i++){
            var at=from.add(delta.scale(i/(double)points));
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,at.x,at.y,at.z,1,0,0,0,0);
        }
        level.playSound(null,blockPosition(),net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT,net.minecraft.sounds.SoundSource.NEUTRAL,.4f,1.8f);
    }

    /** A deliberate mining toggle follows the owner's sight; native break hooks and tool harvest levels still apply. */
    boolean mine(ServerPlayer player,ServerLevel level){
        if(HubContent.isHub(level)||!OmniTool.can(workshop.tool(),OmniTool.Function.MINING))return false;
        var hit=player.pick(8,1,false);
        if(!(hit instanceof net.minecraft.world.phys.BlockHitResult block)||hit.getType()!=HitResult.Type.BLOCK)return false;
        var at=block.getBlockPos();
        if(!level.hasChunkAt(at)||at.distToCenterSqr(position())>64||!IntegrationContent.mayModify(player,at,InteractionHand.MAIN_HAND))return false;
        var state=level.getBlockState(at);
        float hardness=state.getDestroySpeed(level,at);
        if(state.isAir()||hardness<0||state.hasBlockEntity()||!workshop.tool().isCorrectToolForDrops(state)
                ||!visible(level,Vec3.atCenterOf(at),at))return false;
        if(!at.equals(miningTarget)){miningTarget=at.immutable();miningWork=0;}
        miningWork+=10*workshop.tool().getDestroySpeed(state);
        if(miningWork<Math.max(1,hardness*30))return true;
        if(workshop.heat()<100)return false;
        boolean canceled=net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level,at,state,player)).isCanceled();
        if(canceled){miningWork=0;return false;}
        var drops=net.minecraft.world.level.block.Block.getDrops(state,level,at,null,this,workshop.tool());
        if(!workshop.deposit(drops,true))return false;
        if(!level.getBlockState(at).equals(state)||!level.destroyBlock(at,false,this))return false;
        workshop.deposit(drops,false);workshop.spendHeat(100);beam(level,Vec3.atCenterOf(at));
        workshop.gear.setStackInSlot(CompanionWorkshop.TOOL,OmniTool.golemUse(workshop.tool(),level,OmniTool.Function.MINING,1));
        workshop.skills.award(GolemSkills.Discipline.SALVAGE,1);miningTarget=null;miningWork=0;
        return true;
    }

    boolean garden(ServerPlayer player,ServerLevel level){
        if(HubContent.isHub(level)||tendingWorkshop||!workshop.gardening||!workshop.hasProfession(CompanionWorkshop.GARDENER))return false;
        for(var offset:SCAN){
            var at=blockPosition().offset(offset);
            if(!level.hasChunkAt(at)||at.distToCenterSqr(player.position())>=64
                    ||!IntegrationContent.mayModify(player,at,InteractionHand.MAIN_HAND))continue;
            var pot=level.getBlockEntity(at) instanceof GardenPotEntity p?p:null;
            var state=level.getBlockState(at);
            boolean ripe=state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop&&crop.isMaxAge(state);
            if(pot==null&&!ripe||pot!=null&&!pot.hasOutputs()&&!pot.ready()&&!potNeedsWork(pot))continue;
            if(at.distToCenterSqr(position())>6.25){
                // Reach the standing cell beside the pot rather than pathing into its solid block.
                if(!level.hasChunksAt(blockPosition().offset(-25,-1,-25),blockPosition().offset(25,1,25)))continue;
                for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL){
                    var stand=at.relative(side);
                    var path=getNavigation().createPath(stand,0);
                    if(path!=null&&path.canReach()){getNavigation().moveTo(path,1.1);return true;}
                }
                continue;
            }
            if(!visible(level,Vec3.atCenterOf(at),at))continue;
            if(pot!=null&&tendPot(level,pot))return true;
            if(ripe&&harvestCrop(level,at,state,(net.minecraft.world.level.block.CropBlock)state.getBlock()))return true;
        }
        return compost();
    }

    private boolean compost(){
        var stock=workshop.stock();var view=stock.view();
        if(view.countItem(Items.DIRT)>=GardenerGolemEntity.DIRT_TARGET||view.countAvailableIngredient(net.minecraft.world.item.crafting.Ingredient.of(Items.GRAVEL))<1)return false;
        var needs=new java.util.ArrayList<net.minecraft.world.item.crafting.Ingredient>();
        for(int slot=0;slot<view.drawerSlots()&&needs.size()<GardenerGolemEntity.COMPOST_PER_DIRT;slot++){
            var item=view.drawerPreview(ProjectTableEntity.GRID+slot);
            if(item.isEmpty()||net.minecraft.world.level.block.ComposterBlock.COMPOSTABLES.getFloat(item.getItem())<=0)continue;
            int spare=view.drawerCount(ProjectTableEntity.GRID+slot)-GardenerGolemEntity.RESERVE;
            for(int n=0;n<spare&&needs.size()<GardenerGolemEntity.COMPOST_PER_DIRT;n++)needs.add(net.minecraft.world.item.crafting.Ingredient.of(item.getItem()));
        }
        if(needs.size()<GardenerGolemEntity.COMPOST_PER_DIRT)return false;
        needs.add(net.minecraft.world.item.crafting.Ingredient.of(Items.GRAVEL));
        if(!stock.transform(needs,List.of(new ItemStack(Items.DIRT)),false))return false;
        workshop.skills.award(GolemSkills.Discipline.GARDENING,1);return true;
    }

    private boolean potNeedsWork(GardenPotEntity pot){
        var plant=pot.intendedPlant();
        if(plant.isEmpty())return false;
        var stock=workshop.stock().view();
        return !pot.planted()&&stock.countAvailableIngredient(net.minecraft.world.item.crafting.Ingredient.of(plant.getItem()))>0
                ||!GardenPotEntity.needs(plant).soils().contains(GardenPotEntity.soilOf(pot.soil()))&&stock.countAvailableIngredient(net.neoforged.neoforge.common.crafting.CompoundIngredient.of(
                    GardenPotEntity.needs(plant).soils().stream().map(s->net.minecraft.world.item.crafting.Ingredient.of(s.tag)).toArray(net.minecraft.world.item.crafting.Ingredient[]::new)))>0
                ||pot.canGrow()&&!pot.ready()&&stock.countAvailableIngredient(net.minecraft.world.item.crafting.Ingredient.of(Items.BONE_MEAL))>0
                ||pot.usesWater()&&pot.waterRoom()>0&&workshop.refinery()!=null&&workshop.refinery().water.getFluidAmount()>0
                ||pot.usesWater()&&pot.waterRoom()>0&&stock.countAvailableIngredient(net.minecraft.world.item.crafting.Ingredient.of(Items.WATER_BUCKET))>0;
    }

    private boolean tendPot(ServerLevel level,GardenPotEntity pot){
        if(pot.hasOutputs()){
            if(!workshop.deposit(pot.outputs(),false))return false;
            pot.takeOutputs();workshop.skills.award(GolemSkills.Discipline.GARDENING,1);return true;
        }
        if(pot.ready()&&!pot.needsReplant()){
            var drops=new java.util.ArrayList<>(pot.rollHarvest(level));
            var function=pot.tree()?OmniTool.Function.SHEARING:OmniTool.Function.TILLING;
            boolean tool=OmniTool.can(workshop.tool(),function);
            if(tool&&!pot.tree()){var main=GardenerGolemEntity.mainProduce(drops,pot.plant());if(!main.isEmpty())drops.add(main.copyWithCount(1));}
            if(tool&&pot.tree()){
                var sapling=GardenPotEntity.plantBlockOf(pot.plant());
                if(sapling!=null)drops.add(new ItemStack(GardenPotEntity.leavesFor(sapling),2));
            }
            if(!workshop.deposit(drops,false))return false;
            pot.harvested();if(tool)workshop.gear.setStackInSlot(CompanionWorkshop.TOOL,OmniTool.golemUse(workshop.tool(),level,function,1));
            workshop.skills.award(pot.tree()?GolemSkills.Discipline.WOODCUTTING:GolemSkills.Discipline.GARDENING,1);return true;
        }
        var plant=pot.intendedPlant();if(plant.isEmpty()||pot.needsReplant())return false;
        var stock=workshop.stock();
        if(!GardenPotEntity.needs(plant).soils().contains(GardenPotEntity.soilOf(pot.soil())))for(var soil:GardenPotEntity.needs(plant).soils()){
            var ingredient=net.minecraft.world.item.crafting.Ingredient.of(soil.tag);
            var sample=stock.view().tryConsumeSupplyIngredient(ingredient,1,true);
            if(sample.isEmpty()||!stock.transform(List.of(ingredient),pot.soil().isEmpty()?List.of():List.of(pot.soil()),false))continue;
            pot.takeSoil();pot.setSoil(sample);return true;
        }
        if(!pot.planted()&&stock.transform(List.of(net.minecraft.world.item.crafting.Ingredient.of(plant.getItem())),List.of(),false))return pot.plant(plant);
        if(pot.usesWater()&&pot.waterRoom()>0){
            if(workshop.refinery()!=null&&workshop.refinery().water.getFluidAmount()>0){
                int n=pot.pour(workshop.refinery().water.getFluidAmount());workshop.refinery().water.drain(n,net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);return n>0;
            }
            if(stock.transform(List.of(net.minecraft.world.item.crafting.Ingredient.of(Items.WATER_BUCKET)),List.of(),false)){pot.pour(1000);return true;}
        }
        if(pot.planted()&&pot.canGrow()&&!pot.ready()&&stock.transform(List.of(net.minecraft.world.item.crafting.Ingredient.of(Items.BONE_MEAL)),List.of(),false)){pot.boneMeal();workshop.skills.award(GolemSkills.Discipline.GARDENING,1);return true;}
        return false;
    }

    private boolean harvestCrop(ServerLevel level,BlockPos at,net.minecraft.world.level.block.state.BlockState state,net.minecraft.world.level.block.CropBlock crop){
        var seed=crop.getCloneItemStack(level,at,state);
        var drops=new java.util.ArrayList<>(net.minecraft.world.level.block.Block.getDrops(state,level,at,null,this,workshop.tool()));
        boolean reserved=false;
        for(var item:drops)if(item.is(seed.getItem())&&!item.isEmpty()){item.shrink(1);reserved=true;break;}
        if(!reserved)return false;
        if(!workshop.deposit(drops,false))return false;
        level.setBlockAndUpdate(at,crop.getStateForAge(0));workshop.skills.award(GolemSkills.Discipline.GARDENING,1);
        return true;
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
            if(!workshop.transferFluid(user,hand))Copperline.say(user,"Make room in the onboard basin or refinery reservoirs.");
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
        tag.putBoolean("Mining",mining);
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
        mining=tag.getBoolean("Mining");miningTarget=null;miningWork=0;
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
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var data = tag.getCompound("Companion");
        owner = data.hasUUID("Operator") ? data.getUUID("Operator") : null;
        readBond(data);
        readWorkshopData(data);
        flight(data.getBoolean("Flying"));
    }
}
