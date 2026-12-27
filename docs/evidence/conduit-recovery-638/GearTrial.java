package dev.zythis.coppermine;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static dev.zythis.coppermine.ConduitHardwareEdit.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;

/** QA overlay only. One player, one empty marked flat server, one test contact. */
@EventBusSubscriber(modid = "coppermine")
public final class GearTrial {
    private static final BlockPos AT = new BlockPos(810, 102, 332);
    private static final ConduitHardware.Key KEY = new ConduitHardware.Key(Direction.WEST, ConduitDomain.ITEM, 3);
    private static Preview pending;

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var command = Commands.literal("gear638").requires(c -> c.hasPermission(4) && c.getEntity() == null);
        for (String step : new String[]{"install","recover","check"})
            command.then(Commands.literal(step).executes(c -> run(c.getSource(), step)));
        event.getDispatcher().register(command);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("GEAR638 " + message);
    }

    private static Preview quote(ServerPlayer player, CopperlineConduitEntity node, Action action) {
        if (!(player.containerMenu instanceof ConduitMenu)) ConduitMenu.open(player, node, Direction.WEST);
        var offer = offer(player, player.containerMenu, node, KEY, action, (actor, raw, pipe, key) ->
                raw instanceof ConduitMenu menu && menu.conduit == pipe && menu.editable(actor)
                        && menu.side() == key.arm() && menu.domain() == key.domain() && key.equals(KEY));
        require(offer.verdict() == Verdict.READY, "quote " + action + " " + offer.verdict());
        return offer.preview();
    }

    private static void commit(ServerPlayer p, Preview quote) {
        require(quote.commit(p, p.containerMenu) == Verdict.CHANGED, "first commit");
        require(quote.commit(p, p.containerMenu) == Verdict.STALE, "replay");
    }

    private static int run(CommandSourceStack src, String step) {
        try {
            var server = src.getServer();
            var level = server.overworld();
            require(server.isDedicatedServer() && level.getSeed() == 638144 && server.getPlayerCount() == 1
                    && Files.isRegularFile(Path.of(".mcbotty-disposable"))
                    && Files.isRegularFile(Path.of("gear-disposable-ok")), "wrong fixture");
            var p = server.getPlayerList().getPlayerByName("QA_Gear");
            require(p != null && p.serverLevel() == level && p.isAlive() && !p.isCreative() && !p.isSpectator()
                    && p.canInteractWithBlock(AT, 4) && level.hasChunkAt(AT) && level.hasChunkAt(AT.west()), "player or site");
            var inventory = p.getInventory();
            var stage = WaterMillContent.gearStage();
            boolean setup = step.equals("install");
            boolean recovery = step.equals("recover");
            require(pending == null && p.containerMenu == p.inventoryMenu, "old session");
            if (setup) {
                require(inventory.countItem(stage) == 0 && level.isEmptyBlock(AT) && level.isEmptyBlock(AT.west())
                        && !Files.exists(Path.of("paid-once")), "not fresh");
                Files.createFile(Path.of("paid-once"));
                level.setBlockAndUpdate(AT.west(), Blocks.BARREL.defaultBlockState());
                level.setBlockAndUpdate(AT, SolarThermalContent.CONDUIT.get().defaultBlockState());
                require(inventory.add(new ItemStack(stage, 2)) && inventory.countItem(stage) == 2, "fixture charge");
            } else require(Files.isRegularFile(Path.of("paid-once")), "no charge marker");
            var node = (CopperlineConduitEntity) level.getBlockEntity(AT);
            require(node != null && node.getBlockState().is(SolarThermalContent.CONDUIT.get()), "ordinary host");
            if (setup) {
                var port = node.port(KEY.domain(), KEY.arm());
                port.extractChannel = KEY.color();
                port.control = ConduitPort.Control.ALWAYS;
                port.extract = true;
                node.portsChanged();
                commit(p, quote(p, node, INSTALL));
                port.extract = false;
                node.portsChanged();
                pending = quote(p, node, RECOVER);
                require(inventory.countItem(stage) == 1 && node.hardware().count(KEY) == 1, "preview paid out");
            } else if (recovery) {
                require(node.hardware().count(KEY) == 1 && inventory.countItem(stage) == 1
                        && !inspect(level, node, KEY).configured(), "dormant receipt lost");
                commit(p, quote(p, node, RECOVER));
            } else {
                ConduitMenu.open(p, node, Direction.WEST);
                require(offer(p, p.containerMenu, node, KEY, RECOVER, (actor, menu, pipe, key) ->
                        menu instanceof ConduitMenu local && local.conduit == pipe && local.editable(actor))
                        .verdict() == Verdict.UNCHANGED, "repeat recovery offered");
            }
            require(setup || inventory.countItem(stage) == 2 && node.hardware().installed().isEmpty(), "bad return");
            require(level.getEntitiesOfClass(ItemEntity.class, new AABB(AT).inflate(5)).isEmpty(), "loose item");
            String evidence = "GEAR638 " + step + " tick=" + level.getGameTime() + " inventory=" + inventory.countItem(stage)
                    + " fitted=" + node.hardware().count(KEY) + " pending=" + (pending != null) + " loose=0";
            src.sendSuccess(() -> Component.literal(evidence), false);
            return 1;
        } catch (Exception failure) {
            src.sendFailure(Component.literal("GEAR638 refusal " + failure.getMessage()));
            return 0;
        }
    }
}
