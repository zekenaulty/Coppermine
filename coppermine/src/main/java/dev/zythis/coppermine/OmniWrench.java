package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.decoration.bracket.BracketedBlockEntityBehaviour;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.saw.SawBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Contextual and force-override wrench behavior for the Omni-Tool.
 * <ul>
 *   <li>Create and non-GUI Create-integrated {@link IWrenchable} blocks can turn in place from the start.
 *       Engineering adds native actions and pickup. GUI workstations such as Golem Docks, Advanced Refineries and
 *       Precision Extractors keep their normal right-click menus unless the {@code Ctrl} wrench override is held.</li>
 *   <li>A Create block that leaves its wrench to Create's default turns the way the clicked region asks, as any other
 *       block does (#400, {@link #regional}); one with wrench behaviour of its own keeps Create's. With Engineering, crouch-wrench takes
 *       a Create block apart, and what it gives goes into the Work Belt where it fits.</li>
 *   <li>Any other rotatable block without its own right-click or primary tool action turns the way the clicked region
 *       of the face asks ({@link WrenchTurn}), or steps through all its valid directions/axes while crouching.</li>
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
        if (!OmniTool.usable(tool)) return InteractionResult.FAIL;
        if (!OmniTool.has(tool, OmniTool.Function.ENGINEERING)) return rotateOnly(ctx, state, wrenchable);
        boolean shift=player!=null&&player.isShiftKeyDown();
        InteractionResult r=null;
        if(!shift&&regional(state)){
            var plan=plan(ctx,state);
            if(plan.outcome()!=WrenchTurn.Outcome.NOT_DIRECTIONAL)r=turnCreate(ctx,plan,wrenchable);
        }
        if(r==null){
            r=shift?dismantle(ctx,state,wrenchable):wrenchable.onWrenched(state,ctx);
            if(!shift&&level.getBlockState(pos)==state&&ctx.getClickedFace().getAxis()!=net.minecraft.core.Direction.Axis.Y
                    &&state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)){
                var topHit=new net.minecraft.world.phys.BlockHitResult(ctx.getClickLocation(),net.minecraft.core.Direction.UP,pos,ctx.isInside());
                r=wrenchable.onWrenched(state,new UseOnContext(level,player,ctx.getHand(),tool,topHit));
            }
        }
        if(r.consumesAction()&&!level.isClientSide){
            OmniTool.grant(tool,OmniTool.Function.ENGINEERING,XP_PER_ACTION,player,level.random);
            OmniTool.witness(player,OmniTool.TURNED);
        }
        return r;
    }

    /** Only offer a preview for a plain turn. A bracket is block-entity data, so recheck it on every use. */
    private static boolean bareShaft(BlockState state, LevelAccessor level, BlockPos pos) {
        if (!AllBlocks.SHAFT.has(state) && !AllBlocks.COGWHEEL.has(state) && !AllBlocks.LARGE_COGWHEEL.has(state))
            return false;
        var behaviour = BlockEntityBehaviour.get(level, pos, BracketedBlockEntityBehaviour.TYPE);
        return behaviour != null && !behaviour.isBracketPresent();
    }

    /** Eligibility for standing use only. Unknown native actions stay behind Engineering. */
    static boolean earlyRotation(BlockState state, LevelAccessor level, BlockPos pos) {
        if (!(state.getBlock() instanceof IWrenchable) || halved(state)) return false;
        var type = state.getBlock().getClass();
        if (AllBlocks.ENCASED_FAN.has(state) || bareShaft(state, level, pos)) return true;
        return DEFAULT_WRENCH.get(type) && (PLAIN_WRENCH.get(type) || state.getBlock() instanceof CompoundGearboxBlock
            || AllBlocks.MECHANICAL_PUMP.has(state) || AllBlocks.MECHANICAL_SAW.has(state));
    }

    /** Accept only a change of orientation on the same block, including after neighbour settlement. */
    private static boolean orientationOnly(BlockState from, BlockState to) {
        if (to == null || !to.is(from.getBlock())) return false;
        for (var property : from.getProperties()) {
            if (from.getValue(property).equals(to.getValue(property))) continue;
            if (property.getValueClass() == Direction.class || property.getValueClass() == Direction.Axis.class
                    || property == DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE
                    || property == SawBlock.FLIPPED && AllBlocks.MECHANICAL_SAW.has(from)) continue;
            return false;
        }
        return true;
    }

    /** A null region marks a whole-face turn. A null preview makes no promise of rotation. */
    public record RotationPlan(WrenchTurn.Plan region, WrenchTurn.Outcome outcome, BlockState result) {}

    public static RotationPlan preview(BlockState state, LevelAccessor level, BlockPos pos, Direction face,
                                       Vec3 hit, Direction facing, boolean early) {
        boolean machine = state.getBlock() instanceof IWrenchable;
        if (machine && early && !earlyRotation(state, level, pos)) return null;
        WrenchTurn.Plan region = null;
        WrenchTurn.Outcome outcome;
        BlockState result;
        if (machine && !regional(state)) {
            result = nativeResult(state, level, pos, face);
            if (result == null) return null;
            outcome = result == state ? WrenchTurn.Outcome.UNCHANGED : WrenchTurn.Outcome.TURNED;
        } else {
            region = WrenchTurn.plan(state, level, pos, face, hit, facing);
            outcome = region.outcome();
            if (outcome == WrenchTurn.Outcome.NOT_DIRECTIONAL) return null;
            result = outcome == WrenchTurn.Outcome.TURNED
                ? Block.updateFromNeighbourShapes(region.result(), level, pos) : state;
        }
        if (machine && early && !orientationOnly(state, result)) return null;
        if (machine && early && outcome == WrenchTurn.Outcome.TURNED && result == state)
            outcome = WrenchTurn.Outcome.UNCHANGED;
        return new RotationPlan(region, outcome, result);
    }

    // Never dispatch a native wrench callback to find out whether it would rotate or dismantle.
    private static InteractionResult rotateOnly(UseOnContext ctx, BlockState state, IWrenchable wrenchable) {
        var level = ctx.getLevel();
        var pos = ctx.getClickedPos();
        var player = ctx.getPlayer();
        if (player == null || player.isShiftKeyDown()) return needsEngineering(player);
        if (!player.mayUseItemAt(pos, ctx.getClickedFace(), ctx.getItemInHand())) return InteractionResult.FAIL;
        var turn = preview(state, level, pos, ctx.getClickedFace(), ctx.getClickLocation(), facing(player), true);
        if (turn == null) return needsEngineering(player);
        if (turn.outcome() != WrenchTurn.Outcome.TURNED) return refuse(ctx, turn.outcome(), state);
        var result = turn.result();
        if (!level.isClientSide) {
            // The fan's after-turn callback refreshes airflow. No other special hooks or unfitted Engineering XP.
            if (AllBlocks.ENCASED_FAN.has(state)) wrenchable.updateAfterWrenched(result, ctx);
            KineticBlockEntity.switchToBlockState(level, pos, result);
            IWrenchable.playRotateSound(level, pos);
            OmniTool.witness(player, OmniTool.TURNED);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static InteractionResult needsEngineering(Player player) {
        if (player instanceof ServerPlayer p) p.displayClientMessage(
            Component.translatable("message.coppermine.omni_tool.needs_engineering").withStyle(ChatFormatting.YELLOW), true);
        return InteractionResult.FAIL;
    }

    /**
     * Whether a Create block takes the nine-region turn (#400): one that turns the plain way, through Create's own default
     * wrench on its facing or axis. A block with wrench behaviour of its own (brackets, belts, funnels, pipes, tanks, the
     * Compound Gearbox) or a shaft that runs along or across its facing keeps Create's own wrench. Settling after a turn
     * may be the block's own (an encased fan refreshes its airflow there), so it isn't part of the test.
     */
    public static boolean regional(BlockState state){
        return state.getBlock() instanceof IWrenchable&&PLAIN_WRENCH.get(state.getBlock().getClass())
            &&!state.hasProperty(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE);
    }

    /** Whether a Create block leaves onWrenched and its rotation to Create's defaults. */
    private static final ClassValue<Boolean> PLAIN_WRENCH=new ClassValue<>(){
        @Override protected Boolean computeValue(Class<?> type){
            return declaredByCreate(type,"getRotatedBlockState",BlockState.class,net.minecraft.core.Direction.class)
                &&declaredByCreate(type,"onWrenched",BlockState.class,UseOnContext.class);
        }
    };

    /** Whether a Create block's own wrench is Create's default one, whose result {@link #nativeResult} can foresee. */
    private static final ClassValue<Boolean> DEFAULT_WRENCH=new ClassValue<>(){
        @Override protected Boolean computeValue(Class<?> type){return defaultWrench(type);}
    };

    private static boolean defaultWrench(Class<?> type){
        return declaredByCreate(type,"onWrenched",BlockState.class,UseOnContext.class)
            &&declaredByCreate(type,"updateAfterWrenched",BlockState.class,UseOnContext.class);
    }

    private static boolean declaredByCreate(Class<?> type,String name,Class<?>... parameters){
        try{return type.getMethod(name,parameters).getDeclaringClass()==IWrenchable.class;}
        catch(NoSuchMethodException e){return false;}
    }

    /**
     * What a plain click on {@code face} makes of a Create block that keeps Create's own wrench, foreseen without touching
     * the world: Create's turn about the clicked face, settled against the neighbours, and the turn from the top when a
     * side click leaves a horizontal machine as it was. Null when the block's wrench is its own and can't be foreseen.
     */
    public static BlockState nativeResult(BlockState state,LevelAccessor level,BlockPos pos,net.minecraft.core.Direction face){
        if (!(state.getBlock() instanceof IWrenchable wrenchable)
                || !DEFAULT_WRENCH.get(state.getBlock().getClass()) && !bareShaft(state, level, pos)) return null;
        var once=nativeOnce(wrenchable,state,level,pos,face);
        if(once==state&&face.getAxis()!=net.minecraft.core.Direction.Axis.Y&&state.hasProperty(BlockStateProperties.HORIZONTAL_FACING))
            once=nativeOnce(wrenchable,state,level,pos,net.minecraft.core.Direction.UP);
        return once;
    }

    private static BlockState nativeOnce(IWrenchable wrenchable,BlockState state,LevelAccessor level,BlockPos pos,net.minecraft.core.Direction face){
        var rotated=wrenchable.getRotatedBlockState(state,face);
        return rotated.canSurvive(level,pos)?Block.updateFromNeighbourShapes(rotated,level,pos):state;
    }

    /**
     * Turns a plain Create block the way the clicked region asks, applied as Create applies its own wrench: settled against
     * its neighbours (as the preview shows it), handed to the block's own after-wrench step, and swapped in place, so the
     * block entity and what it holds stay and the kinetic network rebuilds.
     */
    private static InteractionResult turnCreate(UseOnContext ctx,WrenchTurn.Plan plan,IWrenchable wrenchable){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();
        if(plan.outcome()!=WrenchTurn.Outcome.TURNED)return refuse(ctx,plan.outcome(),level.getBlockState(pos));
        if(!level.isClientSide){
            var settled=Block.updateFromNeighbourShapes(plan.result(),level,pos);
            KineticBlockEntity.switchToBlockState(level,pos,wrenchable.updateAfterWrenched(settled,ctx));
            IWrenchable.playRotateSound(level,pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Says why nothing turned: the block already sits that way, or can't be turned that way. */
    private static InteractionResult refuse(UseOnContext ctx,WrenchTurn.Outcome outcome,BlockState state){
        if(ctx.getPlayer() instanceof ServerPlayer p)p.displayClientMessage(Component.translatable(outcome==WrenchTurn.Outcome.UNCHANGED
            ?"message.coppermine.omni_tool.turn_unchanged":"message.coppermine.omni_tool.turn_unsupported",state.getBlock().getName())
            .withStyle(ChatFormatting.YELLOW),true);
        return InteractionResult.FAIL;
    }

    /**
     * With Engineering, crouch-wrench takes a Create block apart into the inventory, as Create does. Whatever that put in the inventory, the
     * Omni-Tool then moves into the Work Belt where it fits, as its harvests do (#400). What the belt won't take stays put.
     */
    private static InteractionResult dismantle(UseOnContext ctx,BlockState state,IWrenchable wrenchable){
        if(!(ctx.getPlayer() instanceof ServerPlayer player)||player instanceof FakePlayer||player.isCreative()
                ||BeltContent.equipped(player).isEmpty())
            return wrenchable.onSneakWrenched(state,ctx);
        var inventory=player.getInventory();
        var before=new ItemStack[inventory.getContainerSize()];
        for(int i=0;i<before.length;i++)before[i]=inventory.getItem(i).copy();
        var r=wrenchable.onSneakWrenched(state,ctx);
        boolean moved=false;
        for(int i=0;i<before.length;i++){
            var now=inventory.getItem(i);
            if(now.isEmpty())continue;
            int gained=before[i].isEmpty()?now.getCount()
                :ItemStack.isSameItemSameComponents(before[i],now)?now.getCount()-before[i].getCount():0;
            if(gained<=0)continue;
            int stored=gained-RewardDelivery.offerToBelt(player,now.copyWithCount(gained)).getCount();
            if(stored>0){now.shrink(stored);moved=true;}
        }
        if(moved)inventory.setChanged();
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
                case UNCHANGED,UNSUPPORTED->{return refuse(ctx,plan.outcome(),state);}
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
