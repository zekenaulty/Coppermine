package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RefineryHallGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        var p = IntegratedKilnGameTests.actor(h, pos);
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        return p;
    }

    private static AdvancedRefineryEntity plant(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var level = h.getLevel();
        level.setBlockAndUpdate(pos, AdvancedWorksContent.REFINERY.get().defaultBlockState()
                .setValue(DryRefinerBlock.FACING, Direction.SOUTH));
        return (AdvancedRefineryEntity) level.getBlockEntity(pos);
    }

    private static RefineryHallMenu seat(GameTestHelper h, AdvancedRefineryEntity plant, ServerPlayer p) {
        var level = h.getLevel();
        var frame = plant.hall.frame(level);
        for (var end : List.of(frame.left(), frame.right()))
            level.setBlockAndUpdate(end, FoundryContent.SUPPORT.get().defaultBlockState());
        var left = (FoundrySupportEntity)level.getBlockEntity(frame.left());
        var right = (FoundrySupportEntity)level.getBlockEntity(frame.right());
        p.setItemInHand(HAND, new ItemStack(FoundryContent.BEDPLATE.get()));
        h.assertTrue(left.install(p, HAND) && p.getMainHandItem().isEmpty()
                && RefineryHallFrame.controller(level, frame.right()) == plant, "left seat or right controls");
        var menu = new RefineryHallMenu(3, p.getInventory(), plant, right);
        p.containerMenu = menu;
        return menu;
    }

    private static void stock(GameTestHelper h, ProjectTableEntity table, List<ItemStack> bill) {
        for (var stack : bill) h.assertTrue(table.depositDrawer(-1, stack.copy(), false).isEmpty(), "drawer full");
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void eachProfileSavesOnlyTheTwoEndTrimsAndPaysNoProtectedStock(GameTestHelper h) {
        var plant = plant(h);
        var table = plant.table();
        var regs = h.getLevel().registryAccess();
        var bill = RefineryHallBill.inputs(IndustrialProfile.active(h.getLevel().getServer()));
        h.assertTrue(RefineryHallBill.matchesRecipe(h.getLevel(), bill), "profile and live conduit recipe disagree");
        for (var profile : IndustrialProfile.values()) {
            var supplies = RefineryHallBill.inputs(profile);
            boolean extra = profile == IndustrialProfile.EXPERT || profile == IndustrialProfile.EXTREME;
            h.assertTrue(supplies.size() == (extra ? 7 : 5) && supplies.getFirst().getCount()
                    == (profile == IndustrialProfile.NORMAL ? 14 : 6) && supplies.get(1).getCount() == 8
                    && supplies.stream().skip(2).allMatch(s -> !s.isEmpty() && s.getCount() == 4), "wrong bill " + profile);
            var trial = table.scratch();
            stock(h, trial, supplies);
            var last = supplies.getLast();
            trial.setReserveStacks(last, 1);
            var before = trial.saveWithoutMetadata(regs);
            var job = new RefineryHallJob();
            h.assertTrue(job.start(trial, supplies) == supplies.size() - 1 && job.empty()
                    && trial.saveWithoutMetadata(regs).equals(before), "short or reserved last ingredient spent earlier ones");
            trial.setReserveStacks(last, 0);
            h.assertTrue(job.start(trial, supplies) == -1 && trial.isEmpty(), "full debit " + profile);
            for (int i = 0; i < 74; i++) job.turn(-64);
            h.assertTrue(!job.deliver(trial), "early output");
            job.turn(-64);
            h.assertTrue(job.deliver(trial) && !job.deliver(trial)
                    && trial.physicalSupply(RefineryHallBill.output()) == 32, "missing or duplicate batch");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void thirtyOneSpacesHoldTheEntireLotAcrossReopenEvenWithOverflowEnabled(GameTestHelper h) {
        var plant = plant(h);
        var table = plant.table();
        var bill = RefineryHallBill.inputs(IndustrialProfile.NORMAL);
        stock(h, table, bill);
        var job = plant.hall.job;
        h.assertTrue(job.start(table, bill) == -1, "payment");
        for (int i = 0; i < 75; i++) job.turn(64);
        var output = RefineryHallBill.output();
        for (int i = 0; i < 3; i++) stock(h, table, List.of(output.copyWithCount(64)));
        stock(h, table, List.of(output.copyWithCount(33)));
        for (int i = 1; i < table.drawerSlots(); i++) {
            var item = new ItemStack(Items.STICK);
            item.set(DataComponents.CUSTOM_NAME, Component.literal("Row " + i));
            stock(h, table, List.of(item));
        }
        h.assertTrue(table.physicalSupply(output) == 225 && !job.deliver(table)
                && job.ready() && table.physicalSupply(output) == 225, "partial batch escaped");
        var regs = h.getLevel().registryAccess();
        var reload = new AdvancedRefineryEntity(plant.getBlockPos(), plant.getBlockState());
        reload.setLevel(h.getLevel());
        reload.loadWithComponents(plant.saveWithFullMetadata(regs), regs);
        var drawer = reload.table();
        h.assertTrue(!reload.hall.job.deliver(drawer) && drawer.physicalSupply(output) == 225
                && drawer.tryWithdrawMatching(s -> s.is(output.getItem()), 1).getCount() == 1
                && reload.hall.job.deliver(drawer) && drawer.physicalSupply(output) == 256
                && !reload.hall.job.deliver(drawer), "held lot did not settle once");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void aPackedDrawCanBePlacedButCannotBeStrandedInPermanentEquipment(GameTestHelper h) {
        var plant = plant(h);
        var pos = plant.getBlockPos();
        var p = player(h, pos);
        var menu = seat(h, plant, p);
        h.assertTrue(menu.clickMenuButton(p, RefineryHallMenu.FORM), "form");
        var bill = RefineryHallBill.inputs(IndustrialProfile.NORMAL);
        stock(h, plant.table(), bill);
        var job = plant.hall.job;
        h.assertTrue(job.start(plant.table(), bill) == -1, "start");
        job.turn(240);
        var kit = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        kit.applyComponents(plant.collectComponents());
        var saved = kit.copy();
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltWorkshopGameTests.socket(belt);
        var beltBefore = belt.copy();
        var golem = CompanionContent.TYPE.get().create(h.getLevel());
        golem.deploy(p, new ItemStack(CompanionContent.COMPANION.get()));
        h.assertTrue(RefineryHallJob.packed(kit) && !plant.canResetMachine() && BeltWorkshop.fit(belt, kit, p) == 0
                && ItemStack.matches(beltBefore, belt) && golem.workshop().fit(kit, false) == 0
                && golem.workshop().refinery() == null && ItemStack.matches(saved, kit), "portable install stranded stock");
        var moved = new AdvancedRefineryEntity(pos.east(), plant.getBlockState());
        moved.setLevel(h.getLevel());
        moved.applyComponentsFromItemStack(kit);
        h.assertTrue(moved.hall.job.progress() == 5 && !moved.hall.formed() && !moved.canResetMachine(),
                "paid work or position leaked through packing");
        var regs = h.getLevel().registryAccess();
        moved.loadWithComponents(plant.saveWithFullMetadata(regs), regs);
        h.assertTrue(!moved.hall.formed() && moved.hall.job.progress() == 5, "automatically formed at another site");
        var same = new AdvancedRefineryEntity(pos, plant.getBlockState());
        same.loadWithComponents(plant.saveWithFullMetadata(regs), regs);
        same.setLevel(h.getLevel());
        h.assertTrue(same.hall.formed() && same.hall.job.progress() == 5, "unchanged site lost its drive");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void aBlockedRailAndAStaleEndCannotFormOrChangeThePlant(GameTestHelper h) {
        var level = h.getLevel();
        var plant = plant(h);
        var center = plant.getBlockPos();
        var p = player(h, center);
        var menu = seat(h, plant, p);
        var obstruction = center.north().above();
        level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
        var fault = plant.hall.frame(level).inspect(p.getUUID(), p);
        h.assertTrue(fault != null && fault.pos().equals(obstruction)
                && !menu.clickMenuButton(p, RefineryHallMenu.FORM) && !plant.hall.formed(), "blocked rail commissioned");
        level.removeBlock(obstruction, false);
        var right = center.east(2);
        var old = (FoundrySupportEntity)level.getBlockEntity(right);
        var panel = new RefineryHallMenu(4, p.getInventory(), plant, old);
        p.containerMenu = panel;
        float initial = plant.calculateStressApplied();
        h.assertTrue(panel.clickMenuButton(p, RefineryHallMenu.FORM) && !panel.clickMenuButton(p, RefineryHallMenu.DRAW)
                && plant.calculateStressApplied() > initial, "idle drive drew a lot or missed the extra stress");
        level.removeBlock(right, false);
        level.setBlockAndUpdate(right, FoundryContent.SUPPORT.get().defaultBlockState());
        h.assertTrue(!panel.stillValid(p) && !panel.clickMenuButton(p, RefineryHallMenu.RELEASE)
                && plant.hall.formed(), "replaced support still controlled the drive");
        var packet = plant.getUpdateTag(level.registryAccess());
        h.assertTrue(packet.getBoolean("HallCoupled") && !packet.contains("RefineryHall")
                && !packet.getCompound("CopperlineRefiner").contains("HallDraw"),
                "observer needs the drive flag without private Hall records");
        var neighbor = center.offset(3, 0, -3);
        var overlap = IndustrialClearance.overlap(level, neighbor, IndustrialClearance.foundry(neighbor, Direction.EAST));
        h.assertTrue(overlap != null && overlap.pos().equals(center), "a Foundry could claim the Hall's rear corner");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void hallAccessFollowsTheRailEvenWhenTheOperatorLeaves(GameTestHelper h) {
        var level = h.getLevel();
        var plant = plant(h);
        var center = plant.getBlockPos();
        var owner = player(h, center);
        var neighbor = player(h, center);
        CommissionRewardGameTests.login(owner);
        CommissionRewardGameTests.login(neighbor);
        var manager = FTBChunksAPI.api().getManager();
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var frame = plant.hall.frame(level);
        var chunk = new ChunkDimPos(level, frame.right().north());
        h.assertTrue(manager.getChunk(chunk) == null, "fixture already claimed");
        try {
            level.addNewPlayer(owner);
            var menu = seat(h, plant, owner);
            h.assertTrue(manager.getOrCreateData(owner).claim(source, chunk, false).isSuccess(), "claim the rail");
            h.assertTrue(menu.clickMenuButton(owner, RefineryHallMenu.FORM), "owner denied");
            owner.setServerLevel(level.getServer().getLevel(Level.NETHER));
            h.assertTrue(frame.inspect(owner.getUUID(), null) == null, "authorized operator changed dimension");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "claim transfer");
            h.assertTrue(frame.inspect(owner.getUUID(), null) != null, "off-site owner bypassed the new claim");
            owner.setServerLevel(level);
            h.assertTrue(frame.inspect(owner.getUUID(), null) != null
                    && !menu.clickMenuButton(owner, RefineryHallMenu.RELEASE) && plant.hall.formed(),
                    "local operator bypassed the new claim");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(menu.clickMenuButton(owner, RefineryHallMenu.RELEASE)
                    && !plant.getUpdateTag(level.registryAccess()).getBoolean("HallCoupled"), "release left a drive");
        } finally {
            owner.setServerLevel(level);
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
            teams.playerLoggedOut(owner);
            teams.playerLoggedOut(neighbor);
            level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall", timeoutTicks = 160)
    public static void oneShotShortageClearsOnRefillWithoutBuyingAnOrder(GameTestHelper h) {
        var plant = plant(h);
        var pos = plant.getBlockPos();
        var p = player(h, pos);
        var menu = seat(h, plant, p);
        var level = h.getLevel();
        var bill = RefineryHallBill.inputs(IndustrialProfile.active(level.getServer()));
        level.setBlockAndUpdate(pos.below(), SolarThermalContent.HEARTH.get().defaultBlockState());
        h.assertTrue(menu.clickMenuButton(p, RefineryHallMenu.FORM), "could not engage empty drive");
        RollCrusherGameTests.motor(level, pos.north(), Direction.SOUTH, 64);
        h.startSequence().thenIdle(60).thenExecute(() -> {
            h.assertTrue(!menu.clickMenuButton(p, RefineryHallMenu.DRAW) && menu.missing() == 0, "missing sheets");
            stock(h, plant.table(), List.of(bill.getFirst()));
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(menu.missing() == 1, "shortage did not move to alloy");
            stock(h, plant.table(), bill.subList(1, bill.size()));
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(menu.missing() == -1 && menu.status() == RefineryHall.Status.READY && !menu.paid()
                    && bill.stream().allMatch(s -> plant.table().availableSupply(s) == s.getCount()), "refill spent or stale");
            h.assertTrue(menu.clickMenuButton(p, RefineryHallMenu.DRAW) && menu.paid(), "single draw did not retry");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall", timeoutTicks = 350)
    public static void drawAndGridShareARealDriveWithoutSharingProgressOrPayingTwice(GameTestHelper h) {
        var level = h.getLevel();
        var plant = plant(h);
        var pos = plant.getBlockPos();
        var p = player(h, pos);
        var q = player(h, pos);
        var menu = seat(h, plant, p);
        var end = (FoundrySupportEntity)level.getBlockEntity(pos.east(2));
        var other = new RefineryHallMenu(5, q.getInventory(), plant, end);
        q.containerMenu = other;
        var table = plant.table();
        h.assertTrue(table.installModule(new ItemStack(GridCraftingContent.MODULE.get()))
                && plant.feedCrafters(9) == 9, "lost mechanical grid");
        plant.craftGrid.setStackInSlot(0, new ItemStack(Items.OAK_LOG));
        h.assertTrue(plant.craft(false) == null && plant.crafting(), "pre-existing job");
        var bill = RefineryHallBill.inputs(IndustrialProfile.active(level.getServer()));
        stock(h, table, bill);
        stock(h, table, bill);
        level.setBlockAndUpdate(pos.below(), SolarThermalContent.HEARTH.get().defaultBlockState());
        h.assertTrue(menu.clickMenuButton(p, RefineryHallMenu.FORM) && plant.crafting(), "forming replaced the job");
        RollCrusherGameTests.motor(level, pos.north(), Direction.SOUTH, 64);
        var held = new CompoundTag();
        h.startSequence().thenIdle(60).thenExecute(() -> {
            h.assertTrue(plant.gridCrafts() == 1 && plant.craftOut.getStackInSlot(0).is(Items.OAK_PLANKS)
                    && plant.crafters() == 9 && plant.hall.commissioned(), "compact work or dry test lost");
            level.setBlockAndUpdate(pos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(!menu.clickMenuButton(p, RefineryHallMenu.DRAW) && plant.hall.job.empty(), "live pause ignored");
            level.removeBlock(pos.south(), false);
            h.assertTrue(menu.clickMenuButton(p, RefineryHallMenu.DRAW)
                    && !other.clickMenuButton(q, RefineryHallMenu.DRAW)
                    && menu.clickMenuButton(p, RefineryHallMenu.REPEAT), "start was not exclusive");
        }).thenIdle(26).thenExecute(() -> {
            h.assertTrue(plant.hall.job.progress() > 0 && !plant.hall.job.ready(), "no draw");
            level.removeBlock(pos.north(), false);
            plant.hall.job.save(held, level.registryAccess());
        }).thenIdle(15).thenExecute(() -> {
            var still = new CompoundTag();
            plant.hall.job.save(still, level.registryAccess());
            h.assertTrue(held.equals(still) && menu.clickMenuButton(p, RefineryHallMenu.STOP), "pause did not hold");
            RollCrusherGameTests.motor(level, pos.north(), Direction.SOUTH, 64);
        }).thenIdle(15).thenExecute(() -> {
            h.assertTrue(!other.clickMenuButton(q, RefineryHallMenu.STOP) && !plant.hall.repeating(),
                    "a second Stop enabled another batch");
            level.setBlockAndUpdate(pos.north().above(), Blocks.STONE.defaultBlockState());
            plant.hall.job.save(held, level.registryAccess());
        }).thenIdle(20).thenExecute(() -> {
            var still = new CompoundTag();
            plant.hall.job.save(still, level.registryAccess());
            h.assertTrue(held.equals(still) && menu.clickMenuButton(p, RefineryHallMenu.RELEASE)
                    && !plant.hall.job.empty() && !plant.hall.formed(), "blocked release lost stock");
            level.removeBlock(pos.north().above(), false);
            h.assertTrue(other.clickMenuButton(q, RefineryHallMenu.FORM), "could not resume");
        }).thenIdle(130).thenExecute(() -> {
            h.assertTrue(plant.hall.job.empty() && table.physicalSupply(RefineryHallBill.output()) == 32
                    && bill.stream().allMatch(stack -> table.physicalSupply(stack) == stack.getCount()),
                    "paid line debited twice or did not finish");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "refinery_hall")
    public static void invalidSavedDrawSurvivesRoundTripWithoutMintingOrResetting(GameTestHelper h) {
        var regs = h.getLevel().registryAccess();
        var plant = plant(h);
        var job = plant.hall.job;
        var module = new CompoundTag();
        module.putString("HallDraw", "unrecognized");
        for (int i = 0; i < 2; i++) {
            job.load(module, regs);
            job.turn(256);
            var after = new CompoundTag();
            job.save(after, regs);
            h.assertTrue(job.fault() && module.equals(after) && !plant.canResetMachine() && !job.deliver(plant.table()),
                    "unreadable job was lost or dispensed");
            var malformed = new CompoundTag();
            malformed.putFloat("Travel", 4800);
            malformed.put("Lot", RefineryHallBill.output().copyWithCount(33).save(regs));
            module.put("HallDraw", malformed);
        }
        h.succeed();
    }
}
