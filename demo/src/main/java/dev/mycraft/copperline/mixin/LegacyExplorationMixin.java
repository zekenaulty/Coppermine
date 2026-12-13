package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mycraft.copperline.ExplorationSites;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Saved 0.36.1 homes explicitly disabled every structure set. Admit the survey set when new chunks start. */
@Mixin(ChunkMap.class)
abstract class LegacyExplorationMixin {
    @Shadow @Final private ServerLevel level;
    @WrapOperation(method="<init>", at=@At(value="INVOKE", target="Lnet/minecraft/world/level/chunk/ChunkGenerator;createState(Lnet/minecraft/core/HolderLookup;Lnet/minecraft/world/level/levelgen/RandomState;J)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
    private ChunkGeneratorStructureState copperline$existingHomes(ChunkGenerator generator, HolderLookup<StructureSet> sets, RandomState random, long seed, Operation<ChunkGeneratorStructureState> original) {
        if (generator instanceof FlatLevelSource flat && flat.settings().structureOverrides().filter(s->s.size()==0).isPresent()
            && ExplorationSites.permittedDimension(level.dimension(),ExplorationSites.environment(flat))) {
            var survey=sets.get(ExplorationSites.SET);
            if (survey.isPresent()) return ChunkGeneratorStructureState.createForFlat(random,seed,flat.getBiomeSource(),java.util.stream.Stream.of(survey.get()));
        }
        return original.call(generator,sets,random,seed);
    }
}
