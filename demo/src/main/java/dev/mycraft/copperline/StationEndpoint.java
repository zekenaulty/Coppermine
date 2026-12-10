package dev.mycraft.copperline;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class StationEndpoint {
    private StationEndpoint(){}
    static boolean isBlock(BlockState s){return s.is(Blocks.BARREL)||s.is(IntegrationContent.STATION.get());}
    static RandomizableContainerBlockEntity storage(Level level,BlockPos pos){
        var b=level.getBlockEntity(pos);
        if(b instanceof FreightStationEntity s)return s;
        return b instanceof BarrelBlockEntity legacy && level.getBlockState(pos).is(Blocks.BARREL)?legacy:null;
    }
    static boolean usableFootprint(ServerPlayer p,BlockPos at,InteractionHand hand){
        var l=p.serverLevel();
        if(!Postmark.loaded(l,at)||l.isOutsideBuildHeight(at)||!l.getWorldBorder().isWithinBounds(at)||!Copperline.canUse(p,at,hand))return false;
        var state=l.getBlockState(at);
        return state.is(IntegrationContent.STATION.get()) || (state.is(Blocks.BARREL)&&!l.isOutsideBuildHeight(at.above())
                &&Copperline.rod(l,at)&&Copperline.canUse(p,at.above(),hand));
    }
    static boolean canOperate(ServerPlayer p,RandomizableContainerBlockEntity storage){
        // The main hand operates the service. The other hand may carry the signed station's vanilla key.
        if(!p.getOffhandItem().isEmpty() && Copperline.owns(storage,p) && !p.isSpectator()){
            LockCode lock=storage.collectComponents().get(net.minecraft.core.component.DataComponents.LOCK);
            if(lock!=null && lock.unlocksWith(p.getOffhandItem()))return true;
        }
        return storage.canOpen(p);
    }
    static void install(ServerPlayer p,BlockPos at,ItemStack held){
        var l=p.serverLevel();var data=Copperline.data(p);
        if(!p.isShiftKeyDown()||held!=p.getMainHandItem()||held.isEmpty()||!ItemStack.isSameItemSameComponents(held,new ItemStack(IntegrationContent.STATION.get()))) {
            Copperline.say(p,"Crouch with a plain Freight Station in your main hand to refit a signed barrel.");return;
        }
        if(!p.canInteractWithBlock(at,0)||!usableFootprint(p,at,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(p,at,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(p,at.above(),InteractionHand.MAIN_HAND)
                ||!(l.getBlockEntity(at) instanceof BarrelBlockEntity old)||!Copperline.owns(old,p)||old.getLootTable()!=null
                ||!(data.contains(Copperline.HOME,4)&&Copperline.site(data,Copperline.HOME).equals(at)
                    ||data.contains(Copperline.FIELD,4)&&Copperline.site(data,Copperline.FIELD).equals(at))){
            Copperline.say(p,"Refit your own signed barrel and upright rod, at its recorded address, where you can edit both blocks.");return;
        }
        var access=l.registryAccess();CompoundTag cargo=old.saveWithoutMetadata(access);
        if(!LockCode.fromTag(cargo).unlocksWith(p.getOffhandItem())){
            Copperline.say(p,"Hold the barrel's matching key in your off hand to preserve its lock during refitting.");return;
        }
        BlockState barrelState=l.getBlockState(at),rodState=l.getBlockState(at.above());
        var facing=barrelState.getValue(BarrelBlock.FACING);
        if(!facing.getAxis().isHorizontal())facing=p.getDirection().getOpposite();
        var station=IntegrationContent.STATION.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing);
        // Verify the codec before mutating anything. Emptying the old container prevents vanilla break drops.
        var probe=new FreightStationEntity(at,station);probe.loadWithComponents(cargo,access);
        boolean success=false;
        try{
            old.clearContent();
            if(l.setBlockAndUpdate(at,station)&&l.getBlockEntity(at) instanceof FreightStationEntity replacement
                  && l.setBlockAndUpdate(at.above(),rodState.getFluidState().createLegacyBlock())){
                replacement.loadWithComponents(cargo,access);replacement.setChanged();
                l.updateNeighbourForOutputSignal(at,station.getBlock());success=true;
            }
        }finally{
            if(!success){
                if(l.getBlockEntity(at) instanceof FreightStationEntity partial)partial.clearContent();
                l.setBlockAndUpdate(at,barrelState);l.setBlockAndUpdate(at.above(),rodState);
                if(l.getBlockEntity(at) instanceof BarrelBlockEntity restored){restored.loadWithComponents(cargo,access);restored.setChanged();}
            }
        }
        if(!success){Copperline.say(p,"The refit could not finish. Your original station was restored.");return;}
        if(!p.getAbilities().instabuild){
            held.shrink(1);p.getInventory().placeItemBackInInventory(new ItemStack(Items.BARREL));
            p.getInventory().placeItemBackInInventory(new ItemStack(Items.LIGHTNING_ROD));
        }
        Copperline.ring(l,at,1.1f);Copperline.say(p,"Freight Station fitted. Your address, cargo and tuning stayed in place.");
    }
}
