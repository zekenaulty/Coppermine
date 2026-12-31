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
}
