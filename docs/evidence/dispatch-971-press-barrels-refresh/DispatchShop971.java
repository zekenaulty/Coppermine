package dev.zythis.coppermine;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
@EventBusSubscriber(modid="coppermine")
public final class DispatchShop971 {
    static UUID id;
    static WorkshopLot lot;
    static final org.slf4j.Logger log=com.mojang.logging.LogUtils.getLogger();
    static String list(net.minecraft.world.Container b) {
        var items=new ArrayList<String>();
        for(int i=0;i<b.getContainerSize();i++)if(!b.getItem(i).isEmpty())items.add(b.getItem(i).toString());
        return items.toString();
    }
    @SubscribeEvent static void add(RegisterCommandsEvent e) {
        for(String a:List.of("stage","four","five","read","parts","half","invalid","fault","restore","kit","prior","crew","assembly"))
        e.getDispatcher().register(Commands.literal("dispatch971"+a).requires(s->s.hasPermission(2)).executes(c->{
            ServerPlayer p=c.getSource().getPlayerOrException();
            if(!p.getServer().isSingleplayer()) return 0;
            var l=p.serverLevel();
            if(List.of("stage","four","five").contains(a)){
                int stage=a.equals("stage")?3:a.equals("four")?4:5;
                lot=switch(stage){
                    case 3->WorkshopLot.of(PRESS_HOUSE,new BlockPos(4,79,4),Direction.SOUTH);
                    case 4->WorkshopLot.of(PRESS_HOUSE,new BlockPos(18,79,4),Direction.EAST);
                    default->WorkshopLot.of(PRESS_HOUSE,new BlockPos(4,79,-12),Direction.NORTH);
                };
                if(!p.blockPosition().closerThan(lot.ground(),10) || lot.accessible(p,true)==null)return 0;
                var branch=stage==3?"automatic":WorkshopPlan.specialty(PRESS_HOUSE);
                var plan=WorkshopPlan.of(PRESS_HOUSE,stage,branch);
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
                var receipt=lot.record(p,PRESS_HOUSE,project,"",new WorkshopPrint(PRESS_HOUSE,stage,branch));
                log.info("INST971 {} {}",lot,receipt.replace("\n"," | "));
            }
            var setup=WorkshopService.inspect(p,id);
            if(setup==null) {log.info("STK971 no access");return 0;}
            var at=lot.local(2,1,2);
            if (a.equals("kit")) {
                var tier=l.getBlockEntity(at) instanceof TieredStorageEntity upgraded?upgraded.tier():StorageTier.WOOD;
                var result=StorageUpgrade.upgrade(l,at,tier.next());
                log.info("KIT971 {} {} -> {} {}",at,tier,tier.next(),result);
                setup=WorkshopService.inspect(p,id);
            }
            var stock=WorkshopStorage.bin(l,at);
            if (a.equals("prior") && stock.isEmpty()) stock.setItem(0,AllItems.COPPER_SHEET.asStack(4));
            log.info("BIN971 {} {} ready={} slots={}",l.getGameTime(),l.getBlockState(at),setup.ready(),stock.getContainerSize());
            var out=(BarrelBlockEntity)l.getBlockEntity(lot.local(2,3,0));
            var pad=(DepotBlockEntity)l.getBlockEntity(lot.local(1,1,2));
            var desk=(ProjectTableEntity)l.getBlockEntity(lot.local(1,1,0));
            var parts=PressOrderGuide.parts(WorkshopOrder.installedPattern(l));
            if(a.equals("parts") || a.equals("half")) for(var item:parts){
                if(item.is(AllItems.COPPER_SHEET.get()))continue;
                int n=item.getCount()-(int)desk.physicalSupply(item);
                if(a.equals("half"))n=item.is(AllItems.ANDESITE_ALLOY.get())?1:0;
                if(n>0 && !desk.depositDrawer(-1,item.copyWithCount(n),false).isEmpty())throw new IllegalStateException();
            }
            if(a.equals("invalid")){
                var result=WorkshopActions.run(p,setup,new WorkshopActions.Change(BuildingSession.Action.JOB,setup.jobs.size()),false);
                log.info("BAD971 {} {}",result,WorkshopService.inspect(p,id).job.key());
            }
            if(a.equals("fault")||a.equals("restore")){
                var ce=(CopperlineConduitEntity)l.getBlockEntity(lot.local(2,1,3));
                ce.port(ConduitDomain.ITEM,lot.forward().getOpposite()).extractChannel=a.equals("fault")?4:1;
                ce.portsChanged();
            }
            if(setup.site.plan().stage()>=4){
                var table=(ProjectTableEntity)l.getBlockEntity(lot.local(0,1,6));
                var press=(ProcessGolemEntity)l.getBlockEntity(lot.local(0,1,7));
                var arm=l.getBlockEntity(lot.local(-1,1,6));
                if(a.equals("crew")){
                    press.select(AllItems.GOLDEN_SHEET.asStack(),null);
                    table.depositDrawer(-1,new ItemStack(Items.GOLD_INGOT),false);
                }
                if(a.equals("assembly") && arm instanceof AssemblyGolemEntity ass){
                    log.info("CREW971 assembly {}",ass.applyPlayerTargetSelection(null,AllItems.PRECISION_MECHANISM.asStack(),null));
                    for(var item:List.of(com.simibubi.create.AllBlocks.COGWHEEL.asItem(),com.simibubi.create.AllBlocks.LARGE_COGWHEEL.asItem(),Items.IRON_NUGGET))table.depositDrawer(-1,new ItemStack(item,5),false);
                }
                log.info("CREW971 {} {} {} powered={} linked={} bonus={} assembly={} rearGold={} rearSheet={} large={} mech={}",a,l.getGameTime(),setup.site.plan().stage(),press.getSpeed(),press.hasLinkedWorkstation(),WorkshopSpecialists.active(press),arm instanceof AssemblyGolemEntity ass?ass.getSpeed():0,table.countItem(Items.GOLD_INGOT),table.countItem(AllItems.GOLDEN_SHEET.get()),table.countItem(com.simibubi.create.AllBlocks.LARGE_COGWHEEL.asItem()),table.countItem(AllItems.PRECISION_MECHANISM.get()));
            }
            var g=PressOrderGuide.read(setup);
            var inv=new ArrayList<String>();
            for(var item:p.getInventory().items)if(!item.isEmpty())inv.add(item.toString());
            log.info("STK971 {} {} {} {} tier={} {} fault={} busy={} feed={} depot={} table={} buffer={} high={} carried={} next={} detail={}",
                a,l.getGameTime(),IndustrialProfile.active(l.getServer()),lot.forward(),setup.site.plan().stage(),setup.job.key(),setup.unsafe(),setup.order.busy,list(stock),pad.getHeldItem(),parts.stream().map(x->x.getItem()+"="+desk.physicalSupply(x)).toList(),desk.bufferedCraft(),list(out),inv,WorkshopService.view(setup).getString("Next"),g.detail().replace("\n"," | "));
            log.info("BILL971 {} {}",l.getGameTime(),g.bill().replace("\n"," | "));
            return 1;
        }));
    }
}
