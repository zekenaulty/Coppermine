package dev.zythis.coppermine;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.Container;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.*;
import static dev.zythis.coppermine.VillageBlueprint.*;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
@EventBusSubscriber(modid="coppermine")
public final class DispatchShop971 {
    static UUID id;
    static WorkshopLot lot;
    static VillageBlueprint family;
    static final org.slf4j.Logger log=com.mojang.logging.LogUtils.getLogger();
    static String list(Container b) {
        var items=new TreeMap<String,Integer>();
        for(int i=0;i<b.getContainerSize();i++) {
            var stack=b.getItem(i);
            if(!stack.isEmpty())items.merge(stack.getItem().toString(),stack.getCount(),Integer::sum);
        }
        return items.toString();
    }
    @SubscribeEvent static void add(RegisterCommandsEvent e) {
        for(String a:List.of("stage","mix","saw","teach","read","room","pad","free","dirt","cut"))
        e.getDispatcher().register(Commands.literal("dispatch971"+a).requires(s->s.hasPermission(2)).executes(c->{
            var p=c.getSource().getPlayerOrException();
            if(!p.getServer().isSingleplayer()) return 0;
            var l=p.serverLevel();
            if(List.of("stage","mix","saw").contains(a)){
                family=a.equals("mix")?MIX_HOUSE:a.equals("saw")?SAWMILL:PRESS_HOUSE;
                var ground=new BlockPos(family==MIX_HOUSE?18:4,79,family==SAWMILL?-12:4);
                lot=WorkshopLot.of(family,ground,Direction.SOUTH);
                if(!p.blockPosition().closerThan(ground,10) || lot.accessible(p,true)==null)return 0;
                var plan=WorkshopPlan.of(family,3,"automatic");
                var cells=plan.plan().oriented(lot.forward()).stream().sorted(Comparator.comparingInt(c1->c1.offset().getY())).toList();
                for(var cell:cells) {
                    var at=lot.ground().offset(cell.offset());
                    if(cell.symbol()=='U'||cell.symbol()=='f'||cell.matches(l,at))continue;
                    if(!l.isEmptyBlock(at)) throw new IllegalStateException(at.toShortString());
                    l.setBlockAndUpdate(at,cell.sample());
                    if(l.getBlockEntity(at) instanceof CompactWaterMillEntity mill)mill.setSelectedRpm(64);
                }
                for(var cell:cells)if(cell.symbol()=='U')l.setBlockAndUpdate(lot.ground().offset(cell.offset()),cell.sample());
                var project=new CompoundTag();var ticket=new CompoundTag();
                id=UUID.randomUUID();ticket.putUUID("BuildingId",id);project.put(Blueprints.PAPER,ticket);
                var receipt=lot.record(p,family,project,"",new WorkshopPrint(family,3,"automatic"));
                log.info("CUE971 installed {} {} {}",family,ground,receipt.replace("\n"," | "));
                return 1;
            }
            var setup=WorkshopService.inspect(p,id);
            if(setup==null){log.info("CUE971 no access");return 0;}
            if(a.equals("teach")){
                for(int i=0;i<setup.line.nodes.size();i++){
                    if(setup.line.nodes.get(i).ready())continue;
                    var change=new WorkshopActions.Change(BuildingSession.Action.PASTE,i);
                    var result=WorkshopActions.run(p,setup,change,false);
                    log.info("CUE971 {} paste {} {}",l.getGameTime(),i,result.note());
                    setup=WorkshopService.inspect(p,id);
                }
            }
            var dest=family==PRESS_HOUSE?lot.local(2,1,2):family==MIX_HOUSE?lot.local(1,1,0):lot.local(1,1,5);
            var feed=family==PRESS_HOUSE?dest:family==MIX_HOUSE?lot.local(1,1,4):lot.local(1,1,0);
            var barrel=(Container)l.getBlockEntity(dest);
            var start=(Container)l.getBlockEntity(feed);
            var pad=family==PRESS_HOUSE?(DepotBlockEntity)l.getBlockEntity(lot.local(1,1,2)):null;
            if(a.equals("room")&&barrel.isEmpty()){
                barrel.setItem(0,AllItems.COPPER_SHEET.asStack(63));
                for(int i=1;i<barrel.getContainerSize();i++)barrel.setItem(i,new ItemStack(Items.COBBLESTONE,64));
            }
            if(a.equals("pad")&&pad.getHeldItem().isEmpty())pad.setHeldItem(AllItems.COPPER_SHEET.asStack(2));
            if(a.equals("free"))p.getInventory().add(barrel.removeItem(0,64));
            if(a.equals("dirt")&&start.isEmpty()){
                start.setItem(0,new ItemStack(Items.SAND));
                start.setItem(1,new ItemStack(Items.GRAVEL));
                start.setItem(2,new ItemStack(Items.CLAY_BALL));
            }
            if(a.equals("cut")&&start.isEmpty())start.setItem(0,new ItemStack(Items.OAK_LOG));
            log.info("CUE971 {} {} {} job={} ready={} fault={} power={} at={} feed={} out={} depot={} bag={}",
                l.getGameTime(),a,family,setup.job.key(),setup.ready(),setup.unsafe(),setup.power,dest.toShortString(),
                list(start),list(barrel),pad==null?"-":pad.getHeldItem(),list(p.getInventory()));
            return 1;
        }));
    }
}
