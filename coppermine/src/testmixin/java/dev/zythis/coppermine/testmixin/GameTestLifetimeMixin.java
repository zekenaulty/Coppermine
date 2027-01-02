package dev.zythis.coppermine.testmixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.zythis.coppermine.TestResources;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameTestInfo.class)
public abstract class GameTestLifetimeMixin implements TestResources.Owner {
    @Unique private final TestResources copperline$resources = new TestResources();

    @WrapMethod(method = "tick")
    private void copperline$scope(GameTestRunner runner, Operation<Void> tick) {
        copperline$resources.tick(() -> tick.call(runner), (GameTestInfo) (Object) this);
    }

    @Inject(method = "finish", at = @At("RETURN"))
    private void copperline$finish(CallbackInfo ci) {
        copperline$endAttempt();
    }

    @Override
    public void copperline$endAttempt() {
        copperline$resources.finishOutsideTick();
    }
}
