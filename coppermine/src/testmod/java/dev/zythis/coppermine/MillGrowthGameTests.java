package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.Comparator;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillGrowthGameTests {
    private static final VillageBlueprint MILL = VillageBlueprint.MILL_HOUSE;
    private static final WorkshopPlan WATER = WorkshopPlan.of(MILL, 2, "water");
    private static final WorkshopPlan AUTO = WorkshopPlan.of(MILL, 3, "automatic");

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2400)
    public static void waterMillThroughOreFoundry(GameTestHelper h) { grow(h, "ore"); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2400)
    public static void waterMillThroughRollFoundry(GameTestHelper h) { grow(h, "crusher"); }

    // The survey quotes individual motors. Try the permitted horizontal shafts at every socket.
    // South-facing line. One vertical shaft at right 3 stays inside the lot, clear of the service gallery.
    private static void share(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan) {
        var level = h.getLevel();
        boolean rolls = plan.branch().equals("crusher");
        int low = rolls ? 9 : 11;
        boolean dry = plan.stage() == 4;
        for (int y = dry ? low : 5; y <= (dry ? 13 : low - 1); y++) {
            var pos = lot.local(3, y, 5);
            boolean tap = y == 13 || y == 11 || y == 9 && rolls || y == 5;
            h.assertTrue(level.isEmptyBlock(pos), "shared drive would displace a block at " + pos);
            level.setBlockAndUpdate(pos, (tap ? AllBlocks.GEARBOX : AllBlocks.SHAFT).getDefaultState()
                .setValue(BlockStateProperties.AXIS, tap ? Direction.Axis.Z : Direction.Axis.Y));
        }
        if (dry) {
            var pos = lot.local(2, 13, 5);
            h.assertTrue(level.isEmptyBlock(pos), "occupied drive position");
            level.setBlockAndUpdate(pos, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
            var drive = (CompactWaterMillEntity) level.getBlockEntity(pos);
            h.assertTrue(drive.setSelectedRpm(64), "failed to gear tower");
        }
    }

    // Use the live book survey to count only absent parts. Place the island option where one exists.
    private static void extend(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan) {
        var level = h.getLevel();
        var bill = new TreeMap<String, Integer>();
        var survey = WaterMillPlan.survey(level, lot, plan);
        for (int i = 0; i < survey.size(); i++) {
            var row = survey.getCompound(i);
            if (row.getString("State").equals("keep")) continue;
            h.assertTrue(row.getString("State").equals("add"), "unexpected rebuild " + row);
            String key = row.getString(row.contains("LocalKey") ? "LocalKey" : "ItemKey");
            if (plan.stage() > 2) {
                h.assertFalse(key.isBlank(), "missing addition " + row);
                bill.merge(key.substring(key.lastIndexOf('.') + 1), 1, Integer::sum);
            }
        }
        if (plan.stage() > 2) {
            int expected = switch (plan.stage()) {
                case 3 -> 56;
                case 4 -> plan.branch().equals("crusher") ? 113 : 112;
                default -> 15;
            };
            h.assertTrue(bill.values().stream().mapToInt(Integer::intValue).sum() == expected, "bill changed " + bill);
            if (plan.stage() == 3) {
                h.assertTrue(bill.getOrDefault("precision_funnel", 0) == 2 && bill.getOrDefault("barrel", 0) == 2
                    && bill.getOrDefault("iron_bars", 0) == 2 && bill.getOrDefault("oak_planks", 0) == 30,
                    "wrong starter ports or gable " + bill);
            } else {
                boolean rolls = plan.branch().equals("crusher");
                boolean upper = plan.stage() == 4;
                h.assertTrue(bill.getOrDefault("advanced_compact_water_mill", 0) == (upper ? (rolls ? 3 : 2) : 1)
                    && bill.getOrDefault("paired_roll_crusher", 0) == (upper && rolls ? 1 : 0)
                    && bill.getOrDefault("barrel", 0) == (upper && rolls ? 1 : 2)
                    && bill.getOrDefault("hopper", 0) == 3, "wrong fork or repeated machinery " + bill);
            }
            LogUtils.getLogger().info("MILL_BILL {} {} additions={}", plan.branch(), plan.stage(), bill);
        }
        var cells = plan.plan().oriented(lot.forward()).stream()
            .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
        for (var cell : cells) {
            var pos = lot.ground().offset(cell.offset());
            if (cell.matches(level, pos) || cell.clearance() || cell.symbol() == 'U' || cell.symbol() == 'f') continue;
            h.assertTrue(level.isEmptyBlock(pos), "occupied upgrade cell " + pos);
            var state = cell.sample();
            if (state.getBlock() instanceof CompactWaterMillBlock)
                state = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
            else if (plan == AUTO && state.is(Blocks.WAXED_COPPER_GRATE))
                // The book quotes iron bars. Exercise the solid infill used on the paid island.
                state = Blocks.OAK_PLANKS.defaultBlockState();
            // The island bill keeps ordinary storage. Higher tiers are optional, not local infill.
            else if (!cell.alternatives().isEmpty() && !state.is(Blocks.BARREL) && !state.is(Blocks.CHEST))
                state = (state.is(Blocks.WAXED_COPPER_GRATE)
                    ? cell.alternatives().getFirst() : cell.alternatives().getLast()).defaultBlockState();
            level.setBlockAndUpdate(pos, state);
        }
        if (plan.stage() >= 4) share(h, lot, plan);
        if (plan == WATER) for (var cell : cells) if (cell.symbol() == 'U')
            level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
    }

    private static CompoundTag establish(ServerPlayer player, WorkshopLot lot) {
        var project = new CompoundTag();
        var id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(player, MILL, project, "");
        var record = VillageCommissions.Villages.in(player.serverLevel()).workshop(id);
        record.putString("Branch", "water");
        record.putInt("Stage", 2);
        return record;
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 2400)
    public static void gearedMillKeepsOreAndFlourRoutes(GameTestHelper h) { grow(h, "ore", true); }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 2400)
    public static void gearedMillKeepsCrusherAndFlourRoutes(GameTestHelper h) { grow(h, "crusher", true); }

    private static void grow(GameTestHelper h, String branch) { grow(h, branch, false); }

    private static void grow(GameTestHelper h, String branch, boolean geared) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(MILL, h.absolutePos(new BlockPos(9, 1, 8)), Direction.SOUTH);
        var neighbor = WorkshopLot.of(MILL, lot.ground().east(9), Direction.SOUTH);
        extend(h, lot, WATER);
        extend(h, neighbor, WATER);
        var stone = WorkshopPlan.anchor(lot, MILL);
        var original = (MillstoneBlockEntity) level.getBlockEntity(stone);
        var second = (MillstoneBlockEntity) level.getBlockEntity(WorkshopPlan.anchor(neighbor, MILL));
        if (geared) {
            var hub = lot.local(1, 2, 5);
            level.setBlockAndUpdate(hub, WaterMillContent.INDUSTRIAL_HEAVY.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
            var motor = (CompactWaterMillEntity) level.getBlockEntity(hub);
            h.assertTrue(motor.setSelectedRpm(16) && motor.setReversed(true), "mill settings");
            level.setBlockAndUpdate(lot.local(1, 2, 3), ShiftTransmissionContent.INVERTED_GEARBOX.get()
                .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            level.setBlockAndUpdate(lot.local(1, 2, 4), CompoundGearboxContent.TIERS.getFirst().get().defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.NORTH));
        }
        var wheel = level.getBlockEntity(lot.local(1, 2, 5));
        var gearbox = level.getBlockEntity(lot.local(1, 2, 3));
        var player = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var record = establish(player, lot);
        var expected = record.copy();
        var copy = establish(player, neighbor).copy();
        var dry = WorkshopPlan.of(MILL, 4, branch);
        var wet = WorkshopPlan.of(MILL, 5, branch);
        var flour = AllItems.WHEAT_FLOUR.get();
        var iron = item("coppermine:iron_fines");

        class Build {
            long start;
            int savedFlour;
            MillingColumnEntity column;
            BarrelBlockEntity catchBarrel, goods;
            PrecisionExtractorEntity outlet;
            CompoundTag filter;

            boolean choose(int action) {
                var view = MillUpgrade.open(player, stone);
                return view.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(view.getUUID("Token"), action));
            }

            void ready(WorkshopPlan plan) {
                String issue = WorkshopTrial.check(level, lot, plan, true);
                h.assertTrue(issue.isEmpty(), issue);
            }

            void test(WorkshopPlan plan) {
                ready(plan);
                h.assertTrue(!choose(23) && MillUpgrade.open(player, stone).getBoolean("Ready"), "not ready " + plan.stage());
                var ticket = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
                WorkshopTrial.arm(level, lot, plan, ticket);
                h.assertFalse(WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "premature receipt");
                start = h.getTick();
            }

            void proven(WorkshopPlan plan) {
                var ticket = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
                String need = WorkshopTrial.remaining(level, lot, plan, ticket);
                h.assertTrue(need.isEmpty(), need);
            }

            void finish(WorkshopPlan plan) {
                expected.putInt("Stage", plan.stage());
                expected.putString("Branch", plan.branch());
                h.assertTrue(choose(21) && expected.equals(VillageCommissions.Villages.in(level)
                    .workshop(expected.getUUID("BuildingId"))), "promotion changed identity or lot " + plan.stage());
                h.assertTrue(original == level.getBlockEntity(stone) && wheel == level.getBlockEntity(lot.local(1, 2, 5))
                    && MillTrial.powered(original, lot) && MillTrial.powered(second, neighbor), "original drive displaced");
                if (geared) h.assertTrue(wheel instanceof CompactWaterMillEntity motor && motor.reversed()
                    && motor.selectedRpm() == 16 && Math.abs(original.getSpeed()) == 32
                    && gearbox instanceof ShiftTransmissionEntity && gearbox == level.getBlockEntity(lot.local(1, 2, 3)),
                    "mill settings or vertical gearbox changed");
                h.assertTrue(copy.equals(VillageCommissions.Villages.in(level).workshop(copy.getUUID("BuildingId"))),
                    "neighbor record changed");
                int load = 0;
                if (plan.stage() >= 4) {
                    var drive = (CompactWaterMillEntity) level.getBlockEntity(lot.local(2, 13, 5));
                    var net = drive.getOrCreateNetwork();
                    h.assertTrue(net.sources.size() == 1 && net.sources.containsKey(drive)
                        && net != original.getOrCreateNetwork(), "borrowed power");
                    for (var proof : plan.proofs()) {
                        if (level.getBlockEntity(proof.at(lot)) instanceof KineticBlockEntity part)
                            h.assertTrue(part.getOrCreateNetwork() == net && Math.abs(part.getSpeed()) == 64,
                                "detached socket " + proof.activity());
                    }
                    load = Math.round(net.calculateStress());
                    int upper = branch.equals("crusher") ? 2048 : 1024;
                    h.assertTrue(load == upper + (plan.stage() == 5 ? 512 : 0), "shared drive load changed " + load);
                }
                LogUtils.getLogger().info("MILL_GROW {} stage={} finish_ticks={} flour={} shared_su={}", branch,
                    plan.stage(), h.getTick() - start, goods.countItem(flour), load);
            }

            void automate() {
                h.assertTrue(choose(-1), "no automation guide");
                extend(h, lot, AUTO);
                outlet = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.output(MILL).at(lot));
                outlet.policy.ghosts[0] = new ItemStack(flour);
                outlet.changed();
                goods = (BarrelBlockEntity) level.getBlockEntity(lot.local(3, 2, 2));
                test(AUTO);
                ((BarrelBlockEntity) level.getBlockEntity(lot.local(-1, 2, 2))).setItem(0, new ItemStack(Items.WHEAT));
            }

            void addTower() {
                finish(AUTO);
                // The first shipment updates Cursor and LastType. Keep the entire configuration.
                filter = outlet.policy.save(level.registryAccess());
                savedFlour = goods.countItem(flour);
                h.assertTrue(savedFlour > 0, "missing actual shipment");
                var first = MillUpgrade.open(player, stone);
                h.assertTrue(first.getString("Alternative").equals(WorkshopPlan.name(MILL, 4, "crusher"))
                    && MillUpgrade.choose(player, new MillUpgrade.Choice(first.getUUID("Token"), 22)),
                    "missing fork choice");
                // Exercise the same server offer used by the book, without a graphical client.
                var selected = MillUpgrade.open(player, stone, branch);
                h.assertTrue(selected.getString("Title").equals(dry.plan().title())
                    && MillUpgrade.choose(player, new MillUpgrade.Choice(selected.getUUID("Token"), -1)),
                    "cannot start " + branch);
                var ticket = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
                h.assertTrue(ticket.getString("Branch").equals(branch)
                    && record.getUUID("BuildingId").equals(ticket.getUUID("BuildingId"))
                    && !choose(22), "selected fork changed during the guide");
                extend(h, lot, dry);
                column = (MillingColumnEntity) level.getBlockEntity(lot.local(5, 11, 5));
                if (branch.equals("crusher")) column.setOrder(MillingColumnEntity.GRAVEL);
                catchBarrel = (BarrelBlockEntity) level.getBlockEntity(lot.local(5, 7, 5));
                second.inputInv.setStackInSlot(0, new ItemStack(Items.WHEAT));
            }

            void addHeat() {
                finish(dry);
                int saved = catchBarrel.countItem(iron);
                int setting = column.productionOrder();
                h.assertTrue(choose(-1), "lost the chosen branch");
                extend(h, lot, wet);
                h.assertTrue(saved > 0 && catchBarrel == level.getBlockEntity(lot.local(5, 7, 5))
                    && catchBarrel.countItem(iron) == saved && column == level.getBlockEntity(lot.local(5, 11, 5))
                    && column.productionOrder() == setting, "extension replaced paid stock or settings");
                var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(lot.local(5, 5, 5));
                h.assertTrue(washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000,
                    "expected a dry chamber");
                var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(5, 6, 5));
                chute.policy.ghosts[0] = new ItemStack(iron);
                if (branch.equals("crusher")) {
                    chute.policy.ghosts[1] = new ItemStack(item("coppermine:copper_fines"));
                    chute.policy.ghosts[2] = new ItemStack(item("coppermine:zinc_fines"));
                }
                chute.changed();
                ((BarrelBlockEntity) level.getBlockEntity(lot.local(6, 4, 5))).setItem(0, new ItemStack(Items.CHARCOAL));
                h.assertFalse(WorkshopSpecialists.active(washer), "unearned recovery before test");
            }

            void verify() {
                finish(wet);
                h.assertTrue(WorkshopSpecialists.active(level.getBlockEntity(lot.local(5, 5, 5)))
                    && MillUpgrade.open(player, stone).getBoolean("Working"), "specialist missing");
                h.assertTrue(outlet == level.getBlockEntity(outlet.getBlockPos())
                    && filter.equals(outlet.policy.save(level.registryAccess()))
                    && goods == level.getBlockEntity(goods.getBlockPos()) && goods.countItem(flour) == savedFlour,
                    "lost front filter or output");
                h.assertTrue(VillageSchematics.completed(second, "grinding") == 1
                    && second.outputInv.getStackInSlot(0).is(flour), "other mill failed to deliver");
            }
        }
        var build = new Build();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(MillTrial.powered(original, lot)
                && MillTrial.powered(second, neighbor) && WATER.ready(level, lot), "waiting for both water drives"))
            .thenExecute(build::automate).thenWaitUntil(() -> build.proven(AUTO)).thenIdle(32)
            .thenExecute(build::addTower).thenWaitUntil(() -> build.ready(dry)).thenExecute(() -> build.test(dry))
            .thenWaitUntil(() -> {
                build.proven(dry);
                h.assertTrue(build.catchBarrel.countItem(iron) > 0, "waiting for the dry catch");
            }).thenExecute(build::addHeat).thenWaitUntil(() -> build.ready(wet)).thenExecute(() -> build.test(wet))
            .thenWaitUntil(() -> {
                build.proven(wet);
                var pickup = (BarrelBlockEntity) level.getBlockEntity(lot.local(5, 1, 5));
                h.assertTrue(pickup.countItem(Items.IRON_NUGGET) > 0, "waiting for pre-specialist pickup");
            }).thenExecute(build::verify).thenSucceed();
    }
}
