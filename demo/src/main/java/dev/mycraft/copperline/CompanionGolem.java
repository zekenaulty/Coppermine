package dev.mycraft.copperline;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class CompanionGolem extends MobileGolem {
    private static final int LEASH = 10;
    private static final int RECALL_DISTANCE = 14;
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
    private Mode mode = Mode.ASSIST;
    private ItemStack radio = ItemStack.EMPTY;
    private final WorkshopSurvey pending = new WorkshopSurvey();
    private BlockPos lastTrail;
    private BlockPos scoutTarget;
    private int sampleCursor;
    private int nextStrike;
    private long nextReport;

    public CompanionGolem(EntityType<? extends MobileGolem> type, Level level) {
        super(type, level);
        appearance("companion", DyeColor.LIGHT_GRAY);
    }

    boolean assists(ServerPlayer player) {
        return player.getUUID().equals(owner) && mode == Mode.ASSIST && isAlive();
    }

    void deploy(ServerPlayer player, ItemStack item) {
        owner = player.getUUID();
        var packed = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        readWorkshopData(packed);
        if (packed.hasUUID("Operator") && !owner.equals(packed.getUUID("Operator"))) pending.clear();
        if (item.has(DataComponents.CUSTOM_NAME)) setCustomName(item.get(DataComponents.CUSTOM_NAME));
    }

    @Override protected boolean serverStep(ServerLevel level) {
        if (isDeadOrDying()) { getNavigation().stop(); return true; }
        var player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || !player.isAlive() || player.isSpectator()) {
            getNavigation().stop();
            return true;
        }
        if (player.level() != level) {
            if (tickCount % 20 == 0) {
                var target = landing(player);
                if (target != null) {
                    var transition = new DimensionTransition(player.serverLevel(), Vec3.atBottomCenterOf(target),
                            Vec3.ZERO, getYRot(), 0, DimensionTransition.DO_NOTHING);
                    if (changeDimension(transition) != null) return false;
                }
            }
            getNavigation().stop();
            return true;
        }

        double separation = distanceToSqr(player);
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
            else if (mode == Mode.EXPLORE) explore(player);
            else follow(player);
        }
        if (!radio.isEmpty() && separation <= LEASH * LEASH) {
            if (tickCount % 10 == 0) survey(level, player);
            if (level.getGameTime() >= nextReport) {
                nextReport = level.getGameTime() + 40;
                GolemRadio.transmit(player, radio, pending);
            }
        }
        return true;
    }

    static BlockPos landing(ServerPlayer player) {
        var level = player.serverLevel();
        var origin = HubContent.arrivalAt(player.position());
        for (var pos : BlockPos.withinManhattan(origin, 2, 1, 2)) {
            if (!pos.equals(origin) && walkable(level, pos) && level.getEntities(player,
                    new net.minecraft.world.phys.AABB(pos).contract(.2, 0, .2)).isEmpty()) return pos.immutable();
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
                nextStrike = tickCount + 20;
                swing(InteractionHand.MAIN_HAND);
                doHurtTarget(enemy);
            }
        } else navigate(enemy.blockPosition(), 1.23);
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
                    || drop.distanceToSqr(player) >= 64 || player.getInventory().getSlotWithRemainingSpace(drop.getItem()) < 0
                        && player.getInventory().getFreeSlot() < 0) continue;
            double distance = distanceToSqr(drop);
            if (distance < best) { best = distance; closest = drop; }
        }
        if (closest == null) return false;
        if (best < 2.25 && visible(level, closest.position(), null)) {
            closest.playerTouch(player);
            follow(player);
        } else navigate(closest.blockPosition(), 1.14);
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
        if (!GolemRadio.paired(radio, player) || HubContent.isHub(level)) return;
        long now = WorkshopSurvey.now(level);
        var here = blockPosition();
        if (mode == Mode.EXPLORE && onGround() && (lastTrail == null || !lastTrail.closerThan(here, 16))) {
            lastTrail = here.immutable();
            pending.put(WorkshopSurvey.landmark(level, here, WorkshopSurvey.Kind.TRAIL, "Trail point"), WorkshopSurvey.GOLEM_LIMIT, now);
        }
        int budget = mode == Mode.EXPLORE ? 80 : 32;
        int rays = 0;
        for (int i = 0; i < budget && rays < 8; i++) {
            var pos = here.offset(SCAN.get(sampleCursor));
            sampleCursor = (sampleCursor + 1) % SCAN.size();
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(KEY_BLOCKS) || !Copperline.canUse(player, pos, InteractionHand.MAIN_HAND)) continue;
            rays++;
            if (visible(level, Vec3.atCenterOf(pos), pos))
                pending.put(WorkshopSurvey.glimpse(level, pos, state), WorkshopSurvey.GOLEM_LIMIT, now);
        }
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        boolean control = stack.isEmpty() || stack.is(CompanionContent.RADIO.get()) || stack.is(Items.COMPASS)
                || stack.getItem() instanceof DyeItem;
        if (!control || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer user)) return InteractionResult.SUCCESS;
        if (!user.getUUID().equals(owner)) {
            Copperline.say(user, "This companion follows another surveyor.");
            return InteractionResult.CONSUME;
        }
        if (stack.is(CompanionContent.RADIO.get())) {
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
            else if (!GolemRadio.paired(radio, user)) Copperline.say(user, "Fit a paired radio before recording waypoints.");
            else {
                var level = user.serverLevel();
                var name = stack.has(DataComponents.CUSTOM_NAME) ? stack.getHoverName().getString() : "Waypoint";
                pending.put(WorkshopSurvey.landmark(level, user.blockPosition(), WorkshopSurvey.Kind.WAYPOINT, name),
                        WorkshopSurvey.GOLEM_LIMIT, WorkshopSurvey.now(level));
                Copperline.say(user, "Waypoint marked at " + user.blockPosition().toShortString() + ".");
            }
        } else if (stack.getItem() instanceof DyeItem dye) {
            if (paint() != dye.getDyeColor()) {
                appearance("companion", dye.getDyeColor());
                if (!user.getAbilities().instabuild) stack.shrink(1);
            }
        } else if (user.isShiftKeyDown()) {
            user.getInventory().placeItemBackInInventory(pack());
            discard();
        } else {
            mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
            scoutTarget = null;
            getNavigation().stop();
            String signal = radio.isEmpty() ? "No radio" : GolemRadio.receiver(user, radio) != null
                    ? "Receiver online" : "Receiver unavailable, keeping recent readings";
            user.displayClientMessage(Component.literal(mode.label + " · " + signal), true);
        }
        return InteractionResult.CONSUME;
    }

    private ItemStack pack() {
        var item = new ItemStack(CompanionContent.COMPANION.get());
        item.set(DataComponents.CUSTOM_DATA, CustomData.of(workshopData()));
        if (getCustomName() != null) item.set(DataComponents.CUSTOM_NAME, getCustomName());
        return item;
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level, DamageSource damage, boolean recentHit) {
        spawnAtLocation(pack());
    }

    private CompoundTag workshopData() {
        var tag = new CompoundTag();
        if (owner != null) tag.putUUID("Operator", owner);
        tag.putString("Mode", mode.name());
        if (paint() != null) tag.putInt("Paint", paint().getId());
        if (!radio.isEmpty()) tag.put("Radio", radio.save(registryAccess()));
        tag.put("Pending", pending.save());
        return tag;
    }

    private void readWorkshopData(CompoundTag tag) {
        mode = Mode.ASSIST;
        try { mode = Mode.valueOf(tag.getString("Mode")); }
        catch (IllegalArgumentException ignored) {}
        appearance("companion", tag.contains("Paint", Tag.TAG_INT) ? DyeColor.byId(tag.getInt("Paint")) : DyeColor.LIGHT_GRAY);
        radio = ItemStack.parseOptional(registryAccess(), tag.getCompound("Radio"));
        pending.load(tag.getCompound("Pending"), WorkshopSurvey.GOLEM_LIMIT);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Companion", workshopData());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var data = tag.getCompound("Companion");
        owner = data.hasUUID("Operator") ? data.getUUID("Operator") : null;
        readWorkshopData(data);
    }
}
