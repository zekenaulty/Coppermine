package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static net.minecraft.world.item.Items.*;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConstructionGolemGameTests {
    private static final String BATCH = "construction_golem";
    private static final BlockPos BENCH = new BlockPos(5, 3, 3);

    private record Site(ServerPlayer owner, BlockPos at, ProjectTableEntity table, ArtisanGolemEntity worker) {
        long count(Item item) { return table.physicalSupply(new ItemStack(item)); }
        CompoundTag plot() { return Blueprints.active(VillageCommissions.ledger(owner)); }
        void reload(GameTestHelper h) {
            var level = h.getLevel();
            var motor = worker.getBlockPos().south();
            level.removeBlock(motor, false);
            worker.loadCustomOnly(worker.saveCustomOnly(level.registryAccess()), level.registryAccess());
            h.runAfterDelay(3, () -> RollCrusherGameTests.motor(level, motor, Direction.NORTH, 256));
        }
        void finish(GameTestHelper h) {
            h.getLevel().removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }
    }

    private static Site station(GameTestHelper h, ServerPlayer p, BlockPos at) {
        CommissionRewardGameTests.login(p);
        h.getLevel().addNewPlayer(p);
        var table = WorkshopPlanningGameTests.table(h, BENCH);
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        return new Site(p, at, table, worker);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void gardenGuideSeparatesPathSoilAndSourceAtEveryBearing(GameTestHelper h) {
        var air = Blocks.AIR.defaultBlockState();
        for (boolean hot : new boolean[]{false, true}) {
            var plan = ConstructionPlan.preset("garden", hot, false);
            for (var facing : Direction.Plane.HORIZONTAL) {
                var cells = plan.oriented(facing);
                var centre = BlockPos.ZERO.relative(facing).relative(facing.getClockWise(), 2);
                int paths = 0, beds = 0, water = 0;
                for (var c : cells) {
                    var pos = c.offset();
                    if (pos.getY() != 0) continue;
                    if (pos.equals(centre)) {
                        h.assertTrue(c.symbol() == 'W' && c.sample().is(hot ? Blocks.SOUL_SAND : Blocks.WATER)
                            && (hot || c.sample().getFluidState().isSource()), "wrong centre " + facing);
                        water++;
                    } else if (pos.closerThan(centre, 2)) {
                        h.assertTrue(c.symbol() == 'O' && c.sample().is(hot ? Blocks.SOUL_SAND : Blocks.FARMLAND)
                            && cells.stream().anyMatch(top -> top.symbol() == 'C' && top.offset().equals(pos.above())),
                            "paved or unplanted bed " + facing);
                        beds++;
                    } else {
                        h.assertTrue(c.symbol() == 'F' && c.sample().is(Blocks.STONE_BRICKS), "missing end path");
                        paths++;
                    }
                }
                h.assertTrue(beds == 8 && paths == 6 && water == 1, "wrong 5 × 3 bill");
            }
        }
        var sand = Blocks.SOUL_SAND.defaultBlockState();
        h.assertTrue(GardenStep.next(sand, air, true) == GardenStep.WART
            && GardenStep.next(sand, Blocks.NETHER_WART.defaultBlockState(), true) == GardenStep.WAIT
            && GardenStep.next(sand, VillageBlueprint.sample('C', true), true) == GardenStep.READY
            && GardenStep.next(Blocks.FARMLAND.defaultBlockState(), air, true) == GardenStep.SAND,
            "ultrawarm beds need wart on soul sand");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void gardenDirectionsFollowTheCropWithoutChangingInspection(GameTestHelper h) {
        var level = h.getLevel();
        var soil = h.absolutePos(new BlockPos(3, 2, 3));
        var cells = ConstructionPlan.preset("garden", false, true).oriented(Direction.EAST);
        var bed = cells.stream().filter(c -> c.symbol() == 'O').findFirst().orElseThrow();
        var top = cells.stream().filter(c -> c.offset().equals(bed.offset().above())).findFirst().orElseThrow();
        level.setBlockAndUpdate(soil, Blocks.STONE_BRICKS.defaultBlockState());
        h.assertTrue(bed.matches(level, soil) && !GardenStep.prepared(level, soil) && !top.matches(level, soil.above())
            && GardenStep.at(level, soil) == GardenStep.PAVED, "old paving score changed or accepted as a bed");
        level.setBlockAndUpdate(soil, Blocks.DIRT.defaultBlockState());
        h.assertTrue(GardenStep.at(level, soil) == GardenStep.TILL, "till the dirt");
        level.setBlockAndUpdate(soil, bed.sample());
        h.assertTrue(GardenStep.at(level, soil) == GardenStep.PLANT && GardenStep.prepared(level, soil) && !bed.matches(level, soil),
            "bare farmland should prompt planting without granting credit");
        level.setBlockAndUpdate(soil.above(), Blocks.CARROTS.defaultBlockState());
        h.assertTrue(GardenStep.at(level, soil) == GardenStep.WAIT && bed.matches(level, soil)
            && !top.matches(level, soil.above()), "young crop counted or needs replacing");
        level.setBlockAndUpdate(soil.above(), Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7));
        h.assertTrue(GardenStep.at(level, soil) == GardenStep.READY && top.matches(level, soil.above()),
            "mature alternative crop rejected");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void learnedGardenLeavesEightEmptyBedsForTheOwner(GameTestHelper h) {
        var level = h.getLevel();
        var player = VillageBoardGameTests.viewer(level, "GardenBuilder");
        var at = h.absolutePos(new BlockPos(8, 3, 6));
        player.setPos(at.getX() + .5, at.getY() + 1, at.getZ() - .5);
        var s = station(h, player, at);
        Blueprints.learn(player, "garden", VillageBlueprint.GARDEN.title);
        var bill = SchematicShelf.catalog(player).getList("Rows", 10).getCompound(0).getList("Materials", 8).toString();
        h.assertTrue(bill.contains("8 × farmland") && bill.contains("8 × ripe crop") && bill.contains("6 × floor")
            && bill.contains("1 × water source"), "wrong learned bill " + bill);
        player.getInventory().add(new ItemStack(PAPER));
        player.getInventory().add(new ItemStack(INK_SAC));
        h.assertTrue(SchematicShelf.print(player, s.table.getBlockPos(), "garden").startsWith("Personal blueprint"),
            "could not print garden");
        var sheet = player.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        level.setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
        h.assertTrue(Blueprints.place(player, sheet, at, Direction.EAST), "could not place learned garden");
        level.removeBlock(at, false);
        put(s.table, "minecraft:stone_bricks", 14);
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(BRICK));
        var job = ConstructionJob.assign(player, s.worker, s.table);
        for (int i = 0; i < 14; i++) job.advance(player, s.worker, s.table);
        for (var cell : VillageBlueprint.GARDEN.cells(at.above(), Direction.EAST))
            if (cell.symbol() == 'F') h.assertTrue(level.getBlockState(cell.pos()).is(Blocks.STONE_BRICKS), "missing path");
            else h.assertTrue(level.isEmptyBlock(cell.pos()), "automatically paved a growing or water position");
        h.assertTrue(s.count(STONE_BRICKS) == 8 && !s.plot().isEmpty(), "wrong charge or premature completion");
        s.finish(h);
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pavilionArtisanPaysForTheShellAndLeavesFixturesAlone(GameTestHelper h) {
        var level = h.getLevel();
        var player = VillageBoardGameTests.viewer(level, "Timber");
        var at = h.absolutePos(new BlockPos(8, 3, 6));
        player.setPos(at.getX() + .5, at.getY() + 1, at.getZ() - .5);
        var s = station(h, player, at);
        Blueprints.learn(player, "canopy", VillageBlueprint.CANOPY.title);
        var bill = SchematicShelf.catalog(player).getList("Rows", 10).getCompound(0).getList("Materials", 8).toString();
        h.assertTrue(bill.contains("25 × floor") && bill.contains("12 × fence") && bill.contains("4 × hanging lantern")
            && bill.contains("20 × timber") && bill.contains("21 × lower wooden") && bill.contains("optional"), bill);
        player.getInventory().add(new ItemStack(PAPER));
        player.getInventory().add(new ItemStack(INK_SAC));
        SchematicShelf.print(player, s.table.getBlockPos(), "canopy");
        var sheet = player.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        level.setBlockAndUpdate(at, Blocks.COBBLESTONE.defaultBlockState());
        h.assertTrue(Blueprints.place(player, sheet, at, Direction.EAST), "personal copy refused");
        var bell = at.east(3).south(2).above();
        level.setBlockAndUpdate(bell.below(), Blocks.COBBLESTONE.defaultBlockState());
        level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
        level.setBlockAndUpdate(bell.above(), VillageBoardContent.BOARD.get().defaultBlockState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        level.setBlockAndUpdate(bell.north(), SurveyContent.TABLE.get().defaultBlockState());
        var original = level.getBlockEntity(bell.north());
        put(s.table, "minecraft:cobblestone", 24);
        put(s.table, "minecraft:oak_fence", 13);
        put(s.table, "minecraft:oak_planks", 21);
        put(s.table, "minecraft:spruce_slab", 22);
        put(s.table, "minecraft:lantern", 5);
        var job = ConstructionJob.assign(player, s.worker, s.table);
        String result = "";
        for (int i = 0; i < 80 && !s.plot().isEmpty(); i++) result = job.advance(player, s.worker, s.table);
        h.assertTrue(s.plot().isEmpty() && player.totalExperience == 0 && BuilderSkill.marks(player) == 0
            && !Copperline.data(player).getCompound("Building").contains("Reserves"), "unfinished or paid " + result);
        for (var item : java.util.List.of(COBBLESTONE, OAK_FENCE, OAK_PLANKS, SPRUCE_SLAB, LANTERN))
            h.assertTrue(s.count(item) == 1, "wrong bill for " + item + " left " + s.count(item));
        h.assertTrue(level.getBlockEntity(bell.north()) == original && VillagePavilion.check(level, at, Direction.EAST).furnished(),
            "Artisan damaged a working fixture");
        s.finish(h);
    }

    // Anchored survey with a buried course, a paving block and a clearance check.
    private static Site road(GameTestHelper h) {
        var p = VillageBoardGameTests.viewer(h.getLevel(), "RoadBuilder");
        var at = h.absolutePos(new BlockPos(2, 3, 2));
        p.setPos(at.getX() + .5, at.getY() + 1, at.getZ() + 2.5);
        var s = station(h, p, at);
        var ticket = new CompoundTag();
        var palette = new ListTag();
        for (var block : new net.minecraft.world.level.block.Block[]{Blocks.STONE, Blocks.STONE_BRICKS, Blocks.AIR})
            palette.add(NbtUtils.writeBlockState(block.defaultBlockState()));
        ticket.put("Palette", palette);
        ticket.putIntArray("Cells", new int[]{0,-1,0,0, 0,0,0,1, 0,1,0,2});
        var sheet = Blueprints.print(p, ticket, "Road", false);
        Copperline.child(VillageCommissions.ledger(p), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        h.getLevel().setBlockAndUpdate(at, Blocks.DIRT.defaultBlockState());
        h.assertTrue(Blueprints.place(p, sheet, at, Direction.EAST), "could not anchor road");
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        return s;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void paidCellChecksAccessVetoAssistanceAndPersonalCompletion(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        var at = s.at;
        var side = at.west();
        level.setBlockAndUpdate(side, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(at.below(), Blocks.CHEST.defaultBlockState());
        put(s.table, "minecraft:stone_bricks", 2);
        put(s.table, "minecraft:stone", 1);
        s.worker.assignConstruction(s.owner);
        var job = ConstructionJob.read(s.worker.saveCustomOnly(level.registryAccess()).getCompound("ConstructionJob"));
        h.assertTrue(job != null && job.advance(s.owner, s.worker, s.table).contains("clear")
                && level.getBlockState(at.below()).is(Blocks.CHEST) && level.isEmptyBlock(at), "dug out an obstruction");
        level.setBlockAndUpdate(at.below(), Blocks.AIR.defaultBlockState());
        boolean[] veto = {false};
        Consumer<BlockEvent.EntityPlaceEvent> deny = e -> {
            if (e.getEntity() == s.owner && e.getPos().equals(at.below())) {
                veto[0] = true;
                e.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, deny);
        try { job.advance(s.owner, s.worker, s.table); }
        finally { NeoForge.EVENT_BUS.unregister(deny); }
        h.assertTrue(veto[0] && level.isEmptyBlock(at.below()) && s.count(STONE) == 1, "veto spent stock or changed terrain");
        h.assertTrue(GolemOperator.at(level, UUID.randomUUID()) == null, "missing identity received build authority");
        var away = new GolemOperator(level, s.owner.getUUID(), Copperline.data(s.owner).copy(), true);
        boolean[] awayVeto = {false};
        Consumer<BlockEvent.EntityPlaceEvent> protect = e -> {
            if (e.getEntity() == away && e.getPos().equals(at.below())) {
                awayVeto[0] = ConstructionJob.automatic(e.getBlockSnapshot());
                e.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, protect);
        try { job.advance(away, s.worker, s.table); }
        finally { NeoForge.EVENT_BUS.unregister(protect); }
        h.assertTrue(awayVeto[0] && level.isEmptyBlock(at.below()) && s.count(STONE) == 1
                && away.getInventory().isEmpty() && job.current(job.plot(away)),
                "away placement lost the claim hook, assignment or single refund");
        // Simulate a receipt from a superseded assignment at the same site. It must never
        // consume the new sheet. A repeated login must not pay fallback change twice.
        var previous = job.plot(away).copy();
        previous.putUUID("ConstructionAssignment", UUID.randomUUID());
        GolemOrders.finished(away, previous, true);
        int change = s.owner.getInventory().countItem(COBBLESTONE);
        away.getInventory().add(new ItemStack(COBBLESTONE));
        GolemOrders.returnChange(away);
        for (int i = 0; i < 2; i++) GolemOrders.login(
                new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(s.owner));
        h.assertTrue(job.current(s.plot()) && away.getInventory().isEmpty()
                && s.owner.getInventory().countItem(COBBLESTONE) == change + 1,
                "stale completion consumed the current plot, lost or repeated change");
        job.advance(s.owner, s.worker, s.table);
        h.assertTrue(level.getBlockState(at.below()).is(Blocks.STONE) && level.isEmptyBlock(at) && s.count(STONE) == 0,
                "did not place just the buried cell");
        level.setBlockAndUpdate(at, Blocks.STONE_BRICKS.defaultBlockState());
        job.advance(s.owner, s.worker, s.table);
        h.assertTrue(s.plot().isEmpty() && s.count(STONE_BRICKS) == 2 && s.owner.totalExperience == 0
                && level.getBlockState(side).is(Blocks.GLASS) && level.isEmptyBlock(at.above()), "spent on assisted paving, paid or edited outside site");
        s.finish(h);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 120)
    public static void changedCopyOnSameBuildingRetiresWorkButDeliversPaidBatchOnce(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        level.setBlockAndUpdate(s.at.below(), Blocks.STONE.defaultBlockState());
        var ticket = s.plot().getCompound(Blueprints.PAPER);
        ticket.putUUID("BuildingId", UUID.randomUUID());
        put(s.table, "minecraft:stone", 4);
        s.worker.assignConstruction(s.owner);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.pendingUnits(new ItemStack(STONE_BRICKS)) == 4,
                "no paid bricks · " + s.worker.status())).thenExecute(() -> {
            h.assertTrue(s.count(STONE) == 0, "missing payment");
            ticket.putUUID("Copy", UUID.randomUUID());
            s.reload(h);
        }).thenIdle(45).thenExecute(() -> {
            h.assertTrue(s.count(STONE_BRICKS) == 4 && s.worker.batches() == 1 && level.isEmptyBlock(s.at)
                    && !s.worker.hasPersonalOrder() && !s.plot().isEmpty(), "replacement inherited site or lost paid output · " + s.worker.status());
            s.finish(h);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1450)
    public static void onePoweredArtisanCompletesCommissionFromRawAndUnlocksOnce(GameTestHelper h) {
        var v = VillageBoardGameTests.village(h, "PathBuilder", new BlockPos(13, 3, 9));
        VillageBoardGameTests.resident(h.getLevel(), v.floor().north().above(), net.minecraft.world.entity.npc.VillagerProfession.FARMER);
        var p = v.player();
        var level = h.getLevel();
        level.setBlockAndUpdate(v.floor().north(), Blocks.STONE.defaultBlockState());
        var s = station(h, p, v.floor());
        var kiln = IntegratedKilnGameTests.kiln(h, BENCH.below());
        kiln.setHeatMode(IntegratedKilnEntity.HeatMode.FUEL_ONLY);
        put(s.table, "minecraft:stone_bricks", 11);
        put(s.table, "minecraft:oak_fence", 4);
        put(s.table, "minecraft:lantern", 4);
        put(s.table, "minecraft:cobblestone", 4);
        var data = VillageCommissions.ledger(p);
        h.startSequence().thenIdle(4).thenExecute(() -> {
            for (var c : VillageBlueprint.WALK.cells(s.at.above(), Direction.SOUTH))
                level.setBlockAndUpdate(c.pos(), Blocks.AIR.defaultBlockState());
            h.assertTrue(VillageBoard.accept(p, v.board(), "walk") && VillageBoard.start(p) == 1, "no footpath commission");
            p.setPos(s.at.getX() + 2.5, s.at.getY() + 1, s.at.getZ() - 1.5);
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(BRICK));
            s.worker.assignConstruction(p);
        }).thenIdle(260).thenExecute(() -> {
            h.assertTrue(s.count(COBBLESTONE) == 4 && s.count(STONE_BRICKS) == 0 && s.worker.status().contains("Coal"),
                    "spent without fuel or stalled · " + s.worker.status());
            put(s.table, "minecraft:coal", 1);
        }).thenIdle(85).thenExecute(() -> {
            h.assertTrue(s.count(COBBLESTONE) == 0 && kiln.countItem(COBBLESTONE) == 4 && kiln.furnaceData(0) > 0,
                    "kiln did not start · " + s.worker.status());
            var reg = level.registryAccess();
            kiln.loadCustomOnly(kiln.saveCustomOnly(reg), reg);
            s.reload(h);
            var help = VillageBlueprint.WALK.cells(s.at.above(), Direction.SOUTH).stream()
                    .filter(c -> c.symbol() == 'F' && level.isEmptyBlock(c.pos())).findFirst().orElseThrow();
            level.setBlockAndUpdate(help.pos(), Blocks.BIRCH_PLANKS.defaultBlockState());
        }).thenWaitUntil(() -> h.assertTrue(s.plot().getBoolean("Built"), "not built · " + s.worker.status()))
        .thenExecute(() -> {
            h.assertTrue(s.plot().getBoolean("Consumed") && s.count(STONE_BRICKS) == 1 && s.count(COAL) == 0
                    && kiln.countItem(COBBLESTONE) == 0 && kiln.countItem(STONE) == 0 && s.worker.batches() == 1
                    && s.count(OAK_FENCE) == 0 && s.count(LANTERN) == 0 && s.table.coordinator().orders(s.table).isEmpty(),
                    "wrong materials, surplus or order count");
            var contact = VillageCommissions.contact(p, data, 8);
            h.assertTrue(contact != null && VillageCommissions.mayBuild(p), "contact or survival lost · " + p.position());
            h.assertTrue(VillageCommissions.settlement(level, contact).equals(s.plot().getString("Village")), "settlement changed");
            h.assertTrue(BuilderSkill.marks(p) == 0 && p.totalExperience == 0, "golem placements earned manual rewards");
            int before = p.totalExperience;
            for (int i = 0; i < 2; i++) level.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            h.assertTrue(!data.contains(VillageCommissions.PROJECT) && p.totalExperience - before == 384
                    && data.getCompound(Blueprints.LEARNED).getBoolean("walk"), "expected a single payment and unlock, got " + (p.totalExperience - before));
            s.finish(h);
        });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 135)
    public static void reassignmentCancellationRecoveryAndReservedStock(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        var other = ArtisanGolemGameTests.artisan(h, s.table, Direction.WEST);
        put(s.table, "minecraft:stone", 1);
        var sample = new ItemStack(STONE);
        s.table.setReserveStacks(sample, 1);
        s.worker.assignConstruction(s.owner);
        other.assignConstruction(s.owner);
        h.startSequence().thenIdle(24).thenExecute(() -> {
            h.assertTrue(!s.worker.hasPersonalOrder() && other.hasPersonalOrder() && s.count(STONE) == 1
                    && level.isEmptyBlock(s.at.below()), "old worker retained assignment or spent reserved stock");
            other.assignConstruction(s.owner);
            s.table.setReserveStacks(sample, 0);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(!other.hasPersonalOrder() && s.count(STONE) == 1, "cancel did not stop work");
            s.worker.assignConstruction(s.owner);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(level.getBlockState(s.at.below()).is(Blocks.STONE) && s.count(STONE) == 0, "did not resume");
            h.assertTrue(Blueprints.recover(s.owner) == 1, "could not recover");
            put(s.table, "minecraft:stone_bricks", 1);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(!s.worker.hasPersonalOrder() && level.isEmptyBlock(s.at) && s.count(STONE_BRICKS) == 1
                    && s.owner.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 1, "worked after recovery");
            s.finish(h);
        });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 120)
    public static void outstandingOrderDoesNotDuplicateAndOnePaymentServesTwoBuilders(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        var peer = VillageBoardGameTests.viewer(level, "RoadPeer");
        var other = ArtisanGolemGameTests.artisan(h, s.table, Direction.WEST);
        var second = s.at.south(2);
        peer.setPos(second.getX() + 1.5, second.getY() + 1, second.getZ() + .5);
        CommissionRewardGameTests.login(peer);
        level.addNewPlayer(peer);
        var ticket = s.plot().getCompound(Blueprints.PAPER).copy();
        var sheet = Blueprints.print(peer, ticket, "Road", false);
        Copperline.child(VillageCommissions.ledger(peer), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        level.setBlockAndUpdate(second, Blocks.DIRT.defaultBlockState());
        h.assertTrue(Blueprints.place(peer, sheet, second, Direction.WEST), "second survey");
        level.setBlockAndUpdate(second, Blocks.AIR.defaultBlockState());
        for (var pos : java.util.List.of(s.at, second)) level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        s.owner.setPos(s.at.getX() + 1.5, s.at.getY() + 1, s.at.getZ() + .5);
        put(s.table, "minecraft:stone", 8);
        s.table.installModule(new ItemStack(CoordinatorContent.MODULE.get()));
        var orders = s.table.coordinator();
        var recipe = WorkshopPlanner.producersFor(level, STONE_BRICKS).stream()
                .filter(r -> r.kind() == WorkshopPlanner.Kind.CRAFT).findFirst().orElseThrow();
        long id = orders.add(level, new ItemStack(STONE_BRICKS), recipe.id(), true, 4, 0);
        h.assertTrue(id > 0, "missing order");
        s.worker.assignConstruction(s.owner);
        s.worker.assignConstruction(peer);
        other.assignConstruction(peer);
        h.startSequence().thenIdle(23).thenExecute(() -> {
            h.assertTrue(s.count(STONE) == 8 && s.worker.hasPersonalOrder() && other.hasPersonalOrder()
                    && orders.orders(s.table).size() == 1 && orders.remove(id), "ignored outstanding order or stole assignment");
        }).thenIdle(65).thenExecute(() -> {
            h.assertTrue(level.getBlockState(s.at).is(Blocks.STONE_BRICKS) && level.getBlockState(second).is(Blocks.STONE_BRICKS)
                    && s.count(STONE) == 4 && s.count(STONE_BRICKS) == 2 && s.worker.batches() + other.batches() == 1
                    && orders.orders(s.table).isEmpty(), "duplicate production · " + s.worker.status() + " / " + other.status());
            level.removePlayerImmediately(peer, Entity.RemovalReason.DISCARDED);
            s.finish(h);
        });
    }


    @GameTest(template = "test_room", batch = BATCH)
    public static void finishedStockAtRefineryNeedsNoProductionOrFuel(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(4, 3, 5), 128);
        var other = ArtisanGolemGameTests.artisan(h, plant.table(), Direction.NORTH);
        var table = plant.table();
        put(table, "minecraft:stone", 5);
        put(table, "minecraft:stone_bricks", 1);
        put(table, "minecraft:cobblestone", 8);
        other.assignConstruction(s.owner);
        h.startSequence().thenIdle(55).thenExecute(() -> {
            h.assertTrue(s.plot().isEmpty() && other.batches() == 0 && level.getBlockState(s.at).is(Blocks.STONE_BRICKS)
                    && level.getBlockState(s.at.below()).is(Blocks.STONE) && table.physicalSupply(new ItemStack(STONE)) == 4
                    && table.physicalSupply(new ItemStack(COBBLESTONE)) == 8 && table.physicalSupply(new ItemStack(STONE_BRICKS)) == 0,
                    "finished stock did not take priority · " + other.status());
            h.assertTrue(BuilderSkill.marks(s.owner) == 0 && s.owner.totalExperience == 0
                    && !Copperline.data(s.owner).getCompound("Building").contains("Reserves"), "automatic reserve or XP");
            var manual = s.at.east();
            var snapshot = net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, manual);
            level.setBlockAndUpdate(manual, Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(!net.neoforged.neoforge.event.EventHooks.onBlockPlace(s.owner, snapshot, Direction.UP)
                    && BuilderSkill.marks(s.owner) > 0, "normal manual placement credit was suppressed");
            s.finish(h);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void lostAccessAndReplacedStationCannotSpend(GameTestHelper h) {
        var s = road(h);
        var level = h.getLevel();
        put(s.table, "minecraft:stone", 1);
        s.worker.assignConstruction(s.owner);
        s.owner.getAbilities().mayBuild = false;
        h.startSequence().thenIdle(25).thenExecute(() -> {
            h.assertTrue(s.count(STONE) == 1 && level.isEmptyBlock(s.at.below()), "spent after loss of access");
            s.owner.getAbilities().mayBuild = true;
            level.removeBlock(s.table.getBlockPos(), false);
            var replacement = WorkshopPlanningGameTests.table(h, BENCH);
            put(replacement, "minecraft:stone", 1);
        }).thenIdle(30).thenExecute(() -> {
            var now = (ProjectTableEntity)level.getBlockEntity(s.table.getBlockPos());
            h.assertTrue(!s.worker.hasPersonalOrder() && level.isEmptyBlock(s.at.below()) && now.physicalSupply(new ItemStack(STONE)) == 1,
                    "replacement station inherited job");
            s.finish(h);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 125)
    public static void recoveredWorkshopAtIdenticalLotNeedsFreshAssignmentEvenOnSameCopy(GameTestHelper h) {
        var level = h.getLevel();
        var p = VillageBoardGameTests.viewer(level, "MillBuilder");
        var ground = h.absolutePos(new BlockPos(14, 3, 8));
        p.setPos(ground.getX() + .5, ground.getY() + 1, ground.getZ() - 1.5);
        var s = station(h, p, ground);
        var ticket = new CompoundTag();
        ticket.putString("Design", "mill_house");
        var sheet = Blueprints.print(p, ticket, "Mill", false);
        Copperline.child(VillageCommissions.ledger(p), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        level.setBlockAndUpdate(ground, Blocks.OAK_PLANKS.defaultBlockState());
        h.assertTrue(Blueprints.place(p, sheet, ground, Direction.SOUTH), "could not place personal mill");
        var id = ticket.getUUID("BuildingId");
        put(s.table, "minecraft:stone", 4);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(BRICK));
        s.worker.assignConstruction(p);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.pendingUnits(new ItemStack(STONE_BRICKS)) == 4,
                "never paid " + s.worker.status())).thenExecute(() -> {
            h.assertTrue(Blueprints.recover(p) == 1 && Blueprints.place(p, Blueprints.find(p, ticket), ground, Direction.SOUTH),
                    "could not recover and re-anchor with a batch in flight");
            var next = s.plot().getCompound(Blueprints.PAPER);
            h.assertTrue(next.getUUID("BuildingId").equals(id) && next.getUUID("Copy").equals(ticket.getUUID("Copy")),
                    "recovery changed the lot or sheet identity");
        }).thenIdle(30).thenExecute(() -> {
            h.assertTrue(s.count(STONE_BRICKS) == 4 && s.worker.batches() == 1 && !s.worker.hasPersonalOrder()
                    && level.isEmptyBlock(ground.west()), "old assignment inherited after re-anchoring");
            s.worker.assignConstruction(p);
        }).thenIdle(55).thenExecute(() -> {
            h.assertTrue(s.worker.hasPersonalOrder() && s.count(STONE_BRICKS) == 0 && s.worker.batches() == 1
                    && level.getBlockState(ground.west()).is(Blocks.STONE_BRICKS), "fresh assignment failed");
            s.finish(h);
        });
    }
}
