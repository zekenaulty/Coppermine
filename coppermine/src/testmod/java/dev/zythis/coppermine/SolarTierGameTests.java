package dev.zythis.coppermine;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

/** Compressed solar panels (x4 a tier) and thermal cells (x5 a tier). */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class SolarTierGameTests {
    static void clearSky(GameTestHelper h,BlockPos pos){
        var l=h.getLevel();int top=Math.min(l.getMaxBuildHeight()-1,pos.getY()+32);
        for(int y=pos.getY()+1;y<=top;y++){var at=new BlockPos(pos.getX(),y,pos.getZ());if(!l.isEmptyBlock(at))l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());}
    }
    static ItemStack charged(net.minecraft.world.level.block.Block cell,long joules){
        var s=new ItemStack(cell);var tag=new CompoundTag();tag.putLong("StoredJoules",joules);s.set(FanModuleContent.CARGO.get(),CustomData.of(tag));return s;
    }

    @GameTest(template="test_room",batch="solar_tier_day",timeoutTicks=100)
    public static void compressedPanelsCountAsTheirBasePanels(GameTestHelper h){
        var l=h.getLevel();l.setDayTime(6000L);l.setWeatherParameters(6000,0,false,false);
        var a=h.absolutePos(new BlockPos(1,46,1));
        l.setBlockAndUpdate(a,SolarThermalContent.MASTER_PANEL.get().defaultBlockState());
        l.setBlockAndUpdate(a.east(),SolarThermalContent.RADIANT_PANEL.get().defaultBlockState());
        l.setBlockAndUpdate(a.east(2),SolarThermalContent.CONCENTRATED_PANEL.get().defaultBlockState());
        l.setBlockAndUpdate(a.east(3),SolarThermalContent.SOLAR_PANEL.get().defaultBlockState());
        for(int i=0;i<4;i++)clearSky(h,a.east(i));
        h.succeedWhen(()->{
            var s=SolarThermalNetwork.inspect(l,a);
            h.assertTrue(s.totalPanels()==64+16+4+1&&s.clearPanels()==85,"panel equivalents "+s.clearPanels()+"/"+s.totalPanels());
            int expected=Math.round(85*SolarThermalNetwork.WATTS_PER_PANEL*SolarThermalNetwork.solarFactor(l));
            h.assertTrue(s.solarWatts()==expected&&expected>40_000,"solar watts "+s.solarWatts()+" expected "+expected);
        });
    }

    @GameTest(template="test_room",batch="solar_tier_day",timeoutTicks=200)
    public static void aCompressedCellHoldsAndAcceptsFiveTimesPerTier(GameTestHelper h){
        var l=h.getLevel();l.setDayTime(6000L);l.setWeatherParameters(6000,0,false,false);
        var a=h.absolutePos(new BlockPos(1,46,4));
        l.setBlockAndUpdate(a,SolarThermalContent.MASTER_PANEL.get().defaultBlockState());clearSky(h,a);
        l.setBlockAndUpdate(a.east(),SolarThermalContent.CONDUIT.get().defaultBlockState());
        l.setBlockAndUpdate(a.east(2),SolarThermalContent.INDUSTRIAL_CELL.get().defaultBlockState());
        var cell=(InsulatedThermalCellEntity)l.getBlockEntity(a.east(2));
        h.assertTrue(cell.capacity()==25*SolarThermalNetwork.CELL_CAPACITY_JOULES&&cell.maxChargeWatts()==25L*SolarThermalNetwork.CELL_MAX_CHARGE_WATTS,"industrial cell is not 25 cells");
        h.assertTrue(cell.insertJoules(10*SolarThermalNetwork.CELL_CAPACITY_JOULES)==10*SolarThermalNetwork.CELL_CAPACITY_JOULES,"could not hold ten base cells of heat");
        cell.setStoredJoules(0);
        long[] start={-1};
        h.onEachTick(()->{if(start[0]<0&&cell.storedJoules()>0)start[0]=h.getTick();});
        h.succeedWhen(()->{
            h.assertTrue(start[0]>=0&&h.getTick()-start[0]>=40,"waiting for two seconds of charging");
            // A single base cell takes at most 24 kW: 48 kJ in two seconds. A 64-panel array into 25 cells must beat that.
            h.assertTrue(cell.storedJoules()>48_000,"compressed cell charged no faster than one base cell: "+cell.storedJoules()+" J");
        });
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void compressingCellsAddsTheirStoredHeat(GameTestHelper h){
        var l=h.getLevel();var regs=l.registryAccess();
        var plan=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/reinforced_thermal_cell")).orElseThrow().value();
        var items=new ArrayList<ItemStack>();long expected=0;int n=0;
        for(var in:plan.getIngredients()){
            if(in.isEmpty()){items.add(ItemStack.EMPTY);continue;}
            var s=in.getItems()[0].copy();
            if(s.is(SolarThermalContent.THERMAL_CELL_ITEM.get())){long j=1_000_000L+(n++)*100_000L;expected+=j;s=charged(SolarThermalContent.THERMAL_CELL.get(),j);}
            items.add(s);
        }
        h.assertTrue(n==5,"a reinforced cell should take five cells, took "+n);
        var input=CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),items);
        h.assertTrue(plan.matches(input,l)&&plan.blockers(Integer.MAX_VALUE,input,regs)==0,"charged cells were refused");
        var made=plan.assemble(input,regs);
        var at=h.absolutePos(new BlockPos(3,2,3));l.setBlockAndUpdate(at,SolarThermalContent.REINFORCED_CELL.get().defaultBlockState());
        var cell=(InsulatedThermalCellEntity)l.getBlockEntity(at);cell.applyComponentsFromItemStack(made);
        h.assertTrue(cell.storedJoules()==expected,"stored heat "+cell.storedJoules()+" expected "+expected);
        h.assertTrue((plan.missing(0)&IntegrationPlan.Mastery.SOLAR.bit)!=0,"compression must need the solar lesson");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void masterTiersNeedDiamonds(GameTestHelper h){
        // The master panel takes four diamonds; the master cell two (plus two obsidian for insulation).
        for(var e:java.util.Map.of("master_solar_panel",4L,"master_thermal_cell",2L).entrySet()){
            var plan=(IntegrationPlan)h.getLevel().getRecipeManager().byKey(Copperline.id("integration/"+e.getKey())).orElseThrow().value();
            long diamonds=plan.getIngredients().stream().filter(in->in.test(new ItemStack(Items.DIAMOND))).count();
            h.assertTrue(diamonds==e.getValue(),e.getKey()+" takes "+diamonds+" diamonds");
        }
        h.succeed();
    }
}
