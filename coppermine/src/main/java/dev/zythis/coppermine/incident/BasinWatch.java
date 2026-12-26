package dev.zythis.coppermine.incident;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crank.HandCrankBlock;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlock;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import dev.zythis.coppermine.IndustrialProfile;
import dev.zythis.coppermine.mixin.BasinOverflowAccess;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.items.IItemHandler;

/** One local opt-in, owned by the integrated server thread. No packets, player IDs or world coordinates exported. */
@EventBusSubscriber(modid = "coppermine")
public final class BasinWatch {
    private static final Set<String> ITEMS = Set.of("coppermine:quartz_chips", "coppermine:clay_dust",
            "coppermine:ceramic_seal", "minecraft:quartz", "minecraft:quartz_block", "minecraft:quartz_bricks",
            "minecraft:clay_ball", "minecraft:clay");
    private static final List<ResourceLocation> RECIPES = List.of("coppermine:industry/ceramic_seal",
            "coppermine:industry/ceramic_seal_bulk", "coppermine:quartz_from_quartz_chips",
            "coppermine:clay_ball_from_dust", "minecraft:quartz_block", "minecraft:quartz_bricks",
            "minecraft:clay").stream().map(ResourceLocation::parse).toList();
    private static final int MAX_DROPS = 32;
    private static final int MAX_WATCH_TICKS = 20 * 60 * 5;
    private static BasinWatch active;

    private final ServerPlayer owner;
    private final ServerLevel level;
    private final BasinBlockEntity basin;
    private final MechanicalPressBlockEntity press;
    private final Path folder;
    private final Consumer<String> feedback;
    private final IncidentLog log = new IncidentLog();
    private final int expiry;

    private BasinWatch(ServerPlayer owner, BasinBlockEntity basin, MechanicalPressBlockEntity press,
                       Path folder, Consumer<String> feedback) {
        this.owner = owner;
        this.level = owner.serverLevel();
        this.basin = basin;
        this.press = press;
        this.folder = folder;
        this.feedback = feedback;
        this.expiry = tick() + MAX_WATCH_TICKS;
    }

    private static boolean privateSession(MinecraftServer server) {
        return !server.isDedicatedServer() && !server.isPublished() && server.getPlayerCount() == 1
                && server.isSingleplayerOwner(server.getPlayerList().getPlayers().getFirst().getGameProfile());
    }

    public static void toggle(MinecraftServer server, BlockPos target, Path folder, Consumer<String> feedback) {
        if (!privateSession(server)) {
            feedback.accept("private");
            return;
        }
        if (active != null) {
            active.stop("stopped");
            return;
        }
        var player = server.getPlayerList().getPlayers().getFirst();
        var level = player.serverLevel();
        if (target == null || !level.hasChunkAt(target) || !target.closerToCenterThan(player.position(), 7)) {
            feedback.accept("aim");
            return;
        }
        var block = level.getBlockState(target);
        var pos = target;
        if (AllBlocks.HAND_CRANK.has(block)) pos = target.relative(block.getValue(HandCrankBlock.FACING).getOpposite()).below(2);
        else if (AllBlocks.MECHANICAL_PRESS.has(block)) pos = target.below(2);
        if (!level.hasChunkAt(pos) || !pos.closerToCenterThan(player.position(), 8)
                || !(level.getBlockEntity(pos) instanceof BasinBlockEntity basin)
                || !(level.getBlockEntity(pos.above(2)) instanceof MechanicalPressBlockEntity press)) {
            feedback.accept("aim");
            return;
        }
        active = new BasinWatch(player, basin, press, folder, feedback);
        active.log.observe(active.tick(), active.state());
        feedback.accept("watching");
    }

    public static void mark(MinecraftServer server, long clientTick, Consumer<String> feedback) {
        if (active == null || active.owner.server != server || !active.valid()) {
            feedback.accept("inactive");
            return;
        }
        feedback.accept("saving " + active.log.mark(active.tick(), clientTick));
    }

    private int tick() { return owner.server.getTickCount(); }

    private boolean valid() {
        return privateSession(owner.server) && owner.server.getPlayerList().getPlayers().getFirst() == owner
                && owner.level() == level && !owner.isRemoved() && !basin.isRemoved() && !press.isRemoved()
                && basin.getBlockPos().closerToCenterThan(owner.position(), 8) && level.hasChunkAt(basin.getBlockPos());
    }

    @SubscribeEvent
    public static void sample(ServerTickEvent.Post event) {
        var watch = active;
        if (watch == null || event.getServer() != watch.owner.server) return;
        long start = System.nanoTime();
        if (!watch.valid()) {
            active = null;
            watch.feedback.accept(watch.log.marked() ? "failed" : "stopped");
            return;
        }
        int tick = watch.tick();
        watch.log.observe(tick, watch.state());
        watch.log.timed(System.nanoTime() - start);
        if (watch.log.due(tick) || (tick >= watch.expiry && !watch.log.marked())) watch.stop("expired");
    }

    @SubscribeEvent
    public static void shutdown(ServerStoppedEvent event) {
        if (active != null && active.owner.server == event.getServer()) active = null;
    }

    private static String version(String mod) {
        return ModList.get().getModContainerById(mod).map(c -> c.getModInfo().getVersion().toString()).orElse("unknown");
    }

    private void stop(String reason) {
        active = null;
        if (!log.marked() || !valid()) {
            feedback.accept(log.marked() ? "failed" : reason);
            return;
        }
        var result = log.finish(tick(), state());
        var jar = ModList.get().getModContainerById("coppermine").orElseThrow().getModInfo().getOwningFile()
                .getFile().getFilePath();
        var build = new IncidentArchive.Build(IndustrialProfile.active(owner.server).id(), version("minecraft"),
                version("neoforge"), version("coppermine"), version("create"),
                AllConfigs.server().recipes.allowShapedSquareInPress.get(),
                press.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).getName(), jar);
        IncidentArchive.save(folder, result, build, status -> feedback.accept(status + " " + result.incident()));
    }

    public static void crank(ServerPlayer player, BlockPos pos, InteractionHand hand, BlockHitResult hit) {
        var watch = active;
        if (watch == null || watch.owner != player || !watch.valid()
                || !pos.relative(watch.level.getBlockState(pos).getValue(HandCrankBlock.FACING).getOpposite())
                        .equals(watch.press.getBlockPos())) return;
        var point = hit.getLocation();
        watch.log.add(watch.tick(), "crank", "local", "server", "result", "accepted",
                new IncidentLog.Evidence(watch.state(), null, hit.getDirection().getName(), hand.name(),
                        List.of(point.x - pos.getX(), point.y - pos.getY(), point.z - pos.getZ()), null));
    }

    /** Called only from Create's committing two-argument overload. Never re-run matching or random rolls. */
    public static void apply(BasinBlockEntity basin, Recipe<?> recipe, Boolean committed) {
        var watch = active;
        if (watch == null || watch.basin != basin || !watch.valid()) return;
        String id = "unknown";
        for (var key : RECIPES) {
            var holder = watch.level.getRecipeManager().byKey(key);
            if (holder.isPresent() && holder.get().value() == recipe) {
                id = key.toString();
                break;
            }
        }
        if (id.equals("unknown")) watch.log.gap("unknown_recipe");
        watch.log.add(watch.tick(), "apply", "world", "press", committed == null ? "pre" : "result",
                committed == null ? "pending" : committed ? "committed" : "refused",
                new IncidentLog.Evidence(watch.state(), id, null, null, null, null));
    }

    static String item(ItemStack stack) {
        if (stack.isEmpty()) return "";
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        return ITEMS.contains(id) ? id : "";
    }

    private void count(Map<String,Integer> counts, ItemStack stack) {
        String id = item(stack);
        if (!id.isEmpty()) counts.merge(id, stack.getCount(), Integer::sum);
        else if (!stack.isEmpty()) log.gap("unsupported_basin_item");
    }

    private Map<String,Integer> contents(IItemHandler inventory) {
        var counts = new HashMap<String,Integer>();
        for (int i = 0; i < inventory.getSlots(); i++) count(counts, inventory.getStackInSlot(i));
        return Map.copyOf(counts);
    }

    private IncidentLog.State state() {
        var slots = new ArrayList<IncidentLog.Slot>();
        var player = new HashMap<String,Integer>();
        var inventory = owner.getInventory();
        for (int i = -1; i < inventory.getContainerSize(); i++) {
            var stack = i < 0 ? owner.containerMenu.getCarried() : inventory.getItem(i);
            String id = item(stack);
            if (id.isEmpty()) continue;
            slots.add(new IncidentLog.Slot(i, id, stack.getCount()));
            player.merge(id, stack.getCount(), Integer::sum);
        }
        var items = new ArrayList<ItemEntity>();
        level.getEntities(EntityType.ITEM, new AABB(basin.getBlockPos()).inflate(2), ItemEntity::isAlive, items, MAX_DROPS + 1);
        var drops = new HashMap<String,Integer>();
        if (items.size() > MAX_DROPS) log.gap("drop_limit");
        for (var entity : items) {
            var stack = entity.getItem();
            if (!item(stack).isEmpty()) count(drops, stack);
        }
        var overflow = new HashMap<String,Integer>();
        var buffer = ((BasinOverflowAccess)basin).coppermine$overflow();
        if (buffer.size() > MAX_DROPS) log.gap("overflow_limit");
        for (int i = 0; i < Math.min(buffer.size(), MAX_DROPS); i++) count(overflow, buffer.get(i));
        if (basin.getBlockState().getValue(BasinBlock.FACING) != Direction.DOWN) log.gap("external_output");
        var filter = basin.getFilter().getFilter();
        if (!filter.isEmpty() && item(filter).isEmpty()) log.gap("unsupported_filter");
        return new IncidentLog.State(contents(basin.getInputInventory()), contents(basin.getOutputInventory()),
                Map.copyOf(overflow), Map.copyOf(drops), Map.copyOf(player), List.copyOf(slots),
                press.getSpeed(), press.pressingBehaviour.running, item(filter),
                BasinBlockEntity.getHeatLevelOf(level.getBlockState(basin.getBlockPos().below())).name());
    }
}
