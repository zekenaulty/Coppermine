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
        final VillageBlueprint family;
        /** The fork taken from tier IV. */
        final String route;
        final int stage;
        /** Null for the hand-cranked starter. */
        final WorkshopPlan plan;
        final Map<Item, Integer> bill = new LinkedHashMap<>();
        /** Things on the lot before the Builder starts. */
        final Map<BlockPos, BlockEntity> standing = new HashMap<>();
        /** Set for a private design, which has its own captured cells. */
        java.util.List<ConstructionPlan.Cell> drawn;
        int already, owed;
        UUID id;
        CompoundTag plot;
        long began;

        Site(GameTestHelper h, String name, int stage, Direction facing, boolean mobile) {
            this(h, name, SAWMILL, WorkshopPlan.specialty(SAWMILL), stage, facing, mobile);
        }

        Site(GameTestHelper h, String name, VillageBlueprint family, String route, int stage, Direction facing, boolean mobile) {
            this(h, name, family, route, stage, facing, mobile, family == VillageBlueprint.MILL_HOUSE);
        }

        /** Older Milling Houses kept their stone one block up. Only their upgrades still use that drawing. */
        Site(GameTestHelper h, String name, VillageBlueprint family, String route, int stage, Direction facing, boolean mobile, boolean floor) {
            this(h, name, family, route, stage, facing, mobile, floor, new BlockPos(11, 1, facing == Direction.SOUTH ? 8 : 16), new BlockPos(18, 2, 10));
        }

        Site(GameTestHelper h, String name, VillageBlueprint family, String route, int stage, Direction facing, boolean mobile, boolean floor,
             BlockPos corner, BlockPos station) {
            this(h, name, family, route, stage, facing, mobile, floor, corner, station, false);
        }

        Site(GameTestHelper h, String name, VillageBlueprint family, String route, int stage, Direction facing, boolean mobile,
             boolean floor, BlockPos corner, BlockPos station, boolean refinery) {
            this.h = h;
            this.family = family;
            this.route = route;
            level = h.getLevel();
            lot = WorkshopLot.of(family, h.absolutePos(corner), facing, floor);
            this.stage = stage;
            plan = stage == 1 ? null : WorkshopPlan.of(family, stage, branch(stage), lot.floorMill());
            // Level ground around the lot. The lot itself stays empty.
            for (var at : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 1, 0)), h.absolutePos(new BlockPos(23, 1, 23))))
                if (!lot.bounds().isInside(at) && level.isEmptyBlock(at)) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            player = VillageBoardGameTests.viewer(level, name);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, -2)));
            CommissionRewardGameTests.login(player);
            level.addNewPlayer(player);
            if (refinery) {
                var plant = AdvancedWorksGameTests.plant(h, station, 128);
                plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = false;
                drawer = plant.table();
            } else drawer = WorkshopPlanningGameTests.table(h, station);
            worker = ArtisanGolemGameTests.artisan(h, drawer, Direction.NORTH);
            if (mobile) {
                var cell = new ItemStack(EquipmentContent.CELL.get());
                DriveBattery.receive(cell, 24000);
                worker.mobility.fittings.setStackInSlot(0, cell);
                worker.builder.fit(player, new ItemStack(CompanionContent.ROTOR.get()));
            }
        }

        String branch(int stage) {
            return stage == 1 ? "manual" : stage == 2 ? "water" : stage == 3 ? "automatic" : route;
        }

        java.util.List<ConstructionPlan.Cell> cells(int stage) {
            return drawn != null ? drawn : (stage == 1 ? ConstructionPlan.preset(family.name(), false, false, lot.floorMill())
                : WorkshopPlan.of(family, stage, branch(stage), lot.floorMill()).plan())
                .oriented(lot.forward());
        }

        /** Earn the tier, print it at a Schematic Table and anchor it on bare ground. */
        void anchor() {
            var earned = WorkshopLot.of(family, lot.ground().above(60), lot.forward());
            var project = new CompoundTag();
            var source = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", source);
            earned.record(player, family, project, "");
            var record = VillageCommissions.Villages.in(level).workshop(source);
            record.putInt("Stage", stage);
            record.putString("Branch", branch(stage));
            Blueprints.learn(player, family.name(), family.title);
            print(stage == 1 ? family.name().toLowerCase(java.util.Locale.ROOT) : new WorkshopPrint(family, stage, branch(stage)).key());
            survey();
            h.assertTrue(already == 0, already + " positions were already built");
        }

        private void print(String key) {
            var desk = lot.local(4, 1, -1);
            level.setBlockAndUpdate(desk, SurveyContent.TABLE.get().defaultBlockState());
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, -1)));
            player.getInventory().add(new ItemStack(Items.PAPER));
            player.getInventory().add(new ItemStack(Items.INK_SAC));
            var reply = SchematicShelf.act(player, desk, "print", key);
            h.assertTrue(reply.startsWith("Personal blueprint"), reply);
            var sheet = player.getInventory().items.stream().filter(i -> i.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
            level.setBlockAndUpdate(lot.ground(), Blocks.DIRT.defaultBlockState());
            h.assertTrue(Blueprints.place(player, sheet, lot.ground(), lot.forward()), "anchor");
            level.removeBlock(lot.ground(), false);
            level.removeBlock(desk, false);
            plot = Blueprints.active(VillageCommissions.ledger(player));
            id = plot.getCompound(Blueprints.PAPER).getUUID("BuildingId");
        }

        /** What a player sets by hand on finished machines: washer water, the gravel order and the metal filter. */
        void prepare(WorkshopLot source, java.util.List<ConstructionPlan.Cell> cells) {
            for (var cell : cells) if (level.getBlockEntity(source.ground().offset(cell.offset())) instanceof HydraulicWashingChamberEntity washer)
                washer.tank().fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                    net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            if (family == VillageBlueprint.MILL_HOUSE && stage >= 4) {
                if (route.equals("crusher")) ((MillingColumnEntity) level.getBlockEntity(source.local(5, 11, 5))).setOrder(MillingColumnEntity.GRAVEL);
                if (stage == 5) {
                    var chute = (PrecisionExtractorEntity) level.getBlockEntity(source.local(5, 6, 5));
                    var metals = route.equals("crusher") ? java.util.List.of("iron", "copper", "zinc") : java.util.List.of("iron");
                    for (int i = 0; i < metals.size(); i++)
                        chute.policy.ghosts[i] = new ItemStack(AdvancedWorksGameTests.item("coppermine:" + metals.get(i) + "_fines"));
                    chute.policy.amount = 8;
                    chute.changed();
                }
            }
        }

        private WorkshopLot source;
        /** Add decorations whose one block takes several items, or a bucket besides. */
        boolean ornate;

        private void ornaments(java.util.List<ConstructionPlan.Cell> cells) {
            var drawing = new java.util.HashMap<BlockPos, ConstructionPlan.Cell>();
            for (var cell : cells) drawing.put(source.ground().offset(cell.offset()), cell);
            var box = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(drawing.keySet()).orElseThrow();
            java.util.function.Predicate<BlockPos> free = at -> box.isInside(at) && !drawing.containsKey(at) && level.isEmptyBlock(at);
            java.util.function.Predicate<BlockPos> firm = at -> free.test(at) || level.getBlockState(at).isCollisionShapeFullBlock(level, at);
            // Fill an open side or floor with stone so each decoration is held.
            java.util.function.Consumer<BlockPos> brace = at -> { if (free.test(at)) level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()); };
            var spots = new java.util.ArrayList<BlockPos>();
            // The outline leaves out ground outside the foundation, so start a course above it.
            for (var at : BlockPos.betweenClosed(box.minX(), box.minY() + 2, box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
                if (free.test(at) && firm.test(at.below())) spots.add(at.immutable());
            var pool = spots.stream().filter(at -> Direction.Plane.HORIZONTAL.stream().map(at::relative).allMatch(firm)).findFirst().orElseThrow();
            brace.accept(pool.below());
            for (var side : Direction.Plane.HORIZONTAL) brace.accept(pool.relative(side));
            level.setBlockAndUpdate(pool, Blocks.OAK_FENCE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
            var door = spots.stream().filter(at -> free.test(at) && free.test(at.above())).findFirst().orElseThrow();
            brace.accept(door.below());
            var oak = Blocks.OAK_DOOR.defaultBlockState();
            level.setBlock(door, oak, 2);
            level.setBlockAndUpdate(door.above(), oak.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
            var candle = spots.stream().filter(free).findFirst().orElseThrow();
            brace.accept(candle.below());
            level.setBlockAndUpdate(candle, Blocks.CANDLE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.CANDLES, 3));
            level.setBlockAndUpdate(source.local(1, 0, 1), Blocks.SMOOTH_STONE_SLAB.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,
                    net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
        }

        /** The survey counts one item for each block. These take more, and a door's upper half takes none. */
        void priceOrnaments() {
            h.assertTrue(bill.getOrDefault(Items.SMOOTH_STONE_SLAB, 0) == 1 && bill.getOrDefault(Items.CANDLE, 0) == 1
                && bill.getOrDefault(Items.OAK_DOOR, 0) == 2 && bill.getOrDefault(Items.OAK_FENCE, 0) >= 1, "ornaments missing from " + bill);
            bill.put(Items.SMOOTH_STONE_SLAB, 2);
            bill.put(Items.CANDLE, 3);
            bill.put(Items.OAK_DOOR, 1);
            bill.merge(Items.WATER_BUCKET, 1, Integer::sum);
        }

        /** Run a customized shop a quarter turn away and well above the lot, so its private copy is rotated. */
        void original() {
            var facing = lot.forward().getClockWise();
            var trial = WorkshopLot.of(family, lot.ground().above(30), facing, lot.floorMill()).bounds().getCenter();
            var middle = h.absolutePos(new BlockPos(11, 31, 11));
            source = WorkshopLot.of(family, lot.ground().above(30).offset(middle.getX() - trial.getX(), 0, middle.getZ() - trial.getZ()),
                facing, lot.floorMill());
            var cells = (stage == 1 ? ConstructionPlan.preset(family.name(), false, false, lot.floorMill()) : plan.plan()).oriented(facing);
            raise(source, cells);
            prepare(source, cells);
            // The owner's own touches: a copper step and a covered conduit in the floor.
            level.setBlockAndUpdate(source.local(0, 0, 1), Blocks.COPPER_BLOCK.defaultBlockState());
            var pipe = source.local(3, 0, 1);
            level.setBlockAndUpdate(pipe, SolarThermalContent.CONDUIT.get().defaultBlockState());
            ((CopperlineConduitEntity) level.getBlockEntity(pipe)).setFacade(Blocks.OAK_PLANKS.defaultBlockState());
            if (ornate) ornaments(cells);
            var project = new CompoundTag();
            id = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            source.record(player, family, project, "");
            record().putInt("Stage", stage);
            record().putString("Branch", branch(stage));
            Blueprints.learn(player, family.name(), family.title);
            player.setPos(Vec3.atBottomCenterOf(source.local(2, 1, 0)));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        }

        void originalRuns() {
            if (plan == null) return;
            var issue = WorkshopTrial.check(level, source, plan, false);
            h.assertTrue(issue.isEmpty(), "original " + issue);
        }

        /** Save that shop privately, print it and anchor the copy on the bare lot. */
        void copy() {
            var original = CompletedBuilding.find(level, id);
            player.setPos(Vec3.atBottomCenterOf(original.machine().relative(source.forward(), -2)));
            var door = new BuildingSession.Door(BuildingSession.Kind.MACHINE, original.machine(), level.dimension().location().toString(), "");
            var draft = ask(BuildingSession.overview(player, door, original, 0, ""), BuildingSession.Action.DESIGN);
            h.assertTrue(draft.contains("Drawing"), "capture " + draft.getString("Note"));
            var saved = ask(draft, BuildingSession.Action.SAVE_DESIGN);
            h.assertTrue(saved.getString("Note").startsWith("Saved"), saved.getString("Note"));
            var key = SchematicShelf.catalog(player).getList("Rows", 10).stream().map(CompoundTag.class::cast)
                .filter(r -> r.getBoolean(WorkshopDesign.KEY)).findFirst().orElseThrow().getString("Key");
            for (var at : BlockPos.betweenClosed(source.ground().offset(-16, -1, -16), source.ground().offset(16, 18, 16)))
                if (!level.isEmptyBlock(at)) level.setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
            print(key);
            drawn = Blueprints.cells(player, plot);
            survey();
            h.assertTrue(already == 0 && bill.containsKey(Items.COPPER_BLOCK) && bill.containsKey(Items.OAK_PLANKS),
                "customized bill " + already + " " + bill);
        }

        private CompoundTag ask(CompoundTag view, BuildingSession.Action action) {
            return BuildingSession.act(player, new BuildingSession.Request(action, view.getUUID("Session"), 0, "Ivy"));
        }

        /** Stage the tier below and register it, then start the real upgrade guide at its machine. */
        void standing() {
            var cells = cells(stage - 1).stream().sorted(java.util.Comparator.comparingInt(c -> c.offset().getY())).toList();
            raise(lot, cells);
            id = UUID.randomUUID();
            var project = new CompoundTag();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(player, family, project, "");
            record().putInt("Stage", stage - 1);
            record().putString("Branch", branch(stage - 1));
        }

        private void raise(WorkshopLot lot, java.util.List<ConstructionPlan.Cell> cells) {
            for (var cell : cells) {
                var at = lot.ground().offset(cell.offset());
                if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.clearance()) continue;
                level.setBlockAndUpdate(at, cell.sample());
                if (level.getBlockEntity(at) instanceof CompactWaterMillEntity mill) mill.setSelectedRpm(64);
            }
            for (var cell : cells) if (cell.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        }

        void upgrade() {
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 0)));
            choose(-1);
            plot = VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY);
            survey();
        }

        void choose(int action) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var menu = stage > 3 ? MillUpgrade.open(player, WorkshopPlan.anchor(lot, family), route)
                : MillUpgrade.open(player, WorkshopPlan.anchor(lot, family));
            h.assertTrue(menu.hasUUID("Token") && MillUpgrade.choose(player, new MillUpgrade.Choice(menu.getUUID("Token"), action)),
                "upgrade action " + action + " · " + menu.getString("Status"));
        }

        void survey() {
            for (var cell : cells(stage)) {
                var at = lot.ground().offset(cell.offset());
                if (level.getBlockEntity(at) != null) standing.put(at, level.getBlockEntity(at));
                var fluid = cell.sample().getFluidState();
                boolean water = cell.sample().is(Blocks.WATER);
                if (cell.clearance() || water && !fluid.isSource() || CrushingHouse.automatic(cell.symbol())) continue;
                if (cell.fitsWorkshop(level, at, family == VillageBlueprint.MILL_HOUSE)) already++;
                else {
                    owed++;
                    var sample = cell.sample();
                    if (cell.cover() != null && !cell.cover().isAir()) bill.merge(cell.cover().getBlock().asItem(), 1, Integer::sum);
                    bill.merge(water ? Items.WATER_BUCKET
                        : com.simibubi.create.AllBlocks.GEARBOX.has(sample) && sample.getValue(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS) != Direction.Axis.Y
                        ? com.simibubi.create.AllItems.VERTICAL_GEARBOX.get() : sample.getBlock().asItem(), 1, Integer::sum);
                }
            }
        }

        int owed() {
            return (int) cells(stage).stream().filter(c -> !c.clearance() && c.symbol() != 'f'
                && !c.fitsWorkshop(level, lot.ground().offset(c.offset()), false)).count();
        }

        void stock() {
            // The larger shops have more kinds of part than a plain table holds.
            if (bill.size() > 20) h.assertTrue(drawer.installDrawer(new ItemStack(ProjectTableContent.BARREL_DRAWER.get())), "fit drawer");
            bill.forEach((item, n) -> put(item, n));
        }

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

        String info() {
            return worker.status() + " · load " + worker.builder.load() + " · ground " + lot.ground().toShortString()
                + (level.getGameTime() - began > 4000 ? "\n" + String.join("\n", trail) : "");
        }

        /** The last few distinct reports, for a failure message. */
        private final java.util.ArrayDeque<String> trail = new java.util.ArrayDeque<>();

        private void note() {
            if (!worker.mobility.away() && trail.isEmpty()) return;
            var body = level.getEntitiesOfClass(MobileGolem.class, new net.minecraft.world.phys.AABB(lot.ground()).inflate(40), worker.mobility::owns)
                .stream().findFirst().orElse(null);
            String now = worker.status() + (body == null ? "" : " @" + body.blockPosition().subtract(lot.ground()).toShortString());
            if (trail.peekLast() != null && trail.peekLast().endsWith(now)) return;
            trail.add((level.getGameTime() - began) + " " + now);
            if (trail.size() > 14) trail.removeFirst();
        }

        void built() {
            note();
            h.assertTrue(worker.buildOrder() == null && !worker.mobility.away() && worker.builder.load().isEmpty(), info());
            for (var cell : cells(stage)) {
                var at = lot.ground().offset(cell.offset());
                h.assertTrue(cell.fitsWorkshop(level, at, family == VillageBlueprint.MILL_HOUSE), at + " needs " + cell.guide(level, at));
            }
        }

        void paid(String label) {
            for (var item : bill.keySet())
                h.assertTrue(count(item) == 0, count(item) + " spare " + item);
            h.assertTrue(count(Items.BUCKET) == bill.getOrDefault(Items.WATER_BUCKET, 0), "buckets " + count(Items.BUCKET));
            standing.forEach((at, entity) -> h.assertTrue(level.getBlockEntity(at) == entity || stage == 2 && at.equals(lot.drive(family)), "replaced working part at " + at));
            LOG.info("WORKSHOP_BUILDER {} {} {} tier {} already {} fixture 0 builder {} player 0 ticks {}",
                family, branch(stage), label, stage, already, owed, level.getGameTime() - began);
        }

        /** Dial the mills, then paste each waiting connection. */
        int commission() {
            int clicks = 0;
            for (var cell : cells(stage))
                if (level.getBlockEntity(lot.ground().offset(cell.offset())) instanceof CompactWaterMillEntity mill && mill.selectedRpm() != 64) {
                    h.assertTrue(mill.setSelectedRpm(64), "drive refused speed");
                    clicks++;
                }
            return clicks;
        }

        void running() {
            var issue = WorkshopTrial.check(level, lot, plan, false);
            h.assertTrue(issue.isEmpty(), issue);
        }

        /** Paste each waiting connection with the temporary plan, then let the normal check record the tier. */
        void register() {
            boolean fresh = !VillageCommissions.ledger(player).contains(MillUpgrade.KEY);
            player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 0)));
            if (fresh) Blueprints.refresh(player, plot);
            if (plan.routes() != null) {
                if (!fresh) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
                    MillUpgrade.open(player, WorkshopPlan.anchor(lot, family), route);
                }
                if (family == VillageBlueprint.MIX_HOUSE) MixingOrderGameTests.commission(h, player, id);
                else if (family == VillageBlueprint.WASH_HOUSE) WashCommissionGameTests.commission(h, player, id, false);
                else if (family == SAWMILL) SawmillServiceGameTests.commission(h, player, id);
                else PressingHouseGameTests.commission(h, player, id);
            }
            if (fresh) Blueprints.refresh(player, plot);
            else choose(21);
            h.assertTrue(record().getInt("Stage") == stage && record().getString("Branch").equals(branch(stage)),
                "not registered · " + WorkshopCommission.check(player, lot, plan, plot));
            LOG.info("WORKSHOP_RUNNING {} {} tier {} registered", family, branch(stage), stage);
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
            for (var cell : cells(stage)) {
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
                h.assertTrue(record().getInt("Stage") == stage, "not registered");
                job("log_boards");
                player.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, -2)));
                barrel(0).setItem(0, new ItemStack(Items.OAK_LOG));
            }).thenWaitUntil(() -> h.assertTrue(boards() == 6, "first log delivered " + boards()))
            .thenExecute(() -> {
                reload();
                barrel(0).setItem(0, new ItemStack(Items.OAK_LOG));
            }).thenWaitUntil(() -> h.assertTrue(boards() == 12, "log after reload delivered " + boards()))
            .thenExecute(this::finish);
        }

        void finish() {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }

        // Tier III sends spare boards on to the building drawer.
        long boards() {
            long held = barrel(5).countItem(Items.OAK_PLANKS);
            for (var at : new BlockPos[]{lot.local(2, 1, 6), lot.local(0, 1, 6)})
                if (level.getBlockEntity(at) instanceof ProjectTableEntity table) held += table.physicalSupply(new ItemStack(Items.OAK_PLANKS));
            return held;
        }
    }

    private static void fresh(GameTestHelper h, int stage, Direction facing, boolean mobile) {
        var s = new Site(h, "Saw" + stage + facing + (mobile ? "M" : "S"), stage, facing, mobile);
        s.anchor();
        s.stock();
        s.assign();
        var sequence = h.startSequence().thenWaitUntil(s::built)
            .thenExecute(() -> s.paid("fresh " + facing + (mobile ? " mobile" : " station")));
        if (stage > 1) s.deliver(sequence);
        else sequence.thenExecute(() -> h.assertTrue(s.record().getInt("Stage") == 1, "starter did not register"))
            .thenExecute(s::finish);
    }

    private static void upgrade(GameTestHelper h, int stage, int added, Direction facing, boolean mobile) {
        var s = new Site(h, "Up" + stage + facing + (mobile ? "M" : "S"), stage, facing, mobile);
        s.standing();
        var sequence = h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            h.assertTrue(added < 0 || s.owed == added, "expected " + added + " additions, found " + s.owed);
            if (stage > 2) s.barrel(5).setItem(20, new ItemStack(Items.DIAMOND, 2));
            s.stock();
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid("upgrade " + facing + (mobile ? " mobile" : " station"));
            h.assertTrue(s.count(com.simibubi.create.AllBlocks.HAND_CRANK.asItem()) == (stage == 2 ? 1 : 0), "crank credit");
            h.assertTrue((stage == 2 || s.barrel(5).countItem(Items.DIAMOND) == 2) && s.record().getInt("Stage") == stage - 1,
                "touched the working shop");
        });
        s.deliver(sequence);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1200)
    public static void stationBuildsTheStarter(GameTestHelper h) { fresh(h, 1, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 3000)
    public static void stationBuildsTierTwoFromClearGround(GameTestHelper h) { fresh(h, 2, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationBuildsTierThreeFromClearGround(GameTestHelper h) { fresh(h, 3, Direction.NORTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationBuildsTierFourFromClearGround(GameTestHelper h) { fresh(h, 4, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationBuildsTierFiveFromClearGround(GameTestHelper h) { fresh(h, 5, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileBuildsTierFiveFromClearGround(GameTestHelper h) { fresh(h, 5, Direction.NORTH, true); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 3000)
    public static void stationSwapsTheCrankForTierTwo(GameTestHelper h) { upgrade(h, 2, -1, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void mobileSwapsTheCrankForTierTwo(GameTestHelper h) { upgrade(h, 2, -1, Direction.NORTH, true); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationUpgradesToTierThree(GameTestHelper h) { upgrade(h, 3, -1, Direction.NORTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationUpgradesToTierFour(GameTestHelper h) { upgrade(h, 4, -1, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void stationUpgradesToTierFive(GameTestHelper h) { upgrade(h, 5, 11, Direction.SOUTH, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 8000)
    public static void mobileUpgradesToTierFive(GameTestHelper h) { upgrade(h, 5, 11, Direction.NORTH, true); }

    // ---- Limits ----

    private static String step(Site s) {
        String reply = s.worker.buildOrder().advance(s.player, s.worker, s.drawer);
        return reply == null ? "" : reply;
    }

    /** Refusals keep the part in the drawer and say what to do. Work already placed stays. */
    @GameTest(template = "works_lot", batch = BATCH)
    public static void shortageObstructionVetoAndCancelSpendNothing(GameTestHelper h) {
        var s = new Site(h, "SawLimits", 5, Direction.SOUTH, false);
        s.standing();
        s.upgrade();
        var saw = net.minecraft.world.item.Items.DARK_OAK_PLANKS;
        var mill = WaterMillContent.ADVANCED_COMPACT.get().asItem();
        var artisan = ArtisanGolemContent.ITEM.get();
        s.assign();
        h.assertTrue(step(s).contains("supply") && step(s).contains("kinds short"), "no named shortage · " + step(s));

        // A cheaper listed finish and a customized machine both stay in the drawer.
        s.put(Items.OAK_PLANKS, 8);
        var named = new ItemStack(artisan);
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Ada"));
        h.assertTrue(s.drawer.depositDrawer(-1, named, false).isEmpty(), "fixture drawer");
        for (int i = 0; i < 4; i++) step(s);
        h.assertTrue(s.count(Items.OAK_PLANKS) == 8 && s.owed() == 11, "substituted a finish or spent a named golem");

        // Another mod or a claim refuses the machine.
        s.put(mill, 1);
        var at = s.lot.local(-2, 1, 6);
        int[] refused = {0};
        java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent> deny = e -> {
            if (e.getEntity() == s.player && e.getPos().equals(at)) {
                refused[0]++;
                e.setCanceled(true);
            }
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, deny);
        try { step(s); } finally { bus.unregister(deny); }
        h.assertTrue(refused[0] == 1 && s.level.isEmptyBlock(at) && s.count(mill) == 1, "veto spent or kept the mill");

        // Somebody's chest in the way is never touched.
        s.level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
        h.assertTrue(step(s).contains("clear Chest at " + at.toShortString()) && s.count(mill) == 1, "obstruction · " + step(s));
        s.level.removeBlock(at, false);

        // Losing build permission or the assignment stops it. The same paper resumes.
        s.player.getAbilities().mayBuild = false;
        step(s);
        h.assertTrue(s.count(mill) == 1, "built without permission");
        s.player.getAbilities().mayBuild = true;
        var old = s.worker.buildOrder();
        s.worker.assignConstruction(s.player);
        h.assertTrue(s.worker.buildOrder() == null && old.advance(s.player, s.worker, s.drawer) == null && s.count(mill) == 1, "canceled job spent");
        s.assign();
        var resumed = ConstructionJob.read(s.worker.buildOrder().save());
        h.assertTrue(resumed.equals(s.worker.buildOrder()), "lost assignment on save");
        String placed = resumed.advance(s.player, s.worker, s.drawer);
        h.assertTrue(placed.contains("placed") && s.count(mill) == 0 && WaterMillContent.ADVANCED_COMPACT.get() == s.level.getBlockState(at).getBlock(),
            "did not resume · " + placed);

        // Help by hand counts. The Builder does not pay for it again.
        var crew = s.lot.local(-1, 1, 6);
        var cell = s.cells(5).stream().filter(c -> s.lot.ground().offset(c.offset()).equals(crew)).findFirst().orElseThrow();
        s.level.setBlockAndUpdate(crew, cell.sample());
        s.put(artisan, 1);
        for (int i = 0; i < 4; i++) step(s);
        h.assertTrue(s.count(artisan) == 1 && s.owed() == 9, "paid for assisted work · owed " + s.owed());

        // Canceling the upgrade retires the job and leaves the blocks.
        var stale = s.worker.buildOrder();
        s.put(saw, 5);
        h.assertTrue(MillUpgrade.cancel(s.player) && stale.advance(s.player, s.worker, s.drawer) == null
            && s.count(saw) == 5 && s.owed() == 9 && s.record().getInt("Stage") == 4, "canceled upgrade kept building");
        s.finish();
    }

    /** A survey copy can name a saw. Only a workshop's own drawing may have one placed. */
    @GameTest(template = "works_lot", batch = BATCH)
    public static void ordinaryBlueprintsAndUnassignedGuidesGetNoMachines(GameTestHelper h) {
        var s = new Site(h, "SawOrdinary", 5, Direction.SOUTH, false);
        var saw = com.simibubi.create.AllBlocks.MECHANICAL_SAW;
        var ticket = new CompoundTag();
        var palette = new net.minecraft.nbt.ListTag();
        palette.add(net.minecraft.nbt.NbtUtils.writeBlockState(saw.getDefaultState()));
        palette.add(net.minecraft.nbt.NbtUtils.writeBlockState(Blocks.STONE_BRICKS.defaultBlockState()));
        ticket.put("Palette", palette);
        ticket.putIntArray("Cells", new int[]{0, 0, 0, 1, 1, 0, 0, 0});
        var sheet = Blueprints.print(s.player, ticket, "Saw copy", false);
        Copperline.child(VillageCommissions.ledger(s.player), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        var at = s.lot.ground();
        s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, -1)));
        s.level.setBlockAndUpdate(at, Blocks.DIRT.defaultBlockState());
        h.assertTrue(Blueprints.place(s.player, sheet, at, Direction.SOUTH), "anchor copy");
        s.level.removeBlock(at, false);
        s.put(saw.asItem(), 1);
        s.put(Items.STONE_BRICKS, 1);
        s.assign();
        for (int i = 0; i < 4; i++) step(s);
        h.assertTrue(s.count(saw.asItem()) == 1 && s.count(Items.STONE_BRICKS) == 0 && s.level.isEmptyBlock(at.east()), "copied a machine");
        s.worker.assignConstruction(s.player);
        Blueprints.recover(s.player);

        // A guide that names another building or another owner's shop is refused.
        s.standing();
        s.upgrade();
        s.record().putUUID("Builder", UUID.randomUUID());
        s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        s.worker.assignConstruction(s.player);
        h.assertTrue(s.worker.buildOrder() == null, "assigned another owner's workshop");
        s.record().putUUID("Builder", s.player.getUUID());
        s.assign();
        s.record().putUUID("Builder", UUID.randomUUID());
        s.stock();
        step(s);
        h.assertTrue(s.owed() == 11, "kept building after ownership changed");
        s.finish();
    }

    /** The owner names a listed finish by holding it. Everything else stays as drawn. */
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 3000)
    public static void chosenFinishReplacesOnlyItsListedPositions(GameTestHelper h) {
        var s = new Site(h, "SawFinish", 3, Direction.SOUTH, false);
        s.anchor();
        int grilles = s.bill.remove(Blocks.WAXED_COPPER_GRATE.asItem());
        s.stock();
        s.put(Items.IRON_BARS, grilles);
        s.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_BARS));
        s.assign();
        h.startSequence().thenWaitUntil(s::built).thenExecute(() -> {
            h.assertTrue(s.count(Items.IRON_BARS) == 0, "left the chosen grilles");
            s.paid("fresh with iron grilles");
            s.finish();
        });
    }

    /** A carried bucket and its water survive a dock reload, and cancellation returns exactly one bucket. */
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void mobileWaterTripSurvivesReloadAndCancelOnce(GameTestHelper h) {
        var s = new Site(h, "SawWater", 2, Direction.NORTH, true);
        s.anchor();
        s.stock();
        s.assign();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.builder.load().is(Items.WATER_BUCKET), s.info()))
            .thenExecute(() -> {
                var copy = new ArtisanGolemEntity(s.worker.getBlockPos(), s.worker.getBlockState());
                copy.loadCustomOnly(s.worker.saveCustomOnly(s.level.registryAccess()), s.level.registryAccess());
                h.assertTrue(copy.builder.load().is(Items.WATER_BUCKET) && s.worker.buildOrder().equals(copy.buildOrder())
                    && s.count(Items.WATER_BUCKET) == 0, "lost the bucket or job in a save");
                s.worker.assignConstruction(s.player);
            }).thenWaitUntil(() -> h.assertTrue(!s.worker.mobility.away() && s.worker.builder.load().isEmpty(), s.info()))
            .thenExecute(() -> {
                h.assertTrue(s.count(Items.WATER_BUCKET) + s.count(Items.BUCKET) == 1, "duplicated or lost the bucket");
                s.assign();
            }).thenWaitUntil(s::built).thenExecute(() -> {
                s.paid("fresh after canceled water trip");
                s.finish();
            });
    }

    /** Two shops share a wall line. Upgrading one leaves the other's blocks, stock and record alone. */
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4000)
    public static void upgradingOneLotLeavesItsNeighborAlone(GameTestHelper h) {
        var s = new Site(h, "SawPair", SAWMILL, WorkshopPlan.specialty(SAWMILL), 5, Direction.SOUTH, false, false, new BlockPos(9, 1, 8), new BlockPos(17, 2, 2));
        var beside = WorkshopLot.of(SAWMILL, s.lot.ground().east(9), Direction.SOUTH, false);
        for (var at : BlockPos.betweenClosed(beside.ground().offset(-6, 0, 0), beside.ground().offset(2, 8, 8)))
            if (beside.bounds().isInside(at)) s.level.removeBlock(at, false);
        s.raise(beside, s.cells(4));
        var project = new CompoundTag();
        var other = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", other);
        beside.record(s.player, SAWMILL, project, "");
        var record = VillageCommissions.Villages.in(s.level).workshop(other);
        record.putInt("Stage", 4);
        record.putString("Branch", s.branch(4));
        s.standing();
        var states = new HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        var machines = new HashMap<BlockPos, BlockEntity>();
        var saved = new CompoundTag[1];
        h.startSequence().thenIdle(40).thenExecute(() -> {
            ((BarrelBlockEntity) s.level.getBlockEntity(beside.local(1, 1, 5))).setItem(20, new ItemStack(Items.DIAMOND, 2));
            for (var cell : s.cells(4)) {
                var at = beside.ground().offset(cell.offset());
                states.put(at, s.level.getBlockState(at));
                if (s.level.getBlockEntity(at) != null) machines.put(at, s.level.getBlockEntity(at));
            }
            s.upgrade();
            s.stock();
            s.assign();
            saved[0] = record.copy();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid("upgrade beside another shop");
            h.assertTrue(s.owed == 11, "counted the neighbor's parts " + s.owed);
            states.forEach((at, state) -> h.assertTrue(s.level.getBlockState(at).is(state.getBlock()), "changed the neighbor at " + at));
            machines.forEach((at, entity) -> h.assertTrue(s.level.getBlockEntity(at) == entity, "replaced the neighbor's machine at " + at));
            h.assertTrue(VillageCommissions.Villages.in(s.level).workshop(other).equals(saved[0])
                && ((BarrelBlockEntity) s.level.getBlockEntity(beside.local(1, 1, 5))).countItem(Items.DIAMOND) == 2, "touched the neighbor's record or stock");
            s.finish();
        });
    }

    /** Only a drawing with water is refused where water boils away. */
    @GameTest(template = "test_room", batch = BATCH)
    public static void builderRefusesOnlyWetDrawingsInAHotWorld(GameTestHelper h) {
        var nether = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        for (var family : VillageBlueprint.values()) if (family.workshop()) {
            var starter = ConstructionPlan.preset(family.name(), true, false, true).cells();
            h.assertTrue(WorkshopBuilder.tooHot(nether, starter) == family.needsCoolerWorld(nether), "wrong starter rule for " + family);
            h.assertTrue(!WorkshopBuilder.tooHot(h.getLevel(), starter), "refused " + family + " at home");
        }
        h.assertTrue(WorkshopBuilder.tooHot(nether, WorkshopPlan.of(SAWMILL, 2, "water", false).plan().cells()), "poured a mill race in the Nether");
        h.succeed();
    }
}
