package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class FieldKitchenGameTests {
    static final String FIRST="field/first_supper";
    static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private static ServerPlayer tester(GameTestHelper h,String name){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        var at=h.absolutePos(new BlockPos(2,2,2));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);p.setShiftKeyDown(false);
        p.setNoGravity(true);p.getFoodData().setFoodLevel(2);p.getFoodData().setSaturation(0);return p;
    }
    private static void craft(GameTestHelper h,ServerPlayer p,Item expected,Item... inputs){
        var menu=p.inventoryMenu;var grid=menu.getCraftSlots();grid.clearContent();menu.setCarried(ItemStack.EMPTY);
        for(int i=0;i<inputs.length;i++)if(inputs[i]!=null)grid.setItem(i,new ItemStack(inputs[i]));
        menu.slotsChanged(grid);
        h.assertTrue(menu.getSlot(0).getItem().is(expected)&&menu.getSlot(0).getItem().getCount()==1,"wrong preview for "+expected);
        menu.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(grid.isEmpty()&&menu.getCarried().is(expected)&&menu.getCarried().getCount()==1,"the real 2x2 menu did not consume and produce exactly once");
    }
    private static void noKitchenRecipe(GameTestHelper h, Item forbiddenResult,Item... inputs){
        List<ItemStack> s=new ArrayList<>();for(Item i:inputs)s.add(i==null?ItemStack.EMPTY:new ItemStack(i));
        while(s.size()<4)s.add(ItemStack.EMPTY);
        var in=CraftingInput.of(2,2,s);var l=h.getLevel();
        var match=l.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,in,l);
        h.assertTrue(match.isEmpty()||!match.get().value().assemble(in,l.registryAccess()).is(forbiddenResult),"invalid ingredients yielded "+forbiddenResult);
    }
    @GameTest(template="test_room",timeoutTicks=160)
    public static void fieldKitchenUsesRealTwoByTwoRecipes(GameTestHelper h){
        var p=tester(h,"Cookbook");
        var raw=FieldKitContent.SEED_PATTY.get();var cake=FieldKitContent.TOASTED_SEEDCAKE.get();
        var tin=FieldKitContent.MESS_TIN.get();var supper=FieldKitContent.PORTERS_SUPPER.get();
        craft(h,p,raw,Items.WHEAT_SEEDS,null,null,Items.WHEAT_SEEDS);
        noKitchenRecipe(h,raw,Items.WHEAT_SEEDS);noKitchenRecipe(h,raw,Items.WHEAT_SEEDS,Items.BEETROOT_SEEDS);
        noKitchenRecipe(h,raw,Items.WHEAT_SEEDS,Items.WHEAT_SEEDS,Items.WHEAT_SEEDS);
        craft(h,p,tin,Items.BOWL,null,Items.COPPER_INGOT);
        noKitchenRecipe(h,tin,Items.BOWL,Items.RAW_COPPER);noKitchenRecipe(h,tin,Items.COPPER_INGOT);
        for(Item filling:List.of(Items.BAKED_POTATO,Items.COOKED_COD,Items.COOKED_SALMON,Items.COOKED_CHICKEN,Items.COOKED_RABBIT))craft(h,p,supper,filling,tin,null,cake);
        for(Item invalid:List.of(Items.POTATO,Items.COD,Items.SALMON,Items.CHICKEN,Items.RABBIT,Items.COOKED_BEEF,Items.CARROT))
            noKitchenRecipe(h,supper,invalid,tin,cake);
        noKitchenRecipe(h,supper,tin,Items.BAKED_POTATO,raw);noKitchenRecipe(h,supper,Items.BOWL,Items.BAKED_POTATO,cake);
        h.assertTrue(p.getInventory().countItem(tin)==0 && !Copperline.has(p,FIRST),"crafting created spare tins or granted eating credit");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void ordinaryCookingMachinesAndRealCampfireToastOnePatty(GameTestHelper h){
        var p=tester(h,"CampCook");var l=h.getLevel();var raw=FieldKitContent.SEED_PATTY.get();var cake=FieldKitContent.TOASTED_SEEDCAKE.get();
        var pos=h.absolutePos(new BlockPos(3,2,3));var floor=pos.below();for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)l.setBlockAndUpdate(floor.offset(x,0,z),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(pos,Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT,true));var fire=(CampfireBlockEntity)l.getBlockEntity(pos);
        var fixture=new ItemStack(raw,2);p.setItemInHand(HAND,fixture);
        var recipe=fire.getCookableRecipe(fixture).orElseThrow();
        h.assertTrue(recipe.value().assemble(new SingleRecipeInput(fixture),l.registryAccess()).is(cake),"campfire recipe missing");
        p.gameMode.useItemOn(p,l,fixture,HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
        h.assertTrue(p.getMainHandItem().getCount()==1&&fire.getItems().stream().filter(s->s.is(raw)).count()==1,"campfire click did not take exactly one patty");
        // The fixture checks the ground pickup. Keep the cook outside vanilla auto-pickup range.
        p.setPos(pos.getX()+5.5,pos.getY(),pos.getZ()+.5);
        var furnacePos=pos.east(2);var smokerPos=pos.west(2);
        l.setBlockAndUpdate(furnacePos,Blocks.FURNACE.defaultBlockState());l.setBlockAndUpdate(smokerPos,Blocks.SMOKER.defaultBlockState());
        var furnace=(AbstractFurnaceBlockEntity)l.getBlockEntity(furnacePos);var smoker=(AbstractFurnaceBlockEntity)l.getBlockEntity(smokerPos);
        for(var block:List.of(furnace,smoker)){block.setItem(0,new ItemStack(raw));block.setItem(1,new ItemStack(Items.OAK_PLANKS));}
        h.runAtTickTime(10,()->h.assertTrue(fire.getItems().stream().anyMatch(s->s.is(raw))&&furnace.getItem(2).isEmpty(),"cooking finished immediately"));
        // Observe the native spawn before random collision escape can carry it off the small raised floor.
        // Keep the tick-ten assertion ahead of this sequence even if a cooking timer regresses to one tick.
        h.startSequence().thenIdle(11)
            .thenWaitUntil(()->h.assertTrue(fire.getItems().stream().allMatch(ItemStack::isEmpty),"cooked campfire meal did not leave the cooking slots"))
            .thenExecute(()->{
                var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(3),e->e.getItem().is(cake));
                h.assertTrue(drops.stream().mapToInt(e->e.getItem().getCount()).sum()==1,"lit campfire must produce one ordinary pickup");
            })
            .thenWaitUntil(()->{
                for(var block:List.of(furnace,smoker))h.assertTrue(block.getItem(0).isEmpty()&&block.getItem(2).is(cake)&&block.getItem(2).getCount()==1,"fueled appliance did not make one finished cake");
            })
            .thenExecute(()->h.assertTrue(!Copperline.has(p,FIRST),"cooking granted the meal advancement"))
            .thenSucceed();
    }
    private static void startMeal(GameTestHelper h,ServerPlayer p){
        var food=p.getMainHandItem();var result=p.gameMode.useItem(p,p.level(),food,HAND);
        h.assertTrue(result.consumesAction()&&p.isUsingItem(),"hungry player did not start eating "+food);
    }
    private static void finishMeal(GameTestHelper h,ServerPlayer p){
        int limit=p.getUseItemRemainingTicks()+5;
        for(int tick=0;tick<limit&&p.isUsingItem();tick++)p.doTick();
        h.assertTrue(!p.isUsingItem(),"normal eating animation never finished");
    }
    @GameTest(template="test_room",timeoutTicks=160)
    public static void eatingAndTinsFollowRealSurvivalUse(GameTestHelper h){
        var raw=FieldKitContent.SEED_PATTY.get();var cake=FieldKitContent.TOASTED_SEEDCAKE.get();
        var supper=FieldKitContent.PORTERS_SUPPER.get();var tin=FieldKitContent.MESS_TIN.get();var p=tester(h,"CakeTaster");
        p.setItemInHand(HAND,new ItemStack(raw));startMeal(h,p);finishMeal(h,p);
        h.assertTrue(p.getFoodData().getFoodLevel()==3&&p.getMainHandItem().isEmpty()&&!Copperline.has(p,FIRST),"raw patty must restore one point without granting cooked-food credit");
        p.getFoodData().setFoodLevel(20);p.setItemInHand(HAND,new ItemStack(cake,2));p.gameMode.useItem(p,p.level(),p.getMainHandItem(),HAND);
        h.assertTrue(!p.isUsingItem()&&p.getMainHandItem().getCount()==2&&!Copperline.has(p,FIRST),"full player ate or earned credit");
        p.getFoodData().setFoodLevel(2);startMeal(h,p);p.doTick();p.releaseUsingItem();
        h.assertTrue(p.getMainHandItem().getCount()==2&&p.getFoodData().getFoodLevel()==2&&!Copperline.has(p,FIRST),"cancelled meal consumed food or gave credit");
        startMeal(h,p);finishMeal(h,p);
        h.assertTrue(p.getFoodData().getFoodLevel()==5&&p.getMainHandItem().getCount()==1&&Copperline.has(p,FIRST),"finished cake must restore three points and grant the fact");
        var q=tester(h,"TinTaster");q.setItemInHand(HAND,new ItemStack(supper,2));
        startMeal(h,q);finishMeal(h,q);
        h.assertTrue(q.getFoodData().getFoodLevel()==11&&q.getMainHandItem().is(supper)&&q.getMainHandItem().getCount()==1&&q.getInventory().countItem(tin)==1&&Copperline.has(q,FIRST),"first supper must restore nine points and return one tin from a stack");
        q.getFoodData().setFoodLevel(2);startMeal(h,q);finishMeal(h,q);
        h.assertTrue(q.getMainHandItem().is(tin)&&q.getFoodData().getFoodLevel()==11&&q.getInventory().countItem(tin)==2&&q.getInventory().countItem(supper)==0,"last supper did not replace itself with the second tin");
        q.gameMode.useItem(q,q.level(),q.getMainHandItem(),HAND);
        h.assertTrue(!q.isUsingItem()&&q.getInventory().countItem(tin)==2,"empty tins can be eaten or mint another tin");
        var full=tester(h,"NoBagSpace");for(int i=0;i<36;i++)full.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));full.setItemInHand(HAND,new ItemStack(supper,2));
        startMeal(h,full);finishMeal(h,full);
        var dropped=h.getLevel().getEntitiesOfClass(ItemEntity.class,full.getBoundingBox().inflate(2),e->e.getItem().is(tin));
        h.assertTrue(full.getMainHandItem().getCount()==1&&full.getInventory().countItem(tin)==0&&dropped.stream().mapToInt(e->e.getItem().getCount()).sum()==1,"full pack must drop exactly one reusable tin when one meal remains");
        h.succeed();
    }
}
