package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.transmission.*;
import net.minecraft.core.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import java.util.List;

/** Uses Create's placement, redstone detach/reattach, wrench and shaft lifecycle. */
public final class ShiftTransmissionBlock extends GearshiftBlock {
    private final boolean gearbox,inverted,omni,shifting;
    public ShiftTransmissionBlock(Properties p,boolean gearbox,boolean inverted){this(p,gearbox,inverted,false,true);}
    public ShiftTransmissionBlock(Properties p,boolean gearbox,boolean inverted,boolean omni,boolean shifting){
        super(p);this.gearbox=gearbox;this.inverted=inverted;this.omni=omni;this.shifting=shifting;
    }
    public boolean isGearbox(){return gearbox;}
    public boolean isReversed(BlockState s){return shifting && s.getValue(POWERED)!=inverted;}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){
        var s=super.getStateForPlacement(c);
        return gearbox?s.setValue(AXIS,Direction.Axis.Y):s;
    }
    @Override public boolean hasShaftTowards(LevelReader l,BlockPos p,BlockState s,Direction face){
        return omni || (gearbox?face.getAxis()!=s.getValue(AXIS):super.hasShaftTowards(l,p,s,face));
    }
    @Override public BlockEntityType<? extends SplitShaftBlockEntity> getBlockEntityType(){return ShiftTransmissionContent.ENTITY.get();}
    private net.minecraft.world.item.Item verticalItem(){
        return inverted?ShiftTransmissionContent.VERTICAL_INVERTED_GEARBOX.get():ShiftTransmissionContent.VERTICAL_GEARBOX.get();
    }
    @Override public List<ItemStack> getDrops(BlockState s,LootParams.Builder context){
        var drops=super.getDrops(s,context);
        if(omni||!gearbox||s.getValue(AXIS)==Direction.Axis.Y)return drops;
        return drops.stream().map(stack->{
            if(!stack.is(asItem()))return stack;
            var upright=new ItemStack(verticalItem(),stack.getCount());upright.applyComponents(stack.getComponents());return upright;
        }).toList();
    }
    @Override public ItemStack getCloneItemStack(BlockState s,HitResult hit,LevelReader level,BlockPos pos,Player player){
        return !omni&&gearbox&&s.getValue(AXIS)!=Direction.Axis.Y?new ItemStack(verticalItem()):super.getCloneItemStack(s,hit,level,pos,player);
    }
}
