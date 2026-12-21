package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.*;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import java.util.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class OreAssayMachineGameTests {
    static Item id(String key){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(key)).orElseThrow(()->new IllegalArgumentException(key));}
    static Item fines(String metal){return id("coppermine:"+metal+"_fines");}
    static Item grain(String metal){return id("coppermine:washed_"+metal+"_grain");}
    static Item nugget(String metal){return id((metal.equals("iron")||metal.equals("gold")?"minecraft:":"create:")+metal+"_nugget");}
    static int count(IItemHandler h,Item i){int n=0;for(int s=0;s<h.getSlots();s++)if(h.getStackInSlot(s).is(i))n+=h.getStackInSlot(s).getCount();return n;}
    static ItemStack remove(IItemHandler h,Item i,int n){for(int s=0;s<h.getSlots();s++)if(h.getStackInSlot(s).is(i))return h.extractItem(s,n,false);return ItemStack.EMPTY;}
    static void insert(GameTestHelper h,IItemHandler inv,ItemStack stack,int n){h.assertTrue(stack.getCount()==n,"wrong number passed through the machine");h.assertTrue(ItemHandlerHelper.insertItemStacked(inv,stack,false).isEmpty(),"machine refused "+stack);}
    static CreativeMotorBlockEntity motor(ServerLevel l,BlockPos p,Direction facing){
        l.setBlockAndUpdate(p,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,facing));
        var motor=(CreativeMotorBlockEntity)l.getBlockEntity(p);motor.generatedSpeed.setValue(128);return motor;
    }
    @GameTest(template="test_room",timeoutTicks=540)
    public static void millThreePassesFromOneCobblestoneToIronAndFlint(GameTestHelper h){
        var l=h.getLevel();var m=h.absolutePos(new BlockPos(3,3,3));l.setBlockAndUpdate(m,AllBlocks.MILLSTONE.getDefaultState());
        var mill=(MillstoneBlockEntity)l.getBlockEntity(m);var inv=l.getCapability(Capabilities.ItemHandler.BLOCK,m,Direction.UP);
        l.setBlockAndUpdate(m.above(),Blocks.HOPPER.defaultBlockState());var feed=(Container)l.getBlockEntity(m.above());feed.setItem(0,new ItemStack(Items.COBBLESTONE));
        h.startSequence().thenIdle(25).thenExecute(()->{
            h.assertTrue(mill.getSpeed()==0&&feed.isEmpty()&&count(inv,Items.COBBLESTONE)==1&&count(inv,Items.SAND)==0,"hopper could not load unpowered mill or idle mill produced sand");
            motor(l,m.below(),Direction.UP);
        }).thenWaitUntil(()->h.assertTrue(count(inv,Items.SAND)==1,"mill not yet through first pass; speed="+mill.getSpeed()))
        .thenExecute(()->{h.assertTrue(count(inv,Items.COBBLESTONE)==0&&count(inv,Items.GRAVEL)==0,"first pass retained cobble or skipped sand");insert(h,inv,remove(inv,Items.SAND,1),1);})
        .thenWaitUntil(()->h.assertTrue(count(inv,Items.GRAVEL)==1,"second pass has no gravel"))
        .thenExecute(()->{h.assertTrue(count(inv,Items.SAND)==0,"second pass retained sand");insert(h,inv,remove(inv,Items.GRAVEL,1),1);})
        .thenWaitUntil(()->h.assertTrue(count(inv,fines("iron"))==1,"gravel has not milled into an iron fine"))
        .thenExecute(()->{h.assertTrue(count(inv,Items.FLINT)==1&&count(inv,Items.GRAVEL)==0,"missing flint or leftover gravel");
            int all=0;for(int s=0;s<inv.getSlots();s++)all+=inv.getStackInSlot(s).getCount();
            int dust=count(inv,id("coppermine:coal_dust"));
            h.assertTrue(dust<=1&&all==2+dust,"unexpected third-pass payment: "+all+" items, including "+dust+" dust");}).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1050)
    public static void opposingWheelsCrushGravelAndSandWithoutRecycling(GameTestHelper h){
        var l=h.getLevel();var mid=h.absolutePos(new BlockPos(3,4,3));var left=mid.west();var right=mid.east();
        var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(left,wheel);l.setBlockAndUpdate(right,wheel);
        motor(l,left.south(),Direction.NORTH);motor(l,right.north(),Direction.SOUTH);
        l.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        l.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());var input=(Container)l.getBlockEntity(mid.above());var bin=(Container)l.getBlockEntity(mid.below(2));
        h.startSequence().thenWaitUntil(()->{var cs=l.getBlockState(mid);h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(cs)&&cs.getValue(CrushingWheelControllerBlock.VALID)&&cs.getValue(CrushingWheelControllerBlock.FACING)==Direction.DOWN,"wheels have no downward working nip: "+cs);})
        .thenExecute(()->input.setItem(0,new ItemStack(Items.GRAVEL,4))).thenWaitUntil(()->h.assertTrue(bin.countItem(fines("iron"))==4&&bin.countItem(fines("copper"))==4&&bin.countItem(fines("zinc"))==4&&bin.countItem(id("coppermine:clay_dust"))==4,"collecting four gravel assays including clay dust"))
        .thenIdle(70).thenExecute(()->{
            h.assertTrue(input.isEmpty()&&bin.countItem(Items.GRAVEL)==0&&bin.countItem(Items.SAND)==0,"gravel wheels recycled feed to sand");
            var dust=id("coppermine:clay_dust");
            var cells=new ArrayList<ItemStack>();
            for(int s=0;s<bin.getContainerSize();s++){
                var st=bin.getItem(s);
                h.assertTrue(st.isEmpty()||st.is(fines("iron"))||st.is(fines("copper"))||st.is(fines("zinc"))||st.is(dust)||st.is(Items.FLINT)||st.is(Items.CLAY_BALL)||st.is(id("coppermine:coal_dust")),"unexpected gravel wheel product: "+st);
                while(bin.getItem(s).is(dust))cells.add(bin.removeItem(s,1));
            }
            h.assertTrue(cells.size()==4,"crusher must return one dust per gravel");
            var craft=CraftingInput.of(2,2,cells);var matches=l.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,craft,l);
            h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse("coppermine:clay_ball_from_dust")),"no unique 2x2 clay recipe");
            var recipe=matches.getFirst().value();var ball=recipe.assemble(craft,l.registryAccess());
            h.assertTrue(ball.is(Items.CLAY_BALL)&&ball.getCount()==1&&recipe.getRemainingItems(craft).stream().allMatch(ItemStack::isEmpty),"wrong clay ball payment or remainder");
            for(var fourth:List.of(ItemStack.EMPTY,new ItemStack(id("coppermine:coal_dust")),new ItemStack(Items.CLAY_BALL))){
                var wrong=CraftingInput.of(2,2,List.of(cells.get(0),cells.get(1),cells.get(2),fourth));
                h.assertTrue(!recipe.matches(wrong,l),"short or mixed batch produced clay");
            }
            bin.clearContent();input.setItem(0,new ItemStack(Items.SAND));
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(Items.CLAY_BALL)==1,"no clay from the wheel-processed sand"))
        .thenIdle(40).thenExecute(()->{
            h.assertTrue(input.isEmpty()&&bin.countItem(fines("gold"))<=1,"sand assay retained feed or gave excess gold");
            for(int s=0;s<bin.getContainerSize();s++){var st=bin.getItem(s);h.assertTrue(st.isEmpty()||st.is(Items.CLAY_BALL)||st.is(fines("gold")),"unexpected crushed sand output: "+st);}
        }).thenSucceed();
    }
    // A real waterlogged iron-bar block puts source water in the fan current without flooding the test floor.
    static void finishBothWays(GameTestHelper h,String metal){
        var l=h.getLevel();var fanPos=h.absolutePos(new BlockPos(2,4,3));var depotPos=fanPos.east(2).below();
        var dry=fanPos.south(2);var wet=dry.east(2);var feed=wet.above();
        for(var p:List.of(dry,wet))l.setBlockAndUpdate(p,Blocks.FURNACE.defaultBlockState());
        l.setBlockAndUpdate(feed,Blocks.HOPPER.defaultBlockState());var washFeed=(Container)l.getBlockEntity(feed);
        var furnaceA=(Container)l.getBlockEntity(dry);var furnaceB=(Container)l.getBlockEntity(wet);
        furnaceA.setItem(0,new ItemStack(fines(metal)));furnaceA.setItem(1,new ItemStack(Items.COAL));furnaceB.setItem(1,new ItemStack(Items.COAL));
        l.setBlockAndUpdate(depotPos,AllBlocks.DEPOT.getDefaultState());var depot=(DepotBlockEntity)l.getBlockEntity(depotPos);depot.setHeldItem(new ItemStack(fines(metal)));
        l.setBlockAndUpdate(fanPos,AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        motor(l,fanPos.west(),Direction.EAST);var fan=(EncasedFanBlockEntity)l.getBlockEntity(fanPos);
        h.startSequence().thenIdle(150).thenExecute(()->{
            h.assertTrue(fan.getAirFlowDirection()==Direction.EAST&&depot.getHeldItem().is(fines(metal)),"dry fan washed fines or no air was moving");
            var water=fanPos.east();l.setBlockAndUpdate(water.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(water,Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true));
        }).thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(grain(metal)),"water current is not yet producing washed "+metal+" grains"))
        .thenExecute(()->{
            var real=depot.getHeldItem();h.assertTrue(real.getCount()==2,"incorrect water washing yield: "+real);
            washFeed.setItem(0,real.copy());depot.setHeldItem(ItemStack.EMPTY);
        }).thenWaitUntil(()->h.assertTrue(furnaceB.getItem(2).is(nugget(metal))&&furnaceB.getItem(2).getCount()==2,"waiting for the two real washed-grain smelts"))
        .thenExecute(()->{
            h.assertTrue(furnaceA.getItem(2).is(nugget(metal))&&furnaceA.getItem(2).getCount()==1,"dry furnace gave "+furnaceA.getItem(2));
            h.assertTrue(washFeed.isEmpty()&&depot.getHeldItem().isEmpty()&&furnaceA.getItem(0).isEmpty()&&furnaceB.getItem(0).isEmpty(),"unspent input remains");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1100) public static void ironFanAndFurnaceYieldOneOrTwoNuggets(GameTestHelper h){finishBothWays(h,"iron");}
    @GameTest(template="test_room",timeoutTicks=1100) public static void copperFanAndFurnaceYieldOneOrTwoNuggets(GameTestHelper h){finishBothWays(h,"copper");}
    @GameTest(template="test_room",timeoutTicks=1100) public static void zincFanAndFurnaceYieldOneOrTwoNuggets(GameTestHelper h){finishBothWays(h,"zinc");}
    @GameTest(template="test_room",timeoutTicks=1100) public static void goldFanAndFurnaceYieldOneOrTwoNuggets(GameTestHelper h){finishBothWays(h,"gold");}
    record Out(Item item,int n,float p) { Out(Item item){this(item,1,1);} }
    static List<? extends RecipeHolder<?>> createMatches(GameTestHelper h,AllRecipeTypes type,Item input){
        if(type==AllRecipeTypes.SPLASHING)return h.getLevel().getRecipeManager().getRecipesFor(type.<SingleRecipeInput,Recipe<SingleRecipeInput>>getType(),new SingleRecipeInput(new ItemStack(input)),h.getLevel());
        var handler=new ItemStackHandler(1);handler.setStackInSlot(0,new ItemStack(input));
        return h.getLevel().getRecipeManager().getRecipesFor(type.<RecipeWrapper,Recipe<RecipeWrapper>>getType(),new RecipeWrapper(handler),h.getLevel());
    }
    static void route(GameTestHelper h,AllRecipeTypes type,Item input,String name,int duration,Out... outputs){
        var matches=createMatches(h,type,input);
        h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse(name)),"expected unique "+name+" for "+input+", got "+matches.stream().map(RecipeHolder::id).toList());
        var r=(ProcessingRecipe<?,?>) matches.getFirst().value();
        var actual=r.getRollableResults().stream().map(v->new Out(v.getStack().getItem(),v.getStack().getCount(),v.getChance())).toList();
        h.assertTrue(actual.size()==outputs.length&&new HashSet<>(actual).equals(Set.of(outputs)),"wrong output table on "+name+": "+actual);
        h.assertTrue(duration<0||r.getProcessingDuration()==duration,"wrong process duration on "+name+": "+r.getProcessingDuration());
    }
    static void nativeSmelt(GameTestHelper h,Item input,String path,Item result){
        var l=h.getLevel();var in=new SingleRecipeInput(new ItemStack(input));var r=l.getRecipeManager().getRecipesFor(RecipeType.SMELTING,in,l);
        h.assertTrue(r.size()==1&&r.getFirst().id().equals(ResourceLocation.fromNamespaceAndPath("coppermine",path)),"ambiguous dry/wet smelt "+input+" "+r.stream().map(RecipeHolder::id).toList());
        var v=r.getFirst().value();var out=v.assemble(in,l.registryAccess());h.assertTrue(out.is(result)&&out.getCount()==1&&v.getCookingTime()==200,"wrong furnace amount or time for "+input);
    }
    @GameTest(template="test_room",timeoutTicks=30)
    public static void loadedRecipesHaveOneRoutePerInputAndNoExtraPayouts(GameTestHelper h){
        var iron=fines("iron");var copper=fines("copper");var zinc=fines("zinc");var gold=fines("gold");
        route(h,AllRecipeTypes.MILLING,Items.COBBLESTONE,"create:milling/cobblestone",250,new Out(Items.SAND));
        route(h,AllRecipeTypes.MILLING,Items.SAND,"coppermine:milling/sand",250,new Out(Items.GRAVEL));
        route(h,AllRecipeTypes.MILLING,Items.GRAVEL,"create:milling/gravel",250,new Out(iron),new Out(Items.FLINT),new Out(id("coppermine:coal_dust"),1,.1875f));
        route(h,AllRecipeTypes.CRUSHING,Items.GRAVEL,"create:crushing/gravel",250,new Out(iron),new Out(copper),new Out(zinc),new Out(id("coppermine:clay_dust")),new Out(Items.FLINT,1,.1f),new Out(Items.CLAY_BALL,1,.05f),new Out(id("coppermine:coal_dust"),1,.7f));
        route(h,AllRecipeTypes.CRUSHING,Items.SAND,"coppermine:crushing/sand",250,new Out(Items.CLAY_BALL),new Out(gold,1,.15f));
        route(h,AllRecipeTypes.SPLASHING,Items.GRAVEL,"create:splashing/gravel",-1,new Out(Items.FLINT,1,.25f),new Out(Items.IRON_NUGGET,1,.125f),new Out(fines("tin"),1,.25f));
        route(h,AllRecipeTypes.SPLASHING,Items.SAND,"create:splashing/sand",-1,new Out(Items.CLAY_BALL,1,.25f),new Out(gold,1,.1f));
        for(var metal:List.of("iron","copper","zinc","gold")){
            var f=fines(metal);var g=grain(metal);var n=nugget(metal);
            if(metal.equals("zinc"))
                route(h,AllRecipeTypes.SPLASHING,f,"coppermine:splashing/"+metal+"_fines",-1,new Out(g,2,1),new Out(Items.GUNPOWDER,1,1/18f));
            else route(h,AllRecipeTypes.SPLASHING,f,"coppermine:splashing/"+metal+"_fines",-1,new Out(g,2,1));
            nativeSmelt(h,f,"smelting/"+metal+"_fines",n);nativeSmelt(h,g,"smelting/washed_"+metal+"_grain",n);
            for(var test:List.of(g,n))h.assertTrue(createMatches(h,AllRecipeTypes.SPLASHING,test).isEmpty(),"can re-wash grain or finished nugget: "+test);
            for(var test:List.of(f,g,n))for(var type:List.of(AllRecipeTypes.MILLING,AllRecipeTypes.CRUSHING))
                h.assertTrue(createMatches(h,type,test).isEmpty(),"finished intermediate can be reprocessed by "+type+": "+test);
        }
        for(var raw:List.of(Items.RAW_IRON,Items.RAW_GOLD,Items.RAW_COPPER))for(var type:List.of(AllRecipeTypes.MILLING,AllRecipeTypes.CRUSHING,AllRecipeTypes.SPLASHING))
            h.assertTrue(createMatches(h,type,raw).stream().noneMatch(r->r.id().getNamespace().equals("coppermine")),"assay overrides normal raw ore: "+raw+" / "+type);
        h.succeed();
    }
}


