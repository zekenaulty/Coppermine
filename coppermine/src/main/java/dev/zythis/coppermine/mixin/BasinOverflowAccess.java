package dev.zythis.coppermine.mixin;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read the actual pending spout items without serializing unrelated basin data. */
@Mixin(value = BasinBlockEntity.class, remap = false)
public interface BasinOverflowAccess {
    @Accessor("spoutputBuffer") List<ItemStack> coppermine$overflow();
}
