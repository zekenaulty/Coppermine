package dev.zythis.coppermine;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Permanent vanilla-XP purchases with opt-out effects; there is no General practice or refund balance. */
public final class GeneralSkills {
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, "coppermine");
    /** Native attribute packets keep underwater fog correct without opening the skill menu. */
    public static final Holder<Attribute> CLARITY = attribute("general_water_clarity", .7);
    /** Food-use prediction needs the same duration on both logical sides. */
    public static final Holder<Attribute> QUICK_MEAL = attribute("general_quick_meal", .3);
    // Use the same switch on both sides of movement prediction, including after a respawn.
    private static final Holder<Attribute> STEP = attribute("general_step", 1);
    private static final Holder<Attribute> LADDER = attribute("general_ladder", 1);
    private static final Holder<Attribute> MOBILE_MEAL = attribute("general_mobile_meal", 1);
    /** How much of a gun's loading slowdown Marksmanship takes off, for the same movement prediction. */
    private static final Holder<Attribute> STEADY_LOAD = attribute("marksmanship_steady_load", MarksmanshipSkill.MAX_RANK * MarksmanshipSkill.LOAD_STEP);
    private static final Map<ServerPlayer, AirUse> AIR_USE = new WeakHashMap<>();
    private record AirUse(int rank, int remainder) {}

    private GeneralSkills() {}

    private static Holder<Attribute> attribute(String name, double maximum) {
        return ATTRIBUTES.register(name, () -> new RangedAttribute("attribute.coppermine." + name, 0, 0, maximum).setSyncable(true));
    }

    public static void register(IEventBus bus) {
        ATTRIBUTES.register(bus);
        bus.addListener(GeneralSkills::attributes);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, GeneralSkills::breathe);
        NeoForge.EVENT_BUS.addListener(GeneralSkills::trample);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, GeneralSkills::startFood);
        NeoForge.EVENT_BUS.addListener(GeneralSkills::tick);
        NeoForge.EVENT_BUS.addListener(GeneralSkills::login);
        NeoForge.EVENT_BUS.addListener(GeneralSkills::respawn);
    }

    private static void attributes(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, CLARITY);
        event.add(EntityType.PLAYER, QUICK_MEAL);
        event.add(EntityType.PLAYER, STEP);
        event.add(EntityType.PLAYER, LADDER);
        event.add(EntityType.PLAYER, MOBILE_MEAL);
        event.add(EntityType.PLAYER, STEADY_LOAD);
    }

    public static boolean isGeneral(SkillTrees.Node node) {
        return node != null && node.skill() == SkillTrees.Skill.GENERAL;
    }

    /** Cost is for the next rank; the six finite nodes cannot overflow the native wallet debit. */
    public static long cost(SkillTrees.Node node, int rank) {
        if (!isGeneral(node) || rank < 0 || rank >= node.maxRank()) return SkillTrees.UNPAYABLE;
        long next = rank + 1L;
        return switch (node.id()) {
            case "general_breath" -> 64L * next;
            case "general_water_breathing" -> 1536L;
            case "general_clear_water" -> 128L * next;
            case "general_conditioning", "general_quick_meal" -> 96L * next;
            case "general_gentle_steps" -> 128L;
            case "general_gather" -> 192L * next;
            case "general_familiar" -> 384L;
            case "general_ladder", "general_trail" -> 512L;
            case "general_step", "general_mobile_meal", "general_wayback" -> 1024L;
            default -> SkillTrees.UNPAYABLE;
        };
    }

    /** Ranks and their disabled flags persist independently, so changing an effect never erases a purchase. */
    public static boolean enabled(ServerPlayer player, String nodeId) {
        var node = SkillTrees.node(nodeId).orElse(null);
        return player != null && isGeneral(node) && SkillTrees.rank(player, node) > 0
            && !SkillTrees.readAllocation(player, SkillTrees.Skill.GENERAL).getCompound("Disabled").getBoolean(nodeId);
    }

    public static SkillTrees.Result toggle(ServerPlayer player, String nodeId) {
        var node = SkillTrees.node(nodeId).orElse(null);
        if (!isGeneral(node)) return new SkillTrees.Result(false, "Unknown General perk.", 0, 0);
        if (player == null || !PassiveSkillEffects.eligible(player))
            return new SkillTrees.Result(false, "Switch perks while alive in Survival or Adventure.", 0, 0);
        int rank = SkillTrees.rank(player, node);
        if (rank == 0) return new SkillTrees.Result(false, "Learn " + node.name() + " first.", 0, 0);
        boolean disable = enabled(player, nodeId);
        Copperline.child(SkillTrees.allocation(player, SkillTrees.Skill.GENERAL), "Disabled").putBoolean(nodeId, disable);
        refresh(player);
        return new SkillTrees.Result(true, node.name() + (disable ? " disabled." : " enabled."), 0, rank);
    }

    public static double clarity(Player player) { return synced(player, CLARITY); }

    private static double synced(Player player, Holder<Attribute> attribute) {
        if (player == null || !PassiveSkillEffects.eligible(player)) return 0;
        var instance = player.getAttribute(attribute);
        return instance == null ? 0 : instance.getValue();
    }

    public static void refresh(ServerPlayer player) {
        boolean active = PassiveSkillEffects.eligible(player);
        set(player, CLARITY, active ? SkillTrees.value(player, "general_clear_water") : 0);
        set(player, QUICK_MEAL, active ? SkillTrees.value(player, "general_quick_meal") : 0);
        set(player, STEP, active && SkillTrees.value(player, "general_step") > 0 ? 1 : 0);
        set(player, LADDER, active && SkillTrees.value(player, "general_ladder") > 0 ? 1 : 0);
        set(player, MOBILE_MEAL, active && SkillTrees.value(player, "general_mobile_meal") > 0 ? 1 : 0);
        set(player, STEADY_LOAD, active ? MarksmanshipSkill.loadingWalk(MarksmanshipSkill.rank(player)) - MarksmanshipSkill.USE_WALK : 0);
        if (!active) AIR_USE.remove(player);
    }

    private static void set(ServerPlayer player, Holder<Attribute> attribute, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance != null && Double.compare(instance.getBaseValue(), amount) != 0) instance.setBaseValue(amount);
    }

    private static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!PassiveSkillEffects.eligible(player) || !player.isEyeInFluid(FluidTags.WATER)) {
            AIR_USE.remove(player);
            return;
        }
        if (enabled(player, "general_water_breathing")) {
            // Keep existing water-breathing sources, and use the native refill path for this permanent perk.
            event.setCanBreathe(true);
            event.setRefillAirAmount(Math.max(event.getRefillAirAmount(), 4));
            AIR_USE.remove(player);
            return;
        }
        int rank = enabled(player, "general_breath") ? SkillTrees.rank(player, "general_breath") : 0;
        if (event.canBreathe()) {
            AIR_USE.remove(player);
            return;
        }
        // A toggle cannot erase a partly paid air unit. Keep that fraction through disabled intervals;
        // zero-cost Respiration ticks likewise neither consume nor refund it.
        if (rank == 0 || event.getConsumeAirAmount() <= 0) return;
        // NeoForge already applied Respiration to this tick's consumption. Scale only the remaining cost,
        // without consuming randomness or changing maximum air, Aqua Affinity or an external breathing effect.
        var previous = AIR_USE.get(player);
        int remainder = previous != null && previous.rank() == rank ? previous.remainder() : 0;
        long scaled = (long)event.getConsumeAirAmount() * 4 + remainder;
        int denominator = 4 + rank;
        event.setConsumeAirAmount((int)(scaled / denominator));
        AIR_USE.put(player, new AirUse(rank, (int)(scaled % denominator)));
    }

    private static void trample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && PassiveSkillEffects.eligible(player)
            && enabled(player, "general_gentle_steps")) event.setCanceled(true);
    }

    private static void startFood(LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof Player player) || !event.getItem().has(DataComponents.FOOD)
            || event.getDuration() <= 0) return;
        double reduction = synced(player, QUICK_MEAL);
        if (reduction > 0) event.setDuration(Math.max(1, (int)Math.ceil(event.getDuration() * (1 - reduction))));
    }

    private static boolean freeToStride(Player player) {
        return !player.isPassenger() && !player.isShiftKeyDown() && !player.isCrouching()
            && !player.getAbilities().flying && !player.isFallFlying() && !player.isInWaterOrBubble() && !player.isInLava();
    }

    /** Use the better of native step height and this perk. Never stack with the Spring Anklet. */
    public static float stepHeight(Player player, float height) {
        return height > 0 && height < 1 && synced(player, STEP) > 0 && freeToStride(player) ? 1 : height;
    }

    /** Native ladder motion subtracts gravity and applies drag after this impulse. */
    public static double ladderImpulse(Player player, double impulse) {
        if (synced(player, LADDER) <= 0 || !freeToStride(player) || !player.getInBlockState().is(Blocks.LADDER))
            return impulse;
        return impulse + Math.max(0, impulse - player.getGravity()) * .25;
    }

    /** Inputs still pass through the vanilla use slowdown. Preserve crouch and other input modifiers. */
    public static float useInputScale(Player player) {
        if (!player.isUsingItem() || player.isPassenger()) return 1;
        var stack = player.getUseItem();
        if (FlintlockPistol.is(stack))
            return (float) (MarksmanshipSkill.USE_WALK + synced(player, STEADY_LOAD)) / MarksmanshipSkill.USE_WALK;
        if (synced(player, MOBILE_MEAL) <= 0) return 1;
        return stack.has(DataComponents.FOOD) && stack.getUseAnimation() == UseAnim.EAT ? .5f / .2f : 1;
    }

    /** Called only at native movement-expense sites; regeneration, mining, attacks and damage never enter it. */
    public static float movementExhaustion(Player player, float amount) {
        if (!(player instanceof ServerPlayer server) || !PassiveSkillEffects.eligible(server) || !(amount > 0)) return amount;
        return (float)(amount * (1 - SkillTrees.value(server, "general_conditioning")));
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    private static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }
}
