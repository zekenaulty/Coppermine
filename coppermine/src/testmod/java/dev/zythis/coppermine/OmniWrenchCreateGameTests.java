package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.zythis.coppermine.WrenchTurn.Basis;
import dev.zythis.coppermine.WrenchTurn.Outcome;
import dev.zythis.coppermine.WrenchTurn.Region;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #400: Create machines under the Omni-Tool's wrench. A machine that leaves its wrench to Create's default turns by region
 * like any other block, menu or not; one with wrench behaviour of its own keeps it, and the preview foresees what it does;
 * crouching takes a machine apart into the Work Belt.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniWrenchCreateGameTests {
    private static final BlockPos SPOT = new BlockPos(2, 2, 2);

    /** A player with a menu-capable connection, standing up in explicit Wrench mode with Engineering fitted. */
    private static ServerPlayer engineer(GameTestHelper h) {
        var p = OmniToolGameTests.smith(h);
        OmniInteractionGameTests.localConnection(p);
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.ENGINEERING);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        h.assertTrue(OmniActionPayload.select(OmniTool.id(tool), OmniTool.Mode.WRENCH).apply(p), "selecting Wrench failed");
        p.setShiftKeyDown(false);
        p.setYRot(Direction.SOUTH.toYRot());
        return p;
    }

    private static InteractionResult click(ServerPlayer p, GameTestHelper h, Direction face, Region region, boolean crouch) {
        p.setShiftKeyDown(crouch);
        var at = h.absolutePos(SPOT);
        var hit = Basis.of(face, p.getDirection()).aim(at, region);
        var r = p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, at, false));
        p.setShiftKeyDown(false);
        return r;
    }

    private static BlockState put(GameTestHelper h, BlockState state) {
        h.setBlock(SPOT, state);
        return h.getBlockState(SPOT);
    }

    private static BlockState facing(Block block, Direction d) {
        var s = block.defaultBlockState();
        return s.hasProperty(BlockStateProperties.FACING) ? s.setValue(BlockStateProperties.FACING, d)
            : s.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
    }

    /**
     * Fans, presses, gearboxes and Golem Docks leave their wrench to Create's default, so every region of a side and the top
     * places exactly the plan the preview draws, through Create's own block swap: the block entity stays.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void plainCreateMachinesTurnTheWayTheirRegionAsks(GameTestHelper h) {
        var p = engineer(h);
        var at = h.absolutePos(SPOT);
        var machines = new BlockState[]{facing(AllBlocks.ENCASED_FAN.get(), Direction.NORTH), facing(AllBlocks.MECHANICAL_PRESS.get(), Direction.NORTH),
            AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y),
            facing(ArtisanGolemContent.BLOCK.get(), Direction.NORTH)};
        int turned = 0, refused = 0;
        for (var machine : machines) {
            h.assertTrue(OmniWrench.regional(machine), machine + " should take the region turn");
            for (var face : new Direction[]{Direction.NORTH, Direction.UP})
                for (var region : Region.values()) {
                    var from = put(h, machine);
                    var plan = WrenchTurn.plan(from, h.getLevel(), at, face, Basis.of(face, p.getDirection()).aim(at, region), p.getDirection());
                    var expected = plan.outcome() == Outcome.TURNED ? Block.updateFromNeighbourShapes(plan.result(), h.getLevel(), at) : from;
                    var r = click(p, h, face, region, false);
                    h.assertTrue(h.getBlockState(SPOT).equals(expected) && r.consumesAction() == (plan.outcome() == Outcome.TURNED),
                        region + " on the " + face + " face of " + from + " planned " + plan.outcome() + " " + expected
                            + " but placed " + h.getBlockState(SPOT) + " (" + r + ")");
                    h.assertTrue(h.getLevel().getBlockEntity(at) != null, region + " on " + from + " lost its block entity");
                    h.assertTrue(p.containerMenu == p.inventoryMenu, region + " on " + from + " opened a menu instead of turning");
                    if (plan.outcome() == Outcome.TURNED) turned++; else refused++;
                }
        }
        h.assertTrue(turned > 20 && refused > 5, "too few turns (" + turned + ") or refusals (" + refused + ") to cover both");
        h.succeed();
    }

    /** A Golem Dock turns from its side with its tool still fitted, and never opens its menu in Wrench mode. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aDockTurnsWithItsToolInPlace(GameTestHelper h) {
        var p = engineer(h);
        var at = h.absolutePos(SPOT);
        put(h, facing(ArtisanGolemContent.BLOCK.get(), Direction.NORTH));
        ((ArtisanGolemEntity) h.getLevel().getBlockEntity(at)).tool.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
        click(p, h, Direction.NORTH, Region.LEFT, false);
        h.assertTrue(h.getBlockState(SPOT).getValue(AbstractMechanicalGolemBlock.FACING) == Direction.EAST && p.containerMenu == p.inventoryMenu,
            "the left of the dock's north face should swing it to face east without its menu: " + h.getBlockState(SPOT));
        h.assertTrue(h.getLevel().getBlockEntity(at) instanceof ArtisanGolemEntity dock && dock.tool.getStackInSlot(0).is(Items.IRON_AXE),
            "turning the dock lost its fitted tool");
        h.succeed();
    }

    /**
     * A pump and a Compound Gearbox rotate their own way and a shaft takes brackets off first, so they keep Create's wrench
     * wherever the face is clicked. For the first two the preview foresees the result exactly; the shaft's is Create's own.
     */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void machinesWithTheirOwnWrenchKeepItAndThePreviewForeseesIt(GameTestHelper h) {
        var p = engineer(h);
        var at = h.absolutePos(SPOT);
        var machines = new BlockState[]{facing(AllBlocks.MECHANICAL_PUMP.get(), Direction.NORTH),
            facing(CompoundGearboxContent.TIERS.getFirst().get(), Direction.NORTH)};
        for (var machine : machines) {
            h.assertTrue(!OmniWrench.regional(machine), machine + " should keep Create's own wrench");
            for (var face : new Direction[]{Direction.NORTH, Direction.EAST, Direction.UP})
                for (var region : new Region[]{Region.CENTER, Region.LOWER_LEFT, Region.TOP}) {
                    var from = put(h, machine);
                    var foreseen = OmniWrench.nativeResult(from, h.getLevel(), at, face);
                    h.assertTrue(foreseen != null && !foreseen.equals(from), "no foreseen turn for the " + face + " face of " + from);
                    click(p, h, face, region, false);
                    h.assertTrue(h.getBlockState(SPOT).equals(foreseen),
                        region + " on the " + face + " face of " + from + " placed " + h.getBlockState(SPOT) + ", foreseen " + foreseen);
                }
        }
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        h.assertTrue(!OmniWrench.regional(shaft) && OmniWrench.nativeResult(shaft, h.getLevel(), at, Direction.NORTH) == null,
            "a shaft's bracket-aware wrench can't be foreseen and should be left to Create");
        for (var region : new Region[]{Region.CENTER, Region.LOWER_LEFT}) {
            var from = put(h, shaft);
            var native_ = ((IWrenchable) shaft.getBlock()).getRotatedBlockState(from, Direction.NORTH);
            click(p, h, Direction.NORTH, region, false);
            h.assertTrue(h.getBlockState(SPOT).is(shaft.getBlock())
                    && h.getBlockState(SPOT).getValue(BlockStateProperties.AXIS) == native_.getValue(BlockStateProperties.AXIS),
                region + " turned the shaft to " + h.getBlockState(SPOT) + " rather than Create's " + native_);
        }
        h.succeed();
    }

    /**
     * Crouched in Wrench mode, a machine comes apart into the Work Belt where it fits, even a millstone that Smart would
     * inspect for its commission; with no belt it lands in the inventory as before.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void crouchWrenchingPacksTheMachineIntoTheWorkBelt(GameTestHelper h) {
        var p = engineer(h);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, belt);
        var millstone = AllBlocks.MILLSTONE.getDefaultState();
        put(h, millstone);
        click(p, h, Direction.UP, Region.CENTER, true);
        var stock = BeltContent.storage(BeltContent.read(p.getOffhandItem()), p.registryAccess());
        h.assertTrue(h.getBlockState(SPOT).isAir() && stock.typeCount(millstone.getBlock().asItem()) == 1
                && p.getInventory().countItem(millstone.getBlock().asItem()) == 0,
            "the millstone should be in the belt, not the inventory: block " + h.getBlockState(SPOT) + ", belt "
                + stock.typeCount(millstone.getBlock().asItem()) + ", inventory " + p.getInventory().countItem(millstone.getBlock().asItem()));

        var beltless = engineer(h);
        put(h, millstone);
        click(beltless, h, Direction.UP, Region.CENTER, true);
        h.assertTrue(h.getBlockState(SPOT).isAir() && beltless.getInventory().countItem(millstone.getBlock().asItem()) == 1,
            "with no belt the millstone should land in the inventory");

        // Smart keeps the commission inspection on a crouched millstone.
        var smart = OmniToolGameTests.smith(h);
        OmniInteractionGameTests.localConnection(smart);
        smart.setItemInHand(InteractionHand.MAIN_HAND, OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.ENGINEERING));
        put(h, millstone);
        click(smart, h, Direction.UP, Region.CENTER, true);
        h.assertTrue(h.getBlockState(SPOT).is(millstone.getBlock()) && smart.getInventory().countItem(millstone.getBlock().asItem()) == 0,
            "crouched Smart should inspect the millstone, not take it apart");
        h.succeed();
    }
}
