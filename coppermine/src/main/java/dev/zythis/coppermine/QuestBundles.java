package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * Which FTB Quests book a world loads (#432). {@code scripts/quests.py} builds one bundle per industrial profile from one
 * authored book: Normal in FTB's own {@code config/ftbquests/quests}, the others beside it. FTB reads its folder once, when
 * the server has started, after {@link IndustrialProfile} has fixed the world's profile, so the book, its payouts and its
 * translations always match the world being played. A queued profile change waits for the restart, as the recipes do.
 */
public final class QuestBundles {
    static final String NORMAL = "ftbquests/quests";
    private static final Logger LOG = LogUtils.getLogger();
    /** Servers whose own bundle was missing, so FTB read Normal's book instead. */
    private static final Map<MinecraftServer, IndustrialProfile> FALLBACK = Collections.synchronizedMap(new WeakHashMap<>());
    private QuestBundles() {}

    /** The config-relative folder of {@code profile}'s bundle. */
    public static String folder(IndustrialProfile profile) {
        return profile == IndustrialProfile.NORMAL ? NORMAL : NORMAL + "-" + profile.id();
    }

    /** Whether {@code folder} under {@code config} holds a whole generated bundle. */
    static boolean complete(Path config, String folder) {
        var root = config.resolve(folder);
        return Files.isRegularFile(root.resolve("data.snbt")) && Files.isRegularFile(root.resolve("lang/en_us.snbt"))
                && Files.isDirectory(root.resolve("chapters"));
    }

    /** The folder FTB reads for {@code profile}: its own bundle, or Normal's when that bundle is missing. */
    static String choose(IndustrialProfile profile, Path config) {
        var wanted = folder(profile);
        return profile == IndustrialProfile.NORMAL || complete(config, wanted) ? wanted : NORMAL;
    }

    /** Called by FTB Quests' server load (see QuestBundleMixin) for the folder it reads and saves. */
    public static String forServer(MinecraftServer server) {
        var profile = IndustrialProfile.active(server);
        var chosen = choose(profile, FMLPaths.CONFIGDIR.get());
        if (chosen.equals(folder(profile))) {
            FALLBACK.remove(server);
            LOG.info("Coppermine {} world: FTB Quests reads config/{}", profile.id(), chosen);
        } else {
            // Never an empty book: the Normal cards still guide play, and every operator is told at login.
            FALLBACK.put(server, profile);
            LOG.error("Coppermine {} world, but config/{} is missing or incomplete. FTB Quests reads config/{} instead; "
                    + "reinstall the pack's config folder.", profile.id(), folder(profile), chosen);
        }
        return chosen;
    }

    /** The profile whose bundle was missing on {@code server}, or null when the world reads its own book. */
    static IndustrialProfile fallback(MinecraftServer server) { return FALLBACK.get(server); }

    static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer player) || !player.hasPermissions(2)) return;
            var missing = fallback(player.server);
            if (missing != null) player.sendSystemMessage(Component.literal("This is a " + missing.id() + " world, but its quest book (config/"
                    + folder(missing) + ") is missing, so the quest book shows Normal's cards and rewards. Reinstall the pack's config folder.")
                    .withStyle(ChatFormatting.RED));
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> FALLBACK.remove(e.getServer()));
    }
}
