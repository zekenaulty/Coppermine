package doorprobe;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Observe a single empty Copper Barrel. No registry, ticket, access or rewards. */
@Mod(value = "doorprobe", dist = Dist.DEDICATED_SERVER)
public final class DoorProbe {
    static final BlockPos SITE = new BlockPos(40, -60, 40);
    static final String USER = "DoorKeeper";
    static final Gson JSON = new Gson();

    ServerLevel level;
    String mode = "idle", outcome = "none";
    UUID actor;
    int slot, uses, destroyed, places, denied, eventCount = -1, finalCount = -1;
    int invalidations, unloads, cycles, reloads;
    boolean pending, cancelled, beforeAir, handMatches, sameOnUnload, unloadMatches;
    boolean priorVeto, stampedAtEvent, replacementAtUnload;
    long lifetimeAtPlace = -1, eventTick = -1, settledTick = -1, unloadTick = -1;
    ItemStack before = ItemStack.EMPTY;
    BlockEntity atEvent, installed, replacement;
    CompoundTag nativeImage;
    PlayerSample saved;
    int saves;
    final ICapabilityInvalidationListener invalidated = () -> {
        invalidations++;
        return true;
    };

    public DoorProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-witness396")
                || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".doorprobe")).strip().equals("witness396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(this::commands);
        bus.addListener(this::use);
        bus.addListener(this::destroy);
        bus.addListener(EventPriority.LOWEST, true, BlockEvent.EntityPlaceEvent.class, this::place);
        bus.addListener(this::tick);
        bus.addListener(this::unload);
        bus.addListener(this::playerSave);
    }

    LevelChunk chunk() {
        return level.getChunkSource().getChunkNow(SITE.getX() >> 4, SITE.getZ() >> 4);
    }

    BlockEntity existing() {
        var c = chunk();
        return c == null ? null : c.getBlockEntities().get(SITE);
    }

    static boolean stamped(CustomData data) {
        if (data == null) return false;
        var tag = data.copyTag();
        return tag.size() == 3 && tag.getString("Seat").equals("QA396") && tag.getInt("Serial") == 71
                && tag.getInt("Generation") == 1;
    }

    static boolean barrel(BlockEntity be) {
        return be != null && !be.isRemoved()
                && be.getClass().getName().equals("dev.zythis.coppermine.TieredStorageEntity")
                && BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).toString()
                    .equals("coppermine:copper_barrel")
                && stamped(be.components().get(DataComponents.CUSTOM_DATA));
    }

    // QA-only read of the gallery's package-private lifetime, never a serialized identity.
    static long lifetime(BlockEntity be) {
        if (be == null) return -1;
        try {
            var m = be.getClass().getDeclaredMethod("galleryLifetime");
            return m.trySetAccessible() ? (long) m.invoke(be) : -2;
        } catch (ReflectiveOperationException ex) {
            return -2;
        }
    }

    void use(UseItemOnBlockEvent event) {
        if (level == null || event.getLevel() != level || mode.equals("idle") || pending
                || event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK
                || !(event.getPlayer() instanceof ServerPlayer player) || !player.getGameProfile().getName().equals(USER)
                || event.getHand() != InteractionHand.MAIN_HAND || !player.getOffhandItem().isEmpty()
                || !event.getPos().equals(SITE.below()) || event.getFace() != Direction.UP
                || !new BlockPlaceContext(event.getUseOnContext()).getClickedPos().equals(SITE)) return;
        var stack = event.getItemStack();
        if (stack.getCount() != 1 || !stamped(stack.get(DataComponents.CUSTOM_DATA))
                || !BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals("coppermine:copper_barrel")) return;
        uses++;
        actor = player.getUUID();
        slot = player.getInventory().selected;
        before = stack.copy();
        beforeAir = chunk() != null && chunk().getBlockState(SITE).isAir();
        pending = true;
        atEvent = null;
        eventCount = finalCount = -1;
        eventTick = settledTick = -1;
        cancelled = handMatches = priorVeto = stampedAtEvent = false;
    }

    void destroy(PlayerDestroyItemEvent event) {
        if (pending && event.getEntity().getUUID().equals(actor) && event.getHand() == InteractionHand.MAIN_HAND
                && ItemStack.isSameItemSameComponents(before, event.getOriginal())) destroyed++;
    }

    void place(BlockEvent.EntityPlaceEvent event) {
        if (level == null || event.getLevel() != level || !event.getPos().equals(SITE)) return;
        places++;
        if (!pending || event instanceof BlockEvent.EntityMultiPlaceEvent
                || !(event.getEntity() instanceof ServerPlayer player) || !player.getUUID().equals(actor)) return;
        eventTick = level.getGameTime();
        priorVeto = event.isCanceled();
        if (mode.equals("cancel")) event.setCanceled(true);
        cancelled = event.isCanceled();
        if (cancelled) denied++;
        eventCount = player.getMainHandItem().getCount();
        handMatches = ItemStack.matches(before, player.getMainHandItem());
        atEvent = existing();
        stampedAtEvent = barrel(atEvent);
    }

    void tick(ServerTickEvent.Post event) {
        if (level == null) {
            level = event.getServer().overworld();
            level.registerCapabilityListener(SITE, invalidated);
        }
        if (!pending) return;
        pending = false;
        settledTick = level.getGameTime();
        mode = "idle";
        outcome = "unknown";
        var player = event.getServer().getPlayerList().getPlayer(actor);
        if (player == null || player.level() != level || player.getInventory().selected != slot
                || !player.getOffhandItem().isEmpty() || !beforeAir || atEvent == null || chunk() == null) return;
        var hand = player.getMainHandItem();
        finalCount = hand.getCount();
        if (cancelled) {
            if (ItemStack.matches(hand, before) && existing() == null && chunk().getBlockState(SITE).isAir())
                outcome = "rolled-back";
        } else if (hand.isEmpty() && existing() == atEvent && barrel(atEvent)) {
            installed = atEvent;
            nativeImage = installed.saveWithFullMetadata(level.registryAccess());
            lifetimeAtPlace = lifetime(installed);
            outcome = "observed";
        }
    }

    void unload(ChunkEvent.Unload event) {
        if (level == null || event.getLevel() != level || !(event.getChunk() instanceof LevelChunk c)
                || !c.getPos().equals(new net.minecraft.world.level.ChunkPos(SITE))) return;
        unloads++;
        unloadTick = level.getGameTime();
        var be = c.getBlockEntities().get(SITE);
        sameOnUnload = be != null && be == installed;
        replacementAtUnload = be != null && be == replacement;
        unloadMatches = be != null && be.saveWithFullMetadata(level.registryAccess()).equals(nativeImage);
    }

    record PlayerSample(int sequence, long tick, int inFile, int liveUses, int diskUses) {}

    // Read only this disposable player's files. Capture the split before PlayerList saves stats.
    void playerSave(PlayerEvent.SaveToFile event) {
        if (level == null || !(event.getEntity() instanceof ServerPlayer player)
                || player.level() != level || !player.getGameProfile().getName().equals(USER)) return;
        var server = level.getServer();
        var dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).toAbsolutePath().normalize();
        if (!dir.equals(Path.of("world/playerdata").toAbsolutePath().normalize())) return;
        var id = player.getUUID().toString();
        var dat = dir.resolve(id + ".dat");
        var stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json");
        saved = null;
        try {
            if (!dat.toRealPath().equals(dat) || !stats.toRealPath().equals(stats.toAbsolutePath().normalize())
                    || Files.size(dat) > 1_048_576 || Files.size(stats) > 262_144) return;
            var stock = NbtIo.readCompressed(dat, NbtAccounter.create(8_388_608)).getList("Inventory", 10);
            String key = "coppermine:copper_barrel";
            int count = 0;
            for (int i = 0; i < stock.size(); i++) {
                var item = stock.getCompound(i);
                if (key.equals(item.getString("id"))) count += item.getInt("count");
            }
            var disk = JsonParser.parseString(Files.readString(stats)).getAsJsonObject().getAsJsonObject("stats");
            var used = disk.getAsJsonObject("minecraft:used");
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(key));
            saved = new PlayerSample(++saves, level.getGameTime(), count, player.getStats().getValue(Stats.ITEM_USED, item),
                    used == null || !used.has(key) ? 0 : used.get(key).getAsInt());
        } catch (IOException | RuntimeException ignored) {
            // Absence or unreadability is unknown. Do not throw into the player's save operation.
        }
    }

    record Report(long tick, String mode, String outcome, int uses, int destroyed, int places, int denied,
                  int eventCount, int finalCount, boolean handMatches, boolean loaded, boolean stamped,
                  boolean same, boolean removed, boolean equalImage, long originalLife, long life,
                  int invalidations, int unloads, boolean sameOnUnload, boolean unloadMatches,
                  int cycles, int reloads, boolean priorVeto, boolean stampedAtEvent, boolean replacementAtUnload,
                  long eventTick, long settledTick, long unloadTick, PlayerSample playerSave) {}

    String read() {
        var be = existing();
        return JSON.toJson(new Report(level.getGameTime(), mode, outcome, uses, destroyed, places, denied,
                eventCount, finalCount, handMatches, chunk() != null, barrel(be),
                be != null && be == installed, installed != null && installed.isRemoved(),
                be != null && be.saveWithFullMetadata(level.registryAccess()).equals(nativeImage),
                lifetimeAtPlace, lifetime(be), invalidations, unloads, sameOnUnload, unloadMatches, cycles, reloads,
                priorVeto, stampedAtEvent, replacementAtUnload, eventTick, settledTick, unloadTick, saved));
    }

    boolean control(String action) {
        if (level == null || pending || !mode.equals("idle")) return false;
        var player = level.getServer().getPlayerList().getPlayerByName(USER);
        if (player == null || player.level() != level || !player.canInteractWithBlock(SITE, 0)
                || chunk() == null) return false;
        var be = existing();
        if (action.equals("cancel") || action.equals("allow")) {
            if (be != null || installed != null || !chunk().getBlockState(SITE).isAir()) return false;
            mode = action;
            return true;
        }
        if (!barrel(be) || be != installed) return false;
        var image = be.saveWithFullMetadata(level.registryAccess());
        if (!image.equals(nativeImage) || !image.getList("Items", 10).isEmpty()) return false;
        switch (action) {
            case "cycle" -> {
                // One method call spans the entire change. Tick samples cannot see the missing stamp.
                var old = be.components();
                boolean missing;
                try {
                    be.setComponents(DataComponentMap.EMPTY);
                    missing = !barrel(be);
                } finally {
                    be.setComponents(old);
                }
                if (!missing) return false;
                cycles++;
            }
            case "reload" -> {
                be.loadWithComponents(image.copy(), level.registryAccess());
                reloads++;
            }
            case "replace" -> {
                var other = BlockEntity.loadStatic(SITE, be.getBlockState(), image.copy(), level.registryAccess());
                if (other == null || other == be || !barrel(other)) return false;
                level.setBlockEntity(other);
                other.setChanged();
                if (existing() != other || !be.isRemoved()) return false;
                replacement = other;
            }
            default -> { return false; }
        }
        return true;
    }

    void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("doorprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null)
                .executes(ctx -> {
                    if (level == null) return 0;
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal(read()), false);
                    return 1;
                });
        for (var action : new String[]{"cancel", "allow", "cycle", "reload", "replace"}) {
            root.then(Commands.literal(action).executes(ctx -> {
                if (!control(action)) return 0;
                ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal(action), false);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }
}
