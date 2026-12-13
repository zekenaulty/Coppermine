package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DungeonContent {
    private DungeonContent() {}
    public static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, Copperline.id("dungeon"));
    private static final String ENTRY = "DungeonEntry";
    private static final int MAX_PLOTS = 32 * 7000;
    private static final DeferredRegister<MapCodec<? extends net.minecraft.world.level.chunk.ChunkGenerator>> GENERATORS =
        DeferredRegister.create(Registries.CHUNK_GENERATOR, "mycraft");
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "mycraft");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "mycraft");

    public static final java.util.function.Supplier<DungeonGate> GATE = BLOCKS.register("dungeon_gate", () ->
        new DungeonGate(BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_BRICKS).strength(8, 1200).lightLevel(state -> 12)));
    public static final java.util.function.Supplier<Item> GATE_ITEM = ITEMS.register("dungeon_gate", () ->
        new BlockItem(GATE.get(), new Item.Properties()) {
            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("guide.mycraft.gate.dungeon_gate"));
                lines.add(Component.translatable("guide.mycraft.gate.use"));
                lines.add(Component.translatable("guide.mycraft.gate.move"));
            }
        });
    public static final java.util.function.Supplier<Item> HEARTHSTONE = ITEMS.register("hearthstone", () ->
        new Item(new Item.Properties().stacksTo(1)) {
            @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
                var stack = player.getItemInHand(hand);
                if (player instanceof ServerPlayer serverPlayer && returnHome(serverPlayer)) {
                    player.getCooldowns().addCooldown(this, 100);
                }
                return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
            }
            @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                lines.add(Component.translatable("item.mycraft.hearthstone.hint"));
                lines.add(Component.translatable("item.mycraft.hearthstone.passage"));
            }
        });

    static void register(IEventBus bus) {
        GENERATORS.register("dungeon_maze", () -> DungeonGenerator.CODEC);
        GENERATORS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) event.accept(GATE_ITEM.get());
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) event.accept(HEARTHSTONE.get());
        });
    }

    static BlockPos plot(int index) {
        return new BlockPos((index % 32 + 1) * 4096 + 37, DungeonLayout.HOME_FLOOR + 1, index / 32 * 4096 + 37);
    }

    static final class Homes extends SavedData {
        final LinkedHashMap<UUID, Integer> plots = new LinkedHashMap<>();
        int next;

        static Homes of(ServerLevel dungeon) {
            return dungeon.getDataStorage().computeIfAbsent(new Factory<>(Homes::new, Homes::load, null), "mycraft_dungeon_homes");
        }
        static Homes load(CompoundTag tag, HolderLookup.Provider registries) {
            var result = new Homes();
            result.next = Math.clamp(tag.getInt("Next"), 0, MAX_PLOTS);
            for (var entry : tag.getList("Homes", 10)) {
                var home = (CompoundTag) entry;
                int plot = home.getInt("Plot");
                if (home.hasUUID("Owner") && plot >= 0 && plot < MAX_PLOTS) {
                    result.plots.put(home.getUUID("Owner"), plot);
                    result.next = Math.max(result.next, plot + 1);
                }
            }
            return result;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var homes = new ListTag();
            plots.forEach((owner, plot) -> {
                var entry = new CompoundTag();
                entry.putUUID("Owner", owner);
                entry.putInt("Plot", plot);
                homes.add(entry);
            });
            tag.put("Homes", homes);
            tag.putInt("Next", next);
            return tag;
        }
    }

    private static BlockPos base(ServerPlayer player, ServerLevel dungeon, boolean found) {
        var api = FTBChunksAPI.api();
        if (!api.isManagerLoaded()) {
            Copperline.say(player, "Your team's FTB claim data is unavailable.");
            return null;
        }
        var manager = api.getManager();
        var team = manager.getOrCreateData(player);
        UUID owner = team.getTeam().getId();
        var data = Homes.of(dungeon);
        Integer index = data.plots.get(owner);
        if (index != null) {
            var at = plot(index);
            var claim = manager.getChunk(new ChunkDimPos(dungeon, at));
            if (claim != null && claim.getTeamData().getTeam().getId().equals(owner)) return at;
            Copperline.say(player, "Your dungeon base needs its team claim. Reclaim its chunk in FTB Chunks.");
            return null;
        }
        if (!found) {
            Copperline.say(player, "Use a Dungeon Gate to establish your team's first claim.");
            return null;
        }
        // A pre-existing claim in the wilderness must never be replaced by a newly allocated base.
        for (int attempt = 0; attempt < 64 && data.next < MAX_PLOTS; attempt++) {
            int candidate = data.next;
            var at = plot(candidate);
            var chunk = new ChunkDimPos(dungeon, at);
            if (manager.getChunk(chunk) != null) {
                data.next++;
                data.setDirty();
                continue;
            }
            var source = player.createCommandSourceStack().withLevel(dungeon).withPosition(Vec3.atBottomCenterOf(at));
            var result = team.claim(source, chunk, false);
            if (!result.isSuccess()) {
                player.displayClientMessage(result.getMessage(), false);
                return null;
            }
            buildBase(dungeon, at);
            data.plots.put(owner, candidate);
            data.next++;
            data.setDirty();
            Copperline.say(player, "Your team claimed a Dungeon Hold. Use a Hearthstone to return.");
            return at;
        }
        Copperline.say(player, "No unclaimed Dungeon Hold plot was available. Try the gate again.");
        return null;
    }

    static void buildBase(ServerLevel level, BlockPos spawn) {
        level.getChunk(spawn);
        for (int x = -4; x <= 5; x++) for (int z = -4; z <= 5; z++) {
            boolean edge = x == -4 || x == 5 || z == -4 || z == 5;
            level.setBlock(spawn.offset(x, -1, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 0; y <= 5; y++) {
                boolean door = y < 3 && x >= -1 && x <= 1 && z == -4;
                Block block = y == 5 || edge && !door ? Blocks.DEEPSLATE_BRICKS : Blocks.AIR;
                level.setBlock(spawn.offset(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        for (int x : new int[]{-3, 3}) {
            for (int z : new int[]{-3, 3}) {
                for (int y = 3; y <= 4; y++) level.setBlockAndUpdate(spawn.offset(x, y, z), Blocks.CHAIN.defaultBlockState());
                level.setBlockAndUpdate(spawn.offset(x, 2, z), Blocks.LANTERN.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LanternBlock.HANGING,true));
            }
        }
        level.setBlockAndUpdate(spawn.offset(0, 4, 0), Blocks.SHROOMLIGHT.defaultBlockState());
        level.setBlockAndUpdate(spawn.offset(-3, 0, 3), Blocks.CRAFTING_TABLE.defaultBlockState());
        level.setBlockAndUpdate(spawn.offset(3, 0, 3), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(spawn.offset(0, 0, 4), GATE.get().defaultBlockState());
    }

    static boolean returnHome(ServerPlayer player) {
        var dungeon = player.server.getLevel(WORLD);
        if (dungeon == null || !canTravel(player)) return false;
        var at = base(player, dungeon, false);
        return at != null && travel(player, dungeon, at);
    }

    private static boolean canTravel(ServerPlayer player) {
        if (player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger()
            && !player.isVehicle() && !player.isChangingDimension()) return true;
        Copperline.say(player, "Stand up and dismount before using Dungeon travel.");
        return false;
    }

    private static boolean travel(ServerPlayer player, ServerLevel destination, BlockPos at) {
        if (!HubContent.safeHome(destination, at)) {
            Copperline.say(player, "The arrival is blocked. Clear the marked floor and its headroom.");
            return false;
        }
        player.changeDimension(new DimensionTransition(destination, Vec3.atBottomCenterOf(at), Vec3.ZERO,
            player.getYRot(), 0, DimensionTransition.PLAY_PORTAL_SOUND));
        return true;
    }

    static boolean isHearthstone(ItemStack stack) { return stack.is(HEARTHSTONE.get()); }

    static boolean useGate(ServerPlayer player, BlockPos gate) {
        if (!canTravel(player)) return false;
        if (player.level().dimension() == WORLD) {
            var entry = Copperline.data(player).getCompound(ENTRY);
            var id = ResourceLocation.tryParse(entry.getString("World"));
            var originWorld = id == null ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            if (originWorld != null && originWorld.dimension() != WORLD && entry.contains("Pos", 4)) {
                var landing = BlockPos.of(entry.getLong("Pos"));
                if (HubContent.safeHome(originWorld, landing)) return travel(player, originWorld, landing);
            }
            HubContent.goToHub(player);
            return true;
        }
        var dungeon = player.server.getLevel(WORLD);
        if (dungeon == null) {
            Copperline.say(player, "The Dungeon dimension is unavailable.");
            return false;
        }
        var at = base(player, dungeon, true);
        if (at == null) return false;
        var entry = new CompoundTag();
        entry.putString("World", player.level().dimension().location().toString());
        entry.putLong("Pos", gate.above().asLong());
        if (!travel(player, dungeon, at)) return false;
        Copperline.data(player).put(ENTRY, entry);
        return true;
    }

    public static final class DungeonGate extends Block {
        private static final MapCodec<DungeonGate> CODEC = simpleCodec(DungeonGate::new);
        DungeonGate(Properties properties) { super(properties); }
        @Override protected MapCodec<DungeonGate> codec() { return CODEC; }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos at, Player player, BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (player instanceof ServerPlayer serverPlayer) useGate(serverPlayer, at);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
