package dev.zythis.coppermine;

import java.util.List;
import mezz.jei.common.transfer.BasicRecipeTransferHandlerServer;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercises the pinned JEI server transfer implementation rather than a parallel ingredient simulation. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PlacedBeltJeiGameTests {
    private static void wear(ServerPlayer player,ItemStack belt){
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else player.setItemSlot(EquipmentSlot.CHEST,belt);
    }
    private static ItemStack belt(ServerPlayer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putInt("Pages",2);data.putInt("Depth",2048);BeltContent.write(belt,data);
        wear(player,belt);return belt;
    }
    private static void stock(ServerPlayer player,ItemStack belt,int ordinal,ItemStack key,int count){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,player.registryAccess());
        while(count>0){
            int amount=Math.min(count,key.getMaxStackSize());
            if(!drawer.deposit(ordinal,key.copyWithCount(amount),false).isEmpty())throw new IllegalStateException("JEI fixture stock did not fit");
            count-=amount;
        }
        BeltContent.saveStorage(belt,data,drawer,player.registryAccess());
    }
    private static long count(ServerPlayer player,ItemStack belt,ItemStack key){
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).exactCount(key);
    }
    private static boolean transfer(ServerPlayer player,ProjectTableMenu menu,List<TransferOperation> operations,boolean maximum){
        return BasicRecipeTransferHandlerServer.setItemsWithResult(player,operations,menu.slots.subList(1,10),
                menu.transferInventorySlots(),maximum,true);
    }
    private static void harvest(GameTestHelper h,ServerPlayer player,ProjectTableEntity table){
        for(int i=0;i<9;i++){
            var paid=table.removeItem(i,64);
            if(!paid.isEmpty())h.assertTrue(player.getInventory().add(paid)&&paid.isEmpty(),"paid JEI ingredients did not fit in the fixture backpack");
        }
    }

    private static ProjectTableGameTests.Bench fullBench(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        for(int i=0;i<36;i++)b.p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        for(int i=0;i<9;i++)b.item(i,Items.GOLD_INGOT,1);
        CountedDrawerMenuGameTests.add(h,b.table,0,new ItemStack(Items.OAK_PLANKS),200);
        CountedDrawerMenuGameTests.add(h,b.table,1,new ItemStack(Items.COBBLESTONE),300);
        CountedDrawerMenuGameTests.add(h,b.table,2,new ItemStack(Items.IRON_INGOT),100);
        CountedDrawerMenuGameTests.add(h,b.table,3,new ItemStack(Items.REDSTONE),100);
        for(int i=4;i<27;i++)
            CountedDrawerMenuGameTests.add(h,b.table,i,ProjectTableGameTests.marked(Items.FLINT,"Group "+i,1),1);
        return b;
    }
    private static List<TransferOperation> piston(){
        int[] groups={0,0,0,1,2,1,1,3,1};
        return java.util.stream.IntStream.range(0,9)
                .mapToObj(i->new TransferOperation(ProjectTableMenu.drawerMenuSlot(groups[i]),i+1)).toList();
    }
    private static void noDrops(ProjectTableGameTests.Bench b){
        b.h.assertTrue(b.h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(3)).isEmpty(),
                "JEI dropped an item beside the bench");
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void fullJeiPistonRefusesBothClicksUntilAllDisplacedItemsFit(GameTestHelper h){
        var b=fullBench(h);var p=b.p;var m=b.open(p);var other=b.open(b.viewer("Observer"));
        m.setCarried(ProjectTableGameTests.marked(Items.DIAMOND,"Cursor",3));
        for(boolean maximum:new boolean[]{false,true}){
            p.getAbilities().instabuild=maximum;
            h.assertTrue(!transfer(p,m,piston(),maximum),"full + or Shift+ accepted an unsafe grid change");
            b.sync(other);
            for(int i=0;i<9;i++)b.slot(i,new ItemStack(Items.GOLD_INGOT));
            h.assertTrue(other.drawerTotal(0)==200&&other.drawerTotal(1)==300&&other.drawerTotal(2)==100
                    &&other.drawerTotal(3)==100&&p.getInventory().countItem(Items.DIRT)==36*64
                    &&ItemStack.matches(m.getCarried(),ProjectTableGameTests.marked(Items.DIAMOND,"Cursor",3)),
                    "refused JEI transfer changed the second viewer's stock, bag or cursor");
            noDrops(b);
        }
        p.getAbilities().instabuild=false;
        // The final fallback can put eight of nine away. Reject the entire change, then retry with room for nine.
        p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.GOLD_INGOT,56));
        h.assertTrue(!transfer(p,m,piston(),false)&&p.getOffhandItem().getCount()==56&&m.drawerTotal(1)==300,
                "partial offhand merge escaped rollback");
        for(int i=0;i<9;i++)b.slot(i,new ItemStack(Items.GOLD_INGOT));
        p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.GOLD_INGOT,55));
        h.assertTrue(transfer(p,m,piston(),false)&&p.getOffhandItem().getCount()==64&&m.drawerTotal(1)==296,
                "JEI refused a complete vanilla offhand merge");
        b.slot(4,new ItemStack(Items.IRON_INGOT));noDrops(b);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void fullJeiInventoryCanUseRoomFreedByPayment(GameTestHelper h){
        var b=fullBench(h);var m=b.open(b.p);
        // Shift+ spends 64 redstone, making this counted address available to the old grid.
        b.table.withdrawDrawer(ProjectTableEntity.GRID+3,36,false);
        h.assertTrue(transfer(b.p,m,piston(),true)&&m.drawerTotal(0)==8&&m.drawerTotal(1)==44
                &&m.drawerTotal(2)==36&&m.matchingDrawerCount(new ItemStack(Items.GOLD_INGOT))==9,
                "JEI failed to reuse a drawer emptied by this same transfer");
        b.slot(7,new ItemStack(Items.REDSTONE,64));noDrops(b);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void fullJeiInventoryRestoresExactBeltAndBagAfterPartialStow(GameTestHelper h){
        var b=fullBench(h);var p=b.p;var belt=belt(p);
        var copper=ProjectTableGameTests.marked(Items.COPPER_INGOT,"Off-page source",1);
        stock(p,belt,53,copper,300);stock(p,belt,52,new ItemStack(Items.GOLD_INGOT),135);
        for(int i=0;i<52;i++)stock(p,belt,i,ProjectTableGameTests.marked(Items.FLINT,"Belt "+i,1),1);
        var before=belt.copy();
        p.getInventory().setItem(9,new ItemStack(Items.DIAMOND,64));
        b.item(8,Items.EMERALD,1);
        var m=b.open(p);var far=m.playerInventory().beltSlot(53);
        var recipe=List.of(new TransferOperation(far.index,1),new TransferOperation(37,2));
        h.assertTrue(!transfer(p,m,recipe,false)&&BeltContent.worn(p)==belt&&ItemStack.matches(before,belt)
                &&p.getInventory().getItem(9).getCount()==64,"JEI kept a partial belt deposit or payment");
        for(int i=0;i<8;i++)b.slot(i,new ItemStack(Items.GOLD_INGOT));
        b.slot(8,new ItemStack(Items.EMERALD));noDrops(b);
        p.getInventory().setItem(9,new ItemStack(Items.DIAMOND,1));
        h.assertTrue(transfer(p,m,recipe,false)&&p.getInventory().getItem(9).is(Items.EMERALD)
                &&count(p,belt,copper)==299&&count(p,belt,new ItemStack(Items.GOLD_INGOT))==143,
                "JEI refused a safe swap using both an off-page counted merge and the emptied bag slot");
        b.slot(0,copper);b.slot(1,new ItemStack(Items.DIAMOND));noDrops(b);h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void refusedJeiTransferKeepsHeldWorkshopOpenWithoutDiscoveringTemporaryStock(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var copper=BuiltInRegistries.ITEM.getKey(Items.COPPER_INGOT);
        for(var hand:InteractionHand.values()){
            var p=b.viewer(hand.name());
            for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
            var host=new ItemStack(BeltContent.BELT.get());BeltContent.identify(host);
            BeltWorkshopGameTests.socket(host);
            h.assertTrue(BeltWorkshop.fit(host,new ItemStack(ProjectTableContent.ITEM.get()),p)==1,"held table did not fit");
            p.setItemInHand(hand,host);
            var work=BeltWorkshop.live(p,host);work.bind(()->p.getItemInHand(hand)==host,user->{});
            var table=work.table();
            table.depositDrawer(9,new ItemStack(Items.OAK_PLANKS,2),false);
            for(int i=1;i<table.drawerSlots()-1;i++)
                table.depositDrawer(9+i,ProjectTableGameTests.marked(Items.FLINT,"Held "+i,1),false);
            table.setItem(0,new ItemStack(Items.COPPER_INGOT));table.setItem(1,new ItemStack(Items.EMERALD));
            var m=new ProjectTableMenu(10,p.getInventory(),table);p.containerMenu=m;m.broadcastChanges();
            var before=host.copy();var recipe=List.of(new TransferOperation(ProjectTableMenu.drawerMenuSlot(0),1));
            h.assertTrue(!ShopDiscovery.known(p,copper)&&!transfer(p,m,recipe,false)
                    &&p.getItemInHand(hand)==host&&m.stillValid(p)&&ItemStack.matches(host,before)
                    &&!ShopDiscovery.known(p,copper),"failed JEI transfer replaced the held workshop or published transient stock");
            p.getInventory().setItem(9,ItemStack.EMPTY);
            h.assertTrue(transfer(p,m,recipe,false)&&p.getItemInHand(hand)==host&&m.stillValid(p)
                    &&ShopDiscovery.known(p,copper)&&p.getInventory().getItem(9).is(Items.EMERALD),
                    "safe retry did not preserve the held workshop and discover the accepted copper");
            noDrops(b);
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void oneClickGridWithFullBeltAndExpandedTable(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var belt=belt(b.p);
        var data=BeltContent.read(belt);
        data.putInt("Pages",ProjectTableEntity.maxPages());
        var stock=BeltContent.storage(data,b.p.registryAccess());
        for(var item:net.minecraft.core.registries.BuiltInRegistries.ITEM){
            var stack=item.getDefaultInstance();
            if(!stack.isEmpty()&&BeltContent.fits(stack))BeltContent.insert(stock,stack);
        }
        BeltContent.saveStorage(belt,data,stock,b.p.registryAccess());
        while(b.table.installDrawer(true)){}
        while(b.table.installDrawer(false)){}
        var menu=b.open(b.p);
        menu.setCarried(new ItemStack(Items.OAK_LOG,3));
        menu.clicked(-999,0,ClickType.QUICK_CRAFT,b.p); // interrupted drag before a normal pickup
        long start=System.nanoTime();
        for(int i=0;i<12;i++){
            menu.clicked(1,0,ClickType.PICKUP,b.p);
            menu.broadcastChanges();
            h.assertTrue(menu.getCarried().isEmpty()&&b.table.getItem(0).getCount()==3,"first click failed to place");
            menu.clicked(1,0,ClickType.PICKUP,b.p);
            menu.broadcastChanges();
            h.assertTrue(menu.getCarried().getCount()==3&&b.table.getItem(0).isEmpty(),"cursor lost or duplicated logs");
        }
        com.mojang.logging.LogUtils.getLogger().info("GRID_PROFILE 24 clicks including broadcast took {} ms",(System.nanoTime()-start)/1000000);
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void placedTableJeiUsesOffPageCuriosStockAcrossTabsAndRollsBack(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        var key=ProjectTableGameTests.marked(Items.COPPER_INGOT,"Exact JEI variant",1);
        stock(p,belt,50,key,75000);stock(p,belt,1,new ItemStack(Items.COPPER_INGOT),7);
        // A downgraded legacy belt must retain all previously stored units even after failed native transfers.
        var data=BeltContent.read(belt);data.putInt("Depth",0);BeltContent.write(belt,data);
        for(int left=200;left>0;){int n=Math.min(left,64);b.table.depositDrawer(9,new ItemStack(Items.IRON_INGOT,n),false);left-=n;}
        p.getInventory().setItem(9,new ItemStack(Items.DIAMOND));var m=b.open(p);var personal=m.playerInventory();
        var far=personal.beltSlot(50);var sources=m.transferInventorySlots();
        h.assertTrue(BeltContent.worn(p)==belt&&personal.recipeTransferSlots().size()==54&&sources.contains(far)
                &&!far.isActive()&&far.getItem().getCount()==64&&StationPlayerInventory.beltTransferCount(far)==75000,
                "placed JEI did not expose legal previews and the full off-page worn-belt count");
        m.clicked(far.index,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().isEmpty()&&count(p,belt,key)==75000,"JEI eligibility enabled an ordinary hidden-slot click");
        var shortRecipe=List.of(new TransferOperation(far.index,1),new TransferOperation(ProjectTableMenu.drawerMenuSlot(0),2),
                new TransferOperation(37,3),new TransferOperation(37,4));
        h.assertTrue(!transfer(p,m,shortRecipe,false)&&count(p,belt,key)==75000&&b.table.countItem(Items.IRON_INGOT)==200
                &&p.getInventory().countItem(Items.DIAMOND)==1&&m.slots.subList(1,10).stream().noneMatch(s->s.hasItem()),
                "failed native JEI transfer lost counted belt, table or ordinary player stock");

        var recipe=List.of(new TransferOperation(far.index,1),new TransferOperation(far.index,2));int paid=0;
        for(int view=0;view<3;view++){
            if(view==1)h.assertTrue(m.clickMenuButton(p,StationPlayerInventory.BELT),"Belt tab was unavailable");
            if(view==2)h.assertTrue(m.clickMenuButton(p,StationPlayerInventory.BELT_NEXT),"second belt page was unavailable");
            boolean maximum=view==1;int each=maximum?64:1;
            h.assertTrue(transfer(p,m,recipe,maximum),"native JEI could not use the same counted group twice in personal view "+view);
            paid+=each*2;
            h.assertTrue(count(p,belt,key)==75000-paid&&personal.showingBelt()==(view>0)&&personal.beltPage()==(view==2?1:0)
                    &&ItemStack.isSameItemSameComponents(b.table.getItem(0),key)&&b.table.getItem(0).getCount()==each
                    &&ItemStack.isSameItemSameComponents(b.table.getItem(1),key)&&b.table.getItem(1).getCount()==each,
                    "native JEI mispaid counted units, changed components or navigated the personal view");
            harvest(h,p,b.table);
        }
        h.assertTrue(paid==132&&p.getInventory().countItem(Items.COPPER_INGOT)==132
                &&count(p,belt,key)==74868&&count(p,belt,new ItemStack(Items.COPPER_INGOT))==7,
                "native JEI max transfer copied a preview or consumed a different component group");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void placedRefineryJeiUsesLiveBeltAndPortableWorkshopsKeepOneSource(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);var key=new ItemStack(Items.GOLD_INGOT);
        stock(p,belt,51,key,91);h.getLevel().setBlockAndUpdate(b.at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(b.at);
        var m=new ProjectTableMenu(12,p.getInventory(),plant.table());p.containerMenu=m;m.broadcastChanges();
        var far=m.playerInventory().beltSlot(51);stock(p,belt,51,key,5);
        var recipe=List.of(new TransferOperation(far.index,1),new TransferOperation(far.index,2));
        h.assertTrue(m.hasPlant()&&!m.portable()&&transfer(p,m,recipe,false)&&count(p,belt,key)==94
                &&plant.table().getItem(0).is(Items.GOLD_INGOT)&&plant.table().getItem(1).is(Items.GOLD_INGOT),
                "placed refinery JEI did not use freshly updated off-page belt stock");
        harvest(h,p,plant.table());
        var replacement=belt.copy();stock(p,replacement,51,key,11);wear(p,replacement);
        h.assertTrue(far.safeTake(1,Integer.MAX_VALUE,p).isEmpty()&&count(p,belt,key)==94&&count(p,replacement,key)==105,
                "a delayed source withdrawal charged a replacement belt with the same saved identity");
        h.assertTrue(transfer(p,m,recipe,false)&&count(p,replacement,key)==103&&count(p,belt,key)==94,
                "JEI did not refresh to the newly worn belt before preparing its source list");
        harvest(h,p,plant.table());

        BeltWorkshopGameTests.socket(replacement);
        h.assertTrue(BeltWorkshop.fit(replacement,new ItemStack(ProjectTableContent.ITEM.get()),p)==1,"portable fixture table did not fit");
        var table=BeltWorkshop.live(p,replacement).table();var portable=new ProjectTableMenu(13,p.getInventory(),table);
        p.containerMenu=portable;portable.broadcastChanges();var personal=portable.playerInventory();
        h.assertTrue(portable.portable()&&personal.recipeTransferSlots().isEmpty()
                &&portable.transferInventorySlots().stream().noneMatch(personal::isBeltSlot)&&personal.beltSlot(0).remove(1).isEmpty(),
                "portable JEI exposed the same belt both as host stock and personal ingredient stock");
        var source=portable.slots.stream().filter(ProjectTableMenu::isDrawerSlot).filter(s->s.getItem().is(Items.GOLD_INGOT)).findFirst().orElseThrow();
        h.assertTrue(transfer(p,portable,List.of(new TransferOperation(source.index,1),new TransferOperation(source.index,2)),false)
                &&count(p,replacement,key)==101&&table.countItem(Items.GOLD_INGOT)==103
                &&table.getItem(0).is(Items.GOLD_INGOT)&&table.getItem(0).getCount()==1
                &&table.getItem(1).is(Items.GOLD_INGOT)&&table.getItem(1).getCount()==1,
                "portable JEI stopped using the original counted host or paid its stock twice");h.succeed();
    }
}
