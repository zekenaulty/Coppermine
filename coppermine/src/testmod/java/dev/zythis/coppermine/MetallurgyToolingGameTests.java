package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

/**
 * The refinery as a kiln for players, feeding a four-golem station, station modules, tin and bronze. The Omni-Tool
 * has its own tests ({@link OmniToolGameTests}).
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class MetallurgyToolingGameTests {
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
        h.assertTrue(RefineryMesh.SLOTS==7&&e.meshes.getSlots()==RefineryMesh.SLOTS,"a slot for every weave");
        h.assertTrue(e.meshes.insertItem(RefineryMesh.IRON.ordinal()-1,RefineryMesh.IRON.sample(),false).isEmpty(),"iron mesh refused its slot");
        h.assertTrue(!e.meshes.insertItem(0,RefineryMesh.IRON.sample(),true).isEmpty(),"iron mesh fit the fiber slot");
        var tin=AdvancedWorksGameTests.item("coppermine:tin_ingot");
        h.succeedWhen(()->h.assertTrue(e.table().countItem(tin)>0,"waiting for tin ingots · "+e.status()));
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void bronzeTinAndToolRecipesAreLoaded(GameTestHelper h){
        var l=h.getLevel();var rm=l.getRecipeManager();
        for(var id:new String[]{"mixing/bronze_ingot","pressing/bronze_sheet","sifting/iron_mesh","iron_mesh","toolmaking_module",
                "omni_tool","omni_tool_repair","packing/tin_fines_pile","splashing/tin_fines_pile","smelting/washed_tin_grain_pile"})
            h.assertTrue(rm.byKey(Copperline.id(id)).isPresent(),"recipe missing: "+id);
        var mix=(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?>)rm.byKey(Copperline.id("mixing/bronze_ingot")).get().value();
        h.assertTrue(mix.getRequiredHeat()==com.simibubi.create.content.processing.recipe.HeatCondition.HEATED,"bronze should need heat");
        for(var i:new String[]{"minecraft:copper_ingot","minecraft:iron_ingot","coppermine:bronze_ingot","coppermine:tin_ingot","minecraft:diamond","minecraft:netherite_ingot"})
            h.assertTrue(OmniMaterial.of(AdvancedWorksGameTests.item(i))!=null,"no tool material data for "+i);
        h.assertTrue(OmniMaterial.of(Items.COPPER_INGOT).equals(OmniMaterial.COPPER),"the copper data and the built-in copper core differ: "+OmniMaterial.of(Items.COPPER_INGOT));
        h.succeed();
    }

    // ---------------- golems and tools ----------------

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerWithAHoeHarvestsMoreAndWearsIt(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,t);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        GardenGameTests.sow(crop,new ItemStack(Items.WHEAT_SEEDS));for(int i=0;i<4;i++)crop.boneMeal();
        h.getLevel().setBlockAndUpdate(g.getBlockPos().west(),GardenContent.TREE_POT.get().defaultBlockState());
        var oak=(GardenPotEntity)h.getLevel().getBlockEntity(g.getBlockPos().west());
        GardenGameTests.sow(oak,new ItemStack(Items.OAK_SAPLING));for(int i=0;i<6;i++)oak.boneMeal();
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,new ItemStack(Items.IRON_HOE));
        g.tools.setStackInSlot(GardenerGolemEntity.SHEARS,new ItemStack(Items.SHEARS));
        h.succeedWhen(()->{
            h.assertTrue(g.harvests()>=2,"waiting for both harvests · "+g.status());
            h.assertTrue(t.countItem(Items.WHEAT)>=2,"the hoe should add a wheat: "+t.countItem(Items.WHEAT));
            h.assertTrue(t.countItem(Items.OAK_LEAVES)>=2,"the shears should add leaves: "+t.countItem(Items.OAK_LEAVES));
            h.assertTrue(g.toolUses()==g.harvests()&&g.tools.getStackInSlot(GardenerGolemEntity.SHEARS).getDamageValue()>=1
                &&g.tools.getStackInSlot(GardenerGolemEntity.HOE).getDamageValue()>=1,"tools did not wear: "+g.toolUses());
        });
    }
}
