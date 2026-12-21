package dev.zythis.coppermine;

import java.util.List;
import java.util.Map;
import com.simibubi.create.content.kinetics.base.IRotate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** An upright placement item for the same wrench-rotatable gearbox block, like Create's own. */
public final class VerticalShiftGearboxItem extends BlockItem {
    private final String id;
    public VerticalShiftGearboxItem(Block b,Properties p,String id){super(b,p);this.id=id;}
    @Override public String getDescriptionId(){return "item.coppermine."+id;}
    @Override public void registerBlocks(Map<Block,Item> map,Item item){} // Keep the horizontal item as Block.asItem().
    @Override protected BlockState getPlacementState(BlockPlaceContext c){
        var state=super.getPlacementState(c);if(state==null)return null;
        Direction.Axis connected=null;boolean conflict=false;
        for(var d:Direction.Plane.HORIZONTAL){
            var p=c.getClickedPos().relative(d);var neighbor=c.getLevel().getBlockState(p);
            if(neighbor.getBlock() instanceof IRotate rotate&&rotate.hasShaftTowards(c.getLevel(),p,neighbor,d.getOpposite())){
                if(connected!=null&&connected!=d.getAxis())conflict=true;
                connected=d.getAxis();
            }
        }
        var plane=connected!=null&&!conflict?(connected==Direction.Axis.X?Direction.Axis.Z:Direction.Axis.X)
                :c.getHorizontalDirection().getClockWise().getAxis();
        return state.setValue(ShiftTransmissionBlock.AXIS,plane);
    }
    @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
        super.appendHoverText(s,c,lines,f);
        lines.add(Component.translatable(getBlock().getDescriptionId()+".hint").withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("Places upright. Aligns with a nearby horizontal shaft.").withStyle(ChatFormatting.AQUA));
    }
}
