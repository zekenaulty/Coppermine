package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FoundryCycleGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos CENTER = new BlockPos(3, 2, 3);

    private static ServerPlayer player(GameTestHelper h, BlockPos center) {
        var p = IntegratedKilnGameTests.actor(h, center);
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        return p;
    }

    private static void fill(GameTestHelper h, ServerPlayer p, FoundryEntity machine) {
        var left = machine.getBlockPos().west(2);
        var mold = new ItemStack(FoundryContent.MOLD.get());
        mold.set(DataComponents.CUSTOM_NAME, Component.literal("Workshop mold"));
        p.setItemInHand(HAND, mold);
        h.assertTrue(machine.mold(p, HAND) && p.getMainHandItem().isEmpty(), "mold was not taken once");
        p.setItemInHand(HAND, new ItemStack(Items.IRON_BLOCK, 5));
        h.assertTrue(machine.service(p, HAND, left) && p.getMainHandItem().getCount() == 1
                && !machine.service(p, HAND, left), "wrong metal limit");
        h.assertTrue(!machine.pour(p) && machine.charge().iron() == 4, "dry mold spent iron");
        p.setItemInHand(HAND, new ItemStack(Items.WATER_BUCKET));
        h.assertTrue(machine.service(p, HAND, left) && p.getMainHandItem().is(Items.BUCKET)
                && machine.charge().ready(), "missing bucket or charge");
        p.setItemInHand(HAND, ItemStack.EMPTY);
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void onePaidBatchSurvivesTwoLoadsAndRejectsConflictingRecords(GameTestHelper h) {
        var regs = h.getLevel().registryAccess();
        var job = new FoundryCharge();
        h.assertTrue(job.fit(new ItemStack(FoundryContent.MOLD.get())) && job.bucket(true)
                && job.addIron(new ItemStack(Items.IRON_BLOCK, 3)) == 3 && !job.pour(), "short load started");
        var named = new ItemStack(Items.IRON_BLOCK);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Do not melt"));
        h.assertTrue(job.addIron(named) == 0 && job.addIron(new ItemStack(Items.IRON_BLOCK)) == 1
                && job.pour() && !job.pour(), "double start or component loss");
        for (int i = 0; i < 63; i++) job.advance(32, true);
        for (int i = 0; i < 80; i++) job.advance(32, false);
        h.assertTrue(job.heat() == 63 && job.travel() == 0 && !job.bucket(false)
                && job.take(true).isEmpty() && job.unfit().isEmpty(), "cached heat or early withdrawal");
        var first = job.save(regs);
        job = FoundryCharge.load(first, regs);
        h.assertTrue(job.save(regs).equals(first), "melt checkpoint changed");
        job.advance(32, true);
        for (int i = 0; i < 75; i++) job.advance(-32, false);
        h.assertTrue(job.phase() == FoundryCharge.Phase.QUENCH && job.water() == 1000,
                "tip did not take two shaft turns");
        for (int i = 0; i < 39; i++) job.advance(32, false);
        var second = job.save(regs);
        job = FoundryCharge.load(second, regs);
        h.assertTrue(job.water() == 25 && job.take(true).isEmpty() && job.save(regs).equals(second), "early product");
        job.advance(32, false);
        h.assertTrue(job.full() && job.water() == 0 && job.addIron(new ItemStack(Items.IRON_BLOCK, 4)) == 4
                && job.bucket(true) && !job.pour() && job.iron() == 4 && job.water() == 1000, "full output spent a second batch");
        h.assertTrue(job.take(true).is(FoundryContent.BEDPLATE.get()) && job.take(true).isEmpty() && job.ready(),
                "missing product, second copy or lost mold");
        second.putInt("Iron", 4);
        var bad = FoundryCharge.load(second, regs);
        bad.advance(32, true);
        h.assertTrue(bad.phase() == FoundryCharge.Phase.FAULT && bad.take(true).isEmpty() && bad.save(regs).equals(second),
                "conflicting payment should be retained without releasing output");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void aSmartToolSeatsOnlyAValidFrameAndObserversDoNotReceiveStock(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(CENTER);
        var player = player(h, pos);
        var machine = FoundryStructureGameTests.build(level, pos, Direction.SOUTH);
        var tool = new ItemStack(ToolmakingContent.OMNI_TOOL.get());
        player.setItemInHand(HAND, tool);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, .5), Direction.SOUTH, pos, false);
        level.removeBlock(pos.east(2), false);
        player.gameMode.useItemOn(player, level, tool, HAND, hit);
        h.assertTrue(!machine.formed() && machine.scene() == FoundryScene.LOOSE, "incomplete frame came to life");
        level.setBlockAndUpdate(pos.east(2), FoundryContent.SUPPORT.get().defaultBlockState());
        h.assertTrue(player.gameMode.useItemOn(player, level, tool, HAND, hit).consumesAction()
                && machine.formed() && machine.front() == Direction.SOUTH && tool.getDamageValue() == 0,
                "smart click must form without turning or spending the tool");
        var original = tool.copy();
        player.gameMode.useItemOn(player, level, tool, HAND, hit);
        h.assertTrue(machine.formed() && machine.front() == Direction.SOUTH && ItemStack.matches(tool, original)
                && !FoundryContent.FOUNDRY.get().onWrenched(machine.getBlockState(),
                new net.minecraft.world.item.context.UseOnContext(player, HAND, hit)).consumesAction(),
                "repeated commissioning or a refused turn earned wrench credit");
        fill(h, player, machine);
        var packet = machine.getUpdateTag(level.registryAccess());
        var scene = FoundryScene.read(packet.getCompound("Aisle"));
        for (var key : java.util.List.of("Stage", "Status")) {
            var invalid = scene.write();
            invalid.putString(key, "UNKNOWN");
            h.assertTrue(FoundryScene.read(invalid) == FoundryScene.LOOSE, "unknown observer state broke the scene");
        }
        h.assertTrue(!packet.contains("Charge") && !packet.contains("Operator") && scene.mold() && scene.iron() == 4
                && scene.water() == 1000 && scene.equals(machine.scene()), "observer stock missing or private data copied");
        // An observer can start tracking and the operator can release before the first thermal tick.
        var reload = new FoundryEntity(pos, machine.getBlockState());
        reload.setLevel(level);
        reload.loadWithComponents(machine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(reload.scene().equals(FoundryScene.read(reload.getUpdateTag(level.registryAccess()).getCompound("Aisle")))
                && reload.scene().mold() && reload.scene().stopped(), "reload cache lost the commissioned scene");
        machine.unform();
        h.assertTrue(machine.scene() == FoundryScene.LOOSE && machine.charge().ready(), "release lost the charge");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void interruptedPourKeepsItsAngleButLosesTheStream(GameTestHelper h) {
        var job = new FoundryCharge();
        job.fit(new ItemStack(FoundryContent.MOLD.get()));
        job.addIron(new ItemStack(Items.IRON_BLOCK, 4));
        h.assertTrue(job.bucket(true) && job.pour(), "reservation failed");
        for (int i = 0; i < 64; i++) job.advance(8, true);
        for (int i = 0; i < 150; i++) job.advance(8, false);
        var view = FoundryScene.of(job, FoundryEntity.Status.TIP, FoundryCharge.TURN);
        h.assertTrue(view.pouring() && view.tipped() == .5f && view.melted() == 1, "wrong half-pour");
        job = FoundryCharge.load(job.save(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        for (var fault : new FoundryEntity.Status[]{FoundryEntity.Status.DRIVE, FoundryEntity.Status.COLD,
                FoundryEntity.Status.STRUCTURE, FoundryEntity.Status.SIGNAL}) {
            var frozen = FoundryScene.read(FoundryScene.of(job, fault, FoundryCharge.TURN).write());
            h.assertTrue(frozen.stopped() && !frozen.pouring() && frozen.tipped() == view.tipped()
                    && frozen.stage() == view.stage() && frozen.reservoir() == 1, "lost paid position on " + fault);
        }
        for (int i = 0; i < 170; i++) job.advance(8, false);
        var cooling = FoundryScene.of(job, FoundryEntity.Status.QUENCH, FoundryCharge.TURN);
        h.assertTrue(cooling.stage() == FoundryScene.Stage.COOLING && cooling.reservoir() == .5f
                && !cooling.pouring() && job.take(true).isEmpty(), "mid-quench casting escaped");
        for (int i = 0; i < 20; i++) job.advance(8, false);
        var finished = FoundryScene.of(job, FoundryEntity.Status.OUTPUT, FoundryCharge.TURN);
        h.assertTrue(finished.stage() == FoundryScene.Stage.READY && finished.water() == 0
                && job.take(true).is(FoundryContent.BEDPLATE.get()) && job.take(true).isEmpty(),
                "wrong final view or duplicate output");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry", timeoutTicks = 1100)
    public static void aRealShaftAndOneHearthCastWithoutARefineryAndPauseWithoutDuplicating(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(CENTER);
        var p = player(h, pos);
        var e = FoundryStructureGameTests.build(level, pos, Direction.SOUTH);
        h.assertTrue(e.form(p), "plain starter structure failed");
        fill(h, p, e);
        h.assertTrue(!e.pour(p), "no shaft turn");
        var drive = pos.north(2);
        level.setBlockAndUpdate(drive, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
        var motor = (CreativeMotorBlockEntity)level.getBlockEntity(drive);
        motor.generatedSpeed.setValue(32);
        var regs = level.registryAccess();
        var saved = new net.minecraft.nbt.CompoundTag[1];
        var panel = new FoundryMenu(1, p.getInventory(), e);
        h.startSequence().thenIdle(70).thenExecuteFor(20, () -> {
            h.assertTrue(panel.hot() && panel.status() == FoundryEntity.Status.READY,
                    "continuous service showed a false stop on the Pour panel");
        }).thenExecute(() -> {
            h.assertTrue(e.commissioned() && e.hot() && Math.abs(e.getSpeed()) == 32 && e.pour(p) && !e.pour(p),
                    "paid starter pour failed: " + e.status() + " at " + e.getSpeed());
        }).thenIdle(100).thenExecute(() -> {
            h.assertTrue(e.charge().heat() == 10, "expected ten fresh thermal deliveries, got " + e.charge().heat());
            level.removeBlock(pos.east(2), false);
            saved[0] = e.charge().save(regs);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(e.charge().save(regs).equals(saved[0]) && !e.service(p, HAND, pos.east(2)), "missing end advanced");
            level.setBlockAndUpdate(pos.east(2), FoundryContent.SUPPORT.get().defaultBlockState());
            level.setBlockAndUpdate(pos.below(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(!e.hot() && !panel.hot() && panel.status() != FoundryEntity.Status.READY
                    && e.charge().save(regs).equals(saved[0]), "stale hearth counted as paid heat");
            level.removeBlock(pos.below(2), false);
            level.removeBlock(drive, false);
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(e.getSpeed() == 0 && e.charge().save(regs).equals(saved[0]), "motionless shaft advanced");
            level.setBlockAndUpdate(drive, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
            ((CreativeMotorBlockEntity)level.getBlockEntity(drive)).generatedSpeed.setValue(32);
        }).thenIdle(710).thenExecute(() -> {
            h.assertTrue(e.charge().full() && e.charge().water() == 0 && e.charge().iron() == 0, "missing cooled product: " + e.status());
            p.setItemInHand(HAND, new ItemStack(Items.COBBLESTONE, 64));
            h.assertTrue(!e.service(p, HAND, pos.east(2)) && e.charge().full(), "occupied hand lost the casting");
            p.setItemInHand(HAND, ItemStack.EMPTY);
            h.assertTrue(e.service(p, HAND, pos.east(2)) && p.getMainHandItem().is(FoundryContent.BEDPLATE.get()),
                    "no bedplate at discharge");
            p.setItemInHand(HAND, ItemStack.EMPTY);
            h.assertTrue(!e.service(p, HAND, pos.east(2)) && e.mold(p, HAND)
                    && p.getMainHandItem().getHoverName().getString().equals("Workshop mold") && !e.charge().loaded(),
                    "duplicate or named mold lost");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void packingTheControllerPreservesTheChargeButNeverAStaleMenu(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(CENTER);
        var e = FoundryStructureGameTests.build(level, pos, Direction.SOUTH);
        var p = player(h, pos);
        h.assertTrue(e.form(p), "form");
        fill(h, p, e);
        // Isolate packing mid-tip. The separate full-cycle test pays for every tick from real service.
        h.assertTrue(e.charge().pour(), "reservation");
        for (int i = 0; i < 65; i++) e.charge().advance(32, true);
        var menu = new FoundryMenu(1, p.getInventory(), e);
        p.containerMenu = menu;
        var before = e.charge().save(level.registryAccess());
        h.assertTrue(menu.stillValid(p) && p.gameMode.destroyBlock(pos), "could not pack in Survival");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(FoundryContent.FOUNDRY.get().asItem())
                && drops.getFirst().getItem().has(FanModuleContent.CARGO.get()), "packed once, with no loose duplicate");
        var kit = drops.getFirst().getItem();
        drops.getFirst().discard();
        p.setYRot(180);
        p.setItemInHand(HAND, kit);
        var face = new BlockHitResult(Vec3.atCenterOf(pos.west()).add(.5, 0, 0), Direction.EAST, pos.west(), false);
        h.assertTrue(kit.getMaxStackSize() == 1 && p.gameMode.useItemOn(p, level, kit, HAND, face).consumesAction()
                && p.getMainHandItem().isEmpty(), "placement did not spend the one packed controller");
        var moved = (FoundryEntity)level.getBlockEntity(pos);
        h.assertTrue(!menu.stillValid(p) && !menu.clickMenuButton(p, FoundryMenu.RELEASE) && !e.service(p, HAND, pos.east(2))
                && !moved.formed() && !moved.hot() && moved.charge().save(level.registryAccess()).equals(before),
                "stale access or paid work changed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void bedplateInstallationRequiresBothEndsAndAnActualAdvancedRefinery(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(CENTER);
        var p = player(h, pos);
        var left = pos.west(2);
        var right = pos.east(2);
        level.setBlockAndUpdate(left, FoundryContent.SUPPORT.get().defaultBlockState());
        level.setBlockAndUpdate(right, FoundryContent.SUPPORT.get().defaultBlockState());
        var seat = (FoundrySupportEntity)level.getBlockEntity(left);
        var plate = new ItemStack(FoundryContent.BEDPLATE.get());
        plate.set(DataComponents.CUSTOM_NAME, Component.literal("Single casting"));
        p.setItemInHand(HAND, plate.copy());
        h.assertTrue(!seat.install(p, HAND) && ItemStack.matches(plate, p.getMainHandItem()), "no refinery");
        level.setBlockAndUpdate(pos, AdvancedWorksContent.REFINERY.get().defaultBlockState().setValue(DryRefinerBlock.FACING, Direction.SOUTH));
        level.removeBlock(right, false);
        h.assertTrue(!seat.install(p, HAND), "missing second support");
        level.setBlockAndUpdate(right, FoundryContent.SUPPORT.get().defaultBlockState());
        p.setItemInHand(HAND, new ItemStack(Items.IRON_BLOCK, 2));
        h.assertTrue(!seat.install(p, HAND), "two pieces passed as a single bed");
        p.setItemInHand(HAND, plate.copy());
        var works = (AdvancedRefineryEntity)level.getBlockEntity(pos);
        var before = works.saveCustomOnly(level.registryAccess());
        h.assertTrue(seat.install(p, HAND) && p.getMainHandItem().isEmpty() && seat.hasBedplate()
                && !seat.install(p, HAND) && before.equals(works.saveCustomOnly(level.registryAccess())),
                "seat did not consume once or rewrote the existing refinery");
        seat.loadWithComponents(seat.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(ItemStack.matches(plate, seat.detach()) && seat.detach().isEmpty(), "reloaded plate lost or duplicated");
        h.succeed();
    }
}
