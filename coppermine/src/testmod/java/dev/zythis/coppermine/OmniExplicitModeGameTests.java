package dev.zythis.coppermine;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #400: the explicit Omni-Tool modes beside Smart. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniExplicitModeGameTests {
    /** A player holding a fresh Omni-Tool switched to {@code mode} through the real selector packet. */
    private static ServerPlayer holding(GameTestHelper h, OmniTool.Mode mode) {
        var p = OmniToolGameTests.smith(h);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        if (mode != OmniTool.Mode.SMART)
            h.assertTrue(OmniActionPayload.select(OmniTool.id(tool), mode).apply(p), "selecting " + mode + " failed");
        h.assertTrue(OmniTool.mode(p.getMainHandItem()) == mode, "the tool is not in " + mode);
        return p;
    }

    private static InteractionResult use(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face, boolean crouch) {
        p.setShiftKeyDown(crouch);
        var at = h.absolutePos(local);
        return p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(at).relative(face, .5), face, at, false));
    }

    /** A use aimed at one of the face's nine regions as the player sees it (#400). */
    private static InteractionResult use(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face, WrenchTurn.Region region) {
        p.setShiftKeyDown(false);
        var at = h.absolutePos(local);
        return p.gameMode.useItemOn(p, h.getLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(WrenchTurn.Basis.of(face, p.getDirection()).aim(at, region), face, at, false));
    }

    private static BlockState place(GameTestHelper h, BlockPos local, BlockState state) {
        h.setBlock(local, state);
        h.setBlock(local.above(), Blocks.AIR);
        return state;
    }

    private static BlockState at(GameTestHelper h, BlockPos local) { return h.getBlockState(local); }

    private static BlockState log(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    /** #400: explicit Wrench turns logs, intact or stripped, and never strips them, even when nothing turns. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void explicitWrenchTurnsLogsButNeverStripsThem(GameTestHelper h) {
        var p = holding(h, OmniTool.Mode.WRENCH);
        var tool = p.getMainHandItem();
        h.assertTrue(!tool.canPerformAction(ItemAbilities.AXE_STRIP) && !tool.canPerformAction(ItemAbilities.SHOVEL_FLATTEN),
            "explicit Wrench offers stripping or pathing to other mods");
        var spot = new BlockPos(2, 2, 2);
        for (var block : List.of(Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG)) {
            // Upright: the top face's centre turns it about the vertical, which changes nothing, so it says so and leaves it alone.
            place(h, spot, log(block, Direction.Axis.Y));
            var r = use(p, h, spot, Direction.UP, false);
            h.assertTrue(!r.consumesAction() || r == InteractionResult.FAIL, "an upright " + block + " in Wrench returned " + r);
            h.assertTrue(at(h, spot).equals(log(block, Direction.Axis.Y)), "Wrench changed an upright " + block + ": " + at(h, spot));
            // The centre of a side turns it clockwise about that face, so it lies down across the face, bark and all.
            use(p, h, spot, Direction.NORTH, false);
            h.assertTrue(at(h, spot).equals(log(block, Direction.Axis.X)), "Wrench did not lay an upright " + block + " down: " + at(h, spot));
            // Crouched: steps through the axes, keeping the bark as it was.
            place(h, spot, log(block, Direction.Axis.Y));
            use(p, h, spot, Direction.NORTH, true);
            h.assertTrue(at(h, spot).is(block) && at(h, spot).getValue(BlockStateProperties.AXIS) != Direction.Axis.Y,
                "crouched Wrench did not turn an upright " + block + " or stripped it: " + at(h, spot));
            // Lying: a plain use turns it a quarter, still unstripped.
            place(h, spot, log(block, Direction.Axis.X));
            use(p, h, spot, Direction.UP, false);
            h.assertTrue(at(h, spot).equals(log(block, Direction.Axis.Z)), "Wrench did not turn a lying " + block + ": " + at(h, spot));
        }
        // A furnace turns rather than opens: the left third of its front swings it away to the left.
        var furnace = new BlockPos(4, 2, 2);
        place(h, furnace, Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        use(p, h, furnace, Direction.NORTH, WrenchTurn.Region.LEFT);
        h.assertTrue(at(h, furnace).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST
            && p.containerMenu == p.inventoryMenu, "Wrench opened the furnace or did not turn it: " + at(h, furnace));
        h.succeed();
    }

    /** #400: each explicit mode does its own job and nothing else; Smart neither paths nor strips. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void eachExplicitModeDoesOnlyItsOwnJob(GameTestHelper h) {
        var logSpot = new BlockPos(2, 2, 2);
        var grassSpot = new BlockPos(4, 2, 2);
        record Expect(OmniTool.Mode mode, boolean strips, boolean paths) {}
        for (var expect : List.of(new Expect(OmniTool.Mode.MINE, false, false), new Expect(OmniTool.Mode.STRIP, true, false),
                new Expect(OmniTool.Mode.PATH, false, true), new Expect(OmniTool.Mode.LINK, false, false),
                new Expect(OmniTool.Mode.SMART, false, false))) {
            var p = holding(h, expect.mode());
            place(h, logSpot, log(Blocks.OAK_LOG, Direction.Axis.Y));
            place(h, grassSpot, Blocks.GRASS_BLOCK.defaultBlockState());
            use(p, h, logSpot, Direction.UP, false);
            use(p, h, grassSpot, Direction.UP, false);
            h.assertTrue(at(h, logSpot).is(expect.strips() ? Blocks.STRIPPED_OAK_LOG : Blocks.OAK_LOG),
                expect.mode() + (expect.strips() ? " did not strip" : " stripped") + " a log: " + at(h, logSpot));
            h.assertTrue(at(h, grassSpot).is(expect.paths() ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK),
                expect.mode() + (expect.paths() ? " did not make" : " made") + " a path: " + at(h, grassSpot));
            var tool = p.getMainHandItem();
            h.assertTrue(tool.canPerformAction(ItemAbilities.AXE_STRIP) == expect.strips()
                && tool.canPerformAction(ItemAbilities.SHOVEL_FLATTEN) == expect.paths(),
                expect.mode() + " offers the wrong right-click actions to other mods");
        }
        h.succeed();
    }

    /**
     * #400: Smart leaves grass and a pumpkin whole and costs no wear or experience for it, while it still puts out a
     * campfire. Path and Shear do those jobs on the same blocks.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void smartLeavesGrassAndPumpkinsToPathAndShear(GameTestHelper h) {
        var grassSpot = new BlockPos(2, 2, 2);
        var pumpkinSpot = new BlockPos(4, 2, 2);
        var campfireSpot = new BlockPos(2, 2, 4);
        for (var mode : List.of(OmniTool.Mode.SMART, OmniTool.Mode.PATH, OmniTool.Mode.SHEAR)) {
            var p = OmniToolGameTests.smith(h);
            var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.SHEARING);
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            if (mode != OmniTool.Mode.SMART)
                h.assertTrue(OmniActionPayload.select(OmniTool.id(tool), mode).apply(p), "selecting " + mode + " failed");
            place(h, grassSpot, Blocks.GRASS_BLOCK.defaultBlockState());
            place(h, pumpkinSpot, Blocks.PUMPKIN.defaultBlockState());
            place(h, campfireSpot, Blocks.CAMPFIRE.defaultBlockState());
            var grass = use(p, h, grassSpot, Direction.UP, false);
            var pumpkin = use(p, h, pumpkinSpot, Direction.NORTH, false);
            var held = p.getMainHandItem();
            var xp = OmniTool.experience(held);
            boolean paths = mode == OmniTool.Mode.PATH, carves = mode == OmniTool.Mode.SHEAR;
            h.assertTrue(at(h, grassSpot).is(paths ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK),
                mode + (paths ? " did not make" : " made") + " a path: " + at(h, grassSpot));
            h.assertTrue(at(h, pumpkinSpot).is(carves ? Blocks.CARVED_PUMPKIN : Blocks.PUMPKIN),
                mode + (carves ? " did not carve" : " carved") + " a pumpkin: " + at(h, pumpkinSpot));
            h.assertTrue(held.canPerformAction(ItemAbilities.SHOVEL_FLATTEN) == paths
                && held.canPerformAction(ItemAbilities.SHEARS_CARVE) == carves,
                mode + " offers paths or carving to other mods wrongly");
            if (mode == OmniTool.Mode.SMART) {
                h.assertTrue(!grass.consumesAction() && !pumpkin.consumesAction(),
                    "Smart claimed a click it did nothing with: grass " + grass + ", pumpkin " + pumpkin);
                h.assertTrue(held.getDamageValue() == 0 && xp.get(OmniTool.Function.DIGGING) == 0 && xp.get(OmniTool.Function.SHEARING) == 0,
                    "Smart wore the tool or taught it for leaving grass and a pumpkin alone: wear " + held.getDamageValue() + ", " + xp);
                h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(h.absolutePos(pumpkinSpot)).inflate(2)).isEmpty(), "Smart dropped pumpkin seeds");
            } else {
                h.assertTrue(held.getDamageValue() > 0, mode + " did its job without wear");
            }
            // Putting out a campfire stays in Smart, beside Path.
            use(p, h, campfireSpot, Direction.UP, false);
            boolean douses = mode != OmniTool.Mode.SHEAR;
            h.assertTrue(at(h, campfireSpot).getValue(BlockStateProperties.LIT) != douses,
                mode + (douses ? " did not put out" : " put out") + " a campfire");
            h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(h.absolutePos(pumpkinSpot)).inflate(2)).forEach(net.minecraft.world.entity.Entity::discard);
        }
        h.succeed();
    }

    /** #400: modes the tool lacks are refused; each tool keeps its mode through saves; every saved name loads as itself. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void modesNeedTheirFittingsAndSurviveSaves(GameTestHelper h) {
        var p = OmniToolGameTests.smith(h);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var id = OmniTool.id(tool);
        var offered = Arrays.stream(OmniTool.Mode.values()).filter(m -> OmniTool.modeAvailable(tool, m)).toList();
        h.assertTrue(offered.equals(List.of(OmniTool.Mode.SMART, OmniTool.Mode.MINE, OmniTool.Mode.STRIP, OmniTool.Mode.PATH,
            OmniTool.Mode.WRENCH, OmniTool.Mode.LINK)), "a fresh tool offers " + offered);
        h.assertTrue(!OmniActionPayload.select(id, OmniTool.Mode.TILL).apply(p) && !OmniActionPayload.select(id, OmniTool.Mode.SHEAR).apply(p)
            && OmniTool.mode(tool) == OmniTool.Mode.SMART, "Till or Shear was selected without its fitting");

        h.assertTrue(OmniActionPayload.select(id, OmniTool.Mode.WRENCH).apply(p), "selecting Wrench failed");
        var nbt = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var loaded = ItemStack.CODEC.parse(nbt, ItemStack.CODEC.encodeStart(nbt, tool).getOrThrow()).getOrThrow();
        h.assertTrue(OmniTool.mode(loaded) == OmniTool.Mode.WRENCH && OmniToolAppearance.parts(loaded).getLast().equals("mode_wrench"),
            "a saved Wrench tool came back as " + OmniTool.mode(loaded) + " with " + OmniToolAppearance.parts(loaded));
        var other = OmniToolGameTests.fresh();
        h.assertTrue(OmniTool.mode(other) == OmniTool.Mode.SMART, "a second tool shares the first tool's mode");
        h.assertTrue(OmniActionPayload.select(id, OmniTool.Mode.MINE).apply(p)
            && OmniToolAppearance.parts(tool).equals(OmniToolAppearance.parts(other)), "Mine fits a head the hammer does not show");
        h.assertTrue(OmniActionPayload.select(id, OmniTool.Mode.SMART).apply(p) && !tool.has(ToolmakingContent.OMNI_MODE.get()),
            "returning to Smart left a saved mode on the tool");

        for (var mode : OmniTool.Mode.values()) {
            var parsed = OmniTool.Mode.CODEC.parse(NbtOps.INSTANCE, StringTag.valueOf(mode.getSerializedName())).getOrThrow();
            h.assertTrue(parsed == mode, "saved mode " + mode.getSerializedName() + " loaded as " + parsed);
        }
        h.assertTrue(OmniTool.Mode.CODEC.parse(NbtOps.INSTANCE, StringTag.valueOf("laser")).getOrThrow() == OmniTool.Mode.SMART,
            "an unknown saved mode did not load as Smart");
        h.succeed();
    }

    /** A player with a menu-capable connection, holding an Omni-Tool with Engineering in {@code mode}. */
    private static ServerPlayer engineer(GameTestHelper h, OmniTool.Mode mode) {
        var p = OmniToolGameTests.smith(h);
        OmniInteractionGameTests.localConnection(p);
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.ENGINEERING);
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        if (mode != OmniTool.Mode.SMART)
            h.assertTrue(OmniActionPayload.select(OmniTool.id(tool), mode).apply(p), "selecting " + mode + " failed");
        return p;
    }

    /**
     * #400 owner decision: the same log, copper and Create machine across Smart, Strip, Wrench and Ctrl. Smart lets the
     * machine's own right-click go first and never strips; Wrench and Ctrl turn ahead of the menu; Strip strips.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void smartKeepsBarkAndMenusWhileWrenchAndCtrlTurnAndStripStrips(GameTestHelper h) {
        var spot = new BlockPos(2, 2, 2);
        var postbox = createBlock("white_postbox");
        BlockState box = postbox.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);

        // Smart: the log turns with its bark on, copper keeps its patina and wax, and the right-click stays free.
        var smart = engineer(h, OmniTool.Mode.SMART);
        place(h, spot, log(Blocks.OAK_LOG, Direction.Axis.X));
        use(smart, h, spot, Direction.UP, false);
        h.assertTrue(at(h, spot).equals(log(Blocks.OAK_LOG, Direction.Axis.Z)), "Smart stripped or did not turn a lying log: " + at(h, spot));
        place(h, spot, log(Blocks.OAK_LOG, Direction.Axis.Y));
        use(smart, h, spot, Direction.UP, true);
        h.assertTrue(at(h, spot).is(Blocks.OAK_LOG) && at(h, spot).getValue(BlockStateProperties.AXIS) != Direction.Axis.Y,
            "crouched Smart stripped or did not lay down an upright log: " + at(h, spot));
        for (var copper : List.of(Blocks.WEATHERED_COPPER, Blocks.WAXED_COPPER_BLOCK)) {
            place(h, spot, copper.defaultBlockState());
            var r = use(smart, h, spot, Direction.UP, false);
            h.assertTrue(at(h, spot).is(copper) && !r.consumesAction(), "Smart changed " + copper + " or kept the right-click: " + r);
        }
        // Smart: the Postbox opens and keeps its facing; crouched, it comes apart into the inventory.
        place(h, spot, box);
        use(smart, h, spot, Direction.UP, false);
        // Opening sets the Postbox's own open flag, so compare the facing, not the whole state.
        h.assertTrue(at(h, spot).is(postbox) && at(h, spot).getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.NORTH
            && smart.containerMenu != smart.inventoryMenu, "Smart turned the Postbox or did not open it: " + at(h, spot));
        smart.closeContainer();
        use(smart, h, spot, Direction.UP, true);
        h.assertTrue(at(h, spot).isAir() && smart.getInventory().countItem(postbox.asItem()) == 1,
            "crouched Smart did not pick the Postbox up: " + at(h, spot));
        // Smart: a Create machine with nothing of its own to do still turns once Engineering is fitted.
        var shaft = createBlock("shaft");
        place(h, spot, shaft.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        use(smart, h, spot, Direction.NORTH, false);
        h.assertTrue(at(h, spot).is(shaft) && at(h, spot).getValue(BlockStateProperties.AXIS) != Direction.Axis.Y,
            "Smart did not turn a shaft: " + at(h, spot));

        // Strip strips the log and scrapes and unwaxes the copper.
        var strip = engineer(h, OmniTool.Mode.STRIP);
        place(h, spot, log(Blocks.OAK_LOG, Direction.Axis.X));
        use(strip, h, spot, Direction.UP, false);
        h.assertTrue(at(h, spot).is(Blocks.STRIPPED_OAK_LOG), "Strip did not strip the log: " + at(h, spot));
        place(h, spot, Blocks.WEATHERED_COPPER.defaultBlockState());
        use(strip, h, spot, Direction.UP, false);
        h.assertTrue(at(h, spot).is(Blocks.EXPOSED_COPPER), "Strip did not scrape copper: " + at(h, spot));
        place(h, spot, Blocks.WAXED_COPPER_BLOCK.defaultBlockState());
        use(strip, h, spot, Direction.UP, false);
        h.assertTrue(at(h, spot).is(Blocks.COPPER_BLOCK), "Strip did not remove wax: " + at(h, spot));

        // Wrench, and Ctrl in Smart, turn the log with its bark on and the Postbox without opening it.
        var wrench = engineer(h, OmniTool.Mode.WRENCH);
        var ctrl = engineer(h, OmniTool.Mode.SMART);
        OmniWrench.setCtrl(ctrl, true);
        try {
            for (var p : List.of(wrench, ctrl)) {
                String who = p == ctrl ? "Ctrl in Smart" : "Wrench";
                place(h, spot, log(Blocks.OAK_LOG, Direction.Axis.X));
                use(p, h, spot, Direction.UP, false);
                h.assertTrue(at(h, spot).equals(log(Blocks.OAK_LOG, Direction.Axis.Z)), who + " stripped or did not turn the log: " + at(h, spot));
                place(h, spot, box);
                use(p, h, spot, Direction.UP, false);
                h.assertTrue(at(h, spot).is(postbox) && at(h, spot).getValue(BlockStateProperties.HORIZONTAL_FACING) != Direction.NORTH
                    && p.containerMenu == p.inventoryMenu, who + " opened the Postbox or did not turn it: " + at(h, spot));
            }
        } finally {
            OmniWrench.setCtrl(ctrl, false);
        }
        h.succeed();
    }

    private static Block createBlock(String name) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", name));
    }
}
