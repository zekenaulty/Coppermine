package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;
import static dev.zythis.coppermine.VillageBlueprint.WHEEL_HOUSE;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.logistics.chute.ChuteBlockEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CrushingHouseGameTests {
    private static final String BATCH = "crushing_starter";

    private static final List<String> PRODUCTS = List.of("iron_fines", "copper_fines", "zinc_fines", "clay_dust");

    // Stage the fittings only. Neighbour updates, water, power, controller, processing and pickup are live.
    static void build(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        var cells = WHEEL_HOUSE.cells(lot.ground().above(), lot.forward());
        var guide = ConstructionPlan.preset("wheel_house", false, false).oriented(lot.forward());
        for (int i = 0; i < cells.size(); i++) {
            var c = cells.get(i);
            var g = guide.get(i);
            h.assertTrue(lot.bounds().isInside(c.pos()) && lot.ground().offset(g.offset()).equals(c.pos())
                && g.symbol() == c.symbol() && g.sample().equals(c.sample(false)), "guide drift " + c);
            // Both paths share the public works legend. Check the intended fitting independently.
            if ("AFPRTU".indexOf(c.symbol()) < 0)
                h.assertTrue(g.sample().equals(CrushingHouse.sample(c.symbol()).rotate(c.rotation()))
                    && g.label(false).equals(CrushingHouse.material(c.symbol())), "shared symbol changed fitting " + c);
            if (!g.clearance() && !CrushingHouse.automatic(c.symbol()) && c.symbol() != 'U')
                level.setBlockAndUpdate(c.pos(), g.sample());
        }
        level.setBlockAndUpdate(lot.drive(WHEEL_HOUSE).below(), Blocks.WATER.defaultBlockState());
    }

    // Dimension check only. Do not install a future tier or include any of it in the starter.
    private static void checkExpansionSpace(GameTestHelper h, WorkshopLot lot) {
        var future = new java.util.HashSet<BlockPos>();
        // The existing inlet is y4. Keep both Millstones and their side cogs above the y5 roof.
        for (int y = 5; y <= 10; y++) future.add(lot.local(2, y, 2));
        for (int y = 6; y <= 8; y++) future.add(lot.local(2, y, 3)); // cog, axle, cog
        // Rear drive takeoff and riser, then two runs to the cog drive and the drill.
        future.add(lot.local(3, 3, 5));
        future.add(lot.local(3, 3, 6));
        for (int y = 3; y <= 10; y++) future.add(lot.local(2, y, 6));
        for (int y : List.of(9, 10))
            for (int depth = 3; depth <= 5; depth++) future.add(lot.local(2, y, depth));
        // Left service lane and front access to the hopper and barrel.
        for (int y = 6; y <= 11; y++)
            for (int depth = 1; depth <= 6; depth++) future.add(lot.local(1, y, depth));
        for (int y = 1; y <= 4; y++)
            for (int depth = 0; depth <= 1; depth++) future.add(lot.local(2, y, depth));
        h.assertTrue(future.size() == 25 + 36 + 8, "overlapping routes");
        for (var pos : future)
            h.assertTrue(lot.bounds().isInside(pos) && h.getLevel().isEmptyBlock(pos),
                "obstructed expansion or service space at " + pos + " facing " + lot.forward());
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 600)
    public static void crushingHouseDrawsDownAndRetainsEveryGravelProductAtEveryBearing(GameTestHelper h) {
        var level = h.getLevel();
        var lots = new ArrayList<WorkshopLot>();
        for (var facing : Direction.Plane.HORIZONTAL) {
            var centre = h.absolutePos(new BlockPos(6 + 11 * (lots.size() % 2), 1, 7 + 12 * (lots.size() / 2)));
            var corner = centre.relative(facing, -4).relative(facing.getClockWise(), -2);
            var lot = WorkshopLot.of(WHEEL_HOUSE, corner, facing);
            build(h, lot);
            lots.add(lot);
        }
        long[] start = {0};
        h.startSequence().thenWaitUntil(() -> {
            for (var lot : lots) {
                for (var c : WHEEL_HOUSE.cells(lot.ground().above(), lot.forward()))
                    h.assertTrue(VillageBlueprint.matches(level, c), "waiting for " + lot.forward() + " " + c + " got " + level.getBlockState(c.pos()));
                var wheel = (KineticBlockEntity) level.getBlockEntity(lot.drive(WHEEL_HOUSE));
                var network = wheel.getOrCreateNetwork();
                var left = (KineticBlockEntity) level.getBlockEntity(lot.local(1, 3, 2));
                var right = (KineticBlockEntity) level.getBlockEntity(lot.local(3, 3, 2));
                h.assertTrue(Math.abs(left.getSpeed()) == 8 && left.getSpeed() == -right.getSpeed()
                    && network.calculateStress() == 128 && network.calculateCapacity() == 256, "wrong power " + lot.forward());
            }
        }).thenExecute(() -> {
            start[0] = h.getTick();
            for (var lot : lots) {
                checkExpansionSpace(h, lot);
                ((Container) level.getBlockEntity(lot.local(2, 4, 2))).setItem(0, new ItemStack(Items.GRAVEL));
            }
        }).thenWaitUntil(() -> {
            for (var lot : lots) {
                var barrel = (Container) level.getBlockEntity(lot.local(2, 1, 2));
                for (String product : PRODUCTS)
                    h.assertTrue(barrel.countItem(item("coppermine:" + product)) == 1, lot.forward() + " missing " + product);
                h.assertTrue(((Container) level.getBlockEntity(lot.local(2, 4, 2))).isEmpty()
                    && ((ChuteBlockEntity) level.getBlockEntity(lot.local(2, 2, 2))).getItem().isEmpty()
                    && ((CrushingWheelControllerBlockEntity) level.getBlockEntity(lot.local(2, 3, 2))).inventory.isEmpty(),
                    "waiting for the last product at " + lot.forward());
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(lot.local(2, 1, 2)).inflate(4)).isEmpty(),
                    "loose product at " + lot.forward());
            }
        }).thenExecute(() -> LogUtils.getLogger().info("Crushing House all four bearings, 128/256 SU, gravel to barrel incl. bonuses in {} ticks", h.getTick() - start[0]))
            .thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 300)
    public static void crushingHouseInspectsOnlyTheRunningPairAndReservesOneNewLot(GameTestHelper h) {
        var v = VillageBoardGameTests.village(h, "WheelBuilder", new BlockPos(12, 1, 6));
        var p = v.player();
        var level = h.getLevel();
        p.setGameMode(GameType.SURVIVAL);
        var at = v.floor();
        var lot = WorkshopLot.of(WHEEL_HOUSE, at, Direction.SOUTH);
        level.setBlockAndUpdate(at.north(), Blocks.STONE.defaultBlockState());
        var inspector = VillageBoardGameTests.resident(level, at.north().above(), VillagerProfession.FARMER);
        var ledger = VillageCommissions.ledger(p);
        var reserve = lot.local(-2, 11, 8);
        h.startSequence().thenIdle(3).thenExecute(() -> {
            level.setBlockAndUpdate(at, Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(reserve, Blocks.GOLD_BLOCK.defaultBlockState());
            h.assertTrue(VillageBoard.accept(p, v.board(), "wheel_house"), "board refused starter");
            var sheet = Blueprints.find(p, ledger.getCompound(VillageBoard.PENDING));
            h.assertTrue(Blueprints.place(p, sheet, at, Direction.SOUTH) && sheet.isEmpty(), "did not take commission copy");
            var saved = ledger.getCompound(VillageCommissions.PROJECT).copy();
            ledger.put(VillageCommissions.PROJECT, saved);
            h.assertTrue(Blueprints.cells(p, saved).size() == 180 && !WorkshopLot.floorMill(saved.getCompound(Blueprints.PAPER)),
                "restored wrong sheet");
            build(h, lot);
            h.assertTrue(VillageCommissions.inspect(p, inspector) == 0, "credited before the race filled");
        }).thenWaitUntil(() -> {
            for (var c : WHEEL_HOUSE.cells(at.above(), Direction.SOUTH))
                h.assertTrue(VillageBlueprint.matches(level, c), "waiting for " + c);
        }).thenExecute(() -> {
            var id = ledger.getCompound(VillageCommissions.PROJECT).getCompound(Blueprints.PAPER).getUUID("BuildingId");
            var out = lot.local(2, 1, 2);
            level.setBlockAndUpdate(out, TieredStorageContent.chest(StorageTier.COPPER).defaultBlockState());
            h.assertTrue(VillageCommissions.inspect(p, inspector) == 0, "accepted a chest in the barrel position");
            level.setBlockAndUpdate(out, TieredStorageContent.barrel(StorageTier.COPPER).defaultBlockState());
            var feed = lot.local(2, 4, 2);
            level.setBlockAndUpdate(feed, Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER, Direction.NORTH));
            h.assertTrue(VillageCommissions.inspect(p, inspector) == 0, "accepted sideways feed");
            level.setBlockAndUpdate(feed, Blocks.HOPPER.defaultBlockState());
            h.assertTrue(VillageCommissions.inspect(p, inspector) == 1 && VillageCommissions.inspect(p, inspector) == 0
                && p.totalExperience == WHEEL_HOUSE.xp && ledger.getCompound(Blueprints.LEARNED).getBoolean("wheel_house"),
                "expected one payment and learned print " + v.chat());
            var registry = VillageCommissions.Villages.in(level);
            var record = registry.workshop(id);
            h.assertTrue(record.getString("Family").equals("WHEEL_HOUSE") && record.getLong("Drive") == lot.drive(WHEEL_HOUSE).asLong()
                && !WorkshopPlan.valid(WHEEL_HOUSE, 2, "water") && p.getInventory().countItem(AllBlocks.CRUSHING_WHEEL.asItem()) == 0,
                "converted mill or free machine");
            h.assertTrue(registry.overlaps(Set.of(reserve.asLong())) && !registry.overlaps(Set.of(reserve.above().asLong()))
                && level.getBlockState(reserve).is(Blocks.GOLD_BLOCK), "future feed clearance changed or unclaimed");
            var site = CompletedBuilding.find(level, id);
            h.assertTrue(site != null && site.data() == record && site.lot() == null && site.type().equals(WHEEL_HOUSE.title),
                "Crushing House lost its own record or advertised mill upgrades");
            var plaque = BlockPos.of(record.getLong(BuildingPlaque.KEY));
            var dimension = level.dimension().location().toString();
            var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, plaque, dimension, "");
            h.assertTrue(door.valid(p, site), "entrance plaque did not bind");
            var panel = BuildingSession.overview(p, door, site, 0, "");
            h.assertTrue(id.equals(panel.getUUID("BuildingId")) && panel.getBoolean("Mounted") && !panel.contains("Tiers")
                && panel.getString("Status").equals("Complete")
                && panel.getString("Next").equals("Put gravel in the upper hopper. Collect fines and dust from the barrel below."),
                "wrong plaque content " + panel);
            var board = new BuildingSession.Door(BuildingSession.Kind.BOARD, v.board(), dimension, site.village());
            h.assertTrue(board.valid(p, site), "no board access");
            var rows = BuildingSession.directory(p, board, 0).getList("Directory", Tag.TAG_COMPOUND);
            h.assertTrue(rows.size() == 1 && id.equals(rows.getCompound(0).getUUID("BuildingId")), "directory mismatch " + rows);
            var saved = registry.save(new CompoundTag(), level.registryAccess());
            var copy = VillageCommissions.Villages.load(saved.copy(), level.registryAccess());
            h.assertTrue(record.equals(copy.workshop(id)) && copy.overlaps(Set.of(reserve.asLong())), "lost paid lot on reload");
            saved.remove("Structures");
            var legacy = VillageCommissions.Villages.load(saved, level.registryAccess());
            h.assertTrue(legacy.structures.getAllKeys().stream().map(legacy.structures::getCompound)
                .noneMatch(tag -> tag.getLong("Ground") == at.asLong() && tag.getString("Family").equals(WHEEL_HOUSE.name())),
                "legacy recovery duplicated an existing lot");
            h.assertTrue(VillageBoard.accept(p, v.board(), "mill_house"), "old starter lost");
            var mill = ledger.getCompound(VillageBoard.PENDING);
            var paper = Blueprints.find(p, mill);
            h.assertTrue(WorkshopLot.floorMill(mill) && !Blueprints.place(p, paper, at, Direction.SOUTH)
                && !paper.isEmpty(), "overwrote lot or lost mill paper");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void crushingHouseReprintAndArtisanSpendOnlyDrawnStock(GameTestHelper h) {
        var level = h.getLevel();
        var player = VillageBoardGameTests.viewer(level, "WheelPrinter");
        var at = h.absolutePos(new BlockPos(9, 2, 6));
        player.setPos(at.getX() + .5, at.getY() + 1, at.getZ() - .5);
        CommissionRewardGameTests.login(player);
        level.addNewPlayer(player);
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 3, 3));
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        Blueprints.learn(player, "wheel_house", WHEEL_HOUSE.title);
        var bill = SchematicShelf.catalog(player).getList("Rows", 10).getCompound(0).getList("Materials", 8).toString();
        for (var line : List.of("30 × floor", "29 × roof", "22 × fence", "8 × solid stone bricks", "2 × Crushing Wheel",
                "1 × Hopper", "1 × Create Chute", "1 × barrel", "1 × water source", "1 × Water Wheel", "2 × Gearbox", "1 × Shaft"))
            h.assertTrue(bill.contains(line), "missing " + line + " in " + bill);
        player.getInventory().add(new ItemStack(Items.PAPER));
        player.getInventory().add(new ItemStack(Items.INK_SAC));
        h.assertTrue(SchematicShelf.print(player, table.getBlockPos(), "wheel_house").startsWith("Personal blueprint")
            && player.getInventory().countItem(Items.PAPER) + player.getInventory().countItem(Items.INK_SAC) == 0, "print cost");
        var sheet = player.getInventory().items.stream().filter(s -> s.is(VillageBoardContent.BLUEPRINT.get())).findFirst().orElseThrow();
        level.setBlockAndUpdate(at, Blocks.GRASS_BLOCK.defaultBlockState());
        h.assertTrue(Blueprints.place(player, sheet, at, Direction.EAST), "personal sheet refused");
        level.removeBlock(at, false);
        put(table, "minecraft:cobblestone", 30);
        put(table, "minecraft:stone_bricks", 8);
        put(table, "minecraft:oak_fence", 22);
        put(table, "minecraft:spruce_slab", 29);
        put(table, "minecraft:hopper", 2);
        put(table, "minecraft:dispenser", 1);
        var job = ConstructionJob.assign(player, worker, table);
        String status = "";
        for (int i = 0; i < 90; i++) status = job.advance(player, worker, table);
        for (var c : WHEEL_HOUSE.cells(at.above(), Direction.EAST))
            h.assertTrue(("FPRT".indexOf(c.symbol()) >= 0 || level.getBlockState(c.pos()).is(Blocks.HOPPER)) ? VillageBlueprint.matches(level, c) : level.isEmptyBlock(c.pos()),
                "wrong automatic placement at " + c + " " + level.getBlockState(c.pos()) + " " + status);
        h.assertTrue(table.physicalSupply(new ItemStack(Items.HOPPER)) == 1 && table.physicalSupply(new ItemStack(Items.DISPENSER)) == 1
            && !Blueprints.active(VillageCommissions.ledger(player)).isEmpty(), "spent a spare or undrawn part, or finished early");
        level.removeBlock(WorkshopLot.of(WHEEL_HOUSE, at, Direction.EAST).local(2, 4, 2), false);
        // Someone building the feed by hand still gets each step in order.
        var gap = WorkshopLot.of(WHEEL_HOUSE, at, Direction.EAST).local(2, 3, 2);
        java.util.function.Supplier<String> hint = () -> CrushingHouse.automaticGuide(CrushingHouse.GAP, level, gap, Direction.EAST);
        String normal = CrushingHouse.material(CrushingHouse.GAP);
        h.assertTrue(hint.get().equals(normal), "suggested support without a Chute");
        level.setBlockAndUpdate(gap.below(), CrushingHouse.sample('!'));
        h.assertTrue(hint.get().contains("dirt on Chute, hopper on dirt, remove dirt"), "missing temporary support step");
        level.setBlockAndUpdate(gap, Blocks.DIRT.defaultBlockState());
        h.assertTrue(hint.get().contains("hopper on dirt, then remove dirt"), "missing hopper placement");
        level.setBlockAndUpdate(gap.above(), Blocks.HOPPER.defaultBlockState());
        h.assertTrue(hint.get().startsWith("Remove dirt under the hopper"), "missing support removal");
        level.removeBlock(gap, false);
        h.assertTrue(hint.get().equals(normal), "suggested replacing support below a fitted hopper");
        level.removeBlock(gap.above(), false);
        level.setBlockAndUpdate(gap.north(), AllBlocks.CRUSHING_WHEEL.getDefaultState());
        h.assertTrue(hint.get().equals(normal), "suggested support beside an installed wheel");
        level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 800)
    public static void crushingHouseUpgradeKeepsFullStockAndBlockedChuteResumesOnce(GameTestHelper h) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(WHEEL_HOUSE, h.absolutePos(new BlockPos(12, 1, 6)), Direction.SOUTH);
        build(h, lot);
        var at = lot.local(2, 1, 2);
        var feed = (Container) level.getBlockEntity(at.above(3));
        var chute = (ChuteBlockEntity) level.getBlockEntity(at.above());
        var wood = (Container) level.getBlockEntity(at);
        for (int i = 0; i < 27; i++) wood.setItem(i, new ItemStack(Items.STONE, 64));
        var player = VillageBoardGameTests.viewer(level, "WheelUpgrade");
        player.setPos(at.getX() + .5, at.getY(), at.getZ() - 1);
        var kit = new ItemStack(TieredStorageContent.kit(StorageTier.COPPER));
        player.setItemInHand(InteractionHand.MAIN_HAND, kit);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
        var batch = new HashMap<Item, Integer>();
        var facing = level.getBlockState(at).getValue(BlockStateProperties.FACING);
        h.startSequence().thenIdle(60).thenExecute(() -> {
            kit.getItem().onItemUseFirst(kit, new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            var store = (TieredStorageEntity) level.getBlockEntity(at);
            h.assertTrue(kit.isEmpty() && store.getContainerSize() == 45 && store.countItem(Items.STONE) == 27 * 64
                && level.getBlockState(at).getValue(BlockStateProperties.FACING) == facing
                && level.getBlockEntity(at.above()) == chute, "upgrade lost stock, kit charge or connection");
            feed.setItem(0, new ItemStack(Items.GRAVEL));
        }).thenWaitUntil(() -> {
            var store = (TieredStorageEntity) level.getBlockEntity(at);
            h.assertTrue(chute.getItem().isEmpty() && ((CrushingWheelControllerBlockEntity) level.getBlockEntity(at.above(2))).inventory.isEmpty(),
                "waiting for the last bonus");
            for (var product : PRODUCTS)
                h.assertTrue(store.countItem(item("coppermine:" + product)) == 1, "no extra capacity for " + product);
        }).thenExecute(() -> {
            var store = (TieredStorageEntity) level.getBlockEntity(at);
            for (int i = 27; i < 45; i++) {
                if (!store.getItem(i).isEmpty())
                    h.assertTrue(store.removeItem(i, 64).getCount() == 1, "wrong mixed payload beyond slot 27");
                store.setItem(i, new ItemStack(Items.STONE, 64));
            }
            feed.setItem(0, new ItemStack(Items.GRAVEL));
        }).thenIdle(180).thenExecute(() -> {
            var store = (TieredStorageEntity) level.getBlockEntity(at);
            var held = ((CrushingWheelControllerBlockEntity) level.getBlockEntity(at.above(2))).inventory;
            h.assertTrue(feed.isEmpty() && !chute.getItem().isEmpty() && !held.isEmpty()
                && store.countItem(Items.STONE) == 45 * 64, "full output did not hold the batch");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).isEmpty(), "spilled while full");
            // Gravel also rolls for flint, clay balls and coal dust. Count the actual batch before draining.
            batch.put(chute.getItem().getItem(), chute.getItem().getCount());
            for (int slot = 0; slot < held.getSlots(); slot++) {
                var stack = held.getStackInSlot(slot);
                if (!stack.isEmpty()) batch.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
            for (var product : PRODUCTS)
                h.assertTrue(batch.getOrDefault(item("coppermine:" + product), 0) == 1, "missing held " + product + " " + batch);
            for (int i = 38; i < 45; i++) h.assertTrue(store.removeItem(i, 64).getCount() == 64, "short drain");
        }).thenIdle(160).thenExecute(() -> {
            var store = (TieredStorageEntity) level.getBlockEntity(at);
            var received = new HashMap<Item, Integer>();
            for (int i = 38; i < 45; i++) {
                var stack = store.getItem(i);
                if (!stack.isEmpty()) received.merge(stack.getItem(), stack.getCount(), Integer::sum);
            }
            h.assertTrue(batch.equals(received), "blocked batch " + batch + " became " + received);
            h.assertTrue(store.countItem(Items.STONE) == 38 * 64 && chute.getItem().isEmpty()
                && ((CrushingWheelControllerBlockEntity) level.getBlockEntity(at.above(2))).inventory.isEmpty()
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).isEmpty(), "replay or spill");
        }).thenSucceed();
    }
}
