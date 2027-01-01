package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillStockGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final VillageBlueprint FAMILY = VillageBlueprint.SAWMILL;

    static final class Yard {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopLot lot;
        final CompoundTag ticket = new CompoundTag();
        WorkshopPlan plan;

        Yard(GameTestHelper h) {
            this.h = h;
            level = h.getLevel();
            lot = WorkshopLot.of(FAMILY, h.absolutePos(new BlockPos(15, 1, 8)), Direction.SOUTH);
        }

        BlockEntity at(int right, int depth) {
            return level.getBlockEntity(lot.local(right, 1, depth));
        }

        void install(int stage) { install(stage, false); }

        void install(int stage, boolean fullSpeed) {
            if (stage == 2) {
                h.assertTrue(at(2, 2) instanceof HandCrankBlockEntity, "missing original crank");
                level.removeBlock(lot.local(2, 1, 2), false);
            }
            if (stage > 1) plan = WorkshopPlan.of(FAMILY, stage, switch (stage) {
                case 2 -> "water";
                case 3 -> "automatic";
                default -> "timber";
            });
            var layout = stage == 1 ? ConstructionPlan.preset(FAMILY.name(), false, false) : plan.plan();
            var cells = layout.oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
            var bill = new TreeMap<String, Integer>();
            for (var cell : cells) {
                var pos = lot.ground().offset(cell.offset());
                h.assertTrue(lot.bounds().isInside(pos), "outside lot " + cell);
                if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, pos)) continue;
                h.assertTrue(level.getBlockState(pos).isAir(), "would replace " + level.getBlockState(pos) + " with " + cell);
                // 24 SU/RPM at 256 exceeds the standard socket's 4096 SU budget.
                boolean fast = fullSpeed && pos.equals(lot.local(-2, 1, 6));
                var state = fast ? WaterMillContent.INDUSTRIAL_COMPACT.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X) : cell.sample();
                level.setBlockAndUpdate(pos, state);
                bill.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), 1, Integer::sum);
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity drive)
                    h.assertTrue(drive.setSelectedRpm(fast ? 256 : 64), "drive refused selected gear");
            }
            for (var cell : cells) if (cell.symbol() == 'U') {
                var pos = lot.ground().offset(cell.offset());
                if (level.getBlockState(pos).isAir()) {
                    level.setBlockAndUpdate(pos, cell.sample());
                    bill.merge("water", 1, Integer::sum);
                }
            }
            LOG.info("SAWMILL install {} {}", stage, bill);
        }

        ServerPlayer owner;
        UUID building;

        WorkshopSetup inspect() { return WorkshopService.inspect(owner, building); }

        void powered() {
            var wait = WorkshopTrial.check(level, lot, plan, false);
            h.assertTrue(wait.isEmpty(), wait);
        }

        void commission() {
            if (owner == null) {
                owner = IntegratedKilnGameTests.actor(h, lot.local(2, 1, 0));
                owner.setGameMode(GameType.SURVIVAL);
                building = UUID.randomUUID();
                var project = new CompoundTag();
                Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", building);
                lot.record(owner, FAMILY, project, "");
            }
            var record = VillageCommissions.Villages.in(level).workshop(building);
            record.putString("Branch", plan.branch());
            record.putInt("Stage", plan.stage());
            var setup = inspect();
            h.assertTrue(setup != null && setup.unsafe().isEmpty(), "cannot commission " + plan.stage() + " " + (setup == null ? "no setup" : setup.unsafe()));
            if (!setup.ready()) WorkshopCommission.supply(owner, setup, false);
            PressingHouseGameTests.commission(h, owner, building);
            h.assertTrue(owner.getInventory().items.stream().noneMatch(s -> WorkshopCommission.current(owner, s, setup.site)),
                "carried a filed plan");
        }

        void choose(String key) {
            var before = inspect();
            int index = before.jobs.stream().map(WorkshopRoutes.Job::key).toList().indexOf(key);
            var change = new WorkshopActions.Change(BuildingSession.Action.JOB, index);
            var preview = WorkshopActions.run(owner, before, change, false);
            h.assertTrue(change.equals(preview.preview()), preview.note());
            var confirmed = WorkshopActions.run(owner, inspect(), change, true);
            var after = inspect();
            h.assertTrue(after.ready() && after.job.key().equals(key), confirmed.note());
        }

        void ready() {
            String issue = WorkshopTrial.check(level, lot, plan, true);
            h.assertTrue(issue.isEmpty(), issue);
        }

        void arm() {
            WorkshopTrial.arm(level, lot, plan, ticket);
            h.assertFalse(WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "accepted prior work");
        }

        void verify() {
            var pending = WorkshopTrial.remaining(level, lot, plan, ticket);
            h.assertTrue(pending.isEmpty(), pending);
            WorkshopTrial.clear(level, lot, plan, ticket);
        }

        CompoundTag register() {
            var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            var project = new CompoundTag();
            UUID id = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(builder, FAMILY, project, "");
            var record = VillageCommissions.Villages.in(level).workshop(id);
            record.putString("Branch", "timber");
            record.putInt("Stage", 5);
            return record;
        }
    }

    private static void boards(ArtisanGolemEntity artisan) {
        artisan.select(new ItemStack(Items.OAK_PLANKS), ResourceLocation.withDefaultNamespace("oak_planks"));
        artisan.configureProduction(ProductionSettings.CONTINUOUS);
    }

    /** The refinery has no native log recipe. Give its own table the same Artisan and recipe. */
    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 800)
    public static void sameOakBatchOnTwoPoweredTables(GameTestHelper h) {
        compare(h, 256);
    }

    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 800)
    public static void firstHallDriveStillLimitsThroughput(GameTestHelper h) {
        compare(h, 64);
    }

    private static void compare(GameTestHelper h, int rpm) {
        var yard = new Yard(h);
        yard.install(5, rpm == 256);
        var table = (ProjectTableEntity) yard.at(0, 6);
        var artisan = (ArtisanGolemEntity) yard.at(-1, 6);
        var gardener = (GardenerGolemEntity) yard.at(0, 7);
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 256);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int credit : new int[]{1, 2, 4, 8, 8, 8})
            h.assertTrue(plant.fitCogCore(credit), "failed to fit cores");
        var compact = plant.table();
        var other = ArtisanGolemGameTests.artisan(h, compact, Direction.NORTH);
        boards(artisan);
        boards(other);
        class Race {
            long start;
            long hallTick = -1;
            long compactTick = -1;
            CompoundTag record;

            void start() {
                h.assertFalse(WorkshopSpecialists.active(artisan), "uncommissioned benefit");
                record = yard.register();
                h.assertTrue(WorkshopSpecialists.active(artisan) && WorkshopSpecialists.active(gardener)
                    && !WorkshopSpecialists.active(other), "specialist eligibility");
                AdvancedWorksGameTests.put(table, "minecraft:oak_log", 16);
                AdvancedWorksGameTests.put(compact, "minecraft:oak_log", 16);
                start = yard.level.getGameTime();
            }

            void sample() {
                long tick = yard.level.getGameTime() - start;
                int hallStock = table.countItem(Items.OAK_PLANKS);
                int otherStock = compact.countItem(Items.OAK_PLANKS);
                if (hallStock == 64 && hallTick < 0) {
                    hallTick = tick;
                    LOG.info("SAWMILL {} RPM hall {} tick {} compact {}", rpm, hallStock, tick, otherStock);
                }
                if (otherStock == 64 && compactTick < 0) {
                    compactTick = tick;
                    LOG.info("SAWMILL {} RPM hall {} tick {} compact {}", rpm, hallStock, tick, otherStock);
                }
                h.assertTrue(hallStock == 64 && otherStock == 64,
                    "waiting " + hallStock + " " + artisan.status() + " vs " + otherStock + " " + other.status());
                h.assertTrue(rpm == 256 ? hallTick < compactTick : compactTick < hallTick, "unexpected drive crossover");
                h.assertTrue(table.countItem(Items.OAK_LOG) == 0 && compact.countItem(Items.OAK_LOG) == 0
                    && artisan.lastBatch() == 16 && other.lastBatch() == 16, "not equally paid");
                h.assertTrue(artisan.batches() == 1 && other.batches() == 1 && plant.water.getFluidAmount() == 1000
                    && plant.lava.getFluidAmount() == 1000, "unexpected extra work");
                LOG.info("SAWMILL stress/RPM artisan {} gardener {} plant {}",
                    artisan.calculateStressApplied(), gardener.calculateStressApplied(), plant.calculateStressApplied());
                record.putInt("Stage", 4);
                h.assertFalse(WorkshopSpecialists.active(artisan), "benefit retained after demotion");
                record.putInt("Stage", 5);
                h.assertTrue(WorkshopSpecialists.active(artisan), "hall did not requalify");
                // The station and powered shafts remain linked while the Artisan travels.
                var skill = GolemSkills.Discipline.CRAFTING;
                float paired = artisan.workSpeed(rpm, skill);
                var exit = artisan.getBlockPos().north();
                h.assertTrue(artisan.mobility.launchBuilder(exit), "cannot leave the staffed bay");
                var bodies = yard.level.getEntitiesOfClass(MobileGolem.class, new AABB(exit), artisan.mobility::owns);
                h.assertTrue(bodies.size() == 1 && artisan.hasLinkedWorkstation()
                    && !WorkshopSpecialists.active(artisan) && !WorkshopSpecialists.active(gardener)
                    && paired == 2 * artisan.workSpeed(rpm, skill), "unattended dock shared a specialist bonus");
                artisan.mobility.dockBuilder(bodies.getFirst());
                h.assertTrue(WorkshopSpecialists.active(artisan) && WorkshopSpecialists.active(gardener)
                    && artisan.workSpeed(rpm, skill) == paired, "returning crew lost its bonus");
                yard.level.removeBlock(WorkshopPlan.anchor(yard.lot, FAMILY), false);
                h.assertFalse(WorkshopSpecialists.active(artisan), "benefit retained without the saw");
                record.putInt("Stage", 4);
            }
        }
        var race = new Race();
        h.startSequence().thenWaitUntil(yard::ready).thenWaitUntil(() ->
            h.assertTrue(plant.driveMultiplier() == 32 && Math.abs(plant.getSpeed()) == 256
                && Math.abs(artisan.getSpeed()) == rpm && Math.abs(other.getSpeed()) == 256, "drive not ready"))
            .thenExecute(race::start).thenWaitUntil(race::sample).thenSucceed();
    }

    private static ItemStack craft(ServerLevel level, ItemStack... parts) {
        var grid = CraftingInput.of(3, parts.length / 3, List.of(parts));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value();
        return recipe.assemble(grid, level.registryAccess());
    }

    /** Spend the three real cuts on both ports of another automatic shop. */
    private static void makeBarrels(GameTestHelper h, ItemStack stock) {
        var level = h.getLevel();
        var slabs = craft(level, stock.split(1), stock.split(1), stock.split(1));
        h.assertTrue(slabs.is(Items.OAK_SLAB) && slabs.getCount() == 6, "slab yield");
        for (int n = 0; n < 2; n++) {
            var barrel = craft(level,
                stock.split(1), slabs.split(1), stock.split(1),
                stock.split(1), ItemStack.EMPTY, stock.split(1),
                stock.split(1), slabs.split(1), stock.split(1));
            h.assertTrue(barrel.is(Items.BARREL) && barrel.getCount() == 1, "cannot craft barrel");
        }
        h.assertTrue(stock.getCount() == 3 && slabs.getCount() == 2, "wrong remainder after two barrels");
    }

    private static ItemStack take(BarrelBlockEntity barrel, Item item) {
        for (int slot = 0; slot < barrel.getContainerSize(); slot++)
            if (barrel.getItem(slot).is(item)) return barrel.removeItem(slot, 1);
        throw new IllegalStateException("Missing " + item + " in " + barrel.getBlockPos());
    }

    private static ItemStack growOak(GameTestHelper h) {
        var level = h.getLevel();
        var island = WorldStarts.build(level, h.absolutePos(new BlockPos(11, 130, 12)), WorldStarts.Kind.SKY);
        var starter = (BarrelBlockEntity) level.getBlockEntity(island.offset(StartBuilder.BARREL));
        var axe = take(starter, Items.STONE_AXE);
        // Leave the standing oak intact. Advance vanilla growth in the reserved second grove.
        var grove = IslandHomestead.futureGrove(WorldStarts.Kind.SKY);
        var stump = island.offset(grove.minX() + 3, 0, grove.minZ() + 3);
        var oak = (SaplingBlock) Block.byItem(take(starter, Items.OAK_SAPLING).getItem());
        h.assertTrue(level.isEmptyBlock(stump) && oak.defaultBlockState().canSurvive(level, stump), "unplantable grove");
        level.setBlockAndUpdate(stump, oak.defaultBlockState());
        var random = RandomSource.create(9);
        for (int i = 0; i < 2; i++) oak.advanceTree(level, stump, level.getBlockState(stump), random);
        h.assertTrue(starter.countItem(Items.OAK_SAPLING) == 5 && level.getBlockState(island.offset(7, 0, 7)).is(Blocks.OAK_LOG),
            "spent the original tree");
        var logs = ItemStack.EMPTY;
        for (int y = 0; y < 3; y++) {
            var pos = stump.above(y);
            var drops = Block.getDrops(level.getBlockState(pos), level, pos, null, null, axe);
            h.assertTrue(drops.size() == 1 && drops.getFirst().is(Items.OAK_LOG) && drops.getFirst().getCount() == 1
                && level.removeBlock(pos, false), "missing starter oak at " + pos);
            if (logs.isEmpty()) logs = drops.getFirst();
            else logs.grow(1);
        }
        return logs;
    }

    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 1100)
    public static void threeStarterLogsThroughOneSaw(GameTestHelper h) {
        var stock = growOak(h);
        var yard = new Yard(h);
        var level = yard.level;
        yard.install(1);
        var crank = (HandCrankBlockEntity) yard.at(2, 2);
        var saw = (SawBlockEntity) yard.at(1, 2);
        var depot = (DepotBlockEntity) yard.at(1, 3);
        var in = level.getCapability(Capabilities.ItemHandler.BLOCK, saw.getBlockPos(), Direction.UP);
        var out = level.getCapability(Capabilities.ItemHandler.BLOCK, depot.getBlockPos(), Direction.UP);
        class Line {
            long start;
            ItemStack stripped;
            CopperlineConduitEntity exit;
            BarrelBlockEntity supply;
            BarrelBlockEntity receipt;
            ItemStack boards = ItemStack.EMPTY;

            void feed(ItemStack stack) {
                start = level.getGameTime();
                h.assertTrue(in.insertItem(0, stack, false).isEmpty(), "saw rejected " + stack);
            }

            void collect(Item item) {
                if (yard.plan == null) crank.turn(false);
                var held = depot.getHeldItem();
                h.assertTrue(held.is(item), "expected " + item + " on Depot, got " + held + " at " + saw.getSpeed());
                var result = out.extractItem(0, 64, false);
                h.assertTrue(result.is(item), "Depot output unavailable");
                LOG.info("SAWMILL {} RPM {} ticks {} stress/RPM {}", saw.getSpeed(), result,
                    level.getGameTime() - start, saw.calculateStressApplied());
                if (item == Items.STRIPPED_OAK_LOG) {
                    h.assertTrue(result.getCount() == 1, "wrong stripping yield");
                    stripped = result;
                } else {
                    h.assertTrue(result.getCount() == 6, "saw yield");
                    if (boards.isEmpty()) boards = result;
                    else boards.grow(result.getCount());
                }
            }

            void automate() {
                yard.commission();
                exit = (CopperlineConduitEntity) yard.at(1, 4);
                supply = (BarrelBlockEntity) yard.at(1, 0);
                receipt = (BarrelBlockEntity) yard.at(1, 5);
                h.assertTrue(saw == yard.at(1, 2) && depot == yard.at(1, 3), "original station replaced");
            }

            void block() {
                h.assertTrue(receipt.isEmpty() && supply.isEmpty(), "extra stock");
                for (int i = 0; i < receipt.getContainerSize(); i++) receipt.setItem(i, new ItemStack(Items.STONE, 64));
                yard.arm();
                supply.setItem(0, stock.split(1));
                start = level.getGameTime();
            }

            void stalled() {
                h.assertTrue(depot.getHeldItem().is(Items.OAK_PLANKS) && depot.getHeldItem().getCount() == 6,
                    "waiting for six boards on catch");
                h.assertTrue(receipt.countItem(Items.STONE) == 27 * 64 && receipt.countItem(Items.OAK_PLANKS) == 0
                    && !WorkshopTrial.remaining(level, yard.lot, yard.plan, yard.ticket).isEmpty(),
                    "overwrote full barrel or credited undelivered boards");
            }

            void finish() {
                h.assertTrue(saw.inventory.isEmpty() && depot.getHeldItem().isEmpty() && supply.isEmpty()
                    && receipt.countItem(Items.STONE) == 26 * 64 && stock.isEmpty(),
                    "undelivered or displaced stock");
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, AABB.of(yard.lot.bounds())).isEmpty(), "loose stock");
                int delivered = receipt.countItem(Items.OAK_PLANKS);
                h.assertTrue(delivered == 6 && boards.getCount() == 2 * delivered, "inconsistent output");
            }
        }
        var line = new Line();
        h.startSequence().thenWaitUntil(() -> {
            crank.turn(false);
            h.assertTrue(saw.getItemMovementVec().dot(Vec3.atLowerCornerOf(yard.lot.forward().getNormal())) > 0,
                "crank points away from Depot " + saw.getSpeed());
        }).thenExecute(() -> line.feed(stock.split(1)))
            .thenWaitUntil(() -> line.collect(Items.STRIPPED_OAK_LOG))
            .thenExecute(() -> line.feed(line.stripped)).thenWaitUntil(() -> line.collect(Items.OAK_PLANKS))
            .thenExecute(() -> yard.install(2)).thenWaitUntil(yard::powered).thenExecute(line::automate).thenWaitUntil(yard::ready)
            .thenExecute(yard::arm).thenExecute(() -> line.supply.setItem(0, stock.split(1)))
            .thenWaitUntil(() -> h.assertTrue(line.receipt.countItem(Items.STRIPPED_OAK_LOG) == 1, "no shipment"))
            .thenExecute(() -> {
                yard.verify();
                line.stripped = take(line.receipt, Items.STRIPPED_OAK_LOG);
                yard.choose("log_boards");
                line.feed(line.stripped);
            }).thenWaitUntil(() -> h.assertTrue(line.receipt.countItem(Items.OAK_PLANKS) == 6, "missing second batch"))
            .thenExecute(() -> {
                line.boards.grow(line.receipt.removeItem(0, 64).getCount());
                yard.install(3);
            }).thenWaitUntil(yard::powered).thenExecute(() -> {
                yard.commission();
                h.assertTrue(yard.inspect().job.key().equals("log_boards"), "upgrade changed order");
            }).thenWaitUntil(yard::ready)
            .thenExecute(line::block).thenWaitUntil(line::stalled).thenExecute(() -> {
                var registries = level.registryAccess();
                line.exit.loadWithComponents(line.exit.saveWithFullMetadata(registries), registries);
            }).thenIdle(32).thenExecute(() -> {
                line.stalled();
                line.receipt.removeItem(0, 64);
                line.start = level.getGameTime();
            }).thenWaitUntil(() -> h.assertTrue(line.receipt.countItem(Items.OAK_PLANKS) == 6, "missing boards"))
            .thenExecute(() -> {
                yard.verify();
                line.finish();
                LOG.info("SAWMILL restarted 6 boards after {} ticks", level.getGameTime() - line.start);
            }).thenIdle(32).thenExecute(() -> {
                line.finish();
                var last = line.receipt.removeItem(0, 64);
                h.assertTrue(last.is(Items.OAK_PLANKS) && last.getCount() == 6, "shipment missing");
                line.boards.grow(last.getCount());
                makeBarrels(h, line.boards);
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 2600)
    public static void onePaidPlantingFeedsBothCrews(GameTestHelper h) {
        var yard = new Yard(h);
        var level = yard.level;
        yard.install(4);
        var origin = h.absolutePos(new BlockPos(3, 1, 3));
        level.setBlockAndUpdate(origin.offset(StartBuilder.BARREL), Blocks.BARREL.defaultBlockState());
        h.assertTrue(StartBuilder.stock(level, origin, true), "no starter inventory");
        var barrel = (BarrelBlockEntity) level.getBlockEntity(origin.offset(StartBuilder.BARREL));
        var tree = (GardenPotEntity) yard.at(1, 7);
        var gardener = (GardenerGolemEntity) yard.at(0, 7);
        var table = (ProjectTableEntity) yard.at(0, 6);
        class Forest {
            long start;
            int first;
            ArtisanGolemEntity artisan;
            BlockPos stop;

            void plant() {
                yard.arm();
                h.assertTrue(tree.setSoil(take(barrel, Items.DIRT)) && tree.plant(take(barrel, Items.OAK_SAPLING)),
                    "starter dirt or oak refused");
                h.assertTrue(tree.pour(1000) == 1000, "cannot fill pot");
                for (int i = 0; i < 6; i++) {
                    take(barrel, Items.BONE_MEAL);
                    h.assertTrue(tree.boneMeal(), "meal wasted");
                }
                start = level.getGameTime();
            }

            void upgrade() {
                yard.verify();
                first = table.countItem(Items.OAK_LOG);
                h.assertTrue(first >= 4 && first <= 6 && tree.plant().is(Items.OAK_SAPLING), "first harvest " + first);
                LOG.info("SAWMILL IV {} logs in {} ticks after meal, water {}", first, level.getGameTime() - start, tree.water());
                start = level.getGameTime();
                yard.install(5);
                h.assertTrue(tree == yard.at(1, 7) && gardener == yard.at(0, 7) && table == yard.at(0, 6), "replaced yard");
                artisan = (ArtisanGolemEntity) yard.at(-1, 6);
                stop = artisan.getBlockPos().above();
            }

            void pause() {
                yard.arm();
                h.assertTrue(level.isEmptyBlock(stop), "brake would displace structure");
                level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
                boards(artisan);
            }

            void restart() {
                h.assertTrue(artisan.isPausedByRedstone() && table.countItem(Items.OAK_LOG) == first
                    && table.countItem(Items.OAK_PLANKS) == 0, "spent while paused");
                level.removeBlock(stop, false);
            }

            void finish() {
                yard.verify();
                int planks = table.countItem(Items.OAK_PLANKS);
                int second = artisan.lastBatch();
                h.assertTrue(second >= 4 && second <= 6 && planks == (first + second) * 4
                    && table.countItem(Items.OAK_LOG) == 0 && !tree.hasOutputs(), "unbalanced stock " + planks);
                h.assertTrue(tree.plant().is(Items.OAK_SAPLING) && barrel.countItem(Items.OAK_SAPLING) == 5
                    && barrel.countItem(Items.BONE_MEAL) == 2 && barrel.countItem(Items.DIRT) == 7, "extra input");
                LOG.info("SAWMILL V {} + {} logs, {} boards in {} ticks, water {}, side stock saplings {} sticks {} apples {}",
                    first, second, planks, level.getGameTime() - start, tree.water(), table.countItem(Items.OAK_SAPLING),
                    table.countItem(Items.STICK), table.countItem(Items.APPLE));
            }
        }
        var forest = new Forest();
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(yard::commission)
            .thenWaitUntil(yard::ready).thenExecute(forest::plant)
            .thenWaitUntil(() -> h.assertTrue(gardener.harvests() == 1, "missing first harvest"))
            .thenExecute(forest::upgrade).thenWaitUntil(yard::powered).thenExecute(yard::commission).thenWaitUntil(yard::ready).thenExecute(forest::pause)
            .thenIdle(40).thenExecute(forest::restart).thenWaitUntil(() ->
                h.assertTrue(table.countItem(Items.OAK_PLANKS) == forest.first * 4, "missing first batch"))
            .thenWaitUntil(() -> h.assertTrue(gardener.harvests() == 2 && forest.artisan.batches() == 2,
                "waiting for regrowth · " + tree.progress() + " " + forest.artisan.status()))
            .thenExecute(forest::finish).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 600)
    public static void switchingTheExitCannotRewriteAnOrder(GameTestHelper h) {
        switched(h, SawmillCut.STRIP);
    }

    @GameTest(template = "works_lot", batch = "sawmill_stock", timeoutTicks = 600)
    public static void switchingTheExitCannotRewriteBoards(GameTestHelper h) {
        switched(h, SawmillCut.BOARDS);
    }

    static void switched(GameTestHelper h, SawmillCut expected) {
        var yard = new Yard(h);
        yard.install(3);
        var opposite = SawmillCut.forOrder(expected == SawmillCut.STRIP);
        var supply = (BarrelBlockEntity) yard.at(1, 0);
        var exit = (CopperlineConduitEntity) yard.at(1, 4);
        var receipt = (BarrelBlockEntity) yard.at(1, 5);
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(() -> {
            yard.commission();
            if (expected == SawmillCut.BOARDS) yard.choose("log_boards");
        }).thenWaitUntil(yard::ready).thenExecute(() -> {
            var filter = exit.port(ConduitDomain.ITEM, Direction.NORTH).extractFilter;
            filter.items[8] = new ItemStack(opposite.output());
            exit.portsChanged();
            h.assertFalse(WorkshopTrial.check(yard.level, yard.lot, yard.plan, true).isEmpty(), "mixed filter accepted");
            filter.items[8] = ItemStack.EMPTY;
            exit.portsChanged();
            yard.arm();
            h.assertTrue(SawmillCut.forFilter(expected.output()) == expected
                && SawmillCut.forFilter(Items.AIR) == null && SawmillCut.forFilter(Items.BIRCH_PLANKS) == SawmillCut.BOARDS,
                "invalid filter");
            yard.choose(opposite == SawmillCut.BOARDS ? "log_boards" : "log_strip");
            supply.setItem(0, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(receipt.countItem(opposite.output()) == (opposite == SawmillCut.STRIP ? 1 : 6),
            "opposite job never shipped")).thenExecute(() -> {
            var actual = receipt.removeItem(0, 64);
            h.assertTrue(SawmillCut.observed(new ItemStack(opposite.input()), actual) == opposite.output()
                && SawmillCut.observed(new ItemStack(expected.input()), actual) == null
                && SawmillCut.observed(ItemStack.EMPTY, actual) == null
                && SawmillCut.observed(new ItemStack(opposite.input()), ItemStack.EMPTY) == null,
                "receipt used the wrong feed or result");
            h.assertFalse(WorkshopTrial.remaining(yard.level, yard.lot, yard.plan, yard.ticket).isEmpty(),
                "filter replaced the order");
            WorkshopStorageGameTests.reload(exit);
            String original = expected == SawmillCut.BOARDS ? "log_boards" : "log_strip";
            h.assertTrue(yard.ticket.getString(WorkshopShipment.JOB).equals(original), "lost armed order");
            yard.choose(original);
            h.assertFalse(WorkshopTrial.remaining(yard.level, yard.lot, yard.plan, yard.ticket).isEmpty(),
                "opposite shipment earned credit");
            supply.setItem(0, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(receipt.countItem(expected.output()) == (expected == SawmillCut.STRIP ? 1 : 6),
            "original job never shipped")).thenExecute(() -> {
                yard.verify();
                h.assertTrue(SawmillCut.observed(new ItemStack(expected.input()), receipt.getItem(0)) == expected.output(),
                    "matching shipment rejected");
                LOG.info("SAWMILL armed {} rejected {} and credited the original order", expected, opposite);
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_storage", timeoutTicks = 750)
    public static void fullSawExitKeepsTheCutAndUpgradesKeepThePorts(GameTestHelper h) {
        var yard = new Yard(h);
        yard.install(3);
        var feed = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 1, 0));
        var goods = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 1, 5));
        var exit = (CopperlineConduitEntity) yard.at(1, 4);
        var high = WorkshopStorageGameTests.upgrade(h, yard.lot.local(1, 3, 3));
        var depot = (DepotBlockEntity) yard.at(1, 3);
        for (int i = 0; i < 45; i++) goods.setItem(i, new ItemStack(Items.STONE, 64));
        h.startSequence().thenWaitUntil(yard::powered).thenExecute(yard::commission).thenWaitUntil(yard::ready).thenExecute(() -> {
            yard.arm();
            feed.setItem(44, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(depot.getHeldItem().is(Items.STRIPPED_OAK_LOG) && feed.isEmpty(), "blocked cut"))
          .thenExecute(() -> {
              WorkshopStorageGameTests.reload(feed);
              WorkshopStorageGameTests.reload(goods);
              WorkshopStorageGameTests.reload(exit);
          }).thenExecuteAfter(32, () -> {
              h.assertTrue(depot.getHeldItem().is(Items.STRIPPED_OAK_LOG) && goods.countItem(Items.STONE) == 45 * 64
                  && !WorkshopTrial.remaining(yard.level, yard.lot, yard.plan, yard.ticket).isEmpty(), "credited before receipt");
              h.assertTrue(goods.removeItem(34, 64).getCount() == 64, "drain one slot");
          }).thenWaitUntil(yard::verify).thenExecute(() -> yard.install(4)).thenWaitUntil(yard::powered).thenExecute(yard::commission)
          .thenWaitUntil(yard::ready).thenExecute(() -> yard.install(5)).thenWaitUntil(yard::powered).thenExecute(yard::commission)
          .thenWaitUntil(yard::ready).thenExecuteAfter(30, () -> {
              h.assertTrue(yard.at(1, 0) == feed && yard.at(1, 5) == goods && yard.at(1, 4) == exit
                  && yard.level.getBlockEntity(yard.lot.local(1, 3, 3)) == high
                  && exit.port(ConduitDomain.ITEM, Direction.NORTH).extractFilter.test(new ItemStack(Items.STRIPPED_OAK_LOG))
                  && feed.isEmpty() && depot.getHeldItem().isEmpty()
                  && goods.getItem(34).is(Items.STRIPPED_OAK_LOG) && goods.countItem(Items.STRIPPED_OAK_LOG) == 1
                  && goods.countItem(Items.STONE) == 44 * 64, "lost stock, port or settings");
          }).thenSucceed();
    }
}
