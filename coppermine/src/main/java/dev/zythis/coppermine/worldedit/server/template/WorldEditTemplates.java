package dev.zythis.coppermine.worldedit.server.template;

import dev.zythis.coppermine.CopperlineConfig;
import dev.zythis.coppermine.worldedit.common.WorldEditConstants;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Template ids, the source-tree export root and jigsaw connectors shared by the template and meta commands. */
public final class WorldEditTemplates {
    private static final String RESOURCES = "coppermine/src/main/resources";

    private WorldEditTemplates() {
    }

    /** A jigsaw block in a template: the socket village and dungeon layouts connect through. */
    public record Connector(BlockPos pos, String name, String target, String pool, Direction front, Direction top,
                            String finalState, String joint) {
        public boolean horizontal() {
            return front.getAxis().isHorizontal();
        }
    }

    public static ResourceLocation id(CommandContext<CommandSourceStack> context) {
        return context.getArgument("id", ResourceKey.class).location();
    }

    /**
     * The id as typed, or, when it was typed without a namespace (parsed as minecraft:), the Copperline template of
     * that path if one exists. Vanilla templates stay reachable with an explicit minecraft: prefix.
     */
    public static ResourceLocation resolve(StructureTemplateManager manager, ResourceLocation parsed) {
        String path = parsed.getPath().replace('\\', '/');
        ResourceLocation typed = ResourceLocation.fromNamespaceAndPath(parsed.getNamespace(), path);
        if ("minecraft".equals(parsed.getNamespace())) {
            ResourceLocation own = ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, path);
            if (manager.get(own).isPresent() || manager.get(typed).isEmpty()) {
                return own;
            }
        }
        return typed;
    }

    public static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> context,
                                                         SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggestResource(
                context.getSource().getLevel().getStructureManager().listTemplates(), builder);
    }

    /** Lowercase path segments of letters, digits, '_', '-' and '.', never '.' or '..' alone. */
    public static Optional<String> safePath(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String path = raw.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        if (path.isEmpty() || path.startsWith("/") || path.endsWith("/")) {
            return Optional.empty();
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")
                    || !segment.chars().allMatch(c -> (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.')) {
                return Optional.empty();
            }
        }
        return Optional.of(path);
    }

    /**
     * The Copperline resources folder that exports write into: the configured exportRoot, otherwise the first
     * coppermine/src/main/resources found walking up from the game directory. Empty on a server without a checkout.
     */
    public static Optional<Path> resourcesRoot(MinecraftServer server) {
        if (!CopperlineConfig.worldEditExport()) {
            return Optional.empty();
        }
        String configured = CopperlineConfig.worldEditExportRoot();
        if (configured != null && !configured.isBlank()) {
            Path root = Path.of(configured).toAbsolutePath().normalize();
            return Files.isDirectory(root) ? Optional.of(root) : Optional.empty();
        }
        for (Path dir = server.getServerDirectory().toAbsolutePath().normalize(); dir != null; dir = dir.getParent()) {
            Path candidate = dir.resolve(RESOURCES);
            if (Files.isDirectory(candidate.resolve("data").resolve(WorldEditConstants.MODID))) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** {@code data/coppermine/<folder>/<path><suffix>} under root, refusing anything that would leave it. */
    public static Optional<Path> resourceFile(Path root, ResourceLocation id, String folder, String suffix) {
        if (!WorldEditConstants.MODID.equals(id.getNamespace()) || safePath(id.getPath()).isEmpty()) {
            return Optional.empty();
        }
        Path base = root.resolve("data").resolve(WorldEditConstants.MODID).resolve(folder).normalize();
        Path file = base.resolve(id.getPath() + suffix).normalize();
        return file.startsWith(base) ? Optional.of(file) : Optional.empty();
    }

    public static List<Connector> connectors(TemplateBlocks blocks) {
        List<Connector> connectors = new ArrayList<>();
        for (TemplateBlocks.Entry entry : blocks.blocks()) {
            BlockState state = entry.blockState(blocks.palette());
            if (!(state.getBlock() instanceof JigsawBlock)) {
                continue;
            }
            var data = entry.data();
            connectors.add(new Connector(entry.pos(),
                    data == null ? "" : data.getString("name"),
                    data == null ? "" : data.getString("target"),
                    data == null ? "" : data.getString("pool"),
                    JigsawBlock.getFrontFacing(state),
                    JigsawBlock.getTopFacing(state),
                    data == null ? "" : data.getString("final_state"),
                    data == null ? "" : data.getString("joint")));
        }
        return connectors;
    }
}
