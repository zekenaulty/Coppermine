package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PlacedBeltCraftGameTests {
    private static ItemStack belt(ServerPlayer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putInt("Pages",2);data.putInt("Depth",8);
        data.putBoolean("Pickup",false);data.putInt("FilterMode",1);BeltContent.write(belt,data);
        player.setItemSlot(EquipmentSlot.CHEST,belt);return belt;
    }
    private static void stock(ServerPlayer player,ItemStack belt,int slot,Item item,int amount){
        var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());
        while(amount>0){
            int count=Math.min(amount,item.getDefaultMaxStackSize());
            if(!stock.deposit(slot,new ItemStack(item,count),false).isEmpty())throw new IllegalStateException("Fixture stock did not fit");
            amount-=count;
        }
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());
    }
    private static long count(ServerPlayer player,ItemStack belt,Item item){
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess()).typeCount(item);
    }
    private static ProjectTableMenu menu(ServerPlayer player,ProjectTableEntity table){
        var menu=new ProjectTableMenu(12,player.getInventory(),table);player.containerMenu=menu;menu.broadcastChanges();return menu;
    }
    private static void clearGrid(ProjectTableEntity table){for(int i=0;i<9;i++)table.setItem(i,ItemStack.EMPTY);}

    @GameTest(template="test_room")
    public static void placedTablePaysOneRecipeFromGridDrawerBackpackAndBelt(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var table=b.table;var belt=belt(p);
        // A Building dividend can return cobblestone to the belt during this click (#275).
        // Blackstone uses the same furnace recipe and stays separate from any reward.
        var ingredient=Items.BLACKSTONE;
        for(int i:new int[]{0,1,2,3,5,6,7,8})table.setItem(i,new ItemStack(ingredient));
        table.setPinned(true);clearGrid(table);
        table.setItem(0,new ItemStack(ingredient));
        table.depositDrawer(9,new ItemStack(ingredient),false);
        p.getInventory().setItem(9,new ItemStack(ingredient));
        stock(p,belt,27,ingredient,300);
        var m=menu(p,table);
        h.assertTrue(m.getSlot(0).getItem().is(Items.FURNACE),"placed table did not combine its stock, backpack and off-page belt ingredients");
        h.assertTrue(ProjectAutoCraft.peek(table).isEmpty(),"unattended crafting borrowed the viewer's personal ingredients");
        m.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().is(Items.FURNACE)&&m.getCarried().getCount()==1
                &&table.countItem(ingredient)==0&&p.getInventory().countItem(ingredient)==0
                &&count(p,belt,ingredient)==295,"manual craft did not pay exactly eight blackstone in station/backpack/belt order");
        var data=BeltContent.read(belt);
        h.assertTrue(!data.getBoolean("Pickup")&&data.getInt("FilterMode")==1&&data.getInt("Pages")==2,
                "ingredient payment changed belt controls or capacity");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void placedRefineryConsumesCountedBeltIngredientsAndReturnsContainers(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var belt=belt(p);
        h.getLevel().setBlockAndUpdate(b.at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(b.at);var table=refinery.table();
        Item[] pattern={Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT};
        for(int i=0;i<pattern.length;i++)table.setItem(i,new ItemStack(pattern[i]));
        table.setPinned(true);clearGrid(table);
        table.depositDrawer(9,new ItemStack(Items.SUGAR,2),false);
        table.depositDrawer(10,new ItemStack(Items.EGG),false);
        table.depositDrawer(11,new ItemStack(Items.WHEAT,3),false);
        stock(p,belt,27,Items.MILK_BUCKET,3);
        var m=menu(p,table);
        h.assertTrue(m.hasPlant()&&m.getSlot(0).getItem().is(Items.CAKE),"refinery workbench could not reserve three milk buckets from one belt group");
        m.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().is(Items.CAKE)&&count(p,belt,Items.MILK_BUCKET)==0
                &&table.countItem(Items.BUCKET)==3&&table.countItem(Items.SUGAR)==0
                &&table.countItem(Items.EGG)==0&&table.countItem(Items.WHEAT)==0,
                "refinery craft duplicated a counted ingredient or lost a returned bucket");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void placedPinnedPreviewTracksPersonalStockAndRejectsUnpaidOrBlockedCrafts(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var p=b.p;var table=b.table;var belt=belt(p);
        table.setItem(0,new ItemStack(Items.OAK_PLANKS));table.setItem(3,new ItemStack(Items.OAK_PLANKS));
        table.setPinned(true);clearGrid(table);var m=menu(p,table);long revision=table.revision();
        h.assertTrue(m.getSlot(0).getItem().isEmpty(),"empty personal stores produced a pinned preview");
        p.getInventory().setItem(9,new ItemStack(Items.OAK_PLANKS));m.broadcastChanges();
        h.assertTrue(m.getSlot(0).getItem().isEmpty(),"one plank was reserved twice");
        stock(p,belt,27,Items.OAK_PLANKS,1);m.broadcastChanges();
        h.assertTrue(table.revision()==revision&&m.getSlot(0).getItem().is(Items.STICK),"personal stock changes did not refresh an unchanged placed table");
        m.setCarried(new ItemStack(Items.DIAMOND));m.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().is(Items.DIAMOND)&&p.getInventory().countItem(Items.OAK_PLANKS)==1
                &&count(p,belt,Items.OAK_PLANKS)==1,"blocked output consumed personal ingredients");
        m.setCarried(ItemStack.EMPTY);p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        m.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().isEmpty()&&p.getInventory().countItem(Items.OAK_PLANKS)==1
                &&count(p,belt,Items.OAK_PLANKS)==1&&m.getSlot(0).getItem().isEmpty(),"stale preview charged an unequipped belt or the remaining backpack ingredient");
        p.setItemSlot(EquipmentSlot.CHEST,belt);m.broadcastChanges();m.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(m.getCarried().is(Items.STICK)&&m.getCarried().getCount()==4
                &&p.getInventory().countItem(Items.OAK_PLANKS)==0&&count(p,belt,Items.OAK_PLANKS)==0,
                "restoring the equipped belt did not allow one fully paid craft");
        h.succeed();
    }
}
