package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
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
            this(h, false);
        }

        Rig(GameTestHelper h, boolean seam) {
            this.h = h;
            bench = new ProjectTableGameTests.Bench(h);
            owner = ConduitWorldGameTests.actor(h, bench.at.south());
            bench.open(owner);
            var at = bench.at.east();
            if (seam) at = at.east((14 - at.getX()) & 15);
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

    private static void refuse(Rig r, String label) {
        var reading = inspect(r.owner, r.node, KEY);
        var offer = r.quote(r.owner, INSTALL);
        r.h.assertTrue(reading.configured() && !reading.usable() && offer.verdict() == UNAVAILABLE
                && offer.preview() == null && r.balance() == 1 && r.fitted() == 0 && r.loose() == 0, label);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refineryProductsChangedToInputCannotTakePayment(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        var at = r.node.getBlockPos().east();
        level.setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var table = ProjectTableEntity.at(level, at);
        TableExtractionTransportGameTests.configure(h, table, WEST, ProjectTableEntity.PortMode.PRODUCTS);
        var preview = r.ready(r.owner, INSTALL);
        TableExtractionTransportGameTests.configure(h, table, WEST, ProjectTableEntity.PortMode.INPUT);
        r.expect(UNAVAILABLE, preview);
        refuse(r, "refinery input");
        TableExtractionTransportGameTests.configure(h, table, WEST, ProjectTableEntity.PortMode.DISABLED);
        refuse(r, "refinery disabled");
        var second = r.node.rule(ConduitDomain.ITEM, EAST, Direction.DOWN, 2);
        second.extract = true;
        second.extractChannel = 3;
        second.control = ConduitPort.Control.ALWAYS;
        r.node.portsChanged();
        r.install(); // The bottom storage route still serves this colour.
        TableExtractionTransportGameTests.configure(h, table, Direction.DOWN, ProjectTableEntity.PortMode.INPUT);
        r.expect(CHANGED, r.ready(r.owner, RECOVER));
        refuse(r, "inactive sibling blocked recovery or allowed payment");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void onlyAnOutputFaceCanSellAKilnStage(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        var at = r.node.getBlockPos().east();
        level.setBlockAndUpdate(at, IntegrationContent.KILN.get().defaultBlockState());
        var kiln = (IntegratedKilnEntity) level.getBlockEntity(at);
        var side = MachineItemSides.Face.fromWorld(kiln.front(), WEST);
        kiln.configure(side, MachineItemSides.Mode.INTAKE);
        refuse(r, "kiln intake");
        kiln.configure(side, MachineItemSides.Mode.FUEL);
        refuse(r, "kiln fuel");
        kiln.configure(side, MachineItemSides.Mode.OUTPUT);
        r.install();
        h.assertTrue(r.balance() == 0 && r.fitted() == 1, "output was refused");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void inputOnlyMachinesRefuseTheActualTargetFace(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        var at = r.node.getBlockPos().east();
        level.setBlockAndUpdate(at, GolemContent.ASSEMBLY_GOLEM.get().defaultBlockState());
        refuse(r, "golem workstation intake");
        r.port.extract = false;
        var top = r.node.rule(ConduitDomain.ITEM, EAST, Direction.UP, 1);
        top.extract = true;
        top.extractChannel = 3;
        top.control = ConduitPort.Control.ALWAYS;
        r.node.portsChanged();
        level.setBlockAndUpdate(at, RefinerContent.ROLL_CRUSHER.get().defaultBlockState());
        refuse(r, "crusher feed");
        level.setBlockAndUpdate(at, PowerContent.FUEL_GENERATORS.getFirst().get().defaultBlockState());
        refuse(r, "generator fuel");
        level.setBlockAndUpdate(at, Blocks.COMPOSTER.defaultBlockState());
        refuse(r, "composter intake");
        level.setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState());
        r.install();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void potWaterIsIntakeOnlyButItsItemOutputStillWorks(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        var at = r.node.getBlockPos().east();
        level.setBlockAndUpdate(at, GardenContent.CROP_POT.get().defaultBlockState());
        var water = new Key(EAST, ConduitDomain.FLUID, 3);
        var port = r.node.port(ConduitDomain.FLUID, EAST);
        port.extract = true;
        port.extractChannel = 3;
        port.control = ConduitPort.Control.ALWAYS;
        r.node.portsChanged();
        var reading = inspect(r.owner, r.node, water);
        var quote = offer(r.owner, r.owner.containerMenu, r.node, water, INSTALL, (a, m, n, k) -> k.equals(water));
        h.assertTrue(reading.configured() && !reading.usable() && quote.verdict() == UNAVAILABLE
                && quote.preview() == null && r.balance() == 1 && r.node.hardware().installed().isEmpty(), "sold a water pump");
        r.install();
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void sameBlockNewSourceRequiresAnotherOffer(GameTestHelper h) {
        var r = new Rig(h);
        var preview = r.ready(r.owner, INSTALL);
        var level = h.getLevel();
        var at = r.node.getBlockPos().east();
        var state = level.getBlockState(at);
        long revision = r.node.portRevision();
        level.removeBlockEntity(at);
        level.setBlockEntity(new BarrelBlockEntity(at, state));
        h.assertTrue(r.node.portRevision() == revision && level.getBlockState(at) == state, "changed the port or source state");
        r.expect(STALE, preview);
        h.assertTrue(r.balance() == 1 && r.fitted() == 0, "paid a replacement");
        r.install();
        h.assertTrue(r.balance() == 0 && r.fitted() == 1, "fresh quote failed");
        h.succeed();
    }

    private static void pair(Rig r, ChestBlock chest) {
        var at = r.node.getBlockPos().east();
        var left = chest.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                .setValue(ChestBlock.TYPE, ChestType.LEFT);
        r.h.getLevel().setBlock(at, left, 18);
        r.h.getLevel().setBlock(at.east(), left.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
        r.h.assertTrue(ChestBlock.getConnectedDirection(left) == EAST, "wrong seam");
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void changingFarChestRequiresAnotherOfferButCannotStrandAReturn(GameTestHelper h) {
        var r = new Rig(h);
        pair(r, (ChestBlock)Blocks.TRAPPED_CHEST);
        var level = h.getLevel();
        var far = r.node.getBlockPos().east(2);
        var state = level.getBlockState(far);
        h.assertTrue(!inspect(level, r.node, KEY).usable() && inspect(r.owner, r.node, KEY).usable(), "unverified double chest");
        var pin = source(r.owner, r.node, KEY);
        h.assertTrue(pin != null && pin.near().equals(far.west()) && far.equals(pin.other())
                && inspect(r.owner, r.node, KEY, pin).usable(), "pair missing from the survey");
        var quote = r.ready(r.owner, INSTALL);
        level.removeBlockEntity(far);
        level.setBlockEntity(new TrappedChestBlockEntity(far, state));
        h.assertTrue(!pin.current(r.owner, r.node, KEY) && !inspect(r.owner, r.node, KEY, pin).usable()
                && inspect(r.owner, r.node, KEY).usable(), "selected a replacement pair from an old survey");
        var delayed = offer(r.owner, r.owner.containerMenu, r.node, KEY, INSTALL,
                (player, menu, pipe, key) -> pin.current(player, pipe, key));
        h.assertTrue(delayed.verdict() == DENIED, "survey outlived the source");
        r.expect(STALE, quote);
        h.assertTrue(r.balance() == 1 && r.fitted() == 0, "changed far chest charged");
        r.install();
        var recovery = r.ready(r.owner, RECOVER);
        level.setBlock(far, Blocks.AIR.defaultBlockState(), 18);
        h.assertTrue(!inspect(r.owner, r.node, KEY).usable(), "incomplete pair treated as usable");
        r.expect(CHANGED, recovery);
        h.assertTrue(r.balance() == 1 && r.fitted() == 0 && r.loose() == 0, "incomplete source blocked a return");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 160)
    public static void inspectingOneChestHalfCannotLoadItsPartner(GameTestHelper h) {
        var r = new Rig(h);
        var level = h.getLevel();
        // Load only the disposable fixture chunk, like the fitting grant test. No forced chunk ticket.
        var chunk = new ChunkPos(845_467, -748_103);
        var at = chunk.getBlockAt(14, 216, 8);
        var near = at.east();
        var far = near.east();
        level.getChunk(chunk.x, chunk.z);
        level.setBlock(at, SolarThermalContent.CONDUIT.get().defaultBlockState(), 18);
        try {
            var node = (CopperlineConduitEntity) level.getBlockEntity(at);
            var port = node.port(ConduitDomain.ITEM, EAST);
            port.extract = true;
            port.extractChannel = 3;
            port.control = ConduitPort.Control.ALWAYS;
            var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH)
                    .setValue(ChestBlock.TYPE, ChestType.LEFT);
            level.setBlock(near, left, 18);
            h.assertTrue(ConduitWorldAccess.permitted(r.owner, near) && !level.hasChunkAt(far)
                    && level.getBlockState(near) == left, "expected one loaded chest half");
            var reading = inspect(r.owner, node, KEY);
            var result = offer(r.owner, r.owner.containerMenu, node, KEY, INSTALL, r.access);
            h.assertTrue(source(r.owner, node, KEY) == null && reading.configured() && !reading.usable() && result.verdict() == UNAVAILABLE
                    && r.balance() == 1 && node.hardware().installed().isEmpty(), "charged or offered an unloaded pair");
            h.assertTrue(!level.hasChunkAt(far) && level.getChunkSource().getChunkNow(chunk.x + 1, chunk.z) == null
                    && !level.getForcedChunks().contains(ChunkPos.asLong(far)), "chest lookup loaded a chunk");
        } finally {
            level.setBlock(near, Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "conduit_hardware_claim")
    public static void checkTheClaimOnTheOtherHalfBeforeCapabilityDiscovery(GameTestHelper h) {
        var r = new Rig(h, true);
        pair(r, (ChestBlock)Blocks.CHEST);
        var level = h.getLevel();
        var near = r.node.getBlockPos().east();
        var far = near.east();
        var other = ConduitWorldGameTests.actor(h, far.south(2));
        var pin = source(r.owner, r.node, KEY);
        h.assertTrue(pin != null && pin.current(r.owner, r.node, KEY), "unclaimed pair unavailable");
        var preview = r.ready(r.owner, INSTALL);
        var manager = FTBChunksAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var cell = new ChunkDimPos(level, far);
        h.assertTrue(manager.getChunk(cell) == null && manager.getOrCreateData(other).claim(source, cell, false).isSuccess(),
                "claim fixture refused");
        try {
            h.assertTrue(ConduitWorldAccess.permitted(r.owner, near) && !ConduitWorldAccess.permitted(r.owner, far)
                    && !pin.current(r.owner, r.node, KEY) && !inspect(r.owner, r.node, KEY, pin).usable()
                    && !inspect(r.owner, r.node, KEY).usable(), "unchecked claim on far half");
            r.expect(DENIED, preview);
            h.assertTrue(r.quote(r.owner, INSTALL).verdict() == UNAVAILABLE && r.balance() == 1 && r.fitted() == 0,
                    "charged across the claim");
        } finally {
            manager.getChunk(cell).unclaim(source, true);
        }
        r.install();
        h.assertTrue(r.fitted() == 1 && r.balance() == 0, "unclaimed pair remained blocked");
        h.succeed();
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
        int before = endpoint.itemLookups;
        var pin = source(r.owner, r.node, KEY);
        h.assertTrue(pin != null && pin.other() == null && pin.current(r.owner, r.node, KEY)
                && !inspect(r.owner, r.node, KEY, null).usable() && endpoint.itemLookups == before,
                "survey or absent pin fetched a handler");
        h.assertTrue(inspect(r.owner, r.node, KEY, pin).usable() && endpoint.itemLookups > before,
                "fresh pin did not inspect the source");
        // A test guard that loses its path on the first capability lookup after preview.
        var allowed = new int[]{Integer.MAX_VALUE};
        Access guarded = (actor, menu, node, key) -> endpoint.itemLookups < allowed[0];
        var offer = offer(r.owner, r.owner.containerMenu, r.node, KEY, INSTALL, guarded);
        h.assertTrue(offer.verdict() == READY && endpoint.itemLookups > 0, "source was not inspected");
        allowed[0] = endpoint.itemLookups + 1;
        r.expect(DENIED, offer.preview());
        h.assertTrue(r.fitted() == 0 && r.balance() == 1 && r.loose() == 0, "charged after path changed");
        h.getLevel().setBlock(r.node.getBlockPos().east(), Blocks.AIR.defaultBlockState(), 18);
        var replacement = ConduitTestEndpoint.place(h.getLevel(), r.node.getBlockPos().east(), 1, 0);
        int calls = replacement.itemLookups;
        h.assertTrue(!inspect(r.owner, r.node, KEY, pin).usable() && replacement.itemLookups == calls,
                "stale survey fetched a new handler");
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
