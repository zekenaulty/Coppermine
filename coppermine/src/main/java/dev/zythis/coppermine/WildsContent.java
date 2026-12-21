package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

/**
 * The Wilds, a second ordinary Overworld that follows the world's difficulty, and the Wild Gate that links it to
 * the peaceful Overworld (or, in a Copperline Hub world, a team's home). Using a gate takes you to the same x/z in the other world. The first trip builds a
 * matching gate where you land and links the pair; later trips return to it.
 */
public final class WildsContent {
    public static final ResourceKey<Level> WILDS=ResourceKey.create(Registries.DIMENSION,Copperline.id("wilds"));
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    public static final DeferredHolder<Block,GateBlock> GATE=BLOCKS.register("wild_gate",
        ()->new GateBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRYING_OBSIDIAN).strength(8f,1200f).lightLevel(s->10)));
    public static final DeferredHolder<Item,BlockItem> GATE_ITEM=ITEMS.register("wild_gate",()->new BlockItem(GATE.get(),new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GateEntity>> GATE_ENTITY=ENTITIES.register("wild_gate",
        ()->BlockEntityType.Builder.of(GateEntity::new,GATE.get()).build(null));
    private WildsContent(){}
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)e.accept(GATE_ITEM.get());});
    }

    /** The other side of a gate: the Overworld and every hub home pair with the Wilds; other dimensions have no link. */
    static ResourceKey<Level> otherSide(ResourceKey<Level> here){
        return here==WILDS?Level.OVERWORLD:here==Level.OVERWORLD||HubContent.Home.of(here)!=null?WILDS:null;
    }
    /** Where an unlinked gate in {@code here} leads {@code player}: from the Wilds, a hub player goes to their home. */
    static ResourceKey<Level> otherSide(ResourceKey<Level> here,ServerPlayer player){
        if(here==WILDS&&HubContent.isHubWorld(player.server)){
            var home=HubContent.activeHome(player);
            return home==null||home.home()==HubContent.Home.WILDS?null:home.home().dimension;
        }
        return otherSide(here);
    }

    /**
     * A gate position near {@code near} in {@code level} that a player can stand on: on the surface, on a pad over
     * the void, in a pocket carved from solid stone, or on a platform over water.
     */
    static BlockPos arrival(ServerLevel level,BlockPos near){
        level.getChunk(near); // generate before reading the surface
        int x=near.getX(),z=near.getZ();
        int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        var cobble=Blocks.COBBLESTONE.defaultBlockState();
        if(y<=level.getMinBuildHeight()+1){ // void: a pad at the start's height
            y=WorldStarts.START_Y;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.setBlockAndUpdate(new BlockPos(x+dx,y-1,z+dz),cobble);
        }else if(y>=level.getMaxBuildHeight()-3){ // solid to the top (Stone Block): carve a pocket at the start's height
            y=WorldStarts.START_Y;
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)for(int dy=0;dy<=2;dy++)level.setBlockAndUpdate(new BlockPos(x+dx,y+dy,z+dz),Blocks.AIR.defaultBlockState());
        }else if(!level.getFluidState(new BlockPos(x,y-1,z)).isEmpty()){ // water or lava: a platform on top
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.setBlockAndUpdate(new BlockPos(x+dx,y-1,z+dz),cobble);
        }
        for(int dy=1;dy<=2;dy++)level.setBlockAndUpdate(new BlockPos(x,y+dy,z),Blocks.AIR.defaultBlockState()); // headroom above the gate
        return new BlockPos(x,y,z);
    }

    /** Sends {@code player} through the gate at {@code from}. Returns false when this gate cannot link anywhere. */
    static boolean travel(ServerPlayer player,ServerLevel here,BlockPos from){
        var gate=here.getBlockEntity(from) instanceof GateEntity g?g:null;
        // A linked gate remembers which world it leads to; a fresh one picks the usual other side.
        var key=gate!=null&&gate.link!=null&&gate.linkDim!=null?gate.linkDim:otherSide(here.dimension(),player);if(key==null)return false;
        var there=player.server.getLevel(key);if(there==null)return false;
        BlockPos target=gate==null||gate.linkDim!=null&&gate.linkDim!=key?null:gate.link;
        if(target==null||!there.getBlockState(target).is(GATE.get())){
            target=arrival(there,from);
            there.setBlockAndUpdate(target,GATE.get().defaultBlockState());
            if(there.getBlockEntity(target) instanceof GateEntity back){back.link=from.immutable();back.linkDim=here.dimension();back.setChanged();}
            if(gate!=null){gate.link=target.immutable();gate.linkDim=key;gate.setChanged();}
        }
        // Stand on top of the linked gate.
        player.changeDimension(new DimensionTransition(there,Vec3.atBottomCenterOf(target.above()),Vec3.ZERO,player.getYRot(),player.getXRot(),DimensionTransition.PLAY_PORTAL_SOUND));
        return true;
    }

    public static final class GateBlock extends BaseEntityBlock {
        private static final MapCodec<GateBlock> CODEC=simpleCodec(GateBlock::new);
        public GateBlock(Properties p){super(p);}
        @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new GateEntity(pos,state);}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
            if(!player.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(level.isClientSide)return InteractionResult.SUCCESS;
            if(!(player instanceof ServerPlayer sp)||!(level instanceof ServerLevel sl))return InteractionResult.PASS;
            if(!travel(sp,sl,pos)){sp.displayClientMessage(Component.translatable("message.coppermine.wild_gate.wrong_world"),true);return InteractionResult.CONSUME;}
            var dim=sp.level().dimension();
            var name=Component.translatable(dim==Level.OVERWORLD?"dimension.minecraft.overworld":"dimension."+dim.location().getNamespace()+"."+dim.location().getPath());
            sp.displayClientMessage(Component.translatable("message.coppermine.wild_gate.arrived",name),true);
            return InteractionResult.CONSUME;
        }
    }
    public static final class GateEntity extends BlockEntity {
        BlockPos link;ResourceKey<Level> linkDim;
        public GateEntity(BlockPos pos,BlockState state){super(GATE_ENTITY.get(),pos,state);}
        public BlockPos link(){return link;}
        public ResourceKey<Level> linkDim(){return linkDim;}
        /** Moving a gate detaches its old pair, so the old endpoint cannot recreate it at the abandoned site. */
        void unlink(){
            if(level instanceof ServerLevel here&&link!=null&&linkDim!=null){
                var there=here.getServer().getLevel(linkDim);
                if(there!=null){
                    there.getChunk(link);
                    if(there.getBlockEntity(link) instanceof GateEntity back&&worldPosition.equals(back.link)&&here.dimension()==back.linkDim){
                        back.link=null;back.linkDim=null;back.setChanged();
                    }
                }
            }
            link=null;linkDim=null;setChanged();
        }
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider r){
            super.saveAdditional(t,r);if(link!=null)t.putLong("Link",link.asLong());if(linkDim!=null)t.putString("LinkDim",linkDim.location().toString());
        }
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider r){
            super.loadAdditional(t,r);link=t.contains("Link")?BlockPos.of(t.getLong("Link")):null;
            var id=t.contains("LinkDim")?net.minecraft.resources.ResourceLocation.tryParse(t.getString("LinkDim")):null;
            linkDim=id==null?null:ResourceKey.create(Registries.DIMENSION,id);
        }
    }
}
