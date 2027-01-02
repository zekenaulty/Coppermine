package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "coppermine")
public class BoundaryQA {
    static final BlockPos near = new BlockPos(1603,-60,1613), far = near.south(21);
    static String last = "";

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) throws Exception {
        var s = event.getServer();
        if (!AwayQA.enabled(s)) return;
        var l = s.overworld();
        var file = Path.of("edge-action");
        if (!Files.isRegularFile(file) || !l.isPositionEntityTicking(near)) return;
        var op = Files.readString(file).strip();
        boolean next = !op.equals(last);
        if (!next && l.getGameTime() % 20 != 0) return;
        last = op;
        boolean loaded = l.hasChunkAt(far), ticking = l.shouldTickBlocksAt(ChunkPos.asLong(far));
        if (next && op.equals("edge")) {
            if (!l.isPositionEntityTicking(far) || !l.isEmptyBlock(far) || l.players().size() != 1) throw new AssertionError();
            var p = l.players().getFirst();
            if (!p.blockPosition().closerThan(near, 6)) throw new AssertionError();
            AwayQA.setup(l,p,near,false);
            l.setBlockAndUpdate(far.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(far,AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP));
            var g = l.getEntitiesOfClass(CompanionGolem.class,new AABB(near.south()).inflate(1)).getFirst();
            g.assign(new CompanionWork(CompanionWork.CRANK,l.dimension(),far));
        }
        if (!(l.getBlockEntity(near) instanceof CobbleforgeEntity f)) return;
        var gs = l.getEntitiesOfClass(CompanionGolem.class,new AABB(near).expandTowards(0,0,21).inflate(3),g->g.links().stream().anyMatch(j->near.equals(j.pos)));
        var crank = loaded && ticking ? CompanionWork.crank(l,far) : null;
        System.out.println("EDGE1000 t="+l.getGameTime()+" players="+s.getPlayerCount()+" farLoaded="+loaded+" farTicking="+ticking+" farEntity="+l.isPositionEntityTicking(far)+" rpm="+(crank==null?"-":crank.getSpeed())+" cuts="+f.xp(CobbleforgeEntity.Track.FORGING)+" workers="+gs.size()+" links="+gs.stream().flatMap(g->g.links().stream()).map(j->j.status).toList());
    }
}
