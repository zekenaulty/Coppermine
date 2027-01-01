package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.SAWMILL;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/** A stocked Builder finishes the whole drawing. The player only assigns, sets up and runs it. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopBuilderGameTests {
    private static final String BATCH = "workshop_builder";
    private static final Logger LOG = LogUtils.getLogger();

    static final class Site {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final ProjectTableEntity drawer;
        final ArtisanGolemEntity worker;
        final WorkshopLot lot;
        final WorkshopPlan plan;
        final Map<Item, Integer> bill = new LinkedHashMap<>();
        /** Things on the lot before the Builder starts. */
        final Map<BlockPos, BlockEntity> standing = new HashMap<>();
        int already, owed;
        UUID id;
        CompoundTag plot;
        long began;

        Site(GameTestHelper h, String name, int stage, Direction facing, boolean mobile) {
            this.h = h;
            level = h.getLevel();
            lot = WorkshopLot.of(SAWMILL, h.absolutePos(new BlockPos(11, 1, facing == Direction.SOUTH ? 8 : 16)), facing);
            plan = WorkshopPlan.of(SAWMILL, stage, stage == 2 ? "water" : stage == 3 ? "automatic" : "timber");
            // Level ground around the lot. The lot itself stays empty.
            for (var at : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 1, 0)), h.absolutePos(new BlockPos(23, 1, 23))))
                if (!lot.bounds().isInside(at) && level.isEmptyBlock(at)) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            player = VillageBoardGameTests.viewer(level, name);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, -2)));
            CommissionRewardGameTests.login(player);
            level.addNewPlayer(player);
            drawer = WorkshopPlanningGameTests.table(h, new BlockPos(18, 2, 10));
            worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
            if (mobile) {
                var cell = new ItemStack(EquipmentContent.CELL.get());
                DriveBattery.receive(cell, 24000);
                worker.mobility.fittings.setStackInSlot(0, cell);
                worker.builder.fit(player, new ItemStack(CompanionContent.ROTOR.get()));
            }
        }

        /** Earn the tier, print it at a Schematic Table and anchor it on bare ground. */
        void anchor() {
            var earned = WorkshopLot.of(SAWMILL, lot.ground().above(60), lot.forward());
            var project = new CompoundTag();
            var source = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", source);
            earned.record(player, SAWMILL, project, "");
            var record = VillageCommissions.Villages.in(level).workshop(source);
            record.putInt("Stage", plan.stage());
            record.putString("Branch", plan.branch());
            Blueprints.learn(player, SAWMILL.name(), SAWMILL.title);
            var desk = lot.local(4, 1, -1);
            level.setBlockAndUpdate(desk, SurveyContent.TABLE.get().defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, -1)));
            player.getInventory().add(new ItemStack(Items.PAPER));
            player.getInventory().add(new ItemStack(Items.INK_SAC));
            var reply = SchematicShelf.act(player, desk, "print", new WorkshopPrint(SAWMILL, plan.stage(), plan.branch()).key());
            h.assertTrue(reply.startsWith("Personal blueprint"), reply);
            var sheet = player.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
            level.setBlockAndUpdate(lot.ground(), Blocks.DIRT.defaultBlockState());
            h.assertTrue(Blueprints.place(player, sheet, lot.ground(), lot.forward()), "anchor");
            level.removeBlock(lot.ground(), false);
            level.removeBlock(desk, false);
            plot = Blueprints.active(VillageCommissions.ledger(player));
            id = plot.getCompound(Blueprints.PAPER).getUUID("BuildingId");
            survey();
            h.assertTrue(already == 0, already + " positions were already built");
        }

        /** Stage the tier below and register it, then start the real upgrade guide at its machine. */
        void standing() {
            var below = plan.stage() == 2 ? ConstructionPlan.preset(SAWMILL.name(), false, false)
                : WorkshopPlan.of(SAWMILL, plan.stage() - 1, plan.stage() == 3 ? "water" : plan.stage() == 4 ? "automatic" : "timber").plan();
            var cells = below.oriented(lot.forward()).stream()
                .sorted(java.util.Comparator.comparingInt(c -> c.offset().getY())).toList();
            for (var cell : cells) {
                var at = lot.ground().offset(cell.offset());
                if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.clearance()) continue;
                level.setBlockAndUpdate(at, cell.sample());
                if (level.getBlockEntity(at) instanceof CompactWaterMillEntity mill) mill.setSelectedRpm(64);
            }
            for (var cell : cells) if (cell.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
            id = UUID.randomUUID();
            var project = new CompoundTag();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(player, SAWMILL, project, "");
            record().putInt("Stage", plan.stage() - 1);
            record().putString("Branch", plan.stage() == 2 ? "manual" : plan.stage() == 3 ? "water" : plan.stage() == 4 ? "automatic" : "timber");
        }

        void upgrade() {
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 0)));
            choose(-1);
            plot = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
            survey();
        }

        void choose(int action) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var menu = MillUpgrade.open(player, WorkshopPlan.anchor(lot, SAWMILL));
            h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(menu.getUUID("Token"), action)),
                "upgrade action " + action + " · " + menu.getString("Status"));
        }

        void survey() {
            for (var cell : plan.oriented(lot)) {
                var at = lot.ground().offset(cell.offset());
                if (level.getBlockEntity(at) != null) standing.put(at, level.getBlockEntity(at));
                if (cell.clearance() || cell.symbol() == 'f') continue;
                if (cell.fitsWorkshop(level, at, false)) already++;
                else {
                    owed++;
                    bill.merge(cell.symbol() == 'U' ? Items.WATER_BUCKET : cell.sample().getBlock().asItem(), 1, Integer::sum);
                }
            }
        }

        void stock() { bill.forEach((item, n) -> put(item, n)); }

        void put(Item item, int count) {
            for (int n = count; n > 0; n -= new ItemStack(item).getMaxStackSize())
                AdvancedWorksGameTests.put(drawer, BuiltInRegistries.ITEM.getKey(item).toString(),
                    Math.min(n, new ItemStack(item).getMaxStackSize()));
        }

        long count(Item item) { return drawer.physicalSupply(new ItemStack(item)); }

        void assign() {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
            worker.assignConstruction(player);
            h.assertTrue(worker.buildOrder() != null, "refused assignment");
            began = level.getGameTime();
        }

        CompoundTag record() { return VillageCommissions.Villages.in(level).workshop(id); }

        String info() { return worker.status() + " · load " + worker.builder.load(); }

        void built() {
            h.assertTrue(worker.buildOrder() == null && !worker.mobility.away() && worker.builder.load().isEmpty(), info());
            String issue = plan.issue(level, lot);
            h.assertTrue(issue.isEmpty(), issue);
        }

        void paid(String label) {
            for (var item : bill.keySet())
                h.assertTrue(count(item) == 0, count(item) + " spare " + item);
            h.assertTrue(count(Items.BUCKET) == bill.getOrDefault(Items.WATER_BUCKET, 0), "buckets " + count(Items.BUCKET));
            standing.forEach((at, entity) -> h.assertTrue(level.getBlockEntity(at) == entity, "replaced working part at " + at));
            LOG.info("WORKSHOP_BUILDER {} tier {} already {} fixture 0 builder {} player 0 ticks {}",
                label, plan.stage(), already, owed, level.getGameTime() - began);
        }

        /** Dial the mills, then paste each waiting connection. */
        int commission() {
            int clicks = 0;
            for (var cell : plan.oriented(lot))
                if (level.getBlockEntity(lot.ground().offset(cell.offset())) instanceof CompactWaterMillEntity mill && mill.selectedRpm() != 64) {
                    h.assertTrue(mill.setSelectedRpm(64), "drive refused speed");
                    clicks++;
                }
            return clicks;
        }

        BarrelBlockEntity barrel(int depth) { return (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, depth)); }

        void job(String key) {
            var setup = WorkshopService.inspect(player, id);
            int index = setup.jobs.stream().map(WorkshopRoutes.Job::key).toList().indexOf(key);
            var change = new WorkshopActions.Change(BuildingSession.Action.JOB, index);
            WorkshopActions.run(player, setup, change, false);
            var reply = WorkshopActions.run(player, WorkshopService.inspect(player, id), change, true);
            h.assertTrue(WorkshopService.inspect(player, id).job.key().equals(key), reply.note());
        }

        /** Save and load every block entity on the lot, as an unload would. */
        void reload() {
            for (var cell : plan.oriented(lot)) {
                var at = lot.ground().offset(cell.offset());
                if (!(level.getBlockEntity(at) instanceof CopperlineConduitEntity || level.getBlockEntity(at) instanceof BarrelBlockEntity)) continue;
                var old = level.getBlockEntity(at);
                var copy = BlockEntity.loadStatic(at, old.getBlockState(), old.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                level.removeBlockEntity(at);
                level.setBlockEntity(copy);
            }
        }

        GameTestSequence deliver(GameTestSequence sequence) {
            return sequence.thenExecute(() -> {
                player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 0)));
                int dials = commission();
                h.runAfterDelay(1, () -> LOG.info("WORKSHOP_BUILDER commissioning dials {}", dials));
            }).thenWaitUntil(() -> {
                String issue = WorkshopTrial.check(level, lot, plan, false);
                h.assertTrue(issue.isEmpty(), issue);
            }).thenExecute(() -> {
                boolean fresh = plot.contains(Blueprints.PAPER);
                if (fresh) Blueprints.refresh(player, plot);
                SawmillServiceGameTests.commission(h, player, id);
                if (fresh) Blueprints.refresh(player, plot);
                else choose(21);
                h.assertTrue(record().getInt("Stage") == plan.stage(), "not registered");
                job("log_boards");
                barrel(0).setItem(0, new ItemStack(Items.OAK_LOG));
            }).thenWaitUntil(() -> h.assertTrue(boards() == 6, "first log delivered " + boards()))
            .thenExecute(() -> {
                reload();
                barrel(0).setItem(0, new ItemStack(Items.OAK_LOG));
            }).thenWaitUntil(() -> h.assertTrue(boards() == 12, "log after reload delivered " + boards()))
            .thenExecute(() -> {
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                h.succeed();
            });
        }

        // Tier III sends spare boards on to the building drawer.
        long boards() {
            long held = barrel(5).countItem(Items.OAK_PLANKS);
            for (var at : new BlockPos[]{lot.local(2, 1, 6), lot.local(0, 1, 6)})
                if (level.getBlockEntity(at) instanceof ProjectTableEntity table) held += table.physicalSupply(new ItemStack(Items.OAK_PLANKS));
            return held;
        }
    }

    private static void fresh(GameTestHelper h, String name, Direction facing, boolean mobile) {
        var s = new Site(h, name, 5, facing, mobile);
        s.anchor();
        s.stock();
        s.assign();
        s.deliver(h.startSequence().thenWaitUntil(s::built).thenExecute(() -> s.paid("fresh " + facing + (mobile ? " mobile" : " station"))));
    }

    private static void upgrade(GameTestHelper h, String name, Direction facing, boolean mobile) {
        var s = new Site(h, name, 5, facing, mobile);
        s.standing();
        var sequence = h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            h.assertTrue(s.owed == 11, "expected 11 additions, found " + s.owed);
            s.barrel(5).setItem(20, new ItemStack(Items.DIAMOND, 2));
            s.stock();
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid("IV to V " + facing + (mobile ? " mobile" : " station"));
            h.assertTrue(s.barrel(5).countItem(Items.DIAMOND) == 2 && s.record().getInt("Stage") == 4, "touched the working shop");
        });
        s.deliver(sequence);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationBuildsSawmillFiveFromClearGround(GameTestHelper h) { fresh(h, "SawStation", Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationAddsSawmillFiveToAWorkingFour(GameTestHelper h) { upgrade(h, "SawUpgrade", Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileBuildsSawmillFiveFromClearGround(GameTestHelper h) { fresh(h, "SawFlyer", Direction.NORTH, true); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 8000)
    public static void mobileAddsSawmillFiveToAWorkingFour(GameTestHelper h) { upgrade(h, "SawVisitor", Direction.NORTH, true); }
}
