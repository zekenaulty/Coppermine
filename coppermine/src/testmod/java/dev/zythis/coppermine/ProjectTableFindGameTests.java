package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProjectTableFindGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void registryCapacityAndLastPage(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        int pages=ProjectTableEntity.maxPages();
        int items=net.minecraft.core.registries.BuiltInRegistries.ITEM.size();
        int needed=items+9*ProjectTableEntity.PAGE;
        h.assertTrue(pages%2==0 && pages*ProjectTableEntity.PAGE>=needed
                && (pages-2)*ProjectTableEntity.PAGE<needed,"wrong even page limit for "+items+" items");
        while(b.table.installDrawer(true)){}
        while(b.table.installDrawer(false)){}
        var menu=b.open(b.p);
        int last=ProjectTableMenu.SELECT_DRAWER_PAGE+pages-1;
        h.assertTrue(menu.pages()==pages && menu.clickMenuButton(b.p,last) && menu.page()==pages-1
                && menu.getSlot(ProjectTableMenu.drawerMenuSlot(b.table.drawerSlots()-1)).isActive()
                && !menu.clickMenuButton(b.p,last+1),"last drawer page inaccessible or limit exceeded");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void findUsesRealStacksRegistryAndTagsAndMovesOnlyTheViewer(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h); var stock=ProjectTableGameTests.marked(Items.IRON_INGOT,"East Landing",11);
        b.table.installDrawer(true); b.table.installDrawer(true); b.table.setItem(251,stock.copy());
        var m=b.open(b.p);
        h.assertTrue(new DrawerFindQuery("  @mine #c:ingots  Landing %custom_name ").matches(stock)
                &&new DrawerFindQuery("minecraft:iron_ingot").matches(stock)&&new DrawerFindQuery("#ingots").matches(stock),
                "real iron name, item ID, namespace or tag was missed");
        h.assertTrue(!new DrawerFindQuery("@create").matches(stock)&&!new DrawerFindQuery("#c:gems").matches(stock)
                &&!new DrawerFindQuery("south").matches(stock)&&!new DrawerFindQuery("").matches(stock)
                &&!new DrawerFindQuery("iron").matches(ItemStack.EMPTY),"empty or nonmatching stock was admitted");
        var fitting=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        h.assertTrue(new DrawerFindQuery("@coppermine barrel_drawer").matches(fitting),"real non-vanilla item namespace was missed");
        int jump=ProjectTableMenu.SELECT_DRAWER_PAGE;
        h.assertTrue(m.clickMenuButton(b.p,jump+8)&&m.page()==8&&!m.clickMenuButton(b.p,jump+9),"page bounds failed");
        m.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!m.clickMenuButton(b.p,jump)&&m.page()==8&&ItemStack.matches(b.table.getItem(251),stock),
                "Find page request moved stock or accepted a carried stack");
        h.succeed();
    }
    /** #250: a page turn shows on the client at once, clicks on it land where they were aimed, and a refused one is dropped. */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void aPageTurnShowsBeforeTheServerConfirmsIt(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        b.table.installDrawer(false);
        b.table.setItem(9,new ItemStack(Items.DIRT,8));
        b.table.setItem(9+ProjectTableEntity.PAGE,new ItemStack(Items.IRON_INGOT,5));
        var server=b.open(b.p);
        var wire=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),b.p.registryAccess());
        wire.writeBlockPos(b.table.getBlockPos());
        var client=new ProjectTableMenu(server.containerId,b.p.getInventory(),wire);
        server.setSynchronizer(new net.minecraft.world.inventory.ContainerSynchronizer(){
            @Override public void sendInitialData(net.minecraft.world.inventory.AbstractContainerMenu m,net.minecraft.core.NonNullList<ItemStack> items,ItemStack carried,int[] data){
                for(int i=0;i<data.length;i++)client.setData(i,(short)data[i]);
            }
            @Override public void sendSlotChange(net.minecraft.world.inventory.AbstractContainerMenu m,int slot,ItemStack stack){}
            @Override public void sendCarriedChange(net.minecraft.world.inventory.AbstractContainerMenu m,ItemStack stack){}
            @Override public void sendDataChange(net.minecraft.world.inventory.AbstractContainerMenu m,int field,int value){client.setData(field,(short)value);}
        });
        int near=ProjectTableMenu.drawerMenuSlot(0),far=ProjectTableMenu.drawerMenuSlot(ProjectTableEntity.PAGE);
        h.assertTrue(client.pages()==2&&client.page()==0&&client.getSlot(near).isActive(),"the client menu did not open on the first page");

        client.expectPage(1);
        h.assertTrue(client.page()==1&&client.getSlot(far).isActive()&&!client.getSlot(near).isActive()&&server.page()==0,
                "a page turn waited for the server");
        h.assertTrue(server.clickMenuButton(b.p,ProjectTableMenu.SELECT_DRAWER_PAGE+1),"the server refused a plain page turn");
        server.clicked(far,0,net.minecraft.world.inventory.ClickType.QUICK_MOVE,b.p);
        h.assertTrue(b.p.getInventory().countItem(Items.IRON_INGOT)==5&&b.table.drawerCount(9)==8,"a click on the new page moved something else");
        client.expectPage(-1);
        h.assertTrue(client.page()==1&&server.page()==1,"the client did not follow the confirmed page");

        // The server refuses a turn while it holds a stack on the cursor. The client then goes back to the server's page.
        server.setCarried(new ItemStack(Items.STICK));
        client.expectPage(0);
        h.assertTrue(client.page()==0&&!server.clickMenuButton(b.p,ProjectTableMenu.SELECT_DRAWER_PAGE),"the server turned the page under a carried stack");
        client.expectPage(-1);
        h.assertTrue(client.page()==1&&client.getSlot(far).isActive(),"a refused page turn stuck");
        client.expectPage(99);
        h.assertTrue(client.page()==1,"a page beyond the drawer was shown");

        server.setCarried(ItemStack.EMPTY);
        server.expectPage(0);
        h.assertTrue(server.page()==1,"the server followed a page the client only expects");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void filteredCellsAddressOnlyTheShownPhysicalGroups(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        b.table.installDrawer(false);
        b.table.setItem(9,new ItemStack(Items.DIRT,8));
        b.table.setItem(44,ProjectTableGameTests.marked(Items.IRON_INGOT,"Chosen",15));
        var menu=b.open(b.p);
        int far=ProjectTableMenu.drawerMenuSlot(35),near=ProjectTableMenu.drawerMenuSlot(0);
        h.assertTrue(menu.setDrawerView(true,new int[]{35}) && menu.getSlot(far).isActive()
                && !menu.getSlot(near).isActive() && menu.page()==0,"filtered page moved the physical page");
        h.assertTrue(!menu.setDrawerView(true,new int[]{35,35})&&!menu.setDrawerView(true,new int[]{54}),"invalid view accepted");
        menu.clicked(near,0,net.minecraft.world.inventory.ClickType.PICKUP,b.p);
        h.assertTrue(menu.getCarried().isEmpty()&&b.table.drawerCount(9)==8,"hidden group was clickable");
        menu.clicked(far,0,net.minecraft.world.inventory.ClickType.QUICK_MOVE,b.p);
        h.assertTrue(b.p.getInventory().countItem(Items.IRON_INGOT)==15&&b.table.drawerCount(44)==0,"shift-click missed the displayed far group");
        menu.setDrawerView(true,new int[0]);
        h.assertTrue(!menu.getSlot(far).isActive()&&!menu.getSlot(near).isActive(),"empty filter exposed a hidden slot");
        menu.setDrawerView(false,new int[0]);
        h.assertTrue(menu.getSlot(near).isActive()&&!menu.getSlot(far).isActive(),"closing Find did not restore the physical page");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void drawerSortUsesFullCountsAndStackNames(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var a=ProjectTableGameTests.marked(Items.PAPER,"Alpha",64);
        var z=ProjectTableGameTests.marked(Items.PAPER,"Zulu",64);
        b.table.setItem(10,z.copy());b.table.setItem(11,a.copy());
        b.table.depositDrawer(10,z.copy(),false);
        var m=b.open(b.p);
        h.assertTrue(m.clickMenuButton(b.p,ProjectTableMenu.SORT_BY_NAME)
                &&ItemStack.isSameItemSameComponents(b.table.getItem(9),a),"name sort merged or reordered named variants");
        h.assertTrue(m.clickMenuButton(b.p,ProjectTableMenu.SORT_BY_COUNT)
                &&ItemStack.isSameItemSameComponents(b.table.getItem(9),z)
                &&b.table.drawerCount(9)==128&&b.table.drawerCount(10)==64,"quantity sort used just the visible stack");
        h.succeed();
    }
    /**
     * #390: each table keeps its own Find text until it is cleared or the player logs out. The screen is client-only,
     * so this covers the store and the per-table names that the screen keys it by.
     */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void eachTableKeepsItsOwnFindUntilClearedOrLogout(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var level=h.getLevel();
        var otherAt=h.absolutePos(new net.minecraft.core.BlockPos(5,3,3));
        level.setBlockAndUpdate(otherAt,ProjectTableContent.BLOCK.get().defaultBlockState());
        var other=(ProjectTableEntity)level.getBlockEntity(otherAt);
        var here=net.minecraft.world.level.Level.OVERWORLD;var nether=net.minecraft.world.level.Level.NETHER;
        String table=b.open(b.p).findMemoryKey(here);
        String second=new ProjectTableMenu(2,b.p.getInventory(),other).findMemoryKey(here);
        h.assertTrue(!table.equals(second),"two placed tables shared one remembered Find: "+table);
        h.assertTrue(!table.equals(b.open(b.p).findMemoryKey(nether)),"the same place in another dimension shared a Find: "+table);
        // A client builds its menu from the opening packet. A placed table's name must not wait for the menu's data.
        var opening=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),level.registryAccess());
        opening.writeBlockPos(b.at);
        h.assertTrue(table.equals(new ProjectTableMenu(3,b.p.getInventory(),opening).findMemoryKey(here)),
                "a freshly opened client menu named the table differently from the server");
        // The belt workshop follows its wearer, so its search does too, in any dimension.
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        b.p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,belt);
        BeltWorkshopGameTests.socket(belt);
        BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),b.p);
        var worn=new ProjectTableMenu(4,b.p.getInventory(),BeltWorkshop.live(b.p,belt).table());
        h.assertTrue(worn.findMemoryKey(here).equals("belt")&&worn.findMemoryKey(nether).equals("belt"),
                "the belt workshop's Find was tied to a place: "+worn.findMemoryKey(here));

        DrawerFindMemory.remember(table,"oak");DrawerFindMemory.remember(second,"#c:ingots iron");
        DrawerFindMemory.remember("belt","@create");
        h.assertTrue(DrawerFindMemory.recall(table).equals("oak")&&DrawerFindMemory.recall(second).equals("#c:ingots iron")
                &&DrawerFindMemory.recall("belt").equals("@create"),"a table lost or swapped its search");
        DrawerFindMemory.remember(table,"   ");
        h.assertTrue(DrawerFindMemory.recall(table).isEmpty()&&DrawerFindMemory.recall(second).equals("#c:ingots iron"),
                "a blank search did not clear only its own table");
        DrawerFindMemory.remember(table,"oak");DrawerFindMemory.forget(table);
        h.assertTrue(DrawerFindMemory.recall(table).isEmpty()&&DrawerFindMemory.recall("belt").equals("@create"),
                "closing Find did not clear only its own table");
        DrawerFindMemory.remember(null,"stray");
        h.assertTrue(DrawerFindMemory.recall(null).isEmpty(),"a screen with no table yet kept a search");
        DrawerFindMemory.forgetAll();
        h.assertTrue(DrawerFindMemory.recall(second).isEmpty()&&DrawerFindMemory.recall("belt").isEmpty(),"logging out kept a search");
        h.succeed();
    }

    /** #390: the Find button and field teach both shortcuts and keep the query and paging help. */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void findTooltipsTeachTheShortcutsAndKeepTheirHelp(GameTestHelper h){
        com.google.gson.JsonObject lang;
        try(var in=ProjectTableFindGameTests.class.getResourceAsStream("/assets/coppermine/lang/en_us.json")){
            h.assertTrue(in!=null,"the English language file is missing");
            lang=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
        String tip=lang.get("gui.coppermine.project_table.find_tip").getAsString();
        String help=lang.get("gui.coppermine.project_table.find_help").getAsString();
        String close=lang.get("gui.coppermine.project_table.find_close").getAsString();
        for(var part:java.util.List.of("every drawer page","Ctrl+F over the drawer","selects the search text","Right-click the search field to clear it","log out"))
            h.assertTrue(tip.contains(part),"the Find button tooltip lost \""+part+"\": "+tip);
        for(var part:java.util.List.of("@mod","#tag","%component","#c:ingots iron","Enter and Shift+Enter","Right-click to clear"))
            h.assertTrue(help.contains(part),"the Find field tooltip lost \""+part+"\": "+help);
        h.assertTrue(close.contains("forgets the search")&&!close.contains("Esc"),"the close button misdescribes clearing or Esc: "+close);
        h.succeed();
    }
}
