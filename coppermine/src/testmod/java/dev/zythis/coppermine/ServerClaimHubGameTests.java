package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Opt-in native tests in a disposable, real coppermine:hub world; never register in the ordinary flat test world. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ServerClaimHubGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final BlockPos ORIGIN = new BlockPos(0, WorldStarts.START_Y, 0);

    @GameTestGenerator
    public static List<TestFunction> actualHubTests() {
        if (!Boolean.getBoolean("copperline.serverClaimsHubReview")) return List.of();
        return List.of(
            test("protectedHubManualAndAssayStayReadOnly", 100, ServerClaimHubGameTests::protectedHubManualAndAssayStayReadOnly),
            test("protectedHubTravelLeavesTheSixteenthChunkUnspent", 100, ServerClaimHubGameTests::protectedHubTravelLeavesTheSixteenthChunkUnspent),
            test("protectedHubCopperAndOmniReadWorkingHydraulics", 600, ServerClaimHubGameTests::protectedHubCopperAndOmniReadWorkingHydraulics),
            test("protectedHubEmptyHandGatesRetainPersonalDestinations", 2 * RandomTeleport.TIMEOUT + 80, ServerClaimHubGameTests::protectedHubEmptyHandGatesRetainPersonalDestinations),
            test("protectedHubRejectsEditsBucketsWrenchesAndFakeAccess", 100, ServerClaimHubGameTests::protectedHubRejectsEditsBucketsWrenchesAndFakeAccess),
            test("unrelatedPrivateClaimsReceiveNoHubExceptions", 100, ServerClaimHubGameTests::unrelatedPrivateClaimsReceiveNoHubExceptions));
    }

    private static TestFunction test(String name, int ticks, Consumer<GameTestHelper> action) {
        return new TestFunction("server_claim_hub", name.toLowerCase(Locale.ROOT), "coppermine:test_room", ticks, 0, true, action);
    }

    public static void protectedHubTravelLeavesTheSixteenthChunkUnspent(GameTestHelper h) {
        var scope = new Scope(h);
        var player = scope.actor(scope.hub);
        var helmet = new ItemStack(EquipmentContent.HELMET.get());
        var harness = new ItemStack(EquipmentContent.HARNESS.get());
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        player.setItemSlot(EquipmentSlot.CHEST, harness);
        int east = ServerClaims.footprint(scope.hub, ServerClaims.hubBounds()).stream()
                .mapToInt(chunk -> chunk.x()).max().orElseThrow();
        for (int i = 0; i < 15; i++) ExplorationSkill.travel(player, east + 2 + i, 0);
        var before = ExplorationSkill.atlas(player).copy();
        int xp = player.totalExperience;
        h.assertTrue(before.getLong("Charted") == 15, "Unclaimed Hub Overworld chunks lost travel credit");

        player.setPos(.5, WorldStarts.START_Y, .5);
        ExplorationSkill.arrived(new PlayerEvent.PlayerLoggedInEvent(player));
        long origin = SectionPos.asLong(player.blockPosition());
        // The outermost block is beyond the paving, but still inside the claimed column.
        player.setPos((east + 1) * 16 - .5, WorldStarts.START_Y, .5);
        long edge = SectionPos.asLong(player.blockPosition());
        ExplorationSkill.moved(new EntityEvent.EnteringSection(player, origin, edge));
        ExplorationSkill.arrived(new PlayerEvent.PlayerLoggedInEvent(player));
        h.assertTrue(!ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, ORIGIN, "Hub")
                && before.equals(ExplorationSkill.atlas(player)) && player.totalExperience == xp
                && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == 60
                && EquipmentProgress.data(helmet).getLong("Travel") == 15
                && EquipmentProgress.data(harness).getLong("Travel") == 15,
                "Campus login, movement or discovery changed the atlas, practice, XP or equipment");

        // Leave the actor on the edge to check that travel uses the incoming section's coordinates.
        long outside = SectionPos.asLong(east + 1, SectionPos.y(edge), 0);
        ExplorationSkill.moved(new EntityEvent.EnteringSection(player, edge, outside));
        ExplorationSkill.moved(new EntityEvent.EnteringSection(player, edge, outside));
        h.assertTrue(ExplorationSkill.atlas(player).getLong("Charted") == 16 && player.totalExperience == xp + 2
                && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == 64
                && EquipmentProgress.data(helmet).getLong("Travel") == 16
                && EquipmentProgress.data(harness).getLong("Travel") == 16,
                "First unclaimed chunk should pay once and retain prior progress");
        h.succeed();
    }

    public static void protectedHubManualAndAssayStayReadOnly(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(scope.hub);
        var manual = ORIGIN.offset(0, 0, 27);
        h.assertTrue(scope.hub.getBlockEntity(manual) instanceof LecternBlockEntity, "Actual Hub manual is missing");
        var lectern = (LecternBlockEntity) scope.hub.getBlockEntity(manual); var original = lectern.getBook().copy();
        h.assertTrue(!original.isEmpty(), "Actual Hub manual has no book");
        stand(player, manual); h.assertTrue(click(player, manual).consumesAction(), "Native protected-Hub manual click was denied");
        h.assertTrue(player.containerMenu instanceof LecternMenu, "Protected Hub manual did not open its native lectern menu");
        var menu = (LecternMenu) player.containerMenu;
        h.assertTrue(menu.getBook() != lectern.getBook() && ItemStack.matches(menu.getBook(), original)
                && !menu.clickMenuButton(player, LecternMenu.BUTTON_TAKE_BOOK),
                "Manual exposed the exhibit stack or allowed the native Take Book action");
        player.closeContainer();
        h.assertTrue(ItemStack.matches(lectern.getBook(), original) && player.getInventory().countItem(original.getItem()) == 0,
                "Reading or closing the copied manual took or duplicated the original book");

        var assay = ORIGIN.offset(HubBuilder.ASSAY_TABLE);
        h.assertTrue(scope.hub.getBlockEntity(assay) instanceof ProjectTableEntity, "Actual assay table is missing");
        var table = (ProjectTableEntity) scope.hub.getBlockEntity(assay);
        var fines = Copperline.id("iron_fines");
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(fines);
        int before = table.countItem(item), slots = table.drawerSlots();
        stand(player, assay); player.messages.clear();
        h.assertTrue(click(player, assay).consumesAction() && player.containerMenu == player.inventoryMenu
                && player.messages.stream().anyMatch(text -> text.contains("Assay drawer") && text.contains(before + " iron fines")
                    && text.contains(slots + " supply slots")),
                "Assay did not show the actual stock count without opening exhibit inventory");
        h.assertTrue(table.countItem(item) == before && player.getInventory().countItem(item) == 0,
                "The read-only stock action extracted or duplicated exhibit supplies");
        scope.assertVisitor(player); h.succeed();
    }

    public static void protectedHubCopperAndOmniReadWorkingHydraulics(GameTestHelper h) {
        var scope = new Scope(h); var copper = scope.actor(scope.hub); var omni = scope.actor(scope.hub);
        var at = ORIGIN.offset(HubBuilder.WHEEL);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(scope.hub.getBlockEntity(at) instanceof WaterWheelBlockEntity wheel
                && HydraulicCommission.waterDriven(wheel), "Waiting for the actual Hub's native water wheel to turn"))
            .thenExecute(() -> {
                var before = scope.hub.getBlockState(at);
                copper.setItemInHand(MAIN, new ItemStack(Items.COPPER_INGOT, 3));
                omni.setItemInHand(MAIN, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
                for (var player : List.of(copper, omni)) {
                    stand(player, at); player.setShiftKeyDown(true); var held = player.getMainHandItem().copy();
                    h.assertTrue(FTBChunksAPI.api().getManager().shouldPreventInteraction(player, MAIN, at, Protection.INTERACT_BLOCK, null)
                            && ServerClaimHubAccess.mayInspect(player, at),
                            "Read permission requires the precise helper while the claim remains private");
                    player.messages.clear();
                    // #387: the exhibit still gives its reading, but the Hub signs no lesson.
                    h.assertTrue(click(player, at).consumesAction() && !Copperline.has(player, HydraulicCommission.TURN)
                            && player.messages.stream().anyMatch(text -> text.contains("Hub exhibit") && text.contains("RPM"))
                            && player.messages.stream().noneMatch(text -> text.contains("You cannot") || text.contains("witnessed")),
                            "Actual copper/Omni native inspection failed, signed a Hub lesson or emitted a false protection denial");
                    h.assertTrue(ItemStack.matches(held, player.getMainHandItem()) && scope.hub.getBlockState(at).equals(before),
                            "A hydraulic read spent the inspector or changed the exhibit");
                    player.setShiftKeyDown(false); h.assertTrue(!ServerClaimHubAccess.mayInspect(player, at), "Ordinary use became a read bypass");
                    scope.assertVisitor(player);
                }
                omni.setShiftKeyDown(true); omni.getMainHandItem().set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SURVEY_CORD);
                h.assertTrue(!ServerClaimHubAccess.mayInspect(omni, at), "Hub inspection stole a selected survey instrument action");
                copper.setShiftKeyDown(true); copper.setPos(Vec3.atCenterOf(at).add(20, 0, 0));
                h.assertTrue(!ServerClaimHubAccess.mayInspect(copper, at), "The read exception allowed an out-of-reach inspection");
                // #387: the solar exhibit credits no one, not even a player recorded as its owner.
                var receiver = ORIGIN.offset(HubBuilder.SOLAR_RECEIVER);
                h.assertTrue(HubContent.exhibit(scope.hub, receiver) && HubContent.exhibit(scope.hub, at)
                        && !SolarThermalContent.passiveWitness(omni, omni.getUUID(), scope.hub, receiver),
                        "The actual Hub's solar exhibit could credit a visitor");
                if (scope.hub.getBlockEntity(receiver) instanceof SolarHeatReceiverEntity be) be.witnessIfKindled(omni);
                h.assertTrue(!Copperline.has(omni, SolarThermalContent.SOLAR_KINDLED), "Inspecting the Hub's receiver signed the solar lesson");
            }).thenSucceed();
    }

    public static void protectedHubEmptyHandGatesRetainPersonalDestinations(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(scope.hub); var identity = HubContent.owner(player);
        scope.registerGateVisitor(player);
        var sky = ORIGIN.offset(HubBuilder.SKY); stand(player, sky);
        var first = new java.util.concurrent.atomic.AtomicReference<HubContent.Homestead>();
        h.assertTrue(click(player, sky).consumesAction() && player.level() == scope.hub,
                "The Sky gate should accept the click before travel");
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(player.level().dimension() == HubContent.Home.SKY.dimension,
                    "Waiting for the protected Sky gate to deliver the visitor"))
            .thenExecute(() -> {
                var home = HubContent.homeOf(player, HubContent.Home.SKY);
                h.assertTrue(home != null && HubContent.safeHome(player.serverLevel(), home.pos()),
                        "Native Sky gate did not found a safe personal home");
                first.set(home);
                HubContent.goToHub(player); h.assertTrue(player.level() == scope.hub, "Could not return from the native Sky gate");
                stand(player, sky);
                h.assertTrue(click(player, sky).consumesAction(), "Second Sky gate click was refused");
            })
            .thenWaitUntil(() -> h.assertTrue(player.level().dimension() == HubContent.Home.SKY.dimension,
                    "Waiting for the second Sky gate trip"))
            .thenExecute(() -> {
                h.assertTrue(first.get().equals(HubContent.homeOf(player, HubContent.Home.SKY)) && identity.equals(HubContent.owner(player)),
                        "The second protected gate visit replaced the personal home or team identity");
                HubContent.goToHub(player);
                checkUnderworks(scope, player, identity);
            }).thenSucceed();
    }

    private static void checkUnderworks(Scope scope, ServerPlayer player, UUID identity) {
        var h = scope.h;
        var gate = ORIGIN.offset(HubBuilder.DUNGEON_GATE); stand(player, gate);
        h.assertTrue(click(player, gate).consumesAction() && player.level().dimension() == DungeonContent.WORLD,
                "The actual protected Underworks gate was omitted from public Hub travel");
        var claim = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(player.serverLevel(), player.blockPosition()));
        h.assertTrue(claim != null && claim.getTeamData().getTeam().getId().equals(identity)
                && !claim.getTeamData().getTeam().isServerTeam(),
                "Underworks travel assigned the visitor's personal base to the public server team");
        scope.assertVisitor(player); HubContent.goToHub(player);
        h.assertTrue(player.level() == scope.hub && ServerClaims.owns(scope.hub, gate), "Travel damaged the shared Hub claim");
    }

    public static void protectedHubRejectsEditsBucketsWrenchesAndFakeAccess(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(scope.hub);
        var floor = ORIGIN.offset(2, -1, 30); var before = scope.hub.getBlockState(floor);
        h.assertTrue(!before.isAir() && scope.hub.isEmptyBlock(floor.above()), "Hub edit fixture is not a clear path");
        stand(player, floor); player.setItemInHand(MAIN, new ItemStack(Items.NETHERITE_PICKAXE));
        h.assertTrue(!player.gameMode.destroyBlock(floor) && scope.hub.getBlockState(floor).equals(before),
                "A native visitor break changed Hub masonry");
        var blocks = new ItemStack(Items.OAK_PLANKS, 2); player.setItemInHand(MAIN, blocks); click(player, floor);
        h.assertTrue(scope.hub.isEmptyBlock(floor.above()) && blocks.getCount() == 2, "Native Hub placement spent an item or changed the world");
        var bucket = new ItemStack(Items.WATER_BUCKET); player.setItemInHand(MAIN, bucket);
        player.gameMode.useItem(player, scope.hub, bucket, MAIN);
        h.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET) && scope.hub.isEmptyBlock(floor.above()),
                "The Hub interaction exception allowed a bucket mutation");

        var gate = ORIGIN.offset(HubBuilder.SKY); var gateState = scope.hub.getBlockState(gate);
        var wheel = ORIGIN.offset(HubBuilder.WHEEL); var wheelState = scope.hub.getBlockState(wheel);
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.ENGINEERING);
        player.setItemInHand(MAIN, tool); stand(player, gate);
        OmniWrench.setCtrl(player, true);
        try {
            player.setShiftKeyDown(true); click(player, gate);
            h.assertTrue(player.level() == scope.hub && scope.hub.getBlockState(gate).equals(gateState)
                    && player.getInventory().countItem(HubContent.SKY_GATE.get().asItem()) == 0,
                    "The Hub access exception enabled gate pickup or a held-tool gate trip");
            stand(player, wheel); player.setShiftKeyDown(false); click(player, wheel);
            h.assertTrue(scope.hub.getBlockState(wheel).equals(wheelState), "A native wrench changed the protected exhibit");
        } finally {
            OmniWrench.setCtrl(player, false);
        }

        var fake = FakePlayerFactory.get(scope.hub, new GameProfile(UUID.randomUUID(), "HubAutomation"));
        fake.setGameMode(GameType.SURVIVAL); stand(fake, wheel); fake.setShiftKeyDown(true);
        fake.setItemInHand(MAIN, new ItemStack(Items.COPPER_INGOT));
        h.assertTrue(!ServerClaimHubAccess.mayInspect(fake, wheel), "A fake player received the narrow hydraulic read exception");
        click(fake, wheel);
        h.assertTrue(!Copperline.has(fake, HydraulicCommission.TURN), "Fake automation earned the Hub hydraulic witness");
        fake.setShiftKeyDown(false); fake.setItemInHand(MAIN, ItemStack.EMPTY); stand(fake, gate); click(fake, gate);
        h.assertTrue(fake.level() == scope.hub && scope.hub.getBlockState(gate).equals(gateState), "An untrusted fake player used a public Hub gate");
        scope.assertVisitor(player); h.succeed();
    }

    public static void unrelatedPrivateClaimsReceiveNoHubExceptions(GameTestHelper h) {
        var scope = new Scope(h); var other = h.getLevel().getServer().getLevel(HubContent.Home.SKY.dimension);
        h.assertTrue(other != null && !HubContent.isHub(other), "A real non-Hub dimension is required for isolation");
        var owner = scope.actor(other); var visitor = scope.actor(other); var at = new BlockPos(131072, 100, 131072);
        var data = FTBChunksAPI.api().getManager().getOrCreateData(owner);
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PRIVATE);
        var chunk = new ChunkDimPos(other, at);
        h.assertTrue(FTBChunksAPI.api().getManager().getChunk(chunk) == null
                && data.claim(other.getServer().createCommandSourceStack().withLevel(other), chunk, false).isSuccess(),
                "Could not reserve the isolated unrelated-team fixture");
        scope.block(other, at, AllBlocks.WATER_WHEEL.getDefaultState());
        scope.block(other, at.east(2), HubContent.HUB_GATE.get().defaultBlockState());
        scope.block(other, at.south(2), Blocks.LECTERN.defaultBlockState());
        scope.block(other, at.east(2).south(2), ProjectTableContent.BLOCK.get().defaultBlockState());
        var source = (LecternBlockEntity) scope.hub.getBlockEntity(ORIGIN.offset(0, 0, 27));
        var lectern = (LecternBlockEntity) other.getBlockEntity(at.south(2)); lectern.setBook(source.getBook().copy());

        visitor.setItemInHand(MAIN, new ItemStack(Items.COPPER_INGOT)); visitor.setShiftKeyDown(true); stand(visitor, at);
        h.assertTrue(!ServerClaimHubAccess.mayInspect(visitor, at) && click(visitor, at) == InteractionResult.FAIL
                && !Copperline.has(visitor, HydraulicCommission.TURN), "Hub hydraulic access leaked into a foreign private claim");
        visitor.setShiftKeyDown(false); visitor.setItemInHand(MAIN, ItemStack.EMPTY);
        for (var target : List.of(at.east(2), at.south(2), at.east(2).south(2))) {
            stand(visitor, target);
            h.assertTrue(click(visitor, target) == InteractionResult.FAIL && visitor.level() == other
                    && visitor.containerMenu == visitor.inventoryMenu,
                    "Hub gate, manual or stock access leaked into unrelated claimed land: " + target);
        }
        h.assertTrue(FTBChunksAPI.api().getManager().getChunk(chunk).getTeamData().getTeam().getId().equals(data.getTeam().getId()),
                "Public Hub access changed unrelated claim ownership");
        scope.assertVisitor(visitor); h.succeed();
    }

    private static InteractionResult click(ServerPlayer player, BlockPos at) {
        return player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), MAIN,
            new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static void stand(ServerPlayer player, BlockPos at) {
        player.moveTo(at.getX() + .5, at.getY() + 1, at.getZ() + 2.5, 180, 20);
    }

    private static final class Actor extends ServerPlayer {
        final List<String> messages = new ArrayList<>();
        Actor(ServerLevel level) { super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "HubClaimTest"), ClientInformation.createDefault()); }
        @Override public void sendSystemMessage(Component message) { messages.add(message.getString()); }
        @Override public void displayClientMessage(Component message, boolean overlay) { messages.add(message.getString()); }
        @Override public Entity changeDimension(DimensionTransition transition) {
            var result = super.changeDimension(transition);
            if (result instanceof ServerPlayer player) player.hasChangedDimension();
            return result;
        }
    }

    private record ChangedBlock(ServerLevel level, BlockPos at) { }

    private static final class Scope {
        final GameTestHelper h;
        final ServerLevel hub;
        final List<Actor> actors = new ArrayList<>();
        final List<EmbeddedChannel> channels = new ArrayList<>();
        final List<ChunkPos> forced = new ArrayList<>();
        final Map<ChangedBlock, BlockState> blocks = new LinkedHashMap<>();
        boolean closed;

        Scope(GameTestHelper h) {
            this.h = h; hub = h.getLevel();
            h.assertTrue(HubContent.isHub(hub) && Boolean.getBoolean("copperline.serverClaimsHubReview"),
                    "Run this opt-in suite only in a disposable native coppermine:hub world");
            h.assertTrue(ServerClaims.team(hub.getServer()).isPresent(), "Hub startup did not create the managed server team");
            for (var chunk : ServerClaims.footprint(hub, ServerClaims.hubBounds())) {
                var at = new BlockPos(chunk.x() * 16, WorldStarts.START_Y, chunk.z() * 16);
                h.assertTrue(ServerClaims.owns(hub, at), "Hub startup left an unclaimed footprint chunk: " + chunk);
                if (forced.add(new ChunkPos(chunk.x(), chunk.z()))) TestChunkHolds.hold(hub, chunk.x(), chunk.z());
                hub.getChunk(chunk.x(), chunk.z());
            }
            h.testInfo.addListener(new GameTestListener() {
                @Override public void testStructureLoaded(GameTestInfo info) { }
                @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { close(); }
            });
        }

        Actor actor(ServerLevel level) {
            var player = new Actor(level); var wire = new Connection(PacketFlow.SERVERBOUND);
            channels.add(new EmbeddedChannel(wire)); NetworkRegistry.configureMockConnection(wire);
            player.connection = new ServerGamePacketListenerImpl(player.server, wire, player,
                new CommonListenerCookie(player.getGameProfile(), 0, ClientInformation.createDefault(), false, ConnectionType.NEOFORGE)) {
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
                };
            player.setGameMode(GameType.SURVIVAL); player.setNoGravity(true); player.setShiftKeyDown(false);
            player.moveTo(Vec3.atBottomCenterOf(ORIGIN.offset(HubBuilder.SPAWN)));
            ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(player, player.getUUID(), player.getGameProfile().getName());
            actors.add(player); assertVisitor(player); return player;
        }

        // The deferred gate and landfall look up this session by UUID. Keep the actor out of
        // the real roster, login pipeline and save loop on the pinned disposable test server.
        private Runnable unregisterVisitor = () -> {};
        @SuppressWarnings("unchecked")
        void registerGateVisitor(ServerPlayer player) {
            try {
                var field = net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");
                field.setAccessible(true);
                var index = (Map<UUID, ServerPlayer>) field.get(player.server.getPlayerList());
                var id = player.getUUID();
                h.assertTrue(index.putIfAbsent(id, player) == null, "Gate visitor UUID already in use");
                unregisterVisitor = () -> index.remove(id, player);
            } catch (ReflectiveOperationException failure) {
                throw new AssertionError("Could not register the isolated gate visitor", failure);
            }
        }

        void assertVisitor(ServerPlayer player) {
            var serverTeam = ServerClaims.team(player.server).orElseThrow();
            h.assertTrue(!serverTeam.getMembers().contains(player.getUUID()) && !HubContent.owner(player).equals(ServerClaims.TEAM_ID)
                    && !FTBChunksAPI.api().getManager().getBypassProtection(player.getUUID()),
                    "Public Hub access granted membership or protection bypass to a visitor");
        }

        void block(ServerLevel level, BlockPos at, BlockState state) {
            h.assertTrue(level.getBlockState(at).isAir(), "Remote isolated fixture would overwrite existing terrain");
            blocks.put(new ChangedBlock(level, at.immutable()), level.getBlockState(at)); level.setBlockAndUpdate(at, state);
        }

        void close() {
            if (closed) return; closed = true;
            try {
                unregisterVisitor.run();
                blocks.forEach((at, state) -> at.level.setBlockAndUpdate(at.at, state));
                for (var player : actors) {
                    player.closeContainer();
                    var data = FTBChunksAPI.api().getManager().getOrCreateData(player);
                    for (var claim : List.copyOf(data.getClaimedChunks())) claim.unclaim(player.server.createCommandSourceStack(), true);
                    ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedOut(player);
                    player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                }
            } finally {
                forced.forEach(chunk -> TestChunkHolds.release(hub, chunk.x, chunk.z));
                channels.forEach(EmbeddedChannel::finishAndReleaseAll);
            }
        }
    }
}
