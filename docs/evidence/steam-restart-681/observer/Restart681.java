package dev.zythis.coppermine;

import java.util.List;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.level.ChunkTicketLevelUpdatedEvent;

/** Disposable dedicated server observation only. No registration in the shipped source set. */
@EventBusSubscriber(modid = "coppermine")
public final class Restart681 {
    private static int phase, tries, promotions;
    private static boolean inspecting, firstSeen;
    private static boolean privateWorld(ServerLevel level) {
        var server = level.getServer();
        var world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        return server.getPort() == 27774 && server.getPlayerCount() == 0
            && world.endsWith("runs/qa-server-restart681/world");
    }
    private static BlockPos payer(ServerLevel level) {
        var spawn = new ChunkPos(level.getSharedSpawnPos());
        return new BlockPos(spawn.getMinBlockX() - 1, 110, spawn.getMinBlockZ() + 8);
    }
    private static void check(boolean ok, String why) {
        if (!ok) throw new IllegalStateException(why);
    }
    private static void log(String text) {
        LogUtils.getLogger().info("RESTART681 {}", text);
    }
    private static boolean ready(ServerLevel level) {
        var cs = level.getChunkSource();
        if (!level.getForcedChunks().isEmpty() || net.neoforged.neoforge.common.world.chunk.ForcedChunkManager.hasForcedChunks(level)) return false;
        for (int dx : new int[]{0, 1, 17}) {
            var chunk = new ChunkPos(payer(level).east(dx));
            var h = cs.chunkMap.getVisibleChunkIfPresent(chunk.toLong());
            if (h == null || h.getTicketLevel() > 31 || !cs.hasChunk(chunk.x, chunk.z)
                    || cs.getChunkNow(chunk.x, chunk.z) == null || !level.areEntitiesLoaded(chunk.toLong())
                    || !cs.isPositionTicking(chunk.toLong())) return false;
        }
        return true;
    }
    @SubscribeEvent public static void tickets(ChunkTicketLevelUpdatedEvent e) {
        if (inspecting && e.getOldTicketLevel() > 33 && e.getNewTicketLevel() <= 33) promotions++;
    }
    @SubscribeEvent public static void first(ServerTickEvent.Pre event) {
        if (firstSeen || phase != 0) return;
        var level = event.getServer().overworld();
        if (!privateWorld(level) || !ready(level)) return;
        firstSeen = true;
        var pos = payer(level).east(17);
        inspecting = true;
        try {
            if (level.getBlockEntity(pos) instanceof SteamTrialDrive.Drive d) {
                var lot = d.saveWithFullMetadata(level.registryAccess()).getCompound(SteamCheckpoint.KEY);
                log("FIRST tick=" + level.getGameTime() + " last=" + lot.getLong("LastTick")
                        + " stopped=" + d.stopped() + " paid=" + (d.checkpoint() != null));
            } else log("FRESH tick=" + level.getGameTime());
        } finally { inspecting = false; }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        var cmd = Commands.literal("restart681").requires(s -> s.hasPermission(4));
        for (var name : List.of("buy", "inspect", "probe")) cmd.then(Commands.literal(name).executes(c -> {
            var l = c.getSource().getServer().overworld();
            check(privateWorld(l) && ready(l), "need empty private server with natural spawn loaded");
            inspecting = true;
            try {
                String result = run(l, name);
                log(result);
                c.getSource().sendSuccess(() -> Component.literal("RESTART681 " + result), false);
                return 1;
            } catch (RuntimeException ex) {
                log("HALT " + ex.getMessage());
                throw ex;
            } finally { inspecting = false; }
        }));
        e.getDispatcher().register(cmd);
    }
    private static String run(ServerLevel l, String name) {
        var a = payer(l);
        var pos = a.east(17);
        if (name.equals("buy")) {
            check(phase == 0 && tries == 0, "already started");
            for (int i = 0; i <= 17; i++) check(l.isEmptyBlock(a.east(i)), "plot occupied");
            check(l.isEmptyBlock(pos.south()), "shaft occupied");
            phase = -1;
            l.setBlockAndUpdate(a, SolarThermalContent.REINFORCED_CELL.get().defaultBlockState());
            var cell = (InsulatedThermalCellEntity) l.getBlockEntity(a);
            var drive = SteamTrialDrive.place(l, pos);
            l.setBlockAndUpdate(pos.south(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            cell.setStoredJoules(12_000);
            drive.commission(cell).path().limit(39);
            check(cell.storedJoules() == 0 && drive.checkpoint().stock() == 400, "purchase failed");
            phase = 1;
            return "PURCHASE x=" + a.getX() + " y=110 z=" + a.getZ() + " J=12000 water=400 stock=400 heat=0";
        }
        var d = (SteamTrialDrive.Drive) l.getBlockEntity(pos);
        var cp = d.checkpoint();
        check(cp != null, "missing drive checkpoint");
        if (name.equals("probe")) {
            check(phase == 0 && cp.path() == null, "expected detached restart");
            verify(l, d, false);
            check(!cp.reconnect() && cp.path() == null, "unexpected reconnect");
            check(d.room() == 0 && d.fill(1) == 0 && d.vent(1) == 0 && !d.release(), "unexpected authority");
            d.arm(true);
            check(d.stopped() && !cp.live(), "unverified start");
            tries++;
        }
        check(phase == 0 || phase == 3, "not settled");
        return name + " tries=" + tries + " " + verify(l, d, phase == 3);
    }
    private static String ports(ServerLevel l, BlockPos pos, Direction dir) {
        return (l.getCapability(Capabilities.FluidHandler.BLOCK, pos, dir) == null ? "-" : "F")
             + (l.getCapability(Capabilities.ItemHandler.BLOCK, pos, dir) == null ? "-" : "I")
             + (l.getCapability(Capabilities.EnergyStorage.BLOCK, pos, dir) == null ? "-" : "E");
    }
    private static String verify(ServerLevel l, SteamTrialDrive.Drive d, boolean retained) {
        var a = payer(l);
        var cell = (InsulatedThermalCellEntity) l.getBlockEntity(a);
        var cp = d.checkpoint();
        var tag = d.saveWithFullMetadata(l.registryAccess());
        var lot = tag.getCompound(SteamCheckpoint.KEY);
        var id = lot.getUUID("Lot");
        check(tag.getBoolean("QAQuarryPrepaid") && lot.getLong("Drive") == a.east(17).asLong(), "position");
        for (int n : new int[]{0,2,3,15,16}) {
            var be = l.getBlockEntity(a.east(n));
            check(be != null && id.equals(be.getPersistentData().getUUID(SteamCheckpoint.KEY)), "wrong stamp " + n);
        }
        check(a.east(15).equals(RemotePair.peer(l.getBlockEntity(a.east(3))))
                && a.east(3).equals(RemotePair.peer(l.getBlockEntity(a.east(15)))), "pair");
        int receipt = cell.getPersistentData().getInt("QAQuarryReceipt");
        check(receipt == 6_279_259 && cell.storedJoules() == 0, "payer");
        check(d.stopped() && d.getSpeed() == 0 && d.getGeneratedSpeed() == 0
                && ((KineticBlockEntity) l.getBlockEntity(d.getBlockPos().south())).getSpeed() == 0, "motion");
        check(cp.stock() == 361 && d.remaining() == 19 && d.spent() == 20
                && d.exhaust() == 20 && d.vented() == 0, "payment");
        check(l.getBlockState(a.east(2)).is(Blocks.ENCHANTING_TABLE) && l.getBlockState(a.east(16)).is(Blocks.ENCHANTING_TABLE), "table");
        var endpoints = ports(l, a.east(2), Direction.EAST) + "/" + ports(l, a.east(16), Direction.WEST);
        check(cp.live() == retained && (cp.path() != null) == retained, "line");
        check(endpoints.equals(retained ? "FIE/FIE" : "---/---"), "ports " + endpoints);
        check(ready(l) && promotions == 0, "residency");
        String levels = "";
        for (int n : new int[]{0,1,17}) {
            var holder = l.getChunkSource().chunkMap.getVisibleChunkIfPresent(new ChunkPos(a.east(n)).toLong());
            levels += (levels.isEmpty() ? "" : "/") + holder.getTicketLevel();
        }
        return "levels=" + levels + " tick=" + l.getGameTime() + " lot=" + id + " last=" + lot.getLong("LastTick")
                + " receipt=" + receipt + " heat=0 stock=361 inlet=19 spent=20 exhaust=20 vent=0 stamps=5 pair=true"
                + " shaft=0 stopped=true live=" + cp.live() + " endpoints=" + endpoints + " promotions=" + promotions;
    }
    @SubscribeEvent public static void advance(ServerTickEvent.Post event) {
        if (phase != 1 && phase != 2) return;
        var l = event.getServer().overworld();
        inspecting = true;
        try {
            check(privateWorld(l) && ready(l), "lost natural residency");
            var d = (SteamTrialDrive.Drive) l.getBlockEntity(payer(l).east(17));
            var line = d.checkpoint().path();
            if (phase == 1 && line.received() > 0) {
                check(line.received() == 39 && d.remaining() == 39, "intake");
                line.limit(0);
                d.arm(true);
                phase = 2;
                log("ACCEPT tick=" + l.getGameTime() + " received=39");
            } else if (phase == 2 && d.spent() > 0) {
                var rpm = ((KineticBlockEntity) l.getBlockEntity(d.getBlockPos().south())).getSpeed();
                d.arm(false);
                phase = 3;
                log("DISARM tick=" + l.getGameTime() + " spent=" + d.spent() + " shaftBefore=" + rpm);
            }
        } catch (RuntimeException ex) {
            phase = -1;
            log("HALT " + ex.getMessage());
        } finally { inspecting = false; }
    }
}
