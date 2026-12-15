package dev.mycraft.copperline.worldedit.server.command;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.server.WorldEditLimits;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardBlock;
import dev.mycraft.copperline.worldedit.server.clipboard.ClipboardData;
import dev.mycraft.copperline.worldedit.server.clipboard.WorldEditClipboardOps;
import dev.mycraft.copperline.worldedit.server.meta.WorldEditStructureInstancesSavedData;
import dev.mycraft.copperline.worldedit.server.preview.WorldEditPreviewManager;
import dev.mycraft.copperline.worldedit.server.template.TemplateBlocks;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplateSidecar;
import dev.mycraft.copperline.worldedit.server.template.WorldEditTemplates;
import dev.mycraft.copperline.worldedit.server.undo.EditOperation;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import net.minecraft.ResourceLocationException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Structure templates: save a cuboid selection as {@code mycraft:<category>/<name>}, load or paste any template,
 * and register exported buildings in the survey-village pools.
 */
public final class WorldEditTemplateCommands {
    private static final int SLICE_SIZE = 16;
    private static final List<String> SAVE_FLAGS = List.of("--export", "--entities", "--slice16", "--allowAny");
    /** Pools the survey village layout fills through a named jigsaw, and the connector each element must carry. */
    static final Map<String, String> VILLAGE_POOLS = Map.of(
            "expedition/v1/homes", "minecraft:building_entrance",
            "expedition/v1/workshops", "minecraft:building_entrance");

    private WorldEditTemplateCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> template = Commands.literal("template");
        template.then(buildSave("save", "saved"));
        template.then(buildSave("capture", "captured"));
        template.then(buildLoad());
        template.then(buildPaste());
        template.then(buildPool());
        root.then(template);
        return root;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildSave(String literal, String label) {
        RequiredArgumentBuilder<CommandSourceStack, String> name = Commands.argument("name", StringArgumentType.word())
                .executes(context -> writeTemplateFromSelection(context, label, ""));
        name.then(Commands.argument("flags", StringArgumentType.greedyString())
                .suggests(WorldEditTemplateCommands::suggestSaveFlags)
                .executes(context -> writeTemplateFromSelection(context, label,
                        StringArgumentType.getString(context, "flags"))));
        return Commands.literal(literal)
                .then(Commands.argument("category", TokenStringArgumentType.token()).then(name));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildLoad() {
        return Commands.literal("load")
                .then(Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                        .suggests(WorldEditTemplates::suggest)
                        .executes(context -> loadTemplate(context.getSource(), WorldEditTemplates.id(context))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPaste() {
        RequiredArgumentBuilder<CommandSourceStack, ?> id = Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                .suggests(WorldEditTemplates::suggest)
                .executes(context -> pasteTemplate(context, SnapMode.NONE, false, false));
        id.then(Commands.literal("--preview").executes(context -> pasteTemplate(context, SnapMode.NONE, true, false)));
        id.then(snapOptions(false));
        // "--at <x y z>" and "--at pos <x y z>" as in clipboard paste; the argument is named apart from the literal.
        id.then(Commands.literal("--at").then(atPosition()).then(Commands.literal("pos").then(atPosition())));
        return Commands.literal("paste").then(id);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> atPosition() {
        return Commands.argument("xyz", BlockPosArgument.blockPos())
                .executes(context -> pasteTemplate(context, SnapMode.NONE, false, true))
                .then(Commands.literal("--preview").executes(context -> pasteTemplate(context, SnapMode.NONE, true, true)))
                .then(snapOptions(true));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> snapOptions(boolean at) {
        LiteralArgumentBuilder<CommandSourceStack> snap = Commands.literal("--snap");
        for (SnapMode mode : List.of(SnapMode.CHUNK, SnapMode.GRID16)) {
            snap.then(Commands.literal(mode.token)
                    .executes(context -> pasteTemplate(context, mode, false, at))
                    .then(Commands.literal("--preview").executes(context -> pasteTemplate(context, mode, true, at))));
        }
        return snap;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildPool() {
        RequiredArgumentBuilder<CommandSourceStack, ?> template = Commands.argument("id", ResourceKeyArgument.key(Registries.STRUCTURE))
                .suggests(WorldEditTemplates::suggest)
                .executes(context -> addToPool(context.getSource(), ResourceLocationArgument.getId(context, "pool"),
                        WorldEditTemplates.id(context), 1))
                .then(Commands.argument("weight", IntegerArgumentType.integer(1, 150))
                        .executes(context -> addToPool(context.getSource(), ResourceLocationArgument.getId(context, "pool"),
                                WorldEditTemplates.id(context), IntegerArgumentType.getInteger(context, "weight"))));
        return Commands.literal("pool").then(Commands.literal("add")
                .then(Commands.argument("pool", ResourceLocationArgument.id())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(VILLAGE_POOLS.keySet().stream()
                                .map(path -> ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, path)), builder))
                        .then(template)));
    }

    private static CompletableFuture<Suggestions> suggestSaveFlags(CommandContext<CommandSourceStack> context,
                                                                   SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        int split = remaining.lastIndexOf(' ') + 1;
        SuggestionsBuilder tail = builder.createOffset(builder.getStart() + split);
        Set<String> used = Set.of(remaining.substring(0, split).trim().split("\\s+"));
        return SharedSuggestionProvider.suggest(SAVE_FLAGS.stream().filter(flag -> !used.contains(flag)), tail);
    }

    private static int writeTemplateFromSelection(CommandContext<CommandSourceStack> context, String actionLabel,
                                                  String flagText) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Set<String> flags = new java.util.HashSet<>();
        for (String flag : flagText.trim().split("\\s+")) {
            if (flag.isEmpty()) {
                continue;
            }
            if (!SAVE_FLAGS.contains(flag)) {
                source.sendFailure(Component.literal("Unknown flag " + flag + ". Use " + String.join(", ", SAVE_FLAGS) + "."));
                return 0;
            }
            flags.add(flag);
        }

        SelectionState selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        if (selection.getMode() != SelectionMode.CUBOID) {
            source.sendFailure(Component.literal("Template operation requires a cuboid selection."));
            return 0;
        }
        if (!selection.getCuboid().isComplete()) {
            source.sendFailure(Component.literal("Selection incomplete. Set pos1 and pos2 first."));
            return 0;
        }

        BlockPos min = selection.getCuboid().getMin();
        BlockPos max = selection.getCuboid().getMax();
        Vec3i size = new Vec3i(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
        if (flags.contains("--slice16") && (size.getX() != SLICE_SIZE || size.getY() != SLICE_SIZE || size.getZ() != SLICE_SIZE)) {
            source.sendFailure(Component.literal("Selection size is " + format(size) + "; --slice16 requires 16x16x16."));
            return 0;
        }
        if (!WorldEditLimits.allow(source, WorldEditLimits.volume(min, max), "The selection")) {
            return 0;
        }

        Optional<String> path = WorldEditTemplates.safePath(
                StringArgumentType.getString(context, "category") + "/" + StringArgumentType.getString(context, "name"));
        if (path.isEmpty()) {
            source.sendFailure(Component.literal("Template paths use lowercase letters, digits, '_', '-' and '.',"
                    + " with '/' between folders, for example village/homes/cottage."));
            return 0;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, path.get());
        String category = id.getPath().substring(0, id.getPath().lastIndexOf('/'));

        ServerLevel level = source.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        StructureTemplate template = manager.getOrCreate(id);
        // Like a structure block: air is kept so the building clears its footprint; structure voids leave terrain.
        template.fillFromWorld(level, min, size, flags.contains("--entities"), Blocks.STRUCTURE_VOID);
        template.setAuthor(player.getName().getString());

        try {
            if (!manager.save(id)) {
                source.sendFailure(Component.literal("Failed to save template to the world's generated folder."));
                return 0;
            }
        } catch (ResourceLocationException ex) {
            source.sendFailure(Component.literal("Invalid template id " + id + ": " + ex.getMessage()));
            return 0;
        }

        TemplateBlocks blocks = TemplateBlocks.read(level, template);
        int connectors = WorldEditTemplates.connectors(blocks).size();
        Path generatedSidecar = WorldEditTemplateSidecar.generatedSidecarPath(
                source.getServer().getWorldPath(LevelResource.GENERATED_DIR), id);
        try {
            WorldEditTemplateSidecar.write(generatedSidecar, id, category, BlockPos.ZERO, blocks);
        } catch (IOException ex) {
            source.sendFailure(Component.literal("Failed to write template sidecar: " + ex.getMessage()));
            return 0;
        }

        String exported = "";
        if (flags.contains("--export")) {
            Optional<Path> root = WorldEditTemplates.resourcesRoot(source.getServer());
            if (root.isEmpty()) {
                source.sendFailure(Component.literal("Template " + actionLabel + " in this world as " + id
                        + ", but not exported: no Copperline resources folder was found (worldEdit.export, worldEdit.exportRoot)."));
                return 0;
            }
            Optional<Path> structureFile = WorldEditTemplates.resourceFile(root.get(), id, "structure", ".nbt");
            Optional<Path> sidecarFile = WorldEditTemplates.resourceFile(root.get(), id, "metadata/templates", ".json");
            if (structureFile.isEmpty() || sidecarFile.isEmpty()) {
                source.sendFailure(Component.literal("Template " + id + " cannot be exported to that path."));
                return 0;
            }
            try {
                Files.createDirectories(structureFile.get().getParent());
                try (OutputStream output = Files.newOutputStream(structureFile.get())) {
                    NbtIo.writeCompressed(template.save(new CompoundTag()), output);
                }
                WorldEditTemplateSidecar.write(sidecarFile.get(), id, category, BlockPos.ZERO, blocks);
            } catch (IOException ex) {
                source.sendFailure(Component.literal("Failed to export template: " + ex.getMessage()));
                return 0;
            }
            exported = " Exported to " + root.get().relativize(structureFile.get()).toString().replace('\\', '/') + ".";
        }

        String message = "Template " + actionLabel + ": " + id + " (" + format(size) + ", " + blocks.blocks().size()
                + " blocks, " + connectors + " jigsaw connectors)." + exported;
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int loadTemplate(CommandSourceStack source, ResourceLocation templateId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TemplateLoadResult result = loadTemplateClipboard(source, templateId);
        if (result == null) {
            return 0;
        }

        WorldEditServerState.setClipboard(player.getUUID(), result.clipboard());
        source.sendSuccess(() -> Component.literal("Template loaded: " + result.id() + " (" + format(result.size()) + ")."), false);
        return 1;
    }

    private static int pasteTemplate(CommandContext<CommandSourceStack> context, SnapMode snapMode, boolean preview,
                                     boolean at) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        BlockPos targetOverride = at ? BlockPosArgument.getLoadedBlockPos(context, "xyz") : null;
        TemplateLoadResult result = loadTemplateClipboard(source, WorldEditTemplates.id(context));
        if (result == null) {
            return 0;
        }

        ClipboardData clipboard = result.clipboard();
        WorldEditServerState.setClipboard(player.getUUID(), clipboard);
        BlockPos targetPos = WorldEditCommandUtil.resolveTargetPos(player, targetOverride);
        if (targetOverride == null) {
            // Like clipboard paste: a player-relative target steps off the player; exact coordinates are kept.
            targetPos = applyAnchorOffset(clipboard, targetPos);
        }
        targetPos = applySnap(targetPos, snapMode);

        if (preview) {
            if (!WorldEditPreviewManager.startPreview(player, clipboard, targetPos, result.id())) {
                return 0;
            }
            source.sendSuccess(() -> Component.literal("Template preview ready. Use /worldedit paste confirm or cancel."), false);
            return 1;
        }

        EditOperation operation = WorldEditClipboardOps.paste(source.getLevel(), clipboard, targetPos);
        long changed = operation == null ? 0L : operation.size();
        WorldEditCommandUtil.recordEdit(player, operation);
        if (changed > 0) {
            WorldEditStructureInstancesSavedData.recordTemplatePaste(source.getLevel(), result.id(), targetPos, clipboard);
        }
        source.sendSuccess(() -> Component.literal("Template pasted: " + result.id() + " (" + changed + " blocks)."), false);
        return changed > 0 ? 1 : 0;
    }

    private static TemplateLoadResult loadTemplateClipboard(CommandSourceStack source, ResourceLocation parsedId) {
        ServerLevel level = source.getLevel();
        StructureTemplateManager manager = level.getStructureManager();
        ResourceLocation id = WorldEditTemplates.resolve(manager, parsedId);
        Optional<StructureTemplate> optional = manager.get(id);
        if (optional.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return null;
        }

        StructureTemplate template = optional.get();
        if (!WorldEditLimits.allow(source, WorldEditLimits.volume(BlockPos.ZERO,
                new BlockPos(template.getSize()).offset(-1, -1, -1)), "Template " + id)) {
            return null;
        }
        ClipboardData clipboard = templateToClipboard(level, template);
        if (clipboard == null) {
            source.sendFailure(Component.literal("Template load failed: " + id));
            return null;
        }
        return new TemplateLoadResult(id, clipboard, template.getSize());
    }

    /** Template cells become clipboard cells with their block-entity data, so jigsaws and signs survive editing. */
    static ClipboardData templateToClipboard(ServerLevel level, StructureTemplate template) {
        TemplateBlocks blocks = TemplateBlocks.read(level, template);
        if (!blocks.valid()) {
            return null;
        }
        List<ClipboardBlock> cells = new ArrayList<>(blocks.blocks().size());
        for (TemplateBlocks.Entry entry : blocks.blocks()) {
            cells.add(new ClipboardBlock(entry.pos(), entry.blockState(blocks.palette()), entry.data()));
        }
        Vec3i size = blocks.size();
        BlockPos maxOffset = new BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        return new ClipboardData(BlockPos.ZERO, maxOffset, cells, BlockPos.ZERO);
    }

    /**
     * Adds an exported building to a survey-village pool in the source tree. The village layout joins buildings
     * by their entrance jigsaw and fails without one, so the template must carry it facing horizontally.
     */
    private static int addToPool(CommandSourceStack source, ResourceLocation pool, ResourceLocation parsedId, int weight) {
        Optional<Path> root = WorldEditTemplates.resourcesRoot(source.getServer());
        if (root.isEmpty()) {
            source.sendFailure(Component.literal("No Copperline resources folder was found (worldEdit.export, worldEdit.exportRoot)."));
            return 0;
        }
        return addToPool(source, root.get(), pool, parsedId, weight);
    }

    /** As {@code template pool add}, against an explicit resources folder. */
    public static int addToPool(CommandSourceStack source, Path resources, ResourceLocation pool,
                                ResourceLocation parsedId, int weight) {
        String required = WorldEditConstants.MODID.equals(pool.getNamespace()) ? VILLAGE_POOLS.get(pool.getPath()) : null;
        if (required == null) {
            source.sendFailure(Component.literal("Supported village pools: " + VILLAGE_POOLS.keySet().stream().sorted()
                    .map(path -> WorldEditConstants.MODID + ":" + path).reduce((a, b) -> a + ", " + b).orElse("") + "."));
            return 0;
        }
        Optional<Path> root = Optional.of(resources);
        StructureTemplateManager manager = source.getLevel().getStructureManager();
        ResourceLocation id = WorldEditTemplates.resolve(manager, parsedId);
        Optional<Path> structureFile = WorldEditTemplates.resourceFile(root.get(), id, "structure", ".nbt");
        if (structureFile.isEmpty() || !Files.isRegularFile(structureFile.get())) {
            source.sendFailure(Component.literal("Export " + id + " first: /worldedit template save <category> <name> --export."));
            return 0;
        }
        Optional<StructureTemplate> template = manager.get(id);
        if (template.isEmpty()) {
            source.sendFailure(Component.literal("Template not found: " + id));
            return 0;
        }
        var connectors = WorldEditTemplates.connectors(TemplateBlocks.read(source.getLevel(), template.get()));
        if (connectors.stream().noneMatch(c -> c.name().equals(required) && c.horizontal())) {
            source.sendFailure(Component.literal(id + " has no horizontal " + required + " jigsaw. Village streets join"
                    + " buildings through it: place a jigsaw at the doorstep facing out toward the street, named "
                    + required + ", then save and export again."));
            return 0;
        }
        Optional<Path> poolFile = WorldEditTemplates.resourceFile(root.get(), pool, "worldgen/template_pool", ".json");
        if (poolFile.isEmpty() || !Files.isRegularFile(poolFile.get())) {
            source.sendFailure(Component.literal("Pool file not found for " + pool + "."));
            return 0;
        }
        try {
            JsonObject json = JsonParser.parseString(Files.readString(poolFile.get(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray elements = json.getAsJsonArray("elements");
            int index = -1;
            for (int i = 0; i < elements.size(); i++) {
                JsonObject candidate = elements.get(i).getAsJsonObject().getAsJsonObject("element");
                if (id.toString().equals(candidate.get("location").getAsString())) {
                    index = i;
                }
            }
            boolean updated = index >= 0;
            JsonObject element;
            if (updated) {
                element = elements.get(index).getAsJsonObject().getAsJsonObject("element");
            } else {
                // Air in the template clears the building's footprint; jigsaws become their final state.
                element = new JsonObject();
                element.addProperty("element_type", "minecraft:single_pool_element");
                element.addProperty("location", id.toString());
                element.addProperty("processors", "minecraft:empty");
                element.addProperty("projection", "rigid");
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("weight", weight);
            entry.add("element", element);
            if (updated) {
                elements.set(index, entry);
            } else {
                elements.add(entry);
            }
            Files.writeString(poolFile.get(), new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                    .toJson(json) + "\n", StandardCharsets.UTF_8);
            String verb = updated ? "Updated" : "Added";
            source.sendSuccess(() -> Component.literal(verb + " " + id + " in " + pool + " (weight " + weight
                    + "). Newly generated survey villages use it after the next build and restart."), false);
            return 1;
        } catch (IOException | RuntimeException ex) {
            source.sendFailure(Component.literal("Failed to update " + pool + ": " + ex.getMessage()));
            return 0;
        }
    }

    private static BlockPos applyAnchorOffset(ClipboardData clipboard, BlockPos targetPos) {
        if (clipboard == null || targetPos == null) {
            return targetPos;
        }
        BlockPos maxOffset = clipboard.getMaxOffset();
        BlockPos pivotOffset = clipboard.getPivotOffset();
        int xSign = pivotOffset.getX() * 2 <= maxOffset.getX() ? 1 : -1;
        int zSign = pivotOffset.getZ() * 2 <= maxOffset.getZ() ? 1 : -1;
        return targetPos.offset(xSign, 0, zSign);
    }

    private static BlockPos applySnap(BlockPos targetPos, SnapMode snapMode) {
        if (targetPos == null || snapMode == SnapMode.NONE) {
            return targetPos;
        }
        int x = snapToGrid(targetPos.getX(), SLICE_SIZE);
        int z = snapToGrid(targetPos.getZ(), SLICE_SIZE);
        int y = targetPos.getY();
        if (snapMode == SnapMode.GRID16) {
            y = snapToGrid(targetPos.getY(), SLICE_SIZE);
        }
        return new BlockPos(x, y, z);
    }

    private static int snapToGrid(int value, int size) {
        return Math.floorDiv(value, size) * size;
    }

    private static String format(Vec3i size) {
        return size.getX() + "x" + size.getY() + "x" + size.getZ();
    }

    private record TemplateLoadResult(ResourceLocation id, ClipboardData clipboard, Vec3i size) {
    }

    private enum SnapMode {
        NONE(""),
        CHUNK("chunk"),
        GRID16("grid16");

        final String token;

        SnapMode(String token) {
            this.token = token;
        }
    }
}
