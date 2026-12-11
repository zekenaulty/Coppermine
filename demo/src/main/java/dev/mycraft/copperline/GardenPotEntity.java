package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * A self-contained planter. Its soil is part of the pot; the plant grows on an internal timer, so no crop or tree
 * exists in the world. Crops yield their own block's loot at full age; trees yield logs plus rolls of their
 * leaves' loot (saplings, sticks, apples), so modded crops and saplings work without special cases.
 */
public final class GardenPotEntity extends BlockEntity {
    public static final int CROP_TICKS=1200, TREE_TICKS=3600, TREE_LEAF_ROLLS=5;
    private ItemStack plant=ItemStack.EMPTY;
    private int growth;

    public GardenPotEntity(BlockPos pos,BlockState state){super(GardenContent.POT_ENTITY.get(),pos,state);}
    public boolean tree(){return getBlockState().getBlock() instanceof GardenPotBlock b&&b.tree;}
    public ItemStack plant(){return plant.copy();}
    public int growth(){return growth;}
    public int required(){return tree()?TREE_TICKS:CROP_TICKS;}
    public float progress(){return plant.isEmpty()?0:Math.min(1f,growth/(float)required());}
    public boolean planted(){return !plant.isEmpty();}
    public boolean ready(){return planted()&&growth>=required();}

    static Block plantBlock(ItemStack s){return s.getItem() instanceof BlockItem b?b.getBlock():null;}
    public static boolean cropPlant(ItemStack s){var b=plantBlock(s);return b instanceof CropBlock||b instanceof SugarCaneBlock;}
    public static boolean treePlant(ItemStack s){return plantBlock(s) instanceof SaplingBlock;}
    public boolean accepts(ItemStack s){return !s.isEmpty()&&(tree()?treePlant(s):cropPlant(s));}

    public boolean plant(ItemStack s){
        if(planted()||!accepts(s))return false;
        plant=s.copyWithCount(1);growth=0;changed(true);return true;
    }
    public ItemStack unplant(){var out=plant;plant=ItemStack.EMPTY;growth=0;changed(true);return out;}
    /** Bone meal skips a quarter of a crop's growth, or a sixth of a tree's. */
    public boolean boneMeal(){
        if(!planted()||ready())return false;
        growth=Math.min(required(),growth+required()/(tree()?6:4));changed(true);return true;
    }

    /** The harvest, rolled but not taken: the pot stays ready until {@link #harvested()} is called. */
    public List<ItemStack> rollHarvest(ServerLevel level){
        if(!ready())return List.of();
        var out=new ArrayList<ItemStack>();
        var block=plantBlock(plant);
        if(tree())rollTree(level,block,out);
        else if(block instanceof CropBlock crop){
            out.addAll(drops(level,crop.getStateForAge(crop.getMaxAge())));
            // The pot keeps its plant: one seed of the harvest is the one that stays planted.
            for(var s:out)if(ItemStack.isSameItem(s,plant)){s.shrink(1);break;}
            out.removeIf(ItemStack::isEmpty);
        }else if(block!=null){
            for(int i=0;i<2;i++)out.addAll(drops(level,block.defaultBlockState())); // sugar cane: two stalks above the base
        }
        return out;
    }
    public void harvested(){growth=0;changed(true);}

    private void rollTree(ServerLevel level,Block sapling,List<ItemStack> out){
        var id=BuiltInRegistries.BLOCK.getKey(sapling);
        String base=id.getPath().replace("_sapling","").replace("_propagule","");
        Block log=find(id.getNamespace(),base+"_log"),leaves=find(id.getNamespace(),base+"_leaves");
        if(base.contains("azalea")){log=Blocks.OAK_LOG;leaves=find("minecraft",base+"_leaves");}
        if(log==null)log=Blocks.OAK_LOG;
        if(leaves==null)leaves=Blocks.OAK_LEAVES;
        out.add(new ItemStack(log,4+level.random.nextInt(3)));
        for(int i=0;i<TREE_LEAF_ROLLS;i++)out.addAll(drops(level,leaves.defaultBlockState()));
        out.removeIf(ItemStack::isEmpty);
    }
    private static Block find(String ns,String path){
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(ns,path)).filter(b->b!=Blocks.AIR).orElse(null);
    }
    private List<ItemStack> drops(ServerLevel level,BlockState state){
        // No tool: leaves drop saplings, sticks and apples rather than themselves.
        return state.getDrops(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.atCenterOf(worldPosition))
                .withParameter(LootContextParams.TOOL,ItemStack.EMPTY));
    }

    public static void tick(Level level,BlockPos pos,BlockState state,GardenPotEntity pot){
        if(level.isClientSide||!pot.planted()||pot.growth>=pot.required())return;
        pot.growth++;
        // Growth only needs a save mark; clients see it every five seconds and when it finishes.
        boolean show=pot.growth%100==0||pot.growth>=pot.required();
        pot.changed(show);
    }
    private void changed(boolean sync){
        setChanged();
        if(sync&&level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider r){
        super.saveAdditional(tag,r);
        if(planted()){tag.put("Plant",plant.save(r));tag.putInt("Growth",growth);}
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider r){
        super.loadAdditional(tag,r);
        plant=ItemStack.parseOptional(r,tag.getCompound("Plant"));growth=Math.max(0,tag.getInt("Growth"));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
    @Override public Packet<ClientGamePacketListener> getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
