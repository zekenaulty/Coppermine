package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.zythis.coppermine.StationExplorer.*;
import dev.zythis.coppermine.StationExplorerEdit.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationExplorerEditGameTests {
    private static final Direction EAST = Direction.EAST;

    // GameTest rooms can start on different ticks. Fixed relative delays alone can still
    // put unrelated tests on the same four-scan server budget. Wait only before making
    // proposals, then run the entire case once, including competing writes, in one tick.
    private static int lastEditTick = Integer.MIN_VALUE;

    private static void onEditTick(GameTestHelper h, int delay, Runnable edits) {
        h.startSequence().thenIdle(delay).thenWaitUntil(() -> {
            int tick = h.getLevel().getServer().getTickCount();
            h.assertTrue(tick != lastEditTick, "waiting for a separate Explorer edit tick");
            lastEditTick = tick;
        }).thenExecute(edits).thenSucceed();
    }

    private static final class Rig {
        final ProjectTableGameTests.Bench bench;
        final ServerPlayer player;
        final ProjectTableMenu menu;
        final CopperlineConduitEntity pipe;
        final ConduitPort item, fluid;
        final BlockPos barrel;

        Rig(GameTestHelper h) {
            bench = new ProjectTableGameTests.Bench(h);
            player = bench.p;
            var level = h.getLevel();
            var pos = bench.at.east();
            barrel = pos.east();
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pos.south(), AllBlocks.FLUID_TANK.getDefaultState());
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            pipe = (CopperlineConduitEntity)level.getBlockEntity(pos);
            pipe.port(ConduitDomain.ITEM, Direction.WEST).extract = true;
            pipe.port(ConduitDomain.ITEM, EAST).insert = true;
            item = pipe.rule(ConduitDomain.ITEM, EAST, Direction.UP, 3);
            item.insert = item.extract = true;
            item.insertFilter.items[0] = ProjectTableGameTests.marked(Items.WHEAT, "seed", 12);
            item.insertFilter.limit = true;
            item.priority = 7;
            item.speed = 3;
            fluid = pipe.port(ConduitDomain.FLUID, Direction.SOUTH);
            fluid.extract = true;
            pipe.portsChanged();
            level.setBlockAndUpdate(pos, block.computeArms(level, pos, pipe.getBlockState()));
            menu = sides(player);
        }

        ProjectTableMenu sides(ServerPlayer who) {
            var m = bench.open(who);
            bench.h.assertTrue(m.clickMenuButton(who, ProjectTableMenu.SIDES), "could not enter Item sides");
            return m;
        }

        Snapshot read() { return read(player, menu); }
        Snapshot read(ServerPlayer who, ProjectTableMenu m) {
            return m.explorer.edits.open(who, m, new Request(m.containerId, 1, m.front(), EAST), pos -> true);
        }

        Apply change(Snapshot snapshot, boolean liquid) {
            return change(snapshot, liquid, 11);
        }

        Apply change(Snapshot snapshot, boolean liquid, int channel) {
            var node = snapshot.scene().at(BlockPos.ZERO.east());
            int n = snapshot.scene().nodes().indexOf(node);
            for (int i = 0; i < node.rules().size(); i++) {
                var rule = node.rules().get(i);
                if (liquid ? rule.domain() == ConduitDomain.FLUID
                        : rule.domain() == ConduitDomain.ITEM && rule.target() == Direction.UP && rule.number() == 3) {
                    bench.h.assertTrue(snapshot.canEdit(n, i), "permitted rule not editable");
                    return new Apply(snapshot.request().menuId(), snapshot.view(), n, i, liquid, channel);
                }
            }
            throw new AssertionError("missing active rule " + node);
        }

        Verdict submit(Apply a) { return menu.explorer.edits.apply(player, menu, a, pos -> true); }
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void twoViewersChangeOneChannelAndRefreshWithoutResettingOtherSettings(GameTestHelper h) {
        onEditTick(h, 0, () -> {
            var rig = new Rig(h);
            var other = rig.bench.viewer("Viewer");
            var second = rig.sides(other);
            var a = rig.change(rig.read(), false, 11);
            var b = rig.change(rig.read(other, second), false, 6);
            var registries = h.getLevel().registryAccess();
            var expected = rig.item.save(registries);
            expected.putByte("InsertChannel", (byte)11);
            rig.item.cursor = 42;
            h.assertTrue(a.channel() != b.channel() && a.node() == b.node() && a.rule() == b.rule(),
                    "expected different proposals for the same rule");
            h.assertTrue(a.view() != b.view() && a.view() == rig.read().view(), "view shared or invalidated by traffic");

            var first = rig.submit(a);
            var replay = rig.submit(a);
            var competing = second.explorer.edits.apply(other, second, b, pos -> true);
            var saved = rig.item.save(registries);
            String outcome = "first " + a.channel() + "=" + first + ", replay=" + replay + ", second " + b.channel()
                    + "=" + competing + ", live=" + rig.item.insertChannel + ", saved=" + saved.getByte("InsertChannel");
            LogUtils.getLogger().info("Explorer competing editors: {}", outcome);
            h.assertTrue(first == Verdict.APPLIED && replay == Verdict.STALE && competing == Verdict.STALE,
                    "expected APPLIED, STALE, STALE: " + outcome);
            var after = rig.read(other, second);
            h.assertTrue(after.view() != b.view() && after.canEdit(b.node(), b.rule())
                    && after.scene().nodes().get(b.node()).rules().get(b.rule()).insert() == 11,
                    "second viewer did not refresh from server: " + outcome);
            h.assertTrue(saved.equals(expected) && rig.item.save(registries).equals(expected) && rig.item.cursor == 42
                    && rig.pipe.port(ConduitDomain.ITEM, EAST).insertChannel == 0 && rig.fluid.extractChannel == 0,
                    "wrong winner or other settings changed: " + outcome);
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerWireAndFluidChangeSurviveSerialization(GameTestHelper h) {
        onEditTick(h, 0, () -> {
            var rig = new Rig(h);
            var snapshot = rig.read();
            var a = rig.change(snapshot, true);
            var result = new Result(a.menuId(), a.view(), Verdict.APPLIED);
            var registries = h.getLevel().registryAccess();
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            try {
                Snapshot.CODEC.encode(buf, snapshot);
                Apply.CODEC.encode(buf, a);
                Result.CODEC.encode(buf, result);
                h.assertTrue(Snapshot.CODEC.decode(buf).equals(snapshot) && Apply.CODEC.decode(buf).equals(a)
                        && Result.CODEC.decode(buf).equals(result) && !buf.isReadable(), "packet mismatch");
            } finally { buf.release(); }
            h.assertTrue(rig.submit(a) == Verdict.APPLIED && rig.fluid.extractChannel == 11, "fluid edit failed");
            var old = rig.change(rig.read(), false);
            rig.pipe.loadWithComponents(rig.pipe.saveWithFullMetadata(registries), registries);
            h.assertTrue(rig.submit(old) == Verdict.STALE && rig.pipe.port(ConduitDomain.FLUID, Direction.SOUTH).extractChannel == 11
                    && rig.pipe.rule(ConduitDomain.ITEM, EAST, Direction.UP, 3).insertChannel == 3, "reload lost or reused settings");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerRejectsMalformedClosedAndRevokedEdits(GameTestHelper h) {
        var rig = new Rig(h);
        for (int i = 0; i < 6; i++) {
            var a = rig.change(rig.read(), true);
            var bad = new Apply(a.menuId() + (i == 0 ? 1 : 0), a.view(), i == 1 ? -1 : a.node(),
                    i == 2 ? 24 : a.rule(), i != 3, i == 4 ? 16 : i == 5 ? -1 : 11);
            h.assertTrue(rig.submit(bad) == Verdict.DENIED, "accepted bad field " + i);
        }
        var a = rig.change(rig.read(), false);
        rig.menu.setCarried(new ItemStack(Items.WHEAT));
        h.assertTrue(rig.submit(a) == Verdict.DENIED, "cursor ignored");
        rig.menu.setCarried(ItemStack.EMPTY);
        var old = rig.change(rig.read(), false);
        rig.menu.clickMenuButton(rig.player, ProjectTableMenu.BACK_TO_DRAWER);
        rig.menu.clickMenuButton(rig.player, ProjectTableMenu.SIDES);
        h.assertTrue(rig.submit(old) == Verdict.STALE, "reused a closed panel");
        onEditTick(h, 3, () -> {
            var before = rig.read();
            var edit = rig.change(before, false);
            rig.player.getAbilities().mayBuild = false;
            h.assertTrue(rig.submit(edit) != Verdict.APPLIED, "edit survived loss of rights");
            var after = rig.read();
            h.assertTrue(after.view() == 0 && !after.canEdit(edit.node(), edit.rule()) && before.scene().equals(after.scene())
                    && rig.item.insertChannel == 3 && rig.fluid.extractChannel == 0, "inspection lost or denied write leaked");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerRejectsHiddenChangesReplacementsAndLostRoute(GameTestHelper h) {
        var rig = new Rig(h);
        onEditTick(h, 6, () -> {
            var a = rig.change(rig.read(), false);
            rig.item.insertFilter.items[0].setCount(9);
            rig.pipe.portsChanged();
            h.assertTrue(rig.submit(a) == Verdict.STALE, "changed stock count was invisible");
            var b = rig.change(rig.read(), false);
            rig.pipe.setSideClosed(EAST, true);
            rig.pipe.setSideClosed(EAST, false);
            h.assertTrue(rig.submit(b) == Verdict.STALE, "arm closed and reopened");
            var c = rig.change(rig.read(), false);
            h.assertTrue(rig.menu.explorer.edits.apply(rig.player, rig.menu, c, pos -> !pos.equals(rig.barrel))
                    == Verdict.STALE, "untracked endpoint stayed editable");
            var d = rig.change(rig.read(), false);
            var level = h.getLevel();
            level.setBlockAndUpdate(rig.barrel, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(rig.barrel, Blocks.BARREL.defaultBlockState());
            h.assertTrue(rig.submit(d) == Verdict.STALE && rig.item.insertChannel == 3, "edited a replacement machine");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_claim")
    public static void explorerChecksNewClaimOnApply(GameTestHelper h) {
        var rig = new Rig(h);
        var neighbor = rig.bench.viewer("Neighbor");
        CommissionRewardGameTests.login(rig.player);
        CommissionRewardGameTests.login(neighbor);
        var manager = FTBChunksAPI.api().getManager();
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var level = h.getLevel();
        var chunk = new ChunkDimPos(level, rig.barrel);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        h.assertTrue(manager.getChunk(chunk) == null, "test land already claimed");
        try {
            var a = rig.change(rig.read(), false);
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "neighbor claim failed");
            h.assertTrue(rig.submit(a) != Verdict.APPLIED && rig.item.insertChannel == 3, "changed a newly protected port");
        } finally {
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
            teams.playerLoggedOut(rig.player);
            teams.playerLoggedOut(neighbor);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerEditsSpringExtractionButRejectsAReplacement(GameTestHelper h) {
        var rig = new Rig(h);
        var level = h.getLevel();
        var at = rig.pipe.getBlockPos().south();
        var spring = StartContent.SPRING.get().defaultBlockState();
        level.setBlockAndUpdate(at, spring);
        onEditTick(h, 10, () -> {
            h.assertTrue(level.getBlockEntity(at) == null, "expected a plain Spring");
            var proposal = rig.change(rig.read(), true);
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(at, spring);
            h.assertTrue(rig.submit(proposal) == Verdict.STALE && rig.fluid.extractChannel == 0,
                    "accepted a stale Spring after arm disconnection");
            var retry = rig.change(rig.read(), true);
            h.assertTrue(rig.submit(retry) == Verdict.APPLIED && rig.fluid.extractChannel == 11
                    && rig.item.insertChannel == 3, "fresh Spring edit failed or changed another rule");
        });
    }
}
