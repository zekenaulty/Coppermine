package dev.zythis.coppermine;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.*;
import com.simibubi.create.AllBlocks;
@EventBusSubscriber(modid="coppermine")
public class AwayQA {
    static boolean enabled(MinecraftServer server) {
        return server.isDedicatedServer() && Path.of("").toAbsolutePath().endsWith("qa-server-away1000");
    }
    static ServerPlayer owner(MinecraftServer server) {
        return server.getPlayerCount() == 1 ? server.getPlayerList().getPlayers().getFirst() : null;
    }
    static final BlockPos a=new BlockPos(1605,-60,1606),b=a.east(5);
    static String last="";
    static void out(String s){System.out.println("QA1000 "+s);}
    static void setup(ServerLevel l, ServerPlayer p, BlockPos pos, boolean mixed){
        if(!l.isPositionEntityTicking(pos)||!l.isEmptyBlock(pos))throw new AssertionError("site");
        l.setBlockAndUpdate(pos,StartContent.COBBLEFORGE.get().defaultBlockState());
        var g=CompanionContent.TYPE.get().create(l);
        g.moveTo(pos.south(),0,0);
        g.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        var tool=new ItemStack(ToolmakingContent.OMNI_TOOL.get()); OmniTool.identify(tool); OmniTool.refresh(tool);
        if(g.workshop().fit(tool,false)!=1||!l.addFreshEntity(g))throw new AssertionError("fit");
        CompanionRecovery.deployed(l,g);
        g.assign(new CompanionWork(CompanionWork.COBBLEFORGE,l.dimension(),pos));
        if(mixed){
            var crank=pos.south(2);
            l.setBlockAndUpdate(crank.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(crank,AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP));
            if(CompanionWork.crank(l,crank)==null)throw new AssertionError("crank");
            g.assign(new CompanionWork(CompanionWork.CRANK,l.dimension(),crank));
        }
    }
    static void report(ServerLevel l){
        var s=l.getServer();
        var line="t="+l.getGameTime()+" total="+s.getPlayerCount()+" near="+l.players().stream().filter(p->p.blockPosition().closerThan(a,128)).count()+" block="+l.shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(a))+" entity="+l.isPositionEntityTicking(a);
        for(int x:new int[]{1607,1655}) {
            var at=new BlockPos(x,-60,1603);
            boolean ticking=l.shouldTickBlocksAt(net.minecraft.world.level.ChunkPos.asLong(at));
            line+=" furnace"+x+"="+(ticking&&l.getBlockEntity(at) instanceof net.minecraft.world.Container c? c.getItem(2).getCount():"idle");
        }
        if(!l.isPositionEntityTicking(a)){out(line);return;}
        for(var pos:new BlockPos[]{a,b}){
            if(!(l.getBlockEntity(pos) instanceof CobbleforgeEntity f))continue;
            line+=" forge="+f.xp(CobbleforgeEntity.Track.FORGING)+"/"+f.xp(CobbleforgeEntity.Track.HONING);
            var crank=CompanionWork.crank(l,pos.south(2));
            if(crank!=null)line+=" rpm="+crank.getSpeed();
        }
        for(var g:l.getEntitiesOfClass(CompanionGolem.class,new AABB(a).inflate(7))){
            var k=g.workshop();int count=0;
            for(int i=0;i<k.cargoSlots();i++)if(k.cargo.getStackInSlot(i).is(Items.COBBLESTONE))count+=k.cargo.getStackInSlot(i).getCount();
            line+=" g="+g.links().size()+"/"+(g.work()==null?"none":g.work().status)+"/age="+g.tickCount+"/stone="+count+"/wear="+k.tool().getDamageValue()+"/xp="+OmniTool.experience(k.tool()).get(OmniTool.Function.MINING)+"/practice="+k.skills.experience(GolemSkills.Discipline.MINING);
        }
        out(line);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        var s=e.getServer();var l=s.overworld();
        if(!enabled(s))return;
        try{
            var path=Path.of("action");
            var op=Files.exists(path)?Files.readString(path).strip():"";
            if(!op.isBlank()&&!op.equals(last)){
                last=op;out("input "+op);
                if(op.equals("free")){
                    if(!l.isPositionEntityTicking(a))throw new AssertionError("inactive");
                    for(var g:l.getEntitiesOfClass(CompanionGolem.class,new AABB(a).inflate(7))){
                        var pos=a.north(2).east(g.links().size());
                        if(!l.isEmptyBlock(pos))throw new AssertionError("control barrel occupied");
                        l.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState());
                        var chest=(net.minecraft.world.Container)l.getBlockEntity(pos);
                        for(int i=0;i<g.workshop().cargoSlots();i++){
                            var cargo=g.workshop().cargo;
                            if(cargo.getStackInSlot(i).is(Items.COBBLESTONE)){
                                var stack=cargo.extractItem(i,64,false);
                                chest.setItem(0,stack);chest.setChanged();out("removed "+g.links().size()+" "+stack);break;
                            }
                        }
                    }
                }
                if(op.equals("setup")){
                    var p=owner(s);
                    if(p==null||p.level()!=l||!p.blockPosition().closerThan(a,16))throw new AssertionError("player");
                    setup(l,p,a,false);setup(l,p,b,true);
                }
                report(l);
            }else if(l.getGameTime()%20==0)report(l);
        }catch(Throwable t){out("ERR "+t);t.printStackTrace();}
    }
}
