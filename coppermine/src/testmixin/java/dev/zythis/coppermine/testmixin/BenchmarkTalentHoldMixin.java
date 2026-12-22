package dev.zythis.coppermine.testmixin;

import dev.zythis.coppermine.GolemSkills;
import dev.zythis.coppermine.ProductionBenchmark;
import dev.zythis.coppermine.SkillTrees;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Holds a companion's talent auto-buy during a production benchmark (#395), so an hour can be measured without
 * talents. The game itself has no such switch. Only -PcopperTests builds load this mixin, and it changes nothing
 * unless a benchmark has asked for the hold.
 */
@Mixin(targets = "dev.zythis.coppermine.GolemTalentPolicy")
public abstract class BenchmarkTalentHoldMixin {
    @Inject(method = "spend", at = @At("HEAD"), cancellable = true)
    private static void coppermine$holdTalents(GolemSkills skills, SkillTrees.Skill tree, CallbackInfoReturnable<Integer> cir) {
        if (ProductionBenchmark.talentsHeld()) cir.setReturnValue(0);
    }
}
