package dev.mycraft.copperline.worldedit.server.command;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WorldEditCommandArguments {
    private static final DeferredRegister<ArgumentTypeInfo<?, ?>> COMMAND_ARGUMENT_TYPES =
            DeferredRegister.create(Registries.COMMAND_ARGUMENT_TYPE, WorldEditConstants.MODID);

    public static final DeferredHolder<ArgumentTypeInfo<?, ?>, SingletonArgumentInfo<TokenStringArgumentType>> TOKEN_STRING =
            COMMAND_ARGUMENT_TYPES.register("worldedit_token_string", () -> ArgumentTypeInfos.registerByClass(
                    TokenStringArgumentType.class,
                    SingletonArgumentInfo.contextFree(TokenStringArgumentType::token)));

    private WorldEditCommandArguments() {
    }

    public static void register(IEventBus modEventBus) {
        COMMAND_ARGUMENT_TYPES.register(modEventBus);
    }
}
