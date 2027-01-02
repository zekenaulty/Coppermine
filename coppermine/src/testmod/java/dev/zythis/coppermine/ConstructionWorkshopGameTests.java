package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static dev.zythis.coppermine.VillageBlueprint.MIX_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;
import static net.minecraft.world.item.Items.*;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** A real, placed Artisan may fill ordinary starter cells. Machinery and book trials stay with the owner. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConstructionWorkshopGameTests {
    private static final String BATCH = "construction_workshops";

    @GameTest(template = "test_room", batch = BATCH)
    public static void rotatedWorkshopSamplesKeepCranksOnTheirAxles(GameTestHelper h) {
        var axis = BlockStateProperties.AXIS;
        var side = BlockStateProperties.FACING;
        for (var facing : Direction.Plane.HORIZONTAL) {
            var right = facing.getClockWise();
            var mill = ConstructionPlan.preset("mill_house", false, false, true).oriented(facing);
            var gear = part(mill, 'G');
            var crank = part(mill, 'Y');
            h.assertTrue(AllBlocks.COGWHEEL.has(gear.sample()) && gear.sample().getValue(axis) == Direction.Axis.Y
                && gear.offset().equals(part(mill, 'M').offset().relative(facing))
                && AllBlocks.HAND_CRANK.has(crank.sample()) && crank.sample().getValue(side) == Direction.UP
                && crank.offset().equals(gear.offset().above()), "floor mill " + facing);

            var mixer = ConstructionPlan.preset("mix_house", false, false).oriented(facing);
            var drive = part(mixer, 'G');
            h.assertTrue(drive.sample().getValue(axis) == Direction.Axis.Y
                && drive.offset().equals(part(mixer, 'I').offset().relative(right))
                && part(mixer, 'K').sample().getValue(side) == Direction.DOWN
                && part(mixer, 'K').offset().equals(drive.offset().below()), "mixer " + facing);

            var press = ConstructionPlan.preset("press_house", false, false).oriented(facing);
            var head = part(press, 'H');
            h.assertTrue(head.sample().getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == right.getAxis()
                && part(press, 'X').sample().getValue(side) == right
                && part(press, 'X').offset().equals(head.offset().relative(right)), "press " + facing);
        }
        h.succeed();
    }

    private static ConstructionPlan.Cell part(List<ConstructionPlan.Cell> cells, char symbol) {
        return cells.stream().filter(c -> c.symbol() == symbol).findFirst().orElseThrow();
    }

    private static final class Shop {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final ProjectTableEntity drawer;
        final ArtisanGolemEntity worker;
        final WorkshopLot lot;
        final BlockPos floor, surface, machine;
        final UUID id;

        Shop(GameTestHelper h, VillageBlueprint family) {
            this.h = h;
            level = h.getLevel();
            lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(7, 1, 2)), Direction.SOUTH);
            floor = lot.local(1, 0, 2);
            surface = floor.above();
            machine = WorkshopPlan.anchor(lot, family);
            player = VillageBoardGameTests.viewer(level, "SiteBuilder");
            CommissionRewardGameTests.login(player);
            player.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, -1)));
            level.addNewPlayer(player);
            drawer = WorkshopPlanningGameTests.table(h, new BlockPos(6, 2, 15));
            worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
            for (var cell : family.cells(lot.ground().above(), lot.forward()))
                level.setBlockAndUpdate(cell.pos(), cell.sample(false));
            var ticket = new CompoundTag();
            ticket.putString("Design", family.name());
            var sheet = Blueprints.print(player, ticket, family.title, false);
            Copperline.child(ledger(), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
            h.assertTrue(Blueprints.place(player, sheet, lot.ground(), lot.forward()), "cannot anchor starter");
            id = ticket.getUUID("BuildingId");
        }

        CompoundTag ledger() { return VillageCommissions.ledger(player); }
        CompoundTag record() { return VillageCommissions.Villages.in(level).workshop(id); }
        long count(Item item) { return drawer.physicalSupply(new ItemStack(item)); }
        void click() {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PAPER));
            worker.assignConstruction(player);
        }
        void finish() {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 460)
    public static void blockedTripReturnsTheMixerFloorAndKeepsPlayerHeat(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        var basin = s.level.getBlockEntity(s.surface);
        s.level.removeBlock(s.floor, false);
        put(s.drawer, "minecraft:birch_planks", 1);
        var cell = new ItemStack(EquipmentContent.CELL.get());
        DriveBattery.receive(cell, 24000);
        s.worker.mobility.fittings.setStackInSlot(0, cell);

        // The dock has a usable exit, but no route to the empty Z socket.
        var center = s.worker.getBlockPos();
        for (var p : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 3, 2))) {
            if (p.getY() < center.getY()) s.level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            else if (Math.abs(p.getX() - center.getX()) == 2 || Math.abs(p.getZ() - center.getZ()) == 2
                    || p.getY() == center.getY() + 3) s.level.setBlockAndUpdate(p, Blocks.GLASS.defaultBlockState());
        }
        s.click();
        h.startSequence().thenWaitUntil(() -> {
            var load = s.worker.builder.load();
            h.assertTrue(s.worker.mobility.away() && s.worker.status().contains("No route")
                    && load.is(BIRCH_PLANKS) && load.getCount() == 1 && s.count(BIRCH_PLANKS) == 0
                    && s.level.isEmptyBlock(s.floor) && s.record().isEmpty(), "failed trip · " + s.worker.status());
        }).thenWaitUntil(() -> h.assertTrue(!s.worker.mobility.away() && s.worker.builder.load().isEmpty()
                && s.count(BIRCH_PLANKS) == 1 && s.level.isEmptyBlock(s.floor) && s.record().isEmpty(),
                "unreachable socket was filled or lost the plank · " + s.worker.status()))
          .thenExecute(() -> s.level.setBlockAndUpdate(s.floor, SolarThermalContent.HEARTH.get().defaultBlockState()))
          .thenWaitUntil(() -> h.assertTrue(s.record().getInt("Stage") == 1 && !s.worker.hasPersonalOrder(),
                  "player heater did not complete the original workshop"))
          .thenIdle(125).thenExecute(() -> {
              h.assertTrue(s.level.getBlockState(s.floor).is(SolarThermalContent.HEARTH.get())
                      && s.level.getBlockEntity(s.surface) == basin && s.count(BIRCH_PLANKS) == 1
                      && s.worker.builder.load().isEmpty() && !s.worker.mobility.away() && s.worker.batches() == 0,
                      "retry spent the refund or replaced the installed heater");
              s.finish();
          });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 500)
    public static void coveredWorkshopFloorSurvivesRegistrationAndFinish(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        var at = s.lot.local(0, 0, 2);
        var plan = WorkshopPlan.of(MIX_HOUSE, 2, "water");
        s.level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var pipe = (CopperlineConduitEntity) s.level.getBlockEntity(at);
        pipe.setSideClosed(Direction.NORTH, true);
        pipe.port(ConduitDomain.ITEM, Direction.UP).insertChannel = 5;
        pipe.portsChanged();
        s.level.setBlockAndUpdate(s.floor, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        var heater = s.level.getBlockEntity(s.floor);
        pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        put(s.drawer, "minecraft:stone_bricks", 1);
        s.click();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(s.record().getInt("Stage") == 1 && s.count(STONE_BRICKS) == 1,
                "builder did not keep the covered floor · " + s.worker.status());
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(1, 1, 0)));
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1)), "cannot start mixer upgrade");
            addDrive(s, s.lot, MIX_HOUSE);
        }).thenWaitUntil(() -> {
            var issue = WorkshopTrial.check(s.level, s.lot, plan, false);
            h.assertTrue(issue.isEmpty(), "waiting for water drive · " + issue);
        }).thenExecute(() -> {
            var view = MillUpgrade.open(s.player, s.machine);
            var rows = view.getList("Cells", 10);
            var floor = rows.stream().map(CompoundTag.class::cast)
                .filter(c -> c.getInt("X") == 0 && c.getInt("Y") == 0 && c.getInt("Z") == 2)
                .findFirst().orElseThrow();
            h.assertTrue("keep".equals(floor.getString("State")) && !view.getBoolean("Ready"),
                "lost floor credit or skipped setup " + floor);
            MixingOrderGameTests.commission(h, s.player, s.id);
            h.assertTrue(MillUpgrade.open(s.player, s.machine).getBoolean("Ready"), "setup did not enable Finish");
            var finish = action(s, 21);
            pipe.setFacade(null);
            h.assertFalse(MillUpgrade.choose(s.player, finish), "stale Finish accepted bare conduit");
            h.assertTrue(s.record().getInt("Stage") == 1 && plan.issue(s.level, s.lot).contains(at.toShortString()),
                "lost claim or did not locate uncovered pipe");
            pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2,
                "repaired floor did not qualify");
            var site = CompletedBuilding.find(s.level, s.id);
            pipe.setFacade(Blocks.DIRT.defaultBlockState());
            h.assertTrue(site.status(s.level, true).detail().contains(at.toShortString()), "wrong cover went unnoticed");
            pipe.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
            h.assertTrue("Running".equals(site.status(s.level, true).label()) && s.record().getInt("Stage") == 2
                && s.level.getBlockEntity(at) == pipe && s.level.getBlockEntity(s.floor) == heater
                && pipe.isSideClosed(Direction.NORTH) && pipe.port(ConduitDomain.ITEM, Direction.UP).insertChannel == 5
                && s.count(STONE_BRICKS) == 1, "revalidation altered the site, pipe or spares");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void coldMixerUsesAnOrdinaryPlankUnderTheBasin(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        var original = s.level.getBlockEntity(s.machine);
        var basin = s.level.getBlockEntity(s.surface);
        s.level.removeBlock(s.floor, false);
        put(s.drawer, "minecraft:birch_planks", 1);
        put(s.drawer, "minecraft:stone", 4);
        s.click();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(s.floor).is(Blocks.BIRCH_PLANKS) && s.count(BIRCH_PLANKS) == 0,
                    "missed legal floor under Basin · " + s.worker.status());
            h.assertTrue(s.level.getBlockEntity(s.surface) == basin && basin instanceof BasinBlockEntity
                    && s.level.getBlockEntity(s.machine) == original && original instanceof KineticBlockEntity
                    && s.record().getInt("Stage") == 1 && s.count(STONE) == 4 && s.worker.batches() == 0,
                    "lost machinery, failed to finish or crafted over available stock");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void requestedBrickFloorKeepsTheCheaperPlanks(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        s.level.removeBlock(s.floor, false);
        put(s.drawer, "minecraft:birch_planks", 1);
        put(s.drawer, "minecraft:stone", 4);
        s.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BRICK));
        s.click();
        h.startSequence().thenIdle(65).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(s.floor).is(Blocks.STONE_BRICKS) && s.record().getInt("Stage") == 1
                    && s.count(BIRCH_PLANKS) == 1 && s.count(STONE) == 0 && s.count(STONE_BRICKS) == 3
                    && s.worker.batches() == 1, "incorrect masonry bill · " + s.worker.status());
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 160)
    public static void pressWaitsForManualSurfaceAndKeepsAssistedBasin(GameTestHelper h) {
        var s = new Shop(h, PRESS_HOUSE);
        var press = s.level.getBlockEntity(s.machine);
        var post = s.lot.local(0, 3, 0);
        var roof = s.lot.local(1, 4, 1);
        s.level.removeBlock(s.surface, false);
        s.level.removeBlock(post, false);
        s.level.removeBlock(roof, false);
        put(s.drawer, "create:depot", 1);
        put(s.drawer, "create:basin", 1);
        put(s.drawer, "minecraft:oak_fence", 1);
        put(s.drawer, "minecraft:cobblestone", 1);
        put(s.drawer, "minecraft:oak_slab", 1);
        s.click();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(s.level.isEmptyBlock(s.surface) && s.worker.status().contains("Depot")
                    && s.worker.status().contains("Basin") && s.record().isEmpty()
                    && s.level.getBlockState(post).is(Blocks.COBBLESTONE) && s.level.getBlockState(roof).is(Blocks.OAK_SLAB)
                    && s.count(OAK_FENCE) == 1 && s.count(COBBLESTONE) == 0 && s.count(OAK_SLAB) == 0, "surface or trim · " + s.worker.status());
            s.click();
            s.level.setBlockAndUpdate(s.surface, Blocks.BARREL.defaultBlockState());
            s.click();
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(s.surface).is(Blocks.BARREL) && s.record().isEmpty()
                    && s.worker.status().contains("clear"), "worker damaged or accepted the barrel");
            s.level.setBlockAndUpdate(s.surface, AllBlocks.BASIN.getDefaultState());
            var basin = (BasinBlockEntity) s.level.getBlockEntity(s.surface);
            h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(STONE, 2), false)
                    .isEmpty(), "Basin refused staged payment");
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(s.level.getBlockEntity(s.machine) == press && press instanceof KineticBlockEntity
                    && s.level.getBlockEntity(s.surface) instanceof BasinBlockEntity basin
                    && OreAssayMachineGameTests.count(basin.getInputInventory(), STONE) == 2
                    && s.count(AllBlocks.BASIN.asItem()) == 1 && s.count(AllBlocks.DEPOT.asItem()) == 1
                    && s.worker.batches() == 0 && !s.worker.hasPersonalOrder() && s.record().getInt("Stage") == 1,
                    "lost working surface, stock or press");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void doNotFireOverAnInstalledHeaterOrAcceptAnUnsafeOne(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        s.level.removeBlock(s.floor, false);
        put(s.drawer, "create:blaze_burner", 1);
        s.click();
        h.startSequence().thenIdle(20).thenExecute(() -> {
            h.assertTrue(s.level.isEmptyBlock(s.floor) && s.worker.hasPersonalOrder() && s.record().isEmpty(),
                    "placed machinery or completed an unsupported Basin");
            s.level.setBlockAndUpdate(s.floor, Blocks.MAGMA_BLOCK.defaultBlockState());
            put(s.drawer, "minecraft:stone_bricks", 2);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(s.floor).is(Blocks.MAGMA_BLOCK) && s.record().isEmpty()
                    && s.worker.status().contains("clear"), "unsafe heat counted or removed");
            s.level.setBlockAndUpdate(s.floor, SolarThermalContent.HEARTH.get().defaultBlockState());
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(s.floor).is(SolarThermalContent.HEARTH.get())
                    && s.record().getInt("Stage") == 1 && s.count(STONE_BRICKS) == 2
                    && s.count(AllBlocks.BLAZE_BURNER.asItem()) == 1 && s.worker.batches() == 0,
                    "overbuilt a safe heater or spent the wrong input");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void upgradesKeepTheSurfaceAndHeatSocketAtEveryBearing(GameTestHelper h) {
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(12, 1, 12));
        var burner = AllBlocks.BLAZE_BURNER.getDefaultState();
        var floors = List.of(Blocks.BIRCH_PLANKS, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE,
                Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.END_STONE_BRICKS, Blocks.CUT_SANDSTONE, Blocks.TERRACOTTA);
        var heaters = List.of(SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState(),
                SolarThermalContent.HEARTH.get().defaultBlockState(),
                burner.setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        for (var facing : Direction.Plane.HORIZONTAL) {
            var at = WorkshopLot.of(MIX_HOUSE, ground, facing).local(1, 0, 2);
            for (int tier = 1; tier <= 5; tier++) {
                var press = socket(PRESS_HOUSE, tier, facing, tier == 1 ? 'Q' : 'D');
                var left = WorkshopLot.of(PRESS_HOUSE, ground, facing).local(-1, 0, 2);
                var seat = socket(PRESS_HOUSE, tier, facing, 'Z');
                var heat = socket(MIX_HOUSE, tier, facing, 'Z');
                var floor = socket(MIX_HOUSE, tier, facing, 'F');
                h.assertTrue(ground.offset(seat.offset()).equals(tier == 1 ? at : left)
                        && ground.offset(heat.offset()).equals(at) && ground.offset(press.offset()).equals(at.above()),
                        "socket moved at " + facing + " tier " + tier);
                for (var block : List.of(AllBlocks.DEPOT.get(), AllBlocks.BASIN.get(), Blocks.BARREL)) {
                    level.setBlock(at.above(), block.defaultBlockState(), 2);
                    h.assertTrue(press.matches(level, at.above()) == (block == AllBlocks.DEPOT.get()
                        || tier == 1 && (block == AllBlocks.BASIN.get())), "wrong surface " + block);
                    if (tier > 1) {
                        var second = socket(PRESS_HOUSE, tier, facing, 'V');
                        h.assertTrue(ground.offset(second.offset()).equals(left.above())
                            && second.matches(level, at.above()) == (block == AllBlocks.BASIN.get()), "left surface " + block);
                    }
                }
                level.removeBlock(at.above(), false);
                for (var block : floors) {
                    level.setBlock(at, block.defaultBlockState(), 2);
                    h.assertTrue(seat.matches(level, at) && heat.matches(level, at) && floor.matches(level, at), "lost floor " + block);
                }
                for (var state : heaters) {
                    level.setBlock(at, state, 2);
                    h.assertTrue(seat.matches(level, at) && heat.matches(level, at) && !floor.matches(level, at),
                        "heater eligibility " + state);
                    level.setBlock(at.above(), AllBlocks.DEPOT.getDefaultState(), 2);
                    h.assertFalse(seat.matches(level, at), "heater under a Depot");
                    level.setBlock(at.above(), AllBlocks.BASIN.getDefaultState(), 2);
                    h.assertTrue(seat.matches(level, at) && heat.matches(level, at), "heater under a Basin");
                }
                for (var state : List.of(Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(),
                        burner.setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.NONE))) {
                    level.setBlock(at, state, 2);
                    h.assertFalse(seat.matches(level, at) || heat.matches(level, at), "invalid heat accepted " + state);
                }
                level.removeBlock(at.above(), false);
                level.removeBlock(at, false);
            }
        }
        h.succeed();
    }

    private static ConstructionPlan.Cell socket(VillageBlueprint family, int tier, Direction facing, char symbol) {
        var plan = tier == 1 ? ConstructionPlan.preset(family.name(), false, false)
                : WorkshopPlan.of(family, tier, tier == 2 ? "water" : tier == 3 ? "automatic"
                        : WorkshopPlan.specialty(family)).plan();
        return part(plan.oriented(facing), symbol);
    }

    private static MillUpgrade.Choice action(Shop s, int action) {
        s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BOOK));
        var offer = MillUpgrade.open(s.player, s.machine);
        s.h.assertTrue(offer.hasUUID("Token"), "no offer for original machine");
        return new MillUpgrade.Choice(offer.getUUID("Token"), action);
    }

    // The helper supplies parts by hand, swapping only the hand crank. The wheel must drive the machine.
    private static void addDrive(Shop s, WorkshopLot lot, VillageBlueprint family) {
        var cells = WorkshopPlan.of(family, 2, "water").plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
        for (var cell : cells) {
            var at = lot.ground().offset(cell.offset());
            if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(s.level, at)) continue;
            s.h.assertTrue(s.level.isEmptyBlock(at) || at.equals(lot.drive(family)), "unexpected rebuild " + at);
            s.level.setBlockAndUpdate(at, cell.sample());
        }
        for (var cell : cells) if (cell.symbol() == 'U')
            s.level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 900)
    public static void assistingOnePressCannotSpendOnItsUpgradeOrAdvanceItsNeighbor(GameTestHelper h) {
        var s = new Shop(h, PRESS_HOUSE);
        var press = (KineticBlockEntity) s.level.getBlockEntity(s.machine);
        var depot = (DepotBlockEntity) s.level.getBlockEntity(s.surface);
        var gap = s.lot.local(3, 0, 1);
        s.level.removeBlock(gap, false);
        put(s.drawer, "minecraft:stone_bricks", 2);
        s.click();
        // A second, already established press has the same family, owner and facing.
        var other = WorkshopLot.of(PRESS_HOUSE, h.absolutePos(new BlockPos(17, 1, 2)), Direction.SOUTH);
        for (var cell : PRESS_HOUSE.cells(other.ground().above(), other.forward()))
            s.level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        var otherId = UUID.randomUUID();
        var plot = new CompoundTag();
        Copperline.child(plot, Blueprints.PAPER).putUUID("BuildingId", otherId);
        other.record(s.player, PRESS_HOUSE, plot, "");
        var neighbor = (KineticBlockEntity) s.level.getBlockEntity(WorkshopPlan.anchor(other, PRESS_HOUSE));
        var second = (DepotBlockEntity) s.level.getBlockEntity(other.local(1, 1, 2));
        var registry = VillageCommissions.Villages.in(s.level);
        var original = registry.workshop(otherId).copy();
        long[] charged = new long[2];
        addDrive(s, other, PRESS_HOUSE);
        h.startSequence().thenIdle(30).thenExecute(() -> {
            h.assertTrue(s.level.getBlockState(gap).is(Blocks.STONE_BRICKS) && s.count(STONE_BRICKS) == 1
                    && s.record().getInt("Stage") == 1 && !s.worker.hasPersonalOrder(), "starter did not settle");
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(1, 1, 0)));
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1)), "cannot begin retrofit");
            UUID attempt = s.ledger().getCompound(MillUpgrade.KEY).getUUID("Copy");
            s.click();
            // The owner can assign their own upgrade guide. Assigning never signs off the drive.
            h.assertTrue(s.worker.hasPersonalOrder() && !MillUpgrade.choose(s.player, action(s, 21)),
                    "refused the owner's upgrade or signed unfinished drive");
            s.click();
            h.assertTrue(!s.worker.hasPersonalOrder(), "paper did not stop the upgrade");
            addDrive(s, s.lot, PRESS_HOUSE);
            var stale = action(s, 21);
            h.assertTrue(Blueprints.recover(s.player) == 1 && !MillUpgrade.choose(s.player, stale)
                    && s.record().getInt("Stage") == 1, "canceled guide granted advancement");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1))
                    && !attempt.equals(s.ledger().getCompound(MillUpgrade.KEY).getUUID("Copy")),
                    "reopening reused canceled authority");
        }).thenWaitUntil(() -> {
            for (var lot : List.of(s.lot, other)) {
                var wait = WorkshopTrial.check(s.level, lot, WorkshopPlan.of(PRESS_HOUSE, 2, "water"), true);
                h.assertTrue(wait.isEmpty(), "waiting for drive · " + wait);
            }
        }).thenExecute(() -> {
            MillUpgrade.open(s.player, s.machine);
            PressingHouseGameTests.commission(h, s.player, s.id);
            h.assertTrue(MillUpgrade.open(s.player, s.machine).getBoolean("Ready"), "cannot finish empty press");
            var drive = WorkshopPlan.of(PRESS_HOUSE, 2, "water");
            var ticket = s.ledger().getCompound(MillUpgrade.KEY);
            WorkshopTrial.arm(s.level, s.lot, drive, ticket);
            h.assertFalse(WorkshopTrial.remaining(s.level, s.lot, drive, ticket).isEmpty(), "receipt without a fresh sample");
            charged[0] = s.level.getGameTime();
            second.setHeldItem(new ItemStack(COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(second.getHeldItem().is(CopperlineGameTests.sheet()),
                "waiting for neighbor copper sheet")).thenExecute(() -> {
            h.assertFalse(WorkshopTrial.remaining(s.level, s.lot, WorkshopPlan.of(PRESS_HOUSE, 2, "water"),
                s.ledger().getCompound(MillUpgrade.KEY)).isEmpty(), "neighbor paid for the selected press");
            charged[1] = s.level.getGameTime();
            depot.setHeldItem(new ItemStack(COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(((BarrelBlockEntity) s.level.getBlockEntity(s.lot.local(2, 1, 2))).countItem(CopperlineGameTests.sheet()) == 1,
                "waiting for first copper sheet")).thenExecute(() -> {
            h.assertTrue(WorkshopTrial.remaining(s.level, s.lot, WorkshopPlan.of(PRESS_HOUSE, 2, "water"),
                s.ledger().getCompound(MillUpgrade.KEY)).isEmpty(), "missing selected press receipt");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2
                    && !s.ledger().contains(MillUpgrade.KEY) && registry.workshop(otherId).equals(original),
                    "wrong workshop advanced");
            h.assertTrue(s.level.getBlockEntity(s.machine) == press && s.level.getBlockEntity(s.surface) == depot
                    && s.level.getBlockEntity(neighbor.getBlockPos()) == neighbor
                    && s.level.getBlockEntity(second.getBlockPos()) == second
                    && Math.abs(press.getSpeed()) == 8 && Math.abs(neighbor.getSpeed()) == 8
                    && depot.getHeldItem().isEmpty() && second.getHeldItem().getCount() == 1
                    && s.count(STONE_BRICKS) == 1 && s.worker.batches() == 0, "lost a press, drive, sheet or drawer stock");
            com.mojang.logging.LogUtils.getLogger().info("Workshop presses at 8 RPM, ticks from copper to sheet: neighbor {}, selected {}",
                    charged[1] - charged[0], s.level.getGameTime() - charged[1]);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1000)
    public static void cancelingTheGuideKeepsAColdChargeAndTheOriginalWorkingMixer(GameTestHelper h) {
        var s = new Shop(h, MIX_HOUSE);
        var mixer = (KineticBlockEntity) s.level.getBlockEntity(s.machine);
        var basin = (BasinBlockEntity) s.level.getBlockEntity(s.surface);
        var drive = WorkshopPlan.of(MIX_HOUSE, 2, "water");
        var gap = s.lot.local(3, 0, 1);
        s.level.setBlockAndUpdate(s.floor, AllBlocks.BLAZE_BURNER.getDefaultState()
                .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var heater = s.level.getBlockEntity(s.floor);
        s.level.removeBlock(gap, false);
        put(s.drawer, "minecraft:cobblestone", 2);
        s.click();
        long[] lit = new long[1];
        h.startSequence().thenIdle(30).thenExecute(() -> {
            h.assertTrue(s.record().getInt("Stage") == 1 && s.level.getBlockState(gap).is(Blocks.COBBLESTONE)
                    && s.count(COBBLESTONE) == 1 && s.level.getBlockEntity(s.floor) == heater,
                    "did not preserve the heater");
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(1, 1, 0)));
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1)), "cannot start mixer upgrade");
            addDrive(s, s.lot, MIX_HOUSE);
        }).thenWaitUntil(() -> {
            var wait = WorkshopTrial.check(s.level, s.lot, drive, true);
            h.assertTrue(wait.isEmpty(), "mixer drive · " + wait);
        }).thenExecute(() -> {
            WorkshopTrial.arm(s.level, s.lot, drive, s.ledger().getCompound(MillUpgrade.KEY));
            for (var item : List.of(COPPER_INGOT, AllItems.ZINC_INGOT.get()))
                h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(item), false)
                        .isEmpty(), "cannot charge the original Basin");
        }).thenIdle(100).thenExecute(() -> {
            h.assertTrue(MillUpgrade.open(s.player, s.machine).getList("Steps", 8).toString().contains("Brass needs Kindled")
                    && basin.getOutputInventory().isEmpty() && !WorkshopTrial.remaining(s.level, s.lot, drive,
                    s.ledger().getCompound(MillUpgrade.KEY)).isEmpty(),
                    "cold charge credited");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 20)) && !s.ledger().contains(MillUpgrade.KEY)
                    && OreAssayMachineGameTests.count(basin.getInputInventory(), COPPER_INGOT) == 1
                    && OreAssayMachineGameTests.count(basin.getInputInventory(), AllItems.ZINC_INGOT.get()) == 1,
                    "cancel lost the charge");
            lit[0] = s.level.getGameTime();
            BlazeBurnerBlock.tryInsert(s.level.getBlockState(s.floor), s.level, s.floor, new ItemStack(CHARCOAL),
                    false, false, false);
        }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(basin.getOutputInventory(),
                AllItems.BRASS_INGOT.get()) == 2, "waiting for brass after cancel")).thenExecute(() -> {
            h.assertTrue(MillUpgrade.open(s.player, s.machine).getList("Steps", 8).toString().contains("Brass has enough heat")
                    && s.level.getBlockEntity(s.machine) == mixer && s.level.getBlockEntity(s.surface) == basin
                    && s.level.getBlockEntity(s.floor) == heater && Math.abs(mixer.getSpeed()) == 32
                    && basin.getInputInventory().isEmpty() && s.count(COBBLESTONE) == 1
                    && s.worker.batches() == 0, "machine, inventory or power changed");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1)) && !MillUpgrade.open(s.player, s.machine).getBoolean("Ready")
                && !s.ledger().getCompound(MillUpgrade.KEY).hasUUID(WorkshopTrial.KEY), "canceled setup carried forward");
            var goods = basin.getOutputInventory().extractItem(0, 64, false);
            h.assertTrue(goods.is(AllItems.BRASS_INGOT.get()) && goods.getCount() == 2 && s.player.getInventory().add(goods),
                "failed to collect both brass before setup");
            MixingOrderGameTests.commission(h, s.player, s.id);
            h.assertTrue(MillUpgrade.open(s.player, s.machine).getBoolean("Ready")
                    && s.player.getInventory().countItem(AllItems.BRASS_INGOT.get()) == 2
                    && !s.ledger().getCompound(MillUpgrade.KEY).hasUUID(WorkshopTrial.KEY)
                    && s.record().getInt("Stage") == 1 && MillUpgrade.cancel(s.player),
                    "canceled trial advanced a fresh attempt");
            com.mojang.logging.LogUtils.getLogger().info("Workshop mixer at 32 RPM, ticks from fuel to two brass: {}",
                    s.level.getGameTime() - lit[0]);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 700)
    public static void pressFinishesAnOldGuideWithoutARecipeAndKeepsTheRetrofit(GameTestHelper h) {
        var s = new Shop(h, PRESS_HOUSE);
        var at = s.lot.local(4, 2, 2);
        var hub = s.lot.local(5, 2, 2);
        var plan = WorkshopPlan.of(PRESS_HOUSE, 2, "water");
        var depot = (DepotBlockEntity) s.level.getBlockEntity(s.surface);
        var press = (KineticBlockEntity) s.level.getBlockEntity(s.machine);
        var gear = CompoundGearboxContent.TIERS.getFirst().get().defaultBlockState();
        var high = BlockStateProperties.FACING;
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        var motor = new CompactWaterMillEntity[1];
        var pieces = List.of(at, hub, hub.below(), hub.below().north(), hub.below().west());
        Blueprints.refresh(s.player, s.ledger().getCompound(Blueprints.PERSONAL));
        s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(1, 1, 0)));
        h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "starter guide");
        addDrive(s, s.lot, PRESS_HOUSE);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(WorkshopTrial.check(s.level, s.lot, plan, false).isEmpty(), "drive settling");
        }).thenExecute(() -> {
            MillUpgrade.open(s.player, s.machine);
            PressingHouseGameTests.commission(h, s.player, s.id);
            var view = MillUpgrade.open(s.player, s.machine);
            h.assertTrue(view.getBoolean("Ready") && press.getSpeed() == -8, view.getString("Status"));
        }).thenExecute(() -> {
            var old = s.ledger().getCompound(MillUpgrade.KEY);
            WorkshopTrial.arm(s.level, s.lot, plan, old);
            s.ledger().put(MillUpgrade.KEY, old.copy());
            var stale = action(s, 21);
            s.level.setBlockAndUpdate(at, gear.setValue(high, Direction.WEST));
            String problem = WorkshopTrial.check(s.level, s.lot, plan, false);
            h.assertTrue(problem.contains(at.toShortString()) && problem.contains("HIGH east"), problem);
            h.assertFalse(MillUpgrade.choose(s.player, stale), "stale Finish ignored alignment");
            s.level.setBlockAndUpdate(at, gear.setValue(high, Direction.EAST));
        }).thenWaitUntil(() -> h.assertTrue(press.getSpeed() == 16 && WorkshopTrial.check(s.level, s.lot, plan, false).isEmpty(),
            "2x on stock wheel")).thenExecute(() -> {
            s.level.setBlockAndUpdate(at, CompoundGearboxContent.TIERS.get(2).get().defaultBlockState()
                .setValue(high, Direction.EAST));
        }).thenWaitUntil(() -> h.assertTrue(press.isOverStressed() && MillUpgrade.open(s.player, s.machine)
            .getString("Status").contains("Overloaded"), "8x stock drive did not stop"))
        .thenExecute(() -> {
            h.assertFalse(MillUpgrade.choose(s.player, action(s, 21)), "overload qualified");
            s.level.setBlockAndUpdate(at, shaft);
            var water = hub.below();
            s.level.setBlockAndUpdate(hub, Blocks.AIR.defaultBlockState());
            s.level.setBlockAndUpdate(water, Blocks.AIR.defaultBlockState());
            s.level.setBlockAndUpdate(water.north(), Blocks.COBBLESTONE.defaultBlockState());
            s.level.setBlockAndUpdate(water.west().south(), Blocks.COBBLESTONE.defaultBlockState());
            s.level.setBlockAndUpdate(water.west(), Blocks.COBBLESTONE_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
            var inlet = water.west();
            h.assertTrue(s.level.getBlockState(inlet).getBlock() instanceof net.minecraft.world.level.block.LiquidBlockContainer stair
                && stair.placeLiquid(s.level, inlet, s.level.getBlockState(inlet),
                    net.minecraft.world.level.material.Fluids.WATER.defaultFluidState()), "cannot fill stair");
            s.level.setBlockAndUpdate(hub, WaterMillContent.STANDARD.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
            motor[0] = (CompactWaterMillEntity) s.level.getBlockEntity(hub);
            h.assertTrue(motor[0].setSelectedRpm(32), "32 RPM selection");
        }).thenWaitUntil(() -> {
            var view = MillUpgrade.open(s.player, s.machine);
            h.assertTrue(view.getBoolean("Ready") && press.getSpeed() == -32 && motor[0].networkBudget() == 1024
                && motor[0].networkDemand() == 512, "compact alone " + view.getString("Status") + " " + press.getSpeed());
        }).thenExecute(() -> {
            s.level.setBlockAndUpdate(at, gear.setValue(high, Direction.EAST));
            depot.setHeldItem(new ItemStack(FLINT, 3));
            put(s.drawer, "create:shaft", 2);
            put(s.drawer, "create:water_wheel", 1);
            s.click();
            s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BOOK));
        }).thenIdle(30).thenExecute(() -> {
            h.assertTrue(press.getSpeed() == 64 && motor[0].networkDemand() == 1024 && !s.worker.hasPersonalOrder()
                && s.count(AllBlocks.SHAFT.asItem()) == 2 && s.count(AllBlocks.WATER_WHEEL.asItem()) == 1, "golem or drive changed");
            h.assertTrue(s.level.isEmptyBlock(hub.below().west(2)), "water escaped the lot");
            var view = MillUpgrade.open(s.player, s.machine);
            h.assertTrue(view.getBoolean("Ready") && !view.contains("CanTest")
                && !view.get("Steps").toString().contains("Choose Test"), view.getString("Status"));
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2,
                "old guide required a receipt");
            var next = WorkshopPlan.of(PRESS_HOUSE, 3, "automatic");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "automatic guide");
            for (var cell : next.oriented(s.lot)) {
                var pos = s.lot.ground().offset(cell.offset());
                if (cell.matches(s.level, pos)) continue;
                h.assertTrue(s.level.isEmptyBlock(pos) && !pieces.contains(pos), "unexpected rebuild " + pos);
                s.level.setBlockAndUpdate(pos, cell.sample());
            }
            // Clear work by hand before commissioning new connections. Return the very same stack.
            var held = depot.getHeldItem();
            h.assertTrue(held.is(FLINT) && held.getCount() == 3, "upgrade lost work");
            depot.setHeldItem(ItemStack.EMPTY);
            MillUpgrade.open(s.player, s.machine);
            PressingHouseGameTests.commission(h, s.player, s.id);
            depot.setHeldItem(held);
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 3,
                "Tier III needed a sample");
            for (var target : List.of(next, WorkshopPlan.of(PRESS_HOUSE, 4, "forge"), WorkshopPlan.of(PRESS_HOUSE, 5, "forge"))) {
                var survey = WaterMillPlan.survey(s.level, s.lot, target);
                int kept = 0;
                for (int i = 0; i < survey.size(); i++) {
                    var cell = survey.getCompound(i);
                    if (!pieces.contains(s.lot.local(cell.getInt("X"), cell.getInt("Y"), cell.getInt("Z")))) continue;
                    h.assertTrue("keep".equals(cell.getString("State")) && !cell.contains("Item")
                        && !cell.contains("ItemKey"), "billed twice " + cell);
                    kept++;
                }
                h.assertTrue(kept == pieces.size(), "drive omitted");
            }
            h.assertTrue(depot.getHeldItem().is(FLINT) && depot.getHeldItem().getCount() == 3
                && s.level.getBlockEntity(s.surface) == depot && s.level.getBlockEntity(s.machine) == press
                && s.level.getBlockEntity(hub) == motor[0] && motor[0].selectedRpm() == 32
                && !press.getPersistentData().hasUUID("WorkshopTestId"), "inventory, machine or settings changed");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = "workshop_turns", timeoutTicks = 600)
    public static void blastFinishRechecksTheSignalAndLeavesTheInstalledTurnAlone(GameTestHelper h) {
        var family = VillageBlueprint.BLAST_HOUSE;
        var s = new Shop(h, family);
        var turn = s.lot.local(5, 2, 2);
        var shaft = s.lot.local(5, 2, 4);
        Blueprints.refresh(s.player, s.ledger().getCompound(Blueprints.PERSONAL));
        s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(3, 1, 0)));
        h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "no blast guide");
        addDrive(s, s.lot, family);
        s.level.setBlockAndUpdate(shaft, CompoundGearboxContent.TIERS.getFirst().get()
            .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        s.level.setBlockAndUpdate(turn, ShiftTransmissionContent.INVERTED_GEARBOX.get()
            .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        var box = s.level.getBlockEntity(turn);
        var fan = s.level.getBlockEntity(s.machine);
        var attempt = new MillUpgrade.Choice[1];
        h.startSequence().thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(s.level, s.lot, family), "wrong air"))
            .thenExecute(() -> {
                put(s.drawer, "create:gearbox", 1);
                put(s.drawer, "create:shaft", 1);
                s.click();
                s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BOOK));
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(!s.worker.hasPersonalOrder() && s.count(AllBlocks.GEARBOX.asItem()) == 1
                    && s.count(AllBlocks.SHAFT.asItem()) == 1, "worker claimed the guide or charged for fitted parts");
                var view = MillUpgrade.open(s.player, s.machine);
                h.assertTrue(view.getBoolean("Ready"), view.getString("Status"));
                attempt[0] = new MillUpgrade.Choice(view.getUUID("Token"), 21);
                s.level.setBlockAndUpdate(turn.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            }).thenWaitUntil(() -> h.assertTrue(!WorkshopFanDrive.safe(s.level, s.lot, family)
                && s.level.getBlockState(turn).getValue(BlockStateProperties.POWERED), "signal not applied"))
            .thenExecute(() -> {
                h.assertFalse(MillUpgrade.choose(s.player, attempt[0]), "stale Finish accepted reversed airflow");
                h.assertTrue(s.record().getInt("Stage") == 1, "reversed drive earned a tier");
                s.level.removeBlock(turn.above(), false);
            }).thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(s.level, s.lot, family), "air did not recover"))
            .thenExecute(() -> {
                h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)), "corrected turn did not qualify");
                h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "Tier III did not offer a guide");
                var target = WorkshopPlan.of(family, 3, "automatic");
                for (var cell : target.oriented(s.lot)) {
                    var pos = s.lot.ground().offset(cell.offset());
                    if (cell.matches(s.level, pos)) continue;
                    h.assertTrue(s.level.isEmptyBlock(pos) && !pos.equals(turn), "unexpected rebuild " + pos);
                    s.level.setBlockAndUpdate(pos, cell.sample());
                }
                h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 3
                    && box == s.level.getBlockEntity(turn) && fan == s.level.getBlockEntity(s.machine)
                    && s.count(AllBlocks.GEARBOX.asItem()) == 1, "upgrade lost the working turn or paid twice");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = "workshop_storage", timeoutTicks = 500)
    public static void paidPressGuideKeepsPlayerStorageAndDoesNotRequestAnotherBarrel(GameTestHelper h) {
        var s = new Shop(h, PRESS_HOUSE);
        Blueprints.refresh(s.player, s.ledger().getCompound(Blueprints.PERSONAL));
        var pos = s.lot.local(-1, 1, 0);
        s.player.setPos(Vec3.atBottomCenterOf(pos.north()));
        h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "starter guide");
        addDrive(s, s.lot, PRESS_HOUSE);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(WorkshopTrial.check(s.level, s.lot,
              WorkshopPlan.of(PRESS_HOUSE, 2, "water"), false).isEmpty(), "water"))
          .thenExecute(() -> {
              MillUpgrade.open(s.player, s.machine);
              PressingHouseGameTests.commission(h, s.player, s.id);
              h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2,
                  "water stage");
              h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "automatic guide");
              var plan = WorkshopPlan.of(PRESS_HOUSE, 3, "automatic");
              var back = s.lot.local(-1, 1, 4);
              s.level.setBlockAndUpdate(back, TieredStorageContent.barrel(StorageTier.IRON).defaultBlockState());
              for (var cell : plan.oriented(s.lot)) {
                  var at = s.lot.ground().offset(cell.offset());
                  if (cell.matches(s.level, at)) continue;
                  h.assertTrue(s.level.isEmptyBlock(at), "replacing installed stock at " + at);
                  s.level.setBlockAndUpdate(at, cell.sample());
              }
              var old = (BarrelBlockEntity) s.level.getBlockEntity(pos);
              old.setItem(26, new ItemStack(FLINT, 11));
              s.player.setGameMode(GameType.SURVIVAL);
              var kit = new ItemStack(TieredStorageContent.kit(StorageTier.COPPER));
              s.player.setItemInHand(InteractionHand.MAIN_HAND, kit);
              var hit = new BlockHitResult(Vec3.atCenterOf(pos.north()).add(0, 0, .5),
                  Direction.NORTH, pos, false);
              h.assertTrue(s.player.gameMode.useItemOn(s.player, s.level, kit, InteractionHand.MAIN_HAND, hit).consumesAction()
                  && kit.isEmpty(), "storage kit not paid");
              put(s.drawer, "minecraft:barrel", 2);
              s.click();
          }).thenExecuteAfter(32, () -> {
              var kept = (TieredStorageEntity) s.level.getBlockEntity(pos);
              WorkshopStorageGameTests.reload(kept);
              h.assertTrue(!s.worker.hasPersonalOrder() && s.count(BARREL) == 2
                  && kept.countItem(FLINT) == 11 && kept.tier() == StorageTier.COPPER, "builder or reload changed storage");
              s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BOOK));
              MillUpgrade.open(s.player, s.machine);
              PressingHouseGameTests.commission(h, s.player, s.id);
              h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 3
                  && s.level.getBlockEntity(pos) == kept && kept.countItem(FLINT) == 11
                  && s.level.getBlockState(s.lot.local(-1, 1, 4)).is(TieredStorageContent.barrel(StorageTier.IRON)),
                  "finish replaced a port or required a demonstration");
              s.finish();
          });
    }

    @GameTest(template = "works_lot", batch = "workshop_basin", timeoutTicks = 1100)
    public static void aColdBurnerSurvivesFinishAndOnlyTheHotPressRecipeWaits(GameTestHelper h) {
        var s = new Shop(h, PRESS_HOUSE);
        h.assertTrue(WorkshopInstructions.basinHeat(s.level, s.lot, PRESS_HOUSE).isEmpty(), "heat cue on Depot");
        s.level.setBlockAndUpdate(s.surface, AllBlocks.BASIN.getDefaultState());
        s.level.setBlockAndUpdate(s.floor, AllBlocks.BLAZE_BURNER.getDefaultState()
            .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        var heater = s.level.getBlockEntity(s.floor);
        var floor = s.lot.local(-1, 0, 2);
        class Moved {
            net.minecraft.world.level.block.entity.BlockEntity burner;
            BasinBlockEntity basin;
        }
        var moved = new Moved();
        var coal = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
        s.level.removeBlock(s.lot.local(3, 0, 1), false);
        put(s.drawer, "minecraft:cobblestone", 2);
        s.click();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(s.record().getInt("Stage") == 1 && s.count(COBBLESTONE) == 1
                && heater != null && s.level.getBlockEntity(s.floor) == heater, "starter lost the cold burner");
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(1, 1, 0)));
            h.assertTrue(MillUpgrade.choose(s.player, action(s, -1)), "no guide");
            h.assertFalse(MillUpgrade.open(s.player, s.machine).getBoolean("Ready"), "silently replaced starter");
            // The owner moves the empty fittings by hand before fitting the drive.
            var burner = s.level.getBlockState(s.floor);
            var bowl = s.level.getBlockState(s.surface);
            s.level.setBlockAndUpdate(s.surface, AllBlocks.DEPOT.getDefaultState());
            s.level.setBlockAndUpdate(s.floor, Blocks.STONE_BRICKS.defaultBlockState());
            s.level.setBlockAndUpdate(floor, burner);
            s.level.setBlockAndUpdate(floor.above(), bowl);
            moved.burner = s.level.getBlockEntity(floor);
            moved.basin = (BasinBlockEntity) s.level.getBlockEntity(floor.above());
            addDrive(s, s.lot, PRESS_HOUSE);
        }).thenWaitUntil(() -> h.assertTrue(WorkshopTrial.check(s.level, s.lot,
              WorkshopPlan.of(PRESS_HOUSE, 2, "water"), false).isEmpty(), "water"))
          .thenExecute(() -> {
              MillUpgrade.open(s.player, s.machine);
              PressingHouseGameTests.commission(h, s.player, s.id);
              var guide = MillUpgrade.open(s.player, s.machine);
              var rows = guide.getList("Cells", 10);
              h.assertTrue(rows.stream().anyMatch(tag -> tag instanceof CompoundTag row && row.getInt("X") == -1
                  && row.getInt("Y") == 0 && row.getInt("Z") == 2 && row.getString("State").equals("keep")
                  && !row.contains("Item")), "heater billed");
              h.assertTrue(guide.getList("Steps", 8).toString().contains("Coal Dust needs Kindled")
                  && MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2,
                  "cold Finish or missing cue");
              for (var item : List.of(STONE, STONE, GRAVEL))
                  h.assertTrue(ItemHandlerHelper.insertItemStacked(moved.basin.getInputInventory(), new ItemStack(item), false).isEmpty(), "stone");
          }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(moved.basin.getOutputInventory(), COBBLED_DEEPSLATE) == 1,
              "waiting for cold deepslate")).thenExecute(() -> {
              h.assertTrue(moved.basin.getInputInventory().isEmpty() && moved.basin.getOutputInventory().extractItem(0, 64, false).is(COBBLED_DEEPSLATE), "cold payment");
              for (var item : List.of(COBBLESTONE, COBBLESTONE, REDSTONE, coal))
                  h.assertTrue(ItemHandlerHelper.insertItemStacked(moved.basin.getInputInventory(), new ItemStack(item), false).isEmpty(), "charge");
          }).thenIdle(180).thenExecute(() -> {
              h.assertTrue(moved.basin.getOutputInventory().isEmpty() && OreAssayMachineGameTests.count(moved.basin.getInputInventory(), COBBLESTONE) == 2
                  && OreAssayMachineGameTests.count(moved.basin.getInputInventory(), REDSTONE) == 1 && OreAssayMachineGameTests.count(moved.basin.getInputInventory(), coal) == 1,
                  "unheated charge changed");
              BlazeBurnerBlock.tryInsert(s.level.getBlockState(floor), s.level, floor, new ItemStack(CHARCOAL),
                  false, false, false);
          }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(moved.basin.getOutputInventory(), NETHERRACK) == 2, "hot press"))
          .thenIdle(100).thenExecute(() -> {
              h.assertTrue(s.level.getBlockEntity(floor) == moved.burner && s.level.getBlockEntity(floor.above()) == moved.basin
                  && s.count(COBBLESTONE) == 1 && moved.basin.getInputInventory().isEmpty() && OreAssayMachineGameTests.count(moved.basin.getOutputInventory(), NETHERRACK) == 2
                  && MillUpgrade.open(s.player, s.machine).getList("Steps", 8).toString().contains("Coal Dust has enough heat"),
                  "heater, stock or cue changed");
              com.mojang.logging.LogUtils.getLogger().info("SHOP907 cold Finish, 1 deepslate, cold charge held 180 ticks, 2 Netherrack with charcoal");
              s.finish();
          });
    }
}
