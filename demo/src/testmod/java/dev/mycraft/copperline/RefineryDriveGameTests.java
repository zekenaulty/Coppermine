package dev.mycraft.copperline;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class RefineryDriveGameTests {
    @GameTest(template="test_room",timeoutTicks=3030)
    public static void sustainedSourceAgainstQuarryAt32(GameTestHelper h){ compare(h,32); }
    @GameTest(template="test_room",timeoutTicks=3030)
    public static void sustainedSourceAgainstQuarryAt128(GameTestHelper h){ compare(h,128); }
    @GameTest(template="test_room",timeoutTicks=3030)
    public static void sustainedSourceAgainstQuarryAt256(GameTestHelper h){ compare(h,256); }

    /** The native quarry is continuously fed; the advanced plant pays for its own drilling. */
    private static void compare(GameTestHelper h,int rpm){
        var level=h.getLevel();
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(2,3,2),rpm);
        plant.deepslateEnabled=false;plant.refiningEnabled=false;
        var pos=h.absolutePos(new BlockPos(6,3,5));
        level.setBlockAndUpdate(pos,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        var quarry=(QuarryRefineryEntity)level.getBlockEntity(pos);
        RollCrusherGameTests.motor(level,pos.west(),Direction.EAST,rpm);
        var mineral=AdvancedWorksGameTests.item("mycraft:copper_fines");
        var in=quarry.itemPort(Direction.UP);var out=quarry.itemPort(Direction.DOWN);
        int period=1+Math.ceilDiv(250,rpm/16);
        long[] counts=new long[2],warm=new long[2],first={-1,-1};
        h.onEachTick(()->{
            if(Math.abs(quarry.getSpeed())!=rpm||Math.abs(plant.getSpeed())!=rpm)return;
            long tick=h.getTick();
            in.insertItem(0,new ItemStack(Items.COBBLESTONE,64),false);
            for(int i=0;i<out.getSlots();i++){
                var item=out.extractItem(i,64,false);
                if(item.is(mineral))counts[0]+=item.getCount();
            }
            counts[1]=plant.sourceCharges();
            for(int i=0;i<2;i++)if(first[i]<0&&counts[i]>0)first[i]=tick;
            if(tick==500)System.arraycopy(counts,0,warm,0,2);
            if(tick!=2900)return;
            long base=counts[0]-warm[0],advanced=counts[1]-warm[1];
            h.assertTrue(first[0]>0&&first[1]>first[0],"first delivered basic / advanced "+first[0]+"/"+first[1]);
            double target=2400.0/period;
            h.assertTrue(Math.abs(base-target)<=1.01&&Math.abs(advanced-target*.85)<=1.01,
                "rate mismatch at "+rpm+" RPM: "+base+" / "+advanced+" in 2400 ticks, predicted "+target+" / "+target*.85);
            h.assertTrue(plant.table().countItem(mineral)==counts[1],"one guaranteed copper fine owed per completed source charge");
            LogUtils.getLogger().info("REFINERY_RATE rpm={} ticks=2400 basic={} advanced={} first_basic_tick={} first_advanced_tick={} basic_SU={} advanced_SU={} copper_fines_total={}",
                rpm,base,advanced,first[0],first[1],quarry.calculateStressApplied()*rpm,plant.calculateStressApplied()*rpm,plant.table().countItem(mineral));
            h.succeed();
        });
    }
    private static AdvancedRefineryEntity fullBrass(GameTestHelper h,BlockPos at){
        var p=AdvancedWorksGameTests.plant(h,at,256);
        p.deepslateEnabled=false;
        StorageMatrixGameTests.room(p.table(),new ItemStack(Items.IRON_INGOT),10000);
        p.meshes.insertItem(RefineryMesh.BRASS.ordinal()-1,RefineryMesh.BRASS.sample(),false);
        float base=p.calculateStressApplied();
        for(int credits:new int[]{1,2,4,8,8,8})h.assertTrue(p.fitCogCore(credits),"wanted real socket "+credits);
        h.assertTrue(p.driveMultiplier()==32&&p.calculateStressApplied()==32*base,"cores must carry the extra stress");
        for(int credits:new int[]{0,1,2,4,8,16})h.assertTrue(!p.fitCogCore(credits),"overfilled drive");
        return p;
    }

    private static final class BrassTrace {
        final AdvancedRefineryEntity p;
        final long[] count=new long[5];
        final java.util.ArrayDeque<String> history=new java.util.ArrayDeque<>();
        int high,holds;
        long first,base;
        BrassTrace(AdvancedRefineryEntity p){this.p=p;}
        void observe(GameTestHelper h){
            long tick=h.getTick();
            if(tick<100)return;
            if(tick==100)base=p.sourceCharges();
            int slot=(int)(tick%5);
            long five=p.sourceCharges()-count[slot];
            count[slot]=p.sourceCharges();
            int groups=p.table().occupiedDrawerGroups();
            high=Math.max(high,groups);
            boolean held=p.status().startsWith("Output held");
            if(held)holds++;
            if(first==0){
                String blocked="";
                if(held){
                    var data=new CompoundTag();p.writeModule(data,h.getLevel().registryAccess());
                    blocked=" pending="+data.getList("CobbleProducts",10)+" blocked="+p.overflowView().getList("Blocked",10);
                }
                history.add(tick+" charges="+p.sourceCharges()+" rpm="+p.getSpeed()+" stress="+p.networkLoad()+"/"+p.networkBudget()
                    +" overstressed="+p.isOverStressed()+" paused="+p.redstonePaused()+" groups="+groups+" state="+p.status()
                    +" ticking="+h.getLevel().getChunkSource().isPositionTicking(new net.minecraft.world.level.ChunkPos(p.getBlockPos()).toLong())+blocked);
                if(history.size()>6)history.removeFirst();
                if(tick>=105&&five!=8){
                    first=tick;
                    LogUtils.getLogger().warn("BRASS_GAP at={} delta={} history={}",p.getBlockPos(),five,history);
                    var data=new CompoundTag();p.writeModule(data,h.getLevel().registryAccess());
                    LogUtils.getLogger().warn("BRASS_STATE {}",data);
                }
            }
            if(tick==1200)LogUtils.getLogger().info("BRASS_TRACE at={} groups={}/{} holds={} first={} charges={} drops={}",p.getBlockPos(),
                high,p.table().drawerSlots(),holds,first,p.sourceCharges()-base,p.caughtDrops());
        }
    }

    @GameTest(template="test_room",timeoutTicks=1300)
    public static void fullDriveOnBrassDeliversEightRareShardsPerSecondOnAverage(GameTestHelper h){
        var p=fullBrass(h,new BlockPos(3,3,3));
        var probes=new java.util.ArrayList<BrassTrace>();
        probes.add(new BrassTrace(p));
        for(int x:new int[]{3,6})for(int z:new int[]{1,3,5}){
            if(x==3&&z==3)continue;
            var other=fullBrass(h,new BlockPos(x,3,z));
            probes.add(new BrassTrace(other));
        }
        long[] start={0},warmShards={0},warmIron={0};
        h.onEachTick(()->{
            probes.forEach(v->v.observe(h));
            if(h.getTick()==100){start[0]=p.sourceCharges();warmShards[0]=p.table().countItem(Items.AMETHYST_SHARD);warmIron[0]=p.table().countItem(Items.IRON_INGOT);}
            if(h.getTick()!=1200)return;
            long charges=p.sourceCharges()-start[0],rare=p.table().countItem(Items.AMETHYST_SHARD)-warmShards[0];
            long iron=p.table().countItem(Items.IRON_INGOT)-warmIron[0];
            h.assertTrue(Math.abs(charges-1760)<=1,"32x charges over 55 s: "+charges+" · "+p.status());
            h.assertTrue(rare>=330&&rare<=660,"rare payout outside 6–12/s over the sample: "+rare);
            h.assertTrue(Math.abs(iron-charges*2.0/9)<=12,"finishing stages fell behind the upgraded source: "+iron+" iron from "+charges+" charges");
            LogUtils.getLogger().info("REFINERY_PEAK ticks=1100 cobble={} brass_amethyst={} shards_per_second={} finished_iron_ingots={} SU={}",charges,rare,rare/55.0,iron,p.calculateStressApplied()*256);
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void speedCorePackingLegacyProgressAndBrakes(GameTestHelper h){
        var p=AdvancedWorksGameTests.plant(h,new BlockPos(3,3,3),256);
        p.deepslateEnabled=false;p.refiningEnabled=false;
        var regs=h.getLevel().registryAccess();
        var legacy=new CompoundTag();p.writeModule(legacy,regs);
        legacy.putFloat("CobbleWork",11423*.5f);p.readModule(legacy,regs);
        var first=new long[]{-1};var frozen=new CompoundTag();
        h.onEachTick(()->{
            if(p.sourceCharges()>0&&first[0]<0)first[0]=h.getTick();
        });
        h.runAfterDelay(46,()->{
            h.assertTrue(first[0]>=28&&first[0]<=42,"legacy half charge should finish after half a cold start: "+first[0]);
            p.fitCogCore(4);
            h.getLevel().setBlockAndUpdate(p.getBlockPos().south(),Blocks.REDSTONE_BLOCK.defaultBlockState());
            p.writeModule(frozen,regs);
        });
        h.runAfterDelay(68,()->{
            var later=new CompoundTag();p.writeModule(later,regs);
            h.assertTrue(frozen.equals(later),"redstone advanced a held charge");
            var kit=new ItemStack(AdvancedWorksContent.REFINERY.get());kit.applyComponents(p.collectComponents());
            var pos=p.getBlockPos();h.getLevel().setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(pos,AdvancedWorksContent.REFINERY.get().defaultBlockState());
            var next=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(pos);next.applyComponentsFromItemStack(kit);
            var restored=new CompoundTag();next.writeModule(restored,regs);
            h.assertTrue(frozen.equals(restored)&&next.driveMultiplier()==5,"packed core, stock or fractional progress changed");
            h.assertTrue(next.removeCogCore(4)&&!next.removeCogCore(4)&&next.driveMultiplier()==1,"incorrect refund state");
            h.getLevel().removeBlock(pos.south(),false);
            h.succeedWhen(()->h.assertTrue(next.sourceCharges()>p.sourceCharges(),"refinery did not resume its stored lap"));
        });
    }
}
