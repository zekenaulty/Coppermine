package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Hold, release to seat one paid round, then click separately to fire. The ordinary item-use lifetime owns manual reload
 * progress; only seated rounds survive interruption, saving or upgrading.
 *
 * <p>Fittings change that rhythm without making it automatic fire: a Clockwork Magazine holds three rounds (sneak and
 * hold use to top it up), an Auto-Loader seats the next round by itself after each reload time, wherever the pistol is
 * carried, and a Solar Focus seats a beam from stored heat instead of a cartridge.
 */
public class FlintlockPistol extends Item {
    public static final int BASE_DURABILITY = 512;
    public static final int SHOT_ANIMATION_TICKS = 8;
    private static final int USE_DURATION = 72000;
    private static final String ACTION_DATA = "FlintlockAction";
    /** The client's game time for the reload bar; the server never draws one. */
    public static LongSupplier clientClock = () -> -1;

    public FlintlockPistol() {
        super(new Item.Properties().stacksTo(1).durability(BASE_DURABILITY)
            .component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
    }

    /** Any clockwork firearm built on the flintlock: the pistol and the {@link ClockworkShotgun}. */
    public static boolean is(ItemStack stack) { return stack.getItem() instanceof FlintlockPistol; }

    /** The seated rounds, first to fire first. */
    public static List<ItemStack> chamber(ItemStack stack) {
        return is(stack) ? stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).getItems() : List.of();
    }

    public static boolean loaded(ItemStack stack) {
        var chamber = chamber(stack);
        if (chamber.isEmpty() || chamber.size() > PistolProgression.MAGAZINE_ROUNDS) return false;
        for (var round : chamber) if (round.getCount() != 1 || FlintlockRound.of(round) == null) return false;
        return true;
    }

    public static int rounds(ItemStack stack) { return loaded(stack) ? chamber(stack).size() : 0; }

    public static boolean full(ItemStack stack) { return rounds(stack) >= PistolProgression.chamberSize(stack); }

    public static boolean broken(ItemStack stack) {
        return is(stack) && stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    public static int reloadTicks(ItemStack stack) {
        return Math.clamp(PistolProgression.reloadTicks(stack), PistolProgression.MIN_RELOAD, PistolProgression.maxReload(stack));
    }

    private static CompoundTag action(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(ACTION_DATA);
    }

    private static void action(ItemStack stack, Consumer<CompoundTag> edit) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag action = tag.getCompound(ACTION_DATA);
            edit.accept(action);
            tag.put(ACTION_DATA, action);
        });
    }

    public static long lastFiredAt(ItemStack stack) {
        var data = action(stack);
        return data.contains("LastFiredAt", 4) ? data.getLong("LastFiredAt") : -1;
    }

    /** When an Auto-Loader started on the next round, or -1 while it is idle. */
    public static long loadingSince(ItemStack stack) {
        var data = action(stack);
        return data.contains("LoadingSince", 4) ? data.getLong("LoadingSince") : -1;
    }

    /** An Auto-Loader that found nothing to load for the chosen round. */
    public static boolean dry(ItemStack stack) { return action(stack).getBoolean("Dry"); }

    /** Auto-loading progress from 0 to 1 at {@code now}, or -1 when not loading. */
    public static float loadingProgress(ItemStack stack, long now) {
        long since = loadingSince(stack);
        if (since < 0 || now < 0) return -1;
        return Math.clamp((now - since) / (float) Math.max(1, reloadTicks(stack)), 0, 1);
    }

    public static boolean autoLoading(ItemStack stack) { return PistolProgression.fitting(stack, PistolProgression.Fitting.LOADER) > 0; }

    /** Whether crouching changes what this gun's use does: topping up a magazine or, on a shotgun, firing both barrels. */
    protected boolean crouchMatters(ItemStack stack) { return PistolProgression.chamberSize(stack) > 1 && !autoLoading(stack); }

    /** Whether the player holds a gun whose use changes with crouch. */
    static boolean crouchMatters(Player player) {
        for (var hand : InteractionHand.values())
            if (player.getItemInHand(hand).getItem() instanceof FlintlockPistol gun && gun.crouchMatters(player.getItemInHand(hand))) return true;
        return false;
    }

    /** Whether the player is loading a gun, or one they hold has just fired. */
    static boolean busy(Player player) {
        if (player.isUsingItem() && is(player.getUseItem())) return true;
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (is(stack) && player.getCooldowns().isOnCooldown(stack.getItem())) return true;
        }
        return false;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        // Even a pull that finds nothing to fire or load is a use of the gun, so it mustn't end in a fall.
        if (!level.isClientSide && player.getVehicle() instanceof ClockworkChopper chopper) chopper.gunUsed();
        if (!is(stack) || !player.isAlive() || player.isSpectator() || player.isUsingItem()
                || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (broken(stack)) {
            message(player, "message.coppermine.flintlock.worn");
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            PistolProgression.identify(stack);
            PistolProgression.refresh(stack);
        }
        // A partly filled magazine fires on a plain click; sneaking tops it up instead.
        if (loaded(stack) && (!player.isShiftKeyDown() || full(stack) || autoLoading(stack))) {
            if (!level.isClientSide && (!(player instanceof ServerPlayer server) || !fire(server, hand, stack)))
                return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.consume(stack);
        }
        if (autoLoading(stack)) {
            if (!level.isClientSide) loaderStatus(player, stack);
            return InteractionResultHolder.fail(stack);
        }
        if (full(stack)) return InteractionResultHolder.fail(stack);
        if (nextRound(player, stack, false).isEmpty()) {
            noAmmunition(player, stack);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override public int getUseDuration(ItemStack stack, LivingEntity user) { return USE_DURATION; }

    // The pistol supplies its own one-handed model pose; native bow/crossbow drawing would obscure the cog.
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    @Override public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        if (level.isClientSide || !(user instanceof ServerPlayer player) || player.getUseItem() != stack
                || !player.isAlive() || player.isSpectator() || broken(stack) || full(stack)) return;
        int elapsed = USE_DURATION - remaining;
        int duration = reloadTicks(stack);
        if (elapsed == 1 || elapsed == duration / 2)
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_START,
                SoundSource.PLAYERS, .45f, elapsed == 1 ? .85f : 1.15f);
        if (elapsed == duration) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.PLAYERS, .4f, 1.4f);
            message(player, "message.coppermine.flintlock.ready");
        }
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel) || !(user instanceof ServerPlayer player) || player.getUseItem() != stack
                || !player.isAlive() || player.isSpectator() || broken(stack) || full(stack)
                || player.getItemInHand(player.getUsedItemHand()) != stack
                || USE_DURATION - remaining < reloadTicks(stack) || player.getTicksUsingItem() < reloadTicks(stack)) return;
        if (!CartridgeConservation.load(player, stack)) {
            noAmmunition(player, stack);
            return;
        }
        PistolProgression.identify(stack);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_END,
            SoundSource.PLAYERS, .6f, 1.1f);
        message(player, full(stack) || rounds(stack) == 1 ? "message.coppermine.flintlock.loaded" : "message.coppermine.flintlock.loaded_more");
        sync(player);
    }

    /**
     * Fires the first {@link #volley} seated rounds. A rejected entity spawn leaves that round, the rest of the chamber
     * and durability untouched; each round that did fire costs its own wear.
     */
    private boolean fire(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (player.getItemInHand(hand) != stack || player.isSpectator() || !player.isAlive()
                || player.getCooldowns().isOnCooldown(this) || broken(stack) || !loaded(stack)) return false;
        var level = player.serverLevel();
        var rounds = chamber(stack);
        var volley = new ArrayList<FlintlockRound>();
        for (int i = 0; i < Math.clamp(volley(player, stack), 1, rounds.size()); i++)
            volley.add(Objects.requireNonNullElse(FlintlockRound.of(rounds.get(i)), FlintlockRound.IRON));
        double conservation = SkillTrees.value(player, "marksmanship_conservation");
        int fired = Math.clamp(launch(player, stack, volley), 0, volley.size());
        if (fired == 0) return false;
        var round = volley.get(fired - 1);
        for (int i = 0; i < fired; i++)
            if (player.getRandom().nextFloat() >= PistolProgression.wearSkip(stack)) stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        CartridgeConservation.discharge(player, stack, fired, conservation);
        action(stack, data -> data.putLong("LastFiredAt", level.getGameTime()));
        player.getCooldowns().addCooldown(this, SHOT_ANIMATION_TICKS);
        player.awardStat(Stats.ITEM_USED.get(this));
        // Keep the cosmetic flash beside the held barrel, even when aiming straight up or down.
        var arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        double side = arm == HumanoidArm.RIGHT ? .32 : -.32;
        double yaw = Math.toRadians(player.getYRot());
        var muzzle = player.getEyePosition().add(player.getLookAngle().scale(.9))
            .add(-Math.cos(yaw) * side, -.24, -Math.sin(yaw) * side);
        report(level, player, muzzle, round, fired);
        level.gameEvent(player, GameEvent.PROJECTILE_SHOOT, player.position());
        if (broken(stack)) message(player, "message.coppermine.flintlock.worn");
        else if (CartridgeConservation.waiting(player)) message(player, "message.coppermine.flintlock.waiting");
        else if (loaded(stack)) player.displayClientMessage(Component.translatable("message.coppermine.flintlock.rounds_left", rounds(stack)), true);
        else message(player, autoLoading(stack) ? "message.coppermine.flintlock.autoloading" : "message.coppermine.flintlock.unloaded");
        sync(player);
        return true;
    }

    /** How many seated rounds one trigger pull fires: one, unless a subclass has more barrels. */
    protected int volley(ServerPlayer player, ItemStack stack) { return 1; }

    /**
     * Launches the first rounds of {@code volley}, in order, and returns how many left the weapon; a refused one stops
     * the pull and stays seated with the rest.
     */
    protected int launch(ServerPlayer player, ItemStack stack, List<FlintlockRound> volley) {
        int fired = 0;
        for (var round : volley) {
            if (!discharge(player, stack, round)) break;
            fired++;
        }
        return fired;
    }

    /** Launches one paid round from this weapon; false when the world refused it. */
    protected boolean discharge(ServerPlayer player, ItemStack stack, FlintlockRound round) {
        var shot = new FlintlockShot(player.serverLevel(), player, stack, round);
        shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, round.laser() ? FlintlockShot.BEAM_SPEED : FlintlockShot.SPEED,
            round.laser() ? 0 : Math.clamp(PistolProgression.inaccuracy(stack), .5f, 1.8f));
        return player.serverLevel().addFreshEntity(shot);
    }

    /** The report and muzzle flash for {@code fired} rounds, the last of them {@code round}. */
    protected void report(ServerLevel level, ServerPlayer player, net.minecraft.world.phys.Vec3 muzzle, FlintlockRound round, int fired) {
        if (round.laser()) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.PLAYERS, 1f, 1.9f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, .35f, 2f);
            level.sendParticles(ParticleTypes.END_ROD, muzzle.x, muzzle.y, muzzle.z, 6, .03, .03, .03, .02);
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_BLAST,
                SoundSource.PLAYERS, .9f, 1.65f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.PLAYERS, .35f, 1.3f);
            level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 7, .055, .055, .055, .025);
            level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, .015, .015, .015, .005);
        }
    }

    // ---------------- rounds ----------------

    /**
     * The round the next load takes, paid when {@code consume}. The chosen kind of round, or with none chosen the first
     * the barrel takes; an equipped belt pays first, then the offhand, then the inventory. A Solar Focus pays a beam from
     * stored heat. Previews read no stock.
     */
    static ItemStack nextRound(Player player, ItemStack pistol, boolean consume) {
        var want = PistolProgression.selected(pistol);
        if (want != null && !PistolProgression.canFire(pistol, want)) return ItemStack.EMPTY;
        if (want == FlintlockRound.SOLAR) return beam(player, pistol, consume);
        var paid = carried(player, pistol, want, consume);
        if (paid.isEmpty() && want == null && PistolProgression.laser(pistol)) return beam(player, pistol, consume);
        return paid;
    }

    private static ItemStack beam(Player player, ItemStack pistol, boolean consume) {
        if (!player.getAbilities().instabuild && PistolProgression.charge(pistol) < PistolProgression.BEAM_COST) return ItemStack.EMPTY;
        if (consume && !player.getAbilities().instabuild) PistolProgression.addCharge(pistol, -PistolProgression.BEAM_COST);
        return FlintlockRound.SOLAR.stack();
    }

    private static boolean takes(ItemStack pistol, FlintlockRound want, ItemStack candidate) {
        var round = FlintlockRound.of(candidate);
        return round != null && round.carried() && (want == null ? PistolProgression.canFire(pistol, round) : round == want);
    }

    private static ItemStack carried(Player player, ItemStack pistol, FlintlockRound want, boolean consume) {
        boolean spend = consume && !player.getAbilities().instabuild;
        var belt = BeltContent.equipped(player);
        if (!belt.isEmpty()) {
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, player.registryAccess());
            for (int slot = 0; slot < stock.size(); slot++) {
                if (!takes(pistol, want, stock.preview(slot))) continue;
                var paid = stock.withdraw(slot, 1, !spend);
                if (paid.isEmpty()) continue;
                if (spend) BeltContent.saveStorage(belt, data, stock, player.registryAccess());
                return paid;
            }
        }
        var offhand = player.getOffhandItem();
        if (takes(pistol, want, offhand)) return spend ? offhand.split(1) : offhand.copyWithCount(1);
        for (var candidate : player.getInventory().items)
            if (takes(pistol, want, candidate)) return spend ? candidate.split(1) : candidate.copyWithCount(1);
        if (!player.getAbilities().instabuild) return ItemStack.EMPTY;
        return want != null ? want.stack() : new ItemStack(FlintlockContent.CARTRIDGE.get());
    }

    /** Rounds of one kind in the equipped belt, offhand and inventory. */
    public static long count(Player player, FlintlockRound round) {
        if (round == null || !round.carried()) return 0;
        long count = 0;
        var belt = BeltContent.equipped(player);
        if (!belt.isEmpty()) count += BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(round.item());
        if (player.getOffhandItem().is(round.item()) && player.getOffhandItem() != belt) count += player.getOffhandItem().getCount();
        for (var stack : player.getInventory().items) if (stack.is(round.item())) count += stack.getCount();
        return count;
    }

    /** The kinds of round this pistol could load now, in their fixed order. */
    public static List<FlintlockRound> choices(Player player, ItemStack pistol) {
        var out = new ArrayList<FlintlockRound>();
        for (var round : FlintlockRound.values())
            if (PistolProgression.canFire(pistol, round) && (round.laser() || count(player, round) > 0)) out.add(round);
        return out;
    }

    /** Shift and the mouse wheel: the next kind of round the held pistol loads. The chamber keeps what is seated. */
    static void cycleRound(ServerPlayer player, int direction) {
        var stack = player.getMainHandItem();
        if (!is(stack)) stack = player.getOffhandItem();
        if (!is(stack) || direction == 0 || player.isSpectator()) return;
        var choices = choices(player, stack);
        if (choices.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.coppermine.flintlock.no_rounds"), true);
            return;
        }
        int at = choices.indexOf(PistolProgression.selected(stack));
        var next = choices.get(at < 0 ? (direction > 0 ? 0 : choices.size() - 1) : Math.floorMod(at + direction, choices.size()));
        PistolProgression.select(stack, next);
        // A reload in progress for the old round starts again for the new one.
        if (loadingSince(stack) >= 0 || dry(stack)) action(stack, data -> { data.remove("LoadingSince"); data.remove("Dry"); });
        player.displayClientMessage(next.laser()
            ? Component.translatable(ClockworkShotgun.is(stack) ? "message.coppermine.flintlock.selected_rays" : "message.coppermine.flintlock.selected_beam", PistolProgression.charge(stack) / PistolProgression.BEAM_COST)
            : Component.translatable("message.coppermine.flintlock.selected", next.label(), count(player, next)), true);
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.UI_BUTTON_CLICK.value(),
            SoundSource.PLAYERS, .25f, 1.6f);
        sync(player);
    }

    // ---------------- carried upkeep: auto-loading, field repair, solar charging ----------------

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.isClientSide || !(holder instanceof ServerPlayer player) || FoldGallery.inside(player)) return;
        long time = level.getGameTime();
        if ((time + slot) % 40 == 0) {
            PistolProgression.identify(stack);
            PistolProgression.refresh(stack);
            fieldRepair(player, stack);
        }
        if ((time + slot) % 20 == 0) solarCharge(player, stack);
        autoLoad(player, stack);
    }

    /** The Auto-Loader: one round per reload time, held or not, until the chamber is full or nothing is left. */
    static void autoLoad(ServerPlayer player, ItemStack stack) {
        boolean idle = !autoLoading(stack) || broken(stack) || full(stack) || !player.isAlive() || player.isSpectator();
        long since = loadingSince(stack);
        if (idle) {
            if (since >= 0 || dry(stack)) action(stack, data -> { data.remove("LoadingSince"); data.remove("Dry"); });
            return;
        }
        long now = player.level().getGameTime();
        if (since < 0) {
            // Out of rounds: look again twice a second rather than reading the belt every tick.
            if (dry(stack) && now % 10 != 0) return;
            boolean available = !nextRound(player, stack, false).isEmpty();
            if (available) action(stack, data -> { data.putLong("LoadingSince", now); data.remove("Dry"); });
            else if (!dry(stack)) action(stack, data -> data.putBoolean("Dry", true));
            return;
        }
        if (now - since < reloadTicks(stack)) return;
        if (!CartridgeConservation.load(player, stack)) {
            action(stack, data -> { data.remove("LoadingSince"); data.putBoolean("Dry", true); });
            return;
        }
        action(stack, data -> data.remove("LoadingSince"));
        if (player.getMainHandItem() == stack || player.getOffhandItem() == stack)
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_END,
                SoundSource.PLAYERS, .45f, 1.25f);
        sync(player);
    }

    /** The Field Repair Kit mends a unit of wear at a time with the core metal from the belt or inventory. */
    static void fieldRepair(ServerPlayer player, ItemStack stack) {
        if (PistolProgression.fitting(stack, PistolProgression.Fitting.REPAIR) == 0) return;
        int per = PistolProgression.repairPer(stack);
        if (stack.getDamageValue() < per && !broken(stack) || !stack.isDamaged()) return;
        var metal = PistolProgression.coreItem(stack);
        boolean paid = false;
        var belt = BeltContent.equipped(player);
        if (!belt.isEmpty()) {
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, player.registryAccess());
            for (int i = 0; i < stock.size() && !paid; i++) {
                if (!stock.preview(i).is(metal) || stock.withdraw(i, 1, false).isEmpty()) continue;
                BeltContent.saveStorage(belt, data, stock, player.registryAccess());
                paid = true;
            }
        }
        var offhand = player.getOffhandItem();
        if (!paid && offhand.is(metal) && !offhand.isEmpty() && offhand != belt) { offhand.shrink(1); paid = true; }
        for (var candidate : player.getInventory().items) {
            if (paid) break;
            if (candidate.is(metal) && !candidate.isEmpty()) { candidate.shrink(1); paid = true; }
        }
        if (!paid) return;
        stack.setDamageValue(Math.max(0, stack.getDamageValue() - per));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SMITHING_TABLE_USE,
            SoundSource.PLAYERS, .25f, 1.5f);
        sync(player);
    }

    /** A Solar Focus charges from its glowstone core everywhere, and much faster under open daylight. */
    static void solarCharge(ServerPlayer player, ItemStack stack) {
        if (!PistolProgression.laser(stack) || PistolProgression.charge(stack) >= PistolProgression.CHARGE_CAPACITY) return;
        var level = player.level();
        var head = player.blockPosition().above();
        long watts = PistolProgression.CORE_WATTS;
        if (level.isDay() && level.canSeeSky(head) && !level.isRainingAt(head)) watts += PistolProgression.SUN_WATTS;
        PistolProgression.addCharge(stack, watts);
    }

    /** Sneak and use a thermal cell or Solar Hearth to fill a Solar Focus from its stored heat. */
    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var stack = context.getItemInHand();
        if (player == null || !player.isShiftKeyDown() || !PistolProgression.laser(stack)
                || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof ThermalStore store)) return InteractionResult.PASS;
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        long room = PistolProgression.CHARGE_CAPACITY - PistolProgression.charge(stack);
        long drawn = room <= 0 ? 0 : store.extractJoules(room);
        PistolProgression.addCharge(stack, drawn);
        player.displayClientMessage(Component.translatable(drawn > 0 ? "message.coppermine.flintlock.drew" : "message.coppermine.flintlock.drew_nothing",
            drawn / 1000, PistolProgression.charge(stack) / 1000), true);
        if (drawn > 0) context.getLevel().playSound(null, context.getClickedPos(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .4f, 1.8f);
        if (player instanceof ServerPlayer server) sync(server);
        return InteractionResult.CONSUME;
    }

    // ---------------- messages ----------------

    private static void noAmmunition(Player player, ItemStack stack) {
        var want = PistolProgression.selected(stack);
        if (want == FlintlockRound.SOLAR) message(player, "message.coppermine.flintlock.no_charge");
        else if (want != null)
            player.displayClientMessage(Component.translatable(PistolProgression.canFire(stack, want)
                ? "message.coppermine.flintlock.no_selected" : "message.coppermine.flintlock.too_heavy", want.label()), true);
        else message(player, "message.coppermine.flintlock.no_ammunition");
    }

    private static void loaderStatus(Player player, ItemStack stack) {
        float progress = loadingProgress(stack, player.level().getGameTime());
        if (progress >= 0) player.displayClientMessage(Component.translatable("message.coppermine.flintlock.autoload_progress", Math.round(progress * 100)), true);
        else noAmmunition(player, stack);
    }

    static void sync(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
    }

    private static void message(Player player, String key) {
        if (!player.level().isClientSide) player.displayClientMessage(Component.translatable(key), true);
    }

    @Override public <T extends LivingEntity> int damageItem(ItemStack stack, int damage, T user, Consumer<Item> broken) {
        return Math.min(Math.max(0, damage), Math.max(0, stack.getMaxDamage() - 1 - stack.getDamageValue()));
    }

    @Override public void onCraftedBy(ItemStack stack, Level level, Player player) {
        if (level.isClientSide) return;
        PistolProgression.identify(stack);
        PistolProgression.refresh(stack);
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return 10 + 2 * PistolProgression.tier(stack) + Metalwork.bonus(stack).enchantability(); }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(PistolProgression.coreItem(stack)); }

    @Override public boolean shouldCauseReequipAnimation(ItemStack previous, ItemStack next, boolean slotChanged) {
        return slotChanged || !is(next) || !Objects.equals(PistolProgression.id(previous), PistolProgression.id(next));
    }

    // While an Auto-Loader works, the bar shows its progress instead of wear.
    @Override public boolean isBarVisible(ItemStack stack) {
        return loadingProgress(stack, clientClock.getAsLong()) >= 0 || super.isBarVisible(stack);
    }

    @Override public int getBarWidth(ItemStack stack) {
        float progress = loadingProgress(stack, clientClock.getAsLong());
        return progress >= 0 ? Math.round(13 * progress) : super.getBarWidth(stack);
    }

    @Override public int getBarColor(ItemStack stack) {
        return loadingProgress(stack, clientClock.getAsLong()) >= 0 ? 0x7fd4ff : super.getBarColor(stack);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        EquipmentGuide.condition(stack,lines);
        var state = loaded(stack) ? Component.translatable(PistolProgression.chamberSize(stack) > 1 ? "item.coppermine.flintlock_pistol.magazine"
                : "item.coppermine.flintlock_pistol.loaded", rounds(stack), PistolProgression.chamberSize(stack))
            : Component.translatable("item.coppermine.flintlock_pistol.unloaded");
        lines.add(state.withStyle(loaded(stack) ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        lines.add(Component.translatable(autoLoading(stack) ? "item.coppermine.flintlock_pistol.controls_auto"
            : "item.coppermine.flintlock_pistol.controls").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.coppermine.flintlock_pistol.stats",
            String.format(Locale.ROOT, "%.1f", PistolProgression.damage(stack)),
            String.format(Locale.ROOT, "%.2f", reloadTicks(stack) / 20.0)).withStyle(ChatFormatting.GRAY));
        details(stack, lines);
        PistolProgression.tooltip(stack, lines);
    }

    /** Lines a particular weapon adds after its stats. */
    protected void details(ItemStack stack, List<Component> lines) {}
}
