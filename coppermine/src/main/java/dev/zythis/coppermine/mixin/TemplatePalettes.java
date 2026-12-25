package dev.zythis.coppermine.mixin;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reaches the stored blocks of a template, so {@link dev.zythis.coppermine.BlockConnections} can correct them. */
@Mixin(StructureTemplate.class)
public interface TemplatePalettes {
    @Accessor("palettes") List<StructureTemplate.Palette> coppermine$palettes();
}
