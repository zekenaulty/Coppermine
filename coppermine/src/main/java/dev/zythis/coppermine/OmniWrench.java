package dev.zythis.coppermine;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Contextual and force-override wrench behavior for the Omni-Tool.
 * <ul>
 *   <li>Create and non-GUI Create-integrated {@link IWrenchable} blocks auto-wrench once the tool has Engineering
 *       (added at a Project Table with a Create Wrench). GUI workstations such as Golem Docks, Advanced Refineries and
 *       Precision Extractors keep their normal right-click menus unless the {@code Ctrl} wrench override is held.</li>
 *   <li>Any other rotatable block without its own right-click or primary tool action turns a quarter turn about the
 *       vertical, or steps through all its valid directions/axes while crouching.</li>
 *   <li>Holding {@code Ctrl} ({@code Ctrl + Right-Click} to rotate, {@code Shift + Ctrl + Right-Click} for absolute
 *       sneak-wrench / 6-way step rotation) overrides block inventories, inspections, tree stripping and soil actions.</li>
 * </ul>
 */
@EventBusSubscriber(modid = "coppermine")
public final class OmniWrench {
    private OmniWrench(){}
    static final double XP_PER_ACTION=1/3d;
    private static final Set<UUID> SERVER_CTRL=ConcurrentHashMap.newKeySet();
    private static volatile BooleanSupplier clientCtrl=()->false;

    public static void bindClientCtrl(BooleanSupplier supplier){
        clientCtrl=supplier!=null?supplier:()->false;
    }

    public static void setCtrl(ServerPlayer player,boolean down){
        if(player==null)return;
        if(down)SERVER_CTRL.add(player.getUUID());
        else SERVER_CTRL.remove(player.getUUID());
    }

    public static boolean ctrlDown(Player player){
        if(player==null)return false;
        if(player.level().isClientSide)return clientCtrl.getAsBoolean();
        return SERVER_CTRL.contains(player.getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity()!=null)SERVER_CTRL.remove(event.getEntity().getUUID());
    }

    /**
     * Whether an {@link IWrenchable} block should auto-wrench without holding {@code Ctrl}.
     * Golem Docks and Advanced Refineries reserve non-Ctrl clicks for their menus and workshop inspections;
     * Precision Extractors open their filter menu on plain right-click and pick up on sneak-right-click.
     */
    public static boolean autoWrenchable(Block block,boolean shift){
        if(block instanceof CopperlineConduitBlock)return false;
        if(block instanceof AbstractMechanicalGolemBlock||block instanceof AdvancedRefineryBlock)return false;
        if(block instanceof PrecisionExtractorBlock)return shift;
        return block instanceof IWrenchable;
    }

    /** Force-wrench override ({@code Ctrl} or {@code Shift + Ctrl}): acts before block GUIs, logs, soil and inspections. */
    static InteractionResult forceUse(UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var state=level.getBlockState(pos);
        var player=ctx.getPlayer();var tool=ctx.getItemInHand();
        if(player!=null&&!player.mayUseItemAt(pos,ctx.getClickedFace(),tool))return InteractionResult.FAIL;
        if(state.getBlock() instanceof IWrenchable wrenchable){
            return wrenchCreate(ctx,state,wrenchable);
        }
        return turnBlock(ctx,state);
    }

    /** Standard wrench fallback (used after other contextual actions or directly in legacy tests). */
    static InteractionResult use(UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var state=level.getBlockState(pos);
        var player=ctx.getPlayer();var tool=ctx.getItemInHand();
        if(player!=null&&!player.mayUseItemAt(pos,ctx.getClickedFace(),tool))return InteractionResult.FAIL;
        if(state.getBlock() instanceof IWrenchable wrenchable){
            if(!autoWrenchable(state.getBlock(),player!=null&&player.isShiftKeyDown())&&!ctrlDown(player))
                return InteractionResult.PASS;
            return wrenchCreate(ctx,state,wrenchable);
        }
        return turnBlock(ctx,state);
    }

    static InteractionResult wrenchCreate(UseOnContext ctx,BlockState state,IWrenchable wrenchable){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var player=ctx.getPlayer();var tool=ctx.getItemInHand();
        if(!OmniTool.has(tool,OmniTool.Function.ENGINEERING)){
            if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable("message.coppermine.omni_tool.needs_engineering").withStyle(ChatFormatting.YELLOW),true);
            return InteractionResult.FAIL;
        }
        boolean shift=player!=null&&player.isShiftKeyDown();
        var r=shift?wrenchable.onSneakWrenched(state,ctx):wrenchable.onWrenched(state,ctx);
        if(!shift&&level.getBlockState(pos)==state&&ctx.getClickedFace().getAxis()!=net.minecraft.core.Direction.Axis.Y
                &&state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)){
            var topHit=new net.minecraft.world.phys.BlockHitResult(ctx.getClickLocation(),net.minecraft.core.Direction.UP,pos,ctx.isInside());
            r=wrenchable.onWrenched(state,new UseOnContext(level,player,ctx.getHand(),tool,topHit));
        }
        if(r.consumesAction()&&!level.isClientSide){
            OmniTool.grant(tool,OmniTool.Function.ENGINEERING,XP_PER_ACTION,player,level.random);
            OmniTool.witness(player,OmniTool.TURNED);
        }
        return r;
    }

    /**
     * Turns an ordinary block. A plain click turns it the way the clicked part of the face asks (#400, see {@link WrenchTurn});
     * crouching steps through its directions as before. A block with a direction that can't or needn't turn says why.
     */
    static InteractionResult turnBlock(UseOnContext ctx,BlockState state){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var player=ctx.getPlayer();var tool=ctx.getItemInHand();
        if(player!=null&&!player.mayUseItemAt(pos,ctx.getClickedFace(),tool))return InteractionResult.FAIL;
        BlockState turned;
        if(player!=null&&player.isShiftKeyDown()){
            turned=turn(state,level,pos,true);
            if(turned==null)return InteractionResult.PASS;
        }else{
            var plan=plan(ctx,state);
            switch(plan.outcome()){
                case NOT_DIRECTIONAL->{return InteractionResult.PASS;}
                case UNCHANGED,UNSUPPORTED->{
                    if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable(plan.outcome()==WrenchTurn.Outcome.UNCHANGED
                        ?"message.coppermine.omni_tool.turn_unchanged":"message.coppermine.omni_tool.turn_unsupported",state.getBlock().getName())
                        .withStyle(ChatFormatting.YELLOW),true);
                    return InteractionResult.FAIL;
                }
                default->turned=plan.result();
            }
        }
        if(!level.isClientSide){
            level.setBlock(pos,Block.updateFromNeighbourShapes(turned,level,pos),Block.UPDATE_ALL);
            level.playSound(null,pos,SoundEvents.ITEM_FRAME_ROTATE_ITEM,SoundSource.BLOCKS,.8f,1.2f);
            OmniTool.witness(player,OmniTool.TURNED);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** What a plain click at this spot would do: the same plan the client previews. */
    public static WrenchTurn.Plan plan(UseOnContext ctx,BlockState state){
        return WrenchTurn.plan(state,ctx.getLevel(),ctx.getClickedPos(),ctx.getClickedFace(),ctx.getClickLocation(),facing(ctx.getPlayer()));
    }

    /** The player's horizontal facing, which sets which way is up on a top or bottom face. */
    public static net.minecraft.core.Direction facing(Player player){
        return player!=null?player.getDirection():net.minecraft.core.Direction.NORTH;
    }

    /** {@code state} turned by hand, or null when it does not turn or must not be turned. */
    static BlockState turn(BlockState state,LevelAccessor level,BlockPos pos,boolean step){
        if(halved(state))return null;
        BlockState next=null;
        if(step){
            for(Property<?> p:new Property<?>[]{BlockStateProperties.FACING,BlockStateProperties.FACING_HOPPER,BlockStateProperties.HORIZONTAL_FACING,
                    BlockStateProperties.AXIS,BlockStateProperties.HORIZONTAL_AXIS})
                if(state.hasProperty(p)){next=state.cycle(p);break;}
            // A single slab flips between the bottom and top of its block; it never becomes a double (#400).
            if(next==null&&state.hasProperty(BlockStateProperties.SLAB_TYPE)&&state.getValue(BlockStateProperties.SLAB_TYPE)!=SlabType.DOUBLE)
                next=state.setValue(BlockStateProperties.SLAB_TYPE,state.getValue(BlockStateProperties.SLAB_TYPE)==SlabType.TOP?SlabType.BOTTOM:SlabType.TOP);
        }else next=state.rotate(level,pos,Rotation.CLOCKWISE_90);
        if(next==null||next==state)return null;
        return next.canSurvive(level,pos)?next:null;
    }

    static boolean halved(BlockState s){
        return s.getBlock() instanceof net.minecraft.world.level.block.piston.PistonHeadBlock||s.getBlock() instanceof net.minecraft.world.level.block.piston.MovingPistonBlock
            ||s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)||s.hasProperty(BlockStateProperties.BED_PART)
            ||s.hasProperty(BlockStateProperties.CHEST_TYPE)&&s.getValue(BlockStateProperties.CHEST_TYPE)!=ChestType.SINGLE
            ||s.hasProperty(BlockStateProperties.EXTENDED)&&s.getValue(BlockStateProperties.EXTENDED);
    }
}
