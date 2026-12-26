package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltRegistryGameTests {
    private record Stage(String name, Item fitting, int count, boolean fresh) {
        Stage(String name, Item fitting, int count){this(name,fitting,count,false);}
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void fullBeltFitsRegisteredSuppliesAndDamageVariants(GameTestHelper h){
        var belt=new ItemStack(BeltContent.BELT.get());
        var fitting=new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        for(int i=0;i<ProjectTableEntity.maxPages();i++)
            h.assertTrue(BeltContent.install(belt,fitting)!=null,"belt refused page "+(i+1));
        h.assertTrue(BeltContent.install(belt,fitting)==null,"belt exceeded page limit");
        var data=BeltContent.read(belt);
        var lookup=h.getLevel().registryAccess();
        var drawer=BeltContent.storage(data,lookup);
        int stored=0;
        for(var item:BuiltInRegistries.ITEM){
            var stack=item.getDefaultInstance();
            if(stack.isEmpty()||!BeltContent.fits(stack))continue;
            h.assertTrue(BeltContent.insert(drawer,stack).isEmpty(),"no space for "+item);
            stored++;
        }
        var worn=new ItemStack(Items.DIAMOND_PICKAXE);
        worn.setDamageValue(42);
        int last=drawer.size()-1;
        h.assertTrue(drawer.deposit(last,worn,false).isEmpty(),"no space for damage variant");
        BeltContent.saveStorage(belt,data,drawer,lookup);
        var saved=BeltContent.storage(BeltContent.read(belt),lookup);
        h.assertTrue(ItemStack.matches(saved.preview(last),worn)&&saved.exactCount(new ItemStack(Items.DIAMOND_PICKAXE))==1,
                "belt merged damage variants or lost the last slot");
        com.mojang.logging.LogUtils.getLogger().info("Belt held {} eligible items from {} registry entries in {} pages ({} slots)",
                stored,BuiltInRegistries.ITEM.size(),ProjectTableEntity.maxPages(),saved.size());
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void everyBlockAndPackedGolemRoundTripsThroughBeltUpgrades(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);
        var p=bench.p;
        var progression=new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(progression);
        EmptyWorkshopStorageGameTests.wear(p,progression);

        // Include alternative block items and blocks represented by ordinary items. Skip world-only states.
        var blocks=new LinkedHashSet<Item>();
        for(var block:BuiltInRegistries.BLOCK)if(block.asItem()!=Items.AIR)blocks.add(block.asItem());
        for(var item:BuiltInRegistries.ITEM)if(item instanceof BlockItem)blocks.add(item);
        h.assertTrue(blocks.contains(Items.STONE)&&blocks.contains(AdvancedWorksContent.REFINERY_ITEM.get()),
                "block registry missing vanilla or Coppermine items");
        var other=bench.viewer("OtherOperator");
        var packed=new ArrayList<ItemStack>();
        for(var item:blocks)if(item instanceof GolemBlockItem){
            var stack=new ItemStack(item);
            var worker=BeltDocks.create(p.level(),stack,0);
            worker.mobility.owner(p);
            var state=new CompoundTag();
            worker.mobility.write(state,p.registryAccess());
            var mobility=state.getCompound("Mobility");
            mobility.put("Cargo",progression.save(p.registryAccess()));
            worker.mobility.read(state,p.registryAccess());
            var nested=stack.copy();
            nested.applyComponents(worker.collectComponents());
            h.assertTrue(!BeltContent.canStore(p,nested),"accepted nested Work Belt in "+item);
            mobility.put("Cargo",new ItemStack(Items.COPPER_INGOT,3).save(p.registryAccess()));
            worker.mobility.read(state,p.registryAccess());
            stack.applyComponents(worker.collectComponents());
            h.assertTrue(!BeltContent.canStore(other,stack),"accepted another operator's "+item);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal("Travelling worker"));
            h.assertTrue(stack.has(FanModuleContent.CARGO.get())&&!StorageTransfer.transferable(stack),
                    "missing packed worker state for "+item);
            packed.add(stack);
        }
        h.assertTrue(packed.size()>=5,"missing mechanical golem types");
        var companion=CompanionContent.TYPE.get().create(h.getLevel());
        companion.deploy(p,new ItemStack(CompanionContent.COMPANION.get()));
        companion.workshop().cargo.setStackInSlot(0,new ItemStack(Items.BREAD,5));
        packed.add(CompanionRecovery.pack(h.getLevel(),companion));
        blocks.add(CompanionContent.COMPANION.get());

        var stages=new ArrayList<Stage>();
        stages.add(new Stage("no storage",null,0));
        // Exercise every original upgrade step, then batch the remaining fittings before the full-capacity checks.
        for(int i=1;i<=9;i++)
            stages.add(new Stage("drawer "+i,ProjectTableContent.BARREL_DRAWER.get(),1));
        stages.add(new Stage("full drawer",ProjectTableContent.BARREL_DRAWER.get(),ProjectTableEntity.maxPages()-9));
        for(var matrix:ProjectTableContent.MATRICES)
            stages.add(new Stage(matrix.getId().toString(),matrix.get(),StorageMatrixItem.sockets(matrix.get().tier)));
        for(var magnet:List.of(BeltContent.MAGNET,BeltContent.FOCUSED,BeltContent.RESONANT))
            stages.add(new Stage(magnet.get().toString(),magnet.get(),1));
        stages.add(new Stage("workbench",ProjectTableContent.ITEM.get(),1));
        stages.add(new Stage("toolmaking",ToolmakingContent.MODULE.get(),1));
        stages.add(new Stage("advanced refinery",AdvancedWorksContent.REFINERY_ITEM.get(),1));
        stages.add(new Stage("powered refinery",WaterMillContent.INDUSTRIAL_HEAVY.get().asItem(),1));
        stages.add(new Stage("reclamation",BeltContent.RECLAMATION.get(),1));

        stages.add(new Stage("packed drawer first",ProjectTableContent.PACKED_BARREL_DRAWER.get(),1,true));
        stages.add(new Stage("workbench first",ProjectTableContent.ITEM.get(),1,true));
        stages.add(new Stage("refinery first",AdvancedWorksContent.REFINERY_ITEM.get(),1,true));

        int tick=1;
        for(var stage:stages)h.runAtTickTime(tick++,()->{
            var belt=stage.fresh()?new ItemStack(BeltContent.BELT.get()):progression;
            if(stage.fresh()){
                BeltWorkshop.forget(p);
                BeltContent.identify(belt);
                EmptyWorkshopStorageGameTests.wear(p,belt);
            }
            if(stage.fitting()==ProjectTableContent.ITEM.get()||stage.fresh()&&stage.fitting()==AdvancedWorksContent.REFINERY_ITEM.get())
                BeltWorkshopGameTests.socket(belt);
            for(int i=0;i<stage.count();i++)
                h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(stage.fitting()),p)==1,"could not fit "+stage.name());
            boolean workshop=BeltWorkshop.hasTable(BeltContent.read(belt));
            AbstractContainerMenu menu=workshop
                    ?new ProjectTableMenu(12,p.getInventory(),BeltWorkshop.live(p,belt).table())
                    :new BeltMenu(12,p.getInventory(),BeltContent.identify(belt),null,null);
            p.containerMenu=menu;menu.broadcastChanges();
            int cell=workshop?ProjectTableMenu.drawerMenuSlot(0):0;
            boolean storage=stage.fitting()!=null;
            for(var item:blocks){
                // Independent expectation: native container exclusions (e.g. shulkers) must stay excluded.
                boolean allowed=storage&&item.canFitInsideContainerItems();
                check(h,p,belt,menu,cell,stage.name(),item.getDefaultInstance(),allowed,false);
                if(allowed)check(h,p,belt,menu,cell,stage.name(),item.getDefaultInstance(),true,true);
            }
            for(var stack:packed){
                check(h,p,belt,menu,cell,stage.name(),stack,storage,false);
                if(storage)check(h,p,belt,menu,cell,stage.name(),stack,true,true);
            }
        });
        h.runAtTickTime(tick,()->{
            com.mojang.logging.LogUtils.getLogger().info("Belt storage passed {} stages, {} block/companion items and {} packed golems",
                    stages.size(),blocks.size(),packed.size());
            h.succeed();
        });
    }

    private static void check(GameTestHelper h,ServerPlayer player,ItemStack belt,AbstractContainerMenu menu,int cell,
                              String stage,ItemStack expected,boolean allowed,boolean shift){
        String context=stage+" / "+BuiltInRegistries.ITEM.getKey(expected.getItem())+(shift?" shift":" cursor");
        if(shift){
            player.getInventory().setItem(9,expected.copy());
            int source=EmptyWorkshopStorageGameTests.playerSlot(menu,player,9);
            menu.clickMenuButton(player,BeltSupplyMenu.STORE_PLAYER_SLOT+source);
            h.assertTrue(player.getInventory().getItem(9).isEmpty(),"shift failed "+context);
        }else{
            menu.setCarried(expected.copy());
            menu.clicked(cell,0,ClickType.PICKUP,player);
        }
        var saved=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
        if(allowed){
            h.assertTrue(menu.getCarried().isEmpty()&&saved.exactCount(expected)==1,"deposit failed "+context);
            menu.clicked(cell,0,ClickType.PICKUP,player);
        }else h.assertTrue(saved.empty(),"unexpected nesting "+context);
        h.assertTrue(ItemStack.matches(menu.getCarried(),expected)
                &&BeltContent.storage(BeltContent.read(belt),player.registryAccess()).empty(),"lost or duplicated "+context);
        menu.setCarried(ItemStack.EMPTY);
    }
}
