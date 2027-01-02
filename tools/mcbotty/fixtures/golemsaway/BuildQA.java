package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Staged hardware and initial stock only, on a disposable server. No synthetic ticks. */
@EventBusSubscriber(modid="coppermine")
public class BuildQA {
    static String last="";
    static final Path action=Path.of("build-action");
    static void motor(ServerLevel l, BlockPos pos, Direction facing) {
        l.setBlockAndUpdate(pos, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,facing));
        ((CreativeMotorBlockEntity)l.getBlockEntity(pos)).generatedSpeed.setValue(128*facing.getAxisDirection().getStep());
    }
    static void make(ServerLevel l, ServerPlayer p, BlockPos table, boolean mobile, boolean refinery) {
        var at=table.east(7);
        var dock=table.south();
        if(!l.isPositionEntityTicking(table)||!l.isEmptyBlock(table)||!l.isEmptyBlock(dock)||!l.isEmptyBlock(at))
            throw new AssertionError("use a fresh site");
        if(refinery) {
            l.setBlockAndUpdate(table,AdvancedWorksContent.REFINERY.get().defaultBlockState());
            var plant=(AdvancedRefineryEntity)l.getBlockEntity(table);
            plant.cobbleEnabled=false;plant.deepslateEnabled=false;plant.refiningEnabled=false;
            motor(l,table.west(),Direction.EAST);
        } else l.setBlockAndUpdate(table,ProjectTableContent.BLOCK.get().defaultBlockState());
        l.setBlockAndUpdate(dock,ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        motor(l,dock.south(),Direction.NORTH);
        var g=(ArtisanGolemEntity)l.getBlockEntity(dock);
        p.teleportTo(at.getX()+.5,at.getY(),at.getZ()+2.5);
        var ticket=new CompoundTag();
        var palette=new ListTag();
        palette.add(NbtUtils.writeBlockState(Blocks.STONE_BRICKS.defaultBlockState()));
        ticket.put("Palette",palette);
        ticket.putIntArray("Cells",new int[]{0,0,0,0, 1,0,0,0, 2,0,0,0, 3,0,0,0});
        var sheet=Blueprints.print(p,ticket,"Four bricks",false);
        Copperline.child(VillageCommissions.ledger(p),Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(),ticket);
        l.setBlockAndUpdate(at,Blocks.DIRT.defaultBlockState());
        if(!Blueprints.place(p,sheet,at,Direction.SOUTH))throw new AssertionError("anchor");
        l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        if(mobile){
            var cell=new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(cell,24000);
            g.mobility.fittings.setStackInSlot(0,cell);
        }
        g.assignConstruction(p);
        if(g.buildOrder()==null)throw new AssertionError("assign");
    }
    static void observe(ServerLevel level, int x, String op) {
        var player=AwayQA.owner(level.getServer());
        boolean setup=op.equals("build"+x), stock=op.equals("pay"+x);
        var line=new StringBuilder("BUILD1000 x="+x+" t="+level.getGameTime()+" players="+level.getServer().getPlayerCount());
        if(player!=null)line.append(" projects="+VillageProjects.all(VillageCommissions.ledger(player)).count()+" marks="+BuilderSkill.marks(player)+" xp="+player.totalExperience);
        for(int i=0;i<4;i++){
            var pos=new BlockPos(x+3,-60,1601+4*i);
            if(!level.isPositionEntityTicking(pos)){ if(setup||stock)throw new AssertionError("inactive");return; }
            if(setup){
                if(player==null||player.level()!=level||!player.blockPosition().closerThan(pos,32))throw new AssertionError("owner not present for staging");
                make(level,player,pos,i>=2,i%2==1);
            }
            if(!(level.getBlockEntity(pos.south()) instanceof ArtisanGolemEntity g))return;
            var table=ProjectTableEntity.at(level,pos);
            var bricks=new ItemStack(Items.STONE_BRICKS,6);
            if(stock&&(g.buildOrder()==null || table.physicalSupply(bricks)>0 || !table.depositDrawer(-1,bricks,false).isEmpty()))
                throw new AssertionError("supply");
            int count=0;
            for(int k=7;k<=10;k++)if(level.getBlockState(pos.east(k)).is(Blocks.STONE_BRICKS))count++;
            var bodies=level.getEntitiesOfClass(MobileGolem.class,new AABB(pos).inflate(14),m->g.workerId().equals(m.worker())).size();
            line.append(" /"+i+"="+table.physicalSupply(bricks)+","+g.builder.load().getCount()+","+count+","+bodies+","+g.mobility.charge()+","+(int)g.workRpm()+","+(g.buildOrder()!=null?"job":"done")+","+g.status());
        }
        System.out.println(line);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) throws Exception {
        var s=event.getServer();
        if(!AwayQA.enabled(s))return;
        var op=Files.exists(action)?Files.readString(action).strip():"";
        boolean change=!op.equals(last);
        if(!change&&s.overworld().getGameTime()%10!=0)return;
        last=op;
        try {
            for(int x:new int[]{1616,1632,1664}) observe(s.overworld(),x,change?op:"");
        }catch(Throwable failure){System.out.println("BUILD1000 ERROR "+failure);failure.printStackTrace();}
    }
}
