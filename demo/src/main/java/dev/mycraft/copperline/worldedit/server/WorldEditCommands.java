package dev.mycraft.copperline.worldedit.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.server.command.WorldEditClipboardCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditRegionCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditSliceCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditSelectionCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditTransformCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditUndoCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditWandCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditShapeCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditTemplateCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditPaletteCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditBrushCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditMetaCommands;
import dev.mycraft.copperline.worldedit.server.command.WorldEditContextCommands;


import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class WorldEditCommands {
    private WorldEditCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(WorldEditConstants.COMMAND_ROOT)
                .requires(WorldEditAccess::canUse);

        WorldEditWandCommands.register(root);
        WorldEditRegionCommands.register(root);
        WorldEditSliceCommands.register(root);
        WorldEditShapeCommands.register(root);
        WorldEditTemplateCommands.register(root);
        WorldEditPaletteCommands.register(root);
        WorldEditBrushCommands.register(root);
        WorldEditMetaCommands.register(root);
        WorldEditContextCommands.register(root);
        WorldEditClipboardCommands.register(root);
        WorldEditTransformCommands.register(root);
        WorldEditUndoCommands.register(root);
        WorldEditSelectionCommands.register(root);

        var rootNode = dispatcher.register(root);
        dispatcher.register(Commands.literal(WorldEditConstants.COMMAND_ALIAS).redirect(rootNode));
    }
}
