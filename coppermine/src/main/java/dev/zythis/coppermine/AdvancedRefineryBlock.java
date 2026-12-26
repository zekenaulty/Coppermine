package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

@net.neoforged.fml.common.EventBusSubscriber(modid="coppermine")
public final class AdvancedRefineryBlock extends DryRefinerBlock<AdvancedRefineryEntity> implements ConduitConnectable{
    public AdvancedRefineryBlock(Properties p){super(p);}
    @Override public boolean canConnectConduit(net.minecraft.world.level.BlockGetter level,BlockPos pos,BlockState state,Direction side,ConduitDomain domain){
        if(side==Direction.UP||!(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity e))return false;
        return domain==ConduitDomain.HEAT?!e.hearth.empty():domain==ConduitDomain.ENERGY&&e.hasPowerPort();
    }
    @Override public Class<AdvancedRefineryEntity> getBlockEntityClass(){return AdvancedRefineryEntity.class;}
    /** Hearths, generators, batteries and ThermoCells fit with crouch-use instead of being placed against the refinery. */
    static boolean fitsRack(ItemStack stack){
        return RefineryHearth.accepts(stack)||PowerContent.isGenerator(stack)||RefineryBatteries.accepts(stack)||RefineryThermalCells.accepts(stack);
    }
    /**
     * A built-in gearbox: rotation goes in or out of the four sides and the bottom, so golems around the plant can be
     * powered from it (for example through vertical gearboxes beneath them) without a separate drive line. The top
     * stays clear of rotation: it is where the refinery catches dropped items.
     */
    @Override public boolean hasShaftTowards(net.minecraft.world.level.LevelReader l,BlockPos p,BlockState s,Direction d){return d!=Direction.UP;}
    @Override public BlockEntityType<? extends AdvancedRefineryEntity> getBlockEntityType(){return AdvancedWorksContent.REFINERY_ENTITY.get();}
    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void crouchFitCore(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event){
        var denied=net.neoforged.neoforge.common.util.TriState.FALSE;
        if(event.getEntity().isShiftKeyDown()&&(event.getItemStack().getItem() instanceof CogCoreItem||fitsRack(event.getItemStack()))
                &&event.getUseItem()!=denied&&event.getUseBlock()!=denied
                &&event.getLevel().getBlockState(event.getPos()).getBlock() instanceof AdvancedRefineryBlock)
            event.setUseBlock(net.neoforged.neoforge.common.util.TriState.TRUE);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit){
        if(player.isShiftKeyDown()&&!(stack.getItem() instanceof CogCoreItem)&&!fitsRack(stack))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer p)||!IntegrationContent.mayModify(p,pos,hand))return ItemInteractionResult.FAIL;
        var e=getBlockEntity(l,pos);if(e==null||!e.table().canOpen(p))return ItemInteractionResult.FAIL;
        if(RefineryHearth.accepts(stack)){
            if(e.installHearth(stack)){stack.consume(1,p);p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.hearth_fitted"),true);}
            else p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.hearth_full"),true);
            return ItemInteractionResult.CONSUME;
        }
        if(PowerContent.isGenerator(stack)){
            if(e.installGenerator(stack)){stack.consume(1,p);p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.generator_fitted"),true);
                PowerQuests.witness(p,PowerQuests.REFINERY_PLANT,"Power plant · The refinery now makes FE for your line.");}
            else if(e.generator.count()>=RefineryGenerator.LIMIT)
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.generator_full",RefineryGenerator.LIMIT),true);
            else p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.coppermine.refinery.generator_invalid"),true);
            return ItemInteractionResult.CONSUME;
        }
        if(RefineryBatteries.accepts(stack)||RefineryThermalCells.accepts(stack)){
            // Crouch-use fits a battery or ThermoCell like a generator; Components gives the same racks (#161).
            var check=RefineryComponents.checkInstall(e.table(),stack);
            if(check.allowed()&&RefineryComponents.install(e.table(),p,stack,false)==1){
                boolean battery=check.id()==RefineryComponents.ComponentId.FE_BATTERY;
                stack.consume(1,p);
                p.displayClientMessage(net.minecraft.network.chat.Component.translatable(battery?"message.coppermine.refinery.battery_fitted":"message.coppermine.refinery.thermal_cell_fitted",
                    battery?e.batteries.count():e.thermalCells.count(),battery?RefineryBatteries.LIMIT:RefineryThermalCells.LIMIT),true);
            }else p.displayClientMessage(net.minecraft.network.chat.Component.literal(check.reason()==null?"Not a compatible refinery component.":check.reason()),true);
            return ItemInteractionResult.CONSUME;
        }
        if(stack.getItem() instanceof CogCoreItem){
            if(e.fitCogCore(stack)){
                if(!p.getAbilities().instabuild)stack.shrink(1);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("Refinery drive · "+e.driveMultiplier()+"× / 32×"),true);
            }else p.displayClientMessage(net.minecraft.network.chat.Component.literal("All sockets for this core tier are filled"),true);
            return ItemInteractionResult.CONSUME;
        }
        if(FluidUtil.interactWithFluidHandler(player,hand,e.fluidPort()))return ItemInteractionResult.CONSUME;
        RefineryMesh kind=RefineryMesh.of(stack);
        if(kind!=RefineryMesh.NONE){
            var rem=e.meshes.insertItem(kind.ordinal()-1,stack.copyWithCount(1),false);
            if(rem.isEmpty()&&!player.getAbilities().instabuild)stack.shrink(1);
            AdvancedWorksContent.openPlant(p,e);return ItemInteractionResult.CONSUME;
        }
        p.openMenu(e.table(),pos);return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player player,BlockHitResult hit){
        var e=getBlockEntity(l,pos);
        if(player instanceof ServerPlayer p&&e!=null&&IntegrationContent.mayModify(p,pos,InteractionHand.MAIN_HAND)&&e.table().canOpen(p)){
            if(player.isShiftKeyDown())AdvancedWorksContent.openPlant(p,e);else p.openMenu(e.table(),pos);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder context){
        var stack=new ItemStack(this);
        if(context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof AdvancedRefineryEntity e){e.table().clearWorkerLeasesForPacking();stack.applyComponents(e.collectComponents());}
        return List.of(stack);
    }
    @Override protected boolean hasAnalogOutputSignal(BlockState s){return true;}
    @Override protected int getAnalogOutputSignal(BlockState s,Level l,BlockPos p){var e=getBlockEntity(l,p);return e==null?0:net.minecraft.world.inventory.AbstractContainerMenu.getRedstoneSignalFromContainer(e.table());}
}
