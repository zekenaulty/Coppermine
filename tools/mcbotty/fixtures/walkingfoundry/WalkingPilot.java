package qa.walkingfoundry;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** One crossing per disposable world. A pose is a receipt for blocks, never a second place to withdraw them. */
@Mod(value = "walkingpilot", dist = Dist.DEDICATED_SERVER)
public final class WalkingPilot {
    static final int SPAN = 16;

    public WalkingPilot() {
        if (!Files.isRegularFile(Path.of(".mcbotty-disposable")))
            throw new IllegalStateException("Walking pilot requires a disposable McBotty server");
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void commands(RegisterCommandsEvent event) {
        var root = literal("walk719");
        root.then(literal("bind").then(argument("origin", BlockPosArgument.blockPos())
                .then(argument("length", IntegerArgumentType.integer(1, 5))
                .then(argument("height", IntegerArgumentType.integer(1, 4))
                .then(argument("width", IntegerArgumentType.integer(1, 5))
                .executes(run("bind")))))));
        for (String op : new String[]{"survey", "line", "gantry"})
            root.then(literal(op).then(argument("origin", BlockPosArgument.blockPos()).executes(run(op))));
        for (String op : new String[]{"advance", "drive", "status", "step", "back", "out", "home", "stop"})
            root.then(literal(op).executes(run(op)));
        event.getDispatcher().register(root);
    }

    private static Command<CommandSourceStack> run(String op) {
        return context -> {
            var source = context.getSource();
            var player = source.getPlayerOrException();
            var data = Crossing.of(player.serverLevel());
            try {
                data.command(player, op, context);
                source.sendSuccess(() -> Component.literal(data.report()), false);
                return 1;
            } catch (IllegalStateException blocked) {
                source.sendFailure(Component.literal("Hold: " + blocked.getMessage() + " | " + data.report()));
                return 0;
            }
        };
    }

    private void tick(ServerTickEvent.Post event) {
        var server = event.getServer();
        if (!server.tickRateManager().runsNormally()) return;
        var data = Crossing.of(server.overworld());
        if (data.drive != null && data.drive.running()) {
            data.drive.tick(server.getPlayerList().getPlayer(data.owner), data);
            return;
        }
        if (data.heading == 0 || server.getTickCount() % 10 != 0) return;
        var pilot = server.getPlayerList().getPlayer(data.owner);
        try {
            data.move(pilot, data.heading);
            pilot.displayClientMessage(Component.literal(data.report()), true);
        } catch (IllegalStateException blocked) {
            data.heading = 0;
            if (pilot != null) pilot.sendSystemMessage(Component.literal("Hold: " + blocked.getMessage() + " | " + data.report()));
        }
    }

    static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }

    static final class Crossing extends SavedData {
        UUID owner;
        BlockPos start;
        Deck deck;
        PressRun press;
        GantryDrive drive;
        int pose, steps;
        // Not persisted. A reload needs a fresh command.
        int heading;
        boolean invalid;

        static Crossing of(ServerLevel level) {
            var server = level.getServer();
            String name = "walking_pilot_719";
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(() -> {
                // DimensionDataStorage treats an unreadable file like an absent one.
                var c = new Crossing();
                var path = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(name + ".dat");
                c.invalid = !Files.notExists(path);
                return c;
            }, Crossing::load, null), name);
        }

        private static Crossing load(CompoundTag tag, HolderLookup.Provider provider) {
            var c = new Crossing();
            c.invalid = true;
            int version = tag.getInt("Version");
            if (version < 1 || version > 3 || !tag.hasUUID("Owner") || !tag.contains("Origin", Tag.TAG_LONG)
                    || !tag.contains("Pose", Tag.TAG_INT) || !tag.contains("Steps", Tag.TAG_INT)) return c;
            c.owner = tag.getUUID("Owner");
            c.start = BlockPos.of(tag.getLong("Origin"));
            c.pose = tag.getInt("Pose");
            c.steps = tag.getInt("Steps");
            c.deck = new Deck(tag.getInt("X"), tag.getInt("Y"), tag.getInt("Z"),
                    tag.getList("Members", Tag.TAG_COMPOUND));
            c.invalid = c.pose < 0 || c.pose > SPAN || c.steps < c.pose || (c.steps - c.pose) % 2 != 0
                    || !c.deck.validSize() || c.deck.members().isEmpty();
            if (version >= 2) {
                c.press = PressRun.load(tag.getCompound("Press"), c.pose);
                c.invalid |= c.press == null || c.steps != c.pose || c.deck.x() != 5 || c.deck.y() != 4 || c.deck.z() != 5;
                if (version == 3) c.drive = new GantryDrive();
            } else c.invalid |= tag.contains("Press");
            return c;
        }

        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            if (invalid || owner == null) return tag;
            tag.putInt("Version", drive != null ? 3 : press == null ? 1 : 2);
            if (press != null) tag.put("Press", press.save());
            tag.putUUID("Owner", owner);
            tag.putLong("Origin", start.asLong());
            tag.putInt("Pose", pose);
            tag.putInt("Steps", steps);
            tag.putInt("X", deck.x());
            tag.putInt("Y", deck.y());
            tag.putInt("Z", deck.z());
            tag.put("Members", deck.members().copy());
            return tag;
        }

        String report() {
            if (invalid) return "Untrusted journey";
            if (owner == null) return "Unbound";
            return "Deck " + pose + "/" + SPAN + " | " + deck.members().size() + " blocks | " + steps
                    + " steps | " + (drive != null ? drive.report() : heading == 0 ? "stopped" : heading > 0 ? "east" : "west")
                    + (press == null ? "" : " | " + press.report());
        }

        void command(ServerPlayer p, String op, CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
            require(!invalid, "untrusted receipt");
            require(p.serverLevel().dimension() == Level.OVERWORLD, "Overworld only");
            if (op.equals("status")) return;
            if (op.equals("line") || op.equals("survey") || op.equals("gantry")) {
                require(owner == null, "one installation per world");
                var at = BlockPosArgument.getBlockPos(ctx, "origin");
                var layout = new Deck(5, 4, 5, new ListTag());
                if (op.equals("survey")) {
                    layout.bind(p, at);
                    boolean bend = PressRun.survey(p.serverLevel(), at);
                    p.sendSystemMessage(Component.literal(bend ? "Bent route" : "Straight route"));
                    return;
                }
                press = PressRun.bind(p, at, layout);
                if (op.equals("gantry")) drive = new GantryDrive();
                start = at;
                deck = layout;
                owner = p.getUUID();
                setDirty();
                return;
            }
            if (op.equals("bind")) {
                require(owner == null, "one installation per world");
                var at = BlockPosArgument.getBlockPos(ctx, "origin");
                var layout = new Deck(ctx.getArgument("length", Integer.class), ctx.getArgument("height", Integer.class),
                        ctx.getArgument("width", Integer.class), new ListTag());
                layout.bind(p, at);
                start = at;
                deck = layout;
                owner = p.getUUID();
                setDirty();
                return;
            }
            require(p.getUUID().equals(owner), "only the original pilot");
            if (op.equals("stop")) {
                heading = 0;
                if (drive != null) drive.stop("stopped");
                return;
            }
            if (drive != null) {
                require(op.equals("drive"), "powered line only");
                drive.arm(p, this);
                return;
            }
            require(!op.equals("drive"), "no powered line");
            require(heading == 0, "stop before changing course");
            if (op.equals("advance")) {
                require(press != null, "no press bound");
                press.advance(p, this);
                return;
            }
            int direction = op.equals("step") || op.equals("out") ? 1 : -1;
            move(p, direction);
            if ((op.equals("out") || op.equals("home")) && pose > 0 && pose < SPAN) heading = direction;
        }

        void move(ServerPlayer p, int delta) {
            require(p != null && p.getUUID().equals(owner), "pilot absent");
            require(press == null, "use advance for press");
            int next = pose + delta;
            require(next >= 0 && next <= SPAN, "already at berth");
            deck.translate(p, start, pose, next, null);
            pose = next;
            steps++;
            if (pose == 0 || pose == SPAN) heading = 0;
            setDirty();
        }
    }
}
