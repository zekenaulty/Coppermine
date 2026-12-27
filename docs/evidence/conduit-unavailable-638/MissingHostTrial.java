package dev.zythis.coppermine;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Disposable dedicated QA server only. Delay the client block independently of the menu. */
@EventBusSubscriber(modid = "coppermine")
public final class MissingHostTrial {
    private static final BlockPos AT = new BlockPos(810, 102, 332);

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var command = Commands.literal("missing638").requires(c -> c.hasPermission(4) && c.getEntity() == null);
        for (String step : new String[]{"hide", "restore", "closed"}) {
            command.then(Commands.literal(step).executes(c -> {
                var src = c.getSource();
                var server = src.getServer();
                var level = server.overworld();
                var p = server.getPlayerList().getPlayerByName("QA_Host");
                if (!server.isDedicatedServer() || level.getSeed() != 638145 || server.getPlayerCount() != 1
                        || !Files.isRegularFile(Path.of(".mcbotty-disposable"))
                        || !Files.isRegularFile(Path.of("missing-host-ok")) || p == null || !p.isAlive()
                        || p.serverLevel() != level || !p.canInteractWithBlock(AT, 4) || !level.hasChunkAt(AT)
                        || !(level.getBlockEntity(AT) instanceof CopperlineConduitEntity node)
                        || !node.getBlockState().is(SolarThermalContent.CONDUIT.get())) return 0;
                if (step.equals("restore")) {
                    if (!(p.containerMenu instanceof ConduitMenu menu) || menu.conduit != node || !menu.stillValid(p)) return 0;
                    p.connection.send(new ClientboundBlockUpdatePacket(AT, node.getBlockState()));
                    var data = node.getUpdatePacket();
                    if (data != null) p.connection.send(data);
                } else {
                    if (p.containerMenu != p.inventoryMenu) return 0;
                    if (step.equals("hide")) {
                        p.connection.send(new ClientboundBlockUpdatePacket(AT, Blocks.AIR.defaultBlockState()));
                        ConduitMenu.open(p, node, Direction.SOUTH);
                    }
                }
                src.sendSuccess(() -> Component.literal("HOST638 " + step), false);
                return 1;
            }));
        }
        event.getDispatcher().register(command);
    }
}
