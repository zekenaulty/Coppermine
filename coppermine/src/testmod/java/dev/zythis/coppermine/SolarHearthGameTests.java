package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.SolarTierGameTests.charged;

/** Solar Hearths: glowstone-lit panels, a thermal cell and an emitter in one block, in four tiers, with no sky needed. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class SolarHearthGameTests {
    /** A hearth sealed in stone on every side, with a Basin on top. */
    static SolarHearthEntity buried(GameTestHelper h,BlockPos rel,net.minecraft.world.level.block.Block hearth){
        var l=h.getLevel();var at=h.absolutePos(rel);
        for(var d:Direction.values())l.setBlockAndUpdate(at.relative(d),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(at,hearth.defaultBlockState());
        l.setBlockAndUpdate(at.above(),AllBlocks.BASIN.getDefaultState());
        return (SolarHearthEntity)l.getBlockEntity(at);
    }

    @GameTest(template="test_room",batch="solar_hearth_night",timeoutTicks=200)
    public static void aBuriedHearthRunsKindledAtMidnight(GameTestHelper h){
        var l=h.getLevel();l.setDayTime(18000L);
        var hearth=buried(h,new BlockPos(3,2,3),SolarThermalContent.HEARTH.get());var at=hearth.getBlockPos();
        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(SolarThermalNetwork.solarFactor(l)==0f,"it should be night");
            h.assertTrue(hearth.heatLevel()==HeatLevel.KINDLED,"a sealed 10 kW hearth should run Kindled at night, got "+hearth.heatLevel()+" · "+hearth.status().getString());
            h.assertTrue(BasinBlockEntity.getHeatLevelOf(l.getBlockState(at))==HeatLevel.KINDLED,"the basin does not see the heat");
            h.assertTrue(BoilerHeater.findHeat(l,at,l.getBlockState(at))==1.0f,"a boiler would not see the heat");
            h.assertTrue(hearth.storedJoules()>0,"10 kW against a 9 kW load should bank the last kilowatt");
        }).thenExecute(()->l.setDayTime(6000L)).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void aWrenchCapHoldsABigHearthAtKindledAndBanksTheRest(GameTestHelper h){
        var l=h.getLevel();
        var hearth=buried(h,new BlockPos(3,2,3),SolarThermalContent.CONCENTRATED_HEARTH.get());var at=hearth.getBlockPos();
        h.startSequence()
            .thenWaitUntil(()->h.assertTrue(hearth.heatLevel()==HeatLevel.SEETHING,"a 40 kW hearth should seethe, got "+hearth.heatLevel()))
            .thenExecute(()->{hearth.setCap(HeatLevel.KINDLED);SolarThermalNetwork.markDirty(l,at);})
            .thenWaitUntil(()->h.assertTrue(hearth.heatLevel()==HeatLevel.KINDLED,"capped hearth should drop to Kindled, got "+hearth.heatLevel()))
            .thenExecute(()->hearth.setStoredJoules(0))
            .thenIdle(40)
            // 40 kW less 9 kW: 31 kW for two seconds is 62 kJ, where a Seething load would leave 32 kJ.
            .thenExecute(()->h.assertTrue(hearth.storedJoules()>50_000,"capped hearth should bank its surplus: "+hearth.storedJoules()))
            .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void redstonePausesAHearthAndBanksItsHeat(GameTestHelper h){
        var l=h.getLevel();
        var hearth=buried(h,new BlockPos(3,2,3),SolarThermalContent.HEARTH.get());var at=hearth.getBlockPos();
        hearth.setStoredJoules(100_000L);
        l.setBlockAndUpdate(at.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.succeedWhen(()->{
            h.assertTrue(hearth.heatLevel()==HeatLevel.NONE,"redstone should pause the emitter");
            h.assertTrue(hearth.storedJoules()>110_000L,"a paused hearth should bank its whole output: "+hearth.storedJoules());
        });
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void aHearthFeedsAReceiverOverAConduit(GameTestHelper h){
        var l=h.getLevel();
        var hearth=buried(h,new BlockPos(2,2,3),SolarThermalContent.CONCENTRATED_HEARTH.get());var at=hearth.getBlockPos();
        l.setBlockAndUpdate(at.east(),SolarThermalContent.CONDUIT.get().defaultBlockState());
        l.setBlockAndUpdate(at.east(2),SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var receiver=(SolarHeatReceiverEntity)l.getBlockEntity(at.east(2));
        // 40 kW shared by two receivers: 20 kW each holds Kindled, not Seething.
        h.succeedWhen(()->h.assertTrue(receiver.heatLevel()==HeatLevel.KINDLED&&hearth.heatLevel()==HeatLevel.KINDLED,
            "hearth "+hearth.heatLevel()+", receiver "+receiver.heatLevel()));
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void hearthTiersPackFourAndCarryTheirHeat(GameTestHelper h){
        var l=h.getLevel();var regs=l.registryAccess();
        var tiers=SolarThermalContent.HEARTHS;
        for(int i=1;i<tiers.size();i++){
            var lo=tiers.get(i-1).get();var hi=tiers.get(i).get();
            h.assertTrue(hi.kilowatts==4*lo.kilowatts&&hi.cells==4*lo.cells,hi+" is not four of "+lo);
        }
        h.assertTrue(SolarThermalContent.HEARTH.get().kilowatts==10,"a first hearth gives 10 kW");
        var plan=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/concentrated_solar_hearth")).orElseThrow().value();
        var items=new ArrayList<ItemStack>();long expected=0;int n=0;
        for(var in:plan.getIngredients()){
            if(in.isEmpty()){items.add(ItemStack.EMPTY);continue;}
            var s=in.getItems()[0].copy();
            if(s.is(SolarThermalContent.HEARTH.get().asItem())){long j=500_000L+(n++)*1_000L;expected+=j;s=charged(SolarThermalContent.HEARTH.get(),j);}
            items.add(s);
        }
        h.assertTrue(n==4,"a concentrated hearth should take four hearths, took "+n);
        var input=CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),items);
        h.assertTrue(plan.matches(input,l)&&plan.blockers(Integer.MAX_VALUE,input,regs)==0,"charged hearths were refused");
        var made=plan.assemble(input,regs);
        var at=h.absolutePos(new BlockPos(3,2,3));l.setBlockAndUpdate(at,SolarThermalContent.CONCENTRATED_HEARTH.get().defaultBlockState());
        var hearth=(SolarHearthEntity)l.getBlockEntity(at);hearth.applyComponentsFromItemStack(made);
        h.assertTrue(hearth.storedJoules()==expected,"stored heat "+hearth.storedJoules()+" expected "+expected);
        h.assertTrue((plan.missing(0)&IntegrationPlan.Mastery.SOLAR.bit)!=0,"hearth compression must need the solar lesson");
        var master=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/master_solar_hearth")).orElseThrow().value();
        h.assertTrue(master.getIngredients().stream().filter(in->in.test(new ItemStack(Items.DIAMOND))).count()==4,"master hearth takes four diamonds");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aFirstHearthIsCraftedFromPartsBeforeBrass(GameTestHelper h){
        var rm=h.getLevel().getRecipeManager();
        var hearth=rm.byKey(Copperline.id("solar_hearth")).orElseThrow().value();
        var emitter=rm.byKey(Copperline.id("glowstone_core")).orElseThrow().value();
        h.assertTrue(hearth.getIngredients().stream().filter(in->in.test(new ItemStack(SolarThermalContent.SOLAR_PANEL_ITEM.get()))).count()==6,"six panels");
        h.assertTrue(hearth.getIngredients().stream().anyMatch(in->in.test(new ItemStack(SolarThermalContent.GLOWSTONE_CORE.get()))),"a glowstone core");
        h.assertTrue(emitter.getIngredients().stream().filter(in->in.test(new ItemStack(Items.GLOWSTONE_DUST))).count()==4,"four glowstone dust");
        // Nothing in either recipe is brass: the first hearth is how a start with no sky (Stone Block) reaches Kindled.
        for(var in:hearth.getIngredients())for(var s:in.getItems())h.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("brass"),"brass in the hearth recipe");
        for(var in:emitter.getIngredients())for(var s:in.getItems())h.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains("brass"),"brass in the core recipe");
        h.succeed();
    }
}
