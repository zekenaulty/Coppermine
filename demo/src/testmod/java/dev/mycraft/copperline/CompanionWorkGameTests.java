package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class CompanionWorkGameTests {
    private record Crew(CompanionGolem golem,ServerPlayer owner,CompanionWorkshop kit){}
    private static Crew crew(GameTestHelper h){
        var pos=h.absolutePos(new BlockPos(3,2,3));var owner=IntegratedKilnGameTests.actor(h,pos);
        var golem=CompanionContent.TYPE.get().create(h.getLevel());golem.moveTo(pos,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var kit=golem.workshop();var spring=new ItemStack(EquipmentContent.CELL_MATRIX.get());
        DriveBattery.set(spring,DriveBattery.capacity(spring));kit.fit(spring,false);
        return new Crew(golem,owner,kit);
    }
    private static void run(GameTestHelper h,CompanionWorkshop kit,int ticks){for(int tick=0;tick<ticks;tick++)kit.tick(h.getLevel());}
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
        c.kit.fit(new ItemStack(ProcessGolemContent.PRESS_ITEM.get()), false);
        c.kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), false);
        c.kit.stow(new ItemStack(Items.DIAMOND_BLOCK), false);
        c.kit.production.configure(ProductionSettings.NEW_ORDER);
        c.kit.production.select(c.owner, new ItemStack(Items.DIAMOND), null);
        c.kit.tick(h.getLevel());
        h.assertTrue(!c.kit.production.paid() && c.kit.stock().view().countItem(Items.DIAMOND_BLOCK) == 1,
                "Cold press unpacked the diamond block");
        c.kit.fit(new ItemStack(SolarThermalContent.MASTER_HEARTH.get()), false);
        c.kit.stow(new ItemStack(AdvancedWorksGameTests.item("mycraft:fired_carbon_pellet"), 8), false);
        c.kit.stow(new ItemStack(Items.QUARTZ), false);
        run(h, c.kit, 300);
        h.assertTrue(c.kit.production.physical() == 1 && c.kit.stock().view().countItem(Items.DIAMOND_BLOCK) == 1,
                "Heated press did not deliver its carbon-route diamond: " + c.kit.production.status());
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
    public static void gardenerPlantsTheSoilItPaidFor(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        c.kit.gardening = true;
        c.kit.table().depositDrawer(-1, new ItemStack(Items.DIRT), false);
        c.kit.stow(new ItemStack(Items.PODZOL), false);
        var at = c.golem.blockPosition().east();
        h.getLevel().setBlockAndUpdate(at, GardenContent.CROP_POT.get().defaultBlockState());
        var pot = (GardenPotEntity)h.getLevel().getBlockEntity(at);
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        h.assertTrue(c.golem.garden(c.owner, h.getLevel()), "Gardener did not supply soil");
        h.assertTrue(pot.soil().is(Items.DIRT) && c.kit.table().countItem(Items.DIRT) == 0
                && c.kit.stock().view().countItem(Items.PODZOL) == 1, "Planted soil differed from the withdrawal");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void productionModeButtonReachesEveryModeFromEitherDefault(GameTestHelper h) {
        for (var start : List.of(ProductionSettings.NEW_ORDER.policy(), ProductionSettings.ALWAYS_WORK.policy())) {
            var visited = java.util.EnumSet.noneOf(ProductionPolicy.class);
            var current = start;
            do { visited.add(current); current = current.next(); } while (!visited.contains(current));
            h.assertTrue(visited.size() == ProductionPolicy.values().length && current == start,
                    "Incomplete policy cycle from " + start);
        }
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
        run(h,c.kit,150);h.assertTrue(c.kit.production.paid()&&c.kit.production.pending()==4&&c.kit.production.remaining()==1,"full cargo lost or completed a paid batch");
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
        c.kit.basin.fill(new net.neoforged.neoforge.fluids.FluidStack(honey,1000),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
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
    public static void laserMiningHonorsBreakCancellationAndPaysHeatAndToolWear(GameTestHelper h){
        var c=crew(h);c.kit.fit(OmniToolGameTests.fresh(),false);var saved=c.kit.save();saved.putInt("Heat",1000);c.kit.load(saved);
        var at=c.golem.blockPosition().south(3);h.getLevel().setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        c.owner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,net.minecraft.world.phys.Vec3.atCenterOf(at));
        java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.BreakEvent> cancel=event->{if(event.getPos().equals(at))event.setCanceled(true);};
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(cancel);
        try{for(int i=0;i<20;i++)c.golem.mine(c.owner,h.getLevel());}
        finally{net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(cancel);}
        h.assertTrue(h.getLevel().getBlockState(at).is(Blocks.STONE)&&c.kit.heat()==1000,"canceled mining changed the block or heat");
        for(int i=0;i<20&&!h.getLevel().getBlockState(at).isAir();i++)c.golem.mine(c.owner,h.getLevel());
        h.assertTrue(h.getLevel().getBlockState(at).isAir()&&c.kit.heat()==900&&c.kit.stock().view().countItem(Items.COBBLESTONE)==1
                &&c.kit.tool().getDamageValue()>0,"laser did not mine with paid heat, native drops and tool wear");h.succeed();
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
    public static void gardeningCollectsPotsAndReplantsCropsWithoutSpillingFullCargo(GameTestHelper h){
        var c=crew(h);var at=c.golem.blockPosition().east();
        h.getLevel().setBlockAndUpdate(at,GardenContent.CROP_POT.get().defaultBlockState());
        var pot=(GardenPotEntity)h.getLevel().getBlockEntity(at);pot.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.WHEAT,5));
        c.kit.gardening=true;
        h.assertTrue(!c.golem.garden(c.owner,h.getLevel())&&pot.hasOutputs(),"gardening worked without its upgrade");
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()),false);
        for(int i=0;i<c.kit.cargoSlots();i++){var full=new ItemStack(Items.BOOK,64);full.set(DataComponents.CUSTOM_NAME,Component.literal("Cargo "+i));c.kit.cargo.setStackInSlot(i,full);}
        h.assertTrue(!c.golem.garden(c.owner,h.getLevel())&&pot.hasOutputs(),"full cargo lost the pot tray");
        c.kit.cargo.setStackInSlot(0,ItemStack.EMPTY);h.assertTrue(c.golem.garden(c.owner,h.getLevel())&&!pot.hasOutputs(),"did not collect a nearby pot");
        var cropAt=c.golem.blockPosition().west();h.getLevel().setBlockAndUpdate(cropAt.below(),Blocks.FARMLAND.defaultBlockState());
        var crop=(CropBlock)Blocks.CARROTS;h.getLevel().setBlockAndUpdate(cropAt,crop.getStateForAge(crop.getMaxAge()));
        c.kit.cargo.setStackInSlot(1,ItemStack.EMPTY);c.golem.garden(c.owner,h.getLevel());
        h.assertTrue(crop.getAge(h.getLevel().getBlockState(cropAt))==0&&c.kit.stock().view().countItem(Items.CARROT)>0,"ripe crop was not harvested and replanted");h.succeed();
    }

    @GameTest(template="test_room")
    public static void gardenerCompanionPlantsWatersAndCompostsWithoutReplacingGoodSoil(GameTestHelper h){
        var c=crew(h);c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()),false);c.kit.gardening=true;
        var at=c.golem.blockPosition().east();h.getLevel().setBlockAndUpdate(at,GardenContent.CROP_POT.get().defaultBlockState());
        var pot=(GardenPotEntity)h.getLevel().getBlockEntity(at);pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        c.kit.cargo.setStackInSlot(0,new ItemStack(Items.DIRT,2));c.kit.cargo.setStackInSlot(1,new ItemStack(Items.WHEAT_SEEDS,3));
        c.kit.cargo.setStackInSlot(2,new ItemStack(Items.WATER_BUCKET));c.kit.cargo.setStackInSlot(3,new ItemStack(Items.BONE_MEAL));
        for(int action=0;action<3;action++)h.assertTrue(c.golem.garden(c.owner,h.getLevel()),"pot care stalled at action "+action);
        h.assertTrue(pot.planted()&&pot.soilOk()&&pot.water()==1000&&c.kit.stock().view().countItem(Items.DIRT)==1
                &&c.kit.stock().view().countItem(Items.WHEAT_SEEDS)==2&&c.kit.stock().view().countItem(Items.BUCKET)==1,"pot care replaced good soil or lost seed/bucket returns");
        h.assertTrue(c.kit.stock().view().countItem(Items.BONE_MEAL)==1&&c.golem.garden(c.owner,h.getLevel())
                &&c.kit.stock().view().countItem(Items.BONE_MEAL)==0,"water must precede fertilizing the crop");
        c.kit.stow(new ItemStack(Items.WHEAT_SEEDS,70),false);c.kit.stow(new ItemStack(Items.GRAVEL),false);
        h.assertTrue(c.golem.garden(c.owner,h.getLevel())&&c.kit.stock().view().countItem(Items.WHEAT_SEEDS)==64
                &&c.kit.stock().view().countItem(Items.DIRT)==2&&c.kit.stock().view().countItem(Items.GRAVEL)==0,"companion failed to compost only surplus plants");h.succeed();
    }

    @GameTest(template="test_room")
    public static void everyFollowModeDefendsAndSkeletonsReceiveTheHeatLaser(GameTestHelper h){
        var c=crew(h);var zombie=EntityType.ZOMBIE.create(h.getLevel());zombie.setNoAi(true);
        zombie.moveTo(c.golem.position().add(1,0,0));h.getLevel().addFreshEntity(zombie);
        for(int mode=0;mode<4;mode++){
            c.golem.selectMode(mode);c.golem.tickCount+=25;zombie.invulnerableTime=0;float before=zombie.getHealth();
            h.assertTrue(c.golem.defend(c.owner)&&zombie.getHealth()<before,"mode "+mode+" ignored a nearby hostile");
        }
        zombie.discard();var skeleton=EntityType.SKELETON.create(h.getLevel());skeleton.setNoAi(true);
        skeleton.moveTo(c.golem.position().add(4,0,0));h.getLevel().addFreshEntity(skeleton);
        var heat=c.kit.save();heat.putInt("Heat",1000);c.kit.load(heat);c.golem.tickCount+=25;
        float before=skeleton.getHealth();h.assertTrue(c.golem.defend(c.owner)&&skeleton.getHealth()<before&&c.kit.heat()==800,"skeleton did not receive the ranged heat laser");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=240)
    public static void dockedWorkersDefaultToOneAndPersistTheCompletedCount(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));var press=AdvancedWorksGameTests.golem(h,table,false,Direction.NORTH);
        var sheet=new ItemStack(AdvancedWorksGameTests.item("create:iron_sheet"));
        table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,8),false);press.select(sheet,null);
        h.assertTrue(press.personalProduction().equals(ProductionSettings.NEW_ORDER),"new dock did not default to Craft 1");
        h.runAfterDelay(160,()->{
            h.assertTrue(table.countItem(sheet.getItem())==1&&table.countItem(Items.IRON_INGOT)==7&&press.remainingCrafts()==0,"default order ran continuously: "+press.status());
            var snapshot=press.saveCustomOnly(h.getLevel().registryAccess());
            var copy=new ProcessGolemEntity(press.getBlockPos(),press.getBlockState());copy.setLevel(h.getLevel());copy.loadCustomOnly(snapshot,h.getLevel().registryAccess());
            h.assertTrue(copy.personalProduction().equals(ProductionSettings.NEW_ORDER)&&copy.remainingCrafts()==0,"save changed counted policy or restarted it");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void gardenerCountsHarvestsMaintainsASelectedCropAndClearsDepletedOrders(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,3,3));var gardener=GolemReachGameTests.gardener(h,table);
        h.assertTrue(gardener.personalProduction().policy()==ProductionPolicy.CONTINUOUS,"Gardener must default to always working");
        gardener.configureProduction(ProductionSettings.NEW_ORDER);
        var pot=GolemReachGameTests.cropPot(h,gardener.getBlockPos().east());
        pot.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.WHEAT,5));
        h.runAfterDelay(40,()->{
            h.assertTrue(table.countItem(Items.WHEAT)==5&&gardener.remainingCrafts()==0,"Craft 1 did not count one harvest action");
            pot.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.WHEAT,5));
        });
        h.runAfterDelay(70,()->{
            h.assertTrue(pot.hasOutputs()&&table.countItem(Items.WHEAT)==5,"completed gardener kept harvesting");
            gardener.selectHarvest(new ItemStack(Items.WHEAT));gardener.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK,7));
        });
        h.runAfterDelay(110,()->{
            h.assertTrue(table.countItem(Items.WHEAT)==10,"gardener failed to replenish selected crop stock");
            gardener.configureProduction(new ProductionSettings(ProductionPolicy.UNTIL_DEPLETED,1));
        });
        h.runAfterDelay(165,()->{
            h.assertTrue(gardener.productionTarget().isEmpty()&&gardener.status().contains("cleared"),"gardener did not clear its depleted order");h.succeed();
        });
    }
}
