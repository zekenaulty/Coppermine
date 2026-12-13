package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.mycraft.copperline.palette.BiomePaletteProcessor;
import dev.mycraft.copperline.palette.BlockPalette;
import dev.mycraft.copperline.palette.IncludeProcessor;
import dev.mycraft.copperline.palette.PaletteProcessor;
import dev.mycraft.copperline.palette.Palettes;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;
import dev.mycraft.copperline.worldedit.server.undo.EditSession;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.stream.Collectors;

/** Styles are the processor lists that village generation uses. These commands show and apply them to a selection. */
public final class WorldEditPaletteCommands {
    private static final SuggestionProvider<CommandSourceStack> STYLES = (context, builder) ->
        SharedSuggestionProvider.suggestResource(context.getSource().registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
            .entrySet().stream().filter(e -> Palettes.isStyle(e.getValue())).map(e -> e.getKey().location()), builder);
    private static final SuggestionProvider<CommandSourceStack> BIOMES = (context, builder) ->
        SharedSuggestionProvider.suggestResource(context.getSource().registryAccess().registryOrThrow(Registries.BIOME).keySet(), builder);

    private WorldEditPaletteCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("palette")
            .then(Commands.literal("list").executes(context -> list(context.getSource())))
            .then(Commands.literal("show").then(Commands.argument("style", ResourceLocationArgument.id()).suggests(STYLES)
                .executes(context -> show(context.getSource(), ResourceLocationArgument.getId(context, "style")))))
            .then(Commands.literal("apply").then(Commands.argument("style", ResourceLocationArgument.id()).suggests(STYLES)
                .executes(context -> apply(context, null))
                .then(Commands.literal("--biome").then(Commands.argument("biome", ResourceLocationArgument.id()).suggests(BIOMES)
                    .executes(context -> apply(context, ResourceLocationArgument.getId(context, "biome"))))))));
        return root;
    }

    private static int list(CommandSourceStack source) {
        var styles = source.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).entrySet().stream()
            .filter(e -> Palettes.isStyle(e.getValue()))
            .map(e -> e.getKey().location().toString()).sorted().toList();
        if (styles.isEmpty()) {
            source.sendFailure(Component.literal("No palette styles are loaded."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Palette styles: " + String.join(", ", styles)), false);
        return styles.size();
    }

    private static int show(CommandSourceStack source, ResourceLocation raw) {
        var style = resolve(source, raw);
        if (style == null) return 0;
        describe(source, style, "", 0);
        return 1;
    }

    private static void describe(CommandSourceStack source, StructureProcessorList style, String indent, int depth) {
        for (var processor : style.list()) {
            if (processor instanceof PaletteProcessor palette) {
                line(source, indent + "palette: " + mappings(palette.palette()));
            } else if (processor instanceof BiomePaletteProcessor biomes) {
                line(source, indent + "biome cases, first match wins:");
                for (var c : biomes.cases())
                    line(source, indent + "  " + (c.name().isEmpty() ? "case" : c.name()) + " (" + biomeText(c.biomes()) + "): " + mappings(c.palette()));
            } else if (processor instanceof IncludeProcessor include) {
                line(source, indent + "include " + include.list().unwrapKey().map(k -> k.location().toString()).orElse("inline list") + ":");
                if (depth < 4) describe(source, include.list().value(), indent + "  ", depth + 1);
            } else {
                line(source, indent + "other processor");
            }
        }
    }

    private static String mappings(BlockPalette palette) {
        var parts = new java.util.ArrayList<String>();
        palette.families().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> parts.add(e.getKey() + " -> " + e.getValue()));
        palette.blocks().entrySet().stream()
            .map(e -> BuiltInRegistries.BLOCK.getKey(e.getKey()).getPath() + " -> " + BuiltInRegistries.BLOCK.getKey(e.getValue()).getPath())
            .sorted().forEach(parts::add);
        return parts.isEmpty() ? "nothing" : String.join(", ", parts);
    }

    private static String biomeText(net.minecraft.core.HolderSet<Biome> biomes) {
        return biomes.unwrap().map(tag -> "#" + tag.location(),
            list -> list.stream().map(h -> h.unwrapKey().map(k -> k.location().getPath()).orElse("?")).collect(Collectors.joining(", ")));
    }

    private static void line(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static int apply(CommandContext<CommandSourceStack> context, @Nullable ResourceLocation biomeId) throws CommandSyntaxException {
        var source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        var style = resolve(source, ResourceLocationArgument.getId(context, "style"));
        if (style == null) return 0;
        Holder<Biome> biome = null;
        if (biomeId != null) {
            var found = source.registryAccess().registryOrThrow(Registries.BIOME).getHolder(ResourceKey.create(Registries.BIOME, biomeId));
            if (found.isEmpty()) {
                source.sendFailure(Component.literal("Unknown biome: " + biomeId));
                return 0;
            }
            biome = found.get();
        }
        SelectionState selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) return 0;
        EditOperation operation = repaint(source.getLevel(), selection, style, biome);
        long changed = operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Repainted " + changed + " blocks."), false);
        return changed > 0 ? 1 : 0;
    }

    /**
     * Repaint in place, as one generated piece: biome cases read {@code biome}, or the biome at the selection's centre.
     * Facing, shape and block-entity data (sign text, chest contents) carry over.
     */
    public static EditOperation repaint(ServerLevel level, SelectionState selection, StructureProcessorList style, @Nullable Holder<Biome> biome) {
        BlockPos min = selection.getMin();
        BlockPos max = selection.getMax();
        BlockPos origin = new BlockPos((min.getX() + max.getX()) / 2, (min.getY() + max.getY()) / 2, (min.getZ() + max.getZ()) / 2);
        var session = EditSession.copy(level);
        var pos = new BlockPos.MutableBlockPos();
        for (int y = min.getY(); y <= max.getY(); y++)
            for (int z = min.getZ(); z <= max.getZ(); z++)
                for (int x = min.getX(); x <= max.getX(); x++) {
                    pos.set(x, y, z);
                    if (!selection.contains(pos)) continue;
                    var state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    var entity = level.getBlockEntity(pos);
                    var result = Palettes.repaint(level, style, origin, pos.immutable(), state, entity == null ? null : EditSession.capture(entity), biome);
                    if (result != null) session.set(pos.immutable(), result.state(), result.nbt());
                }
        return session.commit();
    }

    private static @Nullable StructureProcessorList resolve(CommandSourceStack source, ResourceLocation raw) {
        var registry = source.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST);
        var style = registry.get(raw);
        if (style == null && raw.getNamespace().equals("minecraft"))
            style = registry.get(ResourceLocation.fromNamespaceAndPath("mycraft", raw.getPath()));
        if (style == null) {
            source.sendFailure(Component.literal("Unknown style: " + raw + ". See /worldedit palette list."));
            return null;
        }
        return style;
    }
}
