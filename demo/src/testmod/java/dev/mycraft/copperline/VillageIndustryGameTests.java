package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class VillageIndustryGameTests {
    private static void place(GameTestHelper helper, VillageSchematics.Plan plan, BlockPos origin, Rotation rotation) {
        var level = helper.getLevel();
        var template = level.getStructureManager().get(plan.template()).orElseThrow();
        helper.assertTrue(template.getSize().equals(plan.size()), "schematic and dictionary disagree on size");
        var settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true)
            .addProcessor(JigsawReplacementProcessor.INSTANCE);
        helper.assertTrue(template.placeInWorld(level, origin, origin, settings, RandomSource.create(13), 3), "template did not place");
    }

    @GameTest(template = "test_room")
    public static void dictionaryResolvesAllNativeBlocksAndTemplates(GameTestHelper helper) {
        helper.assertTrue(VillageSchematics.plans().size() >= 17, "expected a substantial schematic dictionary");
        for (var plan : VillageSchematics.plans()) {
            var template = helper.getLevel().getStructureManager().get(plan.template()).orElseThrow();
            helper.assertTrue(template.getSize().equals(plan.size()), "bad template size " + plan.id());
            for (var cell : plan.cells()) cell.state();
        }
        helper.succeed();
    }

    private static void poweredWorkshop(GameTestHelper helper, String id) {
        var origin = helper.absolutePos(new BlockPos(0, 3, 0));
        place(helper, VillageSchematics.get(id), origin, Rotation.NONE);
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(origin.offset(4, 1, 6))
                .is(com.simibubi.create.AllBlocks.SHAFT.get()), id + " resident furniture replaced the rear drive shaft");
            var drive = (com.simibubi.create.content.kinetics.base.KineticBlockEntity)
                helper.getLevel().getBlockEntity(origin.offset(4, 1, 5));
            helper.assertTrue(drive != null && Math.abs(drive.getSpeed()) == 64 && !drive.isOverStressed(),
                id + " golem cannot receive its working drive");
        });
    }

    @GameTest(template = "village_lot", timeoutTicks = 250)
    public static void pressWorkshopKeepsItsRearDriveClearOfTheBed(GameTestHelper helper) {
        poweredWorkshop(helper, "press_shed");
    }

    @GameTest(template = "village_lot", timeoutTicks = 250)
    public static void mixerWorkshopKeepsItsRearDriveClearOfTheBed(GameTestHelper helper) {
        poweredWorkshop(helper, "mixer_shed");
    }

    @GameTest(template = "village_lot", timeoutTicks = 250)
    public static void refineryWorkshopKeepsItsRearDriveClearOfTheBed(GameTestHelper helper) {
        poweredWorkshop(helper, "refinery_crew");
    }

    @GameTest(template = "village_lot", timeoutTicks = 250)
    public static void gardenerWorkshopKeepsItsRearDriveClearOfTheBed(GameTestHelper helper) {
        poweredWorkshop(helper, "gardener_yard");
    }

    private static void plant(GameTestHelper helper, String name, boolean advanced, boolean crushing, Rotation rotation) {
        var origin = helper.absolutePos(new BlockPos(0, 3, 0));
        var plan = VillageSchematics.get(name);
        place(helper, plan, origin, rotation);
        for (var cell : plan.cells()) helper.assertTrue(cell.matches(helper.getLevel(), origin, rotation),
            "native layout and inspection disagree at " + cell.offset() + " " + cell.state());
        if (advanced) {
            var fuel = VillageSchematics.at(origin, new BlockPos(3, 3, 4), rotation);
            ((BarrelBlockEntity)helper.getLevel().getBlockEntity(fuel)).setItem(0,new ItemStack(Items.CHARCOAL, 8));
        }
        var output = VillageSchematics.at(origin, new BlockPos(4, advanced ? 0 : crushing ? 2 : 4, 4), rotation);
        helper.succeedWhen(() -> {
            for (var stage : plan.proof()) {
                var at = VillageSchematics.at(origin, stage.offset(), rotation);
                var machine = helper.getLevel().getBlockEntity(at);
                helper.assertTrue(VillageSchematics.completed(machine, stage.stage()) > 0,
                    "waiting for " + name + " " + stage.stage() + " at " + at.toShortString()
                        + " · " + (machine instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity drive
                            ? drive.getSpeed() + " RPM" : machine));
            }
            var barrel = (BarrelBlockEntity)helper.getLevel().getBlockEntity(output);
            var iron = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("iron_fines"));
            helper.assertTrue(barrel.countItem(advanced ? Items.IRON_NUGGET : iron) > 0,
                "the placed plant has not put real production in its barrel");
        });
    }

    @GameTest(template = "test_room", batch="village_plants", timeoutTicks=1800)
    public static void basicMillFeedsIronFromNativeCobble(GameTestHelper helper) {
        plant(helper, "ore_mill", false, false, Rotation.NONE);
    }

    @GameTest(template = "test_room", batch="village_plants", timeoutTicks=1800)
    public static void basicCrusherFeedsMixedFines(GameTestHelper helper) {
        plant(helper, "ore_crusher", false, true, Rotation.CLOCKWISE_90);
    }

    @GameTest(template = "test_room", batch="village_plants", timeoutTicks=2400)
    public static void advancedMillWashesAndFiresItsOwnFines(GameTestHelper helper) {
        plant(helper, "wash_mill", true, false, Rotation.CLOCKWISE_180);
    }

    @GameTest(template = "test_room", batch="village_plants", timeoutTicks=2400)
    public static void advancedCrusherWashesAndFiresItsOwnFines(GameTestHelper helper) {
        plant(helper, "wash_crusher", true, true, Rotation.COUNTERCLOCKWISE_90);
    }

    @GameTest(template = "test_room")
    public static void specialistCanClaimBuiltWorkAndLevelsTheSettlement(GameTestHelper helper) {
        var level = helper.getLevel();
        var shape = VillageSchematics.get("watch_store");
        var floor = helper.absolutePos(new BlockPos(0, 3, 0));
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "VillageMason"));
        player.setPos(floor.getX() + .5, floor.getY() + 1, floor.getZ() + .5);
        player.setYRot(0);
        var bell = floor.north(3).above();
        level.setBlock(bell.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var worker = EntityType.VILLAGER.create(level);
        worker.moveTo(floor.getX() + .5, floor.getY() + 1, floor.getZ() - 1.5, 0,0);
        worker.setNoAi(true);
        worker.setVillagerData(worker.getVillagerData().setProfession(VillagerProfession.FARMER));
        level.addFreshEntity(worker);
        helper.runAfterDelay(3, () -> {
            var commands = level.getServer().getCommands();
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, worker));
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry accept watch_store");
            helper.assertTrue(!VillageIndustry.active(player), "a Farmer issued the Mason's job");
            worker.setVillagerData(worker.getVillagerData().setProfession(VillagerProfession.MASON));
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry accept watch_store");
            helper.assertTrue(VillageIndustry.active(player), "Mason could not issue the open contract");
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry inspect");
            helper.assertTrue(player.totalExperience == 0, "unfinished work paid");
            place(helper, shape, floor, Rotation.NONE);
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry inspect");
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry inspect");
            var id = worker.getPersistentData().getString("CopperlineSettlement");
            var town = VillageCommissions.Villages.in(level).site(id);
            helper.assertTrue(player.totalExperience == 768 && BuilderSkill.marks(player) == 768
                && player.getInventory().countItem(Items.LANTERN) == 12 && Copperline.has(player, "village_industry/watch_store"),
                "the native specialist did not pay once for the actual building");
            helper.assertTrue(town.getInt("VillageXp") > 0 && town.getCompound("DistrictXp").getInt("civic") > 0
                && worker.getPersistentData().getCompound("VillageJobXp").getInt("minecraft:mason") > 0, "city or job XP missing");
            worker.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "mobile", timeoutTicks = 700)
    public static void specialistDispatchMovesPaidCargoToTheVillageBarrel(GameTestHelper helper) {
        // Keep the supplying workshop outside the plot, with its exit on the front approach.
        var fixture = MobileGolemGameTests.scene(helper, new BlockPos(0, 3, 1));
        var level = helper.getLevel();
        var player = fixture.owner();
        var worker = fixture.worker();
        var origin = fixture.barrel().getBlockPos().offset(-5, -1, -2);
        player.setPos(origin.getX() + .5, origin.getY() + 1, origin.getZ() + .5);
        player.setYRot(0);
        player.setShiftKeyDown(true);
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var bell = origin.north(2).above();
        level.setBlock(bell.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var resident = EntityType.VILLAGER.create(level);
        resident.setNoAi(true);
        resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.CARTOGRAPHER));
        resident.moveTo(origin.getX() + .5, origin.getY() + 1, origin.getZ() - .5, 0, 0);
        level.addFreshEntity(resident);
        fixture.table().installModule(new ItemStack(CoordinatorContent.MODULE.get()));
        var shaft = com.simibubi.create.AllBlocks.SHAFT.asItem();
        fixture.table().depositDrawer(-1, new ItemStack(shaft, 16), false);
        helper.runAfterDelay(3, () -> {
            var commands = level.getServer().getCommands();
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, resident));
            commands.performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry accept dispatch_post");
            helper.assertTrue(VillageIndustry.active(player), "dispatch contract was not accepted");
            place(helper, VillageSchematics.get("dispatch_post"), origin, Rotation.NONE);
            helper.assertTrue(level.getBlockEntity(worker.getBlockPos()) == worker
                && level.getBlockEntity(fixture.table().getBlockPos()) == fixture.table(),
                "commission placement overwrote the external supplying workshop");
            var at = worker.getBlockPos();
            player.setPos(fixture.table().getBlockPos().getX() + .5, origin.getY() + 1,
                fixture.table().getBlockPos().getZ() - .5);
            commands.performPrefixedCommand(player.createCommandSourceStack(),
                "copperline village industry dispatch " + at.getX() + " " + at.getY() + " " + at.getZ());
        });
        helper.succeedWhen(() -> {
            var target = level.getBlockEntity(fixture.barrel().getBlockPos());
            helper.assertTrue(target instanceof BarrelBlockEntity barrel && barrel.countItem(shaft) == 8
                && fixture.table().countItem(shaft) == 8 && !worker.mobility.away(),
                "waiting for worker and eight retained shafts · " + worker.mobility.status());
            helper.assertTrue(!Copperline.has(player, "village_industry/dispatch_post")
                && VillageCommissions.ledger(player).getCompound("IndustrialPaid").isEmpty(),
                "dispatch settled the commission before village inspection");
            int priorXp = player.totalExperience;
            long priorMarks = BuilderSkill.marks(player);
            level.getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), "copperline village industry inspect");
            helper.assertTrue(player.totalExperience - priorXp == 1024 && BuilderSkill.marks(player) - priorMarks == 1024
                && Copperline.has(player, "village_industry/dispatch_post"),
                "worker delivery did not close the village commission");
            resident.discard();
            level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
    }
}
