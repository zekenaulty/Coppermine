    private static final ConduitHardware.Key KEY = new ConduitHardware.Key(EAST, ITEM, 11);

    private record Local(ServerPlayer who, ConduitStageSession session) {
        static Local open(Rig r) {
            var who = ConduitWorldGameTests.actor(r.h, r.pipe.getBlockPos().south(2));
            who.getInventory().setItem(2, ConduitHardware.stage());
            ConduitMenu.open(who, r.pipe, EAST);
            return new Local(who, ((ConduitMenu) who.containerMenu).stages);
        }

        java.util.UUID pending(Rig r, boolean buying) {
            var key = session.select(who, EAST.ordinal(), 0, 11);
            r.h.assertTrue(key != null && key.reading().installed() == r.pipe.hardware().count(KEY), "wrong key");
            if (buying && key.reading().signalUnknown()) {
                var level = r.h.getLevel();
                var at = r.pipe.getBlockPos();
                var stamp = ConduitRedstone.refreshedAt(level, at);
                var old = session.preview(who, EAST.ordinal(), 0, 11, ConduitHardwareEdit.Action.INSTALL);
                r.h.assertTrue(!key.reading().usable() && old.verdict() == ConduitHardwareEdit.Verdict.UNAVAILABLE
                        && old.token() == null && ConduitRedstone.refreshedAt(level, at) == stamp, "unknown signal guessed");
                System.out.println("COLD configured=" + key.reading().configured() + " signalUnknown=true install=" + old.verdict());
                // Fixture simulates a normal poll. Neither menu should trigger it.
                ConduitRedstone.refresh(level, at);
                var current = session.select(who, EAST.ordinal(), 0, 11);
                r.h.assertTrue(current != null && current.reading().usable() && !current.reading().signalUnknown(),
                        "no live source after external sample");
            }
            var kind = buying ? ConduitHardwareEdit.Action.INSTALL : ConduitHardwareEdit.Action.RECOVER;
            var quote = session.preview(who, EAST.ordinal(), 0, 11, kind);
            r.h.assertTrue(quote.verdict() == ConduitHardwareEdit.Verdict.READY && quote.token() != null,
                    "unavailable selection " + quote.verdict());
            return quote.token();
        }

        void counts(Rig r, int bag, int held, boolean changed, int revisions) {
            var regs = r.h.getLevel().registryAccess();
            var expected = r.expected.copy();
            if (changed) expected.putInt("Priority", 23);
            r.h.assertTrue(r.pipe.hardware().count(KEY) == held && r.pipe.hardware().installed().size() == 1
                    && who.getInventory().countItem(WaterMillContent.gearStage()) == bag
                    && r.player.getInventory().countItem(WaterMillContent.gearStage()) == 0
                    && r.pipe.portRevision() == r.revision + revisions, "payment or revision");
            r.h.assertTrue(r.pipe.routes(ITEM, EAST).equals(r.routes) && r.target.cursor == 7 && r.sibling.cursor == 14
                    && expected.equals(r.target.save(regs)) && r.siblingBefore.equals(r.sibling.save(regs)), "changed other fields");
            r.h.assertTrue(ConduitClipboard.clip(r.tool).equals(ConduitClipboard.copy(r.donor, FACE_DOMAIN, NORTH,
                    ITEM, regs)), "held clip changed");
        }
    }

    private static void compete(GameTestHelper h, int delay, boolean localFirst, boolean install, boolean undo) {
        onEditTick(h, delay, r -> {
            var local = Local.open(r);
            long token = r.ready();
            var id = local.pending(r, install);
            local.counts(r, 1, 2, false, 0);
            var moved = ConduitHardwareEdit.Verdict.CHANGED;
            var stale = ConduitHardwareEdit.Verdict.STALE;
            int change = install ? 1 : -1;
            int ending = localFirst && !undo ? change : 0;
            int version = undo ? 2 : 1;
            Status clipboard;
            ConduitHardwareEdit.Verdict stage;
            if (localFirst) {
                stage = local.session.confirm(local.who, id);
                h.assertTrue(stage == moved, "valid local quote refused " + stage);
                local.counts(r, 1-change, 2+change, false, 1);
                if (undo) {
                    var opposite = local.pending(r, !install);
                    h.assertTrue(local.session.confirm(local.who, opposite) == moved, "return to same count");
                }
                clipboard = r.send(token, PRIORITY).status();
                h.assertTrue(clipboard == STALE, "old clipboard proposal " + clipboard);
            } else {
                clipboard = r.send(token, PRIORITY).status();
                h.assertTrue(clipboard == APPLIED, "clipboard refused " + clipboard);
                stage = local.session.confirm(local.who, id);
                h.assertTrue(stage == stale, "old local proposal " + stage);
            }
            h.assertTrue(r.send(token, PRIORITY).status() == STALE && local.session.confirm(local.who, id) == stale,
                    "repeat changed stock or selection");
            local.counts(r, 1-ending, 2+ending, !localFirst, version);
            if (!localFirst) {
                var fresh = local.pending(r, install);
                h.assertTrue(local.session.confirm(local.who, fresh) == moved, "fresh local blocked");
                local.counts(r, 1-change, 2+change, true, 2);
            }
            System.out.println("PAIRED install=" + install + " undo=" + undo + " localFirst=" + localFirst
                    + " local=" + stage + " clipboard=" + clipboard + " revised=" + version
                    + " beforeRefresh=" + (1-ending) + "/" + (2+ending));
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipBeforeInstall(GameTestHelper h) { compete(h, 1, false, true, false); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void clipBeforeReturn(GameTestHelper h) { compete(h, 2, false, false, false); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void installBeforeClip(GameTestHelper h) { compete(h, 3, true, true, false); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void returnBeforeClip(GameTestHelper h) { compete(h, 4, true, false, false); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void installThenReturnBeforeClip(GameTestHelper h) { compete(h, 5, true, true, true); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void returnThenInstallBeforeClip(GameTestHelper h) { compete(h, 6, true, false, true); }

    @GameTest(template = "test_room", batch = BATCH)
    public static void cancelledClipLeavesLocalReady(GameTestHelper h) {
        onEditTick(h, 7, r -> {
            var local = Local.open(r);
            long token = r.ready();
            var id = local.pending(r, false);
            h.assertTrue(r.send(CANCEL_PENDING, 0).status() == STALE && r.send(token, PRIORITY).status() == STALE,
                    "cancelled clipboard applied");
            local.counts(r, 1, 2, false, 0);
            h.assertTrue(local.session.confirm(local.who, id) == ConduitHardwareEdit.Verdict.CHANGED, "local blocked");
            local.counts(r, 2, 1, false, 1);
            System.out.println("PAIRED cancel clip=STALE local=CHANGED split=2/1");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refusedLocalReturnLeavesClipboardReady(GameTestHelper h) {
        onEditTick(h, 8, r -> {
            var local = Local.open(r);
            long token = r.ready();
            var id = local.pending(r, false);
            var items = local.who.getInventory().items;
            for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.STONE, 64));
            items.set(2, ConduitHardware.stage().copyWithCount(64));
            h.assertTrue(local.session.confirm(local.who, id) == ConduitHardwareEdit.Verdict.NO_SPACE,
                    "return without space");
            local.counts(r, 64, 2, false, 0);
            h.assertTrue(r.send(token, PRIORITY).status() == APPLIED, "no-op damaged clipboard lease");
            local.counts(r, 64, 2, true, 1);
            System.out.println("PAIRED refusal local=NO_SPACE clip=APPLIED split=64/2");
        });
    }

    private static final class PhaseProbe implements GameTestListener {
        final Rig rig;
        final Local local;
        final int channel, interval;
        final StringBuilder inside = new StringBuilder(), after = new StringBuilder();
        final Consumer<LevelTickEvent.Post> listener;
        boolean closed;
        long lastTick = -1;

        PhaseProbe(GameTestHelper h, boolean direct, int speed) {
            rig = new Rig(h);
            local = Local.open(rig);
            rig.pipe.port(ITEM, WEST).extract = false;
            rig.target.signalChannel = channel = direct ? -1 : 5;
            rig.target.speed = speed;
            interval = rig.target.itemInterval();
            rig.pipe.portsChanged();
            listener = event -> {
                if (closed || event.getLevel() != h.getLevel() || after.length() >= 40 || inside.length() == 0) return;
                long now = h.getLevel().getGameTime();
                if (lastTick == now) return;
                lastTick = now;
                after.append(read());
            };
            h.testInfo.addListener(this);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, listener);
        }

        char read() {
            var level = rig.h.getLevel();
            var at = rig.pipe.getBlockPos();
            long before = ConduitRedstone.refreshedAt(level, at);
            var key = local.session.select(local.who, EAST.ordinal(), 0, 11);
            if (key == null || !key.reading().configured() || key.reading().installed() != 2) return 'X';
            var q = local.session.preview(local.who, EAST.ordinal(), 0, 11, ConduitHardwareEdit.Action.INSTALL);
            if (ConduitRedstone.refreshedAt(level, at) != before) return '!';
            if (q.verdict() == ConduitHardwareEdit.Verdict.READY && q.token() != null && key.reading().usable()
                    && !key.reading().signalUnknown()) return 'Y';
            if (q.verdict() == ConduitHardwareEdit.Verdict.UNAVAILABLE && q.token() == null && !key.reading().usable()
                    && key.reading().signalUnknown()) return '-';
            return '?';
        }

        void run(GameTestHelper h) {
            var seq = h.startSequence().thenIdle(25);
            for (int i = 0; i < 40; i++) seq.thenIdle(1).thenExecute(() -> inside.append(read()));
            seq.thenIdle(2).thenExecute(() -> {
                int both1 = 0, both5 = 0, both10 = 0, both20 = 0;
                for (int i = 0; i < 20; i++) if (after.charAt(i) == 'Y') {
                    if (after.charAt(i+1) == 'Y') both1++;
                    if (after.charAt(i+5) == 'Y') both5++;
                    if (after.charAt(i+10) == 'Y') both10++;
                    if (after.charAt(i+20) == 'Y') both20++;
                }
                System.out.println("TIMING channel=" + channel + " interval=" + interval + " inside=" + inside
                        + " after=" + after + " paired1_5_10_20=" + both1 + "/" + both5 + "/" + both10 + "/" + both20);
                h.assertTrue(inside.toString().matches("[-Y]{40}") && after.toString().matches("[-Y]{40}"), "unusable fixture");
                h.assertTrue(local.who.getInventory().countItem(WaterMillContent.gearStage()) == 1
                        && rig.pipe.hardware().count(KEY) == 2, "preview charged");
                if (channel < 0) h.assertTrue(inside.indexOf("-") < 0 && after.indexOf("-") < 0, "direct signal stale");
            }).thenSucceed();
        }

        private void close() {
            if (closed) return;
            closed = true;
            NeoForge.EVENT_BUS.unregister(listener);
            local.session.clear();
            rig.target.extract = false;
            rig.pipe.portsChanged();
        }

        @Override public void testStructureLoaded(GameTestInfo info) {}
        @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo prev, GameTestInfo next, GameTestRunner runner) { close(); }
    }

    @GameTest(template = "test_room", batch = "stage_poll_638")
    public static void signalDirect(GameTestHelper h) { new PhaseProbe(h, true, 3).run(h); }

    @GameTest(template = "test_room", batch = "stage_poll_638")
    public static void signalTwenty(GameTestHelper h) { new PhaseProbe(h, false, 3).run(h); }

    @GameTest(template = "test_room", batch = "stage_poll_638")
    public static void signalTen(GameTestHelper h) { new PhaseProbe(h, false, 6).run(h); }

    @GameTest(template = "test_room", batch = "stage_poll_638")
    public static void signalFive(GameTestHelper h) { new PhaseProbe(h, false, 7).run(h); }

    private static final class Delayed implements GameTestListener {
        final Rig rig;
        final Local local;
        final Consumer<LevelTickEvent.Post> listener;
        final boolean direct;
        final int interval, delay;
        long start = -1;
        int elapsed;
        boolean closed, changedStamp;
        java.util.UUID id;
        ConduitHardwareEdit.Verdict result, replay;

        Delayed(GameTestHelper h, boolean direct, int speed, int delay) {
            this.direct = direct;
            this.delay = delay;
            rig = new Rig(h);
            local = Local.open(rig);
            rig.pipe.port(ITEM, WEST).extract = false;
            rig.target.signalChannel = direct ? -1 : 5;
            rig.target.speed = speed;
            interval = rig.target.itemInterval();
            rig.pipe.portsChanged();
            listener = event -> {
                var level = h.getLevel();
                if (closed || event.getLevel() != level || result != null) return;
                var at = rig.pipe.getBlockPos();
                long now = level.getGameTime(), stamp = ConduitRedstone.refreshedAt(level, at);
                if (id == null) {
                    var key = local.session.select(local.who, EAST.ordinal(), 0, 11);
                    if (key != null && key.reading().usable()) {
                        var q = local.session.preview(local.who, EAST.ordinal(), 0, 11, ConduitHardwareEdit.Action.INSTALL);
                        if (q.verdict() == ConduitHardwareEdit.Verdict.READY && q.token() != null) {
                            id = q.token();
                            start = now;
                        }
                    }
                } else if (now >= start + delay) {
                    elapsed = (int)(now - start);
                    result = local.session.confirm(local.who, id);
                    replay = local.session.confirm(local.who, id);
                }
                changedStamp |= ConduitRedstone.refreshedAt(level, at) != stamp;
            };
            h.testInfo.addListener(this);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, listener);
            h.startSequence().thenIdle(45).thenExecute(() -> {
                int bag = local.who.getInventory().countItem(WaterMillContent.gearStage());
                int fitted = rig.pipe.hardware().count(KEY);
                boolean due = direct || delay % interval == 0;
                System.out.println("DELAY direct=" + direct + " interval=" + interval + " elapsed=" + elapsed
                        + " result=" + result + " replay=" + replay + " split=" + bag + "/" + fitted
                        + " changedStamp=" + changedStamp);
                h.assertTrue(start >= 0 && elapsed == delay && !changedStamp && replay == ConduitHardwareEdit.Verdict.STALE,
                        "no valid confirmation or replay");
                h.assertTrue(result == (due ? ConduitHardwareEdit.Verdict.CHANGED : ConduitHardwareEdit.Verdict.UNAVAILABLE)
                        && bag == (due ? 0 : 1) && fitted == (due ? 3 : 2), "confirmation result");
            }).thenSucceed();
        }

        private void close() {
            if (closed) return;
            closed = true;
            NeoForge.EVENT_BUS.unregister(listener);
            local.session.clear();
            rig.target.extract = false;
            rig.pipe.portsChanged();
        }

        @Override public void testStructureLoaded(GameTestInfo info) {}
        @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
        @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
        @Override public void testAddedForRerun(GameTestInfo prev, GameTestInfo next, GameTestRunner runner) { close(); }
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterDirectAt3Delay1(GameTestHelper h) {
        new Delayed(h, true, 3, 1);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt3Delay1(GameTestHelper h) {
        new Delayed(h, false, 3, 1);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt3Delay19(GameTestHelper h) {
        new Delayed(h, false, 3, 19);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt3Delay20(GameTestHelper h) {
        new Delayed(h, false, 3, 20);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt6Delay1(GameTestHelper h) {
        new Delayed(h, false, 6, 1);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt6Delay10(GameTestHelper h) {
        new Delayed(h, false, 6, 10);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt7Delay1(GameTestHelper h) {
        new Delayed(h, false, 7, 1);
    }

    @GameTest(template = "test_room", batch = "stage_delay_638")
    public static void afterNetworkAt7Delay5(GameTestHelper h) {
        new Delayed(h, false, 7, 5);
    }
}
