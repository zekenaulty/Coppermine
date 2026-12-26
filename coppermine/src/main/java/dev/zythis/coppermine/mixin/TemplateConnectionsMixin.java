package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.BlockConnections;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Joins the fences and panes of Coppermine's own templates once, as each is loaded and before anything shares it (#573). */
@Mixin(StructureTemplateManager.class)
abstract class TemplateConnectionsMixin {
    @Inject(method="tryLoad",at=@At("RETURN"))
    private void coppermine$connect(ResourceLocation id,CallbackInfoReturnable<Optional<StructureTemplate>> cir){
        if(id.getNamespace().equals("coppermine"))cir.getReturnValue().ifPresent(BlockConnections::connect);
    }
}
