package dev.mycraft.copperline;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

/** Native mesh uses against real flowing water: four cobble paid atomically from the hand, then worn belt. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class HandSiftingBeltGameTests {
    private static final InteractionHand MAIN=InteractionHand.MAIN_HAND, OFF=InteractionHand.OFF_HAND;
    private record River(ServerPlayer player,BlockPos source,BlockPos stream) {}
    private static void aim(ServerPlayer p,BlockPos pos){p.setPos(pos.getX()+.5,pos.getY()+1.05,pos.getZ()+.5);p.setXRot(90);p.setYRot(0);}
    private static void use(ServerPlayer p){p.gameMode.useItem(p,p.serverLevel(),p.getMainHandItem(),MAIN);}
    private static void cooldown(ServerPlayer p,int ticks){for(int i=0;i<ticks;i++)p.getCooldowns().tick();}
    private static void inStream(GameTestHelper h,Consumer<River> test){
        var source=h.absolutePos(new BlockPos(2,15,3));var stream=source.east();var p=RollCrusherGameTests.actor(h.getLevel());
        HydraulicRigGameTests.flume(h.getLevel(),source,Direction.EAST,1,4);aim(p,stream);
        p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));
        h.startSequence().thenWaitUntil(()->h.assertTrue(h.getLevel().getFluidState(stream).getFlow(h.getLevel(),stream).horizontalDistanceSqr()>.01,"waiting for real stream"))
                .thenExecute(()->test.accept(new River(p,source,stream))).thenSucceed();
    }
    private static ItemStack belt(){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));return belt;
    }
    private static void curios(ServerPlayer p,ItemStack belt){
        CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
    }
    private static CountedTableDrawer stock(ServerPlayer p,ItemStack belt){return BeltContent.storage(BeltContent.read(belt),p.registryAccess());}
    private static void stock(ServerPlayer p,ItemStack belt,ItemStack incoming){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,p.registryAccess());var remaining=incoming.copy();
        while(!remaining.isEmpty()){
            var part=remaining.split(Math.min(remaining.getCount(),remaining.getMaxStackSize()));
            if(!BeltContent.insert(drawer,part).isEmpty())throw new IllegalStateException("Sifting fixture exceeds belt storage");
        }
        BeltContent.saveStorage(belt,data,drawer,p.registryAccess());
    }
    private static void paid(GameTestHelper h,ServerPlayer p,int times){
        var belt=BeltContent.equipped(p);var drawer=belt.isEmpty()?null:stock(p,belt);
        long andesite=drawer==null?p.getInventory().countItem(Items.ANDESITE):drawer.typeCount(Items.ANDESITE);
        long nuggets=drawer==null?p.getInventory().countItem(Items.IRON_NUGGET):drawer.typeCount(Items.IRON_NUGGET);
        h.assertTrue(andesite==times&&nuggets==times&&(drawer==null||p.getInventory().countItem(Items.ANDESITE)+p.getInventory().countItem(Items.IRON_NUGGET)==0)
                &&MiningSkill.marks(p)==times*2L,"wrong hand-sifting mineral yield or mining marks");
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void offhandWornBeltFeedsReusableMeshWithoutGatheringGatesOrFreeRepeats(GameTestHelper h){
        inStream(h,r->{
            var p=r.player();var belt=belt();p.setItemInHand(OFF,belt);stock(p,belt,new ItemStack(Items.COBBLESTONE,8));
            var data=BeltContent.read(belt);data.putInt("FilterMode",1);data.putBoolean("Pickup",false);BeltContent.write(belt,data);
            var mesh=p.getMainHandItem();mesh.set(DataComponents.CUSTOM_NAME,Component.literal("River net"));var original=mesh.copy();
            h.assertTrue(BeltContent.equipped(p)==belt&&!data.hasUUID("Tool")&&BeltContent.tier(data)==0
                    &&!BeltContent.accepts(data,new ItemStack(Items.COBBLESTONE)),"fixture did not disable the unrelated gathering gates");
            use(p);paid(h,p,1);h.assertTrue(stock(p,belt).typeCount(Items.COBBLESTONE)==4,"belt did not pay exactly four cobble");
            use(p);cooldown(p,39);use(p);paid(h,p,1);
            h.assertTrue(stock(p,belt).typeCount(Items.COBBLESTONE)==4,"cooldown use spent belt stock");
            cooldown(p,1);use(p);paid(h,p,2);h.assertTrue(stock(p,belt).typeCount(Items.COBBLESTONE)==0,"second paid sift did not use the remaining four cobble");
            cooldown(p,40);use(p);paid(h,p,2);
            h.assertTrue(!p.getCooldowns().isOnCooldown(mesh.getItem())&&ItemStack.matches(p.getMainHandItem(),original)
                    &&p.getOffhandItem()==belt&&Copperline.has(p,"quarry/first_hand_sift"),"empty belt paid again, armed cooldown or changed the reusable mesh");
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void curiosBeltPaysOnlyHandShortfallAcrossNamedSingleStackGroups(GameTestHelper h){
        inStream(h,r->{
            var p=r.player();var belt=belt();curios(p,belt);
            var small=new ItemStack(Items.COBBLESTONE,2);small.set(DataComponents.CUSTOM_NAME,Component.literal("Small river stones"));small.set(DataComponents.MAX_STACK_SIZE,1);
            var other=new ItemStack(Items.COBBLESTONE);other.set(DataComponents.CUSTOM_NAME,Component.literal("Quarry reserve"));
            stock(p,belt,small);stock(p,belt,other);stock(p,belt,new ItemStack(Items.DIAMOND,7));
            var hand=new ItemStack(Items.COBBLESTONE,5);hand.set(DataComponents.CUSTOM_NAME,Component.literal("Handful"));var handSample=hand.copyWithCount(1);p.setItemInHand(OFF,hand);
            h.assertTrue(BeltContent.equipped(p)==belt&&stock(p,belt).exactCount(small)==2,"Curios or single-stack counted fixture missing");
            use(p);paid(h,p,1);
            h.assertTrue(ItemStack.matches(p.getOffhandItem(),handSample)
                    &&stock(p,belt).exactCount(small)==2&&stock(p,belt).exactCount(other)==1&&stock(p,belt).typeCount(Items.DIAMOND)==7,
                    "first sift consumed belt stock before available offhand cobble");
            cooldown(p,40);use(p);paid(h,p,2);
            h.assertTrue(p.getOffhandItem().isEmpty()&&stock(p,belt).exactCount(small)==0&&stock(p,belt).exactCount(other)==0
                    &&stock(p,belt).typeCount(Items.DIAMOND)==7,"shortfall failed to cross named groups or repeat a legal one-item withdrawal");
            use(p);paid(h,p,2);
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void missingCarriedAndInsufficientBeltsNeverPartiallyPayOrReadBackpackFeed(GameTestHelper h){
        inStream(h,r->{
            var p=r.player();p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,2));p.getInventory().items.set(9,new ItemStack(Items.COBBLESTONE,32));
            use(p);paid(h,p,0);h.assertTrue(p.getOffhandItem().getCount()==2,"missing belt partially spent the offhand");
            var carried=belt();stock(p,carried,new ItemStack(Items.COBBLESTONE,16));p.getInventory().items.set(10,carried);var carriedBefore=carried.copy();
            use(p);paid(h,p,0);h.assertTrue(BeltContent.equipped(p).isEmpty()&&ItemStack.matches(carried,carriedBefore),"unequipped belt paid a hand sift");
            var worn=belt();curios(p,worn);stock(p,worn,new ItemStack(Items.COBBLESTONE));var before=worn.copy();use(p);paid(h,p,0);
            h.assertTrue(p.getOffhandItem().getCount()==2&&ItemStack.matches(worn,before)&&ItemStack.matches(carried,carriedBefore)
                    &&p.getInventory().items.get(9).getCount()==32&&!p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem())
                    &&!Copperline.has(p,"quarry/first_hand_sift"),"insufficient combined feed consumed stock or recorded a sift");
            stock(p,worn,new ItemStack(Items.COBBLESTONE));use(p);paid(h,p,1);
            h.assertTrue(p.getOffhandItem().isEmpty()&&stock(p,worn).typeCount(Items.COBBLESTONE)==0&&ItemStack.matches(carried,carriedBefore)
                    &&p.getInventory().items.get(9).getCount()==32,"retry did not spend exactly two hand and two worn-belt cobble");
            cooldown(p,40);use(p);paid(h,p,1);
            h.assertTrue(ItemStack.matches(carried,carriedBefore)&&p.getInventory().items.get(9).getCount()==32,"empty worn belt fell through to carried supplies");
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void wornBeltCannotBypassFlowPermissionsOrFiberMeshRequirement(GameTestHelper h){
        inStream(h,r->{
            var p=r.player();var level=h.getLevel();var belt=belt();p.setItemInHand(OFF,belt);stock(p,belt,new ItemStack(Items.COBBLESTONE,8));var before=belt.copy();
            aim(p,r.source());h.assertTrue(level.getFluidState(r.source()).isSource(),"still-water fixture missing");use(p);paid(h,p,0);
            var falling=r.source().south(3);for(var side:Direction.Plane.HORIZONTAL)level.setBlockAndUpdate(falling.relative(side),Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(falling,Fluids.FLOWING_WATER.getFlowing(8,true).createLegacyBlock());
            h.assertTrue(!level.getFluidState(falling).isSource()&&level.getFluidState(falling).getFlow(level,falling).horizontalDistanceSqr()<.01,"vertical-flow fixture missing");
            aim(p,falling);use(p);paid(h,p,0);aim(p,r.stream());p.getAbilities().mayBuild=false;use(p);paid(h,p,0);p.getAbilities().mayBuild=true;
            for(var kind:List.of(RefineryMesh.COPPER,RefineryMesh.BRASS,RefineryMesh.IRON)){p.setItemInHand(MAIN,kind.sample());use(p);paid(h,p,0);}
            p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));
            h.assertTrue(ItemStack.matches(belt,before)&&!p.getCooldowns().isOnCooldown(p.getMainHandItem().getItem())
                    &&!Copperline.has(p,"quarry/first_hand_sift")&&p.totalExperience==0,"invalid belt-fed use spent stock or awarded progress");
            use(p);paid(h,p,1);h.assertTrue(stock(p,belt).typeCount(Items.COBBLESTONE)==4,"valid use after refusal did not pay one sift");
        });
    }
}
