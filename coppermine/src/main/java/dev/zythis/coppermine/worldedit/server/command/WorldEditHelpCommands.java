package dev.zythis.coppermine.worldedit.server.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/** Discoverable in-game command summary for {@code /we help [topic]} (#397). */
public final class WorldEditHelpCommands {
    private static final Map<String, List<String>> TOPICS = new LinkedHashMap<>();

    static {
        TOPICS.put("selection", List.of(
                "/we sel mode <cuboid|poly|convex>, /we sel pos1|pos2 [x y z]",
                "/we sel expand|contract <n> [dir], /we sel shift <n> [dir]",
                "/we sel inset|outset <n> [--h|--v], /we sel size, /we sel clear",
                "/we sel point add|undo|close, /we sel y <minY> <maxY>, /we sel show"));
        TOPICS.put("region", List.of(
                "/we set <pat>, /we replace [mask] <pat>, /we walls|faces|outline <pat>",
                "/we hollow <pat> [--air <pat>], /we overlay <pat>, /we center <pat>",
                "/we size, /we count <mask>, /we distr [--top <n>]",
                "/we stack <n> [dir], /we move <dist> <dir> [--leaveAir], /we smooth [n] [--mask <m>]"));
        TOPICS.put("shapes", List.of(
                "/we shape line <pat> <len> [dir] [--thickness <t>] [--at <x y z>]",
                "/we line <pat> [--thickness <t>] (cuboid diagonal or poly/convex polyline)",
                "/we curve <pat> [--thickness <t>] [--closed] (3+ poly/convex points, also /we shape curve)",
                "/we arch <pat> <radius> <height> <depth> [dir] [--thickness <t>] [--at <x y z>]",
                "Use /we or /we shape for the following. Add --hollow [thickness] and --at <x y z> in either order.",
                "/we frustum <pat> <radius> <topRadius> <height>",
                "/we torus <pat> <radius> <tubeRadius> [x|y|z]",
                "/we dome <pat> <radius> or <rx> <rz> <height>",
                "/we helix <pat> <radius> <pitch> <height> [cw|ccw]",
                "/we sphere <pat> <radius>, /we ellipsoid <pat> <rx> <ry> <rz>",
                "/we cyl <pat> <rx> <rz> <height> (also /we cylinder)",
                "/we cone <pat> <rx> <rz> <height>",
                "/we pyramid <pat> <radius> or <rx> <rz> <height>",
                "Try /we cyl stone_bricks 4 4 6 --hollow"));
        TOPICS.put("terrain", List.of(
                "/we fill <pat> <radius> [depth] [--at <x y z>] (vertical basin fill)",
                "/we fillr <pat> <radius> [depth] [--at <x y z>] (recursive 3D overhang fill)",
                "/we drain <radius> [--waterlogged] [--at <x y z>]",
                "/we smooth [iterations] [--mask <mask>] (selection height blur)"));
        TOPICS.put("clipboard", List.of(
                "/we copy [--mask <mask>], /we cut [--mask <mask>] [pattern]",
                "/we paste [--at here|look|pos <x y z>] [--skipAir] [--mask <mask>] [--preview]",
                "/we rotate <yaw90> [pitch90] [roll90], /we mirror <xy|xz|yz>",
                "/we revolve <count> [x|y|z] [--angle <deg>] [--skipAir]",
                "/we pivot set <mode>, /we undo [n], /we redo [n]"));
        TOPICS.put("brushes", List.of(
                "/we brush sphere <pat> <r> [--hollow], /we brush cyl <pat> <r> <h> [--hollow]",
                "/we brush paint <pat> <r>, /we brush smooth <r> [n], /we brush tree <id> <r> [count]",
                "/we brush mask [mask], /we brush info, /we brush none",
                "/we tree <feature>, /we forest <feature> <density>"));
        TOPICS.put("templates", List.of(
                "/we template save <category> <name> [--export] [--entities] [--slice16]",
                "/we template load <id>, /we template paste <id> [--preview] [--snap chunk|grid16] [--at <x y z>]",
                "/we template pool add <pool> <id> [weight], /we ctx origin show|set|clear",
                "/we meta template list|show|blocks|connectors|ascii, /we slice16 select|snap|showgrid"));
    }

    private WorldEditHelpCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.executes(c -> showOverview(c.getSource()));
        return root.then(Commands.literal("help")
                .executes(c -> showOverview(c.getSource()))
                .then(Commands.argument("topic", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(TOPICS.keySet(), b))
                        .executes(c -> showTopic(c.getSource(), StringArgumentType.getString(c, "topic")))));
    }

    private static int showOverview(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal(
                "WorldEdit topics: " + String.join(", ", TOPICS.keySet()) + " (use /we help <topic>)."), false);
        source.sendSuccess(() -> Component.literal(
                "Use /we shape for sizes and examples. Try /we cyl, /we cone or /we pyramid."), false);
        source.sendSuccess(() -> Component.literal(
                "Select two corners with the wand, then try /we walls stone_bricks. Use /we undo to revert an edit."), false);
        return 1;
    }

    static int showTopic(CommandSourceStack source, String rawTopic) {
        String key = rawTopic.trim().toLowerCase(Locale.ROOT);
        List<String> lines = TOPICS.get(key);
        if (lines == null) {
            source.sendFailure(Component.literal(
                    "Unknown help topic '" + rawTopic + "'. Topics: " + String.join(", ", TOPICS.keySet()) + "."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("WorldEdit — " + key + ":"), false);
        for (String line : lines) {
            source.sendSuccess(() -> Component.literal("  " + line), false);
        }
        return 1;
    }
}
