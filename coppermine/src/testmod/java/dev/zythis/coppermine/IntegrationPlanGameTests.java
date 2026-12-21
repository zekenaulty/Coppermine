package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import java.util.ArrayList;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class IntegrationPlanGameTests {
    private static ServerPlayer learner(GameTestHelper h,String name,BlockPos pos){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        p.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+1.25); return p;
    }
    private static void stock(ProjectTableEntity be, Item... parts){
        be.clearContent();
        if(be.isPinned())be.setPinned(false);
        for(int i=0;i<parts.length;i++)if(parts[i]!=null)be.setItem(i,new ItemStack(parts[i]));
    }
    private static CraftingInput layout(ProjectTableEntity be){
        var items=new ArrayList<ItemStack>(9);for(int i=0;i<9;i++)items.add(be.getItem(i));return CraftingInput.of(3,3,items);
    }
    @GameTest(template="test_room",timeoutTicks=140)
    public static void machinePlansRequireTheDemonstrationAndTheProjectTable(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,2,2));
        l.setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());
        var bench=(ProjectTableEntity)l.getBlockEntity(at);
        var keeper=learner(h,"Millwright",at); var guest=learner(h,"Assistant",at);
        var first=new ProjectTableMenu(14,keeper.getInventory(),bench);
        var second=new ProjectTableMenu(15,guest.getInventory(),bench);
        keeper.containerMenu=first;guest.containerMenu=second;
        var C=Items.CHEST; var H=Items.HOPPER;var I=Items.COPPER_INGOT;
        stock(bench,C,H,C,H,Items.FURNACE,H,I,C,I);
        var manager=l.getRecipeManager();
        h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING,layout(bench),l).isEmpty(),"Vanilla crafting and auto-crafters must not see the kiln fabrication plan.");
        h.assertTrue(manager.getRecipeFor(IntegrationContent.PLANS.get(),layout(bench),l).isPresent(),"The data-driven kiln plan did not load.");
        first.broadcastChanges();second.broadcastChanges();
        h.assertTrue(!first.getSlot(0).hasItem()&&first.missingMastery()!=0&&!first.clickMenuButton(keeper,0),"Arranging the components must not unlock the plan.");
        first.clicked(0,0,ClickType.PICKUP,keeper);
        h.assertTrue(first.getCarried().isEmpty()&&bench.countItem(C)==3&&bench.countItem(H)==3,"A closed plan consumed stock.");
        Copperline.record(keeper,Copperline.KILN);first.broadcastChanges();
        var loaded=new ItemStack(C);loaded.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(new ItemStack(Items.DIAMOND))));
        bench.setItem(0,loaded);first.broadcastChanges();first.clicked(0,0,ClickType.PICKUP,keeper);
        h.assertTrue(first.getCarried().isEmpty()&&(first.missingMastery()&IntegrationPlan.STORED_CONTENTS)!=0
                &&ItemStack.matches(loaded,bench.getItem(0)),"Fabrication must not erase contents inside an ingredient.");
        bench.setItem(0,new ItemStack(C));first.broadcastChanges();
        h.assertTrue(first.getSlot(0).getItem().is(IntegrationContent.KILN_ITEM.get())&&first.clickMenuButton(keeper,0),"An existing kiln witness must immediately unlock the blueprint.");
        second.broadcastChanges();second.clicked(0,0,ClickType.QUICK_MOVE,guest);
        h.assertTrue(second.getCarried().isEmpty()&&bench.countItem(H)==3&&!second.getSlot(0).hasItem(),"Sharing a pinned bench must not lend its maker's knowledge.");
        first.clicked(0,0,ClickType.PICKUP,keeper);
        h.assertTrue(first.getCarried().is(IntegrationContent.KILN_ITEM.get())&&bench.isEmpty()&&Copperline.has(keeper,"integration/made_kiln"),"All nine physical parts should produce one integrated kiln.");
        first.setCarried(ItemStack.EMPTY);
        var S=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create","copper_sheet"));
        stock(bench,S,C,S,C,null,C,null,S,null);first.broadcastChanges();
        first.clicked(0,0,ClickType.PICKUP,keeper); // The kiln witness alone opens the liner; the press lesson no longer gates it.
        h.assertTrue(first.getCarried().is(IntegrationContent.LINER.get())&&bench.isEmpty()&&Copperline.has(keeper,"integration/made_liner"),"Pressed sheets and chests should fabricate one liner.");
        first.setCarried(ItemStack.EMPTY);
        stock(bench,null,Items.LIGHTNING_ROD,null,I,Items.BARREL,I,null,Items.REDSTONE,null);
        Copperline.record(keeper,Copperline.DELIVERY);first.broadcastChanges();
        h.assertTrue(!first.getSlot(0).hasItem()&&manager.getRecipeFor(RecipeType.CRAFTING,layout(bench),l).isEmpty(),"A single delivery or vanilla workbench must not unlock the freight station.");
        Copperline.record(keeper,Copperline.RETURN_FREIGHT);
        // The open table relearns its viewer's knowledge on the next tick, while the lesson is still held.
        h.runAfterDelay(1,()->{
            first.broadcastChanges();
            var a=l.getServer().getAdvancements().get(Copperline.id(Copperline.RETURN_FREIGHT));
            keeper.getAdvancements().revoke(a,"witnessed");first.clicked(0,0,ClickType.PICKUP,keeper);
            h.assertTrue(first.getCarried().is(IntegrationContent.STATION_ITEM.get())&&bench.isEmpty(),"Completing a lesson must permanently unlock its fabrication knowledge.");
            first.setCarried(ItemStack.EMPTY);
            stock(bench,null,Items.LIGHTNING_ROD,null,I,Items.BARREL,I,null,Items.REDSTONE,null);
            Copperline.record(keeper,Copperline.RETURN_FREIGHT);first.broadcastChanges();first.clicked(0,0,ClickType.PICKUP,keeper);
            h.assertTrue(first.getCarried().is(IntegrationContent.STATION_ITEM.get())&&bench.isEmpty()&&Copperline.has(keeper,"integration/made_station"),"A return shipment should unlock building a freight station.");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=1150)
    public static void integratedKilnFeedsAStationOverOneVanillaHopper(GameTestHelper h){
        var l=h.getLevel();var home=h.absolutePos(new BlockPos(2,2,2)); var far=home.east(144);
        l.getChunkAt(far);var old=l.getBlockState(far);var lid=l.getBlockState(far.above());
        l.setBlockAndUpdate(home,IntegrationContent.STATION.get().defaultBlockState());
        CopperlineGameTests.station(l,far);
        var p=learner(h,"FoundryPorter",home);
        Copperline.record(p,Copperline.AGE);Copperline.record(p,Copperline.RETURN_FREIGHT);
        CopperlineGameTests.use(p,home,Items.COPPER_INGOT,1);CopperlineGameTests.use(p,far,Items.COPPER_INGOT,1);
        // The network tests commission the works from scratch. This one exercises an operating pair.
        Copperline.record(p,Copperline.TUNED);Copperline.data(p).putBoolean("attuned",true);
        l.setBlockAndUpdate(home.above(),Blocks.HOPPER.defaultBlockState());
        var kiln=home.above(2);l.setBlockAndUpdate(kiln,IntegrationContent.KILN.get().defaultBlockState());
        var top=l.getCapability(Capabilities.ItemHandler.BLOCK,kiln,Direction.UP);
        var side=l.getCapability(Capabilities.ItemHandler.BLOCK,kiln,Direction.EAST);
        h.assertTrue(top!=null&&side!=null
                &&ItemHandlerHelper.insertItemStacked(top,new ItemStack(Items.COBBLESTONE,4),false).isEmpty()
                &&ItemHandlerHelper.insertItemStacked(side,new ItemStack(Items.COAL),false).isEmpty(),"Hoppers need ordinary sided input and fuel interfaces.");
        h.runAtTickTime(875,()->{
            try{
                var sender=(Container)l.getBlockEntity(home);var receiver=(Container)l.getBlockEntity(far);
                h.assertTrue(sender.countItem(Items.STONE)==4,"Four furnace outputs must reach the one-block station through the hopper.");
                h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,1)==0&&receiver.countItem(Items.STONE)==4&&sender.isEmpty(),"One paid shipment must deliver this kiln batch to the legacy endpoint.");
            }finally{l.setBlockAndUpdate(far.above(),lid);l.setBlockAndUpdate(far,old);}
            h.succeed();
        });
    }
}
