package dev.mycraft.copperline;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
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
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Hold, release to seat one paid cartridge, then click separately to fire. The ordinary item-use
 * lifetime owns reload progress; only the loaded round survives interruption, saving or upgrading.
 */
public final class FlintlockPistol extends Item {
    public static final int BASE_DURABILITY = 512;
    public static final int SHOT_ANIMATION_TICKS = 8;
    private static final int USE_DURATION = 72000;
    private static final String ACTION_DATA = "FlintlockAction";

    public FlintlockPistol() {
        super(new Item.Properties().stacksTo(1).durability(BASE_DURABILITY)
            .component(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY));
    }

    public static boolean is(ItemStack stack) { return stack.getItem() instanceof FlintlockPistol; }

    public static boolean loaded(ItemStack stack) {
        if (!is(stack)) return false;
        var chamber = stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).getItems();
        return chamber.size() == 1 && chamber.getFirst().is(FlintlockContent.CARTRIDGE.get())
            && chamber.getFirst().getCount() == 1;
    }

    public static boolean broken(ItemStack stack) {
        return is(stack) && stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage() - 1;
    }

    public static int reloadTicks(ItemStack stack) { return Math.clamp(PistolProgression.reloadTicks(stack), 32, 50); }

    public static long lastFiredAt(ItemStack stack) {
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompound(ACTION_DATA);
        return data.contains("LastFiredAt", 4) ? data.getLong("LastFiredAt") : -1;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!is(stack) || !player.isAlive() || player.isSpectator() || player.isUsingItem()
                || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (broken(stack)) {
            message(player, "message.mycraft.flintlock.worn");
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide) {
            PistolProgression.identify(stack);
            PistolProgression.refresh(stack);
        }
        if (loaded(stack)) {
            if (!level.isClientSide && (!(player instanceof ServerPlayer server) || !fire(server, hand, stack)))
                return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.consume(stack);
        }
        if (cartridge(player, false).isEmpty()) {
            message(player, "message.mycraft.flintlock.no_ammunition");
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
                || !player.isAlive() || player.isSpectator() || broken(stack) || loaded(stack)) return;
        int elapsed = USE_DURATION - remaining;
        int duration = reloadTicks(stack);
        if (elapsed == 1 || elapsed == duration / 2)
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_START,
                SoundSource.PLAYERS, .45f, elapsed == 1 ? .85f : 1.15f);
        if (elapsed == duration) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
                SoundSource.PLAYERS, .4f, 1.4f);
            message(player, "message.mycraft.flintlock.ready");
        }
    }

    @Override public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (!(level instanceof ServerLevel) || !(user instanceof ServerPlayer player) || player.getUseItem() != stack
                || !player.isAlive() || player.isSpectator() || broken(stack) || loaded(stack)
                || player.getItemInHand(player.getUsedItemHand()) != stack
                || USE_DURATION - remaining < reloadTicks(stack) || player.getTicksUsingItem() < reloadTicks(stack)) return;
        var paid = cartridge(player, true);
        if (paid.isEmpty()) {
            message(player, "message.mycraft.flintlock.no_ammunition");
            return;
        }
        stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(paid));
        PistolProgression.identify(stack);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_LOADING_END,
            SoundSource.PLAYERS, .6f, 1.1f);
        message(player, "message.mycraft.flintlock.loaded");
        sync(player);
    }

    /** A rejected entity spawn leaves the paid chamber and durability untouched. */
    private boolean fire(ServerPlayer player, InteractionHand hand, ItemStack stack) {
        if (player.getItemInHand(hand) != stack || player.isSpectator() || !player.isAlive()
                || player.getCooldowns().isOnCooldown(this) || broken(stack) || !loaded(stack)) return false;
        var level = player.serverLevel();
        var shot = new FlintlockShot(level, player, stack);
        shot.shootFromRotation(player, player.getXRot(), player.getYRot(), 0, FlintlockShot.SPEED,
            Math.clamp(PistolProgression.inaccuracy(stack), .5f, 1.8f));
        if (!level.addFreshEntity(shot)) return false;
        stack.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag action = tag.getCompound(ACTION_DATA);
            action.putLong("LastFiredAt", level.getGameTime());
            tag.put(ACTION_DATA, action);
        });
        stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(this, SHOT_ANIMATION_TICKS);
        player.awardStat(Stats.ITEM_USED.get(this));
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIREWORK_ROCKET_BLAST,
            SoundSource.PLAYERS, .9f, 1.65f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.IRON_TRAPDOOR_CLOSE,
            SoundSource.PLAYERS, .35f, 1.3f);
        // Keep the cosmetic flash beside the held barrel, even when aiming straight up or down.
        var arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        double side = arm == HumanoidArm.RIGHT ? .32 : -.32;
        double yaw = Math.toRadians(player.getYRot());
        var muzzle = player.getEyePosition().add(player.getLookAngle().scale(.9))
            .add(-Math.cos(yaw) * side, -.24, -Math.sin(yaw) * side);
        level.sendParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 7, .055, .055, .055, .025);
        level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, .015, .015, .015, .005);
        level.gameEvent(player, GameEvent.PROJECTILE_SHOOT, player.position());
        message(player, broken(stack) ? "message.mycraft.flintlock.worn" : "message.mycraft.flintlock.unloaded");
        sync(player);
        return true;
    }

    /** Preview reads no stock. Completion debits one real source, with the worn belt taking priority. */
    static ItemStack cartridge(Player player, boolean consume) {
        boolean spend = consume && !player.getAbilities().instabuild;
        var belt = BeltContent.equipped(player);
        if (!belt.isEmpty()) {
            var data = BeltContent.read(belt);
            var stock = BeltContent.storage(data, player.registryAccess());
            for (int slot = 0; slot < stock.size(); slot++) {
                var candidate = stock.preview(slot);
                if (!candidate.is(FlintlockContent.CARTRIDGE.get())) continue;
                var paid = stock.withdraw(slot, 1, !spend);
                if (paid.isEmpty()) continue;
                if (spend) BeltContent.saveStorage(belt, data, stock, player.registryAccess());
                return paid;
            }
        }
        var offhand = player.getOffhandItem();
        if (offhand.is(FlintlockContent.CARTRIDGE.get())) return spend ? offhand.split(1) : offhand.copyWithCount(1);
        for (var candidate : player.getInventory().items)
            if (candidate.is(FlintlockContent.CARTRIDGE.get())) return spend ? candidate.split(1) : candidate.copyWithCount(1);
        return player.getAbilities().instabuild ? new ItemStack(FlintlockContent.CARTRIDGE.get()) : ItemStack.EMPTY;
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

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.isClientSide || (level.getGameTime() + slot) % 40 != 0) return;
        PistolProgression.identify(stack);
        PistolProgression.refresh(stack);
    }

    @Override public void onCraftedBy(ItemStack stack, Level level, Player player) {
        if (level.isClientSide) return;
        PistolProgression.identify(stack);
        PistolProgression.refresh(stack);
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return 10; }

    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return material.is(Items.COPPER_INGOT); }

    @Override public boolean shouldCauseReequipAnimation(ItemStack previous, ItemStack next, boolean slotChanged) {
        return slotChanged || !is(next) || !Objects.equals(PistolProgression.id(previous), PistolProgression.id(next));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(broken(stack) ? "item.mycraft.flintlock_pistol.worn"
            : loaded(stack) ? "item.mycraft.flintlock_pistol.loaded" : "item.mycraft.flintlock_pistol.unloaded")
            .withStyle(broken(stack) ? ChatFormatting.RED : loaded(stack) ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mycraft.flintlock_pistol.controls").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mycraft.flintlock_pistol.stats",
            String.format(Locale.ROOT, "%.1f", PistolProgression.damage(stack)),
            String.format(Locale.ROOT, "%.2f", reloadTicks(stack) / 20.0)).withStyle(ChatFormatting.GRAY));
        PistolProgression.tooltip(stack, lines);
    }
}
