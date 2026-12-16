package dev.mycraft.copperline;

import dev.mycraft.copperline.AdvancedRefineryEntity.CobbleRoute;
import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real menus and the pinned button codec; no client clicks or socket transport are simulated here. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class RefineryMenuControlGameTests {
    private static boolean action(GameTestHelper h,AbstractContainerMenu menu,ServerPlayer player,int action){
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes,new ServerboundContainerButtonClickPacket(menu.containerId,action));
            var decoded=ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes);
            h.assertTrue(decoded.containerId()==menu.containerId&&decoded.buttonId()==action,"button packet changed its address");
            return menu.clickMenuButton(player,decoded.buttonId());
        }finally{bytes.release();}
    }
    private static AdvancedRefineryEntity plant(GameTestHelper h,BlockPos at){
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        return (AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void engineInstallUsesOneMatchingCursorMill(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,3,3));var plant=plant(h,at);
        var player=IntegratedKilnGameTests.actor(h,at);player.setGameMode(GameType.SURVIVAL);
        var menu=new AdvancedRefineryMenu(11,player.getInventory(),plant);player.containerMenu=menu;
        var mill=new ItemStack(WaterMillContent.ALL.get(2).get(),2);
        mill.set(MillGearing.OUTPUT_RPM.get(),32);
        int install=AdvancedRefineryMenu.INSTALL_ENGINE;
        menu.setCarried(mill.copy());
        h.assertTrue(!action(h,menu,player,install)&&ItemStack.matches(mill,menu.getCarried()),"installed from hidden tab");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(action(h,menu,player,AdvancedRefineryMenu.OPEN_TAB+AdvancedRefineryMenu.ENGINE),"engine tab");
        menu.setCarried(new ItemStack(Items.STONE));
        h.assertTrue(!action(h,menu,player,install)&&menu.getCarried().is(Items.STONE),"invalid item consumed");
        menu.setCarried(mill.copy());
        h.assertTrue(action(h,menu,player,install)&&menu.engineCount(0)==1&&menu.getCarried().getCount()==1,
                "did not install exactly one mill");
        h.assertTrue(ItemStack.matches(plant.removeEngine(0),mill.copyWithCount(1)),"lost gearbox settings");
        for(int i=0;i<RefineryEngines.LIMIT;i++)plant.installEngine(mill);
        h.assertTrue(!action(h,menu,player,install)&&ItemStack.matches(menu.getCarried(),mill.copyWithCount(1)),
                "full rack consumed the cursor");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void refineryRouteActionsSyncAndRejectClosedHiddenHeldOrUnauthorizedRequests(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,3,3));var plant=plant(h,at);
        var player=IntegratedKilnGameTests.actor(h,at);player.setGameMode(GameType.SURVIVAL);
        var menu=new AdvancedRefineryMenu(11,player.getInventory(),plant);
        int wash=AdvancedRefineryMenu.routeButton(CobbleRoute.GRAVEL_WASH);
        h.assertTrue(!action(h,menu,player,wash),"closed plant menu accepted a route");
        player.containerMenu=menu;
        h.assertTrue(menu.cobbleRoute()==CobbleRoute.GRAVEL_CRUSH,"old refinery default changed");
        var wire=new RegistryFriendlyByteBuf(Unpooled.buffer(),player.registryAccess());wire.writeBlockPos(at);
        var mirror=new AdvancedRefineryMenu(11,player.getInventory(),wire);wire.release();
        menu.addSlotListener(new ContainerListener(){
            public void slotChanged(AbstractContainerMenu ignored,int slot,ItemStack stack){}
            public void dataChanged(AbstractContainerMenu ignored,int field,int value){mirror.setData(field,value);}
        });
        for(var route:new CobbleRoute[]{CobbleRoute.GRAVEL_WASH,CobbleRoute.SAND_CRUSH,CobbleRoute.SAND_WASH,CobbleRoute.GRAVEL_CRUSH}){
            h.assertTrue(action(h,menu,player,AdvancedRefineryMenu.routeButton(route))&&plant.cobbleRoute()==route&&mirror.cobbleRoute()==route,
                    "explicit route did not reach server and synchronized mirror: "+route);
            h.assertTrue(!action(h,menu,player,AdvancedRefineryMenu.routeButton(route)),"unchanged route was treated as a new selection");
        }
        h.assertTrue(!action(h,menu,player,-1)&&!action(h,menu,player,AdvancedRefineryMenu.SELECT_COBBLE_ROUTE+CobbleRoute.values().length),
                "invalid route address was accepted");
        menu.view=AdvancedRefineryMenu.ENGINE;
        h.assertTrue(!action(h,menu,player,wash),"hidden Plant control changed a route");menu.view=AdvancedRefineryMenu.PLANT;
        menu.setCarried(new ItemStack(Items.STICK,7));
        h.assertTrue(!action(h,menu,player,wash)&&menu.getCarried().getCount()==7,"held cursor was consumed or route changed");menu.setCarried(ItemStack.EMPTY);
        player.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!action(h,menu,player,wash),"read-only viewer changed the production line");player.setGameMode(GameType.SURVIVAL);
        player.setPos(at.getX()+32,at.getY(),at.getZ());
        h.assertTrue(!action(h,menu,player,wash),"distant viewer changed the production line");
        h.assertTrue(plant.cobbleRoute()==CobbleRoute.GRAVEL_CRUSH&&plant.sourceCharges()==0,"rejected route actions produced or changed work");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void productsRoleIsRefineryOnlyAndKeepsLegacySideAddressesAndAuthority(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var ordinary=bench.open(bench.p);
        h.assertTrue(!ordinary.supportsProducts()&&action(h,ordinary,bench.p,ProjectTableMenu.SIDES),"ordinary table capability or side view wrong");
        for(var face:Face.values())h.assertTrue(!action(h,ordinary,bench.p,ProjectTableMenu.sideButton(face,PortMode.PRODUCTS)),
                "ordinary table accepted Products on "+face);
        h.assertTrue(action(h,ordinary,bench.p,38)&&bench.table.sideMode(Face.RIGHT)==PortMode.CRAFTED_OUTPUT,
                "legacy right/crafted action38 was reinterpreted");
        h.assertTrue(action(h,ordinary,bench.p,55)&&bench.table.sideMode(Face.BOTTOM)==PortMode.DISABLED,
                "legacy bottom/off action55 was reinterpreted");

        var at=h.absolutePos(new BlockPos(6,3,3));var plant=plant(h,at);
        var player=IntegratedKilnGameTests.actor(h,at);player.setGameMode(GameType.SURVIVAL);
        var menu=new ProjectTableMenu(12,player.getInventory(),plant.table());player.containerMenu=menu;menu.broadcastChanges();
        int products=ProjectTableMenu.sideButton(Face.FRONT,PortMode.PRODUCTS);
        h.assertTrue(menu.supportsProducts()&&!action(h,menu,player,products),"refinery capability missing or closed side view accepted edit");
        h.assertTrue(action(h,menu,player,ProjectTableMenu.SIDES),"could not open refinery item sides");
        for(var face:Face.values())h.assertTrue(action(h,menu,player,ProjectTableMenu.sideButton(face,PortMode.PRODUCTS))
                &&plant.table().sideMode(face)==PortMode.PRODUCTS,"Products did not address exactly its selected face: "+face);
        for(int bad:new int[]{-1,56,79,86})h.assertTrue(!action(h,menu,player,bad),"unknown side action accepted: "+bad);
        int storage=ProjectTableMenu.sideButton(Face.FRONT,PortMode.STORAGE);
        menu.setCarried(new ItemStack(Items.STICK,7));
        h.assertTrue(!action(h,menu,player,storage)&&menu.getCarried().getCount()==7,"held cursor allowed side mutation");menu.setCarried(ItemStack.EMPTY);
        player.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!action(h,menu,player,storage),"read-only viewer changed refinery output role");player.setGameMode(GameType.SURVIVAL);
        player.containerMenu=player.inventoryMenu;
        h.assertTrue(!action(h,menu,player,storage),"stale refinery menu changed output role");player.containerMenu=menu;
        h.assertTrue(action(h,menu,player,storage)&&plant.table().sideMode(Face.FRONT)==PortMode.STORAGE,"existing Storage role stopped working");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }
}
