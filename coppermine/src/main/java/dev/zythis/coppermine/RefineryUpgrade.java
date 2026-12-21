package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Carries a Project Table's stock into an Advanced Refinery, two ways:
 * <ul><li>fabricating the refinery from a packed Project Table (and packed Integrated Kiln) keeps their items;</li>
 * <li>crouch-using a refinery item on a placed Project Table converts it in place.</li></ul>
 * Stock (grid, drawer groups, fitted Barrel Drawers, a paid craft) is kept. Configuration (pinned pattern,
 * side outputs, golem leases, name and lock) resets. Anything that cannot be carried blocks the change.
 */
@EventBusSubscriber(modid="coppermine")
public final class RefineryUpgrade {
    private RefineryUpgrade(){}
    private static final List<String> CONFIG=List.of("TableItemSides","PinnedPlan","GolemLeases","CustomName","Lock");

    private static ProjectTableEntity blankTable(){return new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());}
    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> T unpack(T be,ItemStack packed,HolderLookup.Provider regs){
        var data=packed.get(DataComponents.BLOCK_ENTITY_DATA);
        if(data!=null)data.loadInto(be,regs);
        be.applyComponentsFromItemStack(packed);
        return be;
    }
    /** Stock of a packed Integrated Kiln, as plain items: every bay, the furnace lane and a fitted liner. */
    private static Optional<List<ItemStack>> kilnStock(ItemStack packed,HolderLookup.Provider regs){
        var kiln=unpack(new IntegratedKilnEntity(BlockPos.ZERO,IntegrationContent.KILN.get().defaultBlockState()),packed,regs);
        var data=packed.get(DataComponents.BLOCK_ENTITY_DATA);
        if(kiln.furnaceData(0)>0||kiln.furnaceData(2)>0||kiln.batchStacks()>0
                ||data!=null&&!data.copyTag().getCompound("RecipesUsed").isEmpty())return Optional.empty();
        var out=new ArrayList<ItemStack>();
        for(int i=0;i<kiln.getContainerSize();i++){var s=kiln.getItem(i);if(!s.isEmpty())out.add(s.copy());}
        if(kiln.lined())out.add(kiln.installedLiner());
        return Optional.of(out);
    }
    /** Same test the fabrication plans have always used for "this part still holds something". */
    static boolean hasStock(ItemStack s){
        var cargo=s.get(DataComponents.CONTAINER);
        return PackedWorkshop.isPacked(s)||cargo!=null&&cargo.nonEmptyItems().iterator().hasNext()||s.has(DataComponents.BLOCK_ENTITY_DATA)
            ||s.has(DataComponents.CONTAINER_LOOT)||s.has(FanModuleContent.CARGO.get());
    }
    static boolean isRefinery(ItemStack s){return s.is(AdvancedWorksContent.REFINERY.get().asItem());}

    /**
     * The shared-table tag for a new refinery. {@code base} is a placed or packed table's saved data (or null);
     * {@code extra} items are deposited into its drawer. Empty when something does not fit.
     */
    static Optional<CompoundTag> combine(HolderLookup.Provider regs,CompoundTag base,List<ItemStack> extra){
        var table=blankTable();
        if(base!=null){var tag=base.copy();CONFIG.forEach(tag::remove);table.loadAdditional(tag,regs);}
        for(var s:extra)if(!table.depositDrawer(-1,s.copy(),false).isEmpty())return Optional.empty();
        return Optional.of(table.saveCustomOnly(regs));
    }

    /** Result of a fabrication plan's constituents: null tag = nothing to carry; empty = blocked. */
    static Optional<CompoundTag> fromConstituents(HolderLookup.Provider regs,List<ItemStack> grid){
        CompoundTag base=null;var extra=new ArrayList<ItemStack>();boolean any=false;
        for(var s:grid){
            if(s.isEmpty()||!hasStock(s))continue;
            any=true;
            if(s.is(ProjectTableContent.BLOCK.get().asItem())&&base==null)base=unpack(blankTable(),s,regs).saveCustomOnly(regs);
            else if(s.is(IntegrationContent.KILN.get().asItem())){
                var stock=kilnStock(s,regs);if(stock.isEmpty())return Optional.empty();
                extra.addAll(stock.get());
            }
            else return Optional.empty(); // fluids, crucible cargo, a second table: not carried
        }
        if(!any)return Optional.of(new CompoundTag());
        return combine(regs,base,extra);
    }
    static ItemStack withSharedTable(ItemStack refinery,CompoundTag shared){
        if(shared.isEmpty())return refinery;
        var cargo=new CompoundTag();new RefineryOverflow().save(cargo);cargo.put("SharedTable",shared);
        refinery.set(FanModuleContent.CARGO.get(),CustomData.of(cargo));
        return refinery;
    }

    /** Crouch-use an empty Advanced Refinery on a placed Project Table. */
    @SubscribeEvent(priority=EventPriority.HIGH)
    static void convertInPlace(PlayerInteractEvent.RightClickBlock event){
        var held=event.getItemStack();var player=event.getEntity();
        if(!player.isShiftKeyDown()||!isRefinery(held)||event.getUseItem()==TriState.FALSE)return;
        var level=event.getLevel();var pos=event.getPos();
        // The refinery's own embedded table is not a block entity in the world, so this only matches real tables.
        if(!(level.getBlockEntity(pos) instanceof ProjectTableEntity table)||table.getClass()!=ProjectTableEntity.class)return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if(!(player instanceof ServerPlayer sp))return;
        if(!sp.canInteractWithBlock(pos,0)||!IntegrationContent.mayModify(sp,pos,event.getHand())){hint(sp,"denied");return;}
        if(hasStock(held)){hint(sp,"packed");return;}
        var regs=level.registryAccess();
        var tableTag=table.saveCustomOnly(regs);
        var station=table.getPersistentData();
        var shared=combine(regs,tableTag,List.of());
        if(shared.isEmpty()){hint(sp,"no_room");return;}
        var facing=table.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        table.clearWorkerLeasesForPacking();
        // Replace without drops: the table's stock moves into the refinery, and the player gets the empty table back.
        level.removeBlockEntity(pos);
        level.setBlock(pos,AdvancedWorksContent.REFINERY.get().defaultBlockState().setValue(DryRefinerBlock.FACING,facing),Block.UPDATE_ALL);
        if(!(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity refinery)){
            // Should not happen; restore the table exactly as it was.
            level.setBlock(pos,ProjectTableContent.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing),Block.UPDATE_ALL);
            if(level.getBlockEntity(pos) instanceof ProjectTableEntity back){back.loadWithComponents(tableTag,regs);back.getPersistentData().merge(station);}
            return;
        }
        refinery.table().loadAdditional(shared.get(),regs);
        refinery.adoptTableFluids();
        if(station.hasUUID(Copperline.OWNER))refinery.getPersistentData().putUUID(Copperline.OWNER,station.getUUID(Copperline.OWNER));
        refinery.setChanged();refinery.sendData();
        if(!sp.getAbilities().instabuild)held.shrink(1);
        sp.getInventory().placeItemBackInInventory(new ItemStack(ProjectTableContent.BLOCK.get()));
        level.playSound(null,pos,net.minecraft.sounds.SoundEvents.SMITHING_TABLE_USE,net.minecraft.sounds.SoundSource.BLOCKS,.8f,1f);
        hint(sp,"converted");
    }
    private static void hint(ServerPlayer p,String key){p.displayClientMessage(Component.translatable("message.coppermine.refinery_upgrade."+key),true);}
}
