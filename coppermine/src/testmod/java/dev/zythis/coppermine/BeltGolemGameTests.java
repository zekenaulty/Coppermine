package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltGolemGameTests {
    @GameTest(template="test_room",timeoutTicks=800)
    public static void singleArtisanOrderFiresOnlyItsOwnStoneWithRefineOff(GameTestHelper h){
        var work=workshop(h);var t=work.table();var plant=work.refinery();
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(ArtisanGolemContent.ITEM.get())),"artisan refused");
        var fill=net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        plant.water.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),fill);
        plant.lava.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000),fill);
        put(t,"minecraft:cobblestone",16);
        var target=new ItemStack(Items.STONE_BRICKS);
        h.assertTrue(t.coordinator().add(h.getLevel(),target,net.minecraft.resources.ResourceLocation.withDefaultNamespace("stone_bricks"),
            false,4,0,true)>0,"no stone brick recipe");
        h.startSequence().thenExecuteFor(720,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.STONE_BRICKS)==4&&t.countItem(Items.COBBLESTONE)==12&&t.countItem(Items.STONE)==0,
                "kiln supply error: "+t.countItem(Items.COBBLESTONE)+" cobble, "+t.countItem(Items.STONE)+" stone, "
                +t.countItem(Items.STONE_BRICKS)+" bricks, "+t.coordinator().orders(plant)+" "+work.docks.worker(0).reportAction());
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void artisanCanSelectThePacksPressMixerAndAssemblyProducts(GameTestHelper h){
        var work=workshop(h);
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(ArtisanGolemContent.ITEM.get())),"artisan refused");
        var artisan=(ArtisanGolemEntity)work.docks.worker(0);
        var missing=new java.util.ArrayList<String>();
        var kinds=java.util.Set.of(com.simibubi.create.AllRecipeTypes.MIXING.getType(),
                com.simibubi.create.AllRecipeTypes.COMPACTING.getType(),com.simibubi.create.AllRecipeTypes.PRESSING.getType());
        for(var holder:h.getLevel().getRecipeManager().getRecipes()){
            var recipe=holder.value();
            if(recipe instanceof com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe seq){
                var target=seq.getResultItem(h.getLevel().registryAccess());
                if(target.isEmpty()||SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(),target.getItem()).stream()
                        .noneMatch(r->r.id().equals(holder.id())))continue;
                artisan.select(target,holder.id());
                if(!holder.id().equals(artisan.selected()))missing.add(holder.id().toString());
            }else if(kinds.contains(recipe.getType())&&com.simibubi.create.AllRecipeTypes.CAN_BE_AUTOMATED.test(holder)
                    &&recipe instanceof com.simibubi.create.content.processing.recipe.StandardProcessingRecipe<?> process){
                for(var result:process.getRollableResults()){
                    var target=result.getStack();
                    if(target.isEmpty())continue;
                    artisan.select(target,holder.id());
                    if(!holder.id().equals(artisan.selected()))missing.add(holder.id()+" for "+target);
                }
            }
        }
        h.assertTrue(missing.isEmpty(),"specialist products missing for Artisan: "+missing);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=280)
    public static void artisanHandlesBeltAssemblyWithNoSpecialists(GameTestHelper h){
        var work=workshop(h);var t=work.table();
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(ArtisanGolemContent.ITEM.get())),"artisan refused");
        put(t,"minecraft:iron_ingot",2);put(t,"create:cogwheel",1);
        var target=new ItemStack(Items.NAUTILUS_SHELL);
        h.assertTrue(t.coordinator().add(h.getLevel(),target,Copperline.id("test/coordinated_shell"),false,1,0,true)>0,"no assembly order");
        h.startSequence().thenExecuteFor(240,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.NAUTILUS_SHELL)==1&&t.countItem(Items.IRON_INGOT)==1&&t.countItem(item("create:cogwheel"))==0,
                "artisan did not press and assemble: "+t.coordinator().orders(work.refinery())+" "+work.docks.worker(0).reportAction());
        }).thenSucceed();
    }

    /** A stopped belt doesn't tick its workers, so their pages must not keep advice meant for a placed golem (#551). */
    @GameTest(template="test_room",timeoutTicks=60)
    public static void dockedWorkersExplainAStoppedBelt(GameTestHelper h){
        var work=workshop(h);var stopped="Start the belt and check Engines";
        for(var item:java.util.List.of(ArtisanGolemContent.ITEM.get(),GolemContent.ASSEMBLY_GOLEM_ITEM.get(),
                GardenContent.GARDENER_ITEM.get(),ProcessGolemContent.PRESS_ITEM.get()))
            h.assertTrue(work.docks.mount(-1,java.util.stream.IntStream.range(0,4).filter(i->work.docks.worker(i)==null)
                    .findFirst().orElseThrow(),new ItemStack(item)),"dock refused "+item);
        var artisan=(ArtisanGolemEntity)work.docks.worker(0);var assembly=(AssemblyGolemEntity)work.docks.worker(1);
        var gardener=(GardenerGolemEntity)work.docks.worker(2);var press=(ProcessGolemEntity)work.docks.worker(3);
        h.assertTrue(artisan.status().equals("Choose an output from JEI")&&press.status().equals("Choose an output from JEI")
            &&assembly.reportAction().equals(AssemblyGolemEntity.Status.NO_TARGET.label()),"a worker with nothing chosen lost its hint: "
            +artisan.status()+" / "+press.status()+" / "+assembly.reportAction());
        h.assertTrue(assembly.applyPlayerTargetSelection(work.player(),new ItemStack(Items.NAUTILUS_SHELL),null),"no assembly product");
        h.assertTrue(gardener.status().equals(stopped)&&gardener.reportAction().equals(stopped)&&assembly.reportAction().equals(stopped),
            "stopped belt: "+gardener.status()+" / "+assembly.reportAction());
        for(var worker:work.table().coordinator().workers(work.refinery()))
            h.assertTrue(worker.status().indexOf(stopped)==worker.status().lastIndexOf(stopped),"crew list repeats itself: "+worker.status());
        h.startSequence().thenExecuteFor(20,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(gardener.workRpm()!=0&&!gardener.status().equals(stopped)&&!assembly.reportAction().equals(stopped),
                "running belt: "+gardener.workRpm()+" RPM / "+gardener.status()+" / "+assembly.reportAction());
            work.docks.rpm=0;
            h.assertTrue(gardener.status().equals(stopped)&&assembly.reportAction().equals(stopped),
                "stopped again: "+gardener.status()+" / "+assembly.reportAction());
        }).thenSucceed();
    }

    /** The waiting timer ends when a docked worker starts, as it does for a placed one (#551). */
    @GameTest(template="test_room",timeoutTicks=80)
    public static void dockedWorkerStopsWaitingOnceItWorks(GameTestHelper h){
        var work=workshop(h);
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(GolemContent.ASSEMBLY_GOLEM_ITEM.get())),"dock refused");
        var golem=(AssemblyGolemEntity)work.docks.worker(0);
        h.assertTrue(golem.applyPlayerTargetSelection(work.player(),new ItemStack(Items.NAUTILUS_SHELL),null),"no assembly product");
        java.util.function.BooleanSupplier waiting=()->golem.workReport().stream().anyMatch(l->l.getString().startsWith("Waiting "));
        var worked=new boolean[1];
        h.startSequence().thenExecuteFor(5,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(waiting.getAsBoolean(),"no wait without ingredients: "+golem.reportAction());
            put(work.table(),"create:iron_sheet",1);put(work.table(),"create:cogwheel",1);
        }).thenExecuteFor(40,()->{
            BeltWorkshop.tick(work.player());
            if(!golem.reportAction().startsWith("Step "))return;
            worked[0]=true;
            h.assertFalse(waiting.getAsBoolean(),"still waiting while working: "+golem.workReport());
        }).thenExecute(()->h.assertTrue(worked[0],"never worked: "+golem.reportAction())).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void beltDocksRejectStaleControlsAndPreserveCursorAndIdentity(GameTestHelper h){
        var work=workshop(h);var p=work.player();var belt=work.belt();
        var wire=new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
        };
        var menu=new BeltDockMenu(17,p.getInventory(),work.docks,-1);p.containerMenu=menu;
        var press=new ItemStack(ProcessGolemContent.PRESS_ITEM.get(),2);
        menu.setCarried(press);menu.clicked(0,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().getCount()==1&&work.docks.worker(0)!=null,"did not pay exactly one worker");
        var id=work.docks.worker(0).workerId();
        menu.setCarried(ItemStack.EMPTY);menu.clicked(0,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        var packed=menu.getCarried().copy();
        h.assertTrue(work.docks.worker(0)==null&&packed.is(ProcessGolemContent.PRESS_ITEM.get()),"pickup failed");
        menu.clicked(2,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().isEmpty()&&id.equals(work.docks.worker(2).workerId())&&!work.docks.mount(-1,1,packed),"duplicate or changed worker");
        var worker=new ProcessGolemMenu(18,p.getInventory(),(ProcessGolemEntity)work.docks.worker(2));p.containerMenu=worker;
        h.assertTrue(worker.stillValid(p)&&work.docks.valid(p),"mounted controls unavailable");
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(CoordinatorContent.MODULE.get()),p)==1,"coordinator fitting refused");
        var updated=BeltWorkshop.live(p,belt);
        h.assertTrue(!worker.stillValid(p)&&!worker.clickMenuButton(p,0)&&!menu.stillValid(p)
            &&updated.table().coordinator().limit()==WorkshopCoordinator.BASE&&id.equals(updated.docks.worker(2).workerId()),"stale menu or crew lost on upgrade");
        var product=new ItemStack(item("coppermine:steel_sheet"));
        var recipe=Copperline.id("pressing/steel_sheet");
        var orders=new CoordinatorMenu(19,p.getInventory(),updated.table().getBlockPos(),updated.table(),true,product);
        p.containerMenu=orders;
        orders.apply(p,new CoordinatorMenu.Edit(19,CoordinatorMenu.Action.SAVE,0,product,recipe,false,1,true));
        var queue=updated.table().coordinator();
        long job=queue.orders(updated.refinery()).getFirst().id();
        orders.apply(p,new CoordinatorMenu.Edit(19,CoordinatorMenu.Action.SAVE,job,product,recipe,false,3,true));
        var edited=queue.orders(updated.refinery()).getFirst();
        h.assertTrue(edited.once()&&edited.quantity()==3,"edited request became continuous");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        orders.apply(p,new CoordinatorMenu.Edit(19,CoordinatorMenu.Action.REMOVE,job,product,recipe,false,1,true));
        h.assertTrue(!orders.stillValid(p)&&queue.orders(updated.refinery()).size()==1,"stale menu canceled an order");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=130)
    public static void gardenerUsesBeltBucketAndPreservesRefineryWater(GameTestHelper h){
        var work=workshop(h);var d=work.docks;
        h.assertTrue(d.mount(-1,0,new ItemStack(GardenContent.GARDENER_ITEM.get())),"gardener refused");
        put(work.table(),"minecraft:water_bucket",1);
        work.refinery().water.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        for(int i=0;i<2;i++){
            h.assertTrue(d.mount(0,i,new ItemStack(GardenContent.CROP_POT_ITEM.get())),"pot refused");
            var pot=d.pot(0,i);
            h.assertTrue(pot.setSoil(new ItemStack(Items.DIRT))&&pot.plant(new ItemStack(Items.WHEAT_SEEDS)),"plant refused");
        }
        h.startSequence().thenExecuteFor(80,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(work.refinery().water.getFluidAmount()==1000&&d.pot(0,0).water()+d.pot(0,1).water()==1000
                &&work.table().countItem(Items.BUCKET)==1&&work.table().countItem(Items.WATER_BUCKET)==0,
                "gardener missed the supplied bucket or spent the refinery's last bucket");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=300)
    public static void artisanPaysForFluidOnlyCompactingAndKeepsBasinRemainder(GameTestHelper h){
        var work=workshop(h);var t=work.table();
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(ArtisanGolemContent.ITEM.get())),"artisan refused");
        var artisan=(ArtisanGolemEntity)work.docks.worker(0);
        put(t,"minecraft:lava_bucket",1);
        h.assertTrue(t.coordinator().add(h.getLevel(),new ItemStack(Items.OBSIDIAN),Copperline.id("compacting/obsidian"),false,1,0,true)>0,"obsidian refused");
        h.startSequence().thenExecuteFor(30,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.LAVA_BUCKET)==1&&t.countItem(Items.OBSIDIAN)==0,"spent partial recipe");
            put(t,"minecraft:water_bucket",1);
        }).thenExecuteFor(90,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.OBSIDIAN)==1&&t.countItem(Items.BUCKET)==2&&artisan.tank.isEmpty(),
                "two-fluid payment failed: "+artisan.status()+" "+t.coordinator().orders(work.refinery()));
            put(t,"create:chocolate_bucket",1);
            h.assertTrue(t.coordinator().add(h.getLevel(),new ItemStack(item("create:bar_of_chocolate")),
                net.minecraft.resources.ResourceLocation.parse("create:compacting/chocolate"),false,1,0,true)>0,"chocolate refused");
        }).thenExecuteFor(90,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(item("create:bar_of_chocolate"))==1&&artisan.tank.getFluidAmount()==750&&t.countItem(Items.BUCKET)==3,
                "partial bucket lost: "+artisan.status()+" "+artisan.tank.getFluidAmount()+" mB "+t.countItem(Items.BUCKET)+" returned buckets");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=360)
    public static void stoppedBeltAndFullSuppliesRetainOnePaidSheet(GameTestHelper h){
        var work=workshop(h);var t=work.table();
        for(int i=0;i<2;i++)h.assertTrue(work.docks.mount(-1,i,new ItemStack(ProcessGolemContent.PRESS_ITEM.get())),"no press");
        put(t,"minecraft:iron_ingot",4);
        for(int i=1;i<t.drawerSlots();i++){
            var book=new ItemStack(Items.BOOK);
            book.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Drawer "+i));
            h.assertTrue(t.depositDrawer(-1,book,false).isEmpty(),"fixture could not fill supplies");
        }
        var target=new ItemStack(item("create:iron_sheet"));
        var recipe=WorkshopCoordinator.variants(h.getLevel(),target).stream()
                .filter(r->r.getPath().startsWith("pressing/")).findFirst().orElseThrow();
        h.assertTrue(t.coordinator().add(h.getLevel(),target,recipe,false,1,0,true)>0,"sheet request rejected");
        h.startSequence().thenExecuteFor(80,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.IRON_INGOT)==3&&work.docks.worker(0).dispatchPaid()
                &&work.docks.remove(-1,0).isEmpty(),"double charge, lost work, or paid worker could leave");
            work.toggleRunning();
            int slot=ProjectTableEntity.GRID;
            while(slot<ProjectTableEntity.GRID+t.drawerSlots()&&!t.drawerPreview(slot).is(Items.BOOK))slot++;
            t.withdrawDrawer(slot,1,false);
        }).thenExecuteFor(40,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(work.docks.rpm==0&&t.countItem(target.getItem())==0,"stopped drive kept working");
            work.toggleRunning();
        }).thenExecuteFor(100,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            h.assertTrue(t.countItem(Items.IRON_INGOT)==3&&t.countItem(target.getItem())==1
                &&t.coordinator().orders(work.refinery()).isEmpty(),"sheet was lost or paid twice");
        }).thenSucceed();
    }

    static BeltWorkshop workshop(GameTestHelper h){
        var p=new ProjectTableGameTests.Bench(h).p;
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);p.setItemInHand(InteractionHand.OFF_HAND,belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),p)==1,"no refinery");
        var work=BeltWorkshop.live(p,belt);
        h.assertFalse(work.docks.available(),"docks before engine");
        var plant=work.refinery();
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        h.assertTrue(plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get())),"engine rejected");
        work.toggleRunning();
        return work;
    }

    static void steel(GameTestHelper h,boolean artisan){
        var work=workshop(h);var p=work.player();var belt=work.belt();var table=work.table();
        h.assertTrue(work.docks.mount(-1,0,new ItemStack(artisan?ArtisanGolemContent.ITEM.get():ProcessGolemContent.PRESS_ITEM.get())),"dock refused");
        if(!artisan)h.assertTrue(work.docks.mount(-1,1,new ItemStack(ProcessGolemContent.MIXER_ITEM.get())),"no mixer");
        put(table,"minecraft:iron_ingot",10);put(table,"coppermine:coal_dust",20);put(table,"coppermine:steel_sheet",4);
        var output=new ItemStack(item("coppermine:steel_sheet"));
        var id=table.coordinator().add(h.getLevel(),output,Copperline.id("pressing/steel_sheet"),false,3,0,true);
        h.assertTrue(id>0,"request refused");
        h.assertTrue(table.coordinator().add(h.getLevel(),output,Copperline.id("pressing/steel_sheet"),true,8,0)==0,"second free order");
        boolean[] reloaded={false};
        h.startSequence().thenExecuteFor(35,()->BeltWorkshop.tick(p)).thenExecute(()->{
            h.assertTrue(table.countItem(Items.IRON_INGOT)==10&&table.countItem(output.getItem())==4,"cold steel made");
            var status=table.coordinator().orders(work.refinery()).getFirst().status();
            h.assertTrue(status.contains("superheated"),"missing steel heat explanation: "+status);
            h.assertTrue(work.refinery().installHearth(new ItemStack(SolarThermalContent.CONCENTRATED_HEARTH.get())),"no hearth");
        }).thenExecuteFor(360,()->{
            BeltWorkshop.tick(p);
            if(!reloaded[0]&&work.docks.leases().stream().anyMatch(l->!l.pending().isEmpty())){
                var saved=belt.copy();p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);BeltWorkshop.tick(p);
                h.assertTrue(ItemStack.matches(saved,belt),"unworn mutation");
                p.setItemInHand(InteractionHand.OFF_HAND,belt);BeltWorkshop.forget(p);reloaded[0]=true;
            }
        }).thenExecute(()->{
            var live=BeltWorkshop.live(p,belt);var t=live.table();
            h.assertTrue(reloaded[0]&&t.countItem(output.getItem())==7&&t.countItem(Items.IRON_INGOT)==7
                    &&t.countItem(item("coppermine:coal_dust"))==14&&t.coordinator().orders(live.refinery()).isEmpty(),
                "finite steel job failed. sheets="+t.countItem(output.getItem())+" iron="+t.countItem(Items.IRON_INGOT)
                +" rpm="+live.docks.rpm+" "+t.coordinator().orders(live.refinery())+" "+t.coordinator().workers(live.refinery()));
            h.assertTrue(live.docks.worker(0).skillExperience(GolemSkills.Discipline.PRESSING)>0,"no worker practice");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=460)
    public static void mixerFeedsPressOnBeltThroughPaidReload(GameTestHelper h){steel(h,false);}
    @GameTest(template="test_room",timeoutTicks=460)
    public static void artisanAloneMakesSteelSheetsOnBelt(GameTestHelper h){steel(h,true);}

    @GameTest(template="test_room",timeoutTicks=160)
    public static void gardenerPotsTravelWithBeltAndCanBeRecovered(GameTestHelper h){
        var work=workshop(h);var d=work.docks;
        var gardener=new ItemStack(GardenContent.GARDENER_ITEM.get());
        gardener.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Clover"));
        h.assertTrue(d.mount(-1,0,gardener)&&d.mount(0,0,new ItemStack(GardenContent.CROP_POT_ITEM.get())),"pot refused");
        var pot=d.pot(0,0);
        h.assertTrue(pot.setSoil(new ItemStack(Items.DIRT))&&pot.plant(new ItemStack(Items.WHEAT_SEEDS)),"plant failed");
        pot.pour(1000);for(int i=0;i<4;i++)pot.boneMeal();
        h.assertTrue(d.remove(-1,0).isEmpty(),"orphaned pots");
        h.startSequence().thenExecuteFor(100,()->BeltWorkshop.tick(work.player())).thenExecute(()->{
            BeltWorkshop.forget(work.player());var live=BeltWorkshop.live(work.player(),work.belt());
            h.assertTrue(live.table().countItem(Items.WHEAT)>0,"no harvest: "+live.docks.worker(0).reportAction());
            var p=live.docks.pot(0,0);int growth=p.growth();
            var stack=live.docks.remove(0,0);var worker=live.docks.remove(-1,0);
            h.assertTrue(worker.getHoverName().getString().equals("Clover")&&live.docks.mount(-1,2,worker)
                    &&live.docks.mount(2,1,stack)&&live.docks.pot(2,1).water()==1000
                    &&live.docks.pot(2,1).growth()==growth&&live.docks.pot(2,1).planted(),"pot or worker lost state");
        }).thenSucceed();
    }
}
