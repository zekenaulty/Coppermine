package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class StoneCrucibleGameTests {
    static final InteractionHand H=InteractionHand.MAIN_HAND;
    static void use(ServerPlayer p,BlockPos at){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),H,new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false));
    }
    static ItemStack use(ServerPlayer p,BlockPos at,Item item,int n){p.setItemInHand(H,new ItemStack(item,n));use(p,at);return p.getMainHandItem();}
    static void stand(ServerPlayer p,BlockPos pos){p.setShiftKeyDown(false);p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.4);}
    static ItemStack recipe(GameTestHelper h,int size,List<ItemStack> parts,String id){
        var l=h.getLevel();var grid=CraftingInput.of(size,size,parts);
        var found=l.getRecipeManager().getRecipesFor(RecipeType.CRAFTING,grid,l);
        h.assertTrue(found.size()==1&&found.getFirst().id().equals(Copperline.id(id)),"ambiguous or missing craft "+id+" "+found.stream().map(v->v.id().toString()).toList());
        return found.getFirst().value().assemble(grid,l.registryAccess());
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void twoStickStarterIsUniqueAndPartialLoadsReturnIntact(GameTestHelper h){
        var stick=Items.STICK.getDefaultInstance();
        for(int a=0;a<4;a++)for(int b=a+1;b<4;b++){
            var slots=new ArrayList<>(Collections.nCopies(4,ItemStack.EMPTY));slots.set(a,stick);slots.set(b,stick);
            h.assertTrue(recipe(h,2,slots,"fire_starter").is(FirstLavaContent.STARTER.get()),"two sticks did not make kindling");
        }
        var raw=new ArrayList<>(Collections.nCopies(9,new ItemStack(Items.COBBLESTONE)));raw.set(4,new ItemStack(Items.FURNACE));
        h.assertTrue(recipe(h,3,raw,"stone_crucible").is(FirstLavaContent.CRUCIBLE_ITEM.get()),"missing early crucible");
        var at=h.absolutePos(new BlockPos(2,3,2));var p=IntegratedKilnGameTests.actor(h,at);stand(p,at);
        h.getLevel().setBlockAndUpdate(at,FirstLavaContent.CRUCIBLE.get().defaultBlockState());
        h.assertTrue(use(p,at,FirstLavaContent.STARTER.get(),1).getCount()==1,"premature ignition spent a starter");
        var marked=new ItemStack(Items.BIRCH_LOG,3);marked.set(DataComponents.CUSTOM_NAME,Component.literal("timber mark"));
        p.setItemInHand(H,marked.copy());use(p,at);h.assertTrue(p.getMainHandItem().isEmpty(),"partial log charge not held");
        use(p,at,Items.COBBLESTONE,3);p.setItemInHand(H,ItemStack.EMPTY);p.setShiftKeyDown(true);use(p,at);
        var be=(StoneCrucibleEntity)h.getLevel().getBlockEntity(at);
        int recovered=0;for(var stack:p.getInventory().items)if(ItemStack.isSameItemSameComponents(stack,marked))recovered+=stack.getCount();
        h.assertTrue(be.isFactoryDefault()&&recovered==3&&p.getInventory().countItem(Items.COBBLESTONE)==3,"withdrawing lost stock/components or kept a copy");
        p.setShiftKeyDown(false);use(p,at,Items.CRIMSON_STEM,1);
        // A rejected BlockItem may still place itself above the pot via vanilla useOn.
        h.assertTrue(be.isFactoryDefault()&&(p.getMainHandItem().getCount()==1||h.getLevel().getBlockState(at.above()).is(Blocks.CRIMSON_STEM)),
                "unburnable stem became fuel or vanished");
        var naked=at.east(2);h.getLevel().setBlockAndUpdate(naked,Blocks.OAK_PLANKS.defaultBlockState());use(p,naked,FirstLavaContent.STARTER.get(),1);
        h.assertTrue(p.getMainHandItem().getCount()==1&&h.getLevel().isEmptyBlock(naked.above()),"starter placed open fire");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=1320)
    public static void firstLavaUsesOneLoadedMinuteAndSurvivesMoving(GameTestHelper h){
        var l=h.getLevel();var a=h.absolutePos(new BlockPos(2,3,2));var b=a.east(2);var p=IntegratedKilnGameTests.actor(h,a);stand(p,a);
        l.setBlockAndUpdate(a,FirstLavaContent.CRUCIBLE.get().defaultBlockState());l.setBlockAndUpdate(b.below(),Blocks.STONE.defaultBlockState());
        h.assertTrue(use(p,a,Items.COBBLESTONE,10).getCount()==2&&use(p,a,Items.OAK_LOG,6).getCount()==2,"overcharged stone or logs");
        h.assertTrue(use(p,a,FirstLavaContent.STARTER.get(),2).getCount()==1,"starter not consumed exactly once");
        h.assertTrue(use(p,a,FirstLavaContent.STARTER.get(),2).getCount()==2&&use(p,a,Items.BUCKET,1).is(Items.BUCKET),"duplicate ignition or instant lava");
        int[] left={0};
        h.runAtTickTime(61,()->{
            var be=(StoneCrucibleEntity)l.getBlockEntity(a);left[0]=be.remaining();h.assertTrue(left[0]>1100&&left[0]<1200,"crucible not actually firing");
            p.setItemInHand(H,ItemStack.EMPTY);h.assertTrue(p.gameMode.destroyBlock(a),"survival pot mining denied");
            var all=l.getEntitiesOfClass(ItemEntity.class,new AABB(a).inflate(1.5));h.assertTrue(all.size()==1,"pot spilled or duplicated on mining");
            var e=all.getFirst();var item=e.getItem().copy();e.setNoPickUpDelay();e.playerTouch(p);
            h.assertTrue(item.is(FirstLavaContent.CRUCIBLE_ITEM.get())&&item.getMaxStackSize()==1&&item.has(DataComponents.BLOCK_ENTITY_DATA),"hot pot missing packed charge");
            for(int i=0;i<p.getInventory().getContainerSize();i++)if(ItemStack.matches(p.getInventory().getItem(i),item)){p.setItemInHand(H,p.getInventory().removeItemNoUpdate(i));return;}
            throw new IllegalStateException("survival pickup failed");
        });
        h.runAtTickTime(101,()->{stand(p,b);use(p,b.below());var be=(StoneCrucibleEntity)l.getBlockEntity(b);
            h.assertTrue(be!=null&&be.remaining()==left[0]&&p.getMainHandItem().isEmpty(),"moving changed timer/copy or placement failed");});
        h.runAtTickTime(1205,()->{h.assertTrue(use(p,b,Items.BUCKET,1).is(Items.BUCKET)&&!Copperline.has(p,"field/first_lava"),"pocket time counted or premature collection");});
        h.runAtTickTime(1260,()->{
            var be=(StoneCrucibleEntity)l.getBlockEntity(b);h.assertTrue(be.phase()==2&&!Copperline.has(p,"field/first_lava"),"ready state failed or credited passive observer");
            h.assertTrue(use(p,b,Items.BUCKET,1).is(Items.LAVA_BUCKET)&&Copperline.has(p,"field/first_lava"),"no vanilla lava bucket or receipt");
            h.assertTrue(use(p,b,Items.BUCKET,1).is(Items.BUCKET)&&be.isFactoryDefault()&&l.getFluidState(b).isEmpty(),"second draw duplicated lava or spilled fluid");
            use(p,b,Items.COBBLESTONE,8);use(p,b,Items.SPRUCE_LOG,4);use(p,b,FirstLavaContent.STARTER.get(),1);
            h.assertTrue(be.phase()==1&&be.remaining()==StoneCrucibleEntity.TIME,"second independent charge refused");
            h.succeed();
        });
    }
}
