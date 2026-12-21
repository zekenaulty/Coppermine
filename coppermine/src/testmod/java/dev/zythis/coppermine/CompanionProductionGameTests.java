package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.List;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class CompanionProductionGameTests {
    private record Crew(CompanionGolem golem,ServerPlayer owner,CompanionWorkshop kit){}
    private static Crew crew(GameTestHelper h){
        var pos=h.absolutePos(new BlockPos(3,2,3));var owner=IntegratedKilnGameTests.actor(h,pos);
        var golem=CompanionContent.TYPE.get().create(h.getLevel());golem.moveTo(pos,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var kit=golem.workshop();var spring=new ItemStack(EquipmentContent.CELL_MATRIX.get());
        DriveBattery.set(spring,DriveBattery.capacity(spring));kit.fit(spring,false);
        return new Crew(golem,owner,kit);
    }
    private static void run(GameTestHelper h, CompanionWorkshop kit, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            kit.tick(h.getLevel());
            kit.golem().tickCount++;
        }
    }
    private static void planks(Crew c){c.kit.production.configure(ProductionSettings.NEW_ORDER);c.kit.production.select(c.owner,new ItemStack(Items.OAK_PLANKS),ResourceLocation.withDefaultNamespace("oak_planks"));}

    @GameTest(template="test_room")
    public static void payingOneLogPreservesFiveStacksInCargo(GameTestHelper h) {
        var c = crew(h);
        for (int slot = 0; slot < 5; slot++) c.kit.cargo.setStackInSlot(slot, new ItemStack(Items.OAK_LOG, 64));
        planks(c);
        run(h, c.kit, 150);
        int logs = 0;
        for (int slot = 0; slot < c.kit.cargoSlots(); slot++) {
            var stack = c.kit.cargo.getStackInSlot(slot);
            if (stack.is(Items.OAK_LOG)) logs += stack.getCount();
        }
        h.assertTrue(logs == 319 && c.kit.production.physical() == 4, "Paying one log left " + logs + " logs");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void automaticStickOrderFindsBambooBeforeDepletion(GameTestHelper h) {
        var c = crew(h);
        c.kit.stow(new ItemStack(Items.BAMBOO, 2), false);
        var production = c.kit.production;
        production.select(c.owner, new ItemStack(Items.STICK), ResourceLocation.withDefaultNamespace("stick"));
        production.tick(h.getLevel());
        h.assertTrue(!production.paid() && c.kit.stock().view().countItem(Items.BAMBOO) == 2,
                "Pinned plank recipe switched to bamboo");
        production.configure(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED, 1));
        production.select(c.owner, new ItemStack(Items.STICK), null);
        production.tick(h.getLevel());
        h.assertTrue(production.paid() && c.kit.stock().view().countItem(Items.BAMBOO) == 0, production.status());
        run(h, c.kit, 150);
        h.assertTrue(c.kit.stock().view().countItem(Items.STICK) == 1, "Bamboo payment did not deliver a stick");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void coldCompanionPressWaitsForCarbonInsteadOfUnpackingDiamondStock(GameTestHelper h) {
        var c = crew(h);
        c.owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        c.kit.fit(new ItemStack(ProcessGolemContent.PRESS_ITEM.get()), false);
        c.kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), false);
        c.kit.stow(new ItemStack(Items.DIAMOND_BLOCK), false);
        c.kit.production.configure(ProductionSettings.NEW_ORDER);
        c.kit.production.select(c.owner, new ItemStack(Items.DIAMOND), null);
        c.kit.tick(h.getLevel());
        h.assertTrue(!c.kit.production.paid() && c.kit.stock().view().countItem(Items.DIAMOND_BLOCK) == 1,
                "Cold press unpacked the diamond block");
        h.assertTrue(!MiningProof.diamond(c.owner), "a cold press granted diamond credit");
        c.kit.fit(new ItemStack(SolarThermalContent.MASTER_HEARTH.get()), false);
        c.kit.stow(new ItemStack(AdvancedWorksGameTests.item("coppermine:fired_carbon_pellet"), 8), false);
        c.kit.stow(new ItemStack(Items.QUARTZ), false);
        run(h, c.kit, 300);
        h.assertTrue(c.kit.production.physical() == 1 && c.kit.stock().view().countItem(Items.DIAMOND_BLOCK) == 1,
                "Heated press did not deliver its carbon-route diamond: " + c.kit.production.status());
        h.assertTrue(MiningProof.diamond(c.owner) && !MiningProof.carbon(c.owner),
                "paid press delivery failed to credit its maker or credited supplied pellets");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void waitingForHeatPreservesChargeAndRawGold(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(ArtisanGolemContent.ITEM.get()), false);
        c.kit.stow(new ItemStack(Items.RAW_GOLD), false);
        c.kit.production.select(c.owner, new ItemStack(Items.GOLD_INGOT),
                ResourceLocation.withDefaultNamespace("gold_ingot_from_smelting_raw_gold"));
        int before = DriveBattery.charge(c.kit.battery());
        run(h, c.kit, 40);
        h.assertTrue(!c.kit.production.paid() && DriveBattery.charge(c.kit.battery()) == before
                && c.kit.stock().view().countItem(Items.RAW_GOLD) == 1, c.kit.production.status());
        c.kit.stow(new ItemStack(Items.COAL), false);
        c.kit.tick(h.getLevel());
        h.assertTrue(c.kit.production.paid() && DriveBattery.charge(c.kit.battery()) == before - 2,
                "A successful smelt must pay once");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void companionDefaultsToContinuousAndResumesWhenSuppliesArrive(GameTestHelper h){
        var c=crew(h);h.assertTrue(c.kit.production.settings().policy()==ProductionPolicy.CONTINUOUS,"companion did not default to always working");
        c.kit.fit(new ItemStack(ArtisanGolemContent.ITEM.get()),false);c.kit.fit(OmniToolGameTests.fresh(),false);
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LOG));
        c.kit.production.select(c.owner,new ItemStack(Items.OAK_PLANKS),null);run(h,c.kit,150);
        h.assertTrue(c.kit.production.physical()==4&&!c.kit.production.target().isEmpty(),"continuous companion cleared its recipe at depletion");
        c.kit.stow(new ItemStack(Items.OAK_LOG),false);run(h,c.kit,150);
        h.assertTrue(c.kit.production.physical()==8&&!c.kit.production.target().isEmpty(),"continuous companion failed to resume with fresh supplies");
        var restored=crew(h);restored.kit.load(c.kit.save());h.assertTrue(restored.kit.production.settings().policy()==ProductionPolicy.CONTINUOUS,"packing changed the continuous default");h.succeed();
    }

    @GameTest(template="test_room")
    public static void countedCraftIgnoresExistingStockAndStopsAtWholeRecipeYield(GameTestHelper h){
        var c=crew(h);c.kit.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LOG,6));c.kit.cargo.setStackInSlot(1,new ItemStack(Items.OAK_PLANKS,31));
        planks(c);c.kit.production.configure(new ProductionSettings(ProductionPolicy.CRAFT_COUNT,5));
        run(h,c.kit,350);
        h.assertTrue(c.kit.production.physical()==39&&c.kit.stock().view().countItem(Items.OAK_LOG)==4
                &&c.kit.production.remaining()==0,"counted craft used stock totals or overran: "+c.kit.production.status());
        long xp=c.kit.skills.experience(GolemSkills.Discipline.CRAFTING);run(h,c.kit,100);
        h.assertTrue(c.kit.skills.experience(GolemSkills.Discipline.CRAFTING)==xp,"completed order kept working");h.succeed();
    }

    @GameTest(template="test_room")
    public static void stockResumesAfterWithdrawalAndDepletionClearsItsRecipe(GameTestHelper h){
        var c=crew(h);c.kit.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LOG,4));planks(c);
        c.kit.production.configure(new ProductionSettings(ProductionPolicy.KEEP_STOCK,7));run(h,c.kit,250);
        h.assertTrue(c.kit.production.physical()==8,"stock did not stop after two whole crafts");
        var needs=java.util.Collections.nCopies(5,Ingredient.of(Items.OAK_PLANKS));
        h.assertTrue(c.kit.stock().transform(needs,List.of(),false),"could not withdraw stock");run(h,c.kit,150);
        h.assertTrue(c.kit.production.physical()==7&&c.kit.stock().view().countItem(Items.OAK_LOG)==1,"stock did not replenish once");
        c.kit.production.configure(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED,1));run(h,c.kit,200);
        h.assertTrue(c.kit.production.target().isEmpty()&&c.kit.stock().view().countItem(Items.OAK_PLANKS)==11,"depleted job kept its recipe");h.succeed();
    }

    @GameTest(template="test_room")
    public static void paidOutputAndAllFiveProfessionSocketsSurvivePacking(GameTestHelper h){
        var c=crew(h);
        for(var item:List.of(ArtisanGolemContent.ITEM.get(),GolemContent.ASSEMBLY_GOLEM_ITEM.get(),ProcessGolemContent.MIXER_ITEM.get(),ProcessGolemContent.PRESS_ITEM.get(),GardenContent.GARDENER_ITEM.get()))
            h.assertTrue(c.kit.fit(new ItemStack(item),false)==1,"missing profession fitting");
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LOG,2));planks(c);c.kit.tick(h.getLevel());
        h.assertTrue(c.kit.production.paid(),"batch did not pay");
        var restored=crew(h);restored.kit.load(c.kit.save());run(h,restored.kit,200);
        h.assertTrue(restored.kit.production.physical()==4&&restored.kit.stock().view().countItem(Items.OAK_LOG)==1
                &&restored.kit.production.remaining()==0,"packing lost or duplicated the paid batch");
        for(int slot=0;slot<5;slot++)h.assertTrue(restored.kit.hasProfession(slot),"packing lost profession "+slot);
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void fullCargoRetainsPaidGoodsAndRecipeChangesKeepTheNewCount(GameTestHelper h){
        var c=crew(h);c.kit.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LOG,2));planks(c);c.kit.tick(h.getLevel());
        for(int slot=1;slot<c.kit.cargoSlots();slot++){
            var book=new ItemStack(Items.BOOK,64);book.set(DataComponents.CUSTOM_NAME,Component.literal("Occupied "+slot));c.kit.cargo.setStackInSlot(slot,book);
        }
        run(h,c.kit,150);h.assertTrue(c.kit.production.paid()&&c.kit.production.outputBlocked()&&c.kit.production.pending()==4&&c.kit.production.remaining()==1,"full cargo lost or completed a paid batch");
        var restored=crew(h);restored.kit.load(c.kit.save());restored.kit.cargo.setStackInSlot(1,ItemStack.EMPTY);restored.kit.cargo.setStackInSlot(2,ItemStack.EMPTY);
        restored.kit.production.configure(ProductionSettings.NEW_ORDER);restored.kit.production.select(restored.owner,new ItemStack(Items.STICK),ResourceLocation.withDefaultNamespace("stick"));run(h,restored.kit,250);
        h.assertTrue(restored.kit.stock().view().countItem(Items.OAK_PLANKS)==2&&restored.kit.production.physical()==4
                &&restored.kit.production.remaining()==0,"an old paid batch consumed the new recipe's count: "+restored.kit.production.status());h.succeed();
    }

    @GameTest(template="test_room")
    public static void assemblyKeepsTheOtherHalfBucketForItsNextWorkpiece(GameTestHelper h){
        var c=crew(h);var sheet=new ItemStack(AdvancedWorksGameTests.item("create:sturdy_sheet"));
        c.kit.fit(new ItemStack(GolemContent.ASSEMBLY_GOLEM_ITEM.get()),false);
        c.kit.cargo.setStackInSlot(0,new ItemStack(AdvancedWorksGameTests.item("create:powdered_obsidian"),2));
        c.kit.cargo.setStackInSlot(1,new ItemStack(Items.LAVA_BUCKET));
        c.kit.production.select(c.owner,sheet,SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(),sheet.getItem()).getFirst().id());
        c.kit.production.configure(new ProductionSettings(ProductionPolicy.CRAFT_COUNT,2));run(h,c.kit,1400);
        h.assertTrue(c.kit.production.physical()==2&&c.kit.stock().view().countItem(Items.BUCKET)==1
                &&c.kit.stock().view().countItem(Items.LAVA_BUCKET)==0,"the second assembly lost its saved half bucket: "+c.kit.production.status());h.succeed();
    }

    @GameTest(template="test_room")
    public static void internalBasinProcessesOtherNativeFluidsAndKeepsItsRemainder(GameTestHelper h){
        var c=crew(h);c.kit.production.configure(ProductionSettings.NEW_ORDER);c.kit.fit(new ItemStack(ArtisanGolemContent.ITEM.get()),false);
        var honey=net.minecraft.core.registries.BuiltInRegistries.FLUID.get(ResourceLocation.parse("create:honey"));
        c.kit.basin.fill(new FluidStack(honey,1000),FluidAction.EXECUTE);
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.APPLE,2));
        c.kit.production.select(c.owner,new ItemStack(AdvancedWorksGameTests.item("create:honeyed_apple")),ResourceLocation.parse("create:filling/honeyed_apple"));
        run(h,c.kit,250);
        h.assertTrue(c.kit.production.physical()==1&&c.kit.basin.getFluidAmount()==750&&c.kit.stock().view().countItem(Items.APPLE)==1,"native fluid processing failed: "+c.kit.production.status());
        var saved=c.kit.save();var restored=crew(h);restored.kit.load(saved);
        h.assertTrue(restored.kit.basin.getFluidAmount()==750,"packing lost the onboard fluid remainder");
        restored.kit.cargo.setStackInSlot(0,new ItemStack(Items.APPLE,10));restored.kit.production.configure(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED,1));run(h,restored.kit,400);
        h.assertTrue(restored.kit.production.target().isEmpty()&&restored.kit.basin.getFluidAmount()==0,"fluid depletion did not clear its order");h.succeed();
    }

    @GameTest(template="test_room")
    public static void pressRequiresItsSocketAndSmeltingUsesTheHeatBank(GameTestHelper h){
        var c=crew(h);c.kit.production.configure(ProductionSettings.NEW_ORDER);var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,4));c.kit.production.select(c.owner,sheet,null);run(h,c.kit,100);
        h.assertTrue(c.kit.stock().view().countItem(Items.IRON_INGOT)==4,"unfitted press spent iron");
        c.kit.fit(new ItemStack(ProcessGolemContent.PRESS_ITEM.get()),false);run(h,c.kit,250);
        h.assertTrue(c.kit.production.physical()==1&&c.kit.stock().view().countItem(Items.IRON_INGOT)==3,"press did not craft exactly one");
        c.kit.fit(new ItemStack(ArtisanGolemContent.ITEM.get()),false);c.kit.cargo.setStackInSlot(4,new ItemStack(Items.RAW_GOLD,2));
        c.kit.production.select(c.owner,new ItemStack(Items.GOLD_INGOT),ResourceLocation.withDefaultNamespace("gold_ingot_from_smelting_raw_gold"));run(h,c.kit,25);
        h.assertTrue(!c.kit.production.paid(),"smelt started with no heat");
        c.kit.cargo.setStackInSlot(5,new ItemStack(Items.COAL));run(h,c.kit,300);
        h.assertTrue(c.kit.production.physical()==1&&c.kit.stock().view().countItem(Items.RAW_GOLD)==1&&c.kit.heat()>0,"smelting ignored its heat or count: "+c.kit.production.status());h.succeed();
    }

    @GameTest(template="test_room")
    public static void assemblySocketRunsTheLiveTrackRecipe(GameTestHelper h){
        var c=crew(h);c.kit.production.configure(ProductionSettings.NEW_ORDER);var track=new ItemStack(AdvancedWorksGameTests.item("create:track"));
        c.kit.fit(new ItemStack(GolemContent.ASSEMBLY_GOLEM_ITEM.get()),false);
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.SMOOTH_STONE_SLAB));c.kit.cargo.setStackInSlot(1,new ItemStack(Items.IRON_NUGGET,2));
        var recipe=SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(),track.getItem()).getFirst();
        c.kit.production.select(c.owner,track,recipe.id());run(h,c.kit,1000);
        h.assertTrue(c.kit.production.physical()>0&&c.kit.stock().view().countItem(Items.IRON_NUGGET)==0
                &&c.kit.production.remaining()==0,"assembly socket failed: "+c.kit.production.status());h.succeed();
    }

    @GameTest(template="test_room")
    public static void companionProductionRespectsDrawerReservesAndNamedCargo(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        var log = new ItemStack(Items.OAK_LOG);
        var named = log.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Leave me here"));
        c.kit.cargo.setStackInSlot(7, named);
        c.kit.table().depositDrawer(-1, log.copyWithCount(64), false);
        c.kit.table().setReserveStacks(log, 1);
        planks(c);
        run(h, c.kit, 20);
        h.assertTrue(!c.kit.production.paid() && c.kit.stock().view().countAvailableIngredient(Ingredient.of(log)) == 0,
                "The planner offered named cargo or protected reserves");
        c.kit.cargo.setStackInSlot(4, log);
        run(h, c.kit, 120);
        h.assertTrue(c.kit.table().countItem(Items.OAK_LOG) == 64 && c.kit.table().countItem(Items.OAK_PLANKS) == 4
                && c.kit.cargo.getStackInSlot(4).isEmpty() && ItemStack.matches(c.kit.cargo.getStackInSlot(7), named),
                "Crafting spent a protected log or moved unrelated cargo");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void companionFuelBurnsOnlyOnDemandAndNeverPaysTwice(GameTestHelper h) {
        var c = crew(h);
        c.kit.stow(new ItemStack(Items.COAL), false);
        run(h, c.kit, 40);
        h.assertTrue(c.kit.heat() == 0 && c.kit.canSpendHeat(100), "Idle companion burned a Cobbleforge find");
        h.assertTrue(!c.kit.process(List.of(Ingredient.of(Items.COAL)), List.of(), 100, false)
                && c.kit.stock().view().countItem(Items.COAL) == 1 && c.kit.heat() == 0, "One coal paid twice");
        h.assertTrue(c.kit.spendHeat(100) && c.kit.heat() > 0 && c.kit.stock().view().countItem(Items.COAL) == 0,
                "First successful action failed to draw one fuel");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void companionAssemblyDrawsOnlyExcessFromSharedRefineryTanks(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), false);
        c.kit.fit(new ItemStack(GolemContent.ASSEMBLY_GOLEM_ITEM.get()), false);
        c.kit.fit(new ItemStack(ToolmakingContent.MODULE.get()), false);
        h.assertTrue(c.kit.fit(AllBlocks.FLUID_TANK.asStack(), false) == 1, "Failed to fit a shared fluid tank");
        var pool = c.kit.table().fluidPool();
        pool.fill(new FluidStack(Fluids.LAVA, AdvancedRefineryEntity.OPERATING), FluidAction.EXECUTE);
        var sheet = new ItemStack(AdvancedWorksGameTests.item("create:sturdy_sheet"));
        var powder = AdvancedWorksGameTests.item("create:powdered_obsidian");
        c.kit.stow(new ItemStack(powder), false);
        c.kit.production.configure(ProductionSettings.NEW_ORDER);
        c.kit.production.select(c.owner, sheet, SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(), sheet.getItem()).getFirst().id());
        run(h, c.kit, 20);
        h.assertTrue(!c.kit.production.paid() && c.kit.table().countItem(powder) == 1,
                "Companion stole the refinery's operating charge");
        pool.fill(new FluidStack(Fluids.LAVA, 500), FluidAction.EXECUTE);
        run(h, c.kit, 800);
        h.assertTrue(c.kit.production.physical() == 1 && c.kit.table().countItem(powder) == 0
                && c.kit.refinery().lava.getFluidAmount() == AdvancedRefineryEntity.OPERATING,
                "The assembly did not consume exactly the surplus fluid. " + c.kit.production.status());
        h.succeed();
    }
}
