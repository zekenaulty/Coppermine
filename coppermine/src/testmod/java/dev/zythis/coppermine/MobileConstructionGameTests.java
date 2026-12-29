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
}
