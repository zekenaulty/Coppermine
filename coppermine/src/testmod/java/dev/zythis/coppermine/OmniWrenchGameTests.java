package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

/** The Omni-Tool as the first wrench and as the line's inspector, in place of a copper ingot or paper. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniWrenchGameTests {
    static ItemStack wrench(){return OmniToolGameTests.fresh();}
    static net.minecraft.world.InteractionResult turn(ServerPlayer p,BlockPos at,boolean crouch){
        p.setShiftKeyDown(crouch);
        var ctx=new UseOnContext(p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.NORTH,at,false));
        var r=p.getMainHandItem().getItem().onItemUseFirst(p.getMainHandItem(),ctx);
        return r.consumesAction()?r:p.getMainHandItem().useOn(ctx);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void wrenchModeTurnsOrdinaryBlocksButNotHalves(GameTestHelper h){
        var l=h.getLevel();var p=OmniToolGameTests.smith(h);p.setItemInHand(InteractionHand.MAIN_HAND,wrench());
        h.assertTrue(OmniTool.mode(p.getMainHandItem())==OmniTool.Mode.SMART&&OmniTool.nextMode(p.getMainHandItem())==OmniTool.Mode.MINE,
            "a fresh tool starts in SMART mode, with the explicit modes after it (#400)");
        // Fallback wrench rotates blocks without their own right-click action (stairs, stripped logs) and crouched containers.
        var stairs=h.absolutePos(new BlockPos(2,2,2));
        l.setBlockAndUpdate(stairs,Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
        p.setShiftKeyDown(false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(stairs),Direction.UP,stairs,false));
        h.assertTrue(l.getBlockState(stairs).getValue(StairBlock.FACING)==Direction.EAST,"stairs did not turn a quarter: "+l.getBlockState(stairs));
        // Plain right-click on a furnace still opens its inventory; Ctrl / Shift+Ctrl absolute wrench rotates it instead.
        var furnace=h.absolutePos(new BlockPos(3,2,2));
        l.setBlockAndUpdate(furnace,Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        OmniWrench.setCtrl(p,true);
        try{
            // The left third of its front swings it away to the left (#400 nine regions); the centre would only roll it.
            var left=WrenchTurn.Basis.of(Direction.NORTH,p.getDirection()).aim(furnace,WrenchTurn.Region.LEFT);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(left,Direction.NORTH,furnace,false));
            h.assertTrue(l.getBlockState(furnace).getValue(BlockStateProperties.HORIZONTAL_FACING)==Direction.EAST,"Ctrl wrench override did not rotate a furnace");
            // Shift+Ctrl absolute wrench rotates an unstripped oak log without stripping its bark!
            var rawLog=h.absolutePos(new BlockPos(3,2,4));
            l.setBlockAndUpdate(rawLog,Blocks.OAK_LOG.defaultBlockState());
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(rawLog),Direction.NORTH,rawLog,false));
            h.assertTrue(l.getBlockState(rawLog).is(Blocks.OAK_LOG)&&l.getBlockState(rawLog).getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y,
                "Shift+Ctrl absolute wrench stripped or failed to rotate an unstripped log: "+l.getBlockState(rawLog));
        }finally{
            OmniWrench.setCtrl(p,false);
            p.setShiftKeyDown(false);
        }
        var hopper=h.absolutePos(new BlockPos(4,2,2));
        l.setBlockAndUpdate(hopper,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        turn(p,hopper,true);
        h.assertTrue(l.getBlockState(hopper).getValue(HopperBlock.FACING)!=Direction.DOWN,"crouching steps a hopper's facing");
        var strippedLog=h.absolutePos(new BlockPos(2,2,4));
        l.setBlockAndUpdate(strippedLog,Blocks.STRIPPED_OAK_LOG.defaultBlockState());
        turn(p,strippedLog,true);
        h.assertTrue(l.getBlockState(strippedLog).getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y,"crouching lays a stripped log down");
        var door=h.absolutePos(new BlockPos(4,2,4));
        l.setBlockAndUpdate(door,Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));
        l.setBlockAndUpdate(door.above(),Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        var before=l.getBlockState(door);turn(p,door,false);
        h.assertTrue(l.getBlockState(door)==before,"half of a door must not turn on its own");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void bareShaftTurnsWithOrWithoutEngineering(GameTestHelper h){
        var l=h.getLevel();var p=OmniToolGameTests.smith(h);p.setItemInHand(InteractionHand.MAIN_HAND,wrench());
        var shaft=h.absolutePos(new BlockPos(2,2,2));
        var block=BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create","shaft"));
        l.setBlockAndUpdate(shaft,block.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        turn(p,shaft,false);
        h.assertTrue(l.getBlockState(shaft).getValue(BlockStateProperties.AXIS)==Direction.Axis.X,"a bare shaft should turn before engineering");
        l.setBlockAndUpdate(shaft,block.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        var engineer=OmniTool.add(wrench(),OmniTool.Function.ENGINEERING);
        p.setItemInHand(InteractionHand.MAIN_HAND,engineer);
        turn(p,shaft,false);
        h.assertTrue(l.getBlockState(shaft).is(block)&&l.getBlockState(shaft).getValue(BlockStateProperties.AXIS)!=Direction.Axis.Y,"Create's wrench logic should turn the shaft: "+l.getBlockState(shaft));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void theBenchWorksACreateWrenchInAtBuildingRankTwo(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var p=OmniToolGameTests.smith(h);var m=new ToolmakingMenu(1,p.getInventory(),t);p.containerMenu=m;
        var createWrench=new ItemStack(com.simibubi.create.AllItems.WRENCH.get());
        m.getSlot(ToolmakingMenu.TOOL).set(OmniToolGameTests.fresh());m.getSlot(ToolmakingMenu.MATERIAL).set(createWrench.copy());
        h.assertTrue(m.status()==ToolmakingMenu.NEEDS_BUILD_RANK&&m.detail()==CopperlineConfig.engineeringRank()&&m.preview().isEmpty(),"a rank 1 builder added engineering: "+m.status());
        Copperline.child(Copperline.data(p),"Building").putLong("Marks",BuilderSkill.START[CopperlineConfig.engineeringRank()-1]);
        m.slotsChanged(m.getSlot(ToolmakingMenu.TOOL).container);
        h.assertTrue(m.status()==ToolmakingMenu.ADD_ENGINEERING,"status "+m.status());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,p);
        var made=m.getCarried();
        h.assertTrue(OmniTool.has(made,OmniTool.Function.ENGINEERING)&&m.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"engineering not added or wrench not spent");
        m.setCarried(ItemStack.EMPTY);m.getSlot(ToolmakingMenu.TOOL).set(made);m.getSlot(ToolmakingMenu.MATERIAL).set(createWrench.copy());
        h.assertTrue(m.status()==ToolmakingMenu.NOTHING_TO_DO,"a second wrench should do nothing: "+m.status());
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void theOmniToolInspectsInPlaceOfCopperAndPaper(GameTestHelper h){
        var l=h.getLevel();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"OmniSurveyor"));
        var tool=wrench();
        h.assertTrue(Copperline.inspector(tool)&&Copperline.reader(tool),"the Omni-Tool should stand in for copper and paper");
        var worn=tool.copy();worn.setDamageValue(worn.getMaxDamage());
        h.assertTrue(!Copperline.inspector(worn),"a worn-out tool still inspects");
        var plain=h.absolutePos(new BlockPos(1,2,1));l.setBlockAndUpdate(plain,Blocks.BARREL.defaultBlockState());
        h.assertTrue(!Copperline.relevant(l,plain,tool)&&Copperline.relevant(l,plain,new ItemStack(Items.COPPER_INGOT)),"an ordinary barrel should be left to the wrench");
        var plainFurnace=h.absolutePos(new BlockPos(5,2,1));l.setBlockAndUpdate(plainFurnace,Blocks.FURNACE.defaultBlockState());
        h.assertTrue(!Copperline.relevant(l,plainFurnace,tool),"a lone furnace should be left to the wrench");
        var home=h.absolutePos(new BlockPos(3,2,3));CopperlineGameTests.station(l,home);
        h.assertTrue(Copperline.relevant(l,home,tool),"a station should be inspected");
        p.setPos(home.getX()+.5,home.getY(),home.getZ()+1.25);p.setItemInHand(InteractionHand.MAIN_HAND,tool.copy());
        Copperline.inspect(p,home,InteractionHand.MAIN_HAND);
        h.assertTrue(Copperline.data(p).contains(Copperline.HOME),"the Omni-Tool did not register the home station");
        h.assertTrue(p.getMainHandItem().is(ToolmakingContent.OMNI_TOOL.get()),"inspection must keep the tool");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theOmniToolReadsTheGravelMeasureOnAMillstone(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        l.setBlockAndUpdate(at,com.simibubi.create.AllBlocks.MILLSTONE.getDefaultState());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"OmniMiller"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setItemInHand(InteractionHand.MAIN_HAND,wrench());
        h.assertTrue(Copperline.relevant(l,at,p.getMainHandItem()),"a millstone should be inspected");
        Copperline.inspect(p,at,InteractionHand.MAIN_HAND);
        h.assertTrue(!Copperline.has(p,RefinerCommission.MILL)&&!Copperline.has(p,HydraulicCommission.FIELD_WORK),"an untried millstone signed something");
        // The stone has milled sand to gravel (the quarry trial) but stands idle: the water-mill check must not swallow the reading.
        var be=l.getBlockEntity(at);be.getPersistentData().putBoolean("CopperlineQuarryWitness",true);
        Copperline.inspect(p,at,InteractionHand.MAIN_HAND);
        h.assertTrue(Copperline.has(p,RefinerCommission.MILL),"the Omni-Tool did not read the gravel measure");
        h.assertTrue(!Copperline.has(p,HydraulicCommission.FIELD_WORK),"an idle millstone signed the water-mill field work");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void guiWorkstationsOpenNormallyWhileCtrlOverridesAndSneakWrenchesCreate(GameTestHelper h){
        var l=h.getLevel();var p=OmniToolGameTests.smith(h);
        OmniInteractionGameTests.localConnection(p);
        var engineer=OmniTool.add(OmniToolGameTests.fresh(),OmniTool.Function.ENGINEERING);
        p.setItemInHand(InteractionHand.MAIN_HAND,engineer);
        // 1. Plain right-click on a Golem Dock opens its menu and leaves its facing intact instead of rotating it away from its bench.
        var dockPos=h.absolutePos(new BlockPos(2,2,2));
        l.setBlockAndUpdate(dockPos,ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        ((ArtisanGolemEntity)l.getBlockEntity(dockPos)).tool.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
        p.setPos(dockPos.getX()+.5,dockPos.getY(),dockPos.getZ()+1.5);
        p.setShiftKeyDown(false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(dockPos),Direction.NORTH,dockPos,false));
        h.assertTrue(l.getBlockState(dockPos).getValue(AbstractMechanicalGolemBlock.FACING)==Direction.NORTH
            &&p.containerMenu!=p.inventoryMenu,"plain right-click rotated a working golem dock or failed to open its menu");
        p.closeContainer();
        // 2. Ctrl + right-click rotates the Golem Dock: the left of its side face swings it about the vertical (#400); Shift + Ctrl +
        // right-click dismantles a Create Millstone bypassing commission inspection.
        var millPos=h.absolutePos(new BlockPos(4,2,2));
        l.setBlockAndUpdate(millPos,com.simibubi.create.AllBlocks.MILLSTONE.getDefaultState());
        OmniWrench.setCtrl(p,true);
        try{
            p.setShiftKeyDown(false);
            var left=WrenchTurn.Basis.of(Direction.NORTH,p.getDirection()).aim(dockPos,WrenchTurn.Region.LEFT);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(left,Direction.NORTH,dockPos,false));
            h.assertTrue(l.getBlockState(dockPos).getValue(AbstractMechanicalGolemBlock.FACING)==Direction.EAST
                &&p.containerMenu==p.inventoryMenu,"Ctrl + right-click did not rotate the golem dock or opened its menu");
            p.setShiftKeyDown(true);
            p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(millPos),Direction.UP,millPos,false));
            h.assertTrue(l.getBlockState(millPos).isAir(),"Shift + Ctrl absolute wrench did not sneak-wrench the Create Millstone");
        }finally{
            OmniWrench.setCtrl(p,false);
            p.setShiftKeyDown(false);
        }
        h.succeed();
    }
}
