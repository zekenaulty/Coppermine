package dev.mycraft.copperline.worldedit.server.command;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

public final class WorldEditCommandOutput {
    public enum Format {
        TEXT,
        JSON
    }

    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping()
            .create();

    private WorldEditCommandOutput() {
    }

    public static Format parseFormat(CommandContext<CommandSourceStack> context) {
        try {
            String raw = StringArgumentType.getString(context, "format");
            if ("json".equalsIgnoreCase(raw)) {
                return Format.JSON;
            }
        } catch (IllegalArgumentException ex) {
            // Ignore missing argument.
        }
        return Format.TEXT;
    }

    public static void sendJson(CommandSourceStack source, JsonElement payload) {
        source.sendSuccess(() -> Component.literal(GSON.toJson(payload)), false);
    }
}
