package dev.mycraft.copperline;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

/** Loaded-only bounded conduit walk to the inserting faces. Sources are a precision inlet or a conduit's own extracting face. */
final class ConduitItemRouting {
    record Target(BlockPos pos,IItemHandler handler){}
    static List<Target> targets(ServerLevel l,BlockPos start,BlockPos extractor,BlockPos source){
        var seen=new HashSet<BlockPos>();var todo=new ArrayDeque<BlockPos>();todo.add(start);
        var endpoints=new HashSet<BlockPos>();var result=new ArrayList<Target>();
        while(!todo.isEmpty()&&seen.size()<128){
            var p=todo.removeFirst();if(!seen.add(p)||!l.hasChunkAt(p)||!(l.getBlockEntity(p) instanceof CopperlineConduitEntity c)||!c.supportsDomain(ConduitDomain.ITEM))continue;
            for(var d:Direction.values()){
                if(c.isSideClosed(d))continue;var next=p.relative(d);
                if(!l.hasChunkAt(next)||next.equals(extractor)||next.equals(source))continue;
                if(l.getBlockEntity(next) instanceof CopperlineConduitEntity other){
                    if(other.supportsDomain(ConduitDomain.ITEM)&&!other.isSideClosed(d.getOpposite())&&!seen.contains(next))todo.add(next);
                }else if(c.insertsItems(d)&&endpoints.add(next)){
                    var h=l.getCapability(Capabilities.ItemHandler.BLOCK,next,d.getOpposite());if(h!=null)result.add(new Target(next,h));
                }
            }
        }
        return result;
    }
}
