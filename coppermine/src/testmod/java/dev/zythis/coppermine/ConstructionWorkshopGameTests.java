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
        put(s.drawer, "minecraft:oak_slab", 1);
        s.click();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(s.level.isEmptyBlock(s.surface) && s.worker.status().contains("Depot")
                    && s.worker.status().contains("Basin") && s.record().isEmpty()
                    && s.level.getBlockState(post).is(Blocks.OAK_FENCE) && s.level.getBlockState(roof).is(Blocks.OAK_SLAB)
                    && s.count(OAK_FENCE) == 0 && s.count(OAK_SLAB) == 0, "surface or trim · " + s.worker.status());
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
                var press = socket(PRESS_HOUSE, tier, facing, 'Q');
                var heat = socket(MIX_HOUSE, tier, facing, 'Z');
                var floor = socket(MIX_HOUSE, tier, facing, 'F');
                h.assertTrue(ground.offset(heat.offset()).equals(at) && ground.offset(press.offset()).equals(at.above()),
                        "socket moved at " + facing + " tier " + tier);
                for (var block : List.of(AllBlocks.DEPOT.get(), AllBlocks.BASIN.get(), Blocks.BARREL)) {
                    level.setBlock(at.above(), block.defaultBlockState(), 2);
                    h.assertTrue(press.matches(level, at.above()) == (block != Blocks.BARREL), "wrong surface " + block);
                }
                level.removeBlock(at.above(), false);
                for (var block : floors) {
                    level.setBlock(at, block.defaultBlockState(), 2);
                    h.assertTrue(heat.matches(level, at) && floor.matches(level, at), "lost floor " + block);
                }
                for (var state : heaters) {
                    level.setBlock(at, state, 2);
                    h.assertTrue(heat.matches(level, at) && !floor.matches(level, at), "heater eligibility " + state);
                }
                for (var state : List.of(Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(),
                        burner.setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.NONE))) {
                    level.setBlock(at, state, 2);
                    h.assertFalse(heat.matches(level, at), "invalid heat accepted " + state);
                }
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
            h.assertTrue(!s.worker.hasPersonalOrder() && !MillUpgrade.choose(s.player, action(s, 21)),
                    "book conferred construction authority or signed unfinished drive");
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
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 23)), "could not arm the water test");
            h.assertFalse(MillUpgrade.choose(s.player, action(s, 21)), "finished without a fresh sample");
            charged[0] = s.level.getGameTime();
            second.setHeldItem(new ItemStack(COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(second.getHeldItem().is(CopperlineGameTests.sheet()),
                "waiting for neighbor copper sheet")).thenExecute(() -> {
            h.assertFalse(MillUpgrade.choose(s.player, action(s, 21)), "neighbor paid for the selected press");
            charged[1] = s.level.getGameTime();
            depot.setHeldItem(new ItemStack(COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(depot.getHeldItem().is(CopperlineGameTests.sheet()),
                "waiting for first copper sheet")).thenExecute(() -> {
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 21)) && s.record().getInt("Stage") == 2
                    && !s.ledger().contains(MillUpgrade.KEY) && registry.workshop(otherId).equals(original),
                    "wrong workshop advanced");
            h.assertTrue(s.level.getBlockEntity(s.machine) == press && s.level.getBlockEntity(s.surface) == depot
                    && s.level.getBlockEntity(neighbor.getBlockPos()) == neighbor
                    && s.level.getBlockEntity(second.getBlockPos()) == second
                    && Math.abs(press.getSpeed()) == 8 && Math.abs(neighbor.getSpeed()) == 8
                    && depot.getHeldItem().getCount() == 1 && second.getHeldItem().getCount() == 1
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
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 23)), "cannot start cold trial");
            for (var item : List.of(COPPER_INGOT, AllItems.ZINC_INGOT.get()))
                h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(item), false)
                        .isEmpty(), "cannot charge the original Basin");
        }).thenIdle(100).thenExecute(() -> {
            h.assertTrue(basin.getOutputInventory().isEmpty() && !MillUpgrade.choose(s.player, action(s, 21)),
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
            h.assertTrue(s.level.getBlockEntity(s.machine) == mixer && s.level.getBlockEntity(s.surface) == basin
                    && s.level.getBlockEntity(s.floor) == heater && Math.abs(mixer.getSpeed()) == 32
                    && basin.getInputInventory().isEmpty() && s.count(COBBLESTONE) == 1
                    && s.worker.batches() == 0, "machine, inventory or power changed");
            h.assertTrue(MillUpgrade.choose(s.player, action(s, 1)) && !MillUpgrade.choose(s.player, action(s, 21))
                    && s.record().getInt("Stage") == 1 && MillUpgrade.cancel(s.player),
                    "canceled trial advanced a fresh attempt");
            com.mojang.logging.LogUtils.getLogger().info("Workshop mixer at 32 RPM, ticks from fuel to two brass: {}",
                    s.level.getGameTime() - lit[0]);
            s.finish();
        });
    }
}
