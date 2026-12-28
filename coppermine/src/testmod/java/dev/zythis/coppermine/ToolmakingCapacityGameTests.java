package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ToolmakingMenu.*;

/** A returned denomination and a physical workpiece must never spend the same vacancy (#749). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ToolmakingCapacityGameTests {
    private static final class Bench {
        final GameTestHelper h;
        final ServerPlayer p;
        final Inventory bag;
        final ToolmakingMenu menu;
        final ItemStack chest=new ItemStack(EquipmentContent.CHEST.get());
        final ItemStack block=new ItemStack(Items.COPPER_BLOCK);

        Bench(GameTestHelper h){
            this.h=h;
            var fixture=new ProjectTableGameTests.Bench(h);
            h.assertTrue(fixture.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
            p=fixture.p;bag=p.getInventory();
            EquipmentProgress.identity(chest);
            menu=new ToolmakingMenu(7,bag,fixture.table);
            p.containerMenu=menu;
            menu.broadcastChanges();
        }
        void fill(int free){
            for(int i=0;i<bag.items.size();i++)bag.setItem(i,i<free?ItemStack.EMPTY:new ItemStack(Items.DIRT,64));
        }
        void place(ItemStack piece,ItemStack payment){
            menu.getSlot(TOOL).set(piece.copy());
            menu.getSlot(MATERIAL).set(payment.copy());
        }
        void poll(){
            p.tickCount=10;menu.broadcastChanges();p.tickCount=11;
        }
        void unchanged(ItemStack piece,ItemStack payment){
            h.assertTrue(ItemStack.matches(piece,menu.getSlot(TOOL).getItem())
                    &&ItemStack.matches(payment,menu.getSlot(MATERIAL).getItem())
                    &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty(),"charged a refusal");
            noDrops();
        }
        void noDrops(){
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3)).isEmpty(),"loose stock");
        }
        void buy(boolean bulk){
            int action=menu.action(bulk);
            h.assertTrue(menu.clickMenuButton(p,action)&&!menu.clickMenuButton(p,action),"purchase or replay");
            h.assertTrue(!menu.getSlot(TOOL).hasItem()&&!menu.getSlot(MATERIAL).hasItem(),"unspent inputs");
            noDrops();
        }
    }

    @GameTest(template="test_room",batch="toolmaking_capacity")
    public static void finalVacancyCanPayCursorButNotShiftOrNumberKey(GameTestHelper h){
        var b=new Bench(h);var m=b.menu;
        b.fill(1);b.place(b.chest,b.block);
        var single=m.preview();
        h.assertTrue(single.getMaxDamage()==344&&m.change(false)==8&&m.preview(true).isEmpty(),"one shared space");
        h.assertTrue(!m.clickMenuButton(b.p,m.action(true))&&m.quickMoveStack(b.p,RESULT).isEmpty(),"Shift spent last slot");
        m.clicked(RESULT,0,ClickType.SWAP,b.p);
        m.broadcastFullState();
        b.unchanged(b.chest,b.block);
        h.assertTrue(b.bag.getItem(0).isEmpty()&&b.bag.countItem(Items.DIRT)==35*64,"hotbar occupied");
        b.buy(false);
        h.assertTrue(ItemStack.matches(single,m.getCarried())&&b.bag.countItem(Items.COPPER_INGOT)==8,"cursor change");

        // For number keys vanilla installs the single item directly, even when its change spans denominations.
        m.setCarried(ItemStack.EMPTY);
        var pistol=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(pistol);
        var compressed=new ItemStack(ResourceCompression.tierItem(Items.COPPER_BLOCK,3));
        var pistolPlan=planAtTable(pistol,compressed,b.p,false,true);
        var back=pistolPlan.changeFor(compressed);
        h.assertTrue(!pistolPlan.result().isEmpty()&&back.size()>1,"compressed pistol payment");
        b.fill(back.size());b.place(pistol,compressed);
        m.clicked(RESULT,0,ClickType.SWAP,b.p);
        b.unchanged(pistol,compressed);
        h.assertTrue(b.bag.getItem(0).isEmpty(),"lost number-key vacancy");
        b.bag.setItem(back.size(),ItemStack.EMPTY);b.poll();
        m.clicked(RESULT,0,ClickType.SWAP,b.p);
        h.assertTrue(ItemStack.matches(pistolPlan.result(),b.bag.getItem(0))&&!m.getSlot(TOOL).hasItem()
                &&!m.getSlot(MATERIAL).hasItem()&&m.getCarried().isEmpty(),"hotbar settlement");
        for(var stack:back)h.assertTrue(b.bag.countItem(stack.getItem())==stack.getCount(),"compressed change");
        b.noDrops();
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_capacity")
    public static void lateFillInvalidatesBulkBeforeTransferAndAfterRoomReturns(GameTestHelper h){
        var b=new Bench(h);var m=b.menu;
        b.fill(2);b.place(b.chest,b.block);
        int old=m.action(true);var result=m.preview(true);
        h.assertTrue(result.getMaxDamage()==391&&m.change(true)==1,"two vacancies");
        b.p.tickCount=1;
        b.bag.setItem(1,new ItemStack(Items.DIRT,64)); // Pickup before the next refresh.
        h.assertTrue(!m.clickMenuButton(b.p,old)&&m.preview(true).isEmpty()&&!m.preview().isEmpty(),"late fill");
        b.unchanged(b.chest,b.block);
        h.assertTrue(b.bag.getItem(0).isEmpty()&&b.bag.countItem(Items.DIRT)==35*64,"changed bag");
        b.bag.setItem(1,ItemStack.EMPTY);b.poll();
        h.assertTrue(m.action(true)!=old&&!m.clickMenuButton(b.p,old)&&ItemStack.matches(result,m.preview(true)),"stale retry");
        b.buy(true);
        h.assertTrue(ItemStack.matches(result,b.bag.getItem(1))&&b.bag.countItem(Items.COPPER_INGOT)==1
                &&b.bag.countItem(Items.DIRT)==34*64&&m.getCarried().isEmpty(),"two-slot settlement");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_capacity")
    public static void exactStackHeadroomAndWornWorkUseTheActualDestination(GameTestHelper h){
        var b=new Bench(h);var m=b.menu;
        b.fill(1);
        b.bag.setItem(1,ProjectTableGameTests.marked(Items.COPPER_INGOT,"Reserved",56));
        b.place(b.chest,b.block);
        h.assertTrue(m.preview(true).isEmpty(),"merged distinct components");
        b.bag.setItem(1,new ItemStack(Items.COPPER_INGOT,56));b.poll();
        var bulk=m.preview(true);
        b.buy(true);
        h.assertTrue(ItemStack.matches(b.bag.getItem(0),bulk)&&b.bag.countItem(Items.COPPER_INGOT)==57,"headroom");
        b.fill(1);
        var worn=new ItemStack(EquipmentContent.CHEST.get());var id=EquipmentProgress.identity(worn);
        b.p.setItemSlot(EquipmentSlot.CHEST,worn);
        h.assertTrue(m.clickMenuButton(b.p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select worn");
        m.getSlot(MATERIAL).set(b.block.copy());
        var expected=m.preview(true);
        b.buy(true);
        h.assertTrue(b.p.getItemBySlot(EquipmentSlot.CHEST)==worn&&id.equals(EquipmentProgress.identity(worn))
                &&ItemStack.matches(expected,worn)&&b.bag.countItem(Items.COPPER_INGOT)==1,"worn change");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_capacity")
    public static void onePointRepairReservesBothDenominationsEvenWithASharedPlan(GameTestHelper h){
        var b=new Bench(h);var m=b.menu;
        var tool=OmniToolGameTests.fresh();tool.setDamageValue(1);
        var nugget=com.simibubi.create.AllItems.COPPER_NUGGET.get();
        b.fill(3);b.place(tool,b.block);
        var repaired=m.preview(true);
        h.assertTrue(m.status()==REPAIR&&m.change(true)==8&&m.changeNuggets(true)==8,"repair price");
        b.bag.setItem(2,new ItemStack(Items.DIRT,64));b.poll();
        h.assertTrue(!m.preview().isEmpty()&&m.preview(true).isEmpty(),"two slots only cover change");
        m.clicked(RESULT,0,ClickType.QUICK_MOVE,b.p);
        b.unchanged(tool,b.block);
        b.bag.setItem(1,new ItemStack(Items.COPPER_INGOT,56));
        b.bag.setItem(2,new ItemStack(nugget,57));b.poll();
        h.assertTrue(m.preview(true).isEmpty(),"one nugget short");
        b.bag.setItem(2,new ItemStack(nugget,56));b.poll();
        b.buy(true);
        h.assertTrue(ItemStack.matches(b.bag.getItem(0),repaired)&&b.bag.countItem(Items.COPPER_INGOT)==64
                &&b.bag.countItem(nugget)==64,"wrong repair change");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_capacity")
    public static void beltTakesOnlyThePieceAndCannotReplayIntoTheBag(GameTestHelper h){
        var b=new Bench(h);var m=b.menu;
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        var data=BeltContent.read(belt);data.putInt("Pages",1);BeltContent.write(belt,data);
        if(ModList.get().isLoaded("curios"))top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(b.p).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        else b.p.setItemSlot(EquipmentSlot.CHEST,belt);
        b.fill(1);b.place(b.chest,b.block);
        h.assertTrue(m.preview(true).isEmpty()&&m.clickMenuButton(b.p,StationPlayerInventory.BELT),"belt tab");
        int old=m.action(true);var expected=m.preview(true);
        h.assertTrue(expected.getMaxDamage()==391&&m.clickMenuButton(b.p,StationPlayerInventory.INVENTORY),"belt quote");
        h.assertTrue(!m.clickMenuButton(b.p,old)&&m.preview(true).isEmpty(),"rerouted purchase");
        b.unchanged(b.chest,b.block);
        h.assertTrue(m.clickMenuButton(b.p,StationPlayerInventory.BELT)&&!m.clickMenuButton(b.p,old),"old belt quote");
        b.buy(true);
        var drawer=BeltContent.storage(BeltContent.read(belt),b.p.registryAccess());
        h.assertTrue(ItemStack.matches(drawer.preview(0),expected)&&b.bag.countItem(EquipmentContent.CHEST.get())==0
                &&b.bag.countItem(Items.COPPER_INGOT)==1,"split belt settlement");
        h.succeed();
    }
}
