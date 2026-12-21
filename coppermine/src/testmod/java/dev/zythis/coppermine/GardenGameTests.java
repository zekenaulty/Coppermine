package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

/** Crop and Tree Pots, the Gardener Golem, and bone meal from crushed deepslate. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class GardenGameTests {
    static GardenPotEntity pot(GameTestHelper h,BlockPos rel,boolean tree){
        var at=h.absolutePos(rel);h.getLevel().setBlockAndUpdate(at,(tree?GardenContent.TREE_POT:GardenContent.CROP_POT).get().defaultBlockState());
        return (GardenPotEntity)h.getLevel().getBlockEntity(at);
    }
    /** Give {@code pot} the first soil {@code plant} grows in and a full tank, then plant it. */
    static boolean sow(GardenPotEntity pot,ItemStack plant){
        pot.setSoil(GardenPotEntity.starterSoil(GardenPotEntity.needs(plant).soils().iterator().next()));
        pot.pour(GardenPotEntity.WATER_CAPACITY);
        return pot.plant(plant);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void crushingDeepslateSometimesGivesBoneMeal(GameTestHelper h){
        var l=h.getLevel();
        var recipe=l.getRecipeManager().getAllRecipesFor(AllRecipeTypes.CRUSHING.getType()).stream()
            .filter(r->r.value() instanceof ProcessingRecipe<?,?> p&&p.getIngredients().getFirst().test(new ItemStack(Items.COBBLED_DEEPSLATE))).findFirst().orElseThrow();
        int meal=0;
        for(int i=0;i<1000;i++)for(var s:((ProcessingRecipe<?,?>)recipe.value()).rollResults(l.random))if(s.is(Items.BONE_MEAL))meal+=s.getCount();
        h.assertTrue(meal>180&&meal<320,"expected about 25% bone meal from 1,000 cobbled deepslate, got "+meal);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aCropPotGrowsHarvestsAndKeepsItsSeed(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),false);
        h.assertTrue(!p.accepts(new ItemStack(Items.OAK_SAPLING))&&p.accepts(new ItemStack(Items.WHEAT_SEEDS)),"crop pot accepts the wrong plants");
        h.assertTrue(sow(p,new ItemStack(Items.WHEAT_SEEDS))&&!p.ready(),"could not plant wheat");
        for(int i=0;i<4;i++)p.boneMeal();
        h.assertTrue(p.ready(),"four bone meal should ripen a crop");
        var drops=p.rollHarvest(h.getLevel());
        h.assertTrue(drops.stream().anyMatch(s->s.is(Items.WHEAT)),"no wheat in "+drops);
        p.harvested();
        h.assertTrue(p.planted()&&!p.ready()&&p.plant().is(Items.WHEAT_SEEDS),"pot should keep its seed for the next crop");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aTreePotYieldsLogsAndLeafDrops(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),true);
        h.assertTrue(!p.accepts(new ItemStack(Items.WHEAT_SEEDS))&&sow(p,new ItemStack(Items.BIRCH_SAPLING)),"tree pot refused a sapling");
        for(int i=0;i<6;i++)p.boneMeal();
        var drops=p.rollHarvest(h.getLevel());
        int logs=drops.stream().filter(s->s.is(Items.BIRCH_LOG)).mapToInt(ItemStack::getCount).sum();
        h.assertTrue(logs>=4&&logs<=6,"birch logs: "+logs+" in "+drops);
        h.assertTrue(drops.stream().noneMatch(s->s.is(Items.BIRCH_LEAVES)),"leaves dropped themselves without shears");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=800)
    public static void aGardenerTendsItsPotsAndCompostsOnlySurplus(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var l=h.getLevel();
        var at=t.getBlockPos().south();
        l.setBlockAndUpdate(at,GardenContent.GARDENER.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.NORTH));
        RollCrusherGameTests.motor(l,at.south(),Direction.NORTH,256);
        var g=(GardenerGolemEntity)l.getBlockEntity(at);
        var crop=pot(h,new BlockPos(2,2,4),false);var tree=pot(h,new BlockPos(4,2,4),true);
        crop.setLock(new ItemStack(Items.WHEAT_SEEDS));tree.setLock(new ItemStack(Items.OAK_SAPLING));
        put(t,"minecraft:wheat_seeds",2);put(t,"minecraft:oak_sapling",1);put(t,"minecraft:bone_meal",20);
        put(t,"minecraft:gravel",2);put(t,"minecraft:kelp",64);put(t,"minecraft:kelp",8);put(t,"minecraft:dirt",2);
        h.succeedWhen(()->{
            h.assertTrue(g.pots().size()==2,"gardener sees "+g.pots().size()+" pots");
            // The gardener may craft itself a wooden hoe for the crop pot from the harvested oak: count that log too.
            int hoeLog=g.tools.getStackInSlot(GardenerGolemEntity.HOE).is(Items.WOODEN_HOE)?1:0;
            h.assertTrue(t.countItem(Items.OAK_LOG)+hoeLog>=4&&t.countItem(Items.WHEAT)>=1,"waiting for a harvest of each · "+g.status()+" · hoe "+g.tools.getStackInSlot(GardenerGolemEntity.HOE)+" · crop "+crop.plant()+" "+crop.growth()+" tree "+tree.plant()+" "+tree.growth()+" · seeds "+t.countItem(Items.WHEAT_SEEDS)+" sapling "+t.countItem(Items.OAK_SAPLING)+" meal "+t.countItem(Items.BONE_MEAL)+" plantings "+g.plantings()+" harvests "+g.harvests()+" logs "+t.countItem(Items.OAK_LOG)+" wheat "+t.countItem(Items.WHEAT));
            h.assertTrue(crop.soil().is(Items.DIRT)&&tree.soil().is(Items.DIRT),"gardener should give both pots the drawer's dirt");
            h.assertTrue(t.countItem(Items.DIRT)==1&&t.countItem(Items.KELP)==GardenerGolemEntity.RESERVE&&t.countItem(Items.GRAVEL)==1,
                "compost should take exactly the 8 surplus kelp and one gravel: dirt "+t.countItem(Items.DIRT)+", kelp "+t.countItem(Items.KELP));
            // The planted sapling stays; any saplings in the drawer are leaf drops from the tree harvests.
            h.assertTrue(crop.planted()&&tree.planted()&&tree.plant().is(Items.OAK_SAPLING),"pots should stay planted");
            h.assertTrue(g.boosts()>=10,"bone meal not used: "+g.boosts());
        });
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void plantsNeedTheirSoilAndSomeNeedWater(GameTestHelper h){
        var cane=pot(h,new BlockPos(1,2,1),false);
        h.assertTrue(cane.plant(new ItemStack(Items.SUGAR_CANE))&&!cane.canGrow()&&cane.status().startsWith("Needs dirt or sand"),"cane without soil: "+cane.status());
        h.assertTrue(!cane.boneMeal(),"bone meal grew a plant with no soil");
        cane.setSoil(new ItemStack(Items.SAND));
        h.assertTrue(!cane.canGrow()&&cane.status().equals("Needs water"),"cane in dry sand: "+cane.status());
        cane.pour(1000);
        h.assertTrue(cane.canGrow(),"cane in wet sand should grow: "+cane.status());
        var cactus=pot(h,new BlockPos(3,2,1),false);
        cactus.plant(new ItemStack(Items.CACTUS));cactus.setSoil(new ItemStack(Items.DIRT));
        h.assertTrue(!cactus.canGrow(),"cactus grew in dirt");
        cactus.takeSoil();cactus.setSoil(new ItemStack(Items.RED_SAND));
        h.assertTrue(cactus.canGrow(),"cactus should grow dry, in red sand: "+cactus.status());
        var wheat=pot(h,new BlockPos(5,2,1),false);
        wheat.plant(new ItemStack(Items.WHEAT_SEEDS));wheat.setSoil(new ItemStack(Items.GRASS_BLOCK));
        h.assertTrue(wheat.canGrow(),"wheat grows dry in earth, only faster with water");
        var wart=pot(h,new BlockPos(1,2,3),false);
        wart.plant(new ItemStack(Items.NETHER_WART));wart.setSoil(new ItemStack(Items.SOUL_SAND));
        h.assertTrue(wart.canGrow(),"wart in soul sand: "+wart.status());
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void wateredWheatGrowsTwiceAsFast(GameTestHelper h){
        var dry=pot(h,new BlockPos(1,2,1),false);var wet=pot(h,new BlockPos(3,2,1),false);
        dry.setSoil(new ItemStack(Items.DIRT));dry.plant(new ItemStack(Items.WHEAT_SEEDS));
        sow(wet,new ItemStack(Items.WHEAT_SEEDS));
        h.runAfterDelay(100,()->{
            h.assertTrue(wet.growth()>=dry.growth()*2-2&&dry.growth()>0,"dry "+dry.growth()+", wet "+wet.growth());
            h.assertTrue(wet.water()==GardenPotEntity.WATER_CAPACITY,"plants must never drink a pot's water: "+wet.water());
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aLockedPotTakesOnlyItsPlant(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),false);
        h.assertTrue(!p.setLock(new ItemStack(Items.OAK_SAPLING)),"a crop pot locked to a sapling");
        h.assertTrue(p.setLock(new ItemStack(Items.CARROT)),"could not lock to carrot");
        h.assertTrue(!p.accepts(new ItemStack(Items.WHEAT_SEEDS))&&p.accepts(new ItemStack(Items.CARROT)),"lock not respected");
        var port=h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,p.getBlockPos(),Direction.UP);
        h.assertTrue(port!=null,"no item port");
        h.assertTrue(port.insertItem(GardenPotEntity.SEED,new ItemStack(Items.WHEAT_SEEDS),false).getCount()==1,"hopper planted past the lock");
        h.assertTrue(port.insertItem(GardenPotEntity.SEED,new ItemStack(Items.CARROT,3),false).getCount()==2,"hopper should plant one carrot");
        p.setLock(ItemStack.EMPTY);
        h.assertTrue(p.accepts(new ItemStack(Items.POTATO))||p.planted(),"cleared lock still blocks");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1000)
    public static void hoppersFeedAPotAndEmptyItsTray(GameTestHelper h){
        var l=h.getLevel();
        var p=pot(h,new BlockPos(3,2,3),false);
        var above=h.absolutePos(new BlockPos(3,3,3));var below=h.absolutePos(new BlockPos(3,1,3));
        l.setBlockAndUpdate(above,Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING,Direction.DOWN));
        l.setBlockAndUpdate(below,Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING,Direction.DOWN));
        var in=(net.minecraft.world.level.block.entity.HopperBlockEntity)l.getBlockEntity(above);
        in.setItem(0,new ItemStack(Items.DIRT,2));in.setItem(1,new ItemStack(Items.WHEAT_SEEDS,2));in.setItem(2,new ItemStack(Items.BONE_MEAL,16));in.setItem(3,new ItemStack(Items.STICK));
        var pipe=l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,p.getBlockPos(),Direction.NORTH);
        h.assertTrue(pipe!=null&&pipe.fill(new net.neoforged.neoforge.fluids.FluidStack(Fluids.WATER,1500),IFluidHandler.FluidAction.EXECUTE)==1000,"water port should take one bucket");
        h.assertTrue(pipe.drain(100,IFluidHandler.FluidAction.EXECUTE).isEmpty(),"water came back out of the pot");
        var out=(net.minecraft.world.level.block.entity.HopperBlockEntity)l.getBlockEntity(below);
        h.succeedWhen(()->{
            h.assertTrue(p.soil().is(Items.DIRT)&&p.plant().is(Items.WHEAT_SEEDS),"hopper should fill soil and seed: "+p.soil()+" "+p.plant());
            h.assertTrue(out.countItem(Items.WHEAT)>=1,"waiting for wheat in the lower hopper · "+p.status()+" · tray "+p.outputs());
            h.assertTrue(in.countItem(Items.STICK)==1&&out.countItem(Items.DIRT)==0,"pot took a stick or gave up its soil");
        });
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void playersFillAPotByHand(GameTestHelper h){
        var l=h.getLevel();var p=pot(h,new BlockPos(3,2,3),false);var at=p.getBlockPos();
        var who=CopperlineGameTests.actor(l,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Gardener"));
        who.setPos(at.getX()+.5,at.getY()+1,at.getZ()+1.5);who.setShiftKeyDown(false); // sneaking passes the pot by
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at),Direction.UP,at,false);
        for(var item:java.util.List.of(Items.WATER_BUCKET,Items.SAND,Items.SUGAR_CANE,Items.BONE_MEAL)){
            who.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(item));
            who.gameMode.useItemOn(who,l,who.getMainHandItem(),net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        }
        h.assertTrue(p.water()==1000,"bucket not poured: "+p.water());
        h.assertTrue(p.soil().is(Items.SAND)&&p.plant().is(Items.SUGAR_CANE)&&p.growth()>0,"hand use: soil "+p.soil()+", plant "+p.plant()+", growth "+p.growth());
        h.assertTrue(who.getMainHandItem().isEmpty(),"bone meal not spent");
        who.discard();h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void oneGardenerFollowsEachPotsPlantThroughHarvestAndReassignment(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var gardener=GolemReachGameTests.gardener(h,table);
        var regs=h.getLevel().registryAccess();
        var oldCargo=new net.minecraft.nbt.CompoundTag();
        oldCargo.put("Crop",new ItemStack(Items.CARROT).save(regs));
        oldCargo.put("Sapling",new ItemStack(Items.OAK_SAPLING).save(regs));
        gardener.readCargo(oldCargo,regs);

        var wheat=pot(h,new BlockPos(2,2,4),false);
        var beets=pot(h,new BlockPos(4,2,4),false);
        var idle=pot(h,new BlockPos(2,2,3),false);
        var tree=pot(h,new BlockPos(4,2,3),true);
        var player=CopperlineGameTests.actor(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Grower"));
        var wheatMenu=new GardenPotMenu(1,player.getInventory(),wheat);
        var beetMenu=new GardenPotMenu(2,player.getInventory(),beets);
        var treeMenu=new GardenPotMenu(3,player.getInventory(),tree);
        treeMenu.requestPlant(new ItemStack(Items.WHEAT_SEEDS));
        h.assertTrue(treeMenu.plantFeedback()==GardenPotMenu.PlantFeedback.WRONG_PLANT&&tree.lock().isEmpty(),"tree accepted crop seeds");
        wheatMenu.requestPlant(new ItemStack(Items.WHEAT_SEEDS));
        beetMenu.requestPlant(new ItemStack(Items.BEETROOT_SEEDS));
        treeMenu.requestPlant(new ItemStack(Items.BIRCH_SAPLING));
        put(table,"minecraft:carrot",8);put(table,"minecraft:oak_sapling",8);
        put(table,"minecraft:wheat_seeds",2);put(table,"minecraft:beetroot_seeds",2);
        put(table,"minecraft:birch_sapling",1);put(table,"minecraft:dirt",4);
        put(table,"minecraft:bone_meal",32);
        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(table.countItem(Items.WHEAT)>0&&table.countItem(Items.BEETROOT)>0&&table.countItem(Items.BIRCH_LOG)>0,
                "waiting for three different pot harvests · "+gardener.status());
            h.assertTrue(!idle.planted()&&idle.soil().isEmpty(),"gardener set up an unassigned pot");
        }).thenExecute(()->{
            wheatMenu.requestPlant(new ItemStack(Items.CARROT));
            beetMenu.requestPlant(ItemStack.EMPTY);
            h.assertTrue(wheat.lock().is(Items.CARROT)&&beets.lock().isEmpty(),"failed to change the individual pot plans");
            h.assertTrue(beets.plant().is(Items.BEETROOT_SEEDS),"clearing a plan uprooted the beets");
            beetMenu.quickMoveStack(player,0);
            h.assertTrue(player.getInventory().countItem(Items.BEETROOT_SEEDS)==1&&!beets.planted(),"player could not remove the real seed");
        }).thenWaitUntil(()->{
            h.assertTrue(wheat.plant().is(Items.CARROT),"gardener did not plant the replacement crop · "+gardener.status());
        }).thenIdle(40).thenExecute(()->{
            h.assertTrue(!idle.planted()&&!beets.planted(),"gardener refilled an unassigned pot");
            h.assertTrue(tree.plant().is(Items.BIRCH_SAPLING)&&table.countItem(Items.OAK_SAPLING)==8,"changing one pot affected the tree");
            player.discard();
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void changingARipePotPreservesItsHarvestAndRetriesOldSaves(GameTestHelper h){
        var p=pot(h,new BlockPos(3,2,3),false);
        var wheat=new ItemStack(Items.WHEAT_SEEDS);
        var next=new ItemStack(Items.BEETROOT_SEEDS);
        p.setLock(wheat);sow(p,wheat);
        for(int i=0;i<4;i++)p.boneMeal();
        for(int i=0;i<GardenPotEntity.OUTS;i++)
            p.inventory().setStackInSlot(GardenPotEntity.OUT+i,new ItemStack(Items.COBBLESTONE,64));
        var player=CopperlineGameTests.actor(h.getLevel(),new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Planter"));
        var menu=new GardenPotMenu(1,player.getInventory(),p);
        menu.requestPlant(next);
        h.assertTrue(menu.plantFeedback()==GardenPotMenu.PlantFeedback.TRAY_FULL&&p.ready()&&p.plant().is(Items.WHEAT_SEEDS)&&p.lock().is(Items.WHEAT_SEEDS),
            "a full tray allowed the ripe crop or its choice to change");
        player.discard();

        // A pre-fix save could already contain the new ghost choice beside the old, ripe seed.
        var regs=h.getLevel().registryAccess();
        var saved=p.saveWithoutMetadata(regs);
        saved.put("Lock",next.save(regs));
        p.loadAdditional(saved,regs);
        h.startSequence().thenIdle(15).thenExecute(()->{
            h.assertTrue(p.ready()&&p.plant().is(Items.WHEAT_SEEDS)&&p.lock().is(Items.BEETROOT_SEEDS),"blocked migration lost the old plant");
            for(int i=0;i<GardenPotEntity.OUTS;i++)
                p.inventory().extractItem(GardenPotEntity.OUT+i,64,false);
        }).thenWaitUntil(()->{
            h.assertTrue(!p.planted()&&p.lock().is(Items.BEETROOT_SEEDS),"pot did not adopt the saved choice");
            h.assertTrue(p.outputs().stream().anyMatch(s->s.is(Items.WHEAT_SEEDS))&&p.outputs().stream().anyMatch(s->s.is(Items.WHEAT)),
                "migration lost the actual seed or ripe harvest · "+p.outputs());
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void potsAreFiredClayAndAMillstoneMakesClayFromDirt(GameTestHelper h){
        var l=h.getLevel();
        var mill=l.getRecipeManager().getAllRecipesFor(AllRecipeTypes.MILLING.getType()).stream()
            .filter(r->r.value() instanceof ProcessingRecipe<?,?> p&&p.getIngredients().getFirst().test(new ItemStack(Items.DIRT))).findFirst().orElseThrow();
        var out=((ProcessingRecipe<?,?>)mill.value()).getRollableResults().getFirst().getStack();
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(out.getItem()).equals(Copperline.id("clay_dust"))&&out.getCount()==2,"dirt should mill to two clay dust: "+out);
        for(String pot:java.util.List.of("crop_pot","tree_pot")){
            var r=l.getRecipeManager().byKey(Copperline.id(pot)).orElseThrow().value();
            boolean fired=r.getIngredients().stream().anyMatch(i->i.test(new ItemStack(Items.TERRACOTTA)));
            boolean cheap=r.getIngredients().stream().anyMatch(i->i.test(new ItemStack(Items.COBBLESTONE))||i.test(new ItemStack(Items.BRICK)));
            h.assertTrue(fired&&!cheap,pot+" should be made from terracotta");
        }
        h.succeed();
    }

    /** A gardener beside its table with one sown wheat pot, its hoe socket holding {@code hoe} and a harvest ledger nine dry. */
    private static GardenerGolemEntity findFixture(GameTestHelper h,ProjectTableEntity t,ItemStack hoe){
        var g=GolemReachGameTests.gardener(h,t);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        sow(crop,new ItemStack(Items.WHEAT_SEEDS));for(int i=0;i<4;i++)crop.boneMeal();
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,hoe);
        // Nine dry harvests: the tenth is the guaranteed first find (#259).
        g.skills().record(HarvestSkill.GOLEM_FINDS,new GolemSkills.Ledger(false,9));
        return g;
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerWithAnOmniToolStoresAHarvestFindWithItsHarvest(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var g=findFixture(h,t,OmniTool.add(OmniToolGameTests.fresh(),OmniTool.Function.TILLING));
        h.succeedWhen(()->{
            h.assertTrue(g.harvests()>=1,"waiting for a harvest · "+g.status());
            var ledger=g.skills().ledger(HarvestSkill.GOLEM_FINDS);
            h.assertTrue(ledger.equals(new GolemSkills.Ledger(true,0)),"the guaranteed find was not recorded: "+ledger);
            // One wheat from the crop, one from the tool, and the rank-one find's one wheat and two seeds.
            h.assertTrue(t.countItem(Items.WHEAT)==3,"the find did not land with its harvest: "+t.countItem(Items.WHEAT)+" wheat");
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerWithAPlainHoeRollsNoHarvestFinds(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var g=findFixture(h,t,new ItemStack(Items.WOODEN_HOE));
        h.succeedWhen(()->{
            h.assertTrue(g.harvests()>=1,"waiting for a harvest · "+g.status());
            // A player's pot harvest earns finds only through an Omni-Tool, so a plain hoe rolls nothing.
            h.assertTrue(g.skills().ledger(HarvestSkill.GOLEM_FINDS).equals(new GolemSkills.Ledger(false,9))
                    &&t.countItem(Items.WHEAT)==2,"a plain-hoe harvest rolled a find: "+t.countItem(Items.WHEAT)+" wheat");
        });
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aHeldHarvestKeepsItsFindRollUntilItIsStored(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var g=findFixture(h,t,OmniTool.add(OmniToolGameTests.fresh(),OmniTool.Function.TILLING));
        var crop=(GardenPotEntity)h.getLevel().getBlockEntity(g.getBlockPos().east());
        var roll=g.harvestFind(crop,GardenerGolemEntity.HOE);
        h.assertTrue(roll!=null&&roll.found()&&g.harvestFind(crop,GardenerGolemEntity.HOE)==roll,
                "a harvest that was not stored rolled again");
        h.assertTrue(g.skills().ledger(HarvestSkill.GOLEM_FINDS).equals(new GolemSkills.Ledger(false,9)),"an unstored roll moved the ledger");
        // Another pot's harvest is another harvest, with its own roll.
        var carrots=GolemReachGameTests.cropPot(h,g.getBlockPos().west());
        sow(carrots,new ItemStack(Items.CARROT));
        var other=g.harvestFind(carrots,GardenerGolemEntity.HOE);
        h.assertTrue(other!=null&&other!=roll,"another pot reused this harvest's roll");
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,new ItemStack(Items.WOODEN_HOE));
        h.assertTrue(g.harvestFind(carrots,GardenerGolemEntity.HOE)==null,"a plain hoe rolled a find");
        h.succeed();
    }
}
