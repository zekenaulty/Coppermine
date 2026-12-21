package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercise real worker transactions, output backpressure, relocation and the identity of the tool that worked. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GolemLearningGameTests {
    private static void fillDrawer(ProjectTableEntity table) {
        for (int i = 0; i < table.drawerSlots(); i++) {
            var filler = new ItemStack(Items.DIRT, 64);
            filler.set(DataComponents.CUSTOM_NAME, Component.literal("Learning fixture " + i));
            table.setItem(ProjectTableEntity.GRID + i, filler);
        }
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void artisanAndItsActualToolLearnOnceAfterBlockedBatchIsDelivered(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3,2,3));
        var golem = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var motorAt = golem.getBlockPos().south();
        var observer = OmniToolGameTests.smith(h);
        long mining = MiningSkill.marks(observer), harvest = HarvestSkill.marks(observer), building = BuilderSkill.marks(observer);
        var tool = OmniToolGameTests.fresh(); var identity = OmniTool.id(tool);
        golem.tool.setStackInSlot(0, tool);
        table.depositDrawer(-1, new ItemStack(Items.OAK_LOG, 4), false);
        golem.select(new ItemStack(Items.STRIPPED_OAK_LOG), Copperline.id("strip/minecraft/stripped_oak_log"));
        golem.configureProduction(ProductionSettings.CONTINUOUS);
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(golem.toolSlotLocked(), "waiting for committed work"))
            .thenExecute(() -> {
                fillDrawer(table);
                h.assertTrue(golem.tool.extractItem(0,1,false).isEmpty(), "the actual training tool could be taken mid-batch");
                h.assertTrue(OmniTool.experience(golem.fittedTool()).get(OmniTool.Function.WOODCUTTING)==0,
                        "paying inputs trained a tool before completing work");
                // Changing the selected next job must not change the discipline of the already committed batch.
                golem.nextMode();
                // Keep the next order short of ingredients; a plank order could consume the logs immediately.
                golem.select(new ItemStack(Items.STONE_BUTTON), ResourceLocation.withDefaultNamespace("stone_button"));
            })
            .thenIdle(80)
            .thenExecute(() -> {
                h.assertTrue(golem.batches()==0 && golem.skillExperience(GolemSkills.Discipline.WOODCUTTING)==0,
                        "a blocked output earned worker XP");
                h.assertTrue(golem.recipes.empty(),"blocked batch granted recipe practice");
                h.assertTrue(OmniTool.experience(golem.fittedTool()).get(OmniTool.Function.WOODCUTTING)==0,
                        "a blocked output earned tool XP");
                // Loading a live kinetic entity clears its network state. Reconnect a real motor, as after load.
                h.getLevel().removeBlock(motorAt, false);
                var worker = golem.workerId();
                var saved = golem.saveCustomOnly(h.getLevel().registryAccess());
                golem.loadCustomOnly(saved, h.getLevel().registryAccess());
                h.assertTrue(golem.toolSlotLocked() && golem.workerId().equals(worker) && table.holdsWorkerLease(worker)
                                && identity.equals(OmniTool.id(golem.fittedTool())),
                        "save/reload lost the committed batch, its lease, or its actual tool");
            })
            .thenWaitUntil(() -> h.assertTrue(golem.getSpeed()==0 && golem.status().equals("Connect a working shaft"),
                    "waiting for the removed motor to stop the worker"))
            .thenExecute(() -> {
                RollCrusherGameTests.motor(h.getLevel(), motorAt, Direction.NORTH, 256);
                table.removeItemNoUpdate(ProjectTableEntity.GRID);
            })
            .thenWaitUntil(() -> h.assertTrue(table.countItem(Items.STRIPPED_OAK_LOG)==4,
                    "waiting for stripped logs: " + golem.status() + "; batches=" + golem.batches()
                            + "; output=" + table.countItem(Items.STRIPPED_OAK_LOG) + "; rpm=" + golem.getSpeed()))
            .thenExecute(() -> {
                h.assertTrue(golem.batches()==1 && golem.skillExperience(GolemSkills.Discipline.WOODCUTTING)==4,
                        "each of four actual strips should teach one worker XP");
                h.assertTrue(golem.recipes.count(Copperline.id("strip/minecraft/stripped_oak_log"))==4,"recipe practice lost across reload or retarget");
                h.assertTrue(golem.skillExperience(GolemSkills.Discipline.CRAFTING)==0, "next mode relabelled in-flight practice");
                h.assertTrue(identity.equals(OmniTool.id(golem.fittedTool()))
                                && OmniTool.experience(golem.fittedTool()).get(OmniTool.Function.WOODCUTTING)==4,
                        "the original tool did not learn exactly four uses");
                h.assertTrue(MiningSkill.marks(observer)==mining && HarvestSkill.marks(observer)==harvest && BuilderSkill.marks(observer)==building,
                        "automated work credited a player's skills");
            })
            .thenIdle(40)
            .thenExecute(() -> h.assertTrue(golem.skillExperience(GolemSkills.Discipline.WOODCUTTING)==4
                            && OmniTool.experience(golem.fittedTool()).get(OmniTool.Function.WOODCUTTING)==4,
                    "idle ticks repeated the completed batch's XP"))
            .thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void recursiveCraftingCreditsActualRunsWithoutCountingTheOrderTwice(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3,2,3));
        var golem = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        table.depositDrawer(-1, new ItemStack(Items.OAK_LOG,4), false);
        while (golem.mode()!=ArtisanGolemEntity.Mode.CRAFTING) golem.nextMode();
        golem.select(new ItemStack(Items.CHEST), null);
        golem.configureProduction(ProductionSettings.CONTINUOUS);
        h.succeedWhen(() -> {
            h.assertTrue(table.countItem(Items.CHEST)==2, "waiting for two chests: " + golem.status());
            h.assertTrue(golem.subCrafts()==4 && golem.lastBatch()==2, "unexpected material plan");
            h.assertTrue(golem.skillExperience(GolemSkills.Discipline.CRAFTING)==6,
                    "four plank recipes and two chest recipes should teach six XP, not output item count");
            h.assertTrue(golem.skillExperience(GolemSkills.Discipline.WOODCUTTING)==0, "ordinary plank crafting was mistaken for using an axe");
        });
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void pressLearnsPressingAndDoesNotLearnWhileIngredientsAreMissing(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3,2,3));
        var golem = AdvancedWorksGameTests.golem(h, table, false, Direction.NORTH);
        var sheet = AdvancedWorksGameTests.item("create:iron_sheet");
        golem.select(new ItemStack(sheet), ResourceLocation.parse("create:pressing/iron_ingot"));
        h.startSequence().thenIdle(40).thenExecute(() -> {
            h.assertTrue(golem.skillExperience(GolemSkills.Discipline.PRESSING)==0, "waiting earned pressing XP");
            table.depositDrawer(-1,new ItemStack(Items.IRON_INGOT),false);
        }).thenWaitUntil(() -> h.assertTrue(table.countItem(sheet)==1, "waiting for sheet: " + golem.status()))
        .thenIdle(40).thenExecute(() -> {
            h.assertTrue(golem.skillExperience(GolemSkills.Discipline.PRESSING)==1, "the completed recipe must teach exactly one pressing XP");
            h.assertTrue(golem.skillExperience(GolemSkills.Discipline.CRAFTING)==0, "press recipe taught crafting");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=180)
    public static void assemblyPracticeFollowsCompletedStepsNotIdleTicks(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3,2,3));
        var level = h.getLevel(); var at = table.getBlockPos().south();
        level.setBlockAndUpdate(at, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING, Direction.NORTH));
        RollCrusherGameTests.motor(level, at.south(), Direction.NORTH, 256);
        var golem = (AssemblyGolemEntity) level.getBlockEntity(at);
        table.depositDrawer(-1,new ItemStack(AdvancedWorksGameTests.item("create:golden_sheet")),false);
        table.depositDrawer(-1,AllBlocks.COGWHEEL.asStack(),false);
        golem.applyPlayerTargetSelection(OmniToolGameTests.smith(h),new ItemStack(AdvancedWorksGameTests.item("create:precision_mechanism")),null);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(golem.completedSteps()==1, "waiting for first assembly step"))
            .thenIdle(40).thenExecute(() -> {
                h.assertTrue(golem.completedSteps()==1 && golem.skillExperience(GolemSkills.Discipline.ASSEMBLY)==1,
                        "one completed step, then a missing cog, should teach one XP");
                h.assertTrue(golem.activeTool().isEmpty(), "an Assembly Golem without a tool slot invented equipment");
            }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=250)
    public static void aBlockedHarvestAndMissingSeedDoNotStallTheNextPot(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var golem = GolemReachGameTests.gardener(h,table);
        var blocked = GardenGameTests.pot(h,new BlockPos(2,2,3),false);
        var missing = GardenGameTests.pot(h,new BlockPos(4,2,3),false);
        var available = GardenGameTests.pot(h,new BlockPos(2,2,4),false);
        GardenGameTests.sow(blocked,new ItemStack(Items.WHEAT_SEEDS));
        for(int i=0;i<4;i++)blocked.boneMeal();
        blocked.inventory().setStackInSlot(GardenPotEntity.OUT,new ItemStack(Items.FLINT));
        missing.setLock(new ItemStack(Items.BEETROOT_SEEDS));
        available.setLock(new ItemStack(Items.CARROT));
        fillDrawer(table);
        // Keep both drawer groups occupied even after one seed is used, so the tray and harvest stay blocked.
        table.setItem(ProjectTableEntity.GRID,new ItemStack(Items.CARROT,2));
        table.setItem(ProjectTableEntity.GRID+1,new ItemStack(Items.POTATO,2));
        h.succeedWhen(()->{
            h.assertTrue(available.plant().is(Items.CARROT),"waiting for the later pot to plant its carrot · "+golem.status());
            h.assertTrue(blocked.ready()&&blocked.inventory().getStackInSlot(GardenPotEntity.OUT).is(Items.FLINT)
                    &&table.countItem(Items.WHEAT)==0&&table.countItem(Items.FLINT)==0,"blocked tray or ripe harvest was lost");
            h.assertTrue(!missing.planted()&&missing.lock().is(Items.BEETROOT_SEEDS)&&table.countItem(Items.POTATO)==2
                    &&table.countItem(Items.CARROT)==1,"the missing beet seed was substituted or a spare seed disappeared");
        });
    }

    @GameTest(template="test_room",timeoutTicks=250)
    public static void gardenerAndItsTillingToolWaitForAnActualHarvest(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3,2,3));
        var golem = GolemReachGameTests.gardener(h,table);
        var pot = GolemReachGameTests.cropPot(h,golem.getBlockPos().east());
        GardenGameTests.sow(pot,new ItemStack(Items.WHEAT_SEEDS));
        for(int i=0;i<4;i++)pot.boneMeal();
        var tool=OmniTool.add(OmniToolGameTests.fresh(),OmniTool.Function.TILLING);
        golem.tools.setStackInSlot(GardenerGolemEntity.HOE,tool);
        fillDrawer(table);
        h.startSequence().thenIdle(40).thenExecute(() -> {
            h.assertTrue(golem.harvests()==0 && golem.skillExperience(GolemSkills.Discipline.GARDENING)==0,
                    "a ripe pot with no output room taught gardening");
            h.assertTrue(OmniTool.experience(golem.fittedTool(OmniTool.Function.TILLING)).get(OmniTool.Function.TILLING)==0,
                    "failed harvest trained the tool");
            // Harvest contains wheat and seeds, so release two groups.
            table.removeItemNoUpdate(ProjectTableEntity.GRID);
            table.removeItemNoUpdate(ProjectTableEntity.GRID+1);
        }).thenWaitUntil(() -> h.assertTrue(golem.harvests()==1, "waiting for a harvest: " + golem.status()))
            .thenExecute(() -> {
                h.assertTrue(golem.skillExperience(GolemSkills.Discipline.GARDENING)==1, "successful harvest did not teach exactly one XP");
                h.assertTrue(OmniTool.experience(golem.fittedTool(OmniTool.Function.TILLING)).get(OmniTool.Function.TILLING)==1,
                        "the equipped tool did not learn its one tilling use");
            }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void practiceSurvivesSaveAndPackedItemEvenWithoutCargo(GameTestHelper h) {
        var level=h.getLevel(); var registries=level.registryAccess();
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var original=AdvancedWorksGameTests.golem(h,table,true,Direction.NORTH);
        original.completedWork(GolemSkills.Discipline.MIXING,30);
        original.completedWork(GolemSkills.Discipline.CRAFTING,7);
        var stored=original.saveCustomOnly(registries);
        original.loadCustomOnly(stored,registries);
        h.assertTrue(original.skillLevel(GolemSkills.Discipline.MIXING)==1 && original.skillExperience(GolemSkills.Discipline.CRAFTING)==7,
                "save/load lost learned skills");
        var packed=new ItemStack(ProcessGolemContent.MIXER.get());
        packed.applyComponents(original.collectComponents());
        h.assertTrue(packed.has(FanModuleContent.CARGO.get()), "a trained worker with no cargo was packed as a blank worker");
        var relocatedAt=h.absolutePos(new BlockPos(7,2,7));
        level.removeBlock(original.getBlockPos(),false);
        level.setBlockAndUpdate(relocatedAt,ProcessGolemContent.MIXER.get().defaultBlockState());
        var relocated=(ProcessGolemEntity)level.getBlockEntity(relocatedAt);
        relocated.applyComponentsFromItemStack(packed);
        h.assertTrue(relocated.skillExperience(GolemSkills.Discipline.MIXING)==30 && relocated.skillExperience(GolemSkills.Discipline.CRAFTING)==7,
                "packed item lost skills");
        h.assertTrue(relocated.workerId().equals(original.workerId())&&!table.holdsWorkerLease(original.workerId()), "relocation lost worker identity or kept its old lease");
        stored.remove("GolemSkills");stored.remove("PracticedSkill");
        relocated.loadCustomOnly(stored,registries);
        h.assertTrue(relocated.skillExperience(GolemSkills.Discipline.MIXING)==0, "an older save invented retrospective practice");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void skillsAndToolBonusesStayInTheirOwnDisciplineAndAreBounded(GameTestHelper h) {
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var golem=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        golem.completedWork(GolemSkills.Discipline.WOODCUTTING,30);
        golem.tool.setStackInSlot(0,OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.WOODCUTTING,14000));
        // The 30 practice also buys Woodland Rhythm rank 1 (24 XP), adding 5% to the edge: 100 x 1.04 x (1 + .5 + .05).
        h.assertTrue(Math.abs(golem.talent("harvest_rhythm")-.05)<1e-9
                && Math.abs(golem.workSpeed(100,GolemSkills.Discipline.WOODCUTTING)-161.2)<.001,
                "one worker level, ten tool levels and Woodland Rhythm should multiply their matching work bonuses");
        h.assertTrue(golem.workSpeed(100,GolemSkills.Discipline.CRAFTING)==100
                && golem.workSpeed(100,GolemSkills.Discipline.MIXING)==100, "an axe's woodcutting helped unrelated work");
        golem.completedWork(GolemSkills.Discipline.WOODCUTTING,Long.MAX_VALUE);
        golem.completedWork(GolemSkills.Discipline.WOODCUTTING,Long.MAX_VALUE);
        h.assertTrue(golem.skillExperience(GolemSkills.Discipline.WOODCUTTING)==Long.MAX_VALUE
                        && golem.skillLevel(GolemSkills.Discipline.WOODCUTTING)==20
                        && Math.abs(golem.skillSpeedBonus(GolemSkills.Discipline.WOODCUTTING)-CopperlineConfig.golemSkillMaxBonus())<1e-6,
                "experience overflowed or its speed cap failed");
        var malformed=new CompoundTag();malformed.putLong("mixing",-1);malformed.putDouble("mixing_fraction",Double.NaN);
        var skills=new GolemSkills();skills.load(malformed);
        h.assertTrue(skills.isEmpty() && skills.experience(GolemSkills.Discipline.MIXING)==0, "invalid saved experience was accepted");
        var unsupported=OmniToolGameTests.fresh();
        var unchanged=OmniTool.golemUse(unsupported,h.getLevel(),OmniTool.Function.TILLING,1);
        h.assertTrue(ItemStack.matches(unsupported,unchanged), "a tool without tilling trained or wore from an unsupported use");
        h.succeed();
    }
}
