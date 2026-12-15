package dev.mycraft.copperline;

import static dev.mycraft.copperline.StationNavigationState.Destination.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real menu lifecycles and signed native actions across one station's available views. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class StationNavigationConsolidationGameTests {
    private static void socketless(ServerPlayer player){
        var wire=player.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server,wire,player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
        };
    }
    private static int mask(StationNavigationState.Destination... destinations){
        int mask=0;for(var destination:destinations)mask|=1<<destination.ordinal();return mask;
    }
    private static void view(GameTestHelper h,ServerPlayer p,StationNavigationState.Destination selected,int expected){
        h.assertTrue(p.containerMenu instanceof StationNavigationMenu,"Opened a screen without shared navigation");
        var n=((StationNavigationMenu)p.containerMenu).navigation();
        h.assertTrue(n.current()==selected&&n.availableMask()==expected,"Wrong rail on "+p.containerMenu.getClass().getSimpleName()
            +": current="+n.current()+", mask="+n.availableMask()+", expected="+selected+"/"+expected);
    }
    private static void packet(GameTestHelper h,ServerPlayer p,int action){
        var menu=p.containerMenu;var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes,new ServerboundContainerButtonClickPacket(menu.containerId,action));
            var decoded=ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes);
            h.assertTrue(decoded.containerId()==menu.containerId&&decoded.buttonId()==action,"Native packet lost signed action "+action);
            p.connection.handleContainerButtonClick(decoded);
        }finally{bytes.release();}
    }
    private static void go(GameTestHelper h,ServerPlayer p,StationNavigationState.Destination destination,int expected){
        var old=p.containerMenu;packet(h,p,destination.action());view(h,p,destination,expected);
        if(old!=p.containerMenu)h.assertTrue(!old.clickMenuButton(p,destination.action()),"Closed station menu navigated again");
    }
    private static ItemStack belt(){
        var b=new ItemStack(BeltContent.BELT.get());BeltContent.identify(b);
        var data=BeltContent.read(b);data.putInt("Pages",1);BeltContent.write(b,data);return b;
    }
    private static void wear(ServerPlayer p,ItemStack item){
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,item);
        else p.setItemSlot(EquipmentSlot.CHEST,item);
    }
    private static void stock(ServerPlayer p,ItemStack b,ItemStack stack){
        var data=BeltContent.read(b);var drawer=BeltContent.storage(data,p.registryAccess());
        if(!BeltContent.insert(drawer,stack).isEmpty())throw new IllegalStateException("Fixture belt is full");
        BeltContent.saveStorage(b,data,drawer,p.registryAccess());
    }
    private static long count(ServerPlayer p,ItemStack b,Item item){return BeltContent.storage(BeltContent.read(b),p.registryAccess()).typeCount(item);}
    private static void openHeld(ServerPlayer p,ItemStack b){BeltMenu.openWorkshopOrSupplies(p,BeltContent.identify(b),InteractionHand.OFF_HAND,null,null);}

    @GameTest(template="test_room",timeoutTicks=60)
    public static void placedStationViewsKeepOneCapabilityRailAndReturnPhysicalBenchInputs(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;socketless(p);
        var plain=b.open(p);int plainMask=mask(WORKBENCH,RESERVES,EQUIPMENT,ROUTING);view(h,p,WORKBENCH,plainMask);
        h.assertTrue(!plain.clickMenuButton(p,REFINE.action())&&!plain.clickMenuButton(p,GRID.action())
            &&!plain.clickMenuButton(p,BELT_SETTINGS.action()),"Plain table exposed an unfitted destination");
        h.assertTrue(!plain.clickMenuButton(b.viewer("Other maker"),EQUIPMENT.action()),"Foreign viewer navigated the owner's menu");
        go(h,p,ROUTING,plainMask);go(h,p,WORKBENCH,plainMask);p.closeContainer();
        h.getLevel().setBlockAndUpdate(b.at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(b.at);var table=plant.table();
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));table.installModule(new ItemStack(GridCraftingContent.MODULE.get()));
        table.installModule(new ItemStack(CoordinatorContent.MODULE.get()));plant.feedCrafters(9);
        table.setItem(ProjectTableEntity.GRID,new ItemStack(Items.IRON_INGOT,37));
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP,12));plant.trayOut.setStackInSlot(0,new ItemStack(Items.DRIED_KELP,5));
        p.openMenu(table,b.at);int all=mask(WORKBENCH,RESERVES,EQUIPMENT,REFINE,SMELT,ENGINES,PRODUCTION,GRID,ROUTING);
        view(h,p,WORKBENCH,all);var original=p.containerMenu;original.setCarried(new ItemStack(Items.STICK,7));packet(h,p,EQUIPMENT.action());
        h.assertTrue(p.containerMenu==original&&original.getCarried().getCount()==7,"Navigation moved a carried stack");original.setCarried(ItemStack.EMPTY);
        p.setPos(b.at.getX()+64,b.at.getY(),b.at.getZ());packet(h,p,EQUIPMENT.action());
        h.assertTrue(p.containerMenu==original,"Remote station navigation succeeded");p.setPos(b.at.getX()+.5,b.at.getY(),b.at.getZ()+1.5);
        go(h,p,EQUIPMENT,all);var bench=(ToolmakingMenu)p.containerMenu;
        var tool=OmniTool.invest(OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,500),Items.GOLD_INGOT);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Navigation heirloom"));tool.setDamageValue(71);var expectedTool=tool.copy();
        bench.getSlot(ToolmakingMenu.TOOL).set(tool);bench.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,7));
        h.assertTrue(bench.status()==ToolmakingMenu.REPAIR&&bench.preview().getDamageValue()<tool.getDamageValue(),"Missing unpaid repair preview");
        go(h,p,RESERVES,all);
        h.assertTrue(bench.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()&&bench.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"Closed Equipment bench retained physical inputs");
        go(h,p,GRID,all);go(h,p,REFINE,all);var machine=(AdvancedRefineryMenu)p.containerMenu;
        h.assertTrue(machine.getSlot(0).isActive()&&!machine.getSlot(AdvancedRefineryMenu.TRAY_IN_FIRST).isActive(),"Refine exposed hidden trays");go(h,p,SMELT,all);
        h.assertTrue(!machine.getSlot(0).isActive()&&machine.getSlot(AdvancedRefineryMenu.TRAY_IN_FIRST).isActive(),"Smelt did not switch active native slots");
        boolean couldBuild=p.getAbilities().mayBuild;p.getAbilities().mayBuild=false;
        try{
            h.assertTrue(!IntegrationContent.mayModify(p,b.at,InteractionHand.MAIN_HAND),"Read-only fixture still permits edits");
            machine.setCarried(new ItemStack(Items.STICK));packet(h,p,AdvancedRefineryMenu.OPEN_TAB+AdvancedRefineryMenu.KILN);
            h.assertTrue(machine.view==AdvancedRefineryMenu.SMELT&&machine.getCarried().is(Items.STICK),"Kiln navigation accepted a carried item");
            machine.setCarried(ItemStack.EMPTY);packet(h,p,AdvancedRefineryMenu.OPEN_TAB+AdvancedRefineryMenu.KILN);
            h.assertTrue(machine.view==AdvancedRefineryMenu.KILN,"Read-only viewer could not inspect Kiln");view(h,p,SMELT,all);
            h.assertTrue(machine.getSlot(AdvancedRefineryMenu.BAY_FIRST).isActive()&&!machine.getSlot(AdvancedRefineryMenu.TRAY_IN_FIRST).isActive(),"Kiln exposed hidden trays");
            machine.clicked(AdvancedRefineryMenu.TRAY_OUT_FIRST,0,ClickType.PICKUP,p);
            h.assertTrue(machine.getCarried().isEmpty()&&plant.trayOut.getStackInSlot(0).getCount()==5,"Hidden tray output accepted a delayed click");
            packet(h,p,AdvancedRefineryMenu.OPEN_TAB+AdvancedRefineryMenu.SMELT);h.assertTrue(machine.view==AdvancedRefineryMenu.SMELT,"Read-only viewer could not return to Trays");
        }finally{p.getAbilities().mayBuild=couldBuild;}
        go(h,p,ENGINES,all);h.assertTrue(!machine.getSlot(0).isActive()&&!machine.getSlot(AdvancedRefineryMenu.BAY_FIRST).isActive()
            &&!machine.getSlot(AdvancedRefineryMenu.TRAY_IN_FIRST).isActive(),"Engines left another machine view active");
        go(h,p,PRODUCTION,all);go(h,p,ROUTING,all);go(h,p,WORKBENCH,all);
        int tools=0,copper=0;
        for(var stack:p.getInventory().items){
            if(OmniTool.is(stack)){tools+=stack.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(stack,expectedTool),"Returned tool changed without payment");}
            if(stack.is(Items.COPPER_INGOT))copper+=stack.getCount();
        }
        for(var drop:h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(4))){var stack=drop.getItem();
            if(OmniTool.is(stack)){tools+=stack.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(stack,expectedTool),"Dropped tool changed without payment");}
            if(stack.is(Items.COPPER_INGOT))copper+=stack.getCount();
        }
        h.assertTrue(tools==1&&copper==7&&table.countItem(Items.IRON_INGOT)==37&&plant.trayIn.getStackInSlot(0).getCount()==12
            &&plant.trayOut.getStackInSlot(0).getCount()==5,"Navigation lost or duplicated physical station items");p.closeContainer();h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void heldBeltStagesUseOneSupplySurfaceAndRetainTheirExactOffhandHost(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;socketless(p);
        var worn=belt();wear(p,worn);stock(p,worn,new ItemStack(Items.DIAMOND,11));
        var held=belt();p.setItemInHand(InteractionHand.OFF_HAND,held);stock(p,held,new ItemStack(Items.IRON_INGOT,37));
        openHeld(p,held);view(h,p,SUPPLIES,mask(SUPPLIES));var supplies=(BeltMenu)p.containerMenu;
        h.assertTrue(supplies.showingSupplies()&&supplies.playerInventory().beltTabAvailable()&&!supplies.playerInventory().sameAsHost(),"Distinct held and worn inventories collapsed into one");
        h.assertTrue(BeltContent.install(held,new ItemStack(BeltContent.MAGNET.get()))!=null,"Fixture magnet did not fit");supplies.broadcastChanges();
        int bareMask=mask(SUPPLIES,BELT_SETTINGS);go(h,p,BELT_SETTINGS,bareMask);
        h.assertTrue(!supplies.showingSupplies()&&supplies.editingFilters()&&supplies.count(0)==0,"Magnet controls exposed paid top stock");
        h.assertTrue(supplies.clickMenuButton(p,StationPlayerInventory.BELT),"Controls lost the distinct worn Belt tab");
        supplies.clicked(supplies.playerInventory().beltSlot(0).index,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(count(p,worn,Items.DIAMOND)==11&&count(p,held,Items.DIAMOND)==0&&count(p,held,Items.IRON_INGOT)==37,
            "Worn stock shifted into hidden held-host supplies from controls");go(h,p,SUPPLIES,bareMask);p.closeContainer();
        h.assertTrue(BeltWorkshop.fit(held,new ItemStack(ProjectTableContent.ITEM.get()),p)==1,"Fixture table did not fit");
        openHeld(p,held);int tableMask=mask(WORKBENCH,RESERVES,EQUIPMENT,BELT_SETTINGS);view(h,p,WORKBENCH,tableMask);
        h.assertTrue(p.containerMenu instanceof ProjectTableMenu&&((ProjectTableMenu)p.containerMenu).playerInventory().beltTabAvailable(),
            "Fitted held table did not open canonical Workbench with distinct worn stock available");
        go(h,p,EQUIPMENT,tableMask);go(h,p,RESERVES,tableMask);go(h,p,BELT_SETTINGS,tableMask);var controls=(BeltMenu)p.containerMenu;
        h.assertTrue(!controls.showingSupplies()&&controls.hasWorkbench()&&controls.count(0)==0,"Fitted belt controls duplicated Workbench supplies");
        go(h,p,WORKBENCH,tableMask);h.assertTrue(p.getOffhandItem()==held&&BeltWorkshop.live(p,held).accessible(p),"Navigation changed exact offhand binding");
        var stale=p.containerMenu;var replacement=held.copy();p.setItemInHand(InteractionHand.OFF_HAND,replacement);
        h.assertTrue(!stale.stillValid(p)&&!stale.clickMenuButton(p,EQUIPMENT.action()),"Same-UUID replacement revived retired held host");
        h.assertTrue(count(p,replacement,Items.IRON_INGOT)==37&&count(p,worn,Items.DIAMOND)==11,"Stale navigation modified paid stock");
        p.closeContainer();openHeld(p,replacement);view(h,p,WORKBENCH,tableMask);p.closeContainer();
        h.assertTrue(BeltWorkshop.fit(replacement,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),p)==1,"Fixture refinery did not fit");
        openHeld(p,replacement);int plantMask=mask(WORKBENCH,RESERVES,EQUIPMENT,REFINE,SMELT,ENGINES,BELT_SETTINGS);
        view(h,p,WORKBENCH,plantMask);go(h,p,REFINE,plantMask);go(h,p,SMELT,plantMask);go(h,p,ENGINES,plantMask);
        h.assertTrue(!p.containerMenu.clickMenuButton(p,GRID.action()),"Unfitted refinery opened Craft grid");p.closeContainer();
        h.assertTrue(BeltWorkshop.fit(replacement,new ItemStack(GridCraftingContent.MODULE.get()),p)==1,"Fixture Craft grid module did not fit");
        BeltWorkshop.live(p,replacement).refinery().feedCrafters(9);openHeld(p,replacement);
        int fullMask=plantMask|mask(GRID);view(h,p,WORKBENCH,fullMask);go(h,p,GRID,fullMask);go(h,p,WORKBENCH,fullMask);
        h.assertTrue(p.getOffhandItem()==replacement&&count(p,replacement,Items.IRON_INGOT)==37&&count(p,worn,Items.DIAMOND)==11,
            "Upgraded navigation lost the exact held/worn storage owners");p.closeContainer();h.succeed();
    }
}
