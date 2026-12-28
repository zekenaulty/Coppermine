package refinerytrace;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.IntFunction;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload;

/** Disposable client witness. Read decoded objects only and always forward the original packets. */
@Mod(value = "refinerytrace", dist = Dist.CLIENT)
public final class ExitTrace {
    private final ConcurrentLinkedQueue<String> pending = new ConcurrentLinkedQueue<>();
    private Connection observed;
    private String last = "";
    private int frames;
    private int rows;

    public ExitTrace() throws IOException {
        Path dir = Path.of("").toRealPath();
        Path opt = dir.resolve(".refinery-trace");
        if (!dir.endsWith("runs/qa-client-f250s")
                || !Files.isRegularFile(dir.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(opt, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(opt).strip().equals("refinery250")) return;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::join);
        bus.addListener(this::leave);
        bus.addListener(this::frame);
        bus.addListener(this::closing);
        bus.addListener(this::drain);
    }

    private void join(ClientPlayerNetworkEvent.LoggingIn event) {
        var c = event.getConnection();
        if (!(c.getRemoteAddress() instanceof InetSocketAddress address) || address.isUnresolved()
                || !address.getAddress().isLoopbackAddress()
                || !"QA_Conductor".equals(event.getPlayer().getGameProfile().getName())) return;
        var pipeline = c.channel().pipeline();
        var connection = pipeline.context(c);
        if (connection == null) return;
        pipeline.addBefore(connection.name(), "refinerytrace", new Witness());
        observed = c;
        System.out.println("Refinery QA observer ready");
    }

    private void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        observed = null;
        last = "";
    }

    private static String item(ItemStack stack) {
        return stack.isEmpty() ? "-#0" : BuiltInRegistries.ITEM.getKey(stack.getItem()) + "#" + stack.getCount();
    }

    private static String cells(IntFunction<ItemStack> at, ItemStack cursor) {
        return item(at.apply(1)) + " " + item(at.apply(3)) + " " + item(at.apply(36)) + " "
            + item(at.apply(42)) + " " + item(at.apply(75)) + " " + item(cursor);
    }

    private final class Witness extends ChannelDuplexHandler {
        // Keep IDs across Escape, until a later open reuses an ID. Only the channel thread touches this set.
        private final HashSet<Integer> windows = new HashSet<>();

        private void open(long time, int id, MenuType<?> type, boolean bundled) {
            var key = BuiltInRegistries.MENU.getKey(type);
            if ("coppermine:advanced_refinery".equals(String.valueOf(key))) windows.add(id);
            else windows.remove(id);
            pending.add(time + " open " + id + " -1 " + key + " " + bundled);
        }

        private void incoming(Object message, boolean bundled) {
            long time = System.nanoTime();
            if (message instanceof ClientboundBundlePacket bundle) {
                for (var part : bundle.subPackets()) incoming(part, true);
            } else if (message instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof AdvancedOpenScreenPayload payload) {
                open(time, payload.windowId(), payload.menuType(), bundled);
            } else if (message instanceof ClientboundOpenScreenPacket packet) {
                open(time, packet.getContainerId(), packet.getType(), bundled);
            } else if (message instanceof ClientboundContainerSetSlotPacket slot && windows.contains(slot.getContainerId())) {
                pending.add(time + " slot " + slot.getContainerId() + " " + slot.getStateId() + " "
                    + slot.getSlot() + " " + item(slot.getItem()) + " " + bundled);
            } else if (message instanceof ClientboundContainerSetContentPacket all && windows.contains(all.getContainerId())) {
                pending.add(time + " full " + all.getContainerId() + " " + all.getStateId() + " "
                    + cells(all.getItems()::get, all.getCarriedItem()) + " " + bundled);
            }
        }

        @Override public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
            try {
                incoming(message, false);
            } finally {
                ctx.fireChannelRead(message);
            }
        }

        @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
            long time = System.nanoTime();
            try {
                if (message instanceof ServerboundContainerClickPacket click && windows.contains(click.getContainerId())) {
                    pending.add(time + " click " + click.getContainerId() + " " + click.getStateId() + " "
                        + click.getClickType() + " " + click.getSlotNum() + " " + click.getButtonNum() + " "
                        + click.getChangedSlots().size() + " " + item(click.getCarriedItem()));
                } else if (message instanceof ServerboundContainerClosePacket close) {
                    pending.add(time + " close " + close.getContainerId() + " -1");
                } else if (message instanceof ServerboundUseItemOnPacket use) {
                    var pos = use.getHitResult().getBlockPos();
                    pending.add(time + " use -1 -1 " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + use.getHand());
                }
            } finally {
                ctx.write(message, promise);
            }
        }
    }

    private void frame(ScreenEvent.Render.Post event) { snapshot(event, false); }
    private void closing(ScreenEvent.Closing event) { snapshot(event, true); }

    private void snapshot(ScreenEvent event, boolean away) {
        if (observed == null || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)) return;
        var menu = screen.getMenu(); // The player's current menu may already have changed at close.
        if (!"AdvancedRefineryMenu".equals(menu.getClass().getSimpleName())) return;
        long time = System.nanoTime();
        if (!away) frames++;
        String state = menu.containerId + " " + menu.getStateId() + " "
            + cells(i -> menu.getSlot(i).getItem(), menu.getCarried());
        if (away || !state.equals(last)) {
            pending.add(time + (away ? " away " : " frame ") + state + " " + frames);
            last = away ? "" : state;
        }
    }

    // Drain in-world too. Sort the two producers' rows by nanoTime before comparing.
    private void drain(RenderFrameEvent.Post event) {
        for (String line; (line = pending.poll()) != null; ) {
            if (++rows <= 8192) System.out.println("EXIT_OBS " + line);
            else if (rows == 8193) System.out.println("Refinery QA observer row limit reached");
        }
    }
}
