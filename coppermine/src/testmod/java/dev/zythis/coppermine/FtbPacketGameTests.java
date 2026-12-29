package dev.zythis.coppermine;

import dev.architectury.impl.NetworkAggregator;
import dev.architectury.networking.NetworkManager;
import dev.ftb.mods.ftblibrary.net.SyncConfigFromServerPacket;
import dev.ftb.mods.ftblibrary.snbt.SNBTCompoundTag;
import dev.ftb.mods.ftbultimine.net.SendShapePacket;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FtbPacketGameTests {
    @GameTest(template = "test_room", batch = "ftb_packets")
    public static void packetTablesGuardParallelRegistration(GameTestHelper h) {
        // The test server starts with one loader worker. Verify the actual guard deterministically
        // even on a boot where no writer lost an entry. Never mutate the process-wide registries.
        var guarded = Collections.synchronizedMap(new HashMap<>()).getClass();
        for (var table : List.<Map<?, ?>>of(
                NetworkAggregator.C2S_TYPE, NetworkAggregator.S2C_TYPE,
                NetworkAggregator.C2S_RECEIVER, NetworkAggregator.S2C_RECEIVER,
                NetworkAggregator.C2S_CODECS, NetworkAggregator.S2C_CODECS,
                NetworkAggregator.C2S_TRANSFORMERS, NetworkAggregator.S2C_TRANSFORMERS)) {
            h.assertTrue(guarded.isInstance(table), "Unguarded Architectury packet table: " + table.getClass());
        }
        h.assertTrue(NetworkAggregator.S2C_CODECS.keySet().equals(NetworkAggregator.S2C_TRANSFORMERS.keySet()),
                "Outbound codec and transformer registrations diverged");
        h.assertTrue(NetworkAggregator.C2S_CODECS.keySet().equals(NetworkAggregator.C2S_TRANSFORMERS.keySet()),
                "Inbound codec and transformer registrations diverged");
        for (String key : List.of("key_pressed_packet", "mode_changed_packet")) {
            var id = ResourceLocation.fromNamespaceAndPath("ftbultimine", key);
            h.assertTrue(NetworkAggregator.C2S_CODECS.get(id) != null && NetworkAggregator.C2S_RECEIVER.get(id) != null,
                    "Missing Ultimine input registration for " + id);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "ftb_packets")
    public static void loginAndUltiminePreviewReachTheWire(GameTestHelper h) {
        var config = new SNBTCompoundTag();
        config.putInt("max_blocks", 64);
        roundTrip(h, new SyncConfigFromServerPacket("ftbultimine-server", config), SyncConfigFromServerPacket.STREAM_CODEC);
        var middle = new BlockPos(100, 251, 100);
        roundTrip(h, SendShapePacket.adjustShapeAndBlockPos(0, List.of(middle, middle.west(), middle.east())),
                SendShapePacket.STREAM_CODEC);
        roundTrip(h, SendShapePacket.adjustShapeOnly(0), SendShapePacket.STREAM_CODEC);
        h.succeed();
    }

    private static <T extends CustomPacketPayload> void roundTrip(GameTestHelper h, T message,
                                                                  StreamCodec<FriendlyByteBuf, T> decoder) {
        var packets = new ArrayList<Packet<?>>();
        NetworkManager.collectPackets(packets::add, NetworkManager.Side.S2C, message, h.getLevel().registryAccess());
        var id = message.type().id();
        h.assertTrue(packets.size() == 1, "Expected one packet for " + id);
        var payload = ((ClientboundCustomPayloadPacket) packets.getFirst()).payload();
        h.assertTrue(payload.type().id().equals(id), "Changed packet type for " + id);
        var wire = (NetworkAggregator.BufCustomPacketPayload) payload;
        var buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(wire.payload()));
        try {
            h.assertTrue(message.equals(decoder.decode(buffer)) && !buffer.isReadable(), "Lost payload for " + id);
        } finally {
            buffer.release();
        }
    }
}
