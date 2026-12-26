package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** One chance per paid physical chamber, owned by the shooter at discharge. */
@EventBusSubscriber(modid = "coppermine")
final class CartridgeConservation {
    private static final String RECEIPTS = "PaidCartridges";
    private static final String PENDING = "SavedCartridges";

    private CartridgeConservation() {}

    private static boolean eligible(ServerPlayer player) {
        return PassiveSkillEffects.eligible(player) && !player.getAbilities().instabuild;
    }

    private static boolean physical(ItemStack stack) {
        var kind = FlintlockRound.of(stack);
        return kind != null && kind.carried() && stack.getCount() == 1;
    }

    /** Keep the native projectile pristine. Old, free and unrecognized loads have an empty receipt. */
    private static ListTag receipts(ItemStack gun, int size) {
        var saved = gun.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag()
            .getList(RECEIPTS, Tag.TAG_COMPOUND);
        if (saved.size() == size) return saved;
        var unknown = new ListTag();
        for (int i = 0; i < size; i++) unknown.add(new CompoundTag());
        return unknown;
    }

    private static void update(ItemStack gun, List<ItemStack> rounds, ListTag paid) {
        gun.set(DataComponents.CHARGED_PROJECTILES, rounds.isEmpty() ? ChargedProjectiles.EMPTY : ChargedProjectiles.of(rounds));
        CustomData.update(DataComponents.CUSTOM_DATA, gun, root -> {
            if (paid.isEmpty()) root.remove(RECEIPTS);
            else root.put(RECEIPTS, paid);
        });
    }

    /** The only seating path for manual and automatic loads. A preview cannot create a receipt. */
    static boolean load(ServerPlayer player, ItemStack gun) {
        if (!FlintlockPistol.is(gun) || FlintlockPistol.full(gun) || FlintlockPistol.broken(gun)) return false;
        var rounds = new ArrayList<>(FlintlockPistol.chamber(gun));
        if (!rounds.isEmpty() && !FlintlockPistol.loaded(gun)) return false;
        var round = FlintlockPistol.nextRound(player, gun, true);
        if (round.isEmpty()) return false;
        var paid = receipts(gun, rounds.size());
        paid.add(eligible(player) && physical(round) ? round.save(player.registryAccess()) : new CompoundTag());
        rounds.add(round.copyWithCount(1));
        update(gun, rounds, paid);
        return true;
    }

    static boolean saves(RandomSource random, double chance) {
        return chance > 0 && random.nextDouble() < chance;
    }

    /** Retire only the accepted prefix before any inventory callbacks. Misses and multi-target hits cost one alike. */
    static void discharge(ServerPlayer shooter, ItemStack gun, int fired, double chance) {
        var rounds = FlintlockPistol.chamber(gun);
        if (fired <= 0 || fired > rounds.size()) return;
        var paid = receipts(gun, rounds.size());
        var retained = new ListTag();
        for (int i = fired; i < rounds.size(); i++) retained.add(paid.get(i));
        update(gun, rounds.subList(fired, rounds.size()), retained);
        if (chance <= 0 || !eligible(shooter)) return;
        for (int i = 0; i < fired; i++) {
            var round = rounds.get(i);
            if (!physical(round) || !paid.getCompound(i).equals(round.save(shooter.registryAccess()))) continue;
            if (saves(shooter.getRandom(), chance) && !deliver(shooter, round)) {
                var data = Copperline.data(shooter);
                var waiting = data.getList(PENDING, Tag.TAG_COMPOUND);
                waiting.add(paid.get(i));
                data.put(PENDING, waiting);
            }
        }
    }

    /** Each entry has exactly one item, so insertion either succeeds completely or leaves it untouched. */
    private static boolean deliver(ServerPlayer player, ItemStack round) {
        if (player.getInventory().add(round.copy())) return true;
        if (player.containerMenu != player.inventoryMenu) return false;
        var belt = BeltContent.equipped(player);
        if (belt.isEmpty()) return false;
        var data = BeltContent.read(belt);
        if (BeltContent.pages(data) == 0 || !BeltContent.accepts(data, round)) return false;
        var stock = BeltContent.storage(data, player.registryAccess());
        if (!BeltContent.insert(stock, round).isEmpty()) return false;
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        return true;
    }

    static boolean waiting(ServerPlayer player) {
        return Copperline.data(player).contains(PENDING, Tag.TAG_LIST);
    }

    /** Tied to the player across death, disconnects and weapon handoff. Never roll again on a retry. */
    static void retry(ServerPlayer player) {
        if (!eligible(player) || FoldGallery.inside(player)) return;
        var data = Copperline.data(player);
        var waiting = data.getList(PENDING, Tag.TAG_COMPOUND);
        if (waiting.isEmpty()) return;
        var round = ItemStack.parseOptional(player.registryAccess(), waiting.getCompound(0));
        if (physical(round) && !deliver(player, round)) {
            // One attempt per interval. A filtered cartridge must not block later acceptable rounds.
            if (waiting.size() > 1) waiting.add(waiting.remove(0));
            return;
        }
        waiting.remove(0);
        if (waiting.isEmpty()) data.remove(PENDING);
        FlintlockPistol.sync(player);
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 10 == 0 && waiting(player))
            retry(player);
    }
}
