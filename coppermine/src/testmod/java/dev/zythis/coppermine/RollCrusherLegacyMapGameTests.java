package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class RollCrusherLegacyMapGameTests {
    // Extracted from the two palette records and entities at (29,74,22) and (28,74,22)
    // in dist/Copperline-Quarry-Works-0.21.0-world.zip, Overworld region/r.0.0.mca.
    // Keep only the identity/ownership fields of the entities. Create rebuilds the shafts at this fixture's position.
    private static final String LEFT_STATE="{Properties:{right_head:'false',facing:'north',active:'false'},Name:'coppermine:paired_roll_crusher'}";
    private static final String RIGHT_STATE="{Properties:{right_head:'true',facing:'north',active:'false'},Name:'coppermine:paired_roll_crusher'}";
    private static final String HISTORICAL_PAIR="[I;-2048337457,-339325744,-1602951283,-1503288332]";
    private static CompoundTag snbt(String text){
        try{return TagParser.parseTag(text);}catch(com.mojang.brigadier.exceptions.CommandSyntaxException bad){throw new AssertionError(bad);}
    }
    private static RollCrusherEntity installLegacy(GameTestHelper h,BlockPos at,boolean right){
        var l=h.getLevel();
        // Same block state registry, codec and section strategy as vanilla ChunkSerializer.BLOCK_STATE_CODEC.
        var codec=PalettedContainer.codecRW(Block.BLOCK_STATE_REGISTRY,BlockState.CODEC,PalettedContainer.Strategy.SECTION_STATES,Blocks.AIR.defaultBlockState());
        var uniformSection=snbt("{palette:["+(right?RIGHT_STATE:LEFT_STATE)+"]}");
        var decoded=codec.parse(l.registryAccess().createSerializationContext(NbtOps.INSTANCE),uniformSection).getOrThrow().get(0,0,0);
        h.assertTrue(decoded.is(RefinerContent.ROLL_CRUSHER.get())&&!decoded.getValue(RollCrusherBlock.INTEGRATED)&&decoded.getValue(RollCrusherBlock.RIGHT)==right,"missing-property old state did not decode as a paired head");
        l.setBlockAndUpdate(at,decoded);var e=(RollCrusherEntity)l.getBlockEntity(at);
        var data=snbt("{id:'coppermine:paired_roll_crusher',x:"+(right?28:29)+",y:74,z:22,RollPair:"+HISTORICAL_PAIR+(right?"":",RollStock:{}")+"}");
        e.loadWithComponents(data,l.registryAccess());
        h.assertTrue(!BlockMovementChecks.isMovementAllowed(decoded,l,at)&&decoded.getPistonPushReaction()==PushReaction.BLOCK,"loaded old housing could be moved without packing");
        return e;
    }
    private static void motor(ServerLevel l,BlockPos pos,Direction facing,int actual){
        l.setBlockAndUpdate(pos,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,facing));
        ((CreativeMotorBlockEntity)l.getBlockEntity(pos)).generatedSpeed.setValue(actual*facing.getAxisDirection().getStep());
    }
    @GameTest(template="test_room",timeoutTicks=500)
    public static void aPublishedPairPacksItsActualRolledOutputsIntoOneHousing(GameTestHelper h){
        var l=h.getLevel();var a=h.absolutePos(new BlockPos(4,3,4));var b=a.west();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"QuarryArchivist"));p.setShiftKeyDown(false);
        var left=installLegacy(h,a,false);var right=installLegacy(h,b,true);
        h.assertTrue(left.peer()==right&&right.peer()==left,"published head UUIDs did not rejoin");
        // Another integrated housing touches the old pair during mining and relocation.
        var single=RefinerContent.ROLL_CRUSHER.get().defaultBlockState().setValue(RollCrusherBlock.INTEGRATED,true);
        var next=a.south();l.setBlockAndUpdate(next,single);var neighbor=(RollCrusherEntity)l.getBlockEntity(next);
        h.assertTrue(neighbor.peer()==null&&!BlockMovementChecks.isMovementAllowed(single,l,next)&&single.getPistonPushReaction()==PushReaction.BLOCK,"single housing was attached to old pair or can be moved");
        motor(l,a.east(),Direction.WEST,64);motor(l,b.west(),Direction.EAST,-64);
        var frozen=new CompoundTag[1];var moved=new RollCrusherEntity[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(left.drive().equals("inward")&&right.itemPort(Direction.UP).insertItem(0,new ItemStack(Items.GRAVEL,8),false).isEmpty(),"published two-head assembly failed to admit gravel on its original drives"))
         .thenWaitUntil(()->{var stock=left.kit().get(FanModuleContent.CARGO.get());h.assertTrue(stock!=null&&stock.copyTag().getBoolean("Rolled"),"waiting for real post-roll/pre-ejection tick");})
         .thenExecute(()->{
             frozen[0]=left.kit().get(FanModuleContent.CARGO.get()).copyTag();
             h.assertTrue(!frozen[0].contains("Batch")&&frozen[0].getList("Products",Tag.TAG_COMPOUND).size()>=4&&right.itemPort(Direction.DOWN).extractItem(0,64,true).isEmpty(),"unpaid input or already-accessible product at handoff");
             p.setPos(b.getX()+.5,b.getY(),b.getZ()+1.5);h.assertTrue(p.gameMode.destroyBlock(b),"survival break on the old right head failed");
             var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(b).inflate(1.5));
             h.assertTrue(drops.size()==1&&drops.getFirst().getItem().get(FanModuleContent.CARGO.get()).copyTag().equals(frozen[0])
                    &&l.getBlockState(a).isAir()&&l.getBlockState(b).isAir()&&l.getBlockEntity(next)==neighbor,"old pair mining changed the roll, left two payouts or damaged its neighbour");
             var kit=drops.getFirst().getItem();drops.getFirst().discard();
             l.removeBlock(a.east(),false);l.removeBlock(b.west(),false);
             // Occupy the square where old item placement would try to install or remove a second head.
             l.setBlockAndUpdate(b,single);var sentinel=l.getBlockEntity(b);l.setBlockAndUpdate(a.below(),Blocks.STONE.defaultBlockState());
             p.setPos(a.getX()+.5,a.getY(),a.getZ()-2);p.setYRot(0);p.setItemInHand(InteractionHand.MAIN_HAND,kit);
             p.gameMode.useItemOn(p,l,kit,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(a.below()).add(0,.5,0),Direction.UP,a.below(),false));
             moved[0]=(RollCrusherEntity)l.getBlockEntity(a);
             h.assertTrue(moved[0]!=null&&moved[0].integrated()&&p.getMainHandItem().isEmpty()&&moved[0].peer()==null
                     &&l.getBlockEntity(b)==sentinel&&l.getBlockEntity(next)==neighbor,"repacked item did not install a single independent housing");
             var disk=moved[0].saveWithFullMetadata(l.registryAccess());
             h.assertTrue(!disk.contains("RollPair")&&disk.getCompound("RollStock").equals(frozen[0]),"new housing retained an old pairing or changed real products");
             moved[0].loadWithComponents(disk,l.registryAccess());
         }).thenIdle(12).thenExecute(()->{
             h.assertTrue(moved[0].kit().get(FanModuleContent.CARGO.get()).copyTag().equals(frozen[0])&&moved[0].itemPort(Direction.DOWN).extractItem(0,64,true).isEmpty(),"unpowered full reload released or rerolled paid work");
             motor(l,a.east(),Direction.WEST,-64);
         }).thenWaitUntil(()->h.assertTrue(!moved[0].itemPort(Direction.DOWN).getStackInSlot(0).isEmpty(),"reversed common shaft failed to discharge legacy products"))
         .thenExecute(()->{
             var out=moved[0].itemPort(Direction.DOWN);
             for(var n:frozen[0].getList("Products",Tag.TAG_COMPOUND)){var expected=ItemStack.parseOptional(l.registryAccess(),(CompoundTag)n);
                 h.assertTrue(ItemStack.matches(expected,out.extractItem(0,64,false)),"restored paid roll differs from its original result");}
             h.assertTrue(out.extractItem(0,64,false).isEmpty(),"extra payment after moving an already rolled batch");
             var sentinel=l.getBlockEntity(b);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);h.assertTrue(p.gameMode.destroyBlock(a),"could not mine the new housing");
             h.assertTrue(l.getBlockEntity(b)==sentinel&&l.getBlockEntity(next)==neighbor&&out.extractItem(0,64,false).isEmpty(),"new removal affected its independent neighbour or stale port");
             LogUtils.getLogger().info("ROLL_LEGACY_MAP source=0.21.0 actualHistoricalUUIDs=true migratedAtPaidRoll=true exactOutputsAndNeighboursPreserved=true");
         }).thenSucceed();
    }
}
