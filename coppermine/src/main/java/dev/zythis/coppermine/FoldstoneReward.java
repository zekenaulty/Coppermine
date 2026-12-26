package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** The team can see the find together. Each surveyor earns Ada's parcel on their own first delivered grain. */
@EventBusSubscriber(modid = "coppermine")
public final class FoldstoneReward {
    private static final String PARCEL = "FoldstoneCopper";
    private static final byte WAITING = 1, PAID = 2;

    private FoldstoneReward() {}

    /** Only the first hand-sift receipt calls this. Advancements, quest claims and item pickups never issue parcels. */
    static void earned(ServerPlayer player) {
        var data = Copperline.data(player);
        if (!FoldstoneContent.discovered(player) || data.contains(PARCEL)) return;
        data.putByte(PARCEL, WAITING);
        if (!deliver(player))
            player.sendSystemMessage(Component.translatable("message.coppermine.foldstone.waiting"));
    }

    @SubscribeEvent
    public static void retry(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 40 == 0) deliver(player);
    }

    static boolean deliver(ServerPlayer player) {
        var data = Copperline.data(player);
        if (data.getByte(PARCEL) != WAITING || !FoldstoneContent.discovered(player)
                || !player.isAlive() || player.isCreative() || player.isSpectator() || player instanceof FakePlayer
                || FoldGallery.inside(player) || ProvingGround.inside(player) || MonsterArena.inside(player)) return false;

        // Reserve before inventory callbacks. The normal belt-first parcel helper refuses the entire stack on overflow.
        data.putByte(PARCEL, PAID);
        if (!RewardDelivery.giveToBackpack(player, new ItemStack(AllItems.COPPER_NUGGET.get(), 4))) {
            data.putByte(PARCEL, WAITING);
            return false;
        }
        player.sendSystemMessage(Component.translatable("message.coppermine.foldstone.copper"));
        return true;
    }
}
