package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import static dev.zythis.coppermine.OreAssayMachineGameTests.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class RenewableQuarryGameTests {
    static int output(List<ItemStack> stacks,Item item){return stacks.stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    static ItemStack take(Container inv,Item item,int n){
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(item))return inv.removeItem(i,n);
        return ItemStack.EMPTY;
    }
    static void put(GameTestHelper h,IItemHandler inv,ItemStack stack,int n){
        h.assertTrue(stack.getCount()==n&&ItemHandlerHelper.insertItemStacked(inv,stack,false).isEmpty(),"expected "+n+" ingredients to enter real machine");
    }
    @GameTest(template="test_room",timeoutTicks=50)
    public static void wheelsRollFuelSeparatelyFromClayAndFlint(GameTestHelper h){
        var matches=createMatches(h,AllRecipeTypes.CRUSHING,Items.GRAVEL);
        h.assertTrue(matches.size()==1&&matches.getFirst().id().equals(ResourceLocation.parse("create:crushing/gravel")),"ambiguous gravel wheel recipe");
        var recipe=(ProcessingRecipe<?,?>)matches.getFirst().value();var dust=id("coppermine:coal_dust");
        var optional=recipe.getRollableResults().stream().filter(s->s.getChance()<1).toList();
        h.assertTrue(optional.size()==3&&optional.stream().anyMatch(s->s.getStack().is(dust)&&s.getChance()==.7f),"wrong gravel fuel roll");
        var real=RandomSource.create(7894);var oracle=RandomSource.create(7894);int hits=0,overlaps=0;
        for(int run=0;run<256;run++){
            var rolls=recipe.rollResults(real);
            for(var product:optional){
                int expected=oracle.nextFloat()<=product.getChance()?1:0;
                h.assertTrue(output(rolls,product.getStack().getItem())==expected,"optional results did not use independent rolls");
            }
            if(output(rolls,dust)>0){hits++;if(output(rolls,Items.FLINT)+output(rolls,Items.CLAY_BALL)>0)overlaps++;}
            for(var type:List.of(fines("iron"),fines("copper"),fines("zinc"),id("coppermine:clay_dust")))
                h.assertTrue(output(rolls,type)==1,"gravel lost guaranteed material");
        }
        h.assertTrue(hits>0&&hits<256&&overlaps>0,"fixed random sequence did not exercise both fuel outcomes and co-products");
        LogUtils.getLogger().info("QUARRY_FUEL 256 private Create rolls, {} coal dust hits, {} with a second byproduct",hits,overlaps);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=4200)
    public static void generatedCobbleCanFeedAnUnheatedPressAndRecoverItsGravel(GameTestHelper h){
        var l=h.getLevel();
        // A vanilla cobblestone generator. Water drains one cell below its source before reaching lava.
        var quarry=h.absolutePos(new BlockPos(3,22,3));var pick=new ItemStack(Items.STONE_PICKAXE);
        for(int x=-3;x<=2;x++)for(int z=-1;z<=1;z++){
            var cell=quarry.offset(x,0,z);l.setBlockAndUpdate(cell.below(),Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(cell,(z!=0||x==-3||x==2)?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        }
        l.setBlockAndUpdate(quarry.west().below(),Blocks.AIR.defaultBlockState());
        l.setBlockAndUpdate(quarry.west().below(2),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(quarry.west(2),Blocks.WATER.defaultBlockState());
        var furnacePos=quarry.above(5);l.setBlockAndUpdate(furnacePos,Blocks.FURNACE.defaultBlockState());var stove=(Container)l.getBlockEntity(furnacePos);
        var millPos=quarry.above(9);l.setBlockAndUpdate(millPos,AllBlocks.MILLSTONE.getDefaultState());motor(l,millPos.below(),Direction.UP);
        var mill=l.getCapability(Capabilities.ItemHandler.BLOCK,millPos,Direction.UP);
        var basinPos=quarry.above(14);l.setBlockAndUpdate(basinPos,AllBlocks.BASIN.getDefaultState());var basin=(BasinBlockEntity)l.getBlockEntity(basinPos);
        var head=basinPos.above(2);l.setBlockAndUpdate(head,AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        var press=(MechanicalPressBlockEntity)l.getBlockEntity(head);
        var mid=quarry.above(21);var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(mid.west(),wheel);l.setBlockAndUpdate(mid.east(),wheel);motor(l,mid.west().south(),Direction.NORTH);motor(l,mid.east().north(),Direction.SOUTH);
        l.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());
        var feed=(Container)l.getBlockEntity(mid.above());var barrel=(Container)l.getBlockEntity(mid.below(2));var grit=id("coppermine:redstone_grit");
        var collected=new ArrayList<ItemStack>();var expected=ResourceLocation.parse("coppermine:compacting/cobbled_deepslate");
        var seq=h.startSequence().thenIdle(15).thenExecute(()->l.setBlockAndUpdate(quarry.east(),Blocks.LAVA.defaultBlockState()));
        for(int i=0;i<9;i++)seq.thenWaitUntil(()->h.assertTrue(l.getBlockState(quarry).is(Blocks.COBBLESTONE),"waiting for naturally regenerated cobblestone"))
            .thenExecute(()->{
                var drops=Block.getDrops(l.getBlockState(quarry),l,quarry,null,null,pick);
                h.assertTrue(drops.size()==1&&drops.getFirst().is(Items.COBBLESTONE)&&drops.getFirst().getCount()==1&&l.destroyBlock(quarry,false),"plain pick must yield one physical cobble");
                collected.add(drops.getFirst());
            });
        seq.thenExecute(()->{
            var charge=collected.removeLast();for(var stone:collected.subList(1,8))charge.grow(stone.getCount());
            stove.setItem(0,charge);stove.setItem(1,new ItemStack(Items.COAL));put(h,mill,collected.getFirst(),1);collected.clear();
        }).thenWaitUntil(()->h.assertTrue(count(mill,Items.SAND)==1,"first mill pass did not yield sand"))
        .thenExecute(()->put(h,mill,remove(mill,Items.SAND,1),1))
        .thenWaitUntil(()->h.assertTrue(count(mill,Items.GRAVEL)==1&&stove.getItem(2).getCount()==8&&stove.getItem(2).is(Items.STONE),"waiting for eight furnace stones and one starter gravel"));
        seq.thenExecute(()->{
            var rec=l.getRecipeManager().byKey(expected).orElseThrow();var r=rec.value();
            put(h,basin.getInputInventory(),stove.removeItem(2,1),1);put(h,basin.getInputInventory(),remove(mill,Items.GRAVEL,1),1);
            h.assertTrue(!BasinRecipe.match(basin,r),"one stone and one gravel must be insufficient");
            put(h,basin.getInputInventory(),stove.removeItem(2,1),1);
            var matching=l.getRecipeManager().getRecipes().stream().filter(v->v.value().getType()==AllRecipeTypes.COMPACTING.getType()
                ||(v.value() instanceof CraftingRecipe&&MechanicalPressBlockEntity.canCompress(v.value())&&!AllRecipeTypes.shouldIgnoreInAutomation(v)))
                .filter(v->BasinRecipe.match(basin,v.value())).map(RecipeHolder::id).toList();
            h.assertTrue(matching.equals(List.of(expected)),"ambiguous press route: "+matching);
            h.assertTrue(l.getBlockState(basinPos.below()).isAir()&&press.getSpeed()==0,"basin is heated or already powered");
        }).thenIdle(40).thenExecute(()->{
            h.assertTrue(count(basin.getOutputInventory(),Items.COBBLED_DEEPSLATE)==0,"idle press produced blocks");
            motor(l,head.west(),Direction.EAST);
        });
        for(int i=0;i<4;i++){
            final int n=i+1;
            if(i>0)seq.thenExecute(()->{
                put(h,basin.getInputInventory(),stove.removeItem(2,2),2);
                put(h,basin.getInputInventory(),take(barrel,Items.GRAVEL,1),1);
            });
            seq.thenWaitUntil(()->h.assertTrue(count(basin.getOutputInventory(),Items.COBBLED_DEEPSLATE)==1,"waiting for unheated basin stroke "+n))
            .thenExecute(()->{
                h.assertTrue(count(basin.getInputInventory(),Items.STONE)==0&&count(basin.getInputInventory(),Items.GRAVEL)==0,"press failed to spend the full charge");
                var produced=remove(basin.getOutputInventory(),Items.COBBLED_DEEPSLATE,1);h.assertTrue(produced.getCount()==1,"could not withdraw pressed deepslate");
                feed.setItem(0,produced);
            }).thenWaitUntil(()->h.assertTrue(barrel.countItem(Items.GRAVEL)==1&&barrel.countItem(grit)>=n,"waiting for grit and the same gravel credit from wheel pass "+n));
        }
        seq.thenExecute(()->{
            int bonus=barrel.countItem(grit)-4; // the 20% second grit rolls
            var cells=new ArrayList<ItemStack>();for(int i=0;i<4;i++)cells.add(take(barrel,grit,1));
            var input=CraftingInput.of(2,2,cells);var r=l.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,l).orElseThrow();
            var product=r.value().assemble(input,l.registryAccess());var stamp=product.get(DataComponents.CUSTOM_DATA);
            h.assertTrue(r.id().equals(Copperline.id("quarry_redstone"))&&product.is(Items.REDSTONE)&&product.getCount()==1&&stamp!=null&&stamp.copyTag().getBoolean("coppermine:quarry_redstone"),"renewable line did not produce quarry-signed redstone");
            h.assertTrue(stove.isEmpty()&&barrel.countItem(grit)==bonus&&barrel.countItem(Items.GRAVEL)==1,"remaining stone, fuel, surplus grit or changed gravel balance");
            LogUtils.getLogger().info("QUARRY_BASIN nine naturally regenerated cobble, eight plain stone smelts, four unheated strokes, four opposed wheel passes, one signed redstone and exactly one returned gravel");
        }).thenSucceed();
    }
}
