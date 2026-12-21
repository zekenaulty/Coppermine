package dev.zythis.coppermine;

import java.util.List;

import com.mojang.serialization.MapCodec;

import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Proving Ground: a flat creative dimension for testing and editing village buildings. A cheap Proving Gate takes
 * anyone there and back. Players keep a separate inventory, ender chest and game mode inside, so nothing made in
 * Creative leaks into their survival game. See docs/proving-ground.md.
 */
@EventBusSubscriber(modid = "coppermine")
public final class ProvingGround {
    private ProvingGround() {}

    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, Copperline.id("proving_ground"));
    static final String DATA = "coppermine_proving_ground";

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    public static final DeferredHolder<Block, ProvingGate> GATE = BLOCKS.register("proving_gate", () -> new ProvingGate(
        BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(1.5f, 6f).sound(SoundType.TUFF_BRICKS).lightLevel(s -> 10)));
    public static final DeferredHolder<Item, BlockItem> GATE_ITEM = ITEMS.register("proving_gate", () -> new BlockItem(GATE.get(), new Item.Properties()) {
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            super.appendHoverText(stack, context, lines, flag);
            lines.add(Component.translatable("guide.coppermine.gate.proving_gate").withStyle(ChatFormatting.AQUA));
        }
    });

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(GATE_ITEM.get());
        });
    }

    /** Used with an empty hand: into the Proving Ground, or back out of it. */
    public static final class ProvingGate extends Block {
        private static final MapCodec<ProvingGate> CODEC = simpleCodec(ProvingGate::new);
        public ProvingGate(Properties properties) { super(properties); }
        @Override protected MapCodec<? extends Block> codec() { return CODEC; }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(player instanceof ServerPlayer sp) || sp instanceof FakePlayer) return InteractionResult.PASS;
            travel(sp);
            return InteractionResult.CONSUME;
        }
    }

    // ---------------------------------------------------------------- who may come

    /** Anyone while the gate is open to all (the default for now), otherwise operators. */
    public static boolean allowed(ServerPlayer player) {
        return CopperlineConfig.provingGroundOpen() || player.hasPermissions(2);
    }

    public static boolean inside(Player player) { return player.level().dimension() == DIMENSION; }

    // ---------------------------------------------------------------- travel

    public static void travel(ServerPlayer player) {
        if (inside(player)) leave(player);
        else enter(player);
    }

    /** Remembers where the player stands, then takes them to the village, or to the hall while the village is raised. */
    public static boolean enter(ServerPlayer player) {
        if (!allowed(player)) {
            player.displayClientMessage(Component.translatable("message.coppermine.proving_ground.closed"), false);
            return false;
        }
        var level = player.server.getLevel(DIMENSION);
        if (level == null) {
            player.displayClientMessage(Component.translatable("message.coppermine.proving_ground.unavailable"), false);
            return false;
        }
        if (inside(player)) return true;
        var back = new CompoundTag();
        back.putString("Dimension", player.level().dimension().location().toString());
        back.putDouble("X", player.getX());
        back.putDouble("Y", player.getY());
        back.putDouble("Z", player.getZ());
        back.putFloat("Yaw", player.getYRot());
        back.putFloat("Pitch", player.getXRot());
        saved(player).put("Return", back);
        ProvingGroundSite.ensureBuilt(level);
        var state = ProvingGroundSite.State.of(level);
        int floor = ProvingGroundSite.floor(level);
        boolean village = state.villageReady && state.arrival != null;
        var arrival = village ? state.arrival : ProvingGroundSite.hallStand(ProvingGroundSite.hallCenter(floor));
        player.changeDimension(new DimensionTransition(level, Vec3.atBottomCenterOf(arrival), Vec3.ZERO, 180f, 0f,
            DimensionTransition.PLAY_PORTAL_SOUND));
        player.displayClientMessage(Component.translatable(village ? "message.coppermine.proving_ground.arrived"
            : "message.coppermine.proving_ground.building"), false);
        return true;
    }

    /** Back to where the player entered from, or the Overworld spawn when that place is gone. */
    public static void leave(ServerPlayer player) {
        var back = saved(player).getCompound("Return");
        var id = ResourceLocation.tryParse(back.getString("Dimension"));
        ServerLevel target = id == null ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        if (target == null || target.dimension() == DIMENSION || !back.contains("X")) {
            HubContent.goToHub(player);
            return;
        }
        player.changeDimension(new DimensionTransition(target, new Vec3(back.getDouble("X"), back.getDouble("Y"), back.getDouble("Z")),
            Vec3.ZERO, back.getFloat("Yaw"), back.getFloat("Pitch"), DimensionTransition.PLAY_PORTAL_SOUND));
    }

    /** Moves a player who is already inside, keeping their facing north towards the village and the lecterns. */
    static void move(ServerPlayer player, BlockPos to) {
        var level = player.server.getLevel(DIMENSION);
        if (level != null) player.teleportTo(level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 180f, 0f);
    }

    // ---------------------------------------------------------------- a separate inventory inside

    static CompoundTag saved(Player player) {
        var root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(DATA, Tag.TAG_COMPOUND)) persisted.put(DATA, new CompoundTag());
        return persisted.getCompound(DATA);
    }

    /** Swaps inventories and game mode whenever the player's side of the gate and their saved side disagree. */
    public static void reconcile(ServerPlayer player) {
        if (player instanceof FakePlayer) return;
        boolean in = inside(player), was = saved(player).getBoolean("Inside");
        if (in && !was) arrive(player);
        else if (!in && was) depart(player);
    }

    /** Stores the survival inventory, ender chest and game mode, then hands over the Proving Ground's own. */
    static void arrive(ServerPlayer player) {
        var data = saved(player);
        var registries = player.registryAccess();
        var outside = new CompoundTag();
        outside.put("Inventory", player.getInventory().save(new ListTag()));
        outside.put("EnderItems", player.getEnderChestInventory().createTag(registries));
        outside.putInt("GameMode", player.gameMode.getGameModeForPlayer().getId());
        data.put("Outside", outside);
        player.getInventory().clearContent();
        player.getEnderChestInventory().clearContent();
        if (data.contains("Kept", Tag.TAG_COMPOUND)) {
            var kept = data.getCompound("Kept");
            player.getInventory().load(kept.getList("Inventory", Tag.TAG_COMPOUND));
            player.getEnderChestInventory().fromTag(kept.getList("EnderItems", Tag.TAG_COMPOUND), registries);
        } else {
            kit(player);
        }
        data.putBoolean("Inside", true);
        player.setGameMode(GameType.CREATIVE);
        player.inventoryMenu.broadcastChanges();
    }

    /** Keeps the Proving Ground's inventory for next time and gives back what the player carried in. */
    static void depart(ServerPlayer player) {
        var data = saved(player);
        var registries = player.registryAccess();
        var kept = new CompoundTag();
        kept.put("Inventory", player.getInventory().save(new ListTag()));
        kept.put("EnderItems", player.getEnderChestInventory().createTag(registries));
        data.put("Kept", kept);
        player.getInventory().clearContent();
        player.getEnderChestInventory().clearContent();
        var outside = data.getCompound("Outside");
        player.getInventory().load(outside.getList("Inventory", Tag.TAG_COMPOUND));
        player.getEnderChestInventory().fromTag(outside.getList("EnderItems", Tag.TAG_COMPOUND), registries);
        player.setGameMode(outside.contains("GameMode") ? GameType.byId(outside.getInt("GameMode")) : GameType.SURVIVAL);
        data.remove("Outside");
        data.putBoolean("Inside", false);
        player.inventoryMenu.broadcastChanges();
    }

    /** The WorldEdit Wand, the six guides, survey markers with a table, and a gate to carry. */
    public static void kit(ServerPlayer player) {
        player.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        for (var book : ProvingGroundBooks.guides()) player.getInventory().add(book.copy());
        player.getInventory().add(new ItemStack(SurveyContent.MARKER_ITEM.get(), 8));
        player.getInventory().add(new ItemStack(SurveyContent.TABLE_ITEM.get()));
        player.getInventory().add(new ItemStack(GATE_ITEM.get()));
    }

    /** Tells everyone inside, with a clickable command. */
    static void announce(ServerLevel level, String message, String command) {
        var line = Component.literal("[Proving Ground] ").withStyle(ChatFormatting.AQUA).append(Component.literal(message).withStyle(ChatFormatting.WHITE));
        if (command != null)
            line.append(Component.literal(" [" + command + "]").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))));
        for (var player : level.players()) player.sendSystemMessage(line);
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent static void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcile(player);
    }

    @SubscribeEvent static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) reconcile(player);
    }

    @SubscribeEvent static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        reconcile(player);
        if (inside(player)) ProvingGroundSite.ensureBuilt(player.serverLevel());
    }

    @SubscribeEvent static void cloned(PlayerEvent.Clone event) {
        var previous = saved(event.getOriginal());
        if (!previous.isEmpty()) {
            var root = event.getEntity().getPersistentData();
            if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
            root.getCompound(Player.PERSISTED_NBT_TAG).put(DATA, previous.copy());
        }
    }

    /** Beds and anchors inside never become a respawn point: a death outside must not bring anyone back here. */
    @SubscribeEvent static void noSpawnInside(PlayerSetSpawnEvent event) {
        if (event.getSpawnLevel() == DIMENSION) event.setCanceled(true);
    }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        ProvingGroundSite.tick(event.getServer());
    }

    @SubscribeEvent static void stopping(ServerStoppingEvent event) {
        ProvingGroundSite.clearJobs(event.getServer());
    }
}
