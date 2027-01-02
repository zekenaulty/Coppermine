package dev.zythis.coppermine.testmixin;

import dev.zythis.coppermine.GameTestMemory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Headless GameTest server setup. Only -PcopperTests builds load this mixin.
 *
 * Vanilla bakes the flat test world against an empty dimension registry, so the
 * pack's datapack dimensions (arena, Proving Ground, dungeon, Wilds) never load and
 * tests that visit them can only run in a client world. A dedicated server bakes
 * against the datapack registry. The test server now does the same, and adds the
 * Hub preset's home worlds (home_sky, home_stone, home_ocean) from its own definition.
 *
 * -PgameTests=a,b (system property coppermine.gameTests) keeps only the tests whose
 * name or batch contains one of the given words, for quick focused runs.
 */
@Mixin(GameTestServer.class)
public abstract class GameTestServerMixin {
    @Inject(method = "initServer", at = @At("HEAD"))
    private void copperline$trackGc(CallbackInfoReturnable<Boolean> ci) {
        GameTestMemory.start();
    }

    @Inject(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/gametest/framework/GameTestServer;halt(Z)V"))
    private void copperline$suiteEnd(CallbackInfo ci) {
        GameTestMemory.sample((GameTestServer) (Object) this, "suite", "-", 0, 0, 0);
    }

    @Inject(method = "onServerExit", at = @At("HEAD"))
    private void copperline$shutdown(CallbackInfo ci) {
        GameTestMemory.shutdown((GameTestServer) (Object) this);
    }

    @Redirect(method = "lambda$create$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"))
    private static WorldDimensions.Complete copperline$bakePackDimensions(WorldDimensions dimensions, Registry<LevelStem> empty,
            LevelSettings settings, WorldLoader.DataLoadContext context) {
        var stems = new LinkedHashMap<>(dimensions.dimensions());
        var hub = context.datapackWorldgen().registryOrThrow(Registries.WORLD_PRESET)
            .getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, ResourceLocation.fromNamespaceAndPath("coppermine", "hub")));
        hub.createWorldDimensions().dimensions().forEach((key, stem) -> {
            if (key.location().getPath().startsWith("home_")) stems.put(key, stem);
        });
        return new WorldDimensions(stems).bake(context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM));
    }

    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true)
    private static Collection<TestFunction> copperline$selectTests(Collection<TestFunction> all) {
        String wanted = System.getProperty("coppermine.gameTests", "").trim().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty()) return all;
        var words = wanted.split("\\s*,\\s*");
        var kept = new ArrayList<TestFunction>();
        for (var test : all) {
            String name = test.testName().toLowerCase(Locale.ROOT), batch = test.batchName().toLowerCase(Locale.ROOT);
            for (String word : words) if (!word.isEmpty() && (name.contains(word) || batch.contains(word))) { kept.add(test); break; }
        }
        if (kept.isEmpty()) throw new IllegalArgumentException("No GameTest matches -PgameTests=" + wanted);
        return kept;
    }
}
