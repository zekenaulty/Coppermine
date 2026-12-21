package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Slaying belongs to the particular pistol, alongside its existing general rank and the player's skills.
 * Separate item and projectile data keep this independent of materials, ammunition, fittings and their recipes.
 */
@EventBusSubscriber(modid = "coppermine")
public final class PistolMastery {
    public static final int MAX_RANK = 10, PERCENT_PER_RANK = 2, MAX_KILLS = 1_000_000, MAX_SPECIES = 256;
    private static final int MAX_SHOT_TARGETS = 16, PAGE_SIZE = 8;
    private static final String ITEM_DATA = "FlintlockMastery", SHOT_DATA = "CopperminePistolMasteryShot";
    private static final String KILL_CREDIT = "CopperminePistolSlayingCredited";
    private static final Map<LivingEntity, PendingKill> PENDING_KILLS = new IdentityHashMap<>();

    public record Entry(ResourceLocation type, int kills) {
        public int rank() { return PistolMastery.rank(kills); }
        public Component label() { return BuiltInRegistries.ENTITY_TYPE.get(type).getDescription(); }
    }
    private record Shot(FlintlockShot projectile, ServerPlayer player, CompoundTag snapshot) { }
    private record PendingKill(Shot shot, LivingDeathEvent event) { }

    private PistolMastery() { }

    /** Cumulative kills: 1, 3, 6, 10, 15, 21, 28, 36, 45, 55. */
    public static int threshold(int rank) {
        int bounded = Math.clamp(rank, 0, MAX_RANK);
        return bounded * (bounded + 1) / 2;
    }

    public static int rank(int kills) {
        int rank = 0;
        while (rank < MAX_RANK && kills >= threshold(rank + 1)) rank++;
        return rank;
    }

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(ITEM_DATA);
    }

    public static int kills(ItemStack stack, EntityType<?> type) {
        if (!FlintlockPistol.is(stack)) return 0;
        return Math.clamp(data(stack).getCompound("Kills").getInt(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()), 0, MAX_KILLS);
    }

    public static int rank(ItemStack stack, EntityType<?> type) { return rank(kills(stack, type)); }

    /** Read-only, bounded and deterministically ordered; neither hovering nor inspection assigns an item UUID. */
    public static List<Entry> entries(ItemStack stack) {
        if (!FlintlockPistol.is(stack)) return List.of();
        var kills = data(stack).getCompound("Kills");
        var entries = new ArrayList<Entry>();
        for (String key : kills.getAllKeys().stream().sorted().toList()) {
            var type = ResourceLocation.tryParse(key);
            if (type == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(type) || !kills.contains(key, Tag.TAG_INT)) continue;
            int count = Math.clamp(kills.getInt(key), 0, MAX_KILLS);
            if (count > 0) entries.add(new Entry(type, count));
            if (entries.size() == MAX_SPECIES) break;
        }
        entries.sort(Comparator.comparingInt(Entry::kills).reversed().thenComparing(entry -> entry.type().toString()));
        return List.copyOf(entries);
    }

    /** Called only for a confirmed kill; physical service operations copy this component with the same pistol. */
    static boolean recordKill(ItemStack stack, EntityType<?> type) {
        if (!FlintlockPistol.is(stack)) return false;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(key)) return false;
        var kills = new CompoundTag();
        for (var entry : entries(stack)) kills.putInt(entry.type().toString(), entry.kills());
        String name = key.toString();
        if (!kills.contains(name) && kills.getAllKeys().size() >= MAX_SPECIES) return false;
        if (kills.getInt(name) >= MAX_KILLS) return false;
        kills.putInt(name, kills.getInt(name) + 1);
        var state = data(stack);
        state.putInt("Version", 1);
        state.put("Kills", kills);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> root.put(ITEM_DATA, state));
        return true;
    }

    private static boolean eligible(LivingEntity target, ServerPlayer player) {
        // Neutral and passive species have their own histories; they never grant the player's hostile-only practice.
        return target instanceof Mob && !(target instanceof MobileGolem)
            && !player.isAlliedTo(target) && !target.isAlliedTo(player)
            && !(target instanceof OwnableEntity owned && owned.getOwnerUUID() != null);
    }

    private static ItemStack weapon(ServerPlayer player, java.util.UUID identity) {
        if (identity == null) return ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var stack = player.getInventory().getItem(slot);
            if (FlintlockPistol.is(stack) && identity.equals(PistolProgression.id(stack))) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** A fresh launch freezes the weapon's learned species bonuses; loading an old shot never invents a snapshot. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void launched(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk() || !(event.getEntity() instanceof FlintlockShot projectile)
            || projectile.getPersistentData().contains(SHOT_DATA) || !projectile.trainingShot()
            || !(projectile.getOwner() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player)) return;
        var stack = weapon(player, projectile.pistolIdentity());
        if (stack.isEmpty()) return;
        var snapshot = new CompoundTag();
        snapshot.putUUID("Shooter", player.getUUID());
        snapshot.putUUID("Pistol", projectile.pistolIdentity());
        var ranks = new CompoundTag();
        for (var entry : entries(stack)) ranks.putInt(entry.type().toString(), entry.rank());
        snapshot.put("Ranks", ranks);
        projectile.getPersistentData().put(SHOT_DATA, snapshot);
    }

    private static Shot shot(DamageSource source, LivingEntity target) {
        if (!(source.getDirectEntity() instanceof FlintlockShot projectile) || projectile.level().isClientSide
            || !projectile.trainingShot() || !(source.getEntity() instanceof ServerPlayer player)
            || projectile.getOwner() != player || !PassiveSkillEffects.eligible(player) || !eligible(target, player)) return null;
        var snapshot = projectile.getPersistentData().getCompound(SHOT_DATA);
        if (!snapshot.hasUUID("Shooter") || !player.getUUID().equals(snapshot.getUUID("Shooter"))
            || !snapshot.hasUUID("Pistol") || !snapshot.getUUID("Pistol").equals(projectile.pistolIdentity())) return null;
        return new Shot(projectile, player, snapshot);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void incoming(LivingIncomingDamageEvent event) {
        float amount = event.getAmount();
        if (!Float.isFinite(amount) || amount <= 0) return;
        var shot = shot(event.getSource(), event.getEntity());
        if (shot == null) return;
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()).toString();
        int rank = Math.clamp(shot.snapshot().getCompound("Ranks").getInt(type), 0, MAX_RANK);
        event.setAmount(amount * (1 + rank * PERCENT_PER_RANK / 100f));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void damaged(LivingDamageEvent.Post event) {
        if (!(Float.isFinite(event.getNewDamage()) && event.getNewDamage() > 0
            || event.getReduction(DamageContainer.Reduction.ABSORPTION) > 0)) return;
        var shot = shot(event.getSource(), event.getEntity());
        if (shot == null) return;
        var hits = shot.snapshot().getCompound("Hits");
        if (hits.getAllKeys().size() >= MAX_SHOT_TARGETS) return;
        hits.putBoolean(event.getEntity().getUUID().toString(), true);
        shot.snapshot().put("Hits", hits);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void killed(LivingDeathEvent event) {
        var shot = shot(event.getSource(), event.getEntity());
        if (shot != null) PENDING_KILLS.put(event.getEntity(), new PendingKill(shot, event));
    }

    /** Confirm after all death listeners, including later LOWEST listeners and native resurrection, finish. */
    @SubscribeEvent
    public static void finishKills(ServerTickEvent.Post event) {
        var pending = List.copyOf(PENDING_KILLS.values());
        PENDING_KILLS.clear();
        for (var kill : pending) {
            var target = kill.event().getEntity();
            var shot = kill.shot();
            String victim = target.getUUID().toString();
            if (kill.event().isCanceled() || target.getHealth() > 0 || !target.isDeadOrDying()
                || !PassiveSkillEffects.eligible(shot.player()) || !eligible(target, shot.player())
                || !shot.snapshot().getCompound("Hits").getBoolean(victim)
                || target.getPersistentData().getBoolean(KILL_CREDIT)) continue;
            var credited = shot.snapshot().getCompound("Credited");
            if (credited.getBoolean(victim) || credited.getAllKeys().size() >= MAX_SHOT_TARGETS) continue;
            var stack = weapon(shot.player(), shot.snapshot().getUUID("Pistol"));
            int before = rank(stack, target.getType());
            if (!recordKill(stack, target.getType())) continue;
            target.getPersistentData().putBoolean(KILL_CREDIT, true);
            credited.putBoolean(victim, true);
            shot.snapshot().put("Credited", credited);
            int after = rank(stack, target.getType());
            if (after > before) shot.player().sendSystemMessage(Component.translatable("pistol.coppermine.slaying.level_up",
                stack.getHoverName(), target.getType().getDescription(), after, MAX_RANK, after * PERCENT_PER_RANK)
                .withStyle(ChatFormatting.GOLD));
            FlintlockPistol.sync(shot.player());
        }
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { PENDING_KILLS.clear(); }

    private static Component entryLine(Entry entry, boolean detailed) {
        int rank = entry.rank();
        if (!detailed) return Component.translatable("pistol.coppermine.slaying.entry", entry.label(), rank, MAX_RANK,
            rank * PERCENT_PER_RANK).withStyle(ChatFormatting.DARK_AQUA);
        return Component.translatable(rank == MAX_RANK ? "pistol.coppermine.slaying.mastered" : "pistol.coppermine.slaying.progress",
            entry.label(), rank, MAX_RANK, rank * PERCENT_PER_RANK, entry.kills(), threshold(rank + 1))
            .withStyle(ChatFormatting.DARK_AQUA);
    }

    public static void tooltip(ItemStack stack, List<Component> lines, boolean detailed) {
        var entries = entries(stack);
        lines.add(Component.translatable("pistol.coppermine.slaying.heading", entries.size()).withStyle(ChatFormatting.GOLD));
        if (entries.isEmpty()) lines.add(Component.translatable("pistol.coppermine.slaying.first").withStyle(ChatFormatting.GRAY));
        else for (var entry : entries.subList(0, Math.min(detailed ? 6 : 3, entries.size()))) lines.add(entryLine(entry, detailed));
        lines.add(Component.translatable(detailed ? "pistol.coppermine.slaying.rules" : "pistol.coppermine.slaying.expand")
            .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("pistol.coppermine.slaying.inspect").withStyle(ChatFormatting.GRAY));
    }

    private static int ledger(ServerPlayer player, int page) {
        var stack = player.getMainHandItem();
        if (!FlintlockPistol.is(stack)) stack = player.getOffhandItem();
        if (!FlintlockPistol.is(stack)) {
            player.sendSystemMessage(Component.translatable("pistol.coppermine.slaying.hold").withStyle(ChatFormatting.RED));
            return 0;
        }
        var entries = entries(stack);
        int pages = Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.clamp(page, 1, pages);
        player.sendSystemMessage(Component.translatable("pistol.coppermine.slaying.ledger", stack.getHoverName(), current, pages)
            .withStyle(ChatFormatting.GOLD));
        if (entries.isEmpty()) player.sendSystemMessage(Component.translatable("pistol.coppermine.slaying.first"));
        for (var entry : entries.subList((current - 1) * PAGE_SIZE, Math.min(current * PAGE_SIZE, entries.size())))
            player.sendSystemMessage(entryLine(entry, true));
        player.sendSystemMessage(Component.translatable("pistol.coppermine.slaying.rules").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.translatable("pistol.coppermine.slaying.skills")
            .withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine skills marksmanship"))));
        if (current > 1) player.sendSystemMessage(pageLink(current - 1));
        if (current < pages) player.sendSystemMessage(pageLink(current + 1));
        return entries.size();
    }

    private static Component pageLink(int page) {
        return Component.translatable("pistol.coppermine.slaying.page", page).withStyle(style -> style
            .withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine pistol " + page)));
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("pistol")
            .executes(context -> ledger(context.getSource().getPlayerOrException(), 1))
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                .executes(context -> ledger(context.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(context, "page"))))));
    }
}
