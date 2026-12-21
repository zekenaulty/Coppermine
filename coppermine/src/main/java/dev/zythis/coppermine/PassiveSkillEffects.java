package dev.zythis.coppermine;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Purchased passives, applied through native attributes and the existing guarded reward paths. */
public final class PassiveSkillEffects {
    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, "coppermine");
    // These three values are synced by vanilla. BreakSpeed can select the real block on both logical sides,
    // including an Omni-Tool whose mining/woodcutting function is chosen by that block, not its right-click mode.
    static final Holder<Attribute> MINING_SPEED = attribute("skill_mining_speed", 1);
    static final Holder<Attribute> HARVEST_SPEED = attribute("skill_harvest_speed", 1);
    static final Holder<Attribute> UNDERWATER_MINING = attribute("skill_underwater_mining", 1);

    public static final Holder<Attribute> EXTRA_HEARTS = attribute("extra_hearts", HeartProgress.EXTRA);
    public static final Holder<Attribute> HEART_TIER = attribute("heart_tier", HeartProgress.MAX_TIER);

    private PassiveSkillEffects() {}

    private static Holder<Attribute> attribute(String name, double max) {
        return ATTRIBUTES.register(name, () -> new RangedAttribute("attribute.coppermine." + name, 0, 0, max).setSyncable(true));
    }

    static void register(IEventBus bus) {
        ATTRIBUTES.register(bus);
        bus.addListener(PassiveSkillEffects::attributes);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PassiveSkillEffects::breakSpeed);
        NeoForge.EVENT_BUS.addListener(PassiveSkillEffects::tick);
        NeoForge.EVENT_BUS.addListener(PassiveSkillEffects::login);
        NeoForge.EVENT_BUS.addListener(PassiveSkillEffects::respawn);
    }

    private static void attributes(EntityAttributeModificationEvent event) {
        event.add(EntityType.PLAYER, EXTRA_HEARTS);
        event.add(EntityType.PLAYER, HEART_TIER);
        event.add(EntityType.PLAYER, MINING_SPEED);
        event.add(EntityType.PLAYER, HARVEST_SPEED);
        event.add(EntityType.PLAYER, UNDERWATER_MINING);
    }

    static boolean eligible(Player player) {
        return !(player instanceof FakePlayer) && player.isAlive() && !player.isCreative() && !player.isSpectator();
    }

    static boolean sword(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(ItemTags.SWORDS)
            || (OmniTool.usable(stack) && OmniTool.treatment(stack, OmniTreatment.Treatment.CLOCKWORK_BLADE) > 0));
    }

    static boolean ranged(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem
            || net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Copperline.id("flintlock_pistol"))
            || net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Copperline.id("clockwork_shotgun"));
    }

    /** Called immediately after a purchase/refund and each server tick; never awards health. */
    public static void refresh(ServerPlayer player) {
        boolean active = eligible(player);
        var held = player.getMainHandItem();
        boolean blade = active && sword(held);
        boolean shooting = active && (ranged(held) || ranged(player.getOffhandItem()));
        boolean building = active && (held.getItem() instanceof BlockItem || player.getOffhandItem().getItem() instanceof BlockItem);
        boolean armored = active && hasUsableClockworkArmor(player);
        apply(player, MINING_SPEED, "mining_speed", active ? value(player, "mining_rhythm") : 0, false);
        apply(player, HARVEST_SPEED, "harvest_speed", active ? value(player, "harvest_rhythm") : 0, false);
        apply(player, UNDERWATER_MINING, "underwater_mining", active ? value(player, "mining_deep_work") : 0, false);
        apply(player, Attributes.MOVEMENT_SPEED, "stride", active ? value(player, "exploration_stride") + SkillTrees.explorationMastery(player, SkillTrees.ExplorationBenefit.MOVEMENT)
            + value(player, "exploration_trailcraft_mastery")
            + (shooting ? value(player, "marksmanship_skirmisher") : 0) : 0, true);
        apply(player, Attributes.SAFE_FALL_DISTANCE, "landing", active ? value(player, "exploration_landing")
            + SkillTrees.explorationMastery(player, SkillTrees.ExplorationBenefit.LANDING) : 0, false);
        apply(player, NeoForgeMod.SWIM_SPEED, "swimming", active ? value(player, "exploration_swimming")
            + SkillTrees.explorationMastery(player, SkillTrees.ExplorationBenefit.SWIMMING)
            + 1.5 * value(player, "exploration_trailcraft_mastery") : 0, true);
        apply(player, Attributes.BLOCK_INTERACTION_RANGE, "building_reach", building ? value(player, "building_reach")
            + value(player, "building_scaffold_mastery") : 0, false);
        apply(player, Attributes.ATTACK_SPEED, "sword_tempo", blade ? value(player, "sword_tempo")
            + value(player, "sword_tempo_mastery") : 0, true);
        apply(player, Attributes.ENTITY_INTERACTION_RANGE, "sword_reach", blade ? value(player, "sword_mastery") : 0, false);
        int hearts = active ? SkillTrees.rank(player, HeartProgress.COUNT) : 0;
        int tier = hearts == HeartProgress.EXTRA ? SkillTrees.rank(player, HeartProgress.STRENGTH) : 0;
        apply(player, EXTRA_HEARTS, "hearts", hearts, false);
        apply(player, HEART_TIER, "heart_tier", tier, false);
        apply(player, Attributes.MAX_HEALTH, "veteran", HeartProgress.hp(hearts, tier) - 20, false);
        apply(player, Attributes.KNOCKBACK_RESISTANCE, "defense_bracing", active ? value(player, "defense_bracing") : 0, false);
        apply(player, Attributes.ARMOR, "defense_armor", armored ? value(player, "defense_armor") : 0, false);
        apply(player, Attributes.ARMOR_TOUGHNESS, "defense_mastery", armored ? value(player, "defense_mastery") : 0, false);
        // Refunding health never leaves over-cap hearts, and repurchasing never restores the removed health.
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    private static boolean hasUsableClockworkArmor(ServerPlayer player) {
        for (var stack : player.getArmorSlots())
            if (stack.getItem() instanceof EquipmentContent.Armor && !EquipmentProgress.worn(stack)) return true;
        return false;
    }

    static double equipmentWearReduction(net.minecraft.world.entity.LivingEntity wearer) {
        return wearer instanceof ServerPlayer player && eligible(player) ? value(player, "defense_upkeep") : 0;
    }

    private static void apply(ServerPlayer player, Holder<Attribute> attribute, String key, double amount, boolean relative) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        var id = Copperline.id("passive_" + key);
        var old = instance.getModifier(id);
        if (!(amount > 0) || !Double.isFinite(amount)) {
            if (old != null) instance.removeModifier(id);
            return;
        }
        var operation = relative ? AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL : AttributeModifier.Operation.ADD_VALUE;
        if (old == null || old.amount() != amount || old.operation() != operation) {
            var modifier = new AttributeModifier(id, amount, operation);
            // Vanilla restores saved attributes before clamping saved Health. This one derived modifier must
            // survive that boundary or logging out at e.g. 22/22 health would load at 20/22. Refund still removes it.
            if (attribute.equals(Attributes.MAX_HEALTH)) instance.addOrReplacePermanentModifier(modifier);
            else instance.addOrUpdateTransientModifier(modifier);
        }
    }

    private static double value(ServerPlayer player, String node) { return SkillTrees.value(player, node); }

    private static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    private static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    static void breakSpeed(PlayerEvent.BreakSpeed event) {
        var player = event.getEntity();
        float speed = event.getNewSpeed();
        if (!eligible(player) || speed <= 0 || !Float.isFinite(speed)) return;
        var tool = player.getMainHandItem();
        var state = event.getState();
        boolean mining, harvesting;
        if (OmniTool.is(tool)) {
            if (!OmniTool.usable(tool)) return;
            var function = OmniTool.functionFor(tool, state);
            mining = function == OmniTool.Function.MINING;
            harvesting = function == OmniTool.Function.WOODCUTTING;
        } else {
            mining = tool.is(ItemTags.PICKAXES) && state.is(BlockTags.MINEABLE_WITH_PICKAXE);
            harvesting = !mining && tool.is(ItemTags.AXES) && state.is(BlockTags.MINEABLE_WITH_AXE);
        }
        double bonus = mining ? player.getAttributeValue(MINING_SPEED) : harvesting ? player.getAttributeValue(HARVEST_SPEED) : 0;
        double multiplier = 1 + bonus;
        if (mining && player.isEyeInFluid(FluidTags.WATER)) {
            double nativeUnderwater = player.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
            // This attribute's native range is 0..20. Add the talent's absolute points; do not erase Aqua Affinity.
            if (nativeUnderwater > 0)
                multiplier *= Math.min(20, nativeUnderwater + player.getAttributeValue(UNDERWATER_MINING)) / nativeUnderwater;
        }
        if (multiplier > 1) event.setNewSpeed((float) Math.min(Float.MAX_VALUE, speed * multiplier));
    }

    /** Retain the exact old RNG path at rank zero. The purchased bonus is an absolute probability increase. */
    static boolean find(ServerPlayer player, String node, RandomSource random, int odds) {
        return find(player, node, random, odds, "");
    }

    static boolean find(ServerPlayer player, String node, RandomSource random, int odds, String mastery) {
        return find(random, odds, value(player, node) + value(player, mastery));
    }

    /** The find roll on its own, shared by players and golems (#259): {@code bonus} is the bought chance in points. */
    static boolean find(RandomSource random, int odds, double bonus) {
        return bonus > 0 ? random.nextDouble() < Math.min(1, 1.0 / odds + bonus) : random.nextInt(odds) == 0;
    }

    /** Fractional item gains are rounded stochastically, so one-item finds also receive their advertised average. */
    static ItemStack richer(ServerPlayer player, ItemStack stack, double bonus) {
        return richer(player.getRandom(), stack, bonus);
    }

    static ItemStack richer(RandomSource random, ItemStack stack, double bonus) {
        if (stack.isEmpty() || !(bonus > 0)) return stack;
        double extra = stack.getCount() * Math.min(1, bonus);
        int whole = (int) extra;
        if (random.nextDouble() < extra - whole) whole++;
        if (whole > 0) stack.grow(whole);
        return stack;
    }

    static boolean timber(BlockState state) {
        return state.is(BlockTags.LOGS) || state.is(Blocks.MUSHROOM_STEM)
            || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.RED_MUSHROOM_BLOCK);
    }

    /** Mastery covers hand-sift materials too; Rich Seams adds only to pockets, before one yield roll. */
    static double miningYield(ServerPlayer player, boolean pocket) {
        return eligible(player) ? value(player, "mining_mastery") + (pocket ? value(player, "mining_rich_seams") : 0) : 0;
    }

    /** Streamcraft is paid personal hand-sifting only: machines and ordinary pickaxe pockets use miningYield. */
    static double handSiftingYield(ServerPlayer player, boolean pocket) {
        return miningYield(player, pocket) + (eligible(player) ? value(player, "mining_streamcraft_mastery") : 0);
    }

    static double harvestYield(ServerPlayer player, BlockState state) {
        return eligible(player) ? value(player, "harvest_mastery")
            + value(player, timber(state) ? "harvest_fieldwork" : "harvest_bounty") : 0;
    }

    static double builderYield(ServerPlayer player, boolean placement) {
        return value(player, "building_mastery") + (placement ? 0 : value(player, "building_reserve"));
    }
}
