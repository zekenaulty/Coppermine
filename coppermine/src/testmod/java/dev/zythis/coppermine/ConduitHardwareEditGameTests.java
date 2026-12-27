package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardware.Key;
import static dev.zythis.coppermine.ConduitHardwareEdit.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitHardwareEditGameTests {
    private static final String BATCH = "conduit_hardware_edit";
    private static final Key KEY = new Key(EAST, ConduitDomain.ITEM, 3);

    // Two real viewers. The injected selection guard stands in for caller-specific reachability.
    private static final class Rig {
        final GameTestHelper h;
        final ProjectTableGameTests.Bench bench;
        final CopperlineConduitEntity node;
        final ServerPlayer owner;
        final ConduitPort port;
        boolean connected = true;
        final Access access = (actor, menu, target, key) -> connected && key.equals(KEY);

        Rig(GameTestHelper h) {
            this.h = h;
            bench = new ProjectTableGameTests.Bench(h);
            owner = ConduitWorldGameTests.actor(h, bench.at.south());
            bench.open(owner);
            var at = bench.at.east();
            var level = h.getLevel();
            level.setBlockAndUpdate(at.east(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            node = (CopperlineConduitEntity) level.getBlockEntity(at);
            port = node.port(ConduitDomain.ITEM, EAST);
            port.extract = true;
            port.extractChannel = 3;
            port.control = ConduitPort.Control.ALWAYS;
            node.portsChanged();
            stock(1);
        }

        void stock(int size) { owner.getInventory().setItem(2, size == 0 ? ItemStack.EMPTY : ConduitHardware.stage().copyWithCount(size)); }
        int balance() { return owner.getInventory().countItem(WaterMillContent.gearStage()); }
        int fitted() { return node.hardware().count(KEY); }

        Offer quote(ServerPlayer player, Action action) {
            return offer(player, player.containerMenu, node, KEY, action, access);
        }

        Preview ready(ServerPlayer player, Action action) {
            var offer = quote(player, action);
            h.assertTrue(offer.verdict() == READY && offer.preview().installed() == fitted() && offer.preview().key().equals(KEY)
                    && offer.preview().action() == action, "quote failed " + action + " " + offer.verdict());
            return offer.preview();
        }

        void expect(Verdict verdict, Preview preview) {
            var result = preview.commit(owner, owner.containerMenu);
            h.assertTrue(result == verdict, "wanted " + verdict + " but got " + result);
            h.assertTrue(preview.commit(owner, owner.containerMenu) == STALE, "quote replayed");
        }

        void install() { expect(CHANGED, ready(owner, INSTALL)); }

        int loose() {
            return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(node.getBlockPos()).inflate(1))
                    .stream().map(ItemEntity::getItem).filter(s -> s.is(WaterMillContent.gearStage())).mapToInt(ItemStack::getCount).sum();
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void duplicateRoutesShareOnePaymentAndDormantRecoveryWorks(GameTestHelper h) {
        var r = new Rig(h);
        var alias = r.node.rule(ConduitDomain.ITEM, EAST, WEST, 2);
        alias.extract = true;
        alias.extractChannel = 3;
        r.node.portsChanged();
        r.install();
        h.assertTrue(r.fitted() == 1 && r.balance() == 0 && r.node.hardware().installed().size() == 1, "duplicate debit");
        r.port.extractChannel = 12;
        alias.extract = false;
        r.node.portsChanged();
        var dormant = inspect(h.getLevel(), r.node, KEY);
        h.assertTrue(!dormant.configured() && !dormant.usable() && dormant.installed() == 1
                && r.quote(r.owner, INSTALL).verdict() == UNAVAILABLE, "recolor moved or activated payment");
        h.getLevel().setBlockAndUpdate(r.node.getBlockPos().east(), Blocks.AIR.defaultBlockState());
        r.node.setSideClosed(EAST, true);
        r.expect(CHANGED, r.ready(r.owner, RECOVER));
        h.assertTrue(r.fitted() == 0 && r.balance() == 1 && r.loose() == 0, "dormant refund");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fullInventoryKeepsHardwareAndInvalidatesReturn(GameTestHelper h) {
        var r = new Rig(h);
        r.install();
        var preview = r.ready(r.owner, RECOVER);
        var items = r.owner.getInventory().items;
        for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.STONE, 64));
        var named = ProjectTableGameTests.marked(WaterMillContent.gearStage(), "keepsake", 1);
        items.set(1, named);
        r.expect(NO_SPACE, preview);
        h.assertTrue(r.fitted() == 1 && r.balance() == 1 && items.get(1) == named && r.loose() == 0
                && r.quote(r.owner, RECOVER).verdict() == NO_SPACE, "forced refund or merged named part");
        r.stock(63);
        r.expect(CHANGED, r.ready(r.owner, RECOVER));
        h.assertTrue(items.get(2).getCount() == 64 && items.get(1) == named && r.fitted() == 0, "merge to available slot");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void exactInventoryPaymentIsRecheckedAtCommit(GameTestHelper h) {
        var r = new Rig(h);
        var preview = r.ready(r.owner, INSTALL);
        var named = ProjectTableGameTests.marked(WaterMillContent.gearStage(), "keepsake", 1);
        r.owner.getInventory().setItem(2, named);
        r.expect(MISSING_STAGE, preview);
        h.assertTrue(r.fitted() == 0 && r.owner.getInventory().getItem(2) == named
                && r.quote(r.owner, INSTALL).verdict() == MISSING_STAGE, "charged named stage");
        r.stock(5);
        for (int i = 0; i < ConduitHardware.MAX; i++) r.install();
        h.assertTrue(r.fitted() == 4 && r.balance() == 1 && r.quote(r.owner, INSTALL).verdict() == UNCHANGED, "overcharged");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void twoViewersCanRecoverTheLastStageOnlyOnce(GameTestHelper h) {
        var r = new Rig(h);
        r.install();
        var other = ConduitWorldGameTests.actor(h, r.bench.at.north());
        r.bench.open(other);
        var first = r.ready(r.owner, RECOVER);
        var second = r.ready(other, RECOVER);
        h.assertTrue(second.commit(other, other.containerMenu) == CHANGED, "first removal refused");
        r.expect(STALE, first);
        h.assertTrue(r.balance() == 0 && r.fitted() == 0 && other.getInventory().countItem(WaterMillContent.gearStage()) == 1
                && r.quote(r.owner, RECOVER).verdict() == UNCHANGED && r.loose() == 0, "double refund");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changedAccessSelectionMenuAndPortRejectOldQuotes(GameTestHelper h) {
        var r = new Rig(h);
        var denied = r.ready(r.owner, INSTALL);
        r.owner.getAbilities().mayBuild = false;
        r.expect(DENIED, denied);
        r.owner.getAbilities().mayBuild = true;
        var disconnected = r.ready(r.owner, INSTALL);
        r.connected = false;
        r.expect(DENIED, disconnected);
        r.connected = true;
        var reopened = r.ready(r.owner, INSTALL);
        r.bench.open(r.owner);
        r.expect(STALE, reopened);
        var edited = r.ready(r.owner, INSTALL);
        r.port.extractChannel = 12;
        r.node.portsChanged();
        r.expect(STALE, edited);
        h.assertTrue(r.balance() == 1 && r.fitted() == 0 && r.loose() == 0, "charged stale quote");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacingTheNodeDuringRemovalDischargesOnlyTheBrokenBlock(GameTestHelper h) {
        var r = new Rig(h);
        r.install();
        var preview = r.ready(r.owner, RECOVER);
        var at = r.node.getBlockPos();
        h.getLevel().destroyBlock(at, true);
        h.getLevel().setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        r.expect(STALE, preview);
        var replacement = (CopperlineConduitEntity) h.getLevel().getBlockEntity(at);
        h.assertTrue(replacement != r.node && replacement.hardware().installed().isEmpty() && r.balance() == 0
                && r.fitted() == 0 && r.loose() == 1, "refund crossed replacement");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void reloadInterruptsRecoveryWithoutChangingInventory(GameTestHelper h) {
        var r = new Rig(h);
        r.install();
        var preview = r.ready(r.owner, RECOVER);
        var regs = h.getLevel().registryAccess();
        var saved = r.node.saveWithoutMetadata(regs);
        r.node.loadWithComponents(saved, regs);
        r.expect(STALE, preview);
        h.assertTrue(r.balance() == 0 && r.fitted() == 1 && r.loose() == 0, "uncommitted return");
        r.expect(CHANGED, r.ready(r.owner, RECOVER));
        r.node.loadWithComponents(r.node.saveWithoutMetadata(regs), regs);
        h.assertTrue(r.balance() == 1 && r.fitted() == 0 && r.loose() == 0, "committed return");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void disabledRulesAndMovableHostsDoNotTakePayment(GameTestHelper h) {
        var r = new Rig(h);
        r.port.control = ConduitPort.Control.NEVER;
        r.node.portsChanged();
        var state = inspect(h.getLevel(), r.node, KEY);
        h.assertTrue(state.configured() && !state.usable() && r.quote(r.owner, INSTALL).verdict() == UNAVAILABLE,
                "disabled rule charged");
        var pos = r.node.getBlockPos();
        h.getLevel().setBlockAndUpdate(pos, SolarThermalContent.REMOTE.get().defaultBlockState());
        var remote = (CopperlineConduitEntity) h.getLevel().getBlockEntity(pos);
        var next = offer(r.owner, r.owner.containerMenu, remote, KEY, INSTALL, r.access);
        h.assertTrue(next.verdict() == INELIGIBLE && next.preview() == null && r.balance() == 1
                && remote.hardware().installed().isEmpty(), "sold parts for movable host");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void capabilityDiscoveryCanInvalidateTheAuthorizedPath(GameTestHelper h) {
        var r = new Rig(h);
        var endpoint = ConduitTestEndpoint.place(h.getLevel(), r.node.getBlockPos().east(), 1, 0);
        // A test guard that loses its path on the first capability lookup after preview.
        var allowed = new int[]{Integer.MAX_VALUE};
        Access guarded = (actor, menu, node, key) -> endpoint.itemLookups < allowed[0];
        var offer = offer(r.owner, r.owner.containerMenu, r.node, KEY, INSTALL, guarded);
        h.assertTrue(offer.verdict() == READY && endpoint.itemLookups > 0, "source was not inspected");
        allowed[0] = endpoint.itemLookups + 1;
        r.expect(DENIED, offer.preview());
        h.assertTrue(r.fitted() == 0 && r.balance() == 1 && r.loose() == 0, "charged after path changed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changedActorAndForeignFittingDenyDormantRemoval(GameTestHelper h) {
        var r = new Rig(h);
        r.install();
        var wrong = r.ready(r.owner, RECOVER);
        var visitor = ConduitWorldGameTests.actor(h, r.bench.at.north());
        r.bench.open(visitor);
        h.assertTrue(wrong.commit(visitor, visitor.containerMenu) == STALE, "other actor reused quote");
        r.expect(STALE, wrong);
        h.getLevel().setBlockAndUpdate(r.node.getBlockPos().east(), Blocks.AIR.defaultBlockState());
        h.assertTrue(ConduitWorld.install(r.owner, r.node, EAST, false), "missing access fixture");
        h.assertTrue(r.quote(visitor, RECOVER).verdict() == DENIED && r.fitted() == 1, "unauthorized recovery");
        r.expect(CHANGED, r.ready(r.owner, RECOVER));
        h.assertTrue(r.balance() == 1 && r.fitted() == 0 && r.node.fitted(EAST), "fitting disturbed");
        h.succeed();
    }
}
