package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * A self-contained planter, in the spirit of Botany Pots. It holds a soil, a seed, a stack of bone meal, a small
 * water tank and an output tray; the plant grows on an internal timer, so no crop or tree exists in the world.
 *
 * <ul>
 * <li>Each plant needs its soil: earth for crops, saplings, berries and bamboo; sand for cactus; earth or sand plus
 *     water for sugar cane and kelp; soul sand for nether wart; a jungle log for cocoa. Soils are item tags
 *     ({@code coppermine:pot_soil/*}), so a modpack can add more.</li>
 * <li>Water is required by cane and kelp and doubles the speed of everything that grows in earth. A pot holds one
 *     bucket ({@value #WATER_CAPACITY} mB), and plants never use it up: once watered, a pot stays watered.</li>
 * <li>Bone meal in the fertilizer slot is spent automatically, one every {@value #FEED_TICKS} ticks.</li>
 * <li>A ripe plant harvests itself into the output tray; it waits while the tray is full.</li>
 * <li>A pot can be locked to one plant: then it accepts only that seed, from players, hoppers or golems.</li>
 * </ul>
 * Hoppers, chutes and funnels insert soil, seeds and bone meal from any side and take only from the output tray.
 * Pipes and buckets fill the water tank.
 */
public final class GardenPotEntity extends BlockEntity {
    public static final int CROP_TICKS=1200, TREE_TICKS=3600, TREE_LEAF_ROLLS=5;
    public static final int SOIL=0, SEED=1, FERTILIZER=2, OUT=3, OUTS=6, SLOTS=OUT+OUTS;
    /** A pot holds one bucket of water. Water is a condition, not a fuel: plants never drink it down. */
    public static final int WATER_CAPACITY=1000, FEED_TICKS=200;

    public enum Soil{
        EARTH,SAND,NETHER,LOG;
        public final TagKey<Item> tag=TagKey.create(Registries.ITEM,Copperline.id("pot_soil/"+name().toLowerCase(java.util.Locale.ROOT)));
        public String label(){return switch(this){case EARTH->"dirt";case SAND->"sand";case NETHER->"soul sand";case LOG->"a jungle log";};}
    }
    public enum Water{NONE,HELPS,REQUIRED}
    /** What a plant needs to grow: one of {@code soils}, and water if {@code water} is REQUIRED. */
    public record Needs(EnumSet<Soil> soils,Water water){}

    private ItemStack lock=ItemStack.EMPTY;
    private int growth;
    private boolean loading;
    private final ItemStackHandler inv=new ItemStackHandler(SLOTS){
        @Override public int getSlotLimit(int slot){return slot==SOIL||slot==SEED?1:64;}
        @Override public boolean isItemValid(int slot,ItemStack s){
            return switch(slot){case SOIL->soilOf(s)!=null;case SEED->accepts(s);case FERTILIZER->s.is(Items.BONE_MEAL);default->true;};
        }
        @Override protected void onContentsChanged(int slot){
            if(loading)return;
            if(slot==SEED)growth=0;
            changed(true);
        }
    };
    private final FluidTank water=new FluidTank(WATER_CAPACITY,f->f.getFluid().isSame(Fluids.WATER)){
        // Clients see water when it arrives and when it runs dry; sips in between only mark the save.
        @Override protected void onContentsChanged(){changed(getFluidAmount()==0);}
    };

    public GardenPotEntity(BlockPos pos,BlockState state){super(GardenContent.POT_ENTITY.get(),pos,state);}
    public boolean tree(){return getBlockState().getBlock() instanceof GardenPotBlock b&&b.tree;}
    public ItemStackHandler inventory(){return inv;}
    public ItemStack plant(){return inv.getStackInSlot(SEED).copy();}
    public ItemStack soil(){return inv.getStackInSlot(SOIL).copy();}
    public ItemStack lock(){return lock.copy();}
    public int water(){return water.getFluidAmount();}
    public int growth(){return growth;}
    public int required(){return tree()?TREE_TICKS:CROP_TICKS;}
    public float progress(){return !planted()?0:Math.min(1f,growth/(float)required());}
    public boolean planted(){return !inv.getStackInSlot(SEED).isEmpty();}
    public boolean ready(){return planted()&&growth>=required();}
    /** Growth per tick: two when water helps this plant and the pot is watered, otherwise one. */
    public int rate(){return watered()&&needs(plant()).water()==Water.HELPS?2:1;}
    /** A stocked fertilizer slot: a bone meal goes in every {@link #FEED_TICKS} ticks while the plant grows. */
    public boolean fed(){return !inv.getStackInSlot(FERTILIZER).isEmpty();}
    /** Ticks this pot's plant still needs at its current rate, or -1 when it cannot grow. */
    public int ticksLeft(){
        if(!planted()||ready())return 0;
        if(!canGrow())return -1;
        return ticksFor(tree(),required()-growth,rate(),fed());
    }
    /** Ticks a plant takes from planting to ripe: {@code rate} growth a tick, plus bone meal when {@code fed}. */
    public static int ripenTicks(boolean tree,int rate,boolean fed){return ticksFor(tree,tree?TREE_TICKS:CROP_TICKS,rate,fed);}
    private static int ticksFor(boolean tree,int growthLeft,int rate,boolean fed){
        double meal=fed?(tree?TREE_TICKS/6:CROP_TICKS/4)/(double)FEED_TICKS:0;
        return (int)Math.ceil(growthLeft/(rate+meal));
    }

    // ---------------- plants and soils ----------------
    static Block plantBlock(ItemStack s){return s.getItem() instanceof BlockItem b?b.getBlock():null;}
    /** Plants that grow by stacking up (cane, kelp, bamboo, cactus): a harvest is two of the plant. */
    static boolean stacking(Block b){return b instanceof SugarCaneBlock||b instanceof KelpBlock||b instanceof BambooSaplingBlock||b instanceof BambooStalkBlock||b instanceof CactusBlock;}
    /** Plants with an age that drop their own produce when ripe: berries, nether wart, cocoa. */
    static boolean ageing(Block b){return b instanceof NetherWartBlock||b instanceof SweetBerryBushBlock||b instanceof CocoaBlock;}
    /** Melon and pumpkin stems yield their fruit. */
    static Block fruitOf(Block b){return b==Blocks.MELON_STEM?Blocks.MELON:b==Blocks.PUMPKIN_STEM?Blocks.PUMPKIN:null;}
    public static boolean cropPlant(ItemStack s){
        var b=plantBlock(s);
        return b instanceof CropBlock||stacking(b)||ageing(b)||fruitOf(b)!=null;
    }
    public static boolean treePlant(ItemStack s){return plantBlock(s) instanceof SaplingBlock;}
    /** The plant's soils and its use of water. */
    public static Needs needs(ItemStack plant){
        var b=plantBlock(plant);
        if(b instanceof KelpBlock||b instanceof SugarCaneBlock)return new Needs(EnumSet.of(Soil.EARTH,Soil.SAND),Water.REQUIRED);
        if(b instanceof CactusBlock)return new Needs(EnumSet.of(Soil.SAND),Water.NONE);
        if(b instanceof NetherWartBlock)return new Needs(EnumSet.of(Soil.NETHER),Water.NONE);
        if(b instanceof CocoaBlock)return new Needs(EnumSet.of(Soil.LOG),Water.NONE);
        return new Needs(EnumSet.of(Soil.EARTH),Water.HELPS);
    }
    public static Soil soilOf(ItemStack s){
        if(s.isEmpty())return null;
        for(var soil:Soil.values())if(s.is(soil.tag))return soil;
        return null;
    }
    /** {@code state} at its highest age, for plants that have one. */
    public static BlockState ripe(BlockState state){
        if(state.getBlock() instanceof CropBlock crop)return crop.getStateForAge(crop.getMaxAge());
        for(var p:state.getProperties())
            if(p instanceof net.minecraft.world.level.block.state.properties.IntegerProperty age&&age.getName().equals("age"))
                return state.setValue(age,age.getPossibleValues().stream().max(Integer::compare).orElse(0));
        return state;
    }
    /** The right kind of plant for this pot, ignoring any lock. */
    public boolean grows(ItemStack s){return !s.isEmpty()&&(tree()?treePlant(s):cropPlant(s));}
    /** A seed this pot will take: the right kind for the pot, and the locked plant if it has one. */
    public boolean accepts(ItemStack s){return grows(s)&&(lock.isEmpty()||ItemStack.isSameItem(lock,s));}
    /** Changing species saves the old seed and any ripe produce in the tray. Clearing the choice leaves the plant alone. */
    public boolean setLock(ItemStack s){
        if(!s.isEmpty()&&!grows(s))return false;
        if(incompatiblePlant(s)&&!returnPlantToTray())return false;
        lock=s.isEmpty()?ItemStack.EMPTY:s.copyWithCount(1);changed(true);return true;
    }
    private boolean incompatiblePlant(ItemStack choice){
        return !choice.isEmpty()&&planted()&&!ItemStack.isSameItem(choice,inv.getStackInSlot(SEED));
    }
    /** Older saves can contain a physical seed that differs from their recorded choice. */
    boolean needsReplant(){return incompatiblePlant(lock);}
    boolean assigned(){return !lock.isEmpty()||planted();}
    ItemStack intendedPlant(){return lock.isEmpty()?plant():lock();}
    private boolean returnPlantToTray(){
        var returns=new ArrayList<ItemStack>();
        returns.add(plant());
        if(ready()){
            if(!(level instanceof ServerLevel server))return false;
            returns.addAll(rollHarvest(server));
        }
        if(!depositInTray(returns))return false;
        unplant();
        return true;
    }
    public boolean soilOk(){return planted()&&needs(plant()).soils().contains(soilOf(soil()));}
    boolean usesWater(){return planted()&&needs(plant()).water()!=Water.NONE;}
    boolean watered(){return usesWater()&&water.getFluidAmount()>0;}
    public boolean canGrow(){
        if(needsReplant()||!soilOk())return false;
        return needs(plant()).water()!=Water.REQUIRED||water.getFluidAmount()>0;
    }
    /** One line for the screen and the Gardener: what this pot is doing or waiting for. */
    public String status(){
        if(needsReplant())return "Empty the tray to switch to "+lock.getHoverName().getString();
        if(!planted())return lock.isEmpty()?"Plant a seed":"Plant "+lock.getHoverName().getString();
        var n=needs(plant());
        if(!soilOk())return "Needs "+n.soils().stream().map(Soil::label).reduce((a,b)->a+" or "+b).orElse("soil");
        if(n.water()==Water.REQUIRED&&water.getFluidAmount()==0)return "Needs water";
        if(ready())return "Ripe · output tray full";
        return "Growing "+Math.round(progress()*100)+"%"+(watered()?" · watered":"");
    }

    // ---------------- actions ----------------
    public boolean plant(ItemStack s){
        if(planted()||!accepts(s))return false;
        inv.setStackInSlot(SEED,s.copyWithCount(1));growth=0;return true;
    }
    public ItemStack unplant(){var out=inv.getStackInSlot(SEED).copy();inv.setStackInSlot(SEED,ItemStack.EMPTY);growth=0;return out;}
    public boolean setSoil(ItemStack s){
        if(!inv.getStackInSlot(SOIL).isEmpty()||soilOf(s)==null)return false;
        inv.setStackInSlot(SOIL,s.copyWithCount(1));return true;
    }
    public ItemStack takeSoil(){var out=inv.getStackInSlot(SOIL).copy();inv.setStackInSlot(SOIL,ItemStack.EMPTY);return out;}
    /** Pours up to {@code mb} of water in; returns how much fit. */
    public int pour(int mb){int n=water.fill(new FluidStack(Fluids.WATER,mb),IFluidHandler.FluidAction.EXECUTE);if(n>0)changed(true);return n;}
    public int waterRoom(){return WATER_CAPACITY-water.getFluidAmount();}
    /** Bone meal skips a quarter of a crop's growth, or a sixth of a tree's, for a plant that can grow. */
    public boolean boneMeal(){
        if(!canGrow()||ready())return false;
        growth=Math.min(required(),growth+required()/(tree()?6:4));changed(true);return true;
    }
    /** Everything in the output tray, removed. */
    public List<ItemStack> takeOutputs(){
        var out=new ArrayList<ItemStack>();
        for(int i=OUT;i<SLOTS;i++){var s=inv.getStackInSlot(i);if(!s.isEmpty()){out.add(s.copy());inv.setStackInSlot(i,ItemStack.EMPTY);}}
        return out;
    }
    public List<ItemStack> outputs(){
        var out=new ArrayList<ItemStack>();for(int i=OUT;i<SLOTS;i++)if(!inv.getStackInSlot(i).isEmpty())out.add(inv.getStackInSlot(i).copy());return out;
    }
    public boolean hasOutputs(){for(int i=OUT;i<SLOTS;i++)if(!inv.getStackInSlot(i).isEmpty())return true;return false;}

    /** The harvest, rolled but not taken: the pot stays ready until {@link #harvested()} is called. */
    public List<ItemStack> rollHarvest(ServerLevel level){
        if(!ready())return List.of();
        var plant=plant();
        var out=new ArrayList<ItemStack>();
        var block=plantBlock(plant);
        if(tree())rollTree(level,block,out);
        else if(block instanceof CropBlock crop){
            out.addAll(drops(level,crop.getStateForAge(crop.getMaxAge())));
            // The pot keeps its plant: one seed of the harvest is the one that stays planted.
            for(var s:out)if(ItemStack.isSameItem(s,plant)){s.shrink(1);break;}
            out.removeIf(ItemStack::isEmpty);
        }else if(block!=null&&stacking(block)){
            out.add(new ItemStack(plant.getItem(),2)); // two stalks above the one that stays planted
        }else if(block!=null&&fruitOf(block)!=null){
            out.addAll(drops(level,fruitOf(block).defaultBlockState()));
        }else if(block!=null){
            out.addAll(drops(level,ripe(block.defaultBlockState())));
            for(var s:out)if(ItemStack.isSameItem(s,plant)){s.shrink(1);break;} // the one that stays planted
            out.removeIf(ItemStack::isEmpty);
        }
        return out;
    }
    public void harvested(){growth=0;changed(true);}
    /** The grown plant represented by a manual collection, independent of its number of output stacks. */
    BlockState harvestState(){
        var block=plantBlock(plant());
        if(block==null)return Blocks.AIR.defaultBlockState();
        if(tree())return logFor(block).defaultBlockState();
        var fruit=fruitOf(block);
        if(fruit!=null)return fruit.defaultBlockState();
        if(block instanceof BambooSaplingBlock)return Blocks.BAMBOO.defaultBlockState();
        return ripe(block.defaultBlockState());
    }
    /** Harvest into the output tray, all or nothing. */
    public boolean harvestIntoTray(ServerLevel level){
        if(!ready()||!depositInTray(rollHarvest(level)))return false;
        harvested();return true;
    }
    private boolean depositInTray(List<ItemStack> drops){
        var copy=new ItemStackHandler(OUTS);
        for(int i=0;i<OUTS;i++)copy.setStackInSlot(i,inv.getStackInSlot(OUT+i).copy());
        for(var drop:drops){
            if(!ItemHandlerHelper.insertItemStacked(copy,drop.copy(),false).isEmpty())return false;
        }
        for(int i=0;i<OUTS;i++)if(!ItemStack.matches(copy.getStackInSlot(i),inv.getStackInSlot(OUT+i)))inv.setStackInSlot(OUT+i,copy.getStackInSlot(i));
        return true;
    }

    /** The leaves a sapling's tree grows (oak when it cannot tell). */
    public static Block leavesFor(Block sapling){
        var id=BuiltInRegistries.BLOCK.getKey(sapling);
        String base=id.getPath().replace("_sapling","").replace("_propagule","");
        Block leaves=base.contains("azalea")?find("minecraft",base+"_leaves"):find(id.getNamespace(),base+"_leaves");
        return leaves==null?Blocks.OAK_LEAVES:leaves;
    }
    public static Block plantBlockOf(ItemStack plant){return plantBlock(plant);}
    private static Block logFor(Block sapling){
        var id=BuiltInRegistries.BLOCK.getKey(sapling);
        String base=id.getPath().replace("_sapling","").replace("_propagule","");
        Block log=find(id.getNamespace(),base+"_log");
        if(base.contains("azalea"))log=Blocks.OAK_LOG;
        return log==null?Blocks.OAK_LOG:log;
    }
    private void rollTree(ServerLevel level,Block sapling,List<ItemStack> out){
        var leaves=leavesFor(sapling);
        out.add(new ItemStack(logFor(sapling),4+level.random.nextInt(3)));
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

    // ---------------- automation ----------------
    /** What hoppers, chutes and funnels see: soil, seed and bone meal go in; only the output tray comes out. */
    public final IItemHandler automation=new IItemHandler(){
        public int getSlots(){return SLOTS;}
        public ItemStack getStackInSlot(int slot){return inv.getStackInSlot(slot);}
        public ItemStack insertItem(int slot,ItemStack s,boolean simulate){return slot<OUT&&inv.isItemValid(slot,s)?inv.insertItem(slot,s,simulate):s;}
        public ItemStack extractItem(int slot,int amount,boolean simulate){return slot>=OUT?inv.extractItem(slot,amount,simulate):ItemStack.EMPTY;}
        public int getSlotLimit(int slot){return inv.getSlotLimit(slot);}
        public boolean isItemValid(int slot,ItemStack s){return slot<OUT&&inv.isItemValid(slot,s);}
    };
    /** Pipes and buckets: water in, nothing out. */
    public final IFluidHandler waterPort=new IFluidHandler(){
        public int getTanks(){return 1;}
        public FluidStack getFluidInTank(int t){return water.getFluid();}
        public int getTankCapacity(int t){return WATER_CAPACITY;}
        public boolean isFluidValid(int t,FluidStack f){return water.isFluidValid(f);}
        public int fill(FluidStack f,FluidAction a){int n=water.fill(f,a);if(n>0&&a.execute())changed(true);return n;}
        public FluidStack drain(FluidStack f,FluidAction a){return FluidStack.EMPTY;}
        public FluidStack drain(int n,FluidAction a){return FluidStack.EMPTY;}
    };

    public static void tick(Level level,BlockPos pos,BlockState state,GardenPotEntity pot){
        if(level.isClientSide||!pot.planted())return;
        long t=level.getGameTime();
        if(pot.needsReplant()){
            if(t%10==0)pot.returnPlantToTray();
            return;
        }
        if(pot.ready()){
            // A working Gardener in reach harvests it itself (with its tools); otherwise the pot fills its own tray.
            if(!pot.beltMounted()&&t%10==0&&level instanceof ServerLevel sl&&!tended(level,pos))pot.harvestIntoTray(sl);
            return;
        }
        if(!pot.canGrow())return;
        boolean wet=pot.watered();
        pot.growth=Math.min(pot.required(),pot.growth+(wet&&needs(pot.plant()).water()==Water.HELPS?2:1));
        if(t%FEED_TICKS==0&&!pot.inv.getStackInSlot(FERTILIZER).isEmpty()&&pot.boneMeal()){
            pot.inv.extractItem(FERTILIZER,1,false);if(!pot.beltMounted())level.levelEvent(1505,pos,15);
        }
        // Growth only needs a save mark; clients see it every five seconds and when it finishes.
        boolean show=pot.growth%100<2||pot.growth>=pot.required();
        pot.changed(show);
    }
    /** A powered, linked, unpaused Gardener within one block. */
    static boolean tended(Level level,BlockPos pos){
        for(var at:BlockPos.betweenClosed(pos.offset(-1,-1,-1),pos.offset(1,1,1)))
            if(level.isLoaded(at)&&level.getBlockEntity(at) instanceof GardenerGolemEntity g&&g.tending())return true;
        return false;
    }
    BeltDocks docks;
    int dockSlot=-1;
    void bindDock(BeltDocks docks,int slot){this.docks=docks;dockSlot=slot;}
    public boolean beltMounted(){return dockSlot>=0;}
    @Override public void setChanged(){if(docks!=null)docks.changed();else if(!beltMounted())super.setChanged();}
    private void changed(boolean sync){
        setChanged();
        if(!beltMounted()&&sync&&level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider r){
        super.saveAdditional(tag,r);
        tag.put("Pot",inv.serializeNBT(r));
        if(growth>0)tag.putInt("Growth",growth);
        if(!water.isEmpty())tag.putInt("Water",water.getFluidAmount());
        if(!lock.isEmpty())tag.put("Lock",lock.save(r));
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider r){
        super.loadAdditional(tag,r);
        var stacks=new ItemStackHandler(SLOTS);
        if(tag.contains("Pot",10)){var t=tag.getCompound("Pot").copy();t.putInt("Size",SLOTS);stacks.deserializeNBT(r,t);}
        else if(tag.contains("Plant",10)){
            // A pot from before soils: it keeps its plant and gets the soil that plant needs.
            var plant=ItemStack.parseOptional(r,tag.getCompound("Plant"));
            stacks.setStackInSlot(SEED,plant);
            if(!plant.isEmpty())stacks.setStackInSlot(SOIL,starterSoil(needs(plant).soils().iterator().next()));
        }
        lock=ItemStack.parseOptional(r,tag.getCompound("Lock"));
        // Copy without the change hooks: loading must not reset growth or send updates.
        loading=true;
        try{for(int i=0;i<SLOTS;i++)inv.setStackInSlot(i,stacks.getStackInSlot(i));}finally{loading=false;}
        growth=Math.max(0,tag.getInt("Growth"));
        water.setFluid(tag.getInt("Water")>0?new FluidStack(Fluids.WATER,Math.min(WATER_CAPACITY,tag.getInt("Water"))):FluidStack.EMPTY);
    }
    /** A plain block of each soil, for starts and older pots. */
    public static ItemStack starterSoil(Soil soil){
        return new ItemStack(switch(soil){case EARTH->Items.DIRT;case SAND->Items.SAND;case NETHER->Items.SOUL_SAND;case LOG->Items.JUNGLE_LOG;});
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r){return saveWithoutMetadata(r);}
    @Override public Packet<ClientGamePacketListener> getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
