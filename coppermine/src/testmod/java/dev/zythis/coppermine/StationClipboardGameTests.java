package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.zythis.coppermine.StationExplorerClipboard.Reply;
import dev.zythis.coppermine.StationExplorerClipboard.Request;
import dev.zythis.coppermine.StationExplorerClipboard.Settings;
import dev.zythis.coppermine.StationExplorerEdit.Apply;
import dev.zythis.coppermine.StationExplorerEdit.Field;
import dev.zythis.coppermine.StationExplorerEdit.Verdict;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitClipboard.Scope.*;
import static dev.zythis.coppermine.ConduitDomain.FLUID;
import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.StationExplorerClipboard.*;
import static dev.zythis.coppermine.StationExplorerClipboard.Status.*;
import static net.minecraft.core.Direction.*;
import static net.minecraft.world.InteractionHand.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationClipboardGameTests {
    private static final String BATCH = "explorer_clipboard";
    private static final int ALL = PRIORITY | ROUTING | SELF_FEED | CONTROL;
    private static int lastEditTick = Integer.MIN_VALUE;

    // Rooms can start on different ticks. Reserve a separate tick before previewing,
    // then run the whole case once within the shared four-scan allowance.
    private static void onEditTick(GameTestHelper h, int delay, Consumer<Rig> edits) {
        onEditTick(h, delay, () -> edits.accept(new Rig(h, false)));
    }

    private static void onEditTick(GameTestHelper h, int delay, Runnable edits) {
        h.startSequence().thenIdle(delay).thenWaitUntil(() -> {
            int tick = h.getLevel().getServer().getTickCount();
            h.assertTrue(tick != lastEditTick, "waiting for a separate Explorer clipboard tick");
            lastEditTick = tick;
        }).thenExecute(edits).thenSucceed();
    }

    private record Selection(long view, int node, int rule) {
        Apply edit(ProjectTableMenu menu, Field field, int value) {
            return new Apply(menu.containerId, view, node, rule, field, value);
        }
    }

    private static final class Rig {
        final GameTestHelper h;
        final ProjectTableGameTests.Bench bench;
        final ServerPlayer player;
        final ProjectTableMenu menu;
        final BlockPos barrel;
        final CopperlineConduitEntity pipe, donor;
        final ConduitPort target, sibling, source;
        final ItemStack tool = OmniToolGameTests.fresh();
        final CompoundTag expected, siblingBefore;
        final List<ConduitPort> routes;
        final List<ConduitHardware.Installation> installed;
        final long revision;
        Predicate<BlockPos> tracked = pos -> true;
        Selection selection;
        int serial;

        Rig(GameTestHelper h, boolean secondStation) {
            this.h = h;
            bench = new ProjectTableGameTests.Bench(h);
            player = bench.p;
            var level = h.getLevel();
            var at = bench.at.east();
            barrel = at.east();
            level.setBlockAndUpdate(barrel, Blocks.BARREL.defaultBlockState());
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(at, block.defaultBlockState());
            pipe = (CopperlineConduitEntity)level.getBlockEntity(at);
            pipe.port(ITEM, WEST).extract = true;
            if (secondStation) {
                level.setBlockAndUpdate(at.south(), ProjectTableContent.BLOCK.get().defaultBlockState());
                pipe.port(ITEM, SOUTH).extract = true;
            }
            pipe.port(ITEM, EAST).insert = true;
            sibling = pipe.rule(ITEM, EAST, UP, 3);
            sibling.insert = true;
            sibling.priority = 11;
            sibling.cursor = 14;
            target = pipe.rule(ITEM, EAST, NORTH, 3);
            target.insert = target.extract = true;
            target.insertChannel = 8;
            target.extractChannel = 11;
            target.signalChannel = 5;
            target.priority = -9;
            target.speed = 3;
            target.cursor = 7;
            target.insertFilter.items[0] = ProjectTableGameTests.marked(Items.WHEAT, "seed", 12);
            target.insertFilter.limit = true;
            target.extractFilter.items[1] = new ItemStack(Items.COPPER_INGOT);
            target.extractFilter.deny = true;
            pipe.portsChanged();
            level.setBlockAndUpdate(at, block.computeArms(level, at, pipe.getBlockState()));
            pipe.hardwareChanged(pipe.hardware().with(new ConduitHardware.Key(EAST, ITEM, 11), 2));

            // Turning north onto east maps the west target to north. Neither the primary
            // nor the other rule numbered 3 is the selected destination.
            level.setBlockAndUpdate(bench.at.west().north(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(bench.at.west(), block.defaultBlockState());
            donor = (CopperlineConduitEntity)level.getBlockEntity(bench.at.west());
            source = donor.rule(ITEM, NORTH, WEST, 3);
            source.insert = source.extract = true;
            source.priority = 23;
            source.roundRobin = false;
            source.selfFeed = true;
            source.control = ConduitPort.Control.ALWAYS;
            source.signalChannel = 12;
            donor.portsChanged();
            copy(FACE_DOMAIN, ITEM);
            player.setItemInHand(MAIN_HAND, tool);
            menu = sides(player);
            expected = target.save(level.registryAccess());
            siblingBefore = sibling.save(level.registryAccess());
            routes = List.copyOf(pipe.routes(ITEM, EAST));
            installed = pipe.hardware().installed();
            revision = pipe.portRevision();
        }

        void copy(ConduitClipboard.Scope scope, ConduitDomain domain) {
            tool.set(ToolmakingContent.CONDUIT_CLIP.get(),
                    ConduitClipboard.copy(donor, scope, NORTH, domain, h.getLevel().registryAccess()));
        }

        ProjectTableMenu sides(ServerPlayer who) {
            var opened = bench.open(who);
            h.assertTrue(opened.clickMenuButton(who, ProjectTableMenu.SIDES), "could not enter Item sides");
            return opened;
        }

        Selection read(ServerPlayer who, ProjectTableMenu opened) {
            return read(who, opened, StationExplorer.Rule.of(EAST, target));
        }

        Selection read(ServerPlayer who, ProjectTableMenu opened, StationExplorer.Rule wanted) {
            var branch = opened.pos().equals(bench.at) ? EAST : NORTH;
            var request = new StationExplorer.Request(opened.containerId, ++serial, opened.front(), branch);
            var page = opened.explorer.edits.open(who, opened, request, tracked);
            var node = page.scene().at(BlockPos.ZERO.relative(branch));
            h.assertTrue(node != null, "station could not reach the shared pipe");
            int n = page.scene().nodes().indexOf(node);
            int i = node.rules().indexOf(wanted);
            h.assertTrue(page.view() != 0 && i >= 0 && page.canEdit(n, i), "missing writable rule " + wanted);
            return new Selection(page.view(), n, i);
        }

        Reply send(long token, int fields) {
            var request = new Request(menu.containerId, selection.view(), selection.node(), selection.rule(), token, fields);
            return menu.explorer.edits.clipboard.handle(player, menu, request, tracked);
        }

        Reply preview() {
            selection = read(player, menu);
            return send(0, 0);
        }

        long ready() {
            var reply = preview();
            h.assertTrue(reply.status() == PREVIEW && reply.token() != 0 && reply.selectable() == ALL
                    && reply.view() == selection.view() && reply.menuId() == menu.containerId
                    && reply.before().equals(new Settings(-9, true, false, ConduitPort.Control.WITHOUT_SIGNAL))
                    && reply.copied().equals(new Settings(23, false, true, ConduitPort.Control.ALWAYS)),
                    "incorrect preview " + reply);
            check(false);
            return reply.token();
        }

        void reject(Reply reply) {
            h.assertTrue(reply.status() != PREVIEW && reply.status() != APPLIED && reply.status() != BUSY,
                    "expected a refusal within the scan budget " + reply);
        }

        void check(boolean changed) {
            var registry = h.getLevel().registryAccess();
            h.assertTrue(expected.equals(target.save(registry)) && siblingBefore.equals(sibling.save(registry))
                    && pipe.routes(ITEM, EAST).equals(routes) && target.cursor == 7 && sibling.cursor == 14
                    && pipe.hardware().installed().equals(installed)
                    && (changed ? pipe.portRevision() > revision : pipe.portRevision() == revision),
                    "wrong field, sibling, cursor, hardware or revision " + target.save(registry));
        }
    }

    private record Editor(Rig rig, ServerPlayer player, ProjectTableMenu menu) {
        Apply propose(Field field, int value) {
            return rig.read(player, menu).edit(menu, field, value);
        }

        Verdict submit(Apply edit) {
            return menu.explorer.edits.apply(player, menu, edit, rig.tracked);
        }
    }

    // Two station addresses and two views of the same east arm, north target, rule 3.
    private static void onRoutingTick(GameTestHelper h, int delay, BiConsumer<Rig, Editor> race) {
        onEditTick(h, delay, () -> {
            var r = new Rig(h, true);
            var barrel = (BarrelBlockEntity)h.getLevel().getBlockEntity(r.barrel);
            var stock = ProjectTableGameTests.marked(Items.IRON_INGOT, "source", 17);
            barrel.setItem(0, stock.copy());
            var at = r.pipe.getBlockPos().south();
            var peer = r.bench.viewer("Peer");
            var menu = new ProjectTableMenu(2, peer.getInventory(), (ProjectTableEntity)h.getLevel().getBlockEntity(at));
            peer.containerMenu = menu;
            menu.broadcastChanges();
            h.assertTrue(menu.clickMenuButton(peer, ProjectTableMenu.SIDES), "second station could not enter Item sides");
            race.accept(r, new Editor(r, peer, menu));
            r.check(true);
            h.assertTrue(ItemStack.matches(stock, barrel.getItem(0)), "editing routing changed the barrel stock");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void directRoutingRevokesClipboardAtAnotherStation(GameTestHelper h) {
        onRoutingTick(h, 12, (r, peer) -> {
            long token = r.ready();
            var spent = r.selection.edit(r.menu, Field.ROUTING, 0);
            h.assertTrue(r.menu.explorer.edits.apply(r.player, r.menu, spent, r.tracked) == Verdict.STALE,
                    "clipboard preview left a direct edit right");
            var nearest = peer.propose(Field.ROUTING, 0);
            h.assertTrue(peer.submit(nearest) == Verdict.APPLIED, "direct routing refused");
            r.expected.putBoolean("RoundRobin", false);
            h.assertTrue(peer.submit(nearest) == Verdict.STALE && r.send(token, ROUTING | SELF_FEED).status() == STALE
                    && r.pipe.portRevision() == r.revision + 1, "replay or stale clipboard changed the winner");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipboardRoutingWinsUntilTheOtherStationRefreshes(GameTestHelper h) {
        onRoutingTick(h, 13, (r, peer) -> {
            var old = peer.propose(Field.ROUTING, 0);
            long token = r.ready();
            h.assertTrue(r.send(token, ROUTING).status() == APPLIED, "clipboard routing refused");
            r.expected.putBoolean("RoundRobin", false);
            h.assertTrue(peer.submit(old) == Verdict.STALE && r.pipe.portRevision() == r.revision + 1,
                    "stale routing accepted after clipboard commit");
            r.check(true);
            var fresh = peer.propose(Field.ROUTING, 1);
            h.assertTrue(fresh.view() != old.view() && peer.submit(fresh) == Verdict.APPLIED
                    && peer.submit(old) == Verdict.STALE && r.pipe.portRevision() == r.revision + 2,
                    "fresh round robin refused after clipboard commit");
            r.expected.remove("RoundRobin");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void insertionChangesInvalidatePendingRoutingOnTheSameRule(GameTestHelper h) {
        onRoutingTick(h, 14, (r, peer) -> {
            var local = new Editor(r, r.player, r.menu);
            var old = peer.propose(Field.ROUTING, 0);
            h.assertTrue(local.submit(local.propose(Field.TO, 14)) == Verdict.APPLIED
                    && peer.submit(old) == Verdict.STALE, "channel edit did not revoke routing");
            r.expected.putByte("InsertChannel", (byte)14);
            r.check(true);
            var refreshed = peer.propose(Field.ROUTING, 0);
            h.assertTrue(local.submit(local.propose(Field.PRIORITY, 42)) == Verdict.APPLIED
                    && peer.submit(refreshed) == Verdict.STALE && r.pipe.portRevision() == r.revision + 2,
                    "priority edit did not revoke routing");
            r.expected.putInt("Priority", 42);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void restoringRoutingDoesNotReviveChannelOrPriorityEdits(GameTestHelper h) {
        onRoutingTick(h, 15, (r, peer) -> {
            var local = new Editor(r, r.player, r.menu);
            var other = r.bench.viewer("Other");
            var second = new Editor(r, other, r.sides(other));
            var channel = local.propose(Field.TO, 14);
            var priority = second.propose(Field.PRIORITY, 42);
            h.assertTrue(peer.submit(peer.propose(Field.ROUTING, 0)) == Verdict.APPLIED && !r.target.roundRobin
                    && peer.submit(peer.propose(Field.ROUTING, 1)) == Verdict.APPLIED && r.target.roundRobin,
                    "could not change and restore routing");
            h.assertTrue(local.submit(channel) == Verdict.STALE && second.submit(priority) == Verdict.STALE
                    && r.pipe.portRevision() == r.revision + 2, "restoring routing revived an old edit");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void priorityOnlyUsesTheRotatedRuleAndCannotReplay(GameTestHelper h) {
        onEditTick(h, 1, r -> {
            long token = r.ready();
            h.assertTrue(r.send(token, PRIORITY).status() == APPLIED, "priority refused");
            r.expected.putInt("Priority", 23);
            r.check(true);
            long after = r.pipe.portRevision();
            r.reject(r.send(token, ALL));
            r.check(true);
            h.assertTrue(r.pipe.portRevision() == after, "replay changed the revision");
            var next = r.preview();
            h.assertTrue(next.status() == PREVIEW && next.selectable() == (ALL & ~PRIORITY),
                    "matching priority stayed selectable");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void offhandToolAppliesAllSupportedFieldsWithoutPastingTheFace(GameTestHelper h) {
        onEditTick(h, 2, r -> {
            r.player.setItemInHand(MAIN_HAND, new ItemStack(Items.STICK));
            r.player.setItemInHand(OFF_HAND, r.tool);
            long token = r.ready();
            h.assertTrue(r.send(token, ALL).status() == APPLIED, "offhand clipboard refused");
            r.expected.putInt("Priority", 23);
            r.expected.putBoolean("RoundRobin", false);
            r.expected.putBoolean("SelfFeed", true);
            r.expected.putString("Control", "ALWAYS");
            r.check(true);
            h.assertTrue(ConduitClipboard.clip(r.tool).equals(ConduitClipboard.copy(r.donor, FACE_DOMAIN, NORTH,
                    ITEM, h.getLevel().registryAccess())), "apply changed the source clip");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void absentAndUnmatchedClipsCannotFallBackToAnotherRule(GameTestHelper h) {
        onEditTick(h, 3, r -> {
            r.player.setItemInHand(MAIN_HAND, OmniToolGameTests.fresh());
            r.player.setItemInHand(OFF_HAND, r.tool);
            r.reject(r.preview()); // The main Omni-Tool wins even with no clip.
            r.copy(FACE_DOMAIN, FLUID);
            r.player.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            r.reject(r.preview());
            r.copy(DOMAIN, ITEM); // Whole-domain clips map east to east, never turn the north rule.
            r.reject(r.preview());
            r.check(false);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void competingChannelEditWinsAgainstAnEarlierClipboardPreview(GameTestHelper h) {
        onEditTick(h, 4, r -> {
            long token = r.ready();
            var other = r.bench.viewer("Peer");
            var menu = r.sides(other);
            var peer = r.read(other, menu);
            var edit = peer.edit(menu, Field.TO, 14);
            h.assertTrue(menu.explorer.edits.apply(other, menu, edit, r.tracked) == Verdict.APPLIED,
                    "peer channel edit failed");
            r.expected.putByte("InsertChannel", (byte)14);
            r.reject(r.send(token, ALL));
            r.check(true);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void restoringPriorityDoesNotReviveAnEarlierClipboardPreview(GameTestHelper h) {
        onEditTick(h, 10, r -> {
            long token = r.ready();
            var peer = r.bench.viewer("Peer");
            var menu = r.sides(peer);
            for (int value : new int[]{14, -9}) {
                var edit = r.read(peer, menu).edit(menu, Field.PRIORITY, value);
                h.assertTrue(menu.explorer.edits.apply(peer, menu, edit, r.tracked) == Verdict.APPLIED
                        && r.target.priority == value, "peer did not set priority " + value);
            }
            long revision = r.pipe.portRevision();
            h.assertTrue(r.send(token, PRIORITY).status() == STALE && r.pipe.portRevision() == revision,
                    "restored priority revived a stale clipboard preview");
            r.check(true);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipboardPriorityWinsUntilTheOtherEditorRefreshes(GameTestHelper h) {
        onEditTick(h, 11, r -> {
            var peer = r.bench.viewer("Peer");
            var menu = r.sides(peer);
            var old = r.read(peer, menu).edit(menu, Field.PRIORITY, -42);
            long token = r.ready();
            h.assertTrue(r.send(token, PRIORITY).status() == APPLIED, "clipboard priority refused");
            r.expected.putInt("Priority", 23);
            long revision = r.pipe.portRevision();
            h.assertTrue(menu.explorer.edits.apply(peer, menu, old, r.tracked) == Verdict.STALE
                    && r.pipe.portRevision() == revision, "stale priority overrode a clipboard edit");
            r.check(true);
            var fresh = r.read(peer, menu).edit(menu, Field.PRIORITY, -42);
            h.assertTrue(fresh.view() != old.view()
                    && menu.explorer.edits.apply(peer, menu, fresh, r.tracked) == Verdict.APPLIED,
                    "fresh priority refused after competing edit");
            r.expected.putInt("Priority", -42);
            r.check(true);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void identicalLookingEndpointReplacementRevokesThePreview(GameTestHelper h) {
        onEditTick(h, 5, r -> {
            long token = r.ready();
            var level = h.getLevel();
            var previous = level.getBlockEntity(r.barrel);
            var state = level.getBlockState(r.barrel);
            var replacement = new BarrelBlockEntity(r.barrel, state);
            level.setBlockEntity(replacement);
            h.assertTrue(level.getBlockEntity(r.barrel) == replacement && previous != replacement
                    && level.getBlockState(r.barrel) == state, "barrel replacement failed");
            r.reject(r.send(token, ALL));
            r.check(false);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void lostTrackingAndRevokedWriteAccessBothPreventApply(GameTestHelper h) {
        onEditTick(h, 6, r -> {
            long first = r.ready();
            r.tracked = pos -> !pos.equals(r.barrel);
            r.reject(r.send(first, ALL));
            r.check(false);
            r.tracked = pos -> true;
            long next = r.ready();
            r.player.getAbilities().mayBuild = false;
            r.reject(r.send(next, ALL));
            r.check(false);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void anotherToolOrAChangedClipCannotReuseThePreview(GameTestHelper h) {
        onEditTick(h, 7, r -> {
            long first = r.ready();
            var replacement = OmniToolGameTests.fresh();
            replacement.set(ToolmakingContent.CONDUIT_CLIP.get(), ConduitClipboard.clip(r.tool));
            r.player.setItemInHand(MAIN_HAND, replacement);
            r.reject(r.send(first, ALL));
            r.check(false);
            r.player.setItemInHand(MAIN_HAND, r.tool);
            long next = r.ready();
            r.source.priority++;
            r.donor.portsChanged();
            r.copy(FACE_DOMAIN, ITEM);
            r.reject(r.send(next, ALL));
            r.check(false);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void invalidMaskAndCancellationCannotApplyAnyField(GameTestHelper h) {
        onEditTick(h, 8, r -> {
            long first = r.ready();
            r.reject(r.send(first, PRIORITY | 16));
            r.check(false);
            long next = r.ready();
            r.reject(r.send(next, 0));
            r.reject(r.send(next, PRIORITY));
            long delayed = r.ready();
            r.reject(r.send(CANCEL_PENDING, 0));
            r.reject(r.send(delayed, PRIORITY));
            r.check(false);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fluidExtractionRejectsMixedMaskThenAcceptsOnlySelfFeed(GameTestHelper h) {
        onEditTick(h, 9, r -> {
            var level = h.getLevel();
            var at = r.pipe.getBlockPos();
            level.setBlockAndUpdate(at.south(), AllBlocks.FLUID_TANK.getDefaultState());
            var fluid = r.pipe.port(FLUID, SOUTH);
            fluid.extract = true;
            fluid.extractChannel = 5;
            r.pipe.portsChanged();
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().computeArms(level, at, r.pipe.getBlockState()));
            var source = r.donor.port(FLUID, NORTH);
            source.insert = source.extract = source.selfFeed = true;
            source.priority = 23;
            r.donor.portsChanged();
            r.copy(FACE_DOMAIN, FLUID);
            var registry = level.registryAccess();
            var before = fluid.save(registry);
            var revision = r.pipe.portRevision();
            var wanted = StationExplorer.Rule.of(SOUTH, fluid);
            r.selection = r.read(r.player, r.menu, wanted);
            var preview = r.send(0, 0);
            h.assertTrue(preview.status() == PREVIEW && preview.selectable() == SELF_FEED,
                    "insertion priority offered on extract-only fluid rule " + preview);
            r.reject(r.send(preview.token(), SELF_FEED | PRIORITY));
            h.assertTrue(before.equals(fluid.save(registry)) && r.pipe.portRevision() == revision,
                    "partially applied the mixed selection");
            r.selection = r.read(r.player, r.menu, wanted);
            var fresh = r.send(0, 0);
            h.assertTrue(fresh.status() == PREVIEW && r.send(fresh.token(), SELF_FEED).status() == APPLIED,
                    "valid fluid selection refused");
            before.putBoolean("SelfFeed", true);
            h.assertTrue(before.equals(fluid.save(registry)), "changed fluid settings outside the selection");
            r.check(true);
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipboardPacketsCarryOnlyIndicesAndSettings(GameTestHelper h) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            var request = new Request(513, Long.MAX_VALUE, 31, 23, 37, ALL);
            var result = new Reply(513, Long.MAX_VALUE, 37, PREVIEW, ALL,
                    new Settings(-99, true, false, ConduitPort.Control.ALWAYS),
                    new Settings(99, false, true, ConduitPort.Control.WITH_SIGNAL));
            var refusal = request.result(STALE);
            Request.CODEC.encode(buf, request);
            Reply.CODEC.encode(buf, result);
            Reply.CODEC.encode(buf, refusal);
            h.assertTrue(buf.readableBytes() < 80 && request.equals(Request.CODEC.decode(buf))
                    && result.equals(Reply.CODEC.decode(buf)) && refusal.equals(Reply.CODEC.decode(buf))
                    && !buf.isReadable(), "incorrect or oversized clipboard exchange");
        } finally {
            buf.release();
        }
        h.succeed();
    }
}
