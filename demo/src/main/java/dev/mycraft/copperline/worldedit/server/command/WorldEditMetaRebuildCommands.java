package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplateSidecar;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelResource;

public final class WorldEditMetaRebuildCommands {
    private WorldEditMetaRebuildCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> meta) {
        LiteralArgumentBuilder<CommandSourceStack> rebuild = Commands.literal("rebuild");
        rebuild.then(Commands.literal("all")
                .executes(context -> rebuildAll(context.getSource())));
        rebuild.then(Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                .suggests(WorldEditMetaRebuildCommands::suggestTemplateIds)
                .executes(context -> rebuildOne(context.getSource(), getTemplateId(context))));
        meta.then(rebuild);
        return meta;
    }

    private static int rebuildAll(CommandSourceStack source) {
        StructureTemplateManager manager = source.getLevel().getStructureManager();
        List<ResourceLocation> templates = manager.listTemplates()
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .toList();
        int[] rebuilt = {0};
        for (ResourceLocation id : templates) {
            if (rebuildTemplate(source, manager, id)) {
                rebuilt[0]++;
            }
        }
        source.sendSuccess(() -> Component.literal("rebuild_count=" + rebuilt[0]), false);
        return rebuilt[0];
    }

    private static int rebuildOne(CommandSourceStack source, ResourceLocation parsedId) {
        StructureTemplateManager manager = source.getLevel().getStructureManager();
        ResourceLocation id = WorldEditMetaTemplateUtil.resolveTemplateId(manager, parsedId);
        if (rebuildTemplate(source, manager, id)) {
            source.sendSuccess(() -> Component.literal("metadata_rebuilt=" + id), false);
            return 1;
        }
        return 0;
    }

    private static boolean rebuildTemplate(CommandSourceStack source, StructureTemplateManager manager, ResourceLocation id) {
        Optional<StructureTemplate> optional = manager.get(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return false;
        }

        StructureTemplate template = optional.get();
        Path path = WorldEditTemplateSidecar.generatedSidecarPath(
                source.getServer().getWorldPath(LevelResource.GENERATED_DIR),
                id);
        String category = WorldEditMetaTemplateUtil.extractCategory(id);
        try {
            WorldEditTemplateSidecar.write(path, id, category, BlockPos.ZERO,
                    dev.mycraft.copperline.worldedit.server.template.TemplateBlocks.read(source.getLevel(), template));
        } catch (IOException ex) {
            source.sendFailure(Component.literal("Failed to write metadata: " + id + " (" + ex.getMessage() + ")"));
            return false;
        }
        return true;
    }

    private static CompletableFuture<Suggestions> suggestTemplateIds(
            CommandContext<CommandSourceStack> context,
            SuggestionsBuilder builder) {
        StructureTemplateManager manager = context.getSource().getLevel().getStructureManager();
        return SharedSuggestionProvider.suggestResource(manager.listTemplates(), builder);
    }

    private static ResourceLocation getTemplateId(CommandContext<CommandSourceStack> context) {
        ResourceKey<?> key = context.getArgument("id", ResourceKey.class);
        return key.location();
    }
}
