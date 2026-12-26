package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryOverflowGameTests {
    private static final BlockPos AT=new BlockPos(3,3,3);
    private static ItemStack[] batch(){
        return new ItemStack[]{new ItemStack(Items.GRAVEL,12),new ItemStack(Items.DIAMOND),
                new ItemStack(AdvancedWorksGameTests.item("coppermine:iron_fines"),2)};
    }
    private static CompoundTag save(AdvancedRefineryEntity plant){
        var data=new CompoundTag();plant.writeModule(data,plant.getLevel().registryAccess());return data;
    }
    private static CompoundTag save(QuarryRefineryEntity quarry){
        var data=new CompoundTag();quarry.writeModule(data,quarry.getLevel().registryAccess());return data;
    }
    static void fillGroups(ProjectTableEntity table,int first){
        for(int i=first;i<table.drawerSlots();i++){
            var book=new ItemStack(Items.BOOK,64);
            book.set(DataComponents.CUSTOM_NAME,Component.literal("Group "+i));
            table.setItem(ProjectTableEntity.GRID+i,book);
        }
    }
    private static AdvancedRefineryEntity advanced(GameTestHelper h,boolean legacy){
        var plant=AdvancedWorksGameTests.plant(h,AT,32);
        h.assertTrue(plant.overflow.mode==RefineryOverflow.Mode.EXCESS,"new machine should protect unfamiliar drops");
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table();
        for(int n:new int[]{64,64,64,61})table.depositDrawer(-1,new ItemStack(Items.GRAVEL,n),false);
        table.depositDrawer(-1,batch()[2].copyWithCount(1),false);
        fillGroups(table,2);
        var data=save(plant);
        var products=new ListTag();
        for(var stack:batch())products.add(stack.save(h.getLevel().registryAccess()));
        data.put("CobbleProducts",products);
        if(legacy)data.remove("Overflow");
        plant.readModule(data,h.getLevel().registryAccess());
        return plant;
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void countedGroupsCommitOnlyAcceptedAmountsAndRetryOnlyTheGem(GameTestHelper h){
        var plant=advanced(h,false);var table=plant.table();
        plant.portableTick(32);
        var data=save(plant);
        h.assertTrue(table.countItem(Items.GRAVEL)==256&&table.countItem(batch()[2].getItem())==3
                &&data.getCompound("Discarded").getLong("minecraft:gravel")==9
                &&data.getList("CobbleProducts",10).size()==1&&plant.overflow.credited==0,"mixed counted batch not conserved");
        h.assertTrue(plant.overflowView().getList("Blocked",10).getCompound(0).getString("Item").equals("minecraft:diamond"),"missing blocked-line detail");
        plant.readModule(data,h.getLevel().registryAccess());
        plant.portableTick(32);
        h.assertTrue(save(plant).equals(data),"blocked retry changed the paid batch or loss ledger");
        table.withdrawDrawer(ProjectTableEntity.GRID+2,64,false);
        plant.portableTick(32);
        h.assertTrue(table.countItem(Items.DIAMOND)==1&&!save(plant).contains("CobbleProducts")&&plant.sourceCharges()==0,"held gem was rerolled or duplicated");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void legacyStopIsAtomicAndAllRequiresSelection(GameTestHelper h){
        var plant=advanced(h,true);var table=plant.table();var before=save(plant);
        plant.portableTick(32);
        var blocked=plant.overflowView().getList("Blocked",10).getCompound(0);
        h.assertTrue(plant.overflow.mode==RefineryOverflow.Mode.STOP&&save(plant).equals(before)
                &&blocked.getLong("Stored")==253&&blocked.getInt("Held")==12&&blocked.getInt("Capacity")==256,"legacy Stop lost stock or reported the wrong limit");
        plant.readModule(before,h.getLevel().registryAccess());plant.portableTick(32);
        h.assertTrue(save(plant).equals(before)&&table.countItem(Items.GRAVEL)==253,"Stop made a partial deposit");
        plant.setOverflow(RefineryOverflow.Mode.ALL);plant.portableTick(32);
        var data=save(plant);
        h.assertTrue(!data.contains("CobbleProducts")&&data.getCompound("Discarded").getLong("minecraft:diamond")==1
                &&table.countItem(Items.GRAVEL)==256&&table.countItem(batch()[2].getItem())==3,"explicit Void All did not finish the batch");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void overflowButtonsAreExplicitAndIndependentOfOrders(GameTestHelper h){
        var plant=advanced(h,false);
        var owner=IntegratedKilnGameTests.actor(h,plant.getBlockPos());
        owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        var menu=new AdvancedRefineryMenu(11,owner.getInventory(),plant);
        owner.containerMenu=menu;
        int all=RefineryOverflow.Mode.ALL.button();
        h.assertTrue(!menu.clickMenuButton(owner,all)&&menu.clickMenuButton(owner,AdvancedRefineryMenu.OPEN_OVERFLOW),
                "hidden mode accepted or Refine could not open Overflow");
        menu.setCarried(new ItemStack(Items.DIRT));
        h.assertTrue(!menu.clickMenuButton(owner,all),"carried stack authorized disposal");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(menu.clickMenuButton(owner,all)&&!menu.clickMenuButton(owner,all)
                &&menu.overflow.mode()==RefineryOverflow.Mode.ALL&&!menu.overflow.data().getBoolean("Active"),"mode selection was a toggle or enabled placed XP");
        var packed=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());packed.applyComponents(plant.collectComponents());
        var belt=new ItemStack(BeltContent.BELT.get());
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,packed,owner)==1,"packed plant did not fit");
        var saved=ItemStack.parse(owner.registryAccess(),belt.save(owner.registryAccess())).orElseThrow();
        var restored=BeltWorkshop.live(owner,saved).refinery();
        h.assertTrue(restored.overflow.mode==RefineryOverflow.Mode.ALL&&save(restored).getList("CobbleProducts",10).size()==3,
                "belt transfer lost mode or paid products");
        var quarry=quarry(h,false);
        var order=new QuarryOrderMenu(12,owner.getInventory(),quarry);owner.containerMenu=order;
        h.assertTrue(order.clickMenuButton(owner,all)&&order.order()==QuarryRefineryEntity.SAND
                &&order.clickMenuButton(owner,QuarryRefineryEntity.GRAVEL)&&order.overflow.mode()==RefineryOverflow.Mode.ALL
                &&!menu.clickMenuButton(owner,RefineryOverflow.Mode.STOP.button()),"order and overflow interfered or a stale click was accepted");
        h.succeed();
    }

    private static QuarryRefineryEntity quarry(GameTestHelper h,boolean legacy){
        h.setBlock(AT,RefinerContent.QUARRY_REFINERY.get());
        var q=(QuarryRefineryEntity)h.getBlockEntity(AT);
        h.assertTrue(q.overflow.mode==RefineryOverflow.Mode.EXCESS,"wrong new quarry setting");
        q.setOrder(QuarryRefineryEntity.SAND);
        var stock=q.transferStock();stock[1]=new ItemStack(Items.GRAVEL,61);stock[2]=batch()[2].copyWithCount(1);
        for(int i=3;i<stock.length;i++)stock[i]=new ItemStack(Items.DIRT,64);
        q.applyTransferStock(stock);
        var data=save(q);var stage=new CompoundTag();var products=new ListTag();
        for(var stack:batch()){
            var entry=new CompoundTag();entry.put("Stack",stack.save(h.getLevel().registryAccess()));products.add(entry);
        }
        stage.put("Products",products);data.put("Stage2",stage);
        if(legacy)data.remove("Overflow");
        q.readModule(data,h.getLevel().registryAccess());return q;
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void quarryExcessSkipsHeldGemAndPreservesFeed(GameTestHelper h){
        var q=quarry(h,false);q.tick();
        var data=save(q);
        h.assertTrue(q.transferStock()[1].getCount()==64&&q.transferStock()[2].getCount()==3
                &&data.getCompound("Discarded").getLong("minecraft:gravel")==9
                &&data.getCompound("Stage2").getList("Products",10).size()==1,"quarry forgot or doubled a mixed result");
        q.readModule(data,h.getLevel().registryAccess());q.tick();
        h.assertTrue(save(q).equals(data),"quarry retry rerolled products");
        var feed=new CompoundTag();var lot=new CompoundTag();var lots=new ListTag();
        lot.put("Stack",new ItemStack(Items.SAND,3).save(h.getLevel().registryAccess()));lot.putBoolean("Forward",true);
        lots.add(lot);feed.put("Products",lots);data.put("Stage0",feed);
        var next=new CompoundTag();next.put("Waiting",new ItemStack(Items.SAND,64).save(h.getLevel().registryAccess()));data.put("Stage1",next);
        q.readModule(data,h.getLevel().registryAccess());q.setOverflow(RefineryOverflow.Mode.ALL);q.tick();
        var after=save(q);
        h.assertTrue(after.getCompound("Stage0").equals(feed)&&after.getCompound("Discarded").getLong("minecraft:diamond")==1
                &&q.productionOrder()==QuarryRefineryEntity.SAND&&q.overflow.credited==0,"Void All touched the intermediate charge or order");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void quarryLegacyStopContinuesInOrderAfterReload(GameTestHelper h){
        var q=quarry(h,true);q.tick();var data=save(q);
        h.assertTrue(q.overflow.mode==RefineryOverflow.Mode.STOP&&q.transferStock()[1].getCount()==64
                &&q.transferStock()[2].getCount()==1&&data.getCompound("Stage2").getList("Products",10).size()==3,"Stop skipped a blocked remainder");
        q.readModule(data,h.getLevel().registryAccess());
        var stock=q.transferStock();stock[3]=stock[4]=ItemStack.EMPTY;q.applyTransferStock(stock);q.tick();
        stock=q.transferStock();
        h.assertTrue(stock[3].is(Items.GRAVEL)&&stock[3].getCount()==9&&stock[4].is(Items.DIAMOND)&&stock[2].getCount()==3
                &&!save(q).contains("Stage2")&&q.overflow.totals.isEmpty(),"quarry failed to resume exactly once");
        h.succeed();
    }
}
