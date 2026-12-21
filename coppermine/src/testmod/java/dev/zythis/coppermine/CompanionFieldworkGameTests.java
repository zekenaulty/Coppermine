package dev.zythis.coppermine;

import java.util.function.Consumer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompanionFieldworkGameTests {
    private record Crew(CompanionGolem golem, ServerPlayer owner, CompanionWorkshop kit) {}

    private static Crew crew(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var owner = IntegratedKilnGameTests.actor(h, pos);
        var golem = CompanionContent.TYPE.get().create(h.getLevel());
        golem.moveTo(pos, 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        return new Crew(golem, owner, golem.workshop());
    }

    private static GardenPotEntity pot(GameTestHelper h, BlockPos at) {
        h.getLevel().setBlockAndUpdate(at, GardenContent.CROP_POT.get().defaultBlockState());
        return (GardenPotEntity) h.getLevel().getBlockEntity(at);
    }

    private static void fill(CompanionWorkshop kit) {
        for (int i = 0; i < kit.cargoSlots(); i++) {
            var full = new ItemStack(Items.BOOK, 64);
            full.set(DataComponents.CUSTOM_NAME, Component.literal("Cargo " + i));
            kit.cargo.setStackInSlot(i, full);
        }
    }

    @GameTest(template="test_room")
    public static void gardenerPlantsTheSoilItPaidFor(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        c.kit.gardening = true;
        c.kit.table().depositDrawer(-1, new ItemStack(Items.DIRT), false);
        c.kit.cargo.setStackInSlot(0, new ItemStack(Items.PODZOL));
        var pot = pot(h, c.golem.blockPosition().east());
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        h.assertTrue(c.golem.garden(c.owner, h.getLevel()), "Gardener did not supply soil");
        h.assertTrue(pot.soil().is(Items.DIRT) && c.kit.table().countItem(Items.DIRT) == 0
                && c.kit.stock().view().countItem(Items.PODZOL) == 1, "Planted soil differed from the withdrawal");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void laserMiningHonorsBreakCancellationAndPaysHeatAndToolWear(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(OmniToolGameTests.fresh(), false);
        var saved = c.kit.save();
        saved.putInt("Heat", 1000);
        c.kit.load(saved);
        var at = c.golem.blockPosition().south(3);
        var level = h.getLevel();
        level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        c.owner.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(at));
        h.assertFalse(c.golem.mine(c.owner, level), "Laser mining was on without permission");
        c.golem.toggleMining();
        Consumer<BlockEvent.BreakEvent> cancel = event -> { if (event.getPos().equals(at)) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(cancel);
        try { for (int i = 0; i < 20; i++) c.golem.mine(c.owner, level); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        h.assertTrue(level.getBlockState(at).is(Blocks.STONE) && c.kit.heat() == 1000,
                "Canceled mining changed the block or heat");
        fill(c.kit);
        for (int i = 0; i < 20; i++) c.golem.mine(c.owner, level);
        h.assertTrue(level.getBlockState(at).is(Blocks.STONE) && c.kit.heat() == 1000 && !c.kit.tool().isDamaged(),
                "Mining could not store the drops but broke the block or took payment");
        c.kit.cargo.setStackInSlot(0, ItemStack.EMPTY);
        for (int i = 0; i < 20 && !level.getBlockState(at).isAir(); i++) c.golem.mine(c.owner, level);
        h.assertTrue(level.getBlockState(at).isAir() && c.kit.heat() == 900
                && c.kit.stock().view().countItem(Items.COBBLESTONE) == 1 && c.kit.tool().isDamaged(),
                "Laser did not mine with paid heat, native drops and tool wear");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void gardeningCollectsPotsAndReplantsCropsWithoutSpillingFullCargo(GameTestHelper h) {
        var c = crew(h);
        var level = h.getLevel();
        var pot = pot(h, c.golem.blockPosition().east());
        pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.WHEAT, 5));
        c.kit.gardening = true;
        h.assertTrue(!c.golem.garden(c.owner, level) && pot.hasOutputs(), "Gardening worked without its upgrade");
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        fill(c.kit);
        h.assertTrue(!c.golem.garden(c.owner, level) && pot.hasOutputs(), "Full cargo lost the pot tray");
        c.kit.cargo.setStackInSlot(0, ItemStack.EMPTY);
        h.assertTrue(c.golem.garden(c.owner, level) && !pot.hasOutputs(), "Did not collect a nearby pot");
        var at = c.golem.blockPosition().west();
        level.setBlockAndUpdate(at.below(), Blocks.FARMLAND.defaultBlockState());
        var crop = (CropBlock) Blocks.CARROTS;
        level.setBlockAndUpdate(at, crop.getStateForAge(crop.getMaxAge()));
        c.kit.cargo.setStackInSlot(1, ItemStack.EMPTY);
        Consumer<BlockEvent.BreakEvent> cancel = event -> { if (event.getPos().equals(at)) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(cancel);
        try { c.golem.garden(c.owner, level); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        h.assertTrue(crop.isMaxAge(level.getBlockState(at)) && c.kit.stock().view().countItem(Items.CARROT) == 0,
                "Canceling the crop break still harvested the plant");
        c.golem.garden(c.owner, level);
        h.assertTrue(crop.getAge(level.getBlockState(at)) == 0 && c.kit.stock().view().countItem(Items.CARROT) > 0,
                "Ripe crop was not harvested and replanted");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void gardenerCompanionPlantsWatersAndCompostsWithoutReplacingGoodSoil(GameTestHelper h) {
        var c = crew(h);
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        c.kit.gardening = true;
        var pot = pot(h, c.golem.blockPosition().east());
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));
        c.kit.cargo.setStackInSlot(0, new ItemStack(Items.DIRT, 2));
        c.kit.cargo.setStackInSlot(1, new ItemStack(Items.WHEAT_SEEDS, 3));
        c.kit.cargo.setStackInSlot(2, new ItemStack(Items.WATER_BUCKET));
        c.kit.cargo.setStackInSlot(3, new ItemStack(Items.BONE_MEAL));
        for (int action = 0; action < 3; action++)
            h.assertTrue(c.golem.garden(c.owner, h.getLevel()), "Pot care stalled at action " + action);
        var view = c.kit.stock().view();
        h.assertTrue(pot.planted() && pot.soilOk() && pot.water() == 1000 && view.countItem(Items.DIRT) == 1
                && view.countItem(Items.WHEAT_SEEDS) == 2 && view.countItem(Items.BUCKET) == 1,
                "Pot care replaced good soil or lost seed/bucket returns");
        h.assertTrue(view.countItem(Items.BONE_MEAL) == 1 && c.golem.garden(c.owner, h.getLevel())
                && c.kit.stock().view().countItem(Items.BONE_MEAL) == 0, "Water must precede fertilizing the crop");
        c.kit.stow(new ItemStack(Items.WHEAT_SEEDS, 70), false);
        c.kit.stow(new ItemStack(Items.GRAVEL), false);
        h.assertTrue(c.golem.garden(c.owner, h.getLevel()), "Surplus plants were not composted");
        view = c.kit.stock().view();
        h.assertTrue(view.countItem(Items.WHEAT_SEEDS) == 64 && view.countItem(Items.DIRT) == 2
                && view.countItem(Items.GRAVEL) == 0, "Companion failed to retain one stack of plants");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void linkedPotOnlyMovesItsOwnWholeTrayEvenWhenItsOwnerIsFarAway(GameTestHelper h) {
        var c = crew(h);
        var level = h.getLevel();
        var field = c.golem.field;
        var chosen = pot(h, c.golem.blockPosition().east());
        var other = pot(h, c.golem.blockPosition().west());
        var far = pot(h, c.golem.blockPosition().north(3));
        chosen.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.WHEAT));
        chosen.inventory().setStackInSlot(GardenPotEntity.OUT + 1, new ItemStack(Items.CARROT));
        other.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.POTATO));
        far.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.POTATO));
        h.assertFalse(field.workPot(c.owner, level, chosen), "Worked an assigned pot without a Gardener");
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        c.owner.setPos(c.golem.position().add(0, 12, 0));
        h.assertFalse(field.workPot(IntegratedKilnGameTests.actor(h, chosen.getBlockPos()), level, chosen),
                "Different operator worked the pot");
        h.assertFalse(field.workPot(c.owner, level, far), "Reached a pot more than 2.6 blocks away");
        fill(c.kit);
        c.kit.cargo.setStackInSlot(0, new ItemStack(Items.WHEAT, 63));
        h.assertTrue(field.potNeedsWork(chosen) && !field.workPot(c.owner, level, chosen) && field.blocked()
                && chosen.outputs().size() == 2 && c.kit.cargo.getStackInSlot(0).getCount() == 63,
                "A partial tray was taken while full");
        c.kit.cargo.setStackInSlot(1, ItemStack.EMPTY);
        h.assertTrue(field.workPot(c.owner, level, chosen) && !field.blocked() && !field.potNeedsWork(chosen)
                && !field.workPot(c.owner, level, chosen), "Could not collect exactly once after unloading");
        var view = c.kit.stock().view();
        h.assertTrue(!c.kit.gardening && other.hasOutputs() && far.hasOutputs() && view.countItem(Items.WHEAT) == 64
                && view.countItem(Items.CARROT) == 1 && view.countItem(Items.POTATO) == 0, "Linked care swept other pots");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void linkedPotRespectsProtectedSuppliesAndKeepsPartialWater(GameTestHelper h) {
        var c = crew(h);
        var level = h.getLevel();
        var field = c.golem.field;
        var chosen = pot(h, c.golem.blockPosition().east());
        c.kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false);
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        chosen.setLock(new ItemStack(Items.WHEAT_SEEDS));
        var dirt = new ItemStack(Items.DIRT);
        c.kit.table().depositDrawer(-1, dirt.copyWithCount(64), false);
        c.kit.table().setReserveStacks(dirt, 1);
        h.assertTrue(!field.potNeedsWork(chosen) && !field.workPot(c.owner, level, chosen)
                && chosen.soil().isEmpty(), "Protected dirt was offered for pot care");
        c.kit.cargo.setStackInSlot(0, dirt.copy());
        c.kit.cargo.setStackInSlot(1, new ItemStack(Items.WHEAT_SEEDS));
        c.kit.cargo.setStackInSlot(2, new ItemStack(Items.WATER_BUCKET));
        chosen.pour(200);
        h.assertTrue(field.workPot(c.owner, level, chosen) && field.workPot(c.owner, level, chosen)
                && chosen.soilOk() && chosen.planted() && c.kit.table().countItem(Items.DIRT) == 64,
                "Did not plant from unreserved supplies");
        h.assertTrue(!field.potNeedsWork(chosen) && !field.workPot(c.owner, level, chosen)
                && chosen.water() == 200 && c.kit.stock().view().countItem(Items.WATER_BUCKET) == 1,
                "A partial tank wasted a bucket");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void linkedPotUsesOnlySurplusRefineryWaterThenBasin(GameTestHelper h) {
        var c = crew(h);
        var chosen = pot(h, c.golem.blockPosition().east());
        chosen.setSoil(new ItemStack(Items.DIRT));
        h.assertTrue(chosen.plant(new ItemStack(Items.WHEAT_SEEDS)), "could not plant the test pot");
        c.kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), false);
        c.kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false);
        c.kit.fit(new ItemStack(ToolmakingContent.MODULE.get()), false);
        c.kit.fit(com.simibubi.create.AllBlocks.FLUID_TANK.asStack(), false);
        var water = c.kit.refinery().water;
        int reserve = AdvancedRefineryEntity.OPERATING;
        water.fill(new FluidStack(Fluids.WATER, reserve + 250), FluidAction.EXECUTE);
        c.kit.basin.fill(new FluidStack(Fluids.WATER, 100), FluidAction.EXECUTE);
        var field = c.golem.field;
        h.assertTrue(field.workPot(c.owner, h.getLevel(), chosen) && chosen.water() == 250
                && water.getFluidAmount() == reserve, "irrigation consumed the refinery operating charge");
        h.assertTrue(field.workPot(c.owner, h.getLevel(), chosen) && chosen.water() == 350
                && water.getFluidAmount() == reserve && !field.potNeedsWork(chosen), "basin fallback did not stop at the reserve");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void everyFollowModeDefendsAndSkeletonsReceiveTheHeatLaser(GameTestHelper h) {
        var c = crew(h);
        var zombie = EntityType.ZOMBIE.create(h.getLevel());
        zombie.setNoAi(true);
        zombie.moveTo(c.golem.position().add(1, 0, 0));
        h.getLevel().addFreshEntity(zombie);
        for (int mode = 0; mode < CompanionGolem.Mode.values().length; mode++) {
            c.golem.selectMode(mode);
            c.golem.tickCount += 25;
            zombie.invulnerableTime = 0;
            float before = zombie.getHealth();
            h.assertTrue(c.golem.defend(c.owner) && zombie.getHealth() < before, "Mode " + mode + " ignored a hostile");
        }
        zombie.discard();
        var skeleton = EntityType.SKELETON.create(h.getLevel());
        skeleton.setNoAi(true);
        skeleton.moveTo(c.golem.position().add(4, 0, 0));
        h.getLevel().addFreshEntity(skeleton);
        var heat = c.kit.save();
        heat.putInt("Heat", 1000);
        c.kit.load(heat);
        c.golem.tickCount += 25;
        float before = skeleton.getHealth();
        h.assertTrue(c.golem.defend(c.owner) && skeleton.getHealth() < before && c.kit.heat() == 800,
                "Skeleton did not receive the ranged heat laser");
        c.golem.defend(c.owner);
        h.assertTrue(c.kit.heat() == 800, "Cooldown spent another shot");
        skeleton.discard();
        h.succeed();
    }
}
