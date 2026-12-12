package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.AdvancedWorksGameTests.item;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class GolemFabricationGameTests {
    @GameTest(template="test_room",timeoutTicks=200)
    public static void anArtisanFabricatesOnlyWithTheProgrammingPlayersLesson(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var golem=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var operator=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Foundry"));
        var kiln=item("mycraft:integrated_kiln");
        golem.select(new ItemStack(Items.BEDROCK),null);
        h.assertTrue(golem.mode()!=ArtisanGolemEntity.Mode.TOOLING,"unrecognised output switched to tool maintenance");
        put(golem.buffer(),"minecraft:chest",1);put(table,"minecraft:chest",2);
        put(golem.buffer(),"minecraft:copper_ingot",2);put(table,"minecraft:hopper",3);
        put(table,"minecraft:furnace",1);
        golem.commission(operator);golem.select(new ItemStack(kiln),null);
        h.startSequence().thenIdle(24).thenExecute(()->{
            h.assertTrue(golem.mode()==ArtisanGolemEntity.Mode.CRAFTING&&golem.status().contains("lesson"),"wrong blocker · "+golem.status());
            h.assertTrue(table.countItem(Items.HOPPER)==3&&golem.buffer().countItem(Items.CHEST)==1,"locked order spent stock");
            Copperline.data(operator).putInt("FabricationKnowledge",IntegrationPlan.Mastery.KILN.bit);
            golem.commission(operator);golem.select(new ItemStack(kiln),null);
        }).thenWaitUntil(()->h.assertTrue(table.countItem(kiln)==1,"waiting for fabrication from split stock · "+golem.status()))
          .thenExecute(()->{
              h.assertTrue(table.countItem(Items.HOPPER)==0&&table.countItem(Items.CHEST)==0&&golem.buffer().countItem(Items.CHEST)==0,"constituents not paid exactly");
              operator.discard();
          }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void aMixerPreservesThermalChargeWhenFabricating(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var mixer=AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        var operator=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Heatworker"));
        Copperline.data(operator).putInt("FabricationKnowledge",IntegrationPlan.Mastery.SOLAR.bit);
        var cell=item("mycraft:insulated_thermal_cell");
        put(table,"mycraft:insulated_thermal_cell",4);
        var charged=new ItemStack(cell);
        var charge=new CompoundTag();charge.putLong("StoredJoules",127);
        charged.set(FanModuleContent.CARGO.get(),CustomData.of(charge));
        table.depositDrawer(-1,charged,false);
        put(table,"minecraft:redstone",2);put(table,"minecraft:quartz",2);
        var result=item("mycraft:reinforced_thermal_cell");
        mixer.commission(operator);mixer.select(new ItemStack(result),null);
        h.succeedWhen(()->{
            var made=table.tryWithdrawMatching(s->s.is(result),1);
            h.assertTrue(!made.isEmpty(),"waiting for commissioned cell · "+mixer.status());
            var data=made.get(FanModuleContent.CARGO.get());
            h.assertTrue(data!=null&&data.copyTag().getLong("StoredJoules")==127,"lost paid charge");
            h.assertTrue(table.countItem(cell)==0&&table.countItem(Items.QUARTZ)==0,"charged fabrication did not pay ingredients");
            operator.discard();
        });
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void aPackedConstituentBlocksWithoutSpendingItsNeighbors(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var golem=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var operator=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Custodian"));
        Copperline.data(operator).putInt("FabricationKnowledge",IntegrationPlan.Mastery.KILN.bit);
        var packed=new ItemStack(Items.CHEST);var contents=new CompoundTag();contents.putInt("LegacyCargo",7);
        packed.set(FanModuleContent.CARGO.get(),CustomData.of(contents));
        table.depositDrawer(-1,packed,false);
        put(table,"minecraft:chest",2);put(table,"minecraft:hopper",3);put(table,"minecraft:copper_ingot",2);put(table,"minecraft:furnace",1);
        var kiln=item("mycraft:integrated_kiln");
        golem.commission(operator);golem.select(new ItemStack(kiln),null);
        h.startSequence().thenIdle(30).thenExecute(()->{
            h.assertTrue(golem.status().contains("unpack")&&table.countItem(Items.HOPPER)==3&&table.countItem(Items.CHEST)==3,"unsafe constituent was spent · "+golem.status());
            put(table,"minecraft:chest",1);
        }).thenWaitUntil(()->h.assertTrue(table.countItem(kiln)==1,"new clean chest did not unblock order · "+golem.status()))
          .thenExecute(()->{
              var returned=table.tryWithdrawMatching(s->ItemStack.isSameItemSameComponents(s,packed),1);
              h.assertTrue(!returned.isEmpty()&&table.countItem(Items.CHEST)==0,"wrong chest was consumed");
              operator.discard();
          }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void anArtisanReservesOverlappingPartsAcrossBothDrawers(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var golem=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        put(golem.buffer(),"minecraft:oak_planks",1);put(table,"minecraft:birch_planks",1);
        var ingredients=List.of(Ingredient.of(ItemTags.PLANKS),Ingredient.of(Items.OAK_PLANKS));
        var missing=WorkshopPlanner.shortOf(golem.buffer(),ingredients);
        h.assertTrue(missing.size()==1,"one oak plank was counted twice by the subcraft planner");
        var stock=golem.stock(table);
        h.assertTrue(stock.transform(ingredients,List.of(new ItemStack(Items.STICK)),true),"cannot simulate split payment");
        h.assertTrue(golem.buffer().countItem(Items.OAK_PLANKS)==1&&table.countItem(Items.BIRCH_PLANKS)==1,"simulation mutated stock");
        h.assertTrue(stock.transform(ingredients,List.of(new ItemStack(Items.STICK)),false),"cannot pay exact planks from split stock");
        h.assertTrue(golem.buffer().countItem(Items.STICK)==1&&table.countItem(Items.BIRCH_PLANKS)==0&&golem.buffer().countItem(Items.OAK_PLANKS)==0,"incorrect paid balance");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=240)
    public static void aMixerMakesTheFourthMillBeforeFabricatingTheAdvancedMill(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var mixer=AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        var operator=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Millwright"));
        Copperline.data(operator).putInt("FabricationKnowledge",IntegrationPlan.Mastery.GEARED.bit);
        put(table,"mycraft:compact_water_mill",3);put(table,"create:water_wheel",4);
        put(table,"create:shaft",2);put(table,"mycraft:five_stage_gear_train",1);
        put(table,"create:andesite_casing",1);put(table,"create:gearbox",5);put(table,"minecraft:water_bucket",1);
        var result=item("mycraft:advanced_compact_water_mill");
        mixer.commission(operator);mixer.select(new ItemStack(result),null);
        h.succeedWhen(()->{
            h.assertTrue(table.countItem(result)==1,"waiting for nested mill plan · "+mixer.status());
            h.assertTrue(mixer.subCrafts()==1&&table.countItem(Items.BUCKET)==1&&table.countItem(item("create:gearbox"))==0,
                "nested fabrication lost its bucket or spent an extra gearbox");
            operator.discard();
        });
    }
}
