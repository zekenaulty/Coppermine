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
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;

final class StationEndpoint {
    private StationEndpoint(){}
    private static final String FITTED="CopperlineTransitFitted";
    static boolean isWorkshop(BlockState s){return s.is(ProjectTableContent.BLOCK.get())||s.is(AdvancedWorksContent.REFINERY.get());}
    static boolean isBlock(BlockState s){return s.is(Blocks.BARREL)||s.is(IntegrationContent.STATION.get())||isWorkshop(s);}
    static BaseContainerBlockEntity storage(Level level,BlockPos pos){
        var b=level.getBlockEntity(pos);
        if(b instanceof ProjectTableEntity t)return t;
        if(b instanceof AdvancedRefineryEntity r)return r.table();
        if(b instanceof FreightStationEntity s)return s;
        return b instanceof BarrelBlockEntity legacy && level.getBlockState(pos).is(Blocks.BARREL)?legacy:null;
    }
    static boolean usableFootprint(ServerPlayer p,BlockPos at,InteractionHand hand){
        return usableFootprint(p,p.serverLevel(),at,hand);
    }
    static boolean usableFootprint(ServerPlayer p,ServerLevel l,BlockPos at,InteractionHand hand){
        if(!Postmark.loaded(l,at)||l.isOutsideBuildHeight(at)||!l.getWorldBorder().isWithinBounds(at)||!canAccess(p,l,at,hand))return false;
        var state=l.getBlockState(at);
        return state.is(IntegrationContent.STATION.get())||isWorkshop(state)||(state.is(Blocks.BARREL)&&!l.isOutsideBuildHeight(at.above())
                &&Copperline.rod(l,at)&&canAccess(p,l,at.above(),hand));
    }
    private static boolean canAccess(ServerPlayer p,ServerLevel level,BlockPos at,InteractionHand hand){
        if(HubContent.guarded(p,level))return false;
        if(level==p.serverLevel())return Copperline.canUse(p,at,hand);
        if(!level.mayInteract(p,at)||p.isSpectator())return false;
        // FTB's interaction hook reads the player's current dimension. Resolve the destination claim explicitly.
        var api=FTBChunksAPI.api();
        if(!api.isManagerLoaded())return true;
        var manager=api.getManager();var claim=manager.getChunk(new ChunkDimPos(level,at));
        return claim==null||claim.getTeamData().getTeam().getId().equals(manager.getOrCreateData(p).getTeam().getId());
    }
    static boolean fitted(ServerLevel level,BlockPos pos){
        var be=level.getBlockEntity(pos);
        var table=ProjectTableEntity.at(level,pos);
        return table!=null?table.hasModule(StationModule.TRANSIT):be!=null&&be.getPersistentData().getBoolean(FITTED);
    }
    static void fitTransit(ServerPlayer p,BlockPos at,ItemStack held){
        var level=p.serverLevel();var be=level.getBlockEntity(at);var inventory=storage(level,at);
        if(be==null||inventory==null||!p.canInteractWithBlock(at,0)||!usableFootprint(p,at,InteractionHand.MAIN_HAND)
                ||!IntegrationContent.mayModify(p,at,InteractionHand.MAIN_HAND)
                ||level.getBlockState(at).is(Blocks.BARREL)&&!IntegrationContent.mayModify(p,at.above(),InteractionHand.MAIN_HAND)
                ||be.getPersistentData().hasUUID(Copperline.OWNER)&&!Copperline.owns(be,p)||!canOperate(p,inventory)){
            Copperline.say(p,"Fit the Transit Node on a workshop or freight station you can edit and open.");return;
        }
        if(fitted(level,at)){Copperline.say(p,"A Transit Node is already fitted here.");return;}
        if(inventory instanceof ProjectTableEntity table){if(!table.installModule(held))return;}
        else {be.getPersistentData().putBoolean(FITTED,true);be.setChanged();}
        if(!p.getAbilities().instabuild)held.shrink(1);
        Copperline.ring(level,at,1.1f);
        Copperline.say(p,"Transit Node fitted. Sign the address with a copper ingot if it is new.");
    }
    static boolean canOperate(ServerPlayer p,BaseContainerBlockEntity storage){
        if(p.isSpectator()||storage instanceof RandomizableContainerBlockEntity random&&random.getLootTable()!=null)return false;
        // The main hand operates the service. The other hand may carry the signed station's vanilla key.
        var identity=storage.getLevel()==null?null:storage.getLevel().getBlockEntity(storage.getBlockPos());
        if(!p.getOffhandItem().isEmpty()&&identity!=null&&Copperline.owns(identity,p)){
            LockCode lock=storage.collectComponents().get(net.minecraft.core.component.DataComponents.LOCK);
            if(lock!=null && lock.unlocksWith(p.getOffhandItem()))return true;
        }
        return storage.canOpen(p);
    }
    static ItemStack take(BaseContainerBlockEntity source,int slot,boolean simulate){
        if(source instanceof ProjectTableEntity table)return table.withdrawAutomated(slot,8,simulate);
        var stack=source.getItem(slot);int count=Math.min(8,stack.getCount());
        return simulate?stack.copyWithCount(count):source.removeItem(slot,count);
    }
    static boolean receive(BaseContainerBlockEntity receiver,ItemStack cargo,boolean simulate){
        if(receiver instanceof ProjectTableEntity table)return table.depositDrawer(-1,cargo.copy(),simulate).isEmpty();
        int remaining=cargo.getCount();
        // Fill existing stacks first, then empty slots, as the original freight barrel does.
        for(int pass=0;pass<2;pass++)for(int slot=0;slot<receiver.getContainerSize()&&remaining>0;slot++){
            var current=receiver.getItem(slot);
            if(pass==0?!ItemStack.isSameItemSameComponents(current,cargo):!current.isEmpty())continue;
            int capacity=Math.min(receiver.getMaxStackSize(),cargo.getMaxStackSize())-current.getCount();
            int count=Math.min(remaining,Math.max(0,capacity));
            if(!simulate&&count>0){
                if(current.isEmpty())receiver.setItem(slot,cargo.copyWithCount(count));
                else current.grow(count);
            }
            remaining-=count;
        }
        return remaining==0;
    }
    static void install(ServerPlayer p,BlockPos at,ItemStack held){
        var l=p.serverLevel();var data=Copperline.data(p);
        if(!p.isShiftKeyDown()||held!=p.getMainHandItem()||held.isEmpty()||!ItemStack.isSameItemSameComponents(held,new ItemStack(IntegrationContent.STATION.get()))) {
            Copperline.say(p,"Crouch with a plain Freight Station in your main hand to refit a signed barrel.");return;
        }
        if(!p.canInteractWithBlock(at,0)||!usableFootprint(p,at,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(p,at,InteractionHand.MAIN_HAND)||!IntegrationContent.mayModify(p,at.above(),InteractionHand.MAIN_HAND)
                ||!(l.getBlockEntity(at) instanceof BarrelBlockEntity old)||!Copperline.owns(old,p)||old.getLootTable()!=null
                ||!(data.contains(Copperline.HOME,4)&&Copperline.isSite(p,data,Copperline.HOME,at)
                    ||data.contains(Copperline.FIELD,4)&&Copperline.isSite(p,data,Copperline.FIELD,at))){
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
