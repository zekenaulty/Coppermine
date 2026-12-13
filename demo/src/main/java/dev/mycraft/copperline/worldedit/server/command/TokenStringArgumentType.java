package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.Collection;
import java.util.List;

public final class TokenStringArgumentType implements ArgumentType<String> {
    private static final Collection<String> EXAMPLES = List.of(
            "stone",
            "25%stone,25%granite,25%diorite,25%andesite",
            "#minecraft:logs");

    private TokenStringArgumentType() {
    }

    public static TokenStringArgumentType token() {
        return new TokenStringArgumentType();
    }

    public static String getString(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        if (!reader.canRead()) {
            return "";
        }

        if (reader.peek() == '"') {
            return reader.readQuotedString();
        }

        int start = reader.getCursor();
        while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
            reader.skip();
        }
        return reader.getString().substring(start, reader.getCursor());
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }
}
