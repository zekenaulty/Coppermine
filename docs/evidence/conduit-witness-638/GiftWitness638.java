package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action;
import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;

/** Compiled only inside the private -PcopperTests archive created by replay.py. */
@EventBusSubscriber(modid = "coppermine")
public final class GiftWitness638 {
    private static final Path REQUEST = Path.of("gift638.request");
    private static boolean done;
    private static final List<String> trace = new ArrayList<>();
    private static final List<EmbeddedChannel> wires = new ArrayList<>();

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException("HOLD " + reason);
    }

    private static void note(Object... data) {
        trace.add(String.join("\t", Arrays.stream(data).map(String::valueOf).toList()));
    }

    // Observe the list that actually changes, including the stack returned by List.set.
    // No disk operation or callback is inserted between the two writes.
    static void observe(String edge, Inventory inventory, int slot, ItemStack displaced,
                        CopperlineConduitEntity host, ConduitHardware.Key key, Action action) {
        var stack = inventory.items.get(slot);
        var pos = host.getBlockPos();
        note(edge, action, inventory.player.getUUID(), slot, stack.getCount(),
                displaced == null ? "-" : displaced.getCount(), host.getLevel().dimension().location(),
                pos.getX(), pos.getY(), pos.getZ(), key.arm().getName(), key.domain(), key.color(),
                host.hardware().count(key), host.portRevision(),
                stack.is(WaterMillContent.gearStage()), displaced == null || displaced.is(WaterMillContent.gearStage()));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) throws Exception {
        if (done || !Files.isRegularFile(REQUEST)) return;
        var server = event.getServer();
        var level = server.overworld();
        var spawn = level.getSharedSpawnPos();
        var at = new BlockPos((spawn.getX() & ~15) + 8, 192, (spawn.getZ() & ~15) + 8);
        if (server.getTickCount() < 10 || (server.getTickCount() < 200
                && (!level.hasChunkAt(at) || !level.isPositionEntityTicking(at)))) return;
        done = true;
        var fields = Files.readString(REQUEST).strip().split(" ");
        require(fields.length == 4 && Files.isRegularFile(Path.of(".mcbotty-disposable"))
                && !StationUpgradeOrder.enabled() && server.isDedicatedServer() && level.getSeed() == 638178 && server.getPlayerCount() == 0,
                "wrong environment");
        String phase = fields[0];
        require(Set.of("install", "return", "clean", "rollback").contains(phase), "wrong phase");
        Path file = Files.createFile(Path.of(phase + ".tsv"));
        try {
            require(level.hasChunkAt(at) && level.isPositionEntityTicking(at), "spawn not ready");
            note("boot", phase, fields[1], fields[2], fields[3], at.getX(), at.getY(), at.getZ(),
                    level.getGameTime(), UUID.randomUUID());
            new Trial(level, at).run(phase, UUID.fromString(fields[2]), UUID.fromString(fields[3]));
            note("end", phase);
        } finally {
            try {
                Files.write(file, trace, StandardOpenOption.WRITE);
            } finally {
                server.halt(false);
            }
        }
    }

    private static final class Trial {
        final ServerLevel level;
        final BlockPos at;
        CopperlineConduitEntity pipe;
        ServerPlayer maker, buddy;

        Trial(ServerLevel level, BlockPos at) {
            this.level = level;
            this.at = at;
        }

        // Survival actors follow ConduitWorldGameTests.actor. The wire has no client.
        ServerPlayer actor(UUID id, String name, BlockPos pos, boolean load) throws Exception {
            var p = CopperlineGameTests.actor(level, new GameProfile(id, name));
            var wire = p.connection.getConnection();
            wires.add(new EmbeddedChannel(wire));
            NetworkRegistry.configureMockConnection(wire);
            p.connection = new ServerGamePacketListenerImpl(p.server, wire, p,
                    new CommonListenerCookie(p.getGameProfile(), 0, ClientInformation.createDefault(), false,
                            ConnectionType.NEOFORGE)) {
                @Override public void send(Packet<?> packet) {}
            };
            p.setGameMode(GameType.SURVIVAL);
            p.setShiftKeyDown(false);
            p.setNoGravity(true);
            p.setPos(Vec3.atBottomCenterOf(pos));
            var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
            teams.playerLoggedIn(p, id, name);
            level.addNewPlayer(p);
            var file = p.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat");
            require(Files.exists(file) == load && !Files.isSymbolicLink(file), "player generation");
            if (load) {
                var nbt = NbtIo.readCompressed(file, NbtAccounter.create(8388608));
                require(nbt.getUUID("UUID").equals(id), "wrong actor");
                p.getInventory().load(nbt.getList("Inventory", 10));
            }
            return p;
        }

        void savePlayers() throws Exception {
            // Fixture actors are level members but not socket logins. Use the server's own
            // player data writer explicitly, without a fallback serializer.
            var fields = Arrays.stream(PlayerList.class.getDeclaredFields())
                    .filter(f -> f.getType() == PlayerDataStorage.class).toList();
            require(fields.size() == 1, "native writer missing");
            var field = fields.getFirst();
            field.setAccessible(true);
            var storage = (PlayerDataStorage) field.get(level.getServer().getPlayerList());
            storage.save(maker);
            storage.save(buddy);
        }

        void setup() {
            for (BlockPos p : List.of(at, at.north(), at.west(), at.above(), at.south(2)))
                require(level.isEmptyBlock(p), "occupied fixture");
            level.setBlockAndUpdate(at.west(), ProjectTableContent.BLOCK.get().defaultBlockState());
            level.setBlockAndUpdate(at.north(), Blocks.BARREL.defaultBlockState());
            var block = SolarThermalContent.CONDUIT.get();
            level.setBlockAndUpdate(at, block.defaultBlockState());
            pipe = (CopperlineConduitEntity) level.getBlockEntity(at);
            pipe.port(ConduitDomain.ITEM, Direction.WEST).insert = true;
            var port = pipe.port(KEY.domain(), KEY.arm());
            port.extract = true;
            port.extractChannel = KEY.color();
            port.control = ConduitPort.Control.WITHOUT_SIGNAL;
            port.signalChannel = -1;
            pipe.portsChanged();
            level.setBlockAndUpdate(at, block.computeArms(level, at, pipe.getBlockState()));
        }

        void craftAndGive() {
            var table = at.south(2);
            level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
            var inv = maker.getInventory();
            require(inv.isEmpty() && buddy.getInventory().isEmpty(), "unexpected starting stock");
            inv.setItem(12, new ItemStack(Items.IRON_NUGGET, 11));
            buddy.getInventory().setItem(14, new ItemStack(Items.GOLD_NUGGET, 17));
            var menu = new CraftingMenu(7, inv, ContainerLevelAccess.create(level, table));
            maker.containerMenu = menu;
            menu.getSlot(1).set(new ItemStack(AllBlocks.COGWHEEL.get(), 4));
            menu.getSlot(2).set(new ItemStack(AllBlocks.LARGE_COGWHEEL.get(), 4));
            menu.getSlot(3).set(new ItemStack(AllBlocks.SHAFT.get(), 4));
            menu.broadcastChanges();
            menu.clicked(0, 0, ClickType.QUICK_MOVE, maker);
            for (int i = 0; i <= 9; i++) require(!menu.getSlot(i).hasItem(), "craft residue");
            maker.closeContainer();
            require(inv.countItem(WaterMillContent.gearStage()) == 4, "recipe");
            int slot = inv.findSlotMatchingItem(ConduitHardware.stage());
            require(slot >= 0 && inv.getItem(slot).getCount() == 4, "no stack of four");
            var gift = maker.drop(inv.removeItem(slot, 2), false, true);
            require(gift != null && level.getEntity(gift.getId()) == gift && gift.getItem().getCount() == 2, "drop");
            gift.setPos(buddy.position());
            gift.setNoPickUpDelay();
            gift.playerTouch(buddy);
            require(gift.isRemoved(), "unclaimed gift");
            stock("gift", 2, 0);
        }

        void stock(String label, int balance, int fitted) {
            var item = WaterMillContent.gearStage();
            var reading = ConduitHardwareEdit.inspect(buddy, pipe, KEY);
            require(reading.installed() == fitted && reading.configured()
                    && reading.usable() == !label.equals("denied"), "unexpected gate " + reading);
            require(maker.getInventory().countItem(item) == 2 && buddy.getInventory().countItem(item) == balance
                    && pipe.hardware().count(KEY) == fitted && pipe.hardware().installed().size() == fitted,
                    "stage accounting " + label);
            for (var p : List.of(maker, buddy))
                require(p.inventoryMenu.getCarried().isEmpty() && p.containerMenu.getCarried().isEmpty(), "cursor");
            require(level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(4)).isEmpty(), "loose stock");
            note("stock", label, maker.getInventory().countItem(item), buddy.getInventory().countItem(item),
                    pipe.hardware().count(KEY));
        }

        UUID preview(ConduitStageSession local, Action action) {
            int face = KEY.arm().ordinal();
            var selection = local.select(buddy, face, 0, KEY.color());
            require(selection != null && selection.reading().key().equals(KEY)
                    && selection.reading().installed() == (action == INSTALL ? 0 : 1), "wrong local selection");
            var quote = local.preview(buddy, face, 0, KEY.color(), action);
            require(quote.verdict() == READY && quote.token() != null, "local preview " + quote.verdict());
            return quote.token();
        }

        StationUpgradeBatch station(ServerPlayer p, Action action) {
            var menu = new ProjectTableMenu(8, p.getInventory(), ProjectTableEntity.at(level, at.west()));
            p.containerMenu = menu;
            require(menu.clickMenuButton(p, ProjectTableMenu.SIDES), "station sides");
            var edits = menu.explorer.edits;
            var request = new StationExplorer.Request(menu.containerId, 1, menu.front(), Direction.EAST, 0, -1);
            // Staged tracking only. Nothing outside this loaded fixture is asserted visible.
            var view = edits.open(p, menu, request, pos -> level.hasChunkAt(pos));
            var batch = edits.upgrades;
            var index = batch.open(p, menu, view.cursor(), pos -> level.hasChunkAt(pos));
            require(index.survey() != null && index.survey().complete() && index.survey().size() == 1, "survey");
            var row = index.survey().rows().getFirst();
            require(menu.pos().offset(row.offset()).equals(at) && row.ordinary()
                    && row.reading().key().equals(KEY) && row.reading().installed() == (action == INSTALL ? 0 : 1),
                    "wrong station row");
            var quote = batch.preview(p, menu, index.token(), 1L, action, false);
            require(quote.verdict() == READY && quote.amount() == 1 && batch.begin(p, menu, quote.token()) == READY,
                    "station preview");
            note("station", action, p.getUUID(), quote.token(), row.reading().installed(), "READY");
            return batch;
        }

        void install() {
            craftAndGive();
            ConduitMenu.open(buddy, pipe, KEY.arm());
            var local = ((ConduitMenu) buddy.containerMenu).stages;
            var token = preview(local, INSTALL);
            var before = buddy.getInventory().save(new ListTag());
            long revision = pipe.portRevision();
            level.setBlockAndUpdate(at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            var result = local.confirm(buddy, token);
            require(result == UNAVAILABLE && local.confirm(buddy, token) == STALE && level.hasNeighborSignal(at)
                    && pipe.portRevision() == revision && before.equals(buddy.getInventory().save(new ListTag())),
                    "power changed " + result);
            note("signal", result, "STALE");
            stock("denied", 2, 0);
            level.setBlockAndUpdate(at.above(), Blocks.AIR.defaultBlockState());
            buddy.closeContainer();
            var batch = station(buddy, INSTALL);
            var step = batch.tick(buddy, (ProjectTableMenu) buddy.containerMenu);
            require(step.verdict() == CHANGED && step.completed() == 1 && !batch.running(), "installation " + step);
            stock("installed", 1, 1);
        }

        void noRoom(ConduitStageSession local) {
            var token = preview(local, RECOVER);
            var inv = buddy.getInventory();
            var before = inv.save(new ListTag());
            // Keep the spare out of the 36 acceptable destinations. Never destroy a spare to fill the bag.
            int slot = inv.findSlotMatchingItem(ConduitHardware.stage());
            require(slot >= 0 && buddy.getOffhandItem().isEmpty(), "spare");
            buddy.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, inv.removeItemNoUpdate(slot));
            var filler = new ArrayList<Integer>();
            for (int i = 0; i < inv.items.size(); i++) if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, new ItemStack(Items.STONE, 64));
                filler.add(i);
            }
            var full = inv.save(new ListTag());
            var result = local.confirm(buddy, token);
            require(result == NO_SPACE && full.equals(inv.save(new ListTag())) && pipe.hardware().count(KEY) == 1,
                    "full bag " + result);
            for (int i : filler) inv.removeItemNoUpdate(i);
            var spare = buddy.getOffhandItem();
            buddy.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
            inv.setItem(slot, spare);
            require(local.confirm(buddy, token) == STALE && before.equals(inv.save(new ListTag())), "full replay");
            note("full", result, "STALE");
        }

        void recover() {
            ConduitMenu.open(buddy, pipe, KEY.arm());
            var local = ((ConduitMenu) buddy.containerMenu).stages;
            noRoom(local);
            var token = preview(local, RECOVER);
            var batch = station(maker, RECOVER);
            stock("both-ready", 1, 1);
            var other = maker.getInventory().save(new ListTag());
            require(local.confirm(buddy, token) == CHANGED && local.confirm(buddy, token) == STALE, "local return");
            var step = batch.tick(maker, (ProjectTableMenu) maker.containerMenu);
            note("race", token, "CHANGED", "STALE", step.verdict(), step.completed(), step.skipped());
            require(step.verdict() == STALE && step.completed() == 0 && step.skipped() == 1 && !batch.running()
                    && other.equals(maker.getInventory().save(new ListTag())), "losing station " + step);
            stock("returned", 2, 0);
        }

        void run(String phase, UUID first, UUID second) throws Exception {
            boolean fresh = phase.equals("install");
            if (fresh) setup();
            else pipe = (CopperlineConduitEntity) level.getBlockEntity(at);
            require(pipe != null && pipe.getBlockState().is(SolarThermalContent.CONDUIT.get()), "ordinary host");
            maker = actor(first, "Maker638", at.south(), !fresh);
            buddy = actor(second, "Buddy638", at.west().north(), !fresh);
            var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
            require(!teams.getTeamForPlayer(maker).orElseThrow().getId().equals(
                    teams.getTeamForPlayer(buddy).orElseThrow().getId()), "same team");
            if (fresh) install();
            else if (phase.equals("return")) {
                stock("restart", 1, 1);
                recover();
            } else {
                // Observation only. Do not attempt a recovery in either cold copy.
                stock(phase, phase.equals("clean") ? 2 : 1, 0);
            }
            for (var p : List.of(maker, buddy)) p.closeContainer();
            if (fresh || phase.equals("return")) savePlayers();
            for (var p : List.of(maker, buddy)) {
                teams.playerLoggedOut(p);
                level.removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
            }
            for (var channel : wires) channel.finishAndReleaseAll();
        }
    }
}
