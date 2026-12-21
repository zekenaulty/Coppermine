package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** Personal, deliberate field actions. No periodic item search, chunk tickets or moving markers. */
@EventBusSubscriber(modid = "coppermine")
final class GeneralUtility {
    private GeneralUtility() {}

    private static final int LIMIT = 32, HARVEST_TICKS = 600, TOSS_TICKS = 6000;
    private static final String TOSS = "GeneralLastToss", MARK = "GeneralWayback";
    private static final Map<ServerPlayer, Harvest> HARVESTS = new WeakHashMap<>();

    // Keep neither the player nor a reference to a level, chunk or entity in the value.
    private record Drop(UUID id, ResourceKey<Level> dimension, long time, ItemStack original, WeakReference<ItemStack> identity) {}
    private static final class Harvest {
        final ArrayDeque<Drop> drops = new ArrayDeque<>();
        long ready;
    }

    @SubscribeEvent
    static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND)
            .then(Commands.literal("gather").executes(c -> gather(c.getSource().getPlayerOrException())))
            .then(Commands.literal("trail")
                .executes(c -> bearing(c.getSource().getPlayerOrException(), false))
                .then(Commands.literal("mark").executes(c -> mark(c.getSource().getPlayerOrException())))
                .then(Commands.literal("back").executes(c -> bearing(c.getSource().getPlayerOrException(), true)))));
    }

    private static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("message.coppermine.general." + key, fallback, args);
    }

    private static int deny(ServerPlayer player, Component message) {
        player.sendSystemMessage(message);
        return 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void harvest(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || event.getBlockEntity() != null
            || !PassiveSkillEffects.eligible(player) || SkillTrees.value(player, "general_gather") <= 0) return;
        for (var entity : event.getDrops()) {
            var item = entity.getItem();
            if (!item.isStackable() || !BeltContent.fits(item)) continue;
            var drops = HARVESTS.computeIfAbsent(player, ignored -> new Harvest()).drops;
            if (drops.size() == LIMIT) drops.removeFirst();
            drops.addLast(new Drop(entity.getUUID(), event.getLevel().dimension(), event.getLevel().getGameTime(), item.copy(), new WeakReference<>(item)));
        }
    }

    private static int gather(ServerPlayer player) {
        int rank = (int)SkillTrees.value(player, "general_gather");
        if (!PassiveSkillEffects.eligible(player) || rank <= 0)
            return deny(player, text("gather_locked", "Learn and enable Gather in General to collect your harvest."));
        var harvest = HARVESTS.get(player);
        var level = player.serverLevel();
        long now = level.getGameTime();
        if (harvest == null) return deny(player, nothing());
        if (now < harvest.ready) return 0;
        harvest.ready = now + 10;
        var belt = BeltContent.equipped(player);
        var settings = belt.isEmpty() ? new CompoundTag() : BeltContent.read(belt);
        if (BeltContent.tier(settings) > 0 && settings.getBoolean("Pickup"))
            return deny(player, text("gather_magnet", "Switch off belt magnet pickup before using Gather."));
        boolean familiar = SkillTrees.value(player, "general_familiar") > 0;
        var stock = familiar && BeltContent.pages(settings) > 0 ? BeltContent.storage(settings, player.registryAccess()) : null;
        int radius = 1 + rank;
        int moved = 0;
        // Item pickup callbacks can themselves change the world. Visit a bounded snapshot only.
        for (var source : List.copyOf(harvest.drops)) {
            if (source.dimension() != level.dimension() || now < source.time() || now - source.time() >= HARVEST_TICKS
                || !(level.getEntity(source.id()) instanceof ItemEntity item) || !item.isAlive()
                || item.hasPickUpDelay() || item.distanceToSqr(player) > radius * radius
                || item.getTarget() != null && !item.getTarget().equals(player.getUUID())
                || item.getOwner() != null && item.getOwner() != player) continue;
            var stack = item.getItem();
            // A merge may keep the larger entity UUID and restore its old count after a partial pickup.
            // The native merge replaces the stack. Discard that record even if the contents match.
            if (source.identity().get() != stack || !ItemStack.matches(source.original(), stack)) {
                harvest.drops.remove(source);
                continue;
            }
            if (!BeltContent.accepts(settings, stack)
                || familiar && !player.getInventory().contains(stack) && (stock == null || stock.exactCount(stack) == 0)
                || !reachable(player, item)) continue;
            int before = stack.getCount();
            item.playerTouch(player); // Native pre/post hooks, reservations, partial inventory acceptance and statistics.
            int accepted = item.isRemoved() ? before : Math.max(0, before - item.getItem().getCount());
            if (accepted > 0) harvest.drops.remove(source);
            moved += accepted;
        }
        if (moved == 0) return deny(player, nothing());
        player.sendSystemMessage(text("gathered", "Gathered %s items into your inventory.", moved));
        return moved;
    }

    private static Component nothing() {
        return text("gather_empty", "No recent personal harvest fits. Check reach, inventory room and filters.");
    }

    private static boolean reachable(ServerPlayer player, ItemEntity item) {
        var level = player.serverLevel();
        var from = player.blockPosition();
        var to = item.blockPosition();
        return !HubContent.guarded(player, level)
            && level.hasChunksAt(Math.min(from.getX(), to.getX()), Math.min(from.getZ(), to.getZ()),
                Math.max(from.getX(), to.getX()), Math.max(from.getZ(), to.getZ()))
            && Copperline.canUse(player, to, InteractionHand.MAIN_HAND)
            && level.clip(new ClipContext(player.getEyePosition(), item.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void tossed(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && PassiveSkillEffects.eligible(player)
            && SkillTrees.value(player, "general_trail") > 0 && !event.getEntity().getItem().isEmpty())
            remember(player, TOSS);
    }

    private static void remember(ServerPlayer player, String key) {
        // Save only where the player stood. Never follow a thrown item, container or subsequent holder.
        var point = new CompoundTag();
        point.putLong("Position", player.blockPosition().asLong());
        point.putString("World", player.level().dimension().location().toString());
        point.putLong("Time", player.server.overworld().getGameTime());
        Copperline.data(player).put(key, point);
    }

    private static int mark(ServerPlayer player) {
        if (!PassiveSkillEffects.eligible(player) || SkillTrees.value(player, "general_wayback") <= 0)
            return deny(player, waybackLocked());
        remember(player, MARK);
        player.sendSystemMessage(text("marked", "Saved %s. Use /coppermine trail back for a bearing.",
            Copperline.coords(player.blockPosition())));
        return 1;
    }

    private static Component waybackLocked() {
        return text("wayback_locked", "Learn and enable Wayback in General to save a return point.");
    }

    private static int bearing(ServerPlayer player, boolean back) {
        if (!PassiveSkillEffects.eligible(player) || SkillTrees.value(player, back ? "general_wayback" : "general_trail") <= 0)
            return deny(player, back ? waybackLocked() : text("trail_locked", "Learn and enable Trail in General to remember a toss."));
        var point = Copperline.data(player).getCompound(back ? MARK : TOSS);
        long age = player.server.overworld().getGameTime() - point.getLong("Time");
        if (!point.contains("Position", 4) || !back && (age < 0 || age >= TOSS_TICKS))
            return deny(player, back ? text("no_mark", "Save this spot with /coppermine trail mark first.")
                : text("no_trail", "No personal item toss in the last five minutes."));
        if (!player.level().dimension().location().toString().equals(point.getString("World")))
            return deny(player, text("elsewhere", "Return to %s for that bearing.", point.getString("World")));
        var there = BlockPos.of(point.getLong("Position"));
        var delta = there.subtract(player.blockPosition());
        var label = back ? text("mark", "Return point") : text("toss", "Last toss point");
        player.sendSystemMessage(text("bearing", "%s · %s blocks %s · ΔY %s · %s", label,
            Math.round(Math.hypot(delta.getX(), delta.getZ())), compass(delta), delta.getY(), Copperline.coords(there)));
        return 1;
    }

    static String compass(BlockPos delta) {
        if (delta.getX() == 0 && delta.getZ() == 0) return "—";
        int eighths = (int)Math.round(Math.atan2(delta.getX(), -delta.getZ()) * 4 / Math.PI);
        return switch (Math.floorMod(eighths, 8)) {
            case 0 -> "N"; case 1 -> "NE"; case 2 -> "E"; case 3 -> "SE";
            case 4 -> "S"; case 5 -> "SW"; case 6 -> "W"; default -> "NW";
        };
    }
}
