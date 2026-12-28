package refinerytrace;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Optional witness for this one local QA client. Never installed on the server or in the product. */
@Mod(value = "refinerytrace", dist = Dist.CLIENT)
public final class RefineryTrace {
    private final ConcurrentLinkedQueue<String> pending = new ConcurrentLinkedQueue<>();
    private volatile int active;
    private String last = "";
    private int frames;
    private int rows;

    public RefineryTrace() throws IOException {
        Path dir = Path.of("").toRealPath();
        Path opt = dir.resolve(".refinery-trace");
        if (!dir.endsWith("runs/qa-client-f250r")
                || !Files.isRegularFile(dir.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(opt, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(opt).strip().equals("refinery250")) return;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::join);
        bus.addListener(this::frame);
    }

    private void join(ClientPlayerNetworkEvent.LoggingIn event) {
        var c = event.getConnection();
        if (!(c.getRemoteAddress() instanceof InetSocketAddress address) || address.isUnresolved()
                || !address.getAddress().isLoopbackAddress()
                || !"QA_Conductor".equals(event.getPlayer().getGameProfile().getName())) return;
        var pipeline = c.channel().pipeline();
        var connection = pipeline.context(c);
        if (connection == null) return;
        pipeline.addBefore(connection.name(), "refinerytrace", new ChannelDuplexHandler() {
            @Override public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
                try {
                    if (active > 0) incoming(message, false);
                } finally {
                    ctx.fireChannelRead(message);
                }
            }

            @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
                try {
                    if (message instanceof ServerboundContainerClickPacket click && active > 0
                            && click.getContainerId() == active) {
                        long time = System.nanoTime();
                        pending.add(time + " click " + click.getContainerId() + " " + click.getStateId() + " "
                            + click.getClickType() + " " + click.getSlotNum() + " " + click.getButtonNum() + " "
                            + click.getChangedSlots().size() + " " + count(click.getCarriedItem()));
                    }
                } finally {
                    ctx.write(message, promise);
                }
            }
        });
        System.out.println("Refinery QA observer ready");
    }

    private static int count(ItemStack stack) {
        return stack.isEmpty() ? 0 : stack.getCount();
    }

    private void incoming(Object message, boolean bundled) {
        if (message instanceof ClientboundBundlePacket bundle) {
            for (var part : bundle.subPackets()) incoming(part, true);
        } else if (message instanceof ClientboundContainerSetSlotPacket slot && slot.getContainerId() == active) {
            long time = System.nanoTime();
            pending.add(time + " slot " + slot.getContainerId() + " " + slot.getStateId()
                + " " + slot.getSlot() + " " + count(slot.getItem()) + " " + bundled);
        } else if (message instanceof ClientboundContainerSetContentPacket all && all.getContainerId() == active) {
            pending.add(System.nanoTime() + " full " + all.getContainerId() + " " + all.getStateId() + " " + bundled);
        }
    }

    private static int cell(AbstractContainerMenu menu, int index) {
        return count(menu.getSlot(index).getItem());
    }

    private void frame(ScreenEvent.Render.Post event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !"AdvancedRefineryMenu".equals(player.containerMenu.getClass().getSimpleName())) {
            active = 0;
            last = "";
            return;
        }
        var menu = player.containerMenu;
        active = menu.containerId;
        long time = System.nanoTime();
        frames++;
        String state = menu.containerId + " " + menu.getStateId() + " " + cell(menu, 1) + " " + cell(menu, 36)
                + " " + cell(menu, 42) + " " + cell(menu, 75) + " " + count(menu.getCarried());
        if (!state.equals(last)) {
            pending.add(time + " frame " + state + " " + frames);
            last = state;
        }
        // Printing happens after the screen draw, away from the network callback.
        for (String line; (line = pending.poll()) != null; ) {
            if (++rows <= 8192) System.out.println("REFINERY_OBS " + line);
        }
    }
}
