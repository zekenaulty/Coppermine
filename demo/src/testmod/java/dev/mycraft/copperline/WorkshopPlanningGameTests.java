package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;
import static dev.mycraft.copperline.AdvancedWorksGameTests.item;
import static dev.mycraft.copperline.AdvancedWorksGameTests.put;

/** In-place refinery upgrades and golems that make their own missing parts. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class WorkshopPlanningGameTests {
    static ProjectTableEntity table(GameTestHelper h,BlockPos rel){
        var at=h.absolutePos(rel);h.getLevel().setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());
        return (ProjectTableEntity)h.getLevel().getBlockEntity(at);
    }

    // ---------------- in-place upgrade ----------------

    @GameTest(template="test_room",timeoutTicks=40)
    public static void crouchUsingARefineryOnATableKeepsItsStockAndResetsItsSettings(GameTestHelper h){
        var l=h.getLevel();var t=table(h,new BlockPos(3,2,3));var at=t.getBlockPos();
        h.assertTrue(t.installDrawer(false),"could not fit a barrel drawer");
        put(t,"minecraft:cobblestone",64);for(int i=0;i<9;i++)put(t,"minecraft:cobblestone",64);put(t,"minecraft:iron_ingot",20);
        t.setItem(0,new ItemStack(Items.OAK_PLANKS,3));t.setPinned(true);
        int cobble=t.countItem(Items.COBBLESTONE),slots=t.drawerSlots();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Upgrader"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false));
        h.assertTrue(l.getBlockEntity(at) instanceof AdvancedRefineryEntity,"table was not converted in place");
        var r=(AdvancedRefineryEntity)l.getBlockEntity(at);var shared=r.table();
        h.assertTrue(shared.countItem(Items.COBBLESTONE)==cobble&&shared.countItem(Items.IRON_INGOT)==20&&shared.countItem(Items.OAK_PLANKS)==3,"stock did not move");
        h.assertTrue(shared.drawerSlots()==slots,"fitted barrel drawer did not move: "+shared.drawerSlots());
        h.assertTrue(!shared.isPinned(),"settings were not reset");
        h.assertTrue(p.getInventory().countItem(AdvancedWorksContent.REFINERY_ITEM.get())==0&&p.getInventory().countItem(ProjectTableContent.BLOCK.get().asItem())==1,"refinery not spent or empty table not returned");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aPackedRefineryCannotUpgradeAndOtherBlocksAreIgnored(GameTestHelper h){
        var l=h.getLevel();var t=table(h,new BlockPos(3,2,3));var at=t.getBlockPos();put(t,"minecraft:dirt",5);
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Upgrader"));
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setShiftKeyDown(true);
        var packed=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());packed.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(new net.minecraft.nbt.CompoundTag()));
        p.setItemInHand(InteractionHand.MAIN_HAND,packed);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false));
        h.assertTrue(l.getBlockEntity(at)==t&&t.countItem(Items.DIRT)==5&&!p.getMainHandItem().isEmpty(),"a packed refinery replaced a stocked table");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void fabricatingFromAPackedTableAndKilnCarriesTheirItems(GameTestHelper h){
        var l=h.getLevel();var regs=l.registryAccess();
        var t=table(h,new BlockPos(2,2,2));put(t,"minecraft:iron_ingot",40);t.setItem(4,new ItemStack(Items.STICK,2));t.setPinned(true);
        var packedTable=new ItemStack(ProjectTableContent.BLOCK.get());t.saveToItem(packedTable,regs);
        var kat=h.absolutePos(new BlockPos(5,2,2));l.setBlockAndUpdate(kat,IntegrationContent.KILN.get().defaultBlockState());
        var kiln=(IntegratedKilnEntity)l.getBlockEntity(kat);kiln.setItem(IntegratedKilnEntity.baySlot(0,0),new ItemStack(Items.SAND,30));
        var packedKiln=new ItemStack(IntegrationContent.KILN.get());kiln.saveToItem(packedKiln,regs);
        var plan=(IntegrationPlan)l.getRecipeManager().byKey(Copperline.id("integration/advanced_refinery")).orElseThrow().value();
        var items=new ArrayList<ItemStack>();
        for(var in:plan.getIngredients()){
            if(in.isEmpty()){items.add(ItemStack.EMPTY);continue;}
            var s=in.getItems()[0].copy();
            if(s.is(ProjectTableContent.BLOCK.get().asItem()))s=packedTable;else if(s.is(IntegrationContent.KILN.get().asItem()))s=packedKiln;
            items.add(s);
        }
        var input=CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),items);
        h.assertTrue(plan.matches(input,l)&&plan.blockers(Integer.MAX_VALUE,input,regs)==0,"packed table and kiln should be carried, not refused");
        var made=plan.assemble(input,regs);
        var rat=h.absolutePos(new BlockPos(5,2,5));
        l.setBlockAndUpdate(rat,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var r=(AdvancedRefineryEntity)l.getBlockEntity(rat);r.applyComponentsFromItemStack(made);
        var shared=r.table();
        h.assertTrue(shared.countItem(Items.IRON_INGOT)==40&&shared.countItem(Items.STICK)==2&&shared.countItem(Items.SAND)==30,"items were not combined into the new drawer");
        h.assertTrue(!shared.isPinned(),"table settings were carried");
        // A packed washing chamber holds fluid, which a drawer cannot take: still refused.
        var withFluid=new ArrayList<>(items);
        for(int i=0;i<withFluid.size();i++)if(withFluid.get(i).is(FanModuleContent.WASHING_CHAMBER.get().asItem())){
            var s=withFluid.get(i).copy();s.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(new net.minecraft.nbt.CompoundTag()));withFluid.set(i,s);
        }
        var blocked=CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),withFluid);
        h.assertTrue((plan.blockers(Integer.MAX_VALUE,blocked,regs)&IntegrationPlan.STORED_CONTENTS)!=0,"a packed chamber's contents could be lost");
        h.succeed();
    }

    // ---------------- golems make their own parts ----------------

    @GameTest(template="test_room",timeoutTicks=400)
    public static void mixerCraftsATableRecipeAndMakesItsPlanksFromLogs(GameTestHelper h){
        var t=table(h,new BlockPos(3,2,3));var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);
        put(t,"minecraft:oak_log",1);put(t,"minecraft:cobblestone",4);put(t,"minecraft:iron_ingot",1);put(t,"minecraft:redstone",1);
        g.select(new ItemStack(Items.PISTON),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.PISTON)==1,"waiting for a piston · "+g.status());
            h.assertTrue(t.countItem(Items.OAK_LOG)==0&&t.countItem(Items.OAK_PLANKS)==1&&t.countItem(Items.COBBLESTONE)==0,"wrong material balance");
            h.assertTrue(g.subCrafts()==1,"expected exactly one sub-craft (planks), got "+g.subCrafts());
        });
    }

    @GameTest(template="test_room",timeoutTicks=500)
    public static void aSubCraftNeverEatsAPartTheOrderIsCountingOn(GameTestHelper h){
        var t=table(h,new BlockPos(3,2,3));var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);
        // Tripwire hook: iron ingot, stick, planks. Two planks could become sticks, but then the hook has no plank.
        put(t,"minecraft:iron_ingot",1);put(t,"minecraft:oak_planks",2);
        g.select(new ItemStack(Items.TRIPWIRE_HOOK),null);
        h.startSequence().thenIdle(120)
        .thenExecute(()->{
            h.assertTrue(t.countItem(Items.OAK_PLANKS)==2&&t.countItem(Items.STICK)==0&&g.subCrafts()==0,"golem traded away the order's own plank · "+g.status());
            put(t,"minecraft:oak_log",1); // now planks, then sticks, then the hook
        })
        .thenWaitUntil(()->h.assertTrue(t.countItem(Items.TRIPWIRE_HOOK)==2,"waiting for hooks · "+g.status()))
        .thenExecute(()->h.assertTrue(t.countItem(Items.IRON_INGOT)==0&&t.countItem(Items.OAK_LOG)==0,"wrong material balance"))
        .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=2400)
    public static void aDiamondPressMakesAndFiresItsOwnCarbonPellets(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),256);plant.cobbleEnabled=plant.deepslateEnabled=false;var t=plant.table();
        var l=h.getLevel();var below=t.getBlockPos().below();
        l.setBlockAndUpdate(below,AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING));
        BlazeBurnerBlock.tryInsert(l.getBlockState(below),l,below,new ItemStack(Items.LAVA_BUCKET),false,false,false);
        var press=AdvancedWorksGameTests.golem(h,t,false,Direction.NORTH);
        put(t,"mycraft:coal_dust",64);put(t,"minecraft:flint",8);put(t,"minecraft:quartz",1);
        press.select(new ItemStack(Items.DIAMOND),null);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.DIAMOND)==1,"waiting for a diamond · "+press.status()+" · pellets "+t.countItem(item("mycraft:carbon_pellet"))+" fired "+t.countItem(item("mycraft:fired_carbon_pellet")));
            h.assertTrue(t.countItem(item("mycraft:coal_dust"))==0&&t.countItem(Items.FLINT)==0&&t.countItem(Items.QUARTZ)==0,"wrong material balance");
            h.assertTrue(press.subCrafts()==8,"expected eight pellet sub-crafts, got "+press.subCrafts());
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void ingotBlockNuggetLoopsNeverPingPongOrLoseIron(GameTestHelper h){
        // An anvil needs three iron blocks and four ingots; the stock can never finish it. The planner may
        // change form once, but must settle, never cycle block -> ingots -> block, and never lose iron.
        var t=table(h,new BlockPos(3,2,3));var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);
        put(t,"minecraft:iron_block",1);put(t,"minecraft:iron_nugget",3);
        g.select(new ItemStack(Items.ANVIL),null);
        long[] settledAt={-1};
        h.startSequence().thenIdle(150).thenExecute(()->settledAt[0]=g.subCrafts()).thenIdle(150).thenExecute(()->{
            int iron=t.countItem(Items.IRON_BLOCK)*81+t.countItem(Items.IRON_INGOT)*9+t.countItem(Items.IRON_NUGGET);
            h.assertTrue(iron==84,"iron was created or lost: "+iron);
            h.assertTrue(g.subCrafts()<=1&&g.subCrafts()==settledAt[0],"planner kept converting iron: "+g.subCrafts()+" sub-crafts");
            h.assertTrue(t.countItem(Items.ANVIL)==0,"made an anvil from nothing");
            long start=System.nanoTime();
            for(int i=0;i<50;i++)WorkshopPlanner.plan(h.getLevel(),t,java.util.List.of(net.minecraft.world.item.crafting.Ingredient.of(Items.ANVIL)),
                new WorkshopPlanner.Abilities(){public boolean runs(net.minecraft.world.item.crafting.RecipeHolder<?> r){return false;}public boolean fires(){return false;}});
            long ms=(System.nanoTime()-start)/1_000_000;
            h.assertTrue(ms<2000,"50 plans took "+ms+" ms");
        }).thenSucceed();
    }
}
