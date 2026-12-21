package dev.zythis.coppermine;

import java.util.*;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ShiftTransmissionGameTests {
    private record Rig(ShiftTransmissionBlock block,Direction.Axis plane,Direction input){}
    private static Direction control(Rig r){
        if(r.block.isGearbox())return Direction.fromAxisAndDirection(r.plane,Direction.AxisDirection.POSITIVE);
        return r.input.getAxis()==Direction.Axis.Y?Direction.NORTH:Direction.UP;
    }
    private static BlockPos referenceShift(BlockPos b,Rig r){return r.block.isGearbox()?b.relative(r.input):b;}
    private static boolean inverted(Rig r){return r.block==ShiftTransmissionContent.INVERTED.get()||r.block==ShiftTransmissionContent.INVERTED_GEARBOX.get();}
    private static void signal(GameTestHelper h,BlockPos a,BlockPos b,Rig r,boolean power){
        h.getLevel().setBlockAndUpdate(a.relative(control(r)),power?Blocks.REDSTONE_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(referenceShift(b,r).relative(control(r)),power!=inverted(r)?Blocks.REDSTONE_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState());
    }
    private static void build(GameTestHelper h,BlockPos a,BlockPos b,Rig r){
        var l=h.getLevel();
        l.setBlockAndUpdate(a,r.block.defaultBlockState().setValue(BlockStateProperties.AXIS,r.plane));
        if(r.block.isGearbox())l.setBlockAndUpdate(b,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,r.plane));
        l.setBlockAndUpdate(referenceShift(b,r),AllBlocks.GEARSHIFT.getDefaultState().setValue(BlockStateProperties.AXIS,r.input.getAxis()));
        for(var d:Direction.values())if(d!=r.input&&r.block.hasShaftTowards(l,a,l.getBlockState(a),d)){
            var shaft=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,d.getAxis());
            l.setBlockAndUpdate(a.relative(d),shaft);l.setBlockAndUpdate(b.relative(d),shaft);
        }
        signal(h,a,b,r,false);
        RollCrusherGameTests.motor(l,a.relative(r.input),r.input.getOpposite(),64);
        RollCrusherGameTests.motor(l,referenceShift(b,r).relative(r.input),r.input.getOpposite(),64);
    }
    private static void check(GameTestHelper h,BlockPos a,BlockPos b,Rig r,boolean power){
        var l=h.getLevel();
        h.assertTrue(l.getBlockState(a).is(r.block)&&l.getBlockState(a).getValue(ShiftTransmissionBlock.POWERED)==power,"transmission lost its state");
        for(var d:Direction.values())if(d!=r.input&&r.block.hasShaftTowards(l,a,l.getBlockState(a),d)){
            var actual=(KineticBlockEntity)l.getBlockEntity(a.relative(d));var ref=(KineticBlockEntity)l.getBlockEntity(b.relative(d));
            h.assertTrue(actual!=null&&ref!=null&&Math.abs(ref.getSpeed())==64&&actual.getSpeed()==ref.getSpeed(),
                r.block.getDescriptionId()+" plane="+r.plane+" input="+r.input+" output="+d+" signal="+power+" actual="+(actual==null?"missing":actual.getSpeed())+" native="+(ref==null?"missing":ref.getSpeed()));
        }
    }
    private static void clear(GameTestHelper h,BlockPos a,BlockPos b){
        for(var p:List.of(a,b))for(int x=-3;x<=3;x++)for(int y=-3;y<=3;y++)for(int z=-3;z<=3;z++)h.getLevel().setBlockAndUpdate(p.offset(x,y,z),Blocks.AIR.defaultBlockState());
    }
    @GameTest(template="test_room",timeoutTicks=1900)
    public static void allPlanesAndInputFacesMatchRealCreateAssembliesAcrossRedstoneEdges(GameTestHelper h){
        var a=h.absolutePos(new BlockPos(4,13,4));var b=a.above(10);var seq=h.startSequence();
        var rigs=new ArrayList<Rig>();
        for(var block:List.of(ShiftTransmissionContent.INVERTED.get(),ShiftTransmissionContent.GEARBOX.get(),ShiftTransmissionContent.INVERTED_GEARBOX.get()))
            for(var axis:Direction.Axis.values())for(var input:Direction.values())
                if(block.isGearbox()?input.getAxis()!=axis:input.getAxis()==axis)rigs.add(new Rig(block,axis,input));
        for(var r:rigs){
            seq.thenExecute(()->build(h,a,b,r)).thenIdle(12).thenExecute(()->check(h,a,b,r,false))
                .thenExecute(()->signal(h,a,b,r,true)).thenIdle(12).thenExecute(()->check(h,a,b,r,true))
                .thenExecute(()->signal(h,a,b,r,false)).thenIdle(12).thenExecute(()->check(h,a,b,r,false))
                .thenExecute(()->clear(h,a,b)).thenIdle(2);
        }
        seq.thenSucceed();
    }
    @GameTest(template="test_room")
    public static void recipesUseRealComponentsAndVerticalCasesDropTheirOwnItem(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(4,14,4));
        for(var block:List.of(ShiftTransmissionContent.INVERTED.get(),ShiftTransmissionContent.GEARBOX.get(),ShiftTransmissionContent.INVERTED_GEARBOX.get()))for(var axis:Direction.Axis.values()){
            l.setBlockAndUpdate(p,block.defaultBlockState().setValue(BlockStateProperties.AXIS,axis));
            var drops=Block.getDrops(l.getBlockState(p),l,p,l.getBlockEntity(p));
            h.assertTrue(drops.size()==1&&drops.getFirst().is(block.isGearbox()&&axis!=Direction.Axis.Y?(block==ShiftTransmissionContent.INVERTED_GEARBOX.get()?ShiftTransmissionContent.VERTICAL_INVERTED_GEARBOX.get():ShiftTransmissionContent.VERTICAL_GEARBOX.get()):block.asItem()),"vertical transmission became the native Create gearbox");
            int ports=0;for(var d:Direction.values())if(block.hasShaftTowards(l,p,l.getBlockState(p),d))ports++;
            h.assertTrue(ports==(block.isGearbox()?4:2),"wrong shaft plane");
        }
        for(var row:List.of(
            new String[]{"inverted_gearshift","create:gearshift","minecraft:redstone_torch","coppermine:inverted_gearshift"},
            new String[]{"gearshift_gearbox","create:gearshift","create:gearbox","coppermine:gearshift_gearbox"},
            new String[]{"inverted_gearshift_gearbox","coppermine:inverted_gearshift","create:gearbox","coppermine:inverted_gearshift_gearbox"},
            new String[]{"gearshift_vertical_gearbox","create:gearshift","create:vertical_gearbox","coppermine:vertical_gearshift_gearbox"})){
            var recipe=l.getRecipeManager().byKey(Copperline.id(row[0])).orElseThrow().value();
            var grid=CraftingInput.of(2,1,List.of(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(row[1]))),new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(row[2])))));
            var crafting=(net.minecraft.world.item.crafting.CraftingRecipe)recipe;
            h.assertTrue(crafting.matches(grid,l)&&crafting.assemble(grid,l.registryAccess()).is(BuiltInRegistries.ITEM.get(ResourceLocation.parse(row[3]))),"missing component recipe "+row[0]);
        }
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void verticalItemsPlaceUprightAlignWithShaftsAndConvertWithoutExtraParts(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(4,14,4));var p=RollCrusherGameTests.actor(l);
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+3);p.setShiftKeyDown(false);
        l.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
        for(var item:List.of(ShiftTransmissionContent.VERTICAL_GEARBOX.get(),ShiftTransmissionContent.VERTICAL_INVERTED_GEARBOX.get())){
            h.assertTrue(item.getBlock().asItem()!=item,"vertical registration replaced the normal block item");
            for(var facing:Direction.Plane.HORIZONTAL){
                l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());p.setYRot(facing.toYRot());
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item));
                var hit=new BlockHitResult(Vec3.atCenterOf(at.below()).add(0,.5,0),Direction.UP,at.below(),false);
                p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
                h.assertTrue(l.getBlockState(at).is(item.getBlock())&&p.getMainHandItem().isEmpty(),"vertical item did not place natively");
                var block=(ShiftTransmissionBlock)item.getBlock();
                h.assertTrue(block.hasShaftTowards(l,at,l.getBlockState(at),Direction.UP)&&block.hasShaftTowards(l,at,l.getBlockState(at),Direction.DOWN),"upright item lacks vertical shafts");
                var drops=Block.getDrops(l.getBlockState(at),l,at,l.getBlockEntity(at));
                h.assertTrue(drops.size()==1&&drops.getFirst().is(item),"upright placement drops the wrong item");
            }
            l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            l.setBlockAndUpdate(at.west(),AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item));
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at.below()).add(0,.5,0),Direction.UP,at.below(),false));
            h.assertTrue(l.getBlockState(at).getValue(BlockStateProperties.AXIS)==Direction.Axis.Z,"upright item did not align with the west shaft");
            l.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());
            l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            String id=item==ShiftTransmissionContent.VERTICAL_GEARBOX.get()?"vertical_gearshift_gearbox":"vertical_inverted_gearshift_gearbox";
            var toVertical=(net.minecraft.world.item.crafting.CraftingRecipe)l.getRecipeManager().byKey(Copperline.id(id)).orElseThrow().value();
            var toNormal=(net.minecraft.world.item.crafting.CraftingRecipe)l.getRecipeManager().byKey(Copperline.id(id+"_to_horizontal")).orElseThrow().value();
            var input=CraftingInput.of(1,1,List.of(new ItemStack(item.getBlock())));
            h.assertTrue(toVertical.matches(input,l)&&toVertical.assemble(input,l.registryAccess()).is(item),"one-slot upright conversion missing");
            input=CraftingInput.of(1,1,List.of(new ItemStack(item)));
            h.assertTrue(toNormal.matches(input,l)&&toNormal.assemble(input,l.registryAccess()).is(item.getBlock().asItem()),"one-slot horizontal conversion missing");
        }
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void createWrenchRotatesTheGearboxPlane(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(4,14,4));var block=ShiftTransmissionContent.INVERTED_GEARBOX.get();
        l.setBlockAndUpdate(at,block.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        var p=RollCrusherGameTests.actor(l);p.setPos(at.getX()+2,at.getY(),at.getZ());p.setShiftKeyDown(false);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.simibubi.create.AllItems.WRENCH.get()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at).add(.5,0,0),Direction.EAST,at,false));
        h.assertTrue(l.getBlockState(at).getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y&&l.getBlockState(at).is(block),"wrench did not turn the gearbox plane");
        h.succeed();
    }
}
