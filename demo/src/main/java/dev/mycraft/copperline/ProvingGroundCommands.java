package dev.mycraft.copperline;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javax.annotation.Nullable;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import dev.mycraft.copperline.worldedit.common.network.WorldEditNetwork;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.server.WorldEditLimits;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** {@code /coppermine qa}: travel, selection, export, live templates and rebuilds for the Proving Ground. */
@EventBusSubscriber(modid = "mycraft")
public final class ProvingGroundCommands {
    private ProvingGroundCommands() {}

    private static final SuggestionProvider<CommandSourceStack> PLOTS = (c, b) -> {
        var level = c.getSource().getServer().getLevel(ProvingGround.DIMENSION);
        return SharedSuggestionProvider.suggestResource(level == null ? java.util.stream.Stream.empty()
            : ProvingGroundSite.State.of(level).plots().stream().map(ProvingGroundSite.Plot::template), b);
    };
    private static final SuggestionProvider<CommandSourceStack> LIVE = (c, b) ->
        SharedSuggestionProvider.suggestResource(ProvingGroundTemplates.liveFiles(c.getSource().getServer()).keySet(), b);

    static boolean allowed(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer player ? ProvingGround.allowed(player) : source.hasPermission(2);
    }

    @SubscribeEvent static void register(RegisterCommandsEvent event) {
        var qa = Commands.literal("qa").requires(ProvingGroundCommands::allowed).executes(c -> status(c.getSource()));
        qa.then(Commands.literal("go").executes(c -> ProvingGround.enter(c.getSource().getPlayerOrException()) ? 1 : 0));
        qa.then(Commands.literal("leave").executes(c -> {
            var player = c.getSource().getPlayerOrException();
            if (!ProvingGround.inside(player)) return fail(c.getSource(), "You are not in the Proving Ground.");
            ProvingGround.leave(player);
            return 1;
        }));
        qa.then(Commands.literal("village").executes(c -> village(c.getSource())));
        qa.then(Commands.literal("hall").executes(c -> hall(c.getSource())));
        qa.then(Commands.literal("dungeons").executes(c -> dungeons(c.getSource())));
        qa.then(Commands.literal("library").executes(c -> library(c.getSource(), 1))
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
                .executes(c -> library(c.getSource(), IntegerArgumentType.getInteger(c, "page")))));
        qa.then(DungeonRehearsal.commands());
        qa.then(Commands.literal("goto").then(Commands.argument("template", ResourceLocationArgument.id()).suggests(PLOTS)
            .executes(c -> visit(c.getSource(), ResourceLocationArgument.getId(c, "template")))));
        qa.then(Commands.literal("books").executes(c -> {
            var player = c.getSource().getPlayerOrException();
            for (var book : ProvingGroundBooks.guides()) if (!player.getInventory().add(book)) player.drop(book, false);
            return ok(c.getSource(), "The Proving Ground guides are in your inventory.");
        }));
        qa.then(Commands.literal("select").executes(c -> select(c.getSource(), null))
            .then(Commands.argument("template", ResourceLocationArgument.id()).suggests(PLOTS)
                .executes(c -> select(c.getSource(), ResourceLocationArgument.getId(c, "template")))));
        qa.then(Commands.literal("export").executes(c -> export(c.getSource(), null, false))
            .then(Commands.argument("template", ResourceLocationArgument.id()).suggests(PLOTS)
                .executes(c -> export(c.getSource(), ResourceLocationArgument.getId(c, "template"), false))));
        qa.then(Commands.literal("live").executes(c -> export(c.getSource(), null, true))
            .then(Commands.argument("template", ResourceLocationArgument.id()).suggests(PLOTS)
                .executes(c -> export(c.getSource(), ResourceLocationArgument.getId(c, "template"), true))));
        qa.then(Commands.literal("revert").then(Commands.argument("template", ResourceLocationArgument.id()).suggests(LIVE)
            .executes(c -> revert(c.getSource(), ResourceLocationArgument.getId(c, "template")))));
        qa.then(Commands.literal("overrides").executes(c -> overrides(c.getSource())));
        qa.then(Commands.literal("import").executes(c -> importInbox(c.getSource())));
        qa.then(Commands.literal("rebuild").executes(c -> rebuild(c.getSource(), "all", null))
            .then(Commands.literal("hall").executes(c -> rebuild(c.getSource(), "hall", null)))
            .then(Commands.literal("showcase").executes(c -> rebuild(c.getSource(), "showcase", null)))
            .then(Commands.literal("dungeons").executes(c -> rebuild(c.getSource(), "dungeons", null)))
            .then(Commands.literal("village").executes(c -> rebuild(c.getSource(), "village", null))
                .then(Commands.argument("style", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(ProvingGroundSite.STYLES, b))
                    .executes(c -> rebuild(c.getSource(), "village", StringArgumentType.getString(c, "style")))))
            .then(Commands.literal("plot").then(Commands.argument("template", ResourceLocationArgument.id()).suggests(PLOTS)
                .executes(c -> rebuildPlot(c.getSource(), ResourceLocationArgument.getId(c, "template"))))));
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(qa));
    }

    // ---------------------------------------------------------------- helpers

    private static int ok(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static int fail(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }

    private static MutableComponent copyable(String label, String text) {
        return Component.literal(label).append(Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
            .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, text))));
    }

    private static @Nullable ServerLevel ground(CommandSourceStack source) {
        var level = source.getServer().getLevel(ProvingGround.DIMENSION);
        if (level == null) source.sendFailure(Component.literal("The Proving Ground dimension is not loaded on this server."));
        return level;
    }

    /** Brings a player in first when they are elsewhere. */
    private static @Nullable ServerPlayer arrived(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        if (!ProvingGround.inside(player) && !ProvingGround.enter(player)) return null;
        return player;
    }

    // ---------------------------------------------------------------- commands

    private static int status(CommandSourceStack source) {
        var server = source.getServer();
        var level = server.getLevel(ProvingGround.DIMENSION);
        var root = ProvingGroundTemplates.root(server);
        source.sendSuccess(() -> Component.literal("Proving Ground").withStyle(ChatFormatting.AQUA), false);
        if (level == null) {
            source.sendSuccess(() -> Component.literal("The dimension is not loaded on this server."), false);
        } else {
            var state = ProvingGroundSite.State.of(level);
            source.sendSuccess(() -> Component.literal("Village: " + (state.villageReady ? "ready" : ProvingGroundSite.busy("village") ? "being raised" : "not built")
                + ", style " + state.style + ", seed " + state.seed), false);
            source.sendSuccess(() -> Component.literal("Showcase: " + state.plots.stream().filter(p -> !p.dungeon()).count() + " buildings, "
                + (state.showcaseReady ? "ready" : ProvingGroundSite.busy("showcase") ? "being built" : "not built")), false);
            source.sendSuccess(() -> Component.literal("Dungeon wing: " + state.plots.stream().filter(ProvingGroundSite.Plot::dungeon).count()
                + " editing plots"), false);
            if (ProvingGroundSite.busy()) source.sendSuccess(() -> Component.literal("Working: " + String.join(", ", ProvingGroundSite.queued())), false);
            source.sendSuccess(() -> Component.literal("Live templates in this save: " + ProvingGroundTemplates.liveFiles(server).size()), false);
        }
        source.sendSuccess(() -> copyable("Exports: ", root.resolve("exports").toString()), false);
        source.sendSuccess(() -> copyable("Inbox: ", root.resolve("inbox").toString()), false);
        source.sendSuccess(() -> Component.literal("Commands: go, leave, village, hall, dungeons, goto, tryout restart|leave, select, export, live, overrides, revert, import, rebuild, books"), false);
        return 1;
    }

    private static int village(CommandSourceStack source) throws CommandSyntaxException {
        var player = arrived(source);
        if (player == null) return 0;
        var state = ProvingGroundSite.State.of(player.serverLevel());
        if (!state.villageReady || state.arrival == null) return fail(source, "The village is still being raised; you will be told when it is ready.");
        ProvingGround.move(player, state.arrival);
        return 1;
    }

    private static int hall(CommandSourceStack source) throws CommandSyntaxException {
        var player = arrived(source);
        if (player == null) return 0;
        ProvingGround.move(player, ProvingGroundSite.hallStand(ProvingGroundSite.hallCenter(ProvingGroundSite.floor(player.serverLevel()))));
        return 1;
    }

    private static int dungeons(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var workshop = ground(source);
        if (workshop == null) return 0;
        // A first-time visitor asking for the courts should get them before the much larger model village.
        DungeonShowcase.ensure(workshop);
        if (!ProvingGround.inside(player) && !ProvingGround.enter(player)) return 0;
        var level = player.serverLevel();
        var rooms = ProvingGroundSite.State.of(level).plots().stream().filter(ProvingGroundSite.Plot::dungeon).toList();
        if (rooms.isEmpty()) {
            return ok(source, "The dungeon wing is being built. Chat will announce when the room plots are ready.");
        }
        visit(source, rooms.getFirst().template());
        player.sendSystemMessage(Component.literal("Browse shipped library rooms").withStyle(s -> s.withColor(ChatFormatting.GOLD)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine qa library"))));
        player.sendSystemMessage(Component.literal("Underworks drafting plots · click a room to visit"));
        for (var room : rooms) player.sendSystemMessage(Component.literal(room.entry().title()).withStyle(s ->
            s.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                "/coppermine qa goto " + room.template()))));
        return 1;
    }

    private static int library(CommandSourceStack source, int page) {
        var level = ground(source);
        if (level == null) return 0;
        var rooms = DungeonLibrary.entries(level);
        int pages = Math.max(1, (rooms.size() + 11) / 12);
        if (page > pages) return fail(source, "Library pages run from 1 through " + pages + ".");
        ok(source, "Underworks library · page " + page + " of " + pages + " · click a room to visit");
        int first = (page - 1) * 12;
        for (var room : rooms.subList(first, Math.min(first + 12, rooms.size())))
            source.sendSuccess(() -> Component.literal(room.title()).withStyle(s -> s.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine qa goto " + room.template()))), false);
        if (page > 1 || page < pages) source.sendSuccess(() -> {
            var navigation = Component.empty();
            if (page > 1) navigation.append(Component.literal("« Previous  ").withStyle(s -> s.withClickEvent(
                new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine qa library " + (page - 1)))));
            if (page < pages) navigation.append(Component.literal("Next »").withStyle(s -> s.withClickEvent(
                new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine qa library " + (page + 1)))));
            return navigation;
        }, false);
        return 1;
    }

    private static int visit(CommandSourceStack source, ResourceLocation template) throws CommandSyntaxException {
        if (DungeonLibrary.isRoom(template)) {
            var workshop = ground(source);
            if (workshop == null) return 0;
            if (ProvingGroundSite.State.of(workshop).plot(template).isEmpty()) {
                if (DungeonShowcase.queueLibraryRoom(workshop, template)) {
                    if (arrived(source) == null) return 0;
                    return ok(source, "Building the library plot. Chat will announce when you can visit.");
                }
                if (ProvingGroundSite.busy(DungeonShowcase.GROUP))
                    return ok(source, "The dungeon wing is building a plot. Try again when it is ready.");
                return fail(source, "No library room named " + template + ".");
            }
        }
        var player = arrived(source);
        if (player == null) return 0;
        var level = player.serverLevel();
        var plot = ProvingGroundSite.State.of(level).plot(template);
        if (plot.isEmpty()) return fail(source, "No showcase plot holds " + template + ".");
        var stand = plot.get().front(ProvingGroundSite.floor(level));
        if (plot.get().westFront()) player.teleportTo(level, stand.getX()+.5, stand.getY(), stand.getZ()+.5, -90f, 0f);
        else ProvingGround.move(player, stand);
        return ok(source, plot.get().entry().title() + " (" + template + ")");
    }

    private static Optional<ProvingGroundSite.Plot> plotHere(ServerPlayer player) {
        if (!ProvingGround.inside(player)) return Optional.empty();
        var level = player.serverLevel();
        return ProvingGroundSite.State.of(level).plotAt(player.blockPosition(), ProvingGroundSite.floor(level));
    }

    private static int select(CommandSourceStack source, @Nullable ResourceLocation template) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = source.getServer().getLevel(ProvingGround.DIMENSION);
        Optional<ProvingGroundSite.Plot> plot = template == null ? plotHere(player)
            : level == null ? Optional.empty() : ProvingGroundSite.State.of(level).plot(template);
        if (plot.isEmpty()) return fail(source, template == null ? "Stand in a showcase plot, or name one: /coppermine qa select <template>."
            : "No showcase plot holds " + template + ".");
        if (!ProvingGround.inside(player)) return fail(source, "Selections are made in the world you stand in. Use /coppermine qa goto " + plot.get().template() + " first.");
        var box = plot.get().box();
        var selection = WorldEditServerState.getSelections().getOrCreate(player.getUUID());
        selection.setMode(SelectionMode.CUBOID);
        selection.getCuboid().setPos1(new BlockPos(box.minX(), box.minY(), box.minZ()));
        selection.getCuboid().setPos2(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
        WorldEditNetwork.sendSelection(player, selection);
        return ok(source, "Selected " + plot.get().template() + ": " + box.minX() + " " + box.minY() + " " + box.minZ() + " to "
            + box.maxX() + " " + box.maxY() + " " + box.maxZ() + " (" + plot.get().size().getX() + "x" + plot.get().size().getY() + "x" + plot.get().size().getZ() + ").");
    }

    /** The plot a selection covers most of. */
    private static Optional<ProvingGroundSite.Plot> covered(ServerLevel level, BoundingBox selection) {
        return ProvingGroundSite.State.of(level).plots().stream().filter(p -> p.box().intersects(selection))
            .max(Comparator.comparingLong(p -> overlap(p.box(), selection)));
    }

    private static long overlap(BoundingBox a, BoundingBox b) {
        long x = Math.min(a.maxX(), b.maxX()) - Math.max(a.minX(), b.minX()) + 1;
        long y = Math.min(a.maxY(), b.maxY()) - Math.max(a.minY(), b.minY()) + 1;
        long z = Math.min(a.maxZ(), b.maxZ()) - Math.max(a.minZ(), b.minZ()) + 1;
        return Math.max(0, x) * Math.max(0, y) * Math.max(0, z);
    }

    private static int export(CommandSourceStack source, @Nullable ResourceLocation named, boolean live) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        boolean inside = ProvingGround.inside(player);
        var selection = WorldEditServerState.getSelections().get(player.getUUID());
        boolean selected = selection != null && selection.getMode() == SelectionMode.CUBOID && selection.getCuboid().isComplete();
        ProvingGroundSite.Plot plot = null;
        BlockPos min;
        Vec3i size;
        if (selected) {
            min = selection.getCuboid().getMin();
            var max = selection.getCuboid().getMax();
            size = new Vec3i(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1);
            if (inside) plot = covered(level, BoundingBox.fromCorners(min, max)).orElse(null);
        } else {
            plot = plotHere(player).orElse(null);
            if (plot == null) return fail(source, "Select the building first (/coppermine qa select, or the WorldEdit Wand), or stand in a showcase plot.");
            min = plot.origin();
            size = plot.size();
        }
        if (named != null && plot != null && !plot.template().equals(named)) plot = null;
        var id = named != null ? named : plot != null ? plot.template() : null;
        if (id == null) return fail(source, "This selection is not a showcase plot. Name the template: /coppermine qa export <namespace:path>.");
        if (!WorldEditLimits.allow(source, (long) size.getX() * size.getY() * size.getZ(), "The selection")) return 0;
        try {
            var result = ProvingGroundTemplates.export(player, id, min, size, plot, live);
            source.sendSuccess(() -> Component.literal((live ? "Exported and published " : "Exported ") + id + " ("
                + result.size().getX() + "x" + result.size().getY() + "x" + result.size().getZ() + ", "
                + result.changes() + " blocks differ from the shipped template)."), false);
            source.sendSuccess(() -> copyable("File: ", result.nbt().toString()), false);
            if (live) source.sendSuccess(() -> Component.literal("Live in this save: villages generated from now on use it. "
                + "/coppermine qa revert " + id + " undoes that."), false);
            return 1;
        } catch (IOException failed) {
            return fail(source, "Export failed: " + failed.getMessage());
        }
    }

    private static int revert(CommandSourceStack source, ResourceLocation id) {
        try {
            if (!ProvingGroundTemplates.revert(source.getServer(), id)) return fail(source, id + " has no live template in this save.");
        } catch (IOException failed) {
            return fail(source, "Revert failed: " + failed.getMessage());
        }
        var level = source.getServer().getLevel(ProvingGround.DIMENSION);
        boolean plot = level != null && ProvingGroundSite.rebuildPlot(level, id).isPresent();
        return ok(source, "Reverted " + id + " to the shipped template." + (plot ? " Its showcase plot is being rebuilt." : ""));
    }

    private static int overrides(CommandSourceStack source) {
        var live = ProvingGroundTemplates.overrides(source.getServer().overworld());
        if (live.isEmpty()) return ok(source, "No live templates in this save: every village uses the shipped buildings.");
        source.sendSuccess(() -> Component.literal(live.size() + " live templates in this save:"), false);
        for (var entry : live) {
            String note = !entry.shipped() ? "new, nothing shipped" : entry.same() ? "same as shipped, safe to revert" : "differs from shipped";
            source.sendSuccess(() -> Component.literal(" " + entry.id() + " - " + note), false);
        }
        return live.size();
    }

    private static int importInbox(CommandSourceStack source) {
        var problems = new ArrayList<String>();
        try {
            var imported = ProvingGroundTemplates.importInbox(source.getServer(), problems);
            var level = source.getServer().getLevel(ProvingGround.DIMENSION);
            for (var id : imported) {
                boolean plot = level != null && ProvingGroundSite.rebuildPlot(level, id).isPresent();
                source.sendSuccess(() -> Component.literal(" " + id + " is live" + (plot ? "; its plot is being rebuilt" : "")), false);
            }
            for (var problem : problems) source.sendFailure(Component.literal(" " + problem));
            if (imported.isEmpty() && problems.isEmpty())
                source.sendSuccess(() -> copyable("The inbox is empty: ", ProvingGroundTemplates.root(source.getServer()).resolve("inbox").toString()), false);
            return imported.size();
        } catch (IOException failed) {
            return fail(source, "Import failed: " + failed.getMessage());
        }
    }

    private static int rebuild(CommandSourceStack source, String what, @Nullable String style) {
        var level = ground(source);
        if (level == null) return 0;
        var state = ProvingGroundSite.State.of(level);
        if (style != null && Arrays.stream(ProvingGroundSite.STYLES).noneMatch(style.toLowerCase(Locale.ROOT)::equals))
            return fail(source, "Styles: " + String.join(", ", ProvingGroundSite.STYLES) + ".");
        boolean all = what.equals("all");
        for (var section : List.of("village", "showcase", "dungeons"))
            if ((all || what.equals(section)) && ProvingGroundSite.busy(section))
                return fail(source, "A rebuild is already running for " + section + ".");
        if (all || what.equals("hall")) ProvingGroundSite.buildHall(level);
        if (all || what.equals("village")) {
            ProvingGroundSite.rebuildVillage(level, style == null ? state.style : style, style == null ? state.seed : level.getRandom().nextLong());
        }
        if (all || what.equals("showcase")) {
            ProvingGroundSite.rebuildShowcase(level);
        }
        if (all || what.equals("dungeons")) DungeonShowcase.queue(level, true);
        return ok(source, switch (what) {
            case "hall" -> "The Drafting Hall is rebuilt.";
            case "village" -> "Raising the village again" + (style == null ? "." : " in the " + style + " style with a new seed.");
            case "showcase" -> "Rebuilding the showcase from the current templates.";
            case "dungeons" -> "Rebuilding the dungeon plots from their current templates.";
            default -> "Rebuilding the hall, village, showcase and dungeon wing.";
        });
    }

    private static int rebuildPlot(CommandSourceStack source, ResourceLocation id) {
        var level = ground(source);
        if (level == null) return 0;
        return ProvingGroundSite.rebuildPlot(level, id).isPresent() ? ok(source, "Rebuilding the plot of " + id + ".")
            : fail(source, "No showcase plot holds " + id + ".");
    }
}
