package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;

/** Pot plants beyond wheat, the Stone Hammer, loam and the Spring. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class StartToolsGameTests {
    @GameTest(template="test_room",timeoutTicks=20)
    public static void cropPotsGrowCaneKelpBambooCactusBerriesWartCocoaAndMelons(GameTestHelper h){
        var cases=Map.of(Items.SUGAR_CANE,Items.SUGAR_CANE,Items.KELP,Items.KELP,Items.BAMBOO,Items.BAMBOO,Items.CACTUS,Items.CACTUS,
            Items.SWEET_BERRIES,Items.SWEET_BERRIES,Items.NETHER_WART,Items.NETHER_WART,Items.COCOA_BEANS,Items.COCOA_BEANS,
            Items.MELON_SEEDS,Items.MELON_SLICE,Items.PUMPKIN_SEEDS,Items.PUMPKIN);
        int x=0;
        for(var e:cases.entrySet()){
            var pot=GardenGameTests.pot(h,new BlockPos(1+x%7,2,1+x/7*2),false);x++;
            h.assertTrue(GardenGameTests.sow(pot,new ItemStack(e.getKey())),"crop pot refused "+e.getKey());
            for(int i=0;i<4;i++)pot.boneMeal();
            var drops=pot.rollHarvest(h.getLevel());
            h.assertTrue(drops.stream().anyMatch(s->s.is(e.getValue())),e.getKey()+" yielded "+drops+", expected "+e.getValue());
            pot.harvested();
            h.assertTrue(pot.planted()&&pot.plant().is(e.getKey()),e.getKey()+" did not stay planted");
        }
        h.succeed();
    }

    private static ItemStack mine(GameTestHelper h,net.minecraft.world.level.block.Block block){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        l.setBlockAndUpdate(at,block.defaultBlockState());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Mason"));
        p.setPos(at.getX()+.5,at.getY()+1,at.getZ()+1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(StartContent.STONE_HAMMER.get()));
        h.assertTrue(p.gameMode.destroyBlock(at),"could not break "+block);
        var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));
        var out=drops.isEmpty()?ItemStack.EMPTY:drops.getFirst().getItem().copy();
        drops.forEach(ItemEntity::discard);p.discard();
        return out;
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theHammerBreaksCobbleToGravelAndGravelToSand(GameTestHelper h){
        h.assertTrue(mine(h,Blocks.COBBLESTONE).is(Items.GRAVEL),"cobble should hammer into gravel");
        h.assertTrue(mine(h,StartContent.COBBLEFORGE.get()).is(Items.GRAVEL),"Cobbleforge should hammer into gravel");
        h.assertTrue(mine(h,Blocks.STONE).is(Items.GRAVEL),"stone should hammer into gravel");
        h.assertTrue(mine(h,Blocks.GRAVEL).is(Items.SAND),"gravel should hammer into sand");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void loamMakesFourDirtFromGravelSandAndBoneMeal(GameTestHelper h){
        var l=h.getLevel();
        var grid=CraftingInput.of(3,2,List.of(new ItemStack(Items.GRAVEL),new ItemStack(Items.GRAVEL),new ItemStack(Items.SAND),
            new ItemStack(Items.SAND),new ItemStack(Items.BONE_MEAL),ItemStack.EMPTY));
        var r=l.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,grid,l).orElseThrow(()->new GameTestAssertException("no loam recipe"));
        var out=r.value().assemble(grid,l.registryAccess());
        h.assertTrue(out.is(Items.DIRT)&&out.getCount()==4,"loam gave "+out);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aSpringFillsBucketsAndPipesForever(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        l.setBlockAndUpdate(at,StartContent.SPRING.get().defaultBlockState());
        var pipe=l.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.UP);
        h.assertTrue(pipe!=null,"spring exposes no fluid handler");
        for(int i=0;i<5;i++)h.assertTrue(pipe.drain(new FluidStack(Fluids.WATER,1000),IFluidHandler.FluidAction.EXECUTE).getAmount()==1000,"spring ran dry");
        h.assertTrue(pipe.fill(new FluidStack(Fluids.WATER,1000),IFluidHandler.FluidAction.EXECUTE)==0,"spring accepted fluid");
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Drawer"));p.setShiftKeyDown(false);
        p.setPos(at.getX()+.5,at.getY()+1,at.getZ()+1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BUCKET));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false));
        h.assertTrue(p.getMainHandItem().is(Items.WATER_BUCKET),"bucket not filled: "+p.getMainHandItem());
        p.discard();h.succeed();
    }
}
