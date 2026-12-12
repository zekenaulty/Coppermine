package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

/**
 * The refinery as a kiln for players, feeding a four-golem station, station modules, tin and bronze, modular tools,
 * and golems that make, mend and use them.
 */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class MetallurgyToolingGameTests {
    static ItemStack part(String id){return new ItemStack(AdvancedWorksGameTests.item("mycraft:"+id));}
    static ItemStack tool(String head,String binding){return ModularTools.assemble(part(head),part("wooden_tool_handle"),part(binding));}
    /** The first drawer stack of {@code item}, looked at without taking it. */
    static ItemStack peek(ProjectTableEntity t,net.minecraft.world.item.Item item){
        for(int i=0;i<t.drawerSlots();i++){var s=t.drawerPreview(ProjectTableEntity.GRID+i);if(s.is(item))return s;}
        return ItemStack.EMPTY;
    }
    static AdvancedRefineryEntity quietPlant(GameTestHelper h,int rpm){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),rpm);
        e.cobbleEnabled=false;e.deepslateEnabled=false;e.refiningEnabled=false;return e;
    }

    // ---------------- the refinery for players and belts ----------------

    @GameTest(template="test_room",timeoutTicks=600)
    public static void theRefineryKilnFiresThePlayersTrayIntoItsOwnOutput(GameTestHelper h){
        var e=quietPlant(h,256);
        h.assertTrue(e.trayIn.insertItem(0,new ItemStack(Items.COBBLESTONE,3),true).isEmpty()&&e.trayIn.insertItem(0,new ItemStack(Items.STICK),true).getCount()==1,
            "the tray should take what a furnace cooks and nothing else");
        e.trayIn.insertItem(0,new ItemStack(Items.RAW_IRON,16),false);e.trayIn.insertItem(1,new ItemStack(Items.SAND,8),false);
        h.succeedWhen(()->{
            int iron=0,glass=0;for(int i=0;i<AdvancedRefineryEntity.TRAY;i++){var s=e.trayOut.getStackInSlot(i);if(s.is(Items.IRON_INGOT))iron+=s.getCount();if(s.is(Items.GLASS))glass+=s.getCount();}
            h.assertTrue(iron==16&&glass==8,"waiting for the tray: "+iron+" iron, "+glass+" glass · "+e.status()+" · bay "+e.kilnStacks());
            h.assertTrue(e.table().countItem(Items.IRON_INGOT)==0&&e.table().countItem(Items.GLASS)==0,"tray results leaked into the drawer");
            h.assertTrue(!e.canResetMachine(),"a refinery holding tray results must not reset");
        });
    }

    @GameTest(template="test_room",timeoutTicks=100)
    public static void itemsDroppedOnTopOfTheRefineryGoIntoItsDrawer(GameTestHelper h){
        var e=quietPlant(h,64);var l=h.getLevel();var at=e.getBlockPos();
        var drop=new ItemEntity(l,at.getX()+.5,at.getY()+1.05,at.getZ()+.5,new ItemStack(Items.COBBLESTONE,20));
        drop.setPickUpDelay(40);l.addFreshEntity(drop);
        h.succeedWhen(()->{
            h.assertTrue(e.table().countItem(Items.COBBLESTONE)==20&&!drop.isAlive(),"drop not caught: "+e.table().countItem(Items.COBBLESTONE));
            h.assertTrue(e.caughtDrops()>=1,"catch not counted");
        });
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aGolemPassesWhatIsPushedIntoItToItsWorkstation(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        var port=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,g.getBlockPos(),Direction.EAST);
        h.assertTrue(port!=null,"golem has no item port");
        var rest=port.insertItem(0,new ItemStack(Items.COBBLESTONE,32),false);
        h.assertTrue(rest.isEmpty()&&t.countItem(Items.COBBLESTONE)==32,"insert did not reach the drawer: "+rest);
        h.assertTrue(port.extractItem(0,64,false).isEmpty()&&t.countItem(Items.COBBLESTONE)==32,"items came back out through the golem");
        // A golem with nothing in front of it refuses, so a belt does not push into nowhere.
        h.getLevel().setBlockAndUpdate(t.getBlockPos(),Blocks.AIR.defaultBlockState());
        h.assertTrue(port.insertItem(0,new ItemStack(Items.DIRT),false).getCount()==1,"a golem with no workstation took items");
        h.succeed();
    }

    // ---------------- station modules ----------------

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aModuleIsFittedByCrouchUseKeptThroughTheRefineryUpgradeAndReturnedOnReset(GameTestHelper h){
        var l=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var at=t.getBlockPos();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Fitter"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setShiftKeyDown(true);
        var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ToolmakingContent.MODULE.get(),2));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(t.hasModule(StationModule.TOOLMAKING)&&p.getMainHandItem().getCount()==1,"module not fitted");
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(p.getMainHandItem().getCount()==1&&t.modules().size()==1,"a second module of the same kind was taken");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(l.getBlockEntity(at) instanceof AdvancedRefineryEntity r&&r.table().hasModule(StationModule.TOOLMAKING),"the module did not come with the upgrade");
        var r=(AdvancedRefineryEntity)l.getBlockEntity(at);
        h.assertTrue(!r.isFactoryDefault(),"a refinery with a module is not factory default");
        p.getInventory().clearContent();
        r.resetMachine(p);
        h.assertTrue(!r.table().hasModule(StationModule.TOOLMAKING)&&p.getInventory().countItem(ToolmakingContent.MODULE.get())==1,"reset did not return the module");
        h.succeed();
    }

    // ---------------- tin and bronze ----------------

    @GameTest(template="test_room",timeoutTicks=2400)
    public static void theIronMeshSiftsTinThatTheLineTurnsIntoIngots(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),256);e.deepslateEnabled=false;
        h.assertTrue(RefineryMesh.SLOTS==4&&e.meshes.getSlots()==4,"a slot for every weave");
        h.assertTrue(e.meshes.insertItem(RefineryMesh.IRON.ordinal()-1,RefineryMesh.IRON.sample(),false).isEmpty(),"iron mesh refused its slot");
        h.assertTrue(!e.meshes.insertItem(0,RefineryMesh.IRON.sample(),true).isEmpty(),"iron mesh fit the fiber slot");
        var tin=AdvancedWorksGameTests.item("mycraft:tin_ingot");
        h.succeedWhen(()->h.assertTrue(e.table().countItem(tin)>0,"waiting for tin ingots · "+e.status()));
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void bronzeTinAndToolPartRecipesAreLoaded(GameTestHelper h){
        var l=h.getLevel();var rm=l.getRecipeManager();
        for(var id:new String[]{"mixing/bronze_ingot","pressing/bronze_sheet","sifting/iron_mesh","iron_mesh","toolmaking_module",
                "cutting/wooden_tool_handle","cutting/bronze_binding","sequenced_assembly/bronze_pickaxe_head","sequenced_assembly/iron_hoe_head",
                "packing/tin_fines_pile","splashing/tin_fines_pile","smelting/washed_tin_grain_pile"})
            h.assertTrue(rm.byKey(Copperline.id(id)).isPresent(),"recipe missing: "+id);
        var mix=(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?>)rm.byKey(Copperline.id("mixing/bronze_ingot")).get().value();
        h.assertTrue(mix.getRequiredHeat()==com.simibubi.create.content.processing.recipe.HeatCondition.HEATED,"bronze should need heat");
        var heads=WorkshopPlanner.producersFor(l,AdvancedWorksGameTests.item("mycraft:bronze_pickaxe_head"));
        h.assertTrue(heads.stream().anyMatch(p->p.kind()==WorkshopPlanner.Kind.ASSEMBLY),"planner cannot make a head by assembly");
        var picks=WorkshopPlanner.producersFor(l,ToolmakingContent.PICKAXE.get());
        h.assertTrue(picks.stream().filter(p->p.kind()==WorkshopPlanner.Kind.TOOL).count()==4,"expected iron and bronze heads with two bindings: "+picks.size());
        h.succeed();
    }

    // ---------------- modular tools ----------------

    @GameTest(template="test_room",timeoutTicks=20)
    public static void partsMakeAToolWithTheirStatsAndTraits(GameTestHelper h){
        var bronze=tool("bronze_pickaxe_head","bronze_binding");var iron=tool("iron_pickaxe_head","copper_binding");
        h.assertTrue(bronze.is(ToolmakingContent.PICKAXE.get())&&bronze.getMaxDamage()==500&&iron.getMaxDamage()==275,"durability "+bronze.getMaxDamage()+" / "+iron.getMaxDamage());
        h.assertTrue(bronze.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState())&&!bronze.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),"iron tier mining");
        h.assertTrue(!bronze.isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState()),"a pickaxe is not an axe");
        h.assertTrue(iron.getDestroySpeed(Blocks.STONE.defaultBlockState())==6f&&bronze.getDestroySpeed(Blocks.STONE.defaultBlockState())==5.5f,"speeds");
        h.assertTrue(ModularTools.has(bronze,ToolPart.Trait.ENDURING)&&ModularTools.has(iron,ToolPart.Trait.KEEN),"traits");
        h.assertTrue(bronze.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
            &&tc.getKey().equals("item.mycraft.modular_pickaxe.named")&&tc.getArgs()[0] instanceof net.minecraft.network.chat.Component c
            &&c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents mc&&mc.getKey().equals("material.mycraft.bronze"),"name "+bronze.getHoverName());
        h.assertTrue(ModularTools.assemble(part("bronze_binding"),part("wooden_tool_handle"),part("bronze_pickaxe_head")).isEmpty(),"parts in the wrong places made a tool");
        var axe=tool("iron_axe_head","copper_binding");
        h.assertTrue(axe.getItem() instanceof net.minecraft.world.item.AxeItem&&ArtisanGolemEntity.isTool(axe),"a modular axe is an axe");
        h.assertTrue(axe.is(net.minecraft.tags.ItemTags.AXES)&&bronze.is(net.minecraft.tags.ItemTags.PICKAXES),"vanilla tool tags");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void enduringToolsWearAboutHalfAsFast(GameTestHelper h){
        var l=h.getLevel();var bronze=tool("bronze_axe_head","bronze_binding");var iron=tool("iron_axe_head","copper_binding");
        for(int i=0;i<200;i++){bronze=ModularTools.wear(bronze,l,1);iron=ModularTools.wear(iron,l,1);}
        h.assertTrue(iron.getDamageValue()==200,"iron wears one per use: "+iron.getDamageValue());
        h.assertTrue(bronze.getDamageValue()>=60&&bronze.getDamageValue()<=140,"bronze should wear about half: "+bronze.getDamageValue());
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void theToolmakingBenchAssemblesSwapsPartsAndRepairs(GameTestHelper h){
        var l=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Smith"));p.setPos(t.getBlockPos().getX()+.5,t.getBlockPos().getY(),t.getBlockPos().getZ()+1.5);
        var m=new ToolmakingMenu(1,p.getInventory(),t);
        m.getSlot(ToolmakingMenu.HEAD).set(part("iron_pickaxe_head"));m.getSlot(ToolmakingMenu.HANDLE).set(part("wooden_tool_handle"));m.getSlot(ToolmakingMenu.BINDING).set(part("copper_binding"));
        h.assertTrue(m.preview().is(ToolmakingContent.PICKAXE.get()),"no tool previewed: "+m.preview());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(p.getInventory().countItem(ToolmakingContent.PICKAXE.get())==1,"tool not taken");
        for(int i=ToolmakingMenu.HEAD;i<=ToolmakingMenu.BINDING;i++)h.assertTrue(m.getSlot(i).getItem().isEmpty(),"part "+i+" not spent");
        // Swap the binding of a worn tool and mend it with its metal: the old binding comes back, the wear goes.
        ItemStack worn=ItemStack.EMPTY;
        for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(ToolmakingContent.PICKAXE.get())){worn=p.getInventory().removeItem(i,1);break;}
        worn.setDamageValue(200);
        m.getSlot(ToolmakingMenu.TOOL).set(worn);m.getSlot(ToolmakingMenu.BINDING).set(part("bronze_binding"));m.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,10));
        var out=m.preview();int units=ModularTools.repairUnits(ModularTools.modify(worn,part("bronze_binding")));
        h.assertTrue(ModularTools.parts(out).binding()==AdvancedWorksGameTests.item("mycraft:bronze_binding")&&out.getDamageValue()==0&&out.getMaxDamage()==313,"modified "+out+" damage "+out.getDamageValue()+"/"+out.getMaxDamage());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==10-units&&units==3,"repair used "+(10-m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount())+" ingots, expected "+units);
        h.assertTrue(p.getInventory().countItem(AdvancedWorksGameTests.item("mycraft:copper_binding"))==1,"the old binding did not come back");
        // Names and enchantments are the tool's own: they stay through every change.
        var named=tool("bronze_hoe_head","copper_binding");named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Old Faithful"));
        h.assertTrue(ModularTools.modify(named,part("bronze_binding")).getHoverName().getString().equals("Old Faithful"),"the tool lost its name");
        h.assertTrue(ModularTools.modify(named,part("bronze_pickaxe_head")).isEmpty(),"a pickaxe head fit a hoe");
        m.removed(p);
        h.succeed();
    }

    // ---------------- golems that make, mend and use tools ----------------

    @GameTest(template="test_room",timeoutTicks=600)
    public static void anArtisanAssemblesAToolOnlyAtAStationWithTheModule(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        put(t,"mycraft:bronze_pickaxe_head",1);put(t,"mycraft:wooden_tool_handle",1);put(t,"mycraft:bronze_binding",1);put(t,"mycraft:copper_binding",1);
        var want=tool("bronze_pickaxe_head","bronze_binding");
        g.select(want,null);
        h.assertTrue(g.mode()==ArtisanGolemEntity.Mode.TOOLING,"a tool target should choose Tooling mode: "+g.mode());
        h.runAfterDelay(40,()->{
            h.assertTrue(t.countItem(ToolmakingContent.PICKAXE.get())==0&&g.status().contains("Toolmaking Module"),"made a tool with no module · "+g.status());
            t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
            h.succeedWhen(()->{
                h.assertTrue(t.countItem(ToolmakingContent.PICKAXE.get())==1,"waiting for the pickaxe · "+g.status());
                var made=peek(t,ToolmakingContent.PICKAXE.get());
                h.assertTrue(ItemStack.isSameItemSameComponents(made,want),"made the wrong tool: "+ModularTools.parts(made));
                h.assertTrue(t.countItem(AdvancedWorksGameTests.item("mycraft:copper_binding"))==1,"the other binding was used");
            });
        });
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void anArtisanMakesAMissingHeadBySequencedAssemblyFirst(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        put(t,"mycraft:bronze_sheet",1);put(t,"mycraft:bronze_ingot",2);put(t,"mycraft:wooden_tool_handle",1);put(t,"mycraft:bronze_binding",1);
        g.select(tool("bronze_pickaxe_head","bronze_binding"),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(ToolmakingContent.PICKAXE.get())==1,"waiting · "+g.status()+" · sub-crafts "+g.subCrafts());
            h.assertTrue(t.countItem(AdvancedWorksGameTests.item("mycraft:bronze_sheet"))==0&&t.countItem(AdvancedWorksGameTests.item("mycraft:bronze_ingot"))==0,"head inputs not spent");
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void anArtisanInToolingModeMendsWornToolsWithTheirMetal(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        while(g.mode()!=ArtisanGolemEntity.Mode.TOOLING)g.nextMode();
        var worn=tool("iron_pickaxe_head","copper_binding");worn.setDamageValue(200); // 275 max: three ingots
        t.depositDrawer(-1,worn,false);put(t,"minecraft:iron_ingot",5);
        h.succeedWhen(()->{
            var back=peek(t,ToolmakingContent.PICKAXE.get());
            h.assertTrue(!back.isEmpty()&&back.getDamageValue()==0,"waiting for the repair · "+g.status()+" · "+back.getDamageValue());
            h.assertTrue(t.countItem(Items.IRON_INGOT)==2&&g.repairs()==1,"repair cost "+(5-t.countItem(Items.IRON_INGOT))+" ingots, repairs "+g.repairs());
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerWithAHoeHarvestsMoreAndWearsIt(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,t);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        GardenGameTests.sow(crop,new ItemStack(Items.WHEAT_SEEDS));for(int i=0;i<4;i++)crop.boneMeal();
        h.getLevel().setBlockAndUpdate(g.getBlockPos().west(),GardenContent.TREE_POT.get().defaultBlockState());
        var oak=(GardenPotEntity)h.getLevel().getBlockEntity(g.getBlockPos().west());
        GardenGameTests.sow(oak,new ItemStack(Items.OAK_SAPLING));for(int i=0;i<6;i++)oak.boneMeal();
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,tool("bronze_hoe_head","copper_binding"));
        g.tools.setStackInSlot(GardenerGolemEntity.SHEARS,new ItemStack(Items.SHEARS));
        h.succeedWhen(()->{
            h.assertTrue(g.harvests()>=2,"waiting for both harvests · "+g.status());
            h.assertTrue(t.countItem(Items.WHEAT)>=2,"the hoe should add a wheat: "+t.countItem(Items.WHEAT));
            h.assertTrue(t.countItem(Items.OAK_LEAVES)>=2,"the shears should add leaves: "+t.countItem(Items.OAK_LEAVES));
            h.assertTrue(g.toolUses()==g.harvests()&&g.tools.getStackInSlot(GardenerGolemEntity.SHEARS).getDamageValue()>=1,"tools did not wear: "+g.toolUses());
        });
    }
}
