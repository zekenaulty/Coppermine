package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * A break-action Clockwork Shotgun built on the flintlock. Everything but the shot itself is the pistol's: rounds and
 * their selection, belt-first loading, ranks, cores, treatments, fittings, repair, slaying mastery and Marksmanship.
 *
 * <p>Ordinary and most special rounds scatter {@link #PELLETS} pellets in a fixed cone; a Blast round bursts a few
 * blocks from the muzzle; Piercing and Shock rounds fly as single slugs. A Double Barrel seats two rounds; crouching
 * with both loaded fires them together.
 */
public final class ClockworkShotgun extends FlintlockPistol {
    public static final int PELLETS = 6;
    /** Each pellet's share of the gun's damage: 1.8 times a pistol shot when every pellet lands. */
    public static final float PELLET_SHARE = .3f;
    /** The ring's angle from the aim line, in degrees, before a Precision Sight chokes it. */
    public static final float SPREAD = 5f;
    /** How far apart two barrels' lines start when drawn together, so their centre pellets can be told apart. */
    private static final double BARREL_GAP = .24;
    /** How far pellets and slugs reach, and how far out a Blast round bursts when nothing is nearer. */
    public static final double RANGE = 24, FUSE = 4;
    /** Two Blast rounds fired together burst as one blast this much stronger. */
    public static final float DOUBLE_BLAST = 1.5f;

    /** What a round becomes in a shotgun. */
    public enum Load { PELLETS, BLAST, SLUG }

    public static Load load(FlintlockRound round) {
        return switch (round.effect) {
            case BLAST -> Load.BLAST;
            // A piercing bolt can't split, and one shock charge arcs once rather than six times.
            case PIERCING, SHOCK -> Load.SLUG;
            default -> Load.PELLETS;
        };
    }

    public static boolean is(ItemStack stack) { return stack.getItem() instanceof ClockworkShotgun; }

    /** The cone's angle with this gun's fittings. */
    public static float spread(ItemStack stack) { return SPREAD * PistolProgression.spreadMultiplier(stack); }

    /** One pellet on the aim line and the rest in a ring {@code degrees} off it, turned by {@code phase} degrees. */
    public static List<Vec3> pattern(Vec3 aim, float degrees, float phase) {
        var forward = aim.normalize();
        var out = new ArrayList<Vec3>(PELLETS);
        out.add(forward);
        var up = Math.abs(forward.y) > .99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        var side = forward.cross(up).normalize();
        var lift = side.cross(forward).normalize();
        double tan = Math.tan(Math.toRadians(degrees));
        for (int i = 0; i < PELLETS - 1; i++) {
            double angle = Math.toRadians(phase + i * 360.0 / (PELLETS - 1));
            out.add(forward.add(side.scale(Math.cos(angle) * tan)).add(lift.scale(Math.sin(angle) * tan)).normalize());
        }
        return out;
    }

    /** An Auto-Loader fills both barrels, but crouching still fires them together. */
    @Override protected boolean crouchMatters(ItemStack stack) { return PistolProgression.chamberSize(stack) >= PistolProgression.DOUBLE_ROUNDS; }

    /** Both barrels at once: a crouching pull with a Double Barrel and both rounds seated. */
    @Override protected int volley(ServerPlayer player, ItemStack stack) {
        return player.isShiftKeyDown() && PistolProgression.chamberSize(stack) >= PistolProgression.DOUBLE_ROUNDS
            && rounds(stack) >= PistolProgression.DOUBLE_ROUNDS ? PistolProgression.DOUBLE_ROUNDS : 1;
    }

    /**
     * Fires one or both barrels as one pull. Slugs fly at once. Pellet lines are drawn barrel by barrel, then every
     * pellet that found a creature lands on it as one hit, carried by the first shell to reach it, and each barrel's round
     * leaves its effect. Blast rounds burst last, so their blast never eats the pellets' hit; two together burst as one
     * larger blast.
     */
    @Override protected int launch(ServerPlayer player, ItemStack stack, List<FlintlockRound> volley) {
        var level = player.serverLevel();
        var aim = Vec3.directionFromRotation(player.getXRot(), player.getYRot());
        var pellets = new ArrayList<Map.Entry<FlintlockShot, Map<Entity, Integer>>>();
        var blasts = new ArrayList<FlintlockShot>();
        int fired = 0;
        float phase = player.getRandom().nextInt(72);
        var side = Vec3.directionFromRotation(0, player.getYRot() + 90).scale(BARREL_GAP / 2);
        for (int barrel = 0; barrel < volley.size(); barrel++) {
            var round = volley.get(barrel);
            var shell = new FlintlockShot(level, player, stack, round);
            if (load(round) == Load.SLUG) {
                shell.limitRange(RANGE);
                shell.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, FlintlockShot.SPEED,
                    Math.clamp(PistolProgression.inaccuracy(stack), .5f, 1.8f));
            }
            if (!level.addFreshEntity(shell)) break;
            fired++;
            if (load(round) == Load.BLAST) blasts.add(shell);
            else if (load(round) == Load.PELLETS) {
                // The second barrel's ring sits between the first's pellets.
                var mouth = volley.size() > 1 ? side.scale(barrel == 0 ? -1 : 1) : Vec3.ZERO;
                pellets.add(Map.entry(shell, shell.scatter(pattern(aim, spread(stack), phase + barrel * 36), RANGE, mouth)));
            }
        }
        settle(pellets);
        if (!blasts.isEmpty()) {
            blasts.getFirst().burst(aim, FUSE, FlintlockShot.BLAST_POWER * (blasts.size() > 1 ? DOUBLE_BLAST : 1));
            for (var extra : blasts.subList(1, blasts.size())) extra.spend();
        }
        return fired;
    }

    /**
     * Every pellet of one pull that found a creature lands on it as a single hit. A boss with parts takes one hit for each
     * part its pellets found, so a dragon's head still counts for more than its body, and the pull's effects once.
     */
    static void settle(List<Map.Entry<FlintlockShot, Map<Entity, Integer>>> barrels) {
        var totals = new LinkedHashMap<LivingEntity, Map<Entity, Float>>();
        var shells = new IdentityHashMap<LivingEntity, LinkedHashSet<FlintlockShot>>();
        for (var barrel : barrels)
            for (var hit : barrel.getValue().entrySet()) {
                var creature = FlintlockShot.creature(hit.getKey());
                if (creature == null) continue;
                totals.computeIfAbsent(creature, c -> new LinkedHashMap<>())
                    .merge(hit.getKey(), barrel.getKey().damage() * PELLET_SHARE * hit.getValue(), Float::sum);
                shells.computeIfAbsent(creature, c -> new LinkedHashSet<>()).add(barrel.getKey());
            }
        for (var total : totals.entrySet()) {
            var creature = total.getKey();
            var carrier = shells.get(creature).getFirst();
            // Protection an earlier hit left stands for the whole pull, so only damage beyond that hit gets through.
            boolean sheltered = creature.invulnerableTime > 10, hurt = false;
            for (var part : total.getValue().entrySet()) {
                // Otherwise one pull's own hits never shelter the boss's other parts.
                if (hurt && !sheltered) creature.invulnerableTime = 0;
                hurt |= carrier.land(part.getKey(), part.getValue());
            }
            if (hurt) for (var shell : shells.get(creature)) shell.mark(creature);
        }
        // End Crystals go last: their explosion must not shelter a creature from the pellets that found it.
        for (var barrel : barrels)
            for (var hit : barrel.getValue().entrySet())
                if (FlintlockShot.creature(hit.getKey()) == null)
                    barrel.getKey().land(hit.getKey(), barrel.getKey().damage() * PELLET_SHARE * hit.getValue());
        for (var barrel : barrels) barrel.getKey().spend();
    }

    @Override protected void report(ServerLevel level, ServerPlayer player, Vec3 muzzle, FlintlockRound round, int fired) {
        if (round.laser()) {
            super.report(level, player, muzzle, round, fired);
            return;
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
            SoundSource.PLAYERS, 1f, fired > 1 ? .7f : .85f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.GENERIC_EXPLODE,
            SoundSource.PLAYERS, .3f * fired, 1.7f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
            SoundSource.PLAYERS, .45f, .95f);
        level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 12 * fired, .09, .09, .09, .03);
        level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 4 * fired, .03, .03, .03, .01);
    }

    @Override protected void details(ItemStack stack, List<Component> lines) {
        lines.add(Component.translatable("item.coppermine.clockwork_shotgun.pattern", PELLETS,
            String.format(Locale.ROOT, "%.1f", PistolProgression.damage(stack) * PELLET_SHARE), (int) RANGE).withStyle(ChatFormatting.GRAY));
        if (PistolProgression.laser(stack))
            lines.add(Component.translatable("item.coppermine.clockwork_shotgun.solar", PELLETS,
                String.format(Locale.ROOT, "%.1f", (PistolProgression.damage(stack) + FlintlockRound.SOLAR.bonus) * PELLET_SHARE),
                PistolProgression.BEAM_COST / 1000).withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("item.coppermine.clockwork_shotgun.rounds", (int) FUSE).withStyle(ChatFormatting.GRAY));
        if (PistolProgression.chamberSize(stack) >= PistolProgression.DOUBLE_ROUNDS)
            lines.add(Component.translatable("item.coppermine.clockwork_shotgun.double").withStyle(ChatFormatting.GRAY));
    }
}
