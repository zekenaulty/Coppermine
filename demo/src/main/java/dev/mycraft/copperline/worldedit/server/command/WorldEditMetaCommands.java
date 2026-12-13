package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class WorldEditMetaCommands {
    private WorldEditMetaCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> meta = Commands.literal("meta");
        WorldEditMetaTemplateCommands.register(meta);
        WorldEditMetaInstanceCommands.register(meta);
        WorldEditMetaRebuildCommands.register(meta);
        root.then(meta);
        return root;
    }
}
