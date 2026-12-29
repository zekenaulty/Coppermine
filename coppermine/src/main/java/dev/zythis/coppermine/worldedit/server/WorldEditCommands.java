package dev.zythis.coppermine.worldedit.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.zythis.coppermine.worldedit.common.WorldEditConstants;
import dev.zythis.coppermine.worldedit.server.command.WorldEditClipboardCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditRegionCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditSliceCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditHelpCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditSelectionCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditTerrainCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditTransformCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditUndoCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditWandCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditShapeCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditTemplateCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditPaletteCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditBrushCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditMetaCommands;
import dev.zythis.coppermine.worldedit.server.command.WorldEditContextCommands;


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
        WorldEditTerrainCommands.register(root);
        WorldEditHelpCommands.register(root);

        var rootNode = dispatcher.register(root);
        // Brigadier follows the redirect for subcommands only. Bare /we needs its own executor.
        dispatcher.register(Commands.literal(WorldEditConstants.COMMAND_ALIAS)
                .requires(WorldEditAccess::canUse)
                .executes(rootNode.getCommand())
                .redirect(rootNode));
    }
}
