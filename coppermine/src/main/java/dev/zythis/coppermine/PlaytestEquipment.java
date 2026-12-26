package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** A testing allowance, recorded per player in this save, rather than a repeatable survival reward. */
public final class PlaytestEquipment {
    private static final String DELIVERED = "PlaytestEquipmentV1";
    private static final String NOTICE = "PlaytestEquipmentWaiting";
    private static final List<EquipmentSlot> ARMOR = List.of(
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final int PIECES = 5;
    private static final int ALL = (1 << PIECES) - 1;

    private PlaytestEquipment() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlaytestEquipment::login);
        NeoForge.EVENT_BUS.addListener(PlaytestEquipment::respawn);
        NeoForge.EVENT_BUS.addListener(PlaytestEquipment::cloned);
        NeoForge.EVENT_BUS.addListener(PlaytestEquipment::tick);
    }

    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && online(player)) deliver(player);
    }

    static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && online(player)) deliver(player);
    }

    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 40 == 0 && online(player)) deliver(player);
    }

    private static boolean online(ServerPlayer player) {
        return player.server.getPlayerList().getPlayer(player.getUUID()) == player;
    }

    /** Copy only this allowance's receipt; both death and End-return clones must keep it. */
    static void cloned(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer original)
                || !(event.getEntity() instanceof ServerPlayer player)) return;
        var previous = Copperline.data(original);
        if (!previous.contains(DELIVERED, Tag.TAG_INT)) return;
        var next = Copperline.data(player);
        next.putInt(DELIVERED, (previous.getInt(DELIVERED) | next.getInt(DELIVERED)) & ALL);
        if (previous.getBoolean(NOTICE)) next.putBoolean(NOTICE, true);
    }

    static boolean complete(ServerPlayer player) {
        return (Copperline.data(player).getInt(DELIVERED) & ALL) == ALL;
    }

    /**
     * Deliver only outstanding pieces. A full inventory leaves them pending, with no item entity,
     * crafting event, skill credit or XP award. The receipt and inventory save with the same player.
     */
    static int deliver(ServerPlayer player) {
        if (!CopperlineConfig.playtestEquipmentKit() || player instanceof FakePlayer
                || player.isSpectator() || !player.isAlive() || FoldGallery.inside(player)) return 0;
        var data = Copperline.data(player);
        int delivered = data.getInt(DELIVERED) & ALL;
        if (delivered == ALL) return 0;
        int issued = 0;
        for (int piece = 0; piece < PIECES; piece++) {
            int bit = 1 << piece;
            if ((delivered & bit) != 0) continue;
            if (!place(player, piece, piece(piece))) continue;
            delivered |= bit;
            // Commit each actual delivery; a later blocked piece must not reissue earlier pieces.
            data.putInt(DELIVERED, delivered);
            issued++;
        }
        if (issued > 0) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
        }
        if (delivered == ALL) {
            data.remove(NOTICE);
            Copperline.say(player, "Playtest equipment delivered: Clockwork armor and a Work Belt with 27 storage groups. Existing equipment was kept; spare pieces are in your inventory.");
        } else if (!data.getBoolean(NOTICE)) {
            data.putBoolean(NOTICE, true);
            Copperline.say(player, "Your remaining playtest equipment is waiting for space. Clear an inventory slot and it will be delivered automatically.");
        }
        return issued;
    }

    private static ItemStack piece(int piece) {
        return switch (piece) {
            case 0 -> new ItemStack(EquipmentContent.HELMET.get());
            case 1 -> new ItemStack(EquipmentContent.CHEST.get());
            case 2 -> new ItemStack(EquipmentContent.LEGS.get());
            case 3 -> new ItemStack(EquipmentContent.BOOTS.get());
            case 4 -> starterBelt();
            default -> throw new IllegalArgumentException("Unknown playtest equipment piece " + piece);
        };
    }

    private static ItemStack starterBelt() {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.identify(belt);
        return belt;
    }

    private static boolean place(ServerPlayer player, int piece, ItemStack stack) {
        if (piece < ARMOR.size()) {
            var slot = ARMOR.get(piece);
            if (player.getItemBySlot(slot).isEmpty()) {
                player.setItemSlot(slot, stack);
                return true;
            }
        } else if (BeltContent.equipped(player).isEmpty()) {
            // Do not shadow an existing offhand belt with a new belt in Curios.
            if (ModList.get().isLoaded("curios") && CuriosBelt.equip(player, stack)) return true;
            if (player.getOffhandItem().isEmpty()) {
                player.setItemSlot(EquipmentSlot.OFFHAND, stack);
                return true;
            }
        }
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0) return false;
        // All kit pieces are single, unstackable items. A direct empty-slot insert also avoids
        // Inventory.add's creative overflow path, which can discard a stack and report success.
        player.getInventory().setItem(slot, stack);
        return true;
    }

    /** Resolve this optional API only when Curios is present. */
    private static final class CuriosBelt {
        static boolean equip(ServerPlayer player, ItemStack belt) {
            return top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
                .flatMap(inventory -> inventory.getStacksHandler("belt"))
                .map(handler -> {
                    var stacks = handler.getStacks();
                    return stacks.getSlots() > 0 && stacks.getStackInSlot(0).isEmpty()
                        && stacks.insertItem(0, belt, false).isEmpty();
                }).orElse(false);
        }
    }
}
