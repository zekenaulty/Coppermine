package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MobileConstructionGameTests {
    private static final String BATCH = "mobile_construction";
    private static final BlockPos BENCH = new BlockPos(4, 3, 5);

    private record Site(GameTestHelper h, ServerPlayer owner, BlockPos at, ProjectTableEntity table, ArtisanGolemEntity dock) {
        long stock() { return table.physicalSupply(new ItemStack(Items.STONE_BRICKS)); }
        boolean empty(BlockPos p) { return h.getLevel().isEmptyBlock(p); }
        List<MobileGolem> bodies() {
            return h.getLevel().getEntitiesOfClass(MobileGolem.class, new AABB(dock.getBlockPos()).inflate(24),
                    m -> dock.workerId().equals(m.worker()));
        }
        MobileGolem body() {
            var all = bodies();
            h.assertTrue(all.size() == 1 && dock.mobility.owns(all.getFirst()), "expected one body · " + info());
            return all.getFirst();
        }
        String info() {
            return dock.status() + " · " + stock() + " in stock · " + dock.builder.load() + " · "
                    + bodies().stream().map(m -> m.position() + " ground " + m.onGround()).toList();
        }
        void finish() {
            h.getLevel().removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }
    }

    private static Site setup(GameTestHelper h, String name, int count, int... cells) {
        var level = h.getLevel();
        for (var p : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(20, 2, 16)))
            h.setBlock(p, Blocks.STONE);
        var p = VillageBoardGameTests.viewer(level, name);
        var at = h.absolutePos(new BlockPos(13, 3, 6));
        p.setPos(Vec3.atBottomCenterOf(at.south(3)));
        CommissionRewardGameTests.login(p);
        level.addNewPlayer(p);
        var table = WorkshopPlanningGameTests.table(h, BENCH);
        var dock = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var ticket = new CompoundTag();
        var palette = new ListTag();
        palette.add(NbtUtils.writeBlockState(Blocks.STONE_BRICKS.defaultBlockState()));
        palette.add(NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
        ticket.put("Palette", palette);
        ticket.putIntArray("Cells", cells);
        var sheet = Blueprints.print(p, ticket, "House", false);
        Copperline.child(VillageCommissions.ledger(p), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        level.setBlockAndUpdate(at, Blocks.DIRT.defaultBlockState());
        h.assertTrue(Blueprints.place(p, sheet, at, Direction.SOUTH), "anchor");
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        var cell = new ItemStack(EquipmentContent.CELL.get());
        DriveBattery.receive(cell, 24000);
        dock.mobility.fittings.setStackInSlot(0, cell);
        if (count > 0) put(table, "minecraft:stone_bricks", count);
        dock.assignConstruction(p);
        return new Site(h, p, at, table, dock);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 560)
    public static void frozenBodyCannotPlaceThenTurnsCornerAndReturns(GameTestHelper h) {
        var s = setup(h, "Turner", 4, 1,0,2,0, 0,0,0,0, 1,0,0,0, 1,0,1,0, 0,0,1,1);
        var a = s.at;
        h.startSequence().thenWaitUntil(() -> {
            var body = s.body();
            h.assertTrue(s.stock() == 0 && s.dock.builder.load().getCount() == 4, "load");
            body.setNoAi(true);
        }).thenIdle(60).thenExecute(() -> {
            h.assertTrue(s.empty(a) && s.empty(a.east()) && s.dock.builder.load().getCount() == 4
                    && s.body().distanceToSqr(Vec3.atCenterOf(a)) > 25, "remote construction · " + s.info());
            s.body().setNoAi(false);
        }).thenWaitUntil(() -> {
            h.assertTrue(!s.empty(a) && s.empty(a.east()) && s.body().getEyePosition().closerThan(Vec3.atCenterOf(a), 1.81),
                    "first reach · " + s.info());
        }).thenWaitUntil(() -> h.assertTrue(!s.empty(a.east()) && s.empty(a.east().south()), "wrong turn · " + s.info()))
          .thenWaitUntil(() -> h.assertTrue(!s.empty(a.east().south()) && s.empty(a.east().south(2)), "disconnected run · " + s.info()))
          .thenWaitUntil(() -> h.assertTrue(!s.empty(a.east().south(2)) && s.empty(a.south()) && s.stock() == 0
                  && !s.dock.mobility.away() && s.bodies().isEmpty() && s.dock.builder.load().isEmpty()
                  && !s.dock.hasPersonalOrder(), "return · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 530)
    public static void highWorkNeedsRotorAndCanFloatOverEmptyAir(GameTestHelper h) {
        var s = setup(h, "Chopper", 1, 0,5,0,0);
        var roof = s.at.above(5);
        h.startSequence().thenIdle(60).thenExecute(() -> {
            h.assertTrue(s.stock() == 1 && !s.dock.mobility.away() && s.empty(roof)
                    && s.dock.status().contains("Rotor"), "height · " + s.info());
            var rotor = new ItemStack(CompanionContent.ROTOR.get());
            s.dock.builder.fit(s.owner, rotor);
            h.assertTrue(rotor.isEmpty(), "unpaid rotor");
        }).thenWaitUntil(() -> h.assertTrue(!s.empty(roof) && s.body().builderFlying()
                && s.body().getEyePosition().closerThan(Vec3.atCenterOf(roof), 1.81) && s.empty(roof.below()),
                "air placement · " + s.info()))
          .thenWaitUntil(() -> h.assertTrue(!s.dock.mobility.away() && s.stock() == 0 && s.bodies().isEmpty(),
                  "landing · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 480)
    public static void assistedTargetAndDockReloadDeliverOnlyTheBalance(GameTestHelper h) {
        var s = setup(h, "Helper", 2, 0,0,0,0, 3,0,0,0);
        var level = h.getLevel();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 12, s.info()))
            .thenExecute(() -> {
                var body = s.body();
                var save = body.saveWithoutId(new CompoundTag());
                var data = s.dock.saveCustomOnly(level.registryAccess());
                body.discard();
                var motor = s.dock.getBlockPos().south();
                level.removeBlock(motor, false);
                s.dock.loadCustomOnly(data, level.registryAccess());
                h.runAfterDelay(3, () -> RollCrusherGameTests.motor(level, motor, Direction.NORTH, 256));
                var loaded = MobileGolemContent.TYPE.get().create(level);
                loaded.load(save);
                h.assertTrue(level.addFreshEntity(loaded), "could not restore body");
                level.setBlockAndUpdate(s.at, Blocks.STONE_BRICKS.defaultBlockState());
            }).thenWaitUntil(() -> h.assertTrue(!s.empty(s.at.east(3)) && s.stock() == 1
                    && s.bodies().isEmpty() && s.dock.builder.load().isEmpty(), "reload or assistance · " + s.info()))
            .thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 620)
    public static void cancelInTransitRefundsOnceThenNewOrderMakesBricks(GameTestHelper h) {
        var s = setup(h, "Reassign", 1, 0,0,0,0);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 12, s.info()))
            .thenExecute(() -> s.dock.assignConstruction(s.owner))
            .thenWaitUntil(() -> h.assertTrue(!s.dock.mobility.away() && s.empty(s.at) && s.stock() == 1,
                    "cancel · " + s.info()))
            .thenExecute(() -> {
                s.table.tryWithdrawMatching(i -> i.is(Items.STONE_BRICKS), 1);
                put(s.table, "minecraft:stone", 4);
                s.dock.assignConstruction(s.owner);
            }).thenWaitUntil(() -> h.assertTrue(s.dock.batches() == 1 && !s.empty(s.at) && s.stock() == 3
                    && s.bodies().isEmpty(), "resupply · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 470)
    public static void removedProjectionCannotPlaceOrReviveAfterReassignment(GameTestHelper h) {
        var s = setup(h, "Revoked", 1, 0,0,0,0);
        var level = h.getLevel();
        var saved = new CompoundTag();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() >= 15, s.info()))
            .thenExecute(() -> {
                var old = s.body();
                old.saveWithoutId(saved);
                old.discard();
            }).thenIdle(110).thenExecute(() -> {
                h.assertTrue(s.empty(s.at) && s.bodies().isEmpty() && s.stock() == 0 && s.dock.builder.load().getCount() == 1,
                        "absent body lost load or placed remotely · " + s.info());
                s.dock.assignConstruction(s.owner);
            }).thenIdle(10).thenExecute(() -> {
                h.assertTrue(s.stock() == 1 && !s.dock.mobility.away(), "lost payment · " + s.info());
                s.dock.assignConstruction(s.owner);
            }).thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 3, s.info()))
            .thenExecute(() -> {
                var stale = MobileGolemContent.TYPE.get().create(level);
                stale.load(saved);
                h.assertTrue(level.addFreshEntity(stale), "restore stale copy");
            }).thenIdle(4).thenExecute(() -> s.body())
            .thenWaitUntil(() -> h.assertTrue(!s.empty(s.at) && s.bodies().isEmpty() && s.stock() == 0
                    && s.dock.builder.load().isEmpty(), "stale worker · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 720)
    public static void changedAccessAndObstructionReturnPaidStock(GameTestHelper h) {
        var s = setup(h, "Permission", 1, 0,0,0,0);
        var level = h.getLevel();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 10, s.info()))
            .thenExecute(() -> s.owner.getAbilities().mayBuild = false)
            .thenWaitUntil(() -> h.assertTrue(s.empty(s.at) && s.stock() == 1 && !s.dock.mobility.away(), "spent · " + s.info()))
            .thenExecute(() -> s.owner.getAbilities().mayBuild = true)
            .thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 10, s.info()))
            .thenExecute(() -> level.setBlockAndUpdate(s.at, Blocks.CHEST.defaultBlockState()))
            .thenWaitUntil(() -> h.assertTrue(level.getBlockState(s.at).is(Blocks.CHEST) && s.stock() == 1
                    && !s.dock.mobility.away(), "overwrote chest or lost payment · " + s.info()))
            .thenExecute(() -> level.removeBlock(s.at, false))
            .thenWaitUntil(() -> h.assertTrue(level.getBlockState(s.at).is(Blocks.STONE_BRICKS) && s.stock() == 0
                    && s.bodies().isEmpty(), "did not recover · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1450)
    public static void paidKilnAndSingleBuilderMakeAndDeliverFromCobble(GameTestHelper h) {
        var s = setup(h, "KilnRunner", 0, 0,0,0,0);
        var kiln = IntegratedKilnGameTests.kiln(h, BENCH.below());
        kiln.setHeatMode(IntegratedKilnEntity.HeatMode.FUEL_ONLY);
        put(s.table, "minecraft:cobblestone", 4);
        put(s.table, "minecraft:coal", 1);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 4 && s.stock() == 3
                && s.dock.batches() == 1 && s.dock.builder.load().getCount() == 1, "batch · " + s.info()))
            .thenWaitUntil(() -> h.assertTrue(!s.empty(s.at) && s.stock() == 3 && s.dock.batches() == 1
                    && s.table.physicalSupply(new ItemStack(Items.COAL)) == 0
                    && s.table.physicalSupply(new ItemStack(Items.COBBLESTONE)) == 0
                    && kiln.countItem(Items.COBBLESTONE) == 0 && kiln.countItem(Items.STONE) == 0
                    && s.bodies().isEmpty(), "raw processing · " + s.info())).thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1650)
    public static void continuousUpperCoursesDoNotReportPhantomObstructions(GameTestHelper h) {
        var pattern = new java.util.ArrayList<Integer>();
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 5; x++)
                if (x != 2 || y == 2) pattern.addAll(List.of(x,y,0,0));
            for (int z = 1; z < 5; z++) pattern.addAll(List.of(0,y,z,0));
        }
        for (int z = -1; z < 6; z++) pattern.addAll(List.of(-1,3,z,0));
        var s = setup(h, "Roofer", pattern.size() / 4, pattern.stream().mapToInt(i -> i).toArray());
        s.owner.setPos(Vec3.atBottomCenterOf(s.at.east(6)));
        s.dock.builder.fit(s.owner, new ItemStack(CompanionContent.ROTOR.get()));
        var blocked = new java.util.ArrayList<String>();
        h.onEachTick(() -> {
            if (s.dock.status().contains("No route") && blocked.isEmpty()) blocked.add(s.info());
        });
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!s.dock.hasPersonalOrder() && !s.dock.mobility.away(),
                "roof incomplete · " + s.info() + blocked)).thenExecute(() -> {
            h.assertTrue(s.stock() == 0 && blocked.isEmpty() && s.empty(s.at.east(2))
                    && !s.empty(s.at.west().above(3).north()), "corner or overhang · " + blocked);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 620)
    public static void rotorClearsTheGableFromJustBelowTheFlightLevel(GameTestHelper h) {
        var s = setup(h, "Gable", 2, 0,4,0,0, 0,4,1,0);
        var eave = s.at.above(4);
        s.dock.builder.fit(s.owner, new ItemStack(CompanionContent.ROTOR.get()));
        h.getLevel().setBlockAndUpdate(eave.south().west().below(), Blocks.OAK_PLANKS.defaultBlockState());
        h.getLevel().setBlockAndUpdate(eave.south().below(), Blocks.OAK_PLANKS.defaultBlockState());
        var blocked = new java.util.ArrayList<String>();
        h.onEachTick(() -> {
            if (s.dock.status().contains("No route") && blocked.isEmpty()) blocked.add(s.info());
        });
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!s.empty(eave) && s.empty(eave.south())
                && s.body().builderFlying(), "fly to first eave · " + s.info())).thenExecute(() -> {
            // Relative position measured at the transition between the two acacia cells at Ridge Cottage.
            var body = s.body();
            body.setPos(Vec3.atBottomCenterOf(eave.west()).add(-.000009, -.000464, -.000344));
            body.setDeltaMovement(Vec3.ZERO);
        }).thenWaitUntil(() -> h.assertTrue(!s.empty(eave.south()) && !s.dock.mobility.away(),
                "unfinished gable · " + s.info() + blocked)).thenExecute(() -> {
            h.assertTrue(blocked.isEmpty() && s.stock() == 0 && s.dock.builder.load().isEmpty(),
                    "false obstruction · " + blocked);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 550)
    public static void sealedRouteReturnsTheLoadUntilTheExitOpens(GameTestHelper h) {
        var s = setup(h, "Glazier", 1, 0,0,0,0);
        s.dock.builder.fit(s.owner, new ItemStack(CompanionContent.ROTOR.get()));
        var center = s.dock.getBlockPos();
        var level = h.getLevel();
        for (var p : BlockPos.betweenClosed(center.offset(-2,0,-2), center.offset(2,3,2))) {
            if (Math.abs(p.getX() - center.getX()) == 2 || Math.abs(p.getZ() - center.getZ()) == 2
                    || p.getY() == center.getY() + 3) level.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
        }
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.dock.status().contains("No route") && !s.body().isNoAi()
                && s.empty(s.at) && s.dock.builder.load().getCount() == 1 && s.stock() == 0,
                "no physical blockage · " + s.info()))
            .thenIdle(55).thenExecute(() -> {
                h.assertTrue(s.empty(s.at) && s.bodies().isEmpty() && s.stock() == 1 && s.dock.builder.load().isEmpty(),
                        "edited through glass or lost shipment · " + s.info());
                level.removeBlock(center.east(2), false);
            }).thenWaitUntil(() -> h.assertTrue(level.getBlockState(s.at).is(Blocks.STONE_BRICKS)
                    && s.stock() == 0 && s.dock.builder.load().isEmpty() && s.bodies().isEmpty()
                    && !s.dock.hasPersonalOrder() && s.dock.batches() == 0, "exit reopened · " + s.info()))
            .thenExecute(s::finish);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1850)
    public static void mobileFootpathFinishesSupportsAndPaysOneInspection(GameTestHelper h) {
        var level = h.getLevel();
        for (var p : BlockPos.betweenClosed(new BlockPos(1, 2, 1), new BlockPos(20, 2, 16)))
            h.setBlock(p, Blocks.STONE);
        var village = VillageBoardGameTests.village(h, "RidgeMason", new BlockPos(14, 3, 10));
        var at = village.floor();
        level.setBlockAndUpdate(at.north(), Blocks.STONE.defaultBlockState());
        VillageBoardGameTests.resident(level, at.north().above(), net.minecraft.world.entity.npc.VillagerProfession.FARMER);
        var owner = village.player();
        CommissionRewardGameTests.login(owner);
        level.addNewPlayer(owner);
        var table = WorkshopPlanningGameTests.table(h, BENCH);
        var dock = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var s = new Site(h, owner, at, table, dock);
        var data = VillageCommissions.ledger(owner);
        var cell = new ItemStack(EquipmentContent.CELL.get());
        DriveBattery.receive(cell, 24000);
        dock.mobility.fittings.setStackInSlot(0, cell);
        dock.builder.fit(owner, new ItemStack(CompanionContent.ROTOR.get()));
        put(table, "minecraft:stone_bricks", 15);
        put(table, "minecraft:oak_fence", 4);
        put(table, "minecraft:lantern", 4);
        h.startSequence().thenIdle(4).thenExecute(() -> {
            h.assertTrue(VillageBoard.accept(owner, village.board(), "walk") && VillageBoard.start(owner) == 1, "commission");
            owner.setPos(at.getX() + 2.5, at.getY() + 1, at.getZ() - 1.5);
            dock.assignConstruction(owner);
        }).thenWaitUntil(() -> h.assertTrue(s.body().tripTicks() > 2, s.info()))
        .thenWaitUntil(() -> h.assertTrue(Blueprints.active(data).getBoolean("Consumed") && !dock.mobility.away(),
                "unfinished commission · " + s.info())).thenExecute(() -> {
            h.assertTrue(s.stock() == 0 && s.bodies().isEmpty() && dock.builder.load().isEmpty()
                    && table.physicalSupply(new ItemStack(Items.LANTERN)) == 0
                    && table.physicalSupply(new ItemStack(Items.OAK_FENCE)) == 0
                    && BuilderSkill.marks(owner) == 0 && owner.totalExperience == 0, "wrong debit or manual reward");
            for (int i = 0; i < 2; i++) level.getServer().getCommands().performPrefixedCommand(
                    owner.createCommandSourceStack(), "coppermine village inspect");
            h.assertTrue(!data.contains(VillageCommissions.PROJECT) && owner.totalExperience == 384
                    && data.getCompound(Blueprints.LEARNED).getBoolean("walk"), "inspection · " + owner.totalExperience);
            s.finish();
        });
    }
}
