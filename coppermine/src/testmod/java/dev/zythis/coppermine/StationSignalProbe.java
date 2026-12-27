package dev.zythis.coppermine;

import dev.zythis.coppermine.StationUpgradeBatchGameTests.Rig;
import dev.zythis.coppermine.StationUpgradeOrder.*;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;
import static dev.zythis.coppermine.StationUpgradeOrder.Operation.*;
import static dev.zythis.coppermine.StationUpgradeOrder.State.*;

/** Disposable #641 qualification. No network refresh, payment gate change or transport patch. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationSignalProbe {
    @GameTest(template = "test_room", batch = "station_signal_first20", timeoutTicks = 650)
    public static void first20(GameTestHelper h) { new Trial(h, true, 20).run(); }

    @GameTest(template = "test_room", batch = "station_signal_last20", timeoutTicks = 650)
    public static void last20(GameTestHelper h) { new Trial(h, false, 20).run(); }

    @GameTest(template = "test_room", batch = "station_signal_first10", timeoutTicks = 650)
    public static void first10(GameTestHelper h) { new Trial(h, true, 10).run(); }

    @GameTest(template = "test_room", batch = "station_signal_last10", timeoutTicks = 650)
    public static void last10(GameTestHelper h) { new Trial(h, false, 10).run(); }

    @GameTest(template = "test_room", batch = "station_signal_first5", timeoutTicks = 650)
    public static void first5(GameTestHelper h) { new Trial(h, true, 5).run(); }

    @GameTest(template = "test_room", batch = "station_signal_last5", timeoutTicks = 650)
    public static void last5(GameTestHelper h) { new Trial(h, false, 5).run(); }

    private static final class Trial {
        final Rig r;
        final GameTestHelper h;
        final StationUpgradeGameTests.Desk d;
        final ServerLevel level;
        final boolean first;
        final int period;
        final CopperlineConduitEntity gated;
        final ConduitPort pull;
        final BlockPos at;
        final long origin;
        final String id;
        Report listing, quote;
        int direct, current, paid;
        long revision;
        ChannelSwitchEntity panel;
        final TreeMap<Integer, Runnable> steps = new TreeMap<>();
        long tickStart = Long.MIN_VALUE, tickStamp, tickEnd;
        int preSignal, postSignal;
        boolean automatic;

        // Distinguish a live player's menu tick before the GameTest callback from a manual broadcast.
        void observe() {
            Consumer<PlayerTickEvent.Pre> before = event -> {
                if (event.getEntity() != d.player || !r.batch.running()) return;
                tickStart = level.getGameTime();
                tickStamp = stamp();
                preSignal = signal();
                automatic = false;
            };
            Consumer<PlayerTickEvent.Post> after = event -> {
                if (event.getEntity() != d.player || tickStart != level.getGameTime()) return;
                tickEnd = stamp();
                postSignal = signal();
                automatic = true;
            };
            NeoForge.EVENT_BUS.addListener(before);
            NeoForge.EVENT_BUS.addListener(after);
            h.testInfo.addListener(new GameTestListener() {
                void release() {
                    NeoForge.EVENT_BUS.unregister(before);
                    NeoForge.EVENT_BUS.unregister(after);
                }
                @Override public void testStructureLoaded(GameTestInfo info) {}
                @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { release(); }
                @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { release(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) {
                    release();
                }
            });
        }

        Trial(GameTestHelper h, boolean first, int period) {
            this.h = h;
            this.first = first;
            this.period = period;
            r = new Rig(h);
            d = r.desk;
            level = h.getLevel();
            origin = level.getGameTime();
            gated = first ? r.lower : r.upper;
            at = gated.getBlockPos();
            pull = first ? r.line.pull : r.upper.port(KEY.domain(), KEY.arm());
            pull.speed = period == 20 ? 5 : period == 10 ? 6 : 7;
            pull.control = ConduitPort.Control.WITHOUT_SIGNAL;
            pull.signalChannel = -1;
            gated.portsChanged();
            id = (first ? "first" : "last") + period;
            check(!StationUpgradeOrder.enabled() && pull.itemInterval() == period && pull.itemBatch() == 64,
                    "fixture/gate mismatch");
        }

        void check(boolean ok, String why) {
            h.assertTrue(ok, id + " +" + (level.getGameTime() - origin) + " " + why);
        }

        void after(int offset, Runnable test) {
            // Confirmation precedes the first broadcast when the experiment specifies the same tick.
            steps.merge(offset, test, (a, b) -> () -> { a.run(); b.run(); });
        }

        long stamp() { return ConduitRedstone.refreshedAt(level, at); }
        int signal() { return pull.signalChannel == -1 ? (level.hasNeighborSignal(at) ? 15 : 0)
                : ConduitRedstone.sampledLevel(level, at, 5); }

        void log(String phase, String state) {
            System.out.println("TRACE641 " + id + " " + (level.getGameTime() - origin) + " " + phase
                    + " " + signal() + " " + state + " " + d.balance() + " " + paid
                    + " " + Math.floorMod(level.getGameTime() + at.asLong(), period)
                    + " " + (stamp() == Long.MIN_VALUE ? "never" : level.getGameTime() - stamp()));
        }

        // A bit identifies one paid key. Never infer payments from the server receipt alone.
        void balance(int mask) {
            check(d.balance() == 3 - Integer.bitCount(mask), "wanted mask " + mask + ", balance " + d.balance()
                    + ", progress " + r.batch.progress());
            r.check(mask & 1, mask >> 1 & 1, mask >> 2 & 1, 3 - Integer.bitCount(mask));
            check(d.balance() == 3 - Integer.bitCount(mask) && d.menu.getCarried().isEmpty()
                    && d.player.inventoryMenu.getCarried().isEmpty()
                    && r.lower.hardware().installed().size() + r.upper.hardware().installed().size()
                            == Integer.bitCount(mask)
                    && level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)).stream()
                            .noneMatch(e -> e.getItem().is(WaterMillContent.gearStage())), "stage escaped");
            paid = mask;
        }

        Report send(Operation op, long token, long mask, State expected, String phase) {
            long before = stamp();
            var order = d.menu.order;
            var reply = order.accept(d.player, d.menu, order.request(d.menu.containerId, op, token, mask, false),
                    d::tracked);
            check(stamp() == before, "operation refreshed the channel");
            balance(paid);
            log(phase, reply == null ? "null" : reply.state().name());
            check(reply != null && reply.state() == expected, phase + " expected " + expected + " got " + reply);
            return reply;
        }

        void survey(String name, int input) {
            check(signal() == input, "survey expected " + input + " got " + signal());
            long before = stamp();
            var page = d.read(0, -1);
            check(before == stamp(), "Explorer refreshed the signal");
            listing = send(SURVEY, page.cursor(), 0, LIST, name + ".survey");
            var rows = listing.survey().rows();
            check(listing.survey().complete() && rows.size() == 3, "partial survey");
            var row = rows.get(first ? 0 : 2);
            check(row.offset().equals(at.subtract(d.menu.pos())) && row.arm() == KEY.arm()
                    && row.color() == KEY.color() && row.configured() && row.unknown() == (input < 0)
                    && row.active() == (input == 0), "unexpected survey " + row);
        }

        void install(String name, int mask, State expected) {
            quote = send(INSTALL, listing.token(), mask, expected, name + ".quote");
            check((quote.token() != 0) == (expected == QUOTE), "quote token");
        }

        void begin(String name, int count, State expected) {
            var receipt = send(CONFIRM, quote.token(), 0, expected, name + ".confirm");
            check(receipt.completed() == 0 && receipt.skipped() == 0 && receipt.remaining() == count
                    && r.batch.running() == (expected == WORKING), "wrong preflight " + receipt);
        }

        void exchange(String name, int mask, int completed, int skipped, int left) {
            var prior = r.batch.progress();
            long before = stamp();
            d.menu.broadcastChanges();
            var p = r.batch.progress();
            check(d.menu.order.advance(d.player, d.menu) == null && stamp() == before, "tick doubled or woke signal");
            balance(mask);
            if (p == prior && tickStart == level.getGameTime() && automatic)
                log(name + ".player", preSignal + "/" + postSignal + "/" + (tickStamp == tickEnd));
            log(name + (p == prior ? ".auto" : ".call"), p.verdict() + "/" + p.completed() + "/"
                    + p.skipped() + "/" + p.remaining());
            check(p.completed() == completed && p.skipped() == skipped && p.remaining() == left
                    && p.verdict() == (skipped > 0 ? ConduitHardwareEdit.Verdict.UNAVAILABLE
                            : left == 0 ? ConduitHardwareEdit.Verdict.CHANGED : ConduitHardwareEdit.Verdict.READY),
                    "incorrect progress " + p);
        }

        void recover(int t, String name, int mask) {
            int count = Integer.bitCount(mask);
            after(t, () -> {
                balance(mask);
                survey(name, pull.signalChannel < 0 ? 0 : -1);
                check(!listing.survey().rows().get(first ? 0 : 2).eligible(true)
                        || pull.signalChannel < 0, "unknown allowed installation");
            });
            after(t + 1, () -> quote = send(RECOVER, listing.token(), mask, QUOTE, name + ".return"));
            after(t + 2, () -> begin(name, count, WORKING));
            int remain = mask;
            for (int i = 1; i <= count; i++) {
                remain &= remain - 1;
                int rest = remain, n = i;
                after(t + i + 1, () -> exchange(name + ".refund" + n, rest, n, 0, count - n));
            }
            after(t + count + 2, () -> {
                send(CONFIRM, quote.token(), 0, CHANGED, name + ".replay");
                balance(0);
            });
        }

        void delayed(int t, String name, boolean defer) {
            after(t, () -> survey(name, 0));
            after(t + period, () -> install(name, 7, QUOTE));
            int confirm = t + 2 * period;
            after(confirm, () -> begin(name, 3, WORKING));
            int turn = confirm + (defer ? 1 : 0);
            if (first && defer) {
                after(turn, () -> exchange(name + ".first", 0, 0, 1, 2));
            } else {
                after(turn, () -> exchange(name + ".first", 1, 1, 0, 2));
                after(turn + 1, () -> exchange(name + ".second", 3, 2, 0, 1));
                after(turn + 2, () -> exchange(name + ".last", first ? 7 : 3, first ? 3 : 2, first ? 0 : 1, 0));
            }
            after(turn + 3, () -> send(CONFIRM, quote.token(), 0, first && !defer ? CHANGED : UNAVAILABLE,
                    name + ".replay"));
            if (!(first && defer)) recover(confirm + 11, name + "Back", first ? 7 : 3);
        }

        void run() {
            observe();
            // Direct control and a real change of direct power without a port edit.
            for (int i = 25; i < 65; i++) after(i, () -> {
                if (ConduitHardwareEdit.inspect(d.player, gated, KEY).usable()) direct++;
            });
            after(65, () -> {
                check(direct == 40, "direct observations " + direct);
                survey("direct", 0);
            });
            after(66, () -> install("direct", 7, QUOTE));
            after(67, () -> { begin("direct", 3, WORKING); exchange("direct.first", 1, 1, 0, 2); });
            after(68, () -> exchange("direct.second", 3, 2, 0, 1));
            after(69, () -> exchange("direct.last", 7, 3, 0, 0));
            recover(76, "directBack", 7);
            after(87, () -> survey("powered", 0));
            after(88, () -> {
                install("powered", 7, QUOTE);
                revision = gated.portRevision();
                level.setBlockAndUpdate(first ? at.below() : at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            });
            after(89, () -> {
                check(signal() == 15 && gated.portRevision() == revision, "power-only control");
                begin("powered", 3, UNAVAILABLE);
                balance(0);
                level.setBlockAndUpdate(first ? at.below() : at.above(), Blocks.AIR.defaultBlockState());
            });
            after(90, () -> {
                pull.signalChannel = 5;
                gated.portsChanged();
                check(ConduitRedstone.channelLoaded(level, at), "channel unloaded");
            });
            for (int i = 116; i < 156; i++) after(i, () -> {
                long before = stamp();
                int value = signal();
                var reading = ConduitHardwareEdit.inspect(d.player, gated, KEY);
                check(before == stamp() && reading.signalUnknown() == (value < 0)
                        && reading.usable() == (value == 0), "read changed signal");
                boolean due = Math.floorMod(level.getGameTime() + at.asLong(), period) == 0;
                check(ConduitRedstone.channelLoaded(level, at) && (before == level.getGameTime()) == due
                        && value == (due ? 0 : -1), "wrong natural phase");
                if (value == 0) current++;
            });
            int t = 160 + Math.floorMod(-origin - at.asLong() - 160, period);
            after(156, () -> {
                log("readings", direct + "/" + current);
                check(current == 40 / period, "channel observations " + current);
            });
            after(t + 1, () -> survey("cold", -1));
            after(t + period, () -> install("cold", 7, UNAVAILABLE));
            after(t + 40, () -> survey("offQuote", 0));
            after(t + 41, () -> install("offQuote", 7, UNAVAILABLE));
            after(t + 80, () -> survey("offConfirm", 0));
            after(t + 80 + period, () -> install("offConfirm", 7, QUOTE));
            after(t + 81 + period, () -> begin("offConfirm", 3, UNAVAILABLE));
            after(t + 82 + period, () -> send(CONFIRM, quote.token(), 0, STALE, "offConfirm.replay"));
            delayed(t + 120, "aligned", false);
            delayed(t + 200, "deferred", true);

            // The gated key by itself can be installed on the sampled tick, then returned while unknown.
            int single = t + 280;
            int bit = first ? 1 : 4;
            after(single, () -> survey("single", 0));
            after(single + period, () -> install("single", bit, QUOTE));
            after(single + 2 * period, () -> {
                begin("single", 1, WORKING);
                exchange("single", bit, 1, 0, 0);
            });
            recover(single + 2 * period + 11, "singleBack", bit);
            after(single + 2 * period + 17, () -> {
                balance(0);
            });

            // Only this final control has an active redstone port. Start with channel 5 off.
            after(545, () -> {
                panel = StationChannelGameTests.switchOn(h, new BlockPos(3, 4, 3), Direction.SOUTH, 5);
                panel.toggle(0);
            });
            after(559, () -> survey("switched", 0));
            after(560, () -> {
                install("switched", 7, QUOTE);
                revision = gated.portRevision();
                panel.toggle(0);
            });
            after(563, () -> {
                check(signal() == 15 && stamp() == level.getGameTime() && gated.portRevision() == revision,
                        "expected a live changed signal, no port edit");
                begin("switched", 3, UNAVAILABLE);
                balance(0);
                log("finished", "OK");
                h.succeed();
            });
            steps.forEach((offset, test) -> h.runAfterDelay(offset, () -> {
                check(level.getGameTime() == origin + offset, "tick drift at " + offset);
                test.run();
            }));
        }
    }
}
