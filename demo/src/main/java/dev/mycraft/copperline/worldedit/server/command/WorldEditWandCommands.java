package dev.mycraft.copperline.worldedit.server.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.common.WorldEditItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class WorldEditWandCommands {
    private WorldEditWandCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> register(LiteralArgumentBuilder<CommandSourceStack> root) {
        LiteralArgumentBuilder<CommandSourceStack> wand = Commands.literal("wand")
                .executes(context -> giveWand(context.getSource()));
        root.then(wand);
        return root;
    }

    private static int giveWand(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack wand = new ItemStack(WorldEditItems.WORLDEDIT_WAND.get());
        boolean added = player.getInventory().add(wand);
        if (!added) {
            player.drop(wand, false);
        }

        source.sendSuccess(() -> Component.literal("WorldEdit wand added."), false);
        return 1;
    }
}
