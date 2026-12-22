package dev.zythis.coppermine;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** One industrial construction and shop policy per server. Only a new world open can change the policy. */
public enum IndustrialProfile {
    EASY("Direct assemblies and replacement parts"),
    NORMAL("Working machines and an XP shop for proven parts"),
    EXPERT("Specialized production lines and restricted replacements"),
    EXTREME("Factory-scale assemblies and volume-based shop access");

    private final String description;
    IndustrialProfile(String description) { this.description = description; }
    public String id() { return name().toLowerCase(Locale.ROOT); }

    static IndustrialProfile parse(String name) {
        for (var profile : values()) if (profile.id().equals(name)) return profile;
        throw new IllegalArgumentException("Unknown industrial profile " + name);
    }

    private static final Map<MinecraftServer, IndustrialProfile> ACTIVE = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile IndustrialProfile remote = NORMAL;

    public static IndustrialProfile active(MinecraftServer server) { return ACTIVE.getOrDefault(server, NORMAL); }
    public static IndustrialProfile client() { return remote; }
    public static void disconnect() { remote = NORMAL; }
    static void syncClient(IndustrialProfile profile) { remote = java.util.Objects.requireNonNull(profile); }

    private record Sync(IndustrialProfile profile) implements CustomPacketPayload {
        static final Type<Sync> TYPE = new Type<>(Copperline.id("industrial_profile"));
        static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, payload) -> buf.writeUtf(payload.profile.id(), 16), buf -> new Sync(parse(buf.readUtf(16))));
        @Override public Type<Sync> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(Sync.TYPE, Sync.CODEC,
                (msg, context) -> context.enqueueWork(() -> syncClient(msg.profile))));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.getRelevantPlayers().forEach(
                p -> PacketDistributor.sendToPlayer(p, new Sync(active(p.server)))));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) ->
                e.addListener((ResourceManagerReloadListener) resources ->
                        IndustrialRecipePack.verify(resources, e.getServerResources().getRecipeManager())));
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> {
            var server = e.getServer();
            var actual = IndustrialRecipePack.profile(server.getResourceManager());
            var expected = ProfileJournal.read(root(server)).next();
            if (actual != expected) throw new IllegalStateException("Expected Coppermine " + expected.id()
                    + " but loaded " + actual.id() + ". Check the server datapacks before opening this world.");
            ACTIVE.put(server, actual);
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            var server = e.getServer();
            var path = root(server);
            try {
                ProfileJournal.read(path).confirm(path, active(server));
            } catch (IOException ex) {
                throw new UncheckedIOException("Could not confirm Coppermine profile for " + path, ex);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ACTIVE.remove(e.getServer()));
    }

    private static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).normalize();
    }

    static void welcome(ServerPlayer player) {
        var profile = active(player.server);
        var data = Copperline.data(player);
        if (profile.id().equals(data.getString("IndustryGuide"))) return;
        data.putString("IndustryGuide", profile.id());
        player.sendSystemMessage(Component.literal("Industry • " + profile.id() + " • " + profile.description + " ")
                .withStyle(ChatFormatting.GOLD)
                .append(guideLink()));
    }

    static Component guideLink() {
        return Component.literal("[Recipe and shop guide]").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine difficulty")));
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var set = Commands.literal("set").requires(s -> s.hasPermission(2));
        for (var profile : values()) set.then(Commands.literal(profile.id()).executes(c -> change(c.getSource(), profile)));
        return Commands.literal("difficulty").executes(c -> {
            var source = c.getSource();
            var journal = ProfileJournal.read(root(source.getServer()));
            var live = active(source.getServer());
            source.sendSuccess(() -> Component.literal("Industry • " + live.id() + " — " + live.description
                    + (journal.pending() == null ? "" : "\nAfter restart • " + journal.pending())), false);
            source.sendSuccess(() -> Component.literal("Use JEI and the Project Table for current recipes. Quest examples use Normal."
                    + " Check /coppermine shop parts for live prices and production counts."), false);
            if (live != EASY) source.sendSuccess(() -> Component.literal("Before Refinery Works, run cobbled deepslate through the rolls"
                    + " and cobble through an unmeshed Quarry on Full line. Crouch-use paper to observe an automated run."), false);
            for (var p : values()) if (p != live)
                source.sendSuccess(() -> Component.literal(p.id() + " — " + p.description), false);
            if (source.hasPermission(2))
                source.sendSuccess(() -> Component.literal("/coppermine difficulty set <mode> • restart to apply, or cancel before restart."), false);
            return 1;
        }).then(set).then(Commands.literal("cancel").requires(s -> s.hasPermission(2))
                .executes(c -> change(c.getSource(), null)))
            .then(Commands.literal("history").requires(s -> s.hasPermission(2)).executes(c -> {
                var source = c.getSource();
                var history = ProfileJournal.read(root(source.getServer())).history();
                if (history.isEmpty()) source.sendSuccess(() -> Component.literal("No industrial profile changes recorded."), false);
                for (var entry : history.subList(Math.max(0, history.size() - 10), history.size()))
                    source.sendSuccess(() -> Component.literal(entry.summary()), false);
                return 1;
            }));
    }

    private static int change(CommandSourceStack source, IndustrialProfile requested) {
        var path = root(source.getServer());
        try {
            var before = ProfileJournal.read(path);
            var live = active(source.getServer());
            if (requested == null && before.pending() == null) {
                source.sendFailure(Component.literal("There is no pending change."));
                return 0;
            }
            if (requested != null && before.next() == requested) {
                source.sendFailure(Component.literal(requested.id() + (requested == live ? " is already active." : " is already queued.")));
                return 0;
            }
            var actor = source.getEntity() == null ? source.getTextName() : source.getEntity().getUUID().toString();
            var after = before.request(path, requested == null ? live : requested, actor);
            source.sendSuccess(() -> Component.literal(after.pending() == null
                    ? "Change cancelled. Industry stays on " + live.id() + "."
                    : "Queued " + after.pending() + " for this world. Recipes and shop stay on " + live.id()
                    + " until the server restarts or you reopen the world. /reload keeps the current profile."), true);
            return 1;
        } catch (IOException | IllegalStateException error) {
            source.sendFailure(Component.literal("Cannot update the world's industrial profile. " + error.getMessage()));
            return 0;
        }
    }
}
