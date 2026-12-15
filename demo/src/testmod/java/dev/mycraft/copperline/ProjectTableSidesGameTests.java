package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class ProjectTableSidesGameTests {
    @GameTest(template="test_room")
    public static void tableSideControlsArePrivateButMachineSettingsAreSharedAndProtected(GameTestHelper h){
        var fixture=new ProjectTableGameTests.Bench(h);var t=fixture.table;var p=fixture.p;var level=h.getLevel();
        t.installDrawer(false);
        var a=fixture.open(p);var guest=fixture.viewer("TableObserver");var b=fixture.open(guest);
        h.assertTrue(a.clickMenuButton(p,3)&&a.page()==1&&b.page()==0,"independent starting pages");
        int set=ProjectTableMenu.sideButton(Face.RIGHT,PortMode.CRAFTED_OUTPUT);
        h.assertTrue(!a.clickMenuButton(p,set),"edited port with panel closed");
        a.setCarried(new ItemStack(Items.IRON_INGOT));
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.SIDES),"opened sides with a held cursor");
        a.setCarried(ItemStack.EMPTY);
        h.assertTrue(a.clickMenuButton(p,ProjectTableMenu.SIDES)&&a.showingSides()&&!b.showingSides(),"sides tab moved the other viewer");
        int[] role={-1};b.addSlotListener(new ContainerListener(){
            public void slotChanged(AbstractContainerMenu menu,int slot,ItemStack s){}
            public void dataChanged(AbstractContainerMenu menu,int field,int value){if(field==7+Face.RIGHT.ordinal())role[0]=value;}
        });
        h.assertTrue(a.clickMenuButton(p,set)&&t.sideMode(Direction.EAST)==PortMode.CRAFTED_OUTPUT,"right face on north-facing table");
        b.broadcastChanges();
        h.assertTrue(role[0]==PortMode.CRAFTED_OUTPUT.ordinal()&&b.mode(Face.RIGHT)==PortMode.CRAFTED_OUTPUT&&!b.showingSides(),"second viewer did not sync");
        level.setBlockAndUpdate(fixture.at,t.getBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        b.broadcastChanges();
        h.assertTrue(b.front()==Direction.EAST&&t.sideMode(Direction.SOUTH)==PortMode.CRAFTED_OUTPUT,"relative face did not rotate");
        int hidden=ProjectTableMenu.drawerMenuSlot(27);t.setItem(36,new ItemStack(Items.DIAMOND));
        a.clicked(hidden,0,ClickType.PICKUP,p);
        h.assertTrue(!a.getSlot(hidden).isActive()&&a.getCarried().isEmpty()&&t.getItem(36).is(Items.DIAMOND)
                &&!a.clickMenuButton(p,2)&&!a.clickMenuButton(p,1),"covered drawer accepted a click/sort/page request");
        h.assertTrue(a.clickMenuButton(p,ProjectTableMenu.BACK_TO_DRAWER)&&a.page()==1&&a.getSlot(hidden).isActive(),"return lost the drawer page");
        a.clickMenuButton(p,ProjectTableMenu.SIDES);
        h.assertTrue(!a.clickMenuButton(guest,ProjectTableMenu.RESET_SIDES),"wrong viewer edited table");
        p.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.RESET_SIDES),"adventure viewer edited table");
        p.setGameMode(GameType.SURVIVAL);p.containerMenu=p.inventoryMenu;
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.RESET_SIDES),"closed menu edited table");p.containerMenu=a;
        var tag=t.saveCustomOnly(level.registryAccess());new LockCode("Side key").addToTag(tag);t.loadCustomOnly(tag,level.registryAccess());
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.RESET_SIDES),"locked table allowed stale open viewer to edit");
        p.setItemInHand(InteractionHand.MAIN_HAND,ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK,"Side key",1));
        h.assertTrue(a.clickMenuButton(p,ProjectTableMenu.RESET_SIDES),"key holder could not restore defaults");
        for(var face:Face.values())h.assertTrue(t.sideMode(face)==PortMode.STORAGE,"reset skipped "+face);
        p.setPos(fixture.at.getX()+32,fixture.at.getY(),fixture.at.getZ());
        h.assertTrue(!a.clickMenuButton(p,set),"distant viewer edited side");
        level.setBlockAndUpdate(fixture.at,Blocks.AIR.defaultBlockState());
        h.assertTrue(!a.clickMenuButton(p,set),"removed table accepted side edit");h.succeed();
    }

    @GameTest(template="test_room")
    public static void takeReturnsOnlyAlreadyCraftedStockAndNeverDuplicatesAStalePreview(GameTestHelper h){
        var fixture=new ProjectTableGameTests.Bench(h);var t=fixture.table;var p=fixture.p;
        var a=fixture.open(p);var guest=fixture.viewer("TableCollector");var b=fixture.open(guest);
        t.setItem(4,new ItemStack(Items.OAK_LOG));fixture.pin(a); // a payable recipe alone is not buffered stock
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER)&&t.getItem(4).getCount()==1,"manual recovery initiated a craft");
        t.setPinned(false);var stock=ProjectTableGameTests.marked(Items.OAK_PLANKS,"Ticket stock",5);
        t.setBufferedCraft(stock);a.broadcastChanges();b.broadcastChanges();
        var display=a.getSlot(ProjectTableMenu.BUFFER_MIRROR);
        h.assertTrue(ItemStack.matches(display.getItem(),stock)&&!display.isActive()&&!display.mayPickup(p)&&!display.mayPlace(stock)
                &&display.remove(5).isEmpty()&&!a.transferInventorySlots().contains(display),"display stock became an extractable ingredient");
        display.getItem().shrink(2);display.set(ItemStack.EMPTY);a.bufferedOutput().shrink(1);
        h.assertTrue(ItemStack.matches(a.bufferedOutput(),stock)&&ItemStack.matches(t.bufferedCraft(),stock),"client display could mutate stock");
        a.setCarried(new ItemStack(Items.OAK_PLANKS));
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER)&&ItemStack.matches(t.bufferedCraft(),stock),"mismatched cursor took a labelled item");
        p.setGameMode(GameType.ADVENTURE);a.setCarried(ItemStack.EMPTY);
        h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER),"read-only viewer spent buffered stock");
        p.setGameMode(GameType.SURVIVAL);a.setCarried(stock.copyWithCount(62));
        h.assertTrue(a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER)&&ItemStack.matches(a.getCarried(),stock.copyWithCount(64))
                &&ItemStack.matches(t.bufferedCraft(),stock.copyWithCount(3))&&!a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER),
                "matching cursor capacity or leftover count wrong");
        // The other viewer still has a five-item mirror and no pinned plan or output face.
        h.assertTrue(ItemStack.matches(b.bufferedOutput(),stock)&&b.clickMenuButton(guest,ProjectTableMenu.TAKE_BUFFER)
                &&ItemStack.matches(b.getCarried(),stock.copyWithCount(3))&&t.bufferedCraft().isEmpty(),"stale second viewer recovered the wrong amount");
        a.setCarried(ItemStack.EMPTY);h.assertTrue(!a.clickMenuButton(p,ProjectTableMenu.TAKE_BUFFER)
                &&t.getItem(4).is(Items.OAK_LOG)&&!t.isPinned(),"emptied buffer created another recipe");h.succeed();
    }
}
