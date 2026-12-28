package qa.pickup.mixin;

import dev.zythis.coppermine.ProjectTableMenu;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Test-only comparison in the isolated two-player fixture. No production registration. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class PickupTrial {
    @Shadow public ServerPlayer player;

    @Unique
    private static String pickup775$key(ItemStack stack) {
        if (stack == null) return "absent";
        if (stack.isEmpty()) return "empty";
        if (!stack.is(Items.SAND)) return "other";
        var tag = stack.get(DataComponents.CUSTOM_DATA);
        return stack.getHoverName().getString() + "/" + (tag == null ? 0 : tag.copyTag().getInt("Case"))
            + "/" + stack.getCount();
    }

    @Inject(method = "handleContainerClick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;suppressRemoteUpdates()V"), cancellable = true)
    private void pickup775$trial(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (!qa.pickup.Fixture.active() || !(player.containerMenu instanceof ProjectTableMenu menu)
                || packet.getSlotNum() != 108 || packet.getClickType() != ClickType.PICKUP
                || packet.getButtonNum() < 0 || packet.getButtonNum() > 1
                || menu.slots.size() <= 108 || menu.beltWorkshop() || !ProjectTableMenu.isDrawerSlot(menu.getSlot(108))) return;
        String name = player.getGameProfile().getName();
        boolean a = name.equals("QA_Conductor");
        if (!a && !name.equals("QA_CopperPeer")) return;
        var cell = menu.getSlot(108);
        var actual = cell.getItem();
        var prediction = packet.getCarriedItem();
        boolean test = a && menu.getCarried().isEmpty() && cell.isActive() && cell.mayPickup(player);
        boolean veto = test && (actual.isEmpty() || prediction.isEmpty()
            || !ItemStack.isSameItemSameComponents(actual, prediction));
        boolean refuse = veto && Files.isRegularFile(Path.of(".pickup775-veto"), LinkOption.NOFOLLOW_LINKS);
        System.out.println("PICKUP775 " + (a ? "A" : "B") + " " + player.serverLevel().getGameTime()
            + " menu=" + packet.getContainerId() + " slot=" + packet.getSlotNum() + " button=" + packet.getButtonNum()
            + " packet=" + packet.getStateId() + " server=" + menu.getStateId() + " active=" + cell.isActive()
            + " source=" + pickup775$key(actual) + " cursor=" + pickup775$key(menu.getCarried())
            + " predicted=" + pickup775$key(prediction) + " changes=" + packet.getChangedSlots().size()
            + " projectedSlot=" + pickup775$key(packet.getChangedSlots().get(108))
            + " decision=" + (!test ? "observe" : refuse ? "refuse" : veto ? "baseline" : "continue"));
        if (refuse) {
            // Only the fixture's simple, empty-cursor pickups. There is no drag in this experiment.
            menu.broadcastFullState();
            ci.cancel();
        }
    }
}
