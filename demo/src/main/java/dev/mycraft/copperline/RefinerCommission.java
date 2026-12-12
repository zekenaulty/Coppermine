package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelBlockEntity;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Marks the installed native machine only when the requested recipe really pays. No poll or arm timer. */
public final class RefinerCommission{
    private RefinerCommission(){}
    static final String MILL="quarry/mill_trial", ROLLS="quarry/roll_trial";
    private static final String STAMP="CopperlineQuarryWitness";
    public static boolean marked(BlockEntity be){return be.getPersistentData().getBoolean(STAMP);}
    public static void mark(BlockEntity be){
        if(!marked(be)){be.getPersistentData().putBoolean(STAMP,true);be.setChanged();}
    }
    public static void crushedGravel(CrushingWheelControllerBlockEntity gap){
        if(!(gap.getLevel() instanceof ServerLevel l))return;
        boolean copper=false;
        for(int i=0;i<gap.inventory.getSlots();i++)
            if(BuiltInRegistries.ITEM.getKey(gap.inventory.getStackInSlot(i).getItem()).equals(Copperline.id("copper_fines"))){copper=true;break;}
        if(!copper)return; // The milling fallback does not pay this fraction.
        var pos=gap.getBlockPos();var feed=gap.getBlockState().getValue(BlockStateProperties.FACING).getAxis();
        for(Direction side:new Direction[]{Direction.UP,Direction.EAST,Direction.SOUTH}){
            if(side.getAxis()==feed)continue;
            var a=pos.relative(side);var b=pos.relative(side.getOpposite());
            if(!l.hasChunkAt(a)||!l.hasChunkAt(b))continue;
            if(l.getBlockEntity(a) instanceof CrushingWheelBlockEntity one && l.getBlockEntity(b) instanceof CrushingWheelBlockEntity two){
                var axis=one.getBlockState().getValue(BlockStateProperties.AXIS);
                if(axis==side.getAxis()||axis==feed||two.getBlockState().getValue(BlockStateProperties.AXIS)!=axis||one.getSpeed()*two.getSpeed()>=0)continue;
                mark(one);mark(two);
            }
        }
    }
    static boolean target(BlockState s){return AllBlocks.MILLSTONE.has(s)||AllBlocks.CRUSHING_WHEEL.has(s);}
    static void read(ServerPlayer p,BlockEntity be){
        if(!(be instanceof MillstoneBlockEntity || be instanceof CrushingWheelBlockEntity))return;
        boolean mill=be instanceof MillstoneBlockEntity;
        if(!marked(be)){Copperline.say(p,mill?"No gravel trial on this stone yet. Mill ordinary sand into gravel here, then read with paper or an Omni-Tool.":"No mixed ore on this wheel yet. Crush ordinary gravel in a working pair, then read either wheel with paper or an Omni-Tool.");return;}
        Copperline.record(p,mill?MILL:ROLLS);Copperline.say(p,mill?"Gravel measure signed. The Milling Column drawing is open at the Project Table.":"Copper in the gravel. The Paired Roll Crusher drawing is open at the Project Table.");
    }
}
