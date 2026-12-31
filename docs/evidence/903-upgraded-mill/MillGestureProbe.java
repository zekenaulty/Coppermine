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
public final class MillGestureProbe {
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

    private static net.minecraft.world.phys.BlockHitResult hit(Mill m) {
        return new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(m.stone()), Direction.UP, m.stone(), false);
    }

    private static void use(Mill m) {
        var p = m.owner;
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, hit(m));
    }

    private static void gesture(GameTestHelper h, String mode) {
        var m = legacy(h, 2, "water");
        var p = m.owner;
        var level = h.getLevel();
        build(h, m.lot, 2, "water");
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.ENGINEERING);
        var hand = InteractionHand.MAIN_HAND;
        p.setItemInHand(hand, tool);
        p.setShiftKeyDown(true);
        var before = m.old.data().copy();
        var stone = level.getBlockEntity(m.stone());
        h.startSequence().thenWaitUntil(() -> m.ready(h)).thenExecute(() -> {
            h.assertTrue(MillUpgrade.registered(level, m.stone()).isEmpty() && stone != null
                && OmniTool.has(tool, OmniTool.Function.ENGINEERING) && OmniTool.mode(tool) == OmniTool.Mode.SMART, "setup");
            if (mode.equals("companion")) {
                var golem = CompanionContent.TYPE.get().create(level);
                golem.moveTo(m.lot.local(0, 1, -1), 0, 0);
                golem.deploy(p, new ItemStack(CompanionContent.COMPANION.get()));
                h.assertTrue(golem.workshop().fit(OmniToolGameTests.fresh(), false) == 1 && level.addFreshEntity(golem), "go fit");
                CompanionRecovery.deployed(level, golem);
                golem.mobInteract(p, hand);
                h.assertTrue(CompanionWork.selected(p) == golem, "selection");
                use(m);
                h.assertTrue(CompanionWork.selected(p) == golem && golem.work() == null
                    && before.equals(m.old.data()) && stone == level.getBlockEntity(m.stone()), "companion override " + m.chat);
            } else if (mode.equals("smart")) {
                use(m);
                h.assertTrue(m.old.id().equals(CompletedBuilding.idOf(MillUpgrade.registered(level, m.stone())))
                    && m.old.data().getInt("LayoutVersion") == 2 && stone == level.getBlockEntity(m.stone())
                    && m.chat.stream().anyMatch(s -> s.contains("gravel trial")), "real Shift-use did not inspect " + m.chat);
            } else {
                if (mode.equals("wrench")) tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.WRENCH);
                else OmniWrench.setCtrl(p, true);
                try {
                    var event = net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(p, hand, m.stone(), hit(m));
                    h.assertTrue(!event.isCanceled() && before.equals(m.old.data()) && stone == level.getBlockEntity(m.stone()),
                        mode + " override consumed as recovery");
                    use(m);
                    h.assertTrue(before.equals(m.old.data()) && level.isEmptyBlock(m.stone()), mode + " did not retain pickup");
                } finally {
                    OmniWrench.setCtrl(p, false);
                }
            }
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mill_gesture", timeoutTicks = 400)
    public static void firstSmart(GameTestHelper h) { gesture(h, "smart"); }
    @GameTest(template = "works_lot", batch = "mill_gesture", timeoutTicks = 400)
    public static void selectedCompanion(GameTestHelper h) { gesture(h, "companion"); }
    @GameTest(template = "works_lot", batch = "mill_gesture", timeoutTicks = 400)
    public static void explicitWrench(GameTestHelper h) { gesture(h, "wrench"); }
    @GameTest(template = "works_lot", batch = "mill_gesture", timeoutTicks = 400)
    public static void ctrlOverride(GameTestHelper h) { gesture(h, "ctrl"); }
}
