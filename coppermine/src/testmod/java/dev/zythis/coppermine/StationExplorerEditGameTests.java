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
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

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
                    return new Apply(snapshot.request().menuId(), snapshot.view(), n, i, liquid ? Field.FROM : Field.TO, channel);
                }
            }
            throw new AssertionError("missing active rule " + node);
        }

        Verdict submit(Apply a) { return menu.explorer.edits.apply(player, menu, a, pos -> true); }
    }

    private static Apply priority(Apply selection, int value) {
        return new Apply(selection.menuId(), selection.view(), selection.node(), selection.rule(), Field.PRIORITY, value);
    }

    private static Apply routing(Apply selection, int value) {
        return new Apply(selection.menuId(), selection.view(), selection.node(), selection.rule(), Field.ROUTING, value);
    }

    /** One unbranched run folded into test_room. The first 31 conduits fill the page with the station. */
    static final class LongRun {
        final ProjectTableGameTests.Bench bench;
        final ProjectTableMenu menu;
        final BlockPos barrel;
        final CopperlineConduitEntity root, pivot;
        final Direction arm;
        final ConduitPort item;
        int serial;

        LongRun(GameTestHelper h, int hops) {
            bench = new ProjectTableGameTests.Bench(h);
            var level = h.getLevel();
            var block = SolarThermalContent.CONDUIT.get();
            // Six blocks per row, four rows per layer. Start directly above the table at x=3.
            var path = new ArrayList<BlockPos>();
            path.add(bench.at);
            for (int i = 2; i < hops + 2; i++) {
                int row = i / 6;
                int x = row % 2 == 0 ? i % 6 : 5 - i % 6;
                int z = row / 4 % 2 == 0 ? row % 4 : 3 - row % 4;
                path.add(bench.at.offset(x - 2, 1 + row / 4, z));
            }
            if (hops == 65) {
                // The last arm and an initially closed shortcut at hop 62 share the same barrel.
                path.set(64, path.get(63).south());
                path.set(65, path.get(62).south());
            }
            barrel = path.getLast();
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            for (int i = 1; i < hops; i++) {
                var pos = path.get(i);
                level.setBlockAndUpdate(pos, block.defaultBlockState());
                var pipe = (CopperlineConduitEntity)level.getBlockEntity(pos);
                for (var side : Direction.values())
                    if (path.indexOf(pos.relative(side)) > i + 1) pipe.setSideClosed(side, true);
            }
            root = (CopperlineConduitEntity)level.getBlockEntity(path.get(1));
            root.port(ConduitDomain.ITEM, Direction.DOWN).insert = true;
            pivot = (CopperlineConduitEntity)level.getBlockEntity(path.get(hops - 1));
            var delta = barrel.subtract(pivot.getBlockPos());
            arm = Direction.fromDelta(delta.getX(), delta.getY(), delta.getZ());
            item = pivot.rule(ConduitDomain.ITEM, arm, Direction.UP, 3);
            item.insert = item.extract = true;
            item.extractChannel = 11;
            item.priority = 7;
            item.insertFilter.items[0] = new ItemStack(Items.COPPER_INGOT);
            for (int i = 1; i < hops; i++) {
                var pos = path.get(i);
                level.setBlockAndUpdate(pos, block.computeArms(level, pos, level.getBlockState(pos)));
            }
            menu = bench.open(bench.p);
            h.assertTrue(menu.clickMenuButton(bench.p, ProjectTableMenu.SIDES), "could not enter Item sides");
        }

        Snapshot read(long cursor, int via) {
            var request = new Request(menu.containerId, ++serial, menu.front(), Direction.UP, cursor, via);
            return menu.explorer.edits.open(bench.p, menu, request, pos -> true);
        }

        Snapshot follow(Snapshot page) {
            bench.h.assertTrue(page.cursor() != 0 && Integer.bitCount(page.scene().exits()) == 1,
                    "expected one way forward on a single branch");
            return read(page.cursor(), Integer.numberOfTrailingZeros(page.scene().exits()));
        }

        int rule(Snapshot page) {
            var scene = page.scene();
            bench.h.assertTrue(scene.continued() && scene.at(BlockPos.ZERO) == null
                    && scene.nodes().getFirst().offset().equals(pivot.getBlockPos().subtract(bench.at))
                    && scene.at(barrel.subtract(bench.at)) != null, "wrong continuation or missing consumer");
            int index = scene.nodes().getFirst().rules().indexOf(Rule.of(arm, item));
            bench.h.assertTrue(index >= 0, "missing or stale remote rule");
            return index;
        }

        Apply change(Snapshot page) {
            int index = rule(page);
            bench.h.assertTrue(page.canEdit(0, index), "remote rule not editable");
            return new Apply(menu.containerId, page.view(), 0, index, Field.TO, 4);
        }
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerFollowsLastExitAndRefreshesMachine33AfterOneEdit(GameTestHelper h) {
        onEditTick(h, 1, () -> {
            var run = new LongRun(h, 32);
            var first = run.read(0, -1);
            h.assertTrue(first.scene().nodes().size() == 32 && first.scene().exits() == (1 << 31)
                    && first.scene().at(run.barrel.subtract(run.bench.at)) == null, "consumer leaked onto page one");
            var page = run.follow(first);
            var edit = run.change(page);
            var registries = h.getLevel().registryAccess();
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            try {
                Snapshot.CODEC.encode(buf, page);
                h.assertTrue(buf.readableBytes() < 7 * 1024 && page.equals(Snapshot.CODEC.decode(buf))
                        && !buf.isReadable(), "continued scene did not round trip");
            } finally { buf.release(); }
            var expected = run.item.save(registries);
            expected.putByte("InsertChannel", (byte)4);
            var edits = run.menu.explorer.edits;
            h.assertTrue(edits.apply(run.bench.p, run.menu, edit, pos -> true) == Verdict.APPLIED
                    && edits.apply(run.bench.p, run.menu, edit, pos -> true) == Verdict.STALE
                    && expected.equals(run.item.save(registries)), "remote edit failed, replayed or changed other fields");
            var renewed = run.read(page.cursor(), -1);
            h.assertTrue(renewed.view() != edit.view() && renewed.canEdit(0, run.rule(renewed)),
                    "edit did not refresh the remote page");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerNavigationDoesNotConferWriteOrTrustOtherMenus(GameTestHelper h) {
        var run = new LongRun(h, 32);
        var blocked = StationExplorer.scan(h.getLevel(), run.bench.at, Direction.UP, pos -> true, pos -> !pos.equals(run.barrel));
        h.assertTrue(blocked.exits() == 0 && blocked.stop() == Stop.UNAVAILABLE
                && blocked.at(run.barrel.subtract(run.bench.at)) == null, "advertised an inaccessible exit");
        var other = run.bench.viewer("Viewer");
        var menu = run.bench.open(other);
        h.assertTrue(menu.clickMenuButton(other, ProjectTableMenu.SIDES), "second viewer missing");
        var first = run.read(0, -1);
        var peer = menu.explorer.edits.open(other, menu, new Request(menu.containerId, 1, menu.front(), Direction.UP), pos -> true);
        h.assertTrue(peer.cursor() != 0 && peer.cursor() != first.cursor(), "read cursors shared across viewers");
        var stolen = new Request(menu.containerId, 2, menu.front(), Direction.UP, first.cursor(), 31);
        h.assertTrue(menu.explorer.edits.open(other, menu, stolen, pos -> true).scene().nodes().isEmpty(),
                "cursor crossed menus");
        h.assertTrue(run.read(first.cursor(), 1).scene().nodes().isEmpty(), "followed an unmarked conduit");
        h.assertTrue(run.read(run.read(0, -1).cursor(), 32).scene().nodes().isEmpty(), "wrapped an invalid index");
        run.bench.p.getAbilities().mayBuild = false;
        var start = run.read(0, -1);
        var page = run.follow(start);
        h.assertTrue(page.view() == 0 && !page.canEdit(0, run.rule(page)), "read access became write access");
        h.assertTrue(run.read(start.cursor(), 31).scene().nodes().isEmpty(), "followed a stale read cursor");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerRechecksHiddenPrefixOnRemoteEdit(GameTestHelper h) {
        onEditTick(h, 2, () -> {
            var run = new LongRun(h, 32);
            var edits = run.menu.explorer.edits;
            var root = run.root.getBlockPos();
            var lost = run.change(run.follow(run.read(0, -1)));
            h.assertTrue(edits.apply(run.bench.p, run.menu, lost, pos -> !pos.equals(root)) == Verdict.STALE,
                    "untracked prefix stayed editable");
            var changed = run.change(run.follow(run.read(0, -1)));
            run.root.setSideClosed(EAST, true);
            run.root.setSideClosed(EAST, false);
            h.assertTrue(edits.apply(run.bench.p, run.menu, changed, pos -> true) == Verdict.STALE
                    && run.item.insertChannel == 3, "hidden closure and reopening failed to revoke draft");
            var priority = priority(run.change(run.follow(run.read(0, -1))), -37);
            long revision = run.pivot.portRevision();
            run.root.setSideClosed(EAST, true);
            run.root.setSideClosed(EAST, false);
            h.assertTrue(edits.apply(run.bench.p, run.menu, priority, pos -> true) == Verdict.STALE
                    && run.item.priority == 7 && run.pivot.portRevision() == revision,
                    "hidden closure and reopening failed to revoke priority edit");
            var replaced = run.change(run.follow(run.read(0, -1)));
            var level = h.getLevel();
            var state = run.root.getBlockState();
            var saved = run.root.saveWithFullMetadata(level.registryAccess());
            level.setBlockAndUpdate(root, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(root, state);
            var replacement = (CopperlineConduitEntity)level.getBlockEntity(root);
            replacement.loadWithComponents(saved, level.registryAccess());
            h.assertTrue(replacement != run.root && edits.apply(run.bench.p, run.menu, replaced, pos -> true) == Verdict.STALE
                    && run.item.insertChannel == 3, "same-looking prefix replacement failed to revoke draft");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerRechecksExpiredPageWithoutRenewingItsAuthority(GameTestHelper h) {
        var run = new LongRun(h, 32);
        var page = run.follow(run.read(0, -1));
        var edit = run.change(page);
        var peer = run.bench.viewer("Late");
        var menu = run.bench.open(peer);
        h.assertTrue(menu.clickMenuButton(peer, ProjectTableMenu.SIDES), "second viewer missing");
        var first = menu.explorer.edits.open(peer, menu,
                new Request(menu.containerId, 1, menu.front(), Direction.UP), pos -> true);
        h.assertTrue(first.scene().exits() == (1 << 31), "missing first exit");
        h.startSequence().thenIdle(62).thenExecute(() -> {
            var edits = run.menu.explorer.edits;
            h.assertTrue(edits.apply(run.bench.p, run.menu, edit, pos -> true) == Verdict.STALE,
                    "expired write accepted");
            var renewed = run.read(page.cursor(), -1);
            h.assertTrue(run.change(renewed).view() != edit.view() && renewed.cursor() != page.cursor()
                    && edits.apply(run.bench.p, run.menu, edit, pos -> true) == Verdict.STALE
                    && run.item.insertChannel == 3, "read renewal revived a proposal");
            var jump = new Request(menu.containerId, 2, menu.front(), Direction.UP, first.cursor(), 31);
            h.assertTrue(menu.explorer.edits.open(peer, menu, jump, pos -> true).scene().nodes().isEmpty(),
                    "expired exit opened a new page");
            var refresh = new Request(run.menu.containerId, ++run.serial, run.menu.front(), Direction.UP,
                    renewed.cursor(), -1);
            h.assertTrue(edits.open(run.bench.p, run.menu, refresh,
                    pos -> !pos.equals(run.root.getBlockPos())).scene().nodes().isEmpty(),
                    "read renewal ignored an untracked prefix");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerEditsTheContactExactly64HopsAway(GameTestHelper h) {
        onEditTick(h, 3, () -> {
            var run = new LongRun(h, 64);
            var page = run.follow(run.follow(run.read(0, -1)));
            var scene = page.scene();
            var far = scene.at(run.pivot.getBlockPos().subtract(run.bench.at));
            h.assertTrue(scene.exits() == 0 && far != null && far.linked(run.arm)
                    && scene.at(run.barrel.subtract(run.bench.at)) != null, "missing contact at hop 64");
            int n = scene.nodes().indexOf(far), r = far.rules().indexOf(Rule.of(run.arm, run.item));
            h.assertTrue(page.canEdit(n, r), "contact at hop 64 not editable");
            var edit = new Apply(run.menu.containerId, page.view(), n, r, Field.TO, 4);
            h.assertTrue(run.menu.explorer.edits.apply(run.bench.p, run.menu, edit, pos -> true) == Verdict.APPLIED
                    && run.item.insertChannel == 4, "failed to change the last legal contact");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerDoesNotExtendPast64HopsByPaging(GameTestHelper h) {
        var run = new LongRun(h, 65);
        var end = run.follow(run.follow(run.read(0, -1))).scene();
        h.assertTrue(end.continued() && end.stop() == Stop.DEPTH && end.exits() == 0
                && end.at(run.pivot.getBlockPos().subtract(run.bench.at)) != null
                && end.at(run.barrel.subtract(run.bench.at)) == null, "expected a hard stop at hop 64");
        var level = h.getLevel();
        var pos = run.barrel.north();
        var shortcut = (CopperlineConduitEntity)level.getBlockEntity(pos);
        shortcut.setSideClosed(Direction.SOUTH, false);
        shortcut.port(ConduitDomain.ITEM, Direction.SOUTH).insert = true;
        var block = SolarThermalContent.CONDUIT.get();
        level.setBlockAndUpdate(pos, block.computeArms(level, pos, shortcut.getBlockState()));
        var loop = run.follow(run.follow(run.read(0, -1))).scene();
        var far = loop.at(run.pivot.getBlockPos().subtract(run.bench.at));
        h.assertTrue(loop.at(run.barrel.subtract(run.bench.at)) != null && far != null
                && far.boundary(run.arm) && !far.linked(run.arm)
                && far.rules().stream().noneMatch(r -> r.arm() == run.arm),
                "a shorter route exposed the contact at hop 65");
        h.succeed();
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
            h.assertTrue(a.value() != b.value() && a.node() == b.node() && a.rule() == b.rule(),
                    "expected different proposals for the same rule");
            h.assertTrue(a.view() != b.view() && a.view() == rig.read().view(), "view shared or invalidated by traffic");

            var first = rig.submit(a);
            var replay = rig.submit(a);
            var competing = second.explorer.edits.apply(other, second, b, pos -> true);
            var saved = rig.item.save(registries);
            String outcome = "first " + a.value() + "=" + first + ", replay=" + replay + ", second " + b.value()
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
    public static void explorerRegistersNewVersionsOnlyForChangedPackets(GameTestHelper h) {
        var wire = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(wire);
        try {
            NetworkRegistry.configureMockConnection(wire);
            var setup = ChannelAttributes.getPayloadSetup(wire);
            // Each version applies to all following registrations until the next version change.
            Map<CustomPacketPayload.Type<?>, String> expected = Map.ofEntries(
                    Map.entry(DrawerViewPayload.TYPE, "1"), Map.entry(Request.TYPE, "4"),
                    Map.entry(Snapshot.TYPE, "6"), Map.entry(StationExplorerSupply.Cancel.TYPE, "4"),
                    Map.entry(StationExplorerSupply.Report.TYPE, "4"), Map.entry(Apply.TYPE, "4"),
                    Map.entry(Result.TYPE, "2"), Map.entry(StationExplorerClipboard.Request.TYPE, "1"),
                    Map.entry(StationExplorerClipboard.Reply.TYPE, "1"), Map.entry(DrawerCountsPayload.TYPE, "2"),
                    Map.entry(DrawerReserveViewPayload.TYPE, "1"), Map.entry(DrawerReservePayload.TYPE, "1"),
                    Map.entry(StationChannelsMenu.Label.TYPE, "1"), Map.entry(StationChannelsMenu.Operate.TYPE, "1"),
                    Map.entry(ProjectTableReturnPayload.TYPE, "1"), Map.entry(ProjectTableReturnClosedPayload.TYPE, "1"));
            expected.forEach((type, version) -> {
                var registered = setup.getChannel(ConnectionProtocol.PLAY, type.id());
                h.assertTrue(registered != null && version.equals(registered.chosenVersion()),
                        "expected " + type.id() + " version " + version + ", got " + registered);
            });
        } finally { channel.finishAndReleaseAll(); }
        h.succeed();
    }

    private static Snapshot fullPage(List<Rule> rules) {
        var request = new Request(Integer.MAX_VALUE, 42, Direction.NORTH, EAST, 87L, 31,
                new StationExplorerSupply.Focus(31, 23, 9));
        var nodes = new ArrayList<Node>();
        for (int n = 0; n < StationExplorer.MAX_NODES; n++)
            nodes.add(new Node(new BlockPos(n + 1, 0, 0), SolarThermalContent.CONDUIT.get().defaultBlockState(),
                    Kind.CONDUIT, 63, 0, 0, rules, true));
        return new Snapshot(request, new Scene(nodes, Stop.LIMIT, 1 << 31), 88L, 89L,
                Collections.nCopies(nodes.size(), (1 << rules.size()) - 1));
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void fullExplorerPageKeepsEightByteRulesAndSignedPriority(GameTestHelper h) {
        var rules = new ArrayList<Rule>();
        var filters = Filter.values();
        for (int i = 0; i < StationExplorer.MAX_RULES; i++) {
            // Cover all sixteen filter pairs, both routing modes, both channel limits and a disabled direction.
            rules.add(new Rule(EAST, i < 16 ? ConduitDomain.ITEM : ConduitDomain.FLUID, Direction.UP, i & 15,
                    i & 15, filters[i & 3], i == 0 ? -1 : 15, filters[(i >> 2) & 3], (i & 1) == 0 ? -99 : 99,
                    i % 3 != 0, i == 15));
        }
        var page = fullPage(rules);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            Snapshot.CODEC.encode(buf, fullPage(List.of()));
            int overhead = buf.readableBytes();
            buf.clear();
            Snapshot.CODEC.encode(buf, page);
            int size = buf.readableBytes();
            h.assertTrue(size < 7 * 1024 && size - overhead == 32 * 24 * 8,
                    "unexpected full scene size " + size + " with overhead " + overhead);
            // The last rule precedes exits, cursor, view and the 32 edit masks.
            int settings = size - (4 + 8 + 8 + 32 * 4) - 2;
            h.assertTrue(buf.getUnsignedByte(settings) == (Filter.STOCK.ordinal() | Filter.ALLOW.ordinal() << 2 | 16)
                    && buf.getByte(settings + 1) == 99, "incorrect packed filters, routing or priority");
            var decoded = Snapshot.CODEC.decode(buf);
            h.assertTrue(page.equals(decoded) && decoded.canEdit(31, 23) && !buf.isReadable(),
                    "maximum scene lost a rule, setting or mask bit");
            // The first rule in this row has extraction off. Its routing bit must be zero.
            for (int flags : new int[]{32, 64, 128}) checkBadSetting(h, buf, settings, flags);
            checkBadSetting(h, buf, settings + 1, -100);
            for (int flags : new int[]{16, 32}) checkBadSetting(h, buf, settings - 23 * 8, flags);
            for (int value : new int[]{-99, 99}) {
                var edit = new Apply(page.request().menuId(), page.view(), 31, 23, Field.PRIORITY, value);
                buf.clear();
                Apply.CODEC.encode(buf, edit);
                h.assertTrue(edit.equals(Apply.CODEC.decode(buf)) && !buf.isReadable(), "lost signed priority " + value);
            }
            for (int value : new int[]{0, 1}) {
                var edit = new Apply(page.request().menuId(), page.view(), 31, 23, Field.ROUTING, value);
                buf.clear();
                Apply.CODEC.encode(buf, edit);
                h.assertTrue(edit.equals(Apply.CODEC.decode(buf)) && !buf.isReadable(), "lost routing " + value);
            }
            rules.add(rules.getFirst());
            buf.clear();
            Snapshot.CODEC.encode(buf, fullPage(rules));
            boolean refused = false;
            try { Snapshot.CODEC.decode(buf); } catch (IllegalArgumentException expected) { refused = true; }
            h.assertTrue(refused, "accepted 25 rules on one node");
        } finally { buf.release(); }
        h.succeed();
    }

    private static void checkBadSetting(GameTestHelper h, RegistryFriendlyByteBuf buf, int index, int value) {
        int original = buf.getByte(index);
        buf.setByte(index, value);
        buf.readerIndex(0);
        boolean refused = false;
        try { Snapshot.CODEC.decode(buf); } catch (IllegalArgumentException expected) { refused = true; }
        h.assertTrue(refused, "accepted malformed rule setting " + value);
        buf.setByte(index, original);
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
    public static void explorerRejectsInvalidAndInapplicablePriorities(GameTestHelper h) {
        onEditTick(h, 11, () -> {
            var rig = new Rig(h);
            rig.fluid.priority = 47;
            rig.pipe.portsChanged();
            var registries = h.getLevel().registryAccess();
            var item = rig.item.save(registries);
            var fluid = rig.fluid.save(registries);
            long revision = rig.pipe.portRevision();
            var page = rig.read();
            var extract = rig.change(page, true);
            var rule = page.scene().nodes().get(extract.node()).rules().get(extract.rule());
            h.assertTrue(rule.insert() == -1 && rule.priority() == 0
                    && rig.submit(priority(extract, -1)) == Verdict.DENIED && rig.submit(extract) == Verdict.STALE,
                    "extract-only rule exposed priority or retained its edit right");
            var energy = new ConduitPort(ConduitDomain.ENERGY);
            energy.priority = 32;
            h.assertTrue(energy.insert && Rule.of(EAST, energy).priority() == 0, "energy exposed insertion priority");

            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            try {
                for (int value : new int[]{7, -100, 100, -128, 127, 256}) {
                    var selection = rig.change(rig.read(), false);
                    var bad = priority(selection, value);
                    buf.clear();
                    if (value == 256) {
                        boolean refused = false;
                        try { Apply.CODEC.encode(buf, bad); } catch (IllegalArgumentException expected) { refused = true; }
                        h.assertTrue(refused, "out-of-byte priority wrapped to zero");
                    } else {
                        Apply.CODEC.encode(buf, bad);
                        h.assertTrue(bad.equals(Apply.CODEC.decode(buf)) && !buf.isReadable(),
                                "wire changed invalid priority " + value);
                    }
                    h.assertTrue(rig.submit(bad) == Verdict.DENIED && rig.submit(selection) == Verdict.STALE,
                            "unchanged or out-of-range priority accepted or reusable " + value);
                }
            } finally { buf.release(); }
            h.assertTrue(rig.pipe.portRevision() == revision && item.equals(rig.item.save(registries))
                    && fluid.equals(rig.fluid.save(registries)), "invalid priority mutated a setting or revision");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void itemAndFluidPrioritiesSurviveRefreshAndReloadWithoutOtherChanges(GameTestHelper h) {
        onEditTick(h, 12, () -> {
            var rig = new Rig(h);
            var registries = h.getLevel().registryAccess();
            rig.fluid.insert = true;
            rig.fluid.insertChannel = 15;
            rig.fluid.extractChannel = 11;
            rig.pipe.portsChanged();
            rig.item.cursor = 8;
            rig.fluid.cursor = 5;
            var item = rig.item.save(registries);
            var fluid = rig.fluid.save(registries);
            var sibling = rig.pipe.port(ConduitDomain.ITEM, EAST).save(registries);
            item.putInt("Priority", -99);
            fluid.putInt("Priority", 99);
            var first = priority(rig.change(rig.read(), false), -99);
            h.assertTrue(rig.submit(first) == Verdict.APPLIED && rig.submit(first) == Verdict.STALE,
                    "minimum item priority refused or replayed");
            var second = priority(rig.change(rig.read(), true), 99);
            h.assertTrue(rig.submit(second) == Verdict.APPLIED && rig.submit(second) == Verdict.STALE,
                    "maximum fluid priority refused or replayed");
            var page = rig.read();
            var toItem = rig.change(page, false);
            var toFluid = rig.change(page, true);
            var rules = page.scene().nodes().get(toItem.node()).rules();
            h.assertTrue(rules.get(toItem.rule()).priority() == -99 && rules.get(toFluid.rule()).priority() == 99
                    && item.equals(rig.item.save(registries)) && fluid.equals(rig.fluid.save(registries))
                    && rig.item.cursor == 8 && rig.fluid.cursor == 5, "priority edit lost settings or a turn");

            rig.pipe.loadWithComponents(rig.pipe.saveWithFullMetadata(registries), registries);
            var savedItem = rig.pipe.routes(ConduitDomain.ITEM, EAST).stream()
                    .filter(p -> p.target == Direction.UP && p.rule == 3).findFirst().orElseThrow();
            var savedFluid = rig.pipe.port(ConduitDomain.FLUID, Direction.SOUTH);
            h.assertTrue(rig.submit(priority(toItem, 0)) == Verdict.STALE
                    && item.equals(savedItem.save(registries)) && fluid.equals(savedFluid.save(registries))
                    && savedItem.cursor == 8 && savedFluid.cursor == 5
                    && sibling.equals(rig.pipe.port(ConduitDomain.ITEM, EAST).save(registries)),
                    "reload retained a draft or changed a rule");
            item.remove("Priority");
            h.assertTrue(rig.submit(priority(rig.change(rig.read(), false), 0)) == Verdict.APPLIED
                    && item.equals(savedItem.save(registries)) && fluid.equals(savedFluid.save(registries)),
                    "fresh reset to default changed unrelated settings");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingNeedsAnActiveExtractionAndAChangedBinaryChoice(GameTestHelper h) {
        onEditTick(h, 14, () -> {
            var rig = new Rig(h);
            var registries = h.getLevel().registryAccess();
            rig.item.extract = false;
            rig.pipe.portsChanged();
            var item = rig.item.save(registries);
            var fluid = rig.fluid.save(registries);
            var revision = rig.pipe.portRevision();
            var page = rig.read();
            var receiver = rig.change(page, false);
            var rule = page.scene().nodes().get(receiver.node()).rules().get(receiver.rule());
            h.assertTrue(!rule.supportsRouting() && !rule.roundRobin()
                    && rig.submit(routing(receiver, 1)) == Verdict.DENIED && rig.submit(receiver) == Verdict.STALE,
                    "insertion exposed routing or kept its consumed proposal");
            for (var domain : List.of(ConduitDomain.ENERGY, ConduitDomain.REDSTONE)) {
                var port = new ConduitPort(domain);
                port.extract = true;
                var other = Rule.of(EAST, port);
                h.assertTrue(!other.supportsRouting() && !other.roundRobin(), "unexpected routing for " + domain);
            }
            for (int value : new int[]{-128, -1, 1, 2, 127, 256}) {
                var selection = rig.change(rig.read(), true);
                h.assertTrue(rig.submit(routing(selection, value)) == Verdict.DENIED
                        && rig.submit(routing(selection, 0)) == Verdict.STALE, "invalid or reusable routing " + value);
            }
            h.assertTrue(rig.pipe.portRevision() == revision && item.equals(rig.item.save(registries))
                    && fluid.equals(rig.fluid.save(registries)), "invalid request mutated a port");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingChangesOnlyTheChosenItemOrFluidRuleThroughReload(GameTestHelper h) {
        onEditTick(h, 15, () -> {
            var rig = new Rig(h);
            var registries = h.getLevel().registryAccess();
            rig.item.signalChannel = 9;
            rig.item.extractFilter.items[0] = ProjectTableGameTests.marked(Items.PAPER, "invoice", 1);
            rig.item.extractFilter.deny = true;
            rig.fluid.selfFeed = true;
            rig.fluid.extractChannel = 11;
            rig.fluid.roundRobin = false;
            rig.pipe.portsChanged();
            rig.item.cursor = 7;
            rig.fluid.cursor = 13;
            var sibling = rig.pipe.port(ConduitDomain.ITEM, EAST).save(registries);
            var item = rig.item.save(registries);
            var fluid = rig.fluid.save(registries);
            long revision = rig.pipe.portRevision();
            var page = rig.read();
            var a = routing(rig.change(page, false), 0);
            h.assertTrue(rig.read().view() == page.view() && rig.item.roundRobin && !rig.fluid.roundRobin
                    && rig.pipe.portRevision() == revision, "inspection spent a proposal or changed a mode");
            item.putBoolean("RoundRobin", false);
            h.assertTrue(rig.submit(a) == Verdict.APPLIED && rig.submit(a) == Verdict.STALE
                    && rig.pipe.portRevision() == revision + 1 && item.equals(rig.item.save(registries))
                    && fluid.equals(rig.fluid.save(registries)), "wrong item edit or notification count");
            var b = routing(rig.change(rig.read(), true), 1);
            fluid.remove("RoundRobin");
            h.assertTrue(rig.submit(b) == Verdict.APPLIED && rig.submit(b) == Verdict.STALE
                    && rig.pipe.portRevision() == revision + 2 && fluid.equals(rig.fluid.save(registries)),
                    "wrong fluid edit or notification count");
            var old = routing(rig.change(rig.read(), true), 0);
            rig.pipe.loadWithComponents(rig.pipe.saveWithFullMetadata(registries), registries);
            var saved = rig.pipe.routes(ConduitDomain.ITEM, EAST).stream()
                    .filter(p -> p.target == Direction.UP && p.rule == 3).findFirst().orElseThrow();
            var liquid = rig.pipe.port(ConduitDomain.FLUID, Direction.SOUTH);
            h.assertTrue(rig.submit(old) == Verdict.STALE && item.equals(saved.save(registries))
                    && fluid.equals(liquid.save(registries)) && saved.cursor == 7 && liquid.cursor == 13
                    && sibling.equals(rig.pipe.port(ConduitDomain.ITEM, EAST).save(registries)),
                    "reload changed traffic, settings or sibling, or retained the old edit");
            var fresh = rig.read();
            var rules = fresh.scene().nodes().get(a.node()).rules();
            h.assertTrue(!rules.get(rig.change(fresh, false).rule()).roundRobin()
                    && rules.get(rig.change(fresh, true).rule()).roundRobin(), "reloaded scene has stale routing");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingRequiresAUniqueAddressAndSameLoadedEndpoint(GameTestHelper h) {
        onEditTick(h, 16, () -> {
            var rig = new Rig(h);
            // Two live entries with the same address even before the first scan.
            var routes = rig.pipe.routes(ConduitDomain.ITEM, EAST);
            var duplicate = new ConduitPort(ConduitDomain.ITEM, Direction.UP, 3, false);
            duplicate.extract = true;
            routes.add(duplicate);
            var revision = rig.pipe.portRevision();
            var ambiguous = routing(rig.change(rig.read(), false), 0);
            h.assertTrue(rig.submit(ambiguous) == Verdict.STALE && duplicate.roundRobin && rig.item.roundRobin
                    && rig.pipe.portRevision() == revision, "selected the first of two identical addresses");
            routes.remove(duplicate);
            var lost = routing(rig.change(rig.read(), false), 0);
            h.assertTrue(rig.menu.explorer.edits.apply(rig.player, rig.menu, lost, pos -> !pos.equals(rig.barrel))
                    == Verdict.STALE && rig.submit(lost) == Verdict.STALE, "untracked endpoint retained write access");
            var replaced = routing(rig.change(rig.read(), false), 0);
            var level = h.getLevel();
            level.setBlockAndUpdate(rig.barrel, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(rig.barrel, Blocks.BARREL.defaultBlockState());
            h.assertTrue(rig.submit(replaced) == Verdict.STALE && rig.item.roundRobin,
                    "applied routing to a replacement endpoint");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingPastFollowRevalidatesEvenTheHiddenPrefix(GameTestHelper h) {
        onEditTick(h, 17, () -> {
            var run = new LongRun(h, 32);
            var edits = run.menu.explorer.edits;
            var owner = run.bench.p;
            var lost = routing(run.change(run.follow(run.read(0, -1))), 0);
            long revision = run.pivot.portRevision();
            h.assertTrue(edits.apply(owner, run.menu, lost, pos -> !pos.equals(run.root.getBlockPos())) == Verdict.STALE,
                    "lost prefix allowed remote routing");
            var old = routing(run.change(run.follow(run.read(0, -1))), 0);
            run.root.setSideClosed(EAST, true);
            run.root.setSideClosed(EAST, false);
            h.assertTrue(edits.apply(owner, run.menu, old, pos -> true) == Verdict.STALE
                    && run.item.roundRobin && run.pivot.portRevision() == revision, "reconnection revived a stale edit");
            var next = run.follow(run.read(0, -1));
            var change = routing(run.change(next), 0);
            h.assertTrue(edits.apply(owner, run.menu, change, pos -> true) == Verdict.APPLIED
                    && !run.item.roundRobin && run.pivot.portRevision() == revision + 1
                    && run.item.extractChannel == 11 && run.item.priority == 7, "fresh remote edit failed");
            var reread = run.read(next.cursor(), -1);
            h.assertTrue(!reread.scene().nodes().getFirst().rules().get(run.rule(reread)).roundRobin(),
                    "remote reread lost nearest first");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_claim")
    public static void routingCannotReconfigureAnOwnedNozzleFeed(GameTestHelper h) {
        onEditTick(h, 5, () -> checkNozzleFeed(h));
    }

    private static void checkNozzleFeed(GameTestHelper h) {
        var rig = new Rig(h);
        var at = rig.pipe.getBlockPos();
        var owner = ConduitWorldGameTests.actor(h, rig.bench.at.south());
        var level = h.getLevel();
        level.setBlockAndUpdate(at.south(), Blocks.BARREL.defaultBlockState());
        var feed = rig.pipe.port(ConduitDomain.ITEM, Direction.SOUTH);
        feed.insert = feed.extract = true;
        rig.pipe.portsChanged();
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().computeArms(level, at, rig.pipe.getBlockState()));
        var menu = rig.sides(owner);
        var before = rig.read(owner, menu);
        var node = before.scene().at(at.subtract(rig.bench.at));
        int n = before.scene().nodes().indexOf(node);
        int r = node.rules().indexOf(Rule.of(Direction.SOUTH, feed));
        h.assertTrue(before.canEdit(n, r) && node.rules().get(r).supportsRouting(), "ordinary feed not editable");
        var stale = new Apply(menu.containerId, before.view(), n, r, Field.ROUTING, 0);
        h.assertTrue(ConduitWorld.install(owner, rig.pipe, Direction.NORTH, true), "nozzle setup failed");
        long revision = rig.pipe.portRevision();
        var edits = menu.explorer.edits;
        h.assertTrue(edits.apply(owner, menu, stale, pos -> true) == Verdict.STALE, "draft survived nozzle fitting");
        var page = rig.read(owner, menu);
        var shown = page.scene().nodes().get(n).rules().get(r);
        h.assertTrue(page.canEdit(n, r) && shown.roundRobin() && !shown.supportsRouting(),
                "owner lost channel access or saw Routing");
        var forged = new Apply(menu.containerId, page.view(), n, r, Field.ROUTING, 0);
        h.assertTrue(edits.apply(owner, menu, forged, pos -> true) == Verdict.DENIED
                && edits.apply(owner, menu, forged, pos -> true) == Verdict.STALE
                && rig.pipe.portRevision() == revision && feed.roundRobin, "changed the feed behind a nozzle");
        var other = rig.read();
        h.assertTrue(!other.canEdit(n, r) && !other.scene().nodes().get(n).rules().get(r).routingBlocked(),
                "another viewer could edit the feed or see its hidden fitting");
        var channel = new Apply(menu.containerId, rig.read(owner, menu).view(), n, r, Field.FROM, 4);
        h.assertTrue(edits.apply(owner, menu, channel, pos -> true) == Verdict.APPLIED
                && feed.extractChannel == 4 && feed.roundRobin && rig.pipe.portRevision() == revision + 1,
                "routing restriction blocked channel edits");
    }

    /** Real scheduled pulls from Rig's barrel to two equal-channel receivers one pipe apart. */
    private static final class ReceiverPair {
        final Rig rig;
        final CopperlineConduitEntity end;
        final net.minecraft.world.Container source, near, far;
        int time;

        ReceiverPair(Rig rig, int pulls) {
            this.rig = rig;
            var level = rig.bench.h.getLevel();
            var pos = rig.pipe.getBlockPos();
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(pos.north(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pos.above().north(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(pos.above(), block.defaultBlockState());
            end = (CopperlineConduitEntity)level.getBlockEntity(pos.above());
            for (var pipe : List.of(rig.pipe, end)) {
                var port = pipe.port(ConduitDomain.ITEM, Direction.NORTH);
                port.insert = true;
                port.insertChannel = rig.item.extractChannel;
                pipe.portsChanged();
                level.setBlockAndUpdate(pipe.getBlockPos(), block.computeArms(level, pipe.getBlockPos(), pipe.getBlockState()));
            }
            source = (net.minecraft.world.Container)level.getBlockEntity(rig.barrel);
            near = (net.minecraft.world.Container)level.getBlockEntity(pos.north());
            far = (net.minecraft.world.Container)level.getBlockEntity(pos.above().north());
            // Two eight-item offers must pay one sixteen-item turn, even with two rules.
            for (int i = 0; i < 2 * pulls; i++) source.setItem(i, new ItemStack(Items.IRON_INGOT, 8));
        }

        void pull(int nearCount, int farCount, int cursor) {
            var h = rig.bench.h;
            int before = source.countItem(Items.IRON_INGOT);
            rig.pipe.port(ConduitDomain.ITEM, EAST).schedule.pull(h.getLevel(), rig.pipe, EAST, time);
            time += 20;
            int left = source.countItem(Items.IRON_INGOT);
            int a = near.countItem(Items.IRON_INGOT), b = far.countItem(Items.IRON_INGOT);
            h.assertTrue(before - left == 16 && a == nearCount && b == farCount && rig.item.cursor == cursor,
                    "source " + before + " -> " + left + ", near/far " + a + "/" + b + ", cursor " + rig.item.cursor);
        }
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingKeepsTheTurnPaidDuringPreviewAndRespectsPriority(GameTestHelper h) {
        onEditTick(h, 20, () -> {
            var rig = new Rig(h);
            var pair = new ReceiverPair(rig, 4);
            var nearest = routing(rig.change(rig.read(), false), 0);
            pair.pull(16, 0, 1);
            h.assertTrue(rig.submit(nearest) == Verdict.APPLIED && rig.item.cursor == 1,
                    "delivery invalidated the draft or Apply rewound a paid turn");
            pair.pull(32, 0, 1);
            var distant = pair.end.port(ConduitDomain.ITEM, Direction.NORTH);
            distant.priority = 1;
            pair.end.portsChanged();
            pair.pull(32, 16, 1);
            distant.priority = 0;
            pair.end.portsChanged();
            h.assertTrue(rig.submit(routing(rig.change(rig.read(), false), 1)) == Verdict.APPLIED,
                    "could not resume round robin");
            pair.pull(32, 32, 2);
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void routingSplitsAndRejoinsDuplicatePullsWithoutBuyingExtraService(GameTestHelper h) {
        onEditTick(h, 21, () -> {
            var rig = new Rig(h);
            var copy = rig.pipe.rule(ConduitDomain.ITEM, EAST, Direction.UP, 4);
            copy.extract = true;
            copy.speed = rig.item.speed;
            copy.extractChannel = rig.item.extractChannel;
            var pair = new ReceiverPair(rig, 6);
            pair.pull(16, 0, 1);
            h.assertTrue(copy.cursor == 1 && copy.ruleRank == rig.item.ruleRank, "expected one shared pull");
            h.assertTrue(rig.submit(routing(rig.change(rig.read(), false), 0)) == Verdict.APPLIED
                    && !rig.item.roundRobin && copy.roundRobin && copy.ruleRank != rig.item.ruleRank,
                    "routing did not split the two rules on the same channel");
            // The rules alternate. Only the rotating sibling advances the shared turn.
            pair.pull(32, 0, 1);
            pair.pull(32, 16, 2);
            pair.pull(48, 16, 2);
            pair.pull(64, 16, 3);
            h.assertTrue(rig.submit(routing(rig.change(rig.read(), false), 1)) == Verdict.APPLIED
                    && copy.roundRobin && copy.cursor == 3 && copy.ruleRank == rig.item.ruleRank,
                    "rejoining the duplicate lost service or kept a second queue entry");
            pair.pull(64, 32, 4);
            h.assertTrue(copy.cursor == 4, "duplicate missed the resumed far turn");
        });
    }

    @GameTest(template = "test_room", batch = "explorer_edits")
    public static void explorerRejectsMalformedClosedAndRevokedEdits(GameTestHelper h) {
        var rig = new Rig(h);
        for (int i = 0; i < 6; i++) {
            var a = rig.change(rig.read(), true);
            var bad = new Apply(a.menuId() + (i == 0 ? 1 : 0), a.view(), i == 1 ? -1 : a.node(),
                    i == 2 ? 24 : a.rule(), i == 3 ? Field.TO : Field.FROM, i == 4 ? 16 : i == 5 ? -1 : 11);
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
        var rail = rig.change(rig.read(), false);
        h.assertTrue(rig.menu.clickMenuButton(rig.player, StationNavigationState.Destination.WORKBENCH.action())
                && !rig.menu.showingSides()
                && rig.menu.clickMenuButton(rig.player, StationNavigationState.Destination.ROUTING.action())
                && rig.menu.showingSides(), "expected a round trip through station navigation");
        h.assertTrue(rig.submit(rail) == Verdict.STALE, "reused an edit after leaving via station navigation");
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
        // Both cases in this batch share the server's four scans a tick.
        onEditTick(h, 0, () -> checkNewClaim(h));
    }

    private static void checkNewClaim(GameTestHelper h) {
        var rig = new Rig(h);
        var neighbor = rig.bench.viewer("Neighbor");
        var peer = rig.bench.viewer("Peer");
        var sender = rig.bench.viewer("Sender");
        CommissionRewardGameTests.login(rig.player);
        CommissionRewardGameTests.login(neighbor);
        CommissionRewardGameTests.login(peer);
        CommissionRewardGameTests.login(sender);
        var manager = FTBChunksAPI.api().getManager();
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var level = h.getLevel();
        var chunk = new ChunkDimPos(level, rig.barrel);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        h.assertTrue(manager.getChunk(chunk) == null, "test land already claimed");
        try {
            var a = rig.change(rig.read(), false);
            var menu = rig.sides(peer);
            var b = priority(rig.change(rig.read(peer, menu), false), 32);
            var sourceMenu = rig.sides(sender);
            var c = routing(rig.change(rig.read(sender, sourceMenu), false), 0);
            var before = rig.item.save(level.registryAccess());
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "neighbor claim failed");
            long revision = rig.pipe.portRevision();
            var channel = rig.submit(a);
            var priority = menu.explorer.edits.apply(peer, menu, b, pos -> true);
            var routing = sourceMenu.explorer.edits.apply(sender, sourceMenu, c, pos -> true);
            h.assertTrue((channel == Verdict.STALE || channel == Verdict.DENIED)
                    && (priority == Verdict.STALE || priority == Verdict.DENIED)
                    && (routing == Verdict.STALE || routing == Verdict.DENIED)
                    && before.equals(rig.item.save(level.registryAccess())) && rig.pipe.portRevision() == revision,
                    "new claim did not protect all edits: " + channel + ", " + priority + ", " + routing);
        } finally {
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
            teams.playerLoggedOut(sender);
            teams.playerLoggedOut(peer);
            teams.playerLoggedOut(rig.player);
            teams.playerLoggedOut(neighbor);
        }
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
