package dev.zythis.coppermine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Disposable replay only. Stage a missing next node, then move just the non-owner observer.
 * Native navigation replans from the actual position when the node's chunk ticks again. */
@EventBusSubscriber(modid = "coppermine")
public class RouteQA {
    private static final BlockPos TABLE = new BlockPos(1602, -48, 1606);
    private static final BlockPos SOURCE = TABLE.offset(11, 0, 2);
    private static final BlockPos CONTROL = TABLE.south(5);
    private static final Path ACTION = Path.of("route-action");
    private static UUID owner, observer, worker, trip;
    private static int legs;
    private static BlockPos step;
    private static long staged, docked;

    private static UUID setup(ServerLevel level, ServerPlayer actor, BlockPos anchor) {
        var port = anchor.offset(11, 0, 2);
        var dock = anchor.south();
        for (var p : BlockPos.betweenClosed(anchor.offset(-1,-1,-1), port.offset(1,2,1)))
            if (!level.isEmptyBlock(p)) throw new AssertionError("use a fresh route site");
        for (var p : BlockPos.betweenClosed(anchor.offset(-1,-1,-1), port.offset(1,-1,1)))
            level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(anchor, ProjectTableContent.BLOCK.get().defaultBlockState());
        level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(port, Blocks.BARREL.defaultBlockState());
        ((BarrelBlockEntity) level.getBlockEntity(port)).setItem(0, new ItemStack(Items.IRON_INGOT, 16));
        var g = (ArtisanGolemEntity) level.getBlockEntity(dock);
        var battery = new ItemStack(EquipmentContent.CELL.get());
        DriveBattery.receive(battery, 24000);
        g.mobility.fittings.setStackInSlot(0, battery);
        if (!g.mobility.register(actor, port, Direction.WEST)) throw new AssertionError("port access");
        g.mobility.sample(new ItemStack(Items.IRON_INGOT));
        g.mobility.configure(actor);
        return g.workerId();
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) throws Exception {
        var server = event.getServer();
        if (!AwayQA.enabled(server) || !Files.isRegularFile(ACTION)) return;
        var level = server.overworld();
        long now = level.getGameTime();
        if (docked != 0 && now > docked + 100) return;
        if (!level.isPositionEntityTicking(TABLE)) return;
        var viewer = AwayQA.owner(server);
        if (owner == null) {
            if (viewer == null || viewer.level() != level || !Files.readString(ACTION).strip().equals("route")) return;
            var companions = level.getEntitiesOfClass(CompanionGolem.class, new AABB(AwayQA.a).inflate(4));
            if (companions.isEmpty()) return;
            var id = companions.getFirst().operator();
            if (id == null || id.equals(viewer.getUUID())) return;
            observer = viewer.getUUID();
            owner = id;
            viewer.connection.teleport(1607.5, -60, 1592.5, 0, 0);
            return;
        }
        if (viewer == null || !observer.equals(viewer.getUUID()) || viewer.level() != level
                || server.getPlayerList().getPlayer(owner) != null) throw new AssertionError("observer changed");
        if (worker == null) {
            if (!level.hasChunksAt(TABLE.offset(-40,0,-40), SOURCE.offset(40,0,40))) return;
            var actor = GolemOperator.at(level, owner);
            if (actor == null) throw new AssertionError("missing original assignment owner");
            setup(level, actor, CONTROL);
            worker = setup(level, actor, TABLE);
        }
        var g = (ArtisanGolemEntity) level.getBlockEntity(TABLE.south());
        var m = g.mobility;
        var bodies = level.getEntitiesOfClass(MobileGolem.class, new AABB(TABLE).inflate(15), b -> worker.equals(b.worker()));
        if (bodies.size() > 1 || !g.workerId().equals(worker) || !m.enabled() || !m.sample().is(Items.IRON_INGOT)
                || m.ports().size() != 1 || !m.ports().getFirst().pos().equals(SOURCE)) throw new AssertionError("order changed");
        var body = bodies.isEmpty() ? null : bodies.getFirst();
        if (body != null) {
            if (trip == null) trip = body.trip();
            if (!trip.equals(body.trip())) throw new AssertionError("trip changed");
            var path = body.getNavigation().getPath();
            if (path != null && !path.isDone() && (legs == 0 && m.phase() == GolemMobility.Phase.OUTBOUND
                    || legs == 1 && m.phase() == GolemMobility.Phase.RETURNING && TABLE.south(2).equals(path.getTarget()))) {
                step = new BlockPos(legs == 0 ? 1768 : 1512, -48, 1608);
                if (GolemOperator.ticking(level, step)) throw new AssertionError("control already ticking");
                path.replaceNode(path.getNextNodeIndex(), new Node(step.getX(),step.getY(),step.getZ()));
                staged = now;
                legs++;
            }
            if (step != null && now == staged + 40)
                viewer.connection.teleport(legs == 1 ? 1671.5 : 1607.5, -60, 1592.5, 0, 0);
        } else if (trip != null && !m.away() && docked == 0) docked = now;
        var table = (ProjectTableEntity) level.getBlockEntity(TABLE);
        var barrel = (BarrelBlockEntity) level.getBlockEntity(SOURCE);
        var control = (ArtisanGolemEntity) level.getBlockEntity(CONTROL.south());
        var controlTable = (ProjectTableEntity) level.getBlockEntity(CONTROL);
        var controlPort = (BarrelBlockEntity) level.getBlockEntity(SOURCE.south(5));
        System.out.println("ROUTE1000 t=" + now + " owner=away observer=1 leg=" + legs + " active="
                + (step != null && GolemOperator.ticking(level, step)) + " phase=" + m.phase()
                + " x=" + (body == null ? "-" : body.getX()) + " travel=" + (body == null ? "-" : body.tripTicks())
                + " du=" + m.charge() + " stock=" + barrel.getItem(0).getCount() + "/" + m.cargo().getCount()
                + "/" + table.countItem(Items.IRON_INGOT) + " control=" + control.mobility.charge() + "/" + controlPort.getItem(0).getCount()
                + "/" + control.mobility.cargo().getCount() + "/" + controlTable.countItem(Items.IRON_INGOT)
                + " fails=" + (body == null ? "-" : body.pathFailures()) + " status=" + m.status());
    }
}
