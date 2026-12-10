package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.MachineItemSides.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class KilnSideGameTests {
    static IntegratedKilnMenu open(ServerPlayer p,IntegratedKilnEntity k,int id){
        var m=new IntegratedKilnMenu(id,p.getInventory(),k);p.containerMenu=m;return m;
    }
    static boolean set(IntegratedKilnMenu menu,ServerPlayer p,Face f,Mode m){
        return menu.clickMenuButton(p,IntegratedKilnMenu.sideButton(f,m));
    }
    @GameTest(template="test_room",timeoutTicks=160)
    public static void kilnFacesKeepLegacyInventoryAndRestrictBothAutomationPaths(GameTestHelper h){
        var l=h.getLevel();var k=IntegratedKilnGameTests.kiln(h,new BlockPos(3,3,3));var at=k.getBlockPos();
        l.setBlockAndUpdate(at,k.getBlockState().setValue(AbstractFurnaceBlock.FACING,Direction.NORTH));
        k.installLiner();var item=new ItemStack(Items.RAW_IRON,5);item.set(DataComponents.CUSTOM_NAME,Component.literal("Old bog iron"));
        k.setItem(IntegratedKilnEntity.baySlot(0,58),item.copy());var legacy=k.saveWithFullMetadata(l.registryAccess());
        legacy.remove("KilnItemSides");k.loadWithComponents(legacy,l.registryAccess());
        for(var d:Direction.values()){
            var expected=d==Direction.UP?Mode.INTAKE:d==Direction.DOWN?Mode.OUTPUT:Mode.FUEL;
            h.assertTrue(k.sideMode(d)==expected,"old save changed route for "+d);
        }
        h.assertTrue(k.capacity()==59&&ItemStack.matches(item,k.getItem(IntegratedKilnEntity.baySlot(0,58))),"loading old save lost lined stock");
        var cached=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.NORTH);
        var up=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.UP);
        var p=IntegratedKilnGameTests.actor(h,at);var menu=open(p,k,21);
        var stone=new ItemStack(Items.COBBLESTONE,3);var coal=new ItemStack(Items.COAL);
        h.assertTrue(cached!=null&&up!=null&&cached.getSlots()==59&&cached.isItemValid(0,coal)&&!cached.isItemValid(0,stone)
                &&up.isItemValid(0,stone)&&!up.isItemValid(0,coal),"default capability did not preserve feed permissions");
        h.assertTrue(menu.clickMenuButton(p,IntegratedKilnMenu.SIDES)&&set(menu,p,Face.FRONT,Mode.INTAKE),"could not select front intake");
        h.assertTrue(cached.insertItem(0,stone.copy(),false).isEmpty()&&cached.insertItem(1,coal.copy(),false).is(Items.COAL)
                &&cached.extractItem(0,1,false).isEmpty()&&k.canPlaceItemThroughFace(IntegratedKilnEntity.baySlot(0,0),stone,Direction.NORTH)
                &&!k.canPlaceItemThroughFace(IntegratedKilnEntity.baySlot(1,0),coal,Direction.NORTH),"wrong ingredient or withdrawal accepted on intake");
        h.assertTrue(set(menu,p,Face.FRONT,Mode.DISABLED)&&cached.getSlots()==0&&k.getSlotsForFace(Direction.NORTH).length==0
                &&cached.insertItem(0,stone.copy(),false).getCount()==3&&cached.extractItem(0,1,false).isEmpty()
                &&!k.canPlaceItemThroughFace(IntegratedKilnEntity.baySlot(0,0),stone,Direction.NORTH),"closed face still exposed items");
        h.assertTrue(set(menu,p,Face.FRONT,Mode.OUTPUT)&&set(menu,p,Face.TOP,Mode.DISABLED),"could not reroute output");
        int output=IntegratedKilnEntity.baySlot(2,0),fuel=IntegratedKilnEntity.baySlot(1,0);
        k.setItem(output,new ItemStack(Items.IRON_INGOT,2));k.setItem(fuel,new ItemStack(Items.COAL,2));k.setItem(fuel+1,new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(cached.extractItem(0,1,false).is(Items.IRON_INGOT)&&cached.insertItem(0,stone.copy(),false).is(Items.COBBLESTONE)
                &&k.canTakeItemThroughFace(fuel+1,k.getItem(fuel+1),Direction.NORTH)
                &&!k.canTakeItemThroughFace(fuel,k.getItem(fuel),Direction.NORTH),"output leaked fuel or lost spent-bucket pickup");
        h.assertTrue(cached.extractItem(59+2,1,false).isEmpty()&&cached.extractItem(59+3,1,false).is(Items.WATER_BUCKET),
                "NeoForge port extracted live coal or stranded spent container");
        var snapshot=k.saveWithFullMetadata(l.registryAccess());
        var copy=(IntegratedKilnEntity)BlockEntity.loadStatic(at,k.getBlockState(),snapshot,l.registryAccess());
        h.assertTrue(copy!=null&&copy.sideMode(Direction.NORTH)==Mode.OUTPUT&&copy.sideMode(Direction.UP)==Mode.DISABLED
                &&copy.capacity()==59&&ItemStack.matches(item,copy.getItem(IntegratedKilnEntity.baySlot(0,58))),"routing and stock failed NBT round trip");
        var rightPort=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.EAST);
        l.setBlockAndUpdate(at,k.getBlockState().setValue(AbstractFurnaceBlock.FACING,Direction.EAST));
        h.assertTrue(k.sideMode(Direction.EAST)==Mode.OUTPUT&&cached.isItemValid(0,coal)&&rightPort!=null
                &&rightPort.extractItem(0,1,false).is(Items.IRON_INGOT)&&up.getSlots()==0,"cached ports or physical front failed to rotate");
        // A vanilla hopper alternates between a closed top and a newly enabled intake; no handler is recreated by the test.
        l.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        var hopper=(HopperBlockEntity)l.getBlockEntity(at.above());hopper.setItem(0,new ItemStack(Items.RAW_COPPER,2));
        h.runAtTickTime(15,()->{
            h.assertTrue(hopper.countItem(Items.RAW_COPPER)==2,"closed top accepted a native hopper push");
            h.assertTrue(set(menu,p,Face.TOP,Mode.INTAKE),"top could not reopen");
        });
        h.runAtTickTime(48,()->{
            h.assertTrue(hopper.countItem(Items.RAW_COPPER)==0&&k.countItem(Items.RAW_COPPER)==2,"existing hopper missed a live route change");
            h.assertTrue(menu.clickMenuButton(p,IntegratedKilnMenu.RESET_SIDES)&&k.sideMode(Direction.EAST)==Mode.FUEL
                    &&k.sideMode(Direction.DOWN)==Mode.OUTPUT&&k.sideMode(Direction.UP)==Mode.INTAKE,"reset did not restore all face defaults");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void kilnSideEditsRequireCurrentAuthorizedViewerAndSyncOtherMenus(GameTestHelper h){
        var l=h.getLevel();var k=IntegratedKilnGameTests.kiln(h,new BlockPos(3,3,3));var at=k.getBlockPos();
        var a=IntegratedKilnGameTests.actor(h,at);var b=IntegratedKilnGameTests.actor(h,at);var ma=open(a,k,22);var mb=open(b,k,23);
        h.assertTrue(!set(ma,a,Face.TOP,Mode.DISABLED)&&ma.clickMenuButton(a,IntegratedKilnMenu.SIDES)
                &&!mb.showingSides()&&!ma.onPage(0),"panel leaked between viewers or allowed a blind edit");
        int[] latest={-1};
        mb.addSlotListener(new ContainerListener(){
            public void slotChanged(AbstractContainerMenu m,int slot,ItemStack s){}
            public void dataChanged(AbstractContainerMenu m,int field,int value){if(field==7+Face.TOP.ordinal())latest[0]=value;}
        });
        h.assertTrue(set(ma,a,Face.TOP,Mode.DISABLED),"authorized owner could not edit");
        mb.broadcastChanges();h.assertTrue(latest[0]==Mode.DISABLED.ordinal()&&!mb.showingSides(),"other viewer did not receive synced role or was moved to a different page");
        h.assertTrue(!set(ma,b,Face.TOP,Mode.OUTPUT),"wrong player mutated a menu");
        b.setGameMode(GameType.ADVENTURE);mb.clickMenuButton(b,IntegratedKilnMenu.SIDES);
        h.assertTrue(!set(mb,b,Face.TOP,Mode.OUTPUT)&&!mb.clickMenuButton(b,IntegratedKilnMenu.RESET_SIDES),"read-only viewer changed settings");b.setGameMode(GameType.SURVIVAL);
        a.containerMenu=a.inventoryMenu;h.assertTrue(!set(ma,a,Face.TOP,Mode.FUEL),"stale menu changed settings");a.containerMenu=ma;
        a.setPos(at.getX()+40,at.getY(),at.getZ());h.assertTrue(!set(ma,a,Face.TOP,Mode.FUEL),"distant viewer changed settings");
        a.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        var locked=k.saveCustomOnly(l.registryAccess());new LockCode("Kiln key").addToTag(locked);k.loadCustomOnly(locked,l.registryAccess());
        h.assertTrue(!set(mb,b,Face.TOP,Mode.FUEL)&&!ma.clickMenuButton(a,IntegratedKilnMenu.RESET_SIDES)
                &&k.sideMode(Direction.UP)==Mode.DISABLED,"locking an open kiln did not stop unauthorized changes");
        var key=new ItemStack(Items.TRIPWIRE_HOOK);key.set(DataComponents.CUSTOM_NAME,Component.literal("Kiln key"));
        a.setItemInHand(InteractionHand.MAIN_HAND,key);h.assertTrue(ma.clickMenuButton(a,IntegratedKilnMenu.RESET_SIDES)&&k.sideMode(Direction.UP)==Mode.INTAKE,"key holder could not restore defaults");
        l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());h.assertTrue(!set(ma,a,Face.TOP,Mode.DISABLED),"removed kiln accepted edits");
        h.succeed();
    }
}
