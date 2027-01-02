package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.WashOrderGameTests.Line;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashAccessGameTests {
    /** Candidate standing and ladder positions only. A direct outline hit is necessary for service. */
    @GameTest(template = "works_lot", batch = "wash_access", timeoutTicks = 240)
    public static void sightlinesOnTheFittedTower(GameTestHelper h) {
        var line = new Line(h, 5, Direction.EAST);
        var level = h.getLevel();
        var lot = line.lot;
        WashTowerGameTests.rack(line, 1, 7);
        WashTowerGameTests.rack(line, 2, 6);
        line.preset("mixed_piles");
        var player = VillageBoardGameTests.viewer(level, "WashSurvey");
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        h.startSequence().thenIdle(80).thenExecute(() -> {
            line.safe();
            h.assertTrue(line.plan.ready(level, lot), line.plan.issue(level, lot));
            var need = new LinkedHashMap<String, BlockPos>();
            for (var target : line.plan.routes().jobs().installed(level, lot, 5).getFirst().targets())
                need.put(target.key(), target.pos());
            need.put("plate", lot.local(1, 1, 2));
            need.put("fan", lot.local(3, 1, 2));
            need.put("water", lot.local(1, 5, 6));
            need.put("mill", lot.local(0, 5, 6));
            need.put("kiln", lot.local(1, 3, 6));
            need.put("exchanger", lot.local(1, 2, 6));
            need.put("heat drive", lot.local(0, 2, 6));
            for (var cell : line.plan.plan().oriented(lot.forward())) {
                if (cell.sample().is(Blocks.BARREL)) need.put(cell.instruction() + cell.offset().toShortString(), lot.ground().offset(cell.offset()));
            }
            need.put("recovery", lot.local(2, 5, 6));
            need.put("tails", lot.local(1, 5, 7));
            for (int y = 1; y <= 7; y++) for (int r = -2; r <= 6; r++) for (int d = 0; d <= 8; d++) {
                var feet = lot.local(r, y, d);
                var byLadder = level.getBlockState(feet).is(Blocks.LADDER);
                boolean onBarrel = feet.equals(lot.local(1, 5, 5));
                if (!byLadder && (y != 1 && !onBarrel
                        || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP))) continue;
                player.setPos(Vec3.atBottomCenterOf(feet));
                if (!level.noCollision(player) || !level.getFluidState(feet).isEmpty()) continue;
                for (var iter = need.entrySet().iterator(); iter.hasNext();) {
                    var next = iter.next();
                    if (onBarrel && !next.getKey().equals("water")) continue;
                    var target = next.getValue();
                    if (!player.canInteractWithBlock(target, 0)) continue;
                    boolean fill = next.getKey().equals("water") || next.getKey().equals("exchanger");
                    var point = Vec3.atCenterOf(target);
                    if (fill) point = point.relative(lot.forward().getOpposite(), .49);
                    var hit = level.clip(new ClipContext(player.getEyePosition(), point,
                        ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                    if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target)) continue;
                    if (fill) {
                        if (hit.getDirection() != lot.forward().getOpposite()) continue;
                        var hand = InteractionHand.MAIN_HAND;
                        var bucket = next.getKey().equals("water") ? Items.WATER_BUCKET : Items.LAVA_BUCKET;
                        player.setItemInHand(hand, new ItemStack(bucket));
                        player.gameMode.useItemOn(player, level, player.getMainHandItem(), hand, hit);
                        h.assertTrue(player.getMainHandItem().is(Items.BUCKET)
                            && ((FanModuleEntity) level.getBlockEntity(target)).mediumReady(), "bucket failed " + next.getKey());
                    }
                    LogUtils.getLogger().info("WASH971 access {} at {}/{}/{}", next.getKey(), r, y, d);
                    iter.remove();
                }
            }
            h.assertTrue(need.isEmpty(), "no sightline " + need.keySet());
        }).thenSucceed();
    }
}
