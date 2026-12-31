package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import dev.zythis.coppermine.BuildingSession.Action;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillContinuityGameTests {
    private static final VillageBlueprint MILL = VillageBlueprint.MILL_HOUSE;

    private record Mill(ServerPlayer owner, CompletedBuilding old, WorkshopLot lot, List<String> chat) {
        BlockPos stone() { return WorkshopPlan.anchor(lot, MILL); }
        CompoundTag open() { return MillUpgrade.open(owner, stone()); }
        boolean choose(CompoundTag view, int action) {
            return view.hasUUID("Token") && MillUpgrade.choose(owner, new MillUpgrade.Choice(view.getUUID("Token"), action));
        }
        void ready(GameTestHelper h) {
            var plan = WorkshopPlan.of(MILL, old.stage(), old.branch(), lot.floorMill());
            String problem = WorkshopTrial.check(h.getLevel(), lot, plan, false);
            h.assertTrue(problem.isEmpty(), problem);
        }
    }

    private static Mill legacy(GameTestHelper h, int stage, String branch) {
        var chat = new ArrayList<String>();
        var p = VillageBoardGameTests.viewer(h.getLevel(), "MillOwner", chat::add);
        p.setGameMode(GameType.SURVIVAL);
        var raised = WorkshopLot.of(MILL, h.absolutePos(new BlockPos(11, 1, 12)), Direction.EAST);
        p.setPos(Vec3.atBottomCenterOf(raised.local(1, 1, -1)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var id = UUID.randomUUID();
        var record = ConvertedMillGameTests.legacy(p, raised, id);
        record.putInt("Stage", stage);
        record.putString("Branch", branch);
        record.putString("DisplayName", "First mill");
        VillageCommissions.Villages.in(h.getLevel()).establish(id, record);
        return new Mill(p, CompletedBuilding.find(h.getLevel(), id),
            WorkshopLot.of(MILL, raised.ground(), raised.forward(), true), chat);
    }

    // Player's corrected floor build, including the supported #887 drive.
    private static void build(GameTestHelper h, WorkshopLot lot, int stage, String branch) {
        var level = h.getLevel();
        for (var cell : WorkshopPlan.of(MILL, stage, branch, lot.floorMill()).oriented(lot)) {
            var at = lot.ground().offset(cell.offset());
            if (cell.matches(level, at) || cell.symbol() == 'U' || cell.symbol() == 'f') continue;
            if (at.equals(lot.local(1, 2, 5))) {
                level.setBlockAndUpdate(at, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
                ((CompactWaterMillEntity) level.getBlockEntity(at)).setSelectedRpm(16);
            } else if (cell.symbol() == 'v') level.setBlockAndUpdate(at, ShiftTransmissionContent.INVERTED_GEARBOX.get()
                .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            else if (cell.symbol() == 's') level.setBlockAndUpdate(at, CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
            else level.setBlockAndUpdate(at, cell.sample());
        }
    }

    @GameTest(template = "works_lot", batch = "mill_recovery", timeoutTicks = 400)
    public static void upgradedConvertedMillOpensAndFinishesTheNextTierInPlace(GameTestHelper h) {
        var m = legacy(h, 2, "water");
        var level = h.getLevel();
        var old = m.old.data().copy();
        build(h, m.lot, 2, "water");
        var mill = (MillstoneBlockEntity) level.getBlockEntity(m.stone());
        var gearbox = level.getBlockEntity(m.lot.local(1, 2, 4));
        var ledger = VillageCommissions.ledger(m.owner);
        ledger.putInt("Reputation", 75);
        var credit = ledger.copy();
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            h.assertTrue(level.isEmptyBlock(m.old.machine()) && !old.contains(BuildingPlaque.KEY)
                && Math.abs(mill.getSpeed()) == 32 && MillUpgrade.registered(level, m.stone()).isEmpty(), "stale mill setup");
            var view = m.open();
            h.assertTrue(view.hasUUID("Token"), "working floor mill rejected " + m.chat);
            old.putInt("LayoutVersion", 2);
            old.putLong("Drive", m.lot.drive(MILL).asLong());
            var registry = VillageCommissions.Villages.in(level);
            var restored = VillageCommissions.Villages.load(registry.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            h.assertTrue(old.equals(restored.millAt(m.stone())) && restored.millAt(m.old.machine()).isEmpty()
                && restored.overlaps(java.util.Set.of(m.lot.local(6, 0, 8).asLong()))
                && credit.equals(ledger) && m.owner.totalExperience == 0, "lost claim, changed credit or stale drive");
            h.assertTrue(m.choose(m.open(), -1), "could not start automatic mill after reopening");
            build(h, m.lot, 3, "automatic");
        }).thenWaitUntil(() -> h.assertTrue(m.open().getBoolean("Ready"), "automatic line not ready"))
          .thenExecute(() -> {
            h.assertTrue(m.choose(m.open(), 21) && m.old.stage() == 3 && "automatic".equals(m.old.branch())
                && level.getBlockEntity(m.stone()) == mill && level.getBlockEntity(m.lot.local(1, 2, 4)) == gearbox
                && Math.abs(mill.getSpeed()) == 32 && ledger.getInt("Reputation") == 75
                && !Blueprints.occupied(ledger), "compatible tier changed the installation or credit");
        }).thenSucceed();
    }

    private static CompoundTag select(GameTestHelper h, Mill m, BlockPos board) {
        var p = m.owner;
        h.assertTrue(VillageBoardMenu.open(p, board), "board did not open");
        var rows = BuildingSession.act(p, new BuildingSession.Request(Action.BOARD, UUID.randomUUID(), p.containerMenu.containerId, ""));
        var list = rows.getList("Directory", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++)
            if (list.getCompound(i).getUUID("BuildingId").equals(m.old.id()))
                return BuildingSession.act(p, new BuildingSession.Request(Action.SELECT, rows.getUUID("Session"), i, ""));
        throw new AssertionError("existing site missing from Buildings");
    }

    @GameTest(template = "works_lot", batch = "mill_recovery", timeoutTicks = 400)
    public static void remoteBoardRecoversOnlyItsSelectedSiteWithBlockedPlaqueSpots(GameTestHelper h) {
        var m = legacy(h, 3, "automatic");
        var level = h.getLevel();
        build(h, m.lot, 3, "automatic");
        var goods = WorkshopStorageGameTests.upgrade(h, m.lot.local(3, 1, 2));
        goods.setItem(44, new ItemStack(Items.EMERALD, 13));
        var out = (PrecisionExtractorEntity) level.getBlockEntity(m.lot.local(2, 1, 2));
        out.policy.ghosts[0] = new ItemStack(Items.DIAMOND);
        out.policy.amount = 7;
        out.changed();
        for (int x : List.of(0, 3)) for (int y : List.of(1, 2))
            level.setBlockAndUpdate(m.lot.local(x, y, -1), Blocks.STONE.defaultBlockState());
        var board = m.lot.local(1, 1, -8);
        level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        m.owner.setPos(Vec3.atBottomCenterOf(board.above()));
        var before = m.old.data().copy();
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            h.assertTrue(!m.owner.canInteractWithBlock(m.old.machine(), 1) && !m.owner.canInteractWithBlock(m.stone(), 1)
                && !BuildingPlaque.install(m.owner, m.old) && m.old.data().equals(before), "fixture requires a remote board");
            var view = select(h, m, board);
            h.assertTrue(view.getUUID("BuildingId").equals(m.old.id()) && view.getString("At").equals(m.stone().toShortString())
                && view.getString("Note").contains("updated") && !view.getString("EditIssue").isEmpty()
                && !BuildingSession.act(m.owner, new BuildingSession.Request(Action.START, view.getUUID("Session"), 4, "ore")).hasUUID("Token"),
                "board failed or granted remote upgrade rights " + view.getString("Note"));
            var saved = m.old.data().copy();
            h.assertTrue(select(h, m, board).getString("Note").isEmpty() && saved.equals(m.old.data())
                && !saved.contains(BuildingPlaque.KEY) && !Blueprints.occupied(VillageCommissions.ledger(m.owner)),
                "recovery repeated or installed a plaque or guide");
            WorkshopStorageGameTests.reload(goods);
            WorkshopStorageGameTests.reload(out);
            h.assertTrue(level.getBlockEntity(m.lot.local(3, 1, 2)) == goods && goods.getItem(44).is(Items.EMERALD)
                && goods.getItem(44).getCount() == 13 && out.policy.ghosts[0].is(Items.DIAMOND) && out.policy.amount == 7
                && ((CompactWaterMillEntity) level.getBlockEntity(m.lot.local(1, 2, 5))).selectedRpm() == 16,
                "lost upgraded storage, settings or filter");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mill_recovery", timeoutTicks = 400)
    public static void paidPlaqueRetainsTheOriginalPlotAndActiveGuide(GameTestHelper h) {
        var m = legacy(h, 2, "water");
        var level = h.getLevel();
        var p = m.owner;
        var registry = VillageCommissions.Villages.in(level);
        var town = registry.register(level, m.lot.local(1, 1, -3));
        var plot = MILL.cells(m.lot.ground().above(), m.lot.forward(), false).stream().mapToLong(c -> c.pos().asLong()).toArray();
        var village = registry.site(town);
        village.putInt("VillageXp", 75);
        Copperline.child(village, "Plots").putLongArray(p.getUUID() + "/MILL_HOUSE", plot);
        var paid = village.copy();
        m.old.data().putString("Village", town);
        m.old.data().putBoolean("Commissioned", true);
        build(h, m.old.lot(), 2, "water");
        h.assertTrue(BuildingPlaque.install(p, m.old), "missing plaque");
        var face = BlockPos.of(m.old.data().getLong(BuildingPlaque.KEY));
        var ledger = VillageCommissions.ledger(p);
        h.assertTrue(m.choose(MillUpgrade.open(p, m.old.machine()), -1), "raised guide");
        var guide = VillageProjects.upgrade(ledger, m.old.id()).copy();
        guide.putInt("LayoutVersion", 2);
        level.setBlockAndUpdate(m.old.machine(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(m.stone(), AllBlocks.MILLSTONE.getDefaultState());
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            BuildingSession.plaque(p, face);
            var fresh = CompletedBuilding.find(level, m.old.id());
            h.assertTrue(fresh.machine().equals(m.stone()) && BuildingPlaque.bound(level, face, fresh)
                && guide.equals(VillageProjects.upgrade(ledger, fresh.id())) && paid.equals(village),
                "plaque lost guide, identity, payment or plot");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            h.assertTrue(m.open().getBoolean("Active") && paid.equals(village), "paid plot conflicted on re-entry");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mill_recovery", timeoutTicks = 400)
    public static void visitorsPartialBuildsAndConflictingClaimsLeaveTheLastGoodRecord(GameTestHelper h) {
        var m = legacy(h, 2, "water");
        var level = h.getLevel();
        build(h, m.lot, 2, "water");
        var original = m.old.data().copy();
        var registry = VillageCommissions.Villages.in(level);
        var visitor = VillageBoardGameTests.viewer(level, "Visitor");
        visitor.setGameMode(GameType.SURVIVAL);
        visitor.setPos(m.owner.position());
        visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var post = m.lot.local(0, 1, 0);
        var state = level.getBlockState(post);
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            h.assertTrue(MillUpgrade.open(visitor, m.stone()).isEmpty() && original.equals(m.old.data()), "visitor rebound the site");
            m.owner.setGameMode(GameType.ADVENTURE);
            h.assertTrue(m.open().isEmpty() && original.equals(m.old.data()), "owner without build rights");
            m.owner.setGameMode(GameType.SURVIVAL);
            level.setBlockAndUpdate(post, Blocks.AIR.defaultBlockState());
            h.assertTrue(m.open().isEmpty() && m.chat.getLast().contains(post.toShortString()) && original.equals(m.old.data()),
                "partial layout lacked exact repair hint " + m.chat);
            level.setBlockAndUpdate(post, state);
            level.setBlockAndUpdate(m.old.machine(), AllBlocks.MILLSTONE.getDefaultState());
            h.assertTrue(m.open().isEmpty() && m.chat.getLast().contains("Two Millstones") && original.equals(m.old.data()),
                "ambiguous anchors accepted");
            level.setBlockAndUpdate(m.old.machine(), Blocks.AIR.defaultBlockState());
            var second = UUID.randomUUID();
            registry.establish(second, ConvertedMillGameTests.legacy(m.owner,
                WorkshopLot.of(MILL, m.lot.local(1, 0, 0), m.lot.forward()), second));
            h.assertTrue(m.open().isEmpty() && m.chat.getLast().contains("overlap") && original.equals(m.old.data())
                && !Blueprints.occupied(VillageCommissions.ledger(m.owner)), "crossed another reservation");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mill_recovery")
    public static void deferredSiteCheckNeverLoadsTheMissingMillChunk(GameTestHelper h) {
        var level = h.getLevel();
        var p = VillageBoardGameTests.viewer(level, "AbsentMill");
        p.setGameMode(GameType.SURVIVAL);
        var far = h.absolutePos(new BlockPos(8192, 1, 8192));
        var id = UUID.randomUUID();
        var record = ConvertedMillGameTests.legacy(p, WorkshopLot.of(MILL, far, Direction.NORTH), id);
        record.putInt("Stage", 2);
        record.putString("Branch", "water");
        VillageCommissions.Villages.in(level).establish(id, record);
        var saved = record.copy();
        var site = CompletedBuilding.find(level, id);
        var board = h.absolutePos(new BlockPos(10, 2, 10));
        level.setBlockAndUpdate(board, VillageBoardContent.BOARD.get().defaultBlockState());
        p.setPos(Vec3.atBottomCenterOf(board.above()));
        h.assertTrue(!level.hasChunkAt(site.machine()), "fixture chunk unexpectedly present");
        var view = select(h, new Mill(p, site, site.lot(), List.of()), board);
        h.assertTrue(view.getString("Note").contains("Load") && view.getString("Status").equals("Unknown")
            && !level.hasChunkAt(site.machine()) && saved.equals(record), "loaded or changed a distant lot");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "mill_recovery", timeoutTicks = 700)
    public static void correctedCrusherKeepsItsBranchIntoAnActiveSpecialist(GameTestHelper h) {
        var m = legacy(h, 4, "crusher");
        var level = h.getLevel();
        build(h, m.lot, 3, "automatic");
        WorkshopMillTowerGameTests.extend(h, m.lot, WorkshopPlan.of(MILL, 4, "crusher", true));
        var column = (MillingColumnEntity) level.getBlockEntity(m.lot.local(5, 11, 5));
        column.setOrder(MillingColumnEntity.GRAVEL);
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            m.owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            Copperline.inspect(m.owner, m.stone(), InteractionHand.MAIN_HAND);
            h.assertTrue(m.old.id().equals(CompletedBuilding.idOf(MillUpgrade.registered(level, m.stone())))
                && m.old.branch().equals("crusher") && m.old.stage() == 4 && m.choose(m.open(), -1), "lost crusher fork");
            WorkshopMillTowerGameTests.extend(h, m.lot, WorkshopPlan.of(MILL, 5, "crusher", true));
            var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(m.lot.local(5, 5, 5));
            washer.tank().fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            var chute = (PrecisionExtractorEntity) level.getBlockEntity(m.lot.local(5, 6, 5));
            int slot = 0;
            for (String metal : List.of("iron", "copper", "zinc"))
                chute.policy.ghosts[slot++] = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                    Copperline.id(metal + "_fines")));
            chute.changed();
        }).thenWaitUntil(() -> {
            var view = m.open();
            h.assertTrue(view.getBoolean("Ready"), view.getString("Status"));
        }).thenExecute(() -> {
            h.assertTrue(m.choose(m.open(), 21) && m.old.stage() == 5 && m.old.branch().equals("crusher")
                && column.productionOrder() == MillingColumnEntity.GRAVEL
                && WorkshopSpecialists.active(level.getBlockEntity(m.lot.local(5, 5, 5))), "stale specialist layout or branch");
        }).thenSucceed();
    }
}
