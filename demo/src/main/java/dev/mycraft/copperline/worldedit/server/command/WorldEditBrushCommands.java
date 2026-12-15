package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.mycraft.copperline.worldedit.server.WorldEditLimits;
import dev.mycraft.copperline.worldedit.server.brush.Brush;
import dev.mycraft.copperline.worldedit.server.brush.WorldEditBrushes;
import dev.mycraft.copperline.worldedit.server.brush.WorldEditTrees;
import dev.mycraft.copperline.worldedit.server.pattern.BlockMask;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Brushes bound to the held item, single trees at the block in sight, and forests across a selection. */
public final class WorldEditBrushCommands {
    private static final int MAX_RADIUS = 32;
    private static final SuggestionProvider<CommandSourceStack> TREES = (context, builder) ->
        SharedSuggestionProvider.suggestResource(WorldEditTrees.trees(context.getSource().getLevel()), builder);

    private WorldEditBrushCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        var radius = IntegerArgumentType.integer(1, MAX_RADIUS);
        root.then(Commands.literal("brush")
            .then(Commands.literal("sphere").then(Commands.argument("pattern", TokenStringArgumentType.token())
                .then(Commands.argument("radius", radius)
                    .executes(c -> sphere(c, false))
                    .then(Commands.literal("--hollow").executes(c -> sphere(c, true))))))
            .then(Commands.literal("cyl").then(Commands.argument("pattern", TokenStringArgumentType.token())
                .then(Commands.argument("radius", radius).then(Commands.argument("height", IntegerArgumentType.integer(1, 64))
                    .executes(c -> cylinder(c, false))
                    .then(Commands.literal("--hollow").executes(c -> cylinder(c, true)))))))
            .then(Commands.literal("paint").then(Commands.argument("pattern", TokenStringArgumentType.token())
                .then(Commands.argument("radius", radius).executes(WorldEditBrushCommands::paint))))
            .then(Commands.literal("smooth").then(Commands.argument("radius", radius)
                .executes(c -> smooth(c, 2))
                .then(Commands.argument("iterations", IntegerArgumentType.integer(1, 10))
                    .executes(c -> smooth(c, IntegerArgumentType.getInteger(c, "iterations"))))))
            .then(Commands.literal("tree").then(Commands.argument("feature", ResourceLocationArgument.id()).suggests(TREES)
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 48))
                    .executes(c -> treeBrush(c, 5))
                    .then(Commands.argument("count", IntegerArgumentType.integer(1, 64))
                        .executes(c -> treeBrush(c, IntegerArgumentType.getInteger(c, "count")))))))
            .then(Commands.literal("mask")
                .executes(c -> mask(c.getSource(), ""))
                .then(Commands.argument("mask", TokenStringArgumentType.token())
                    .executes(c -> mask(c.getSource(), TokenStringArgumentType.getString(c, "mask")))))
            .then(Commands.literal("none").executes(c -> none(c.getSource())))
            .then(Commands.literal("info").executes(c -> info(c.getSource()))));
        root.then(Commands.literal("tree").then(Commands.argument("feature", ResourceLocationArgument.id()).suggests(TREES)
            .executes(WorldEditBrushCommands::tree)));
        root.then(Commands.literal("forest").then(Commands.argument("feature", ResourceLocationArgument.id()).suggests(TREES)
            .then(Commands.argument("density", IntegerArgumentType.integer(1, 100)).executes(WorldEditBrushCommands::forest))));
        return root;
    }

    private static int sphere(CommandContext<CommandSourceStack> c, boolean hollow) throws CommandSyntaxException {
        String text = TokenStringArgumentType.getString(c, "pattern");
        var pattern = WorldEditCommandUtil.parsePatternOrWarn(c.getSource(), text);
        if (pattern == null) return 0;
        return bind(c.getSource(), new Brush.Sphere(pattern, text, IntegerArgumentType.getInteger(c, "radius"), hollow));
    }

    private static int cylinder(CommandContext<CommandSourceStack> c, boolean hollow) throws CommandSyntaxException {
        String text = TokenStringArgumentType.getString(c, "pattern");
        var pattern = WorldEditCommandUtil.parsePatternOrWarn(c.getSource(), text);
        if (pattern == null) return 0;
        return bind(c.getSource(), new Brush.Cylinder(pattern, text, IntegerArgumentType.getInteger(c, "radius"),
            IntegerArgumentType.getInteger(c, "height"), hollow));
    }

    private static int paint(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        String text = TokenStringArgumentType.getString(c, "pattern");
        var pattern = WorldEditCommandUtil.parsePatternOrWarn(c.getSource(), text);
        if (pattern == null) return 0;
        return bind(c.getSource(), new Brush.Paint(pattern, text, IntegerArgumentType.getInteger(c, "radius")));
    }

    private static int smooth(CommandContext<CommandSourceStack> c, int iterations) throws CommandSyntaxException {
        return bind(c.getSource(), new Brush.Smooth(IntegerArgumentType.getInteger(c, "radius"), iterations));
    }

    private static int treeBrush(CommandContext<CommandSourceStack> c, int count) throws CommandSyntaxException {
        var id = ResourceLocationArgument.getId(c, "feature");
        var feature = feature(c.getSource(), id);
        if (feature == null) return 0;
        return bind(c.getSource(), new Brush.Trees(feature, id.toString(), IntegerArgumentType.getInteger(c, "radius"), count));
    }

    private static int bind(CommandSourceStack source, Brush brush) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var held = player.getMainHandItem();
        if (!WorldEditBrushes.bindable(held)) {
            source.sendFailure(Component.literal("Hold the item to carry the brush in your main hand. The wand keeps selecting."));
            return 0;
        }
        if (!WorldEditLimits.allow(source, brush.reach(), "The brush")) return 0;
        WorldEditBrushes.bind(player, held.getItem(), brush);
        source.sendSuccess(() -> Component.literal(held.getHoverName().getString() + " brush: "
            + WorldEditBrushes.binding(player, held.getItem()).describe() + ". Right-click to paint."), false);
        return 1;
    }

    private static int mask(CommandSourceStack source, String text) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockMask mask = text.isEmpty() ? BlockMask.ANY : WorldEditCommandUtil.parseMaskOrWarn(source, text);
        if (mask == null) return 0;
        if (!WorldEditBrushes.mask(player, player.getMainHandItem().getItem(), mask, text)) {
            source.sendFailure(Component.literal("The held item has no brush."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(text.isEmpty() ? "Brush mask cleared." : "Brush now only touches " + text + "."), false);
        return 1;
    }

    private static int none(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!WorldEditBrushes.unbind(player, player.getMainHandItem().getItem())) {
            source.sendFailure(Component.literal("The held item has no brush."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Brush removed."), false);
        return 1;
    }

    private static int info(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var binding = WorldEditBrushes.binding(player, player.getMainHandItem().getItem());
        if (binding == null) {
            source.sendFailure(Component.literal("The held item has no brush."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Brush: " + binding.describe() + "."), false);
        return 1;
    }

    private static int tree(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var source = c.getSource();
        ServerPlayer player = source.getPlayerOrException();
        var id = ResourceLocationArgument.getId(c, "feature");
        var feature = feature(source, id);
        if (feature == null) return 0;
        HitResult hit = player.pick(WorldEditBrushes.RANGE, 1.0F, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            source.sendFailure(Component.literal("No block in sight."));
            return 0;
        }
        if (!WorldEditLimits.allow(source, WorldEditTrees.reach(0), "The tree")) return 0;
        var base = ((BlockHitResult) hit).getBlockPos().above();
        var operation = WorldEditTrees.grow(player.serverLevel(), feature, List.of(base), player.getRandom());
        WorldEditCommandUtil.recordEdit(player, operation);
        if (operation.isEmpty()) {
            source.sendFailure(Component.literal(id + " could not grow there."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Grew " + id + " (" + operation.size() + " blocks)."), false);
        return 1;
    }

    /** Density is the percentage of ground columns that get a tree, keeping trees at least three blocks apart. */
    private static int forest(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var source = c.getSource();
        ServerPlayer player = source.getPlayerOrException();
        var id = ResourceLocationArgument.getId(c, "feature");
        var feature = feature(source, id);
        if (feature == null) return 0;
        var selection = WorldEditCommandUtil.getSelectionOrWarn(source, player);
        if (selection == null) return 0;
        BlockPos min = selection.getMin(), max = selection.getMax();
        if (!WorldEditLimits.allow(source, WorldEditTrees.reach(min, max), "The forest")) return 0;
        int density = IntegerArgumentType.getInteger(c, "density");
        var level = player.serverLevel();
        var random = player.getRandom();
        List<BlockPos> bases = new ArrayList<>();
        for (int x = min.getX(); x <= max.getX(); x++)
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                if (random.nextInt(100) >= density) continue;
                int y = Brush.surface(level, x, z, max.getY(), min.getY());
                if (y == Brush.NONE) continue;
                var ground = new BlockPos(x, y, z);
                if (!selection.contains(ground)) continue;
                var base = ground.above();
                if (bases.stream().noneMatch(b -> b.distSqr(base) < 9)) bases.add(base);
            }
        var operation = WorldEditTrees.grow(level, feature, bases, random);
        WorldEditCommandUtil.recordEdit(player, operation);
        source.sendSuccess(() -> Component.literal("Planted " + bases.size() + " " + id + " (" + operation.size() + " blocks)."), false);
        return operation.isEmpty() ? 0 : 1;
    }

    private static @Nullable Holder<ConfiguredFeature<?, ?>> feature(CommandSourceStack source, ResourceLocation id) {
        var registry = source.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var found = registry.getHolder(ResourceKey.create(Registries.CONFIGURED_FEATURE, id));
        if (found.isEmpty() && id.getNamespace().equals("minecraft"))
            found = registry.getHolder(ResourceKey.create(Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath("mycraft", id.getPath())));
        if (found.isEmpty()) {
            source.sendFailure(Component.literal("Unknown feature: " + id + ". Try oak, birch, spruce, mega_spruce, jungle_tree, cherry or dark_oak."));
            return null;
        }
        return found.get();
    }
}
