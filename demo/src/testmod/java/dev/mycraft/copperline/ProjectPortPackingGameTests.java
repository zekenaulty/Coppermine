package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import static dev.mycraft.copperline.ProjectTableEntity.PortMode.*;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class ProjectPortPackingGameTests {
    @GameTest(template="test_room")
    public static void oldDrawerFacesAndCachedViewsFollowNewRolesAndRotation(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h); var t=b.table; var l=h.getLevel();
        t.loadCustomOnly(new CompoundTag(),l.registryAccess());
        for(var face:Direction.values()) {
            var port=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,face);
            h.assertTrue(t.sideMode(face)==STORAGE && port!=null && port.getSlots()==27,"legacy drawer missing on "+face);
        }
        t.setSideMode(Face.FRONT,INPUT);
        var oldFront=t.front(); var cached=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,oldFront);
        var wood=new ItemStack(Items.OAK_LOG);
        h.assertTrue(cached.insertItem(0,wood.copy(),false).isEmpty() && cached.extractItem(0,1,false).isEmpty()
            && t.countItem(Items.OAK_LOG)==1,"input-only role leaked a drawer item");
        t.setSideMode(Face.TOP,DISABLED);
        var unsided=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,null);
        h.assertTrue(unsided!=null && unsided.getSlots()==0 && !unsided.insertItem(0,wood.copy(),false).isEmpty(),"unsided request bypassed top");
        l.setBlockAndUpdate(b.at,t.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,oldFront.getOpposite()));
        h.assertTrue(t.sideMode(oldFront)==STORAGE && ItemStack.matches(cached.extractItem(0,1,false),wood),"cached world face failed to follow rotated block");
        t.setSideMode(Face.BACK,CRAFTED_OUTPUT);
        h.assertTrue(cached.getSlots()==1 && cached.getStackInSlot(0).isEmpty() && !cached.isItemValid(0,wood)
            && !cached.insertItem(0,wood.copy(),false).isEmpty(),"original cached drawer remained live under crafted output");
        h.assertTrue(!t.isFactoryDefault() && t.canResetMachine(),"customized empty table eligible to stack");
        t.resetSides();
        h.assertTrue(cached.getSlots()==27 && unsided.getSlots()==27 && t.isFactoryDefault(),"reset failed to restore factory access");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void paidPlanksSurviveUnpinRealBreakCarryAndReinstallation(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h); var t=b.table; var l=h.getLevel();
        t.setSideMode(Face.FRONT,CRAFTED_OUTPUT); t.setSideMode(Face.TOP,INPUT);
        t.setItem(4,new ItemStack(Items.OAK_LOG)); t.setPinned(true);
        var stale=l.getCapability(Capabilities.ItemHandler.BLOCK,b.at,t.front());
        h.assertTrue(ItemStack.matches(stale.extractItem(0,1,false),new ItemStack(Items.OAK_PLANKS)), "could not draw first plank");
        t.setPinned(false); t.resetMachine(b.p);
        h.assertTrue(t.isEmpty() && !t.canResetMachine() && !t.isFactoryDefault() && t.bufferedCraft().getCount()==3,
            "reset ignored paid output after last log was spent");
        h.assertTrue(b.p.gameMode.destroyBlock(b.at),"could not mine working table");
        var moved=ProjectTableGameTests.pickUpAndPlace(h,b.p,b.at,b.at.east(2),true);
        h.assertTrue(stale.getSlots()==0 && stale.extractItem(0,4,false).isEmpty(),"old address dispensed packed inventory");
        h.assertTrue(moved.sideMode(Face.FRONT)==CRAFTED_OUTPUT && moved.sideMode(Face.TOP)==INPUT && !moved.isPinned(),
            "relative side assignments or unpinned state lost on move");
        var restored=l.getCapability(Capabilities.ItemHandler.BLOCK,moved.getBlockPos(),moved.front());
        h.assertTrue(ItemStack.matches(restored.extractItem(0,64,false),new ItemStack(Items.OAK_PLANKS,3))
            && restored.extractItem(0,64,false).isEmpty(),"moved remaining batch was lost or duplicated");
        moved.resetMachine(b.p);
        h.assertTrue(moved.isFactoryDefault() && restored.getSlots()==27,"empty machine reset left custom settings");
        h.succeed();
    }
}
