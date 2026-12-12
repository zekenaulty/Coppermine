package dev.mycraft.copperline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The Omni-Tool in wrench mode.
 * <ul>
 *   <li>On an ordinary block it turns the block a quarter turn about the vertical; crouching, it steps the block's
 *       facing or axis through every direction it has (so a hopper or observer can face up or down). Blocks that are
 *       one half of something (doors, beds, tall plants, double chests, extended pistons) and turns that would leave
 *       a block unable to stand are refused.</li>
 *   <li>A Create block is turned by Create's own wrench logic, which also keeps its rotation network sound: once the
 *       tool has Engineering, added at a Toolmaking Module with a Create Wrench. Without it the tool says so and leaves
 *       the block alone, since turning a kinetic block by hand would break its shaft connections.</li>
 * </ul>
 * Engineering experience comes from Create wrench work, a third of a point an action on average, so turning one block
 * back and forth is a slow way to level.
 */
public final class OmniWrench {
    private OmniWrench(){}
    static final double XP_PER_ACTION=1/3d;

    static InteractionResult use(UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var state=level.getBlockState(pos);
        var player=ctx.getPlayer();var tool=ctx.getItemInHand();
        if(player!=null&&!player.mayUseItemAt(pos,ctx.getClickedFace(),tool))return InteractionResult.FAIL;
        if(state.getBlock() instanceof IWrenchable wrenchable){
            if(!OmniTool.has(tool,OmniTool.Function.ENGINEERING)){
                if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable("message.mycraft.omni_tool.needs_engineering").withStyle(ChatFormatting.YELLOW),true);
                return InteractionResult.FAIL;
            }
            var r=player!=null&&player.isShiftKeyDown()?wrenchable.onSneakWrenched(state,ctx):wrenchable.onWrenched(state,ctx);
            if(r.consumesAction()&&!level.isClientSide){OmniTool.grant(tool,OmniTool.Function.ENGINEERING,XP_PER_ACTION,player,level.random);OmniTool.witness(player,OmniTool.TURNED);}
            return r;
        }
        var turned=turn(state,level,pos,player!=null&&player.isShiftKeyDown());
        if(turned==null)return InteractionResult.PASS;
        if(!level.isClientSide){
            level.setBlock(pos,Block.updateFromNeighbourShapes(turned,level,pos),Block.UPDATE_ALL);
            level.playSound(null,pos,SoundEvents.ITEM_FRAME_ROTATE_ITEM,SoundSource.BLOCKS,.8f,1.2f);
            OmniTool.witness(player,OmniTool.TURNED);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** {@code state} turned by hand, or null when it does not turn or must not be turned. */
    static BlockState turn(BlockState state,net.minecraft.world.level.LevelAccessor level,net.minecraft.core.BlockPos pos,boolean step){
        if(halved(state))return null;
        BlockState next=null;
        if(step){
            for(Property<?> p:new Property<?>[]{BlockStateProperties.FACING,BlockStateProperties.FACING_HOPPER,BlockStateProperties.HORIZONTAL_FACING,
                    BlockStateProperties.AXIS,BlockStateProperties.HORIZONTAL_AXIS})
                if(state.hasProperty(p)){next=state.cycle(p);break;}
        }else next=state.rotate(level,pos,Rotation.CLOCKWISE_90);
        if(next==null||next==state)return null;
        return next.canSurvive(level,pos)?next:null;
    }
    private static boolean halved(BlockState s){
        return s.getBlock() instanceof net.minecraft.world.level.block.piston.PistonHeadBlock||s.getBlock() instanceof net.minecraft.world.level.block.piston.MovingPistonBlock
            ||s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)||s.hasProperty(BlockStateProperties.BED_PART)
            ||s.hasProperty(BlockStateProperties.CHEST_TYPE)&&s.getValue(BlockStateProperties.CHEST_TYPE)!=ChestType.SINGLE
            ||s.hasProperty(BlockStateProperties.EXTENDED)&&s.getValue(BlockStateProperties.EXTENDED);
    }
}
