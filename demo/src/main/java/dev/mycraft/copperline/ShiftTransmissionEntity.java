package dev.mycraft.copperline;

import java.util.List;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

public final class ShiftTransmissionEntity extends SplitShaftBlockEntity {
    public ShiftTransmissionEntity(BlockPos p,BlockState s){super(ShiftTransmissionContent.ENTITY.get(),p,s);}
    public ShiftTransmissionBlock transmission(){return (ShiftTransmissionBlock)getBlockState().getBlock();}
    @Override public float getRotationSpeedModifier(Direction face){
        if(!hasSource())return 1;
        var input=getSourceFacing();
        if(face==input)return 1;
        float base=1;
        if(transmission().isGearbox()){
            // The pinned Create gearbox convention also defines the vertical plane.
            base=face.getAxis()==input.getAxis()?-1:face.getAxisDirection()==input.getAxisDirection()?-1:1;
        }
        return transmission().isReversed(getBlockState())?-base:base;
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines,boolean crouching){
        super.addToGoggleTooltip(lines,crouching);
        lines.add(Component.literal("    "+(transmission().isReversed(getBlockState())?"Reversed":"Normal")+" transmission · 1:1").withStyle(ChatFormatting.AQUA));
        return true;
    }
}
