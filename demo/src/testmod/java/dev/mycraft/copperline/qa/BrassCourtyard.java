package dev.mycraft.copperline.qa;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.items.*;

/** Private workshop fixture. Origin is the NW floor tile. Uses a real stream, gears, captured
 * burner, recipe, mixer, and workbench. Nether capture and raw-material procurement are labelled seeds. */
public final class BrassCourtyard {
    private BrassCourtyard(){}
    public static final int WIDTH=11,DEPTH=10,HEIGHT=7;
    static BlockPos pos(BlockPos o,int x,int y,int z){return o.offset(x,y,z);}
    static void set(ServerLevel l,BlockPos o,int x,int y,int z,BlockState s){l.setBlockAndUpdate(pos(o,x,y,z),s);}
    static void put(ServerLevel l,BlockPos o,int x,int y,int z,Block b){set(l,o,x,y,z,b.defaultBlockState());}
    static Item item(String path){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(path)).orElseThrow();}
    static final String ZINC="create:zinc_ingot",BRASS="create:brass_ingot",TUBE="create:electron_tube",FUNNEL="create:brass_funnel";
    static void check(boolean ok,String msg){if(!ok)throw new IllegalStateException(msg);}
    static void sign(ServerLevel l,BlockPos o,int x,int z,String... lines){
        var p=pos(o,x,1,z);l.setBlockAndUpdate(p,Blocks.BIRCH_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION,8));
        var be=(SignBlockEntity)l.getBlockEntity(p);var txt=new SignText();
        for(int j=0;j<lines.length;j++)txt=txt.setMessage(j,Component.literal(lines[j]));
        be.setText(txt,true);be.setText(txt,false);be.setWaxed(true);be.setChanged();l.sendBlockUpdated(p,be.getBlockState(),be.getBlockState(),Block.UPDATE_CLIENTS);
    }
    static Container cabinet(ServerLevel l,BlockPos o,int z){return (Container)l.getBlockEntity(pos(o,8,1,z));}
    static void gear(ServerLevel l,BlockPos o,int x,int y,int z,boolean large){
        set(l,o,x,y,z,(large?AllBlocks.LARGE_COGWHEEL:AllBlocks.COGWHEEL).getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
    }
    static BasinBlockEntity basin(ServerLevel l,BlockPos o){return (BasinBlockEntity)l.getBlockEntity(pos(o,5,2,6));}
    static int count(IItemHandler h,Item type){int n=0;for(int j=0;j<h.getSlots();j++)if(h.getStackInSlot(j).is(type))n+=h.getStackInSlot(j).getCount();return n;}
    static ItemStack take(IItemHandler h,Item type,int n){for(int j=0;j<h.getSlots();j++)if(h.getStackInSlot(j).is(type)&&h.getStackInSlot(j).getCount()>=n)return h.extractItem(j,n,false);return ItemStack.EMPTY;}
    public static void build(ServerLevel l,BlockPos o){
        for(int x=0;x<WIDTH;x++)for(int z=0;z<DEPTH;z++){
            put(l,o,x,0,z,(x==0||z==0||x==10||z==9)?Blocks.STONE_BRICKS:(x+z)%5==0?Blocks.ANDESITE:Blocks.POLISHED_ANDESITE);
            for(int y=1;y<HEIGHT;y++)put(l,o,x,y,z,Blocks.AIR);
        }
        // A low rear wall leaves the training lanes visible. The north edge remains open to visitors.
        for(int x=0;x<=10;x++){put(l,o,x,1,9,Blocks.STONE_BRICKS);put(l,o,x,2,9,Blocks.STONE_BRICK_SLAB);}
        for(int x:new int[]{0,10}){for(int y=1;y<=4;y++)put(l,o,x,y,9,Blocks.STRIPPED_SPRUCE_LOG);put(l,o,x,5,9,Blocks.LANTERN);}
        // Only the eastern rim of this flat wheel contacts a southward stream. All source water is contained.
        for(int z=1;z<=7;z++){if(z!=4)put(l,o,2,1,z,Blocks.STONE_BRICKS);put(l,o,4,1,z,Blocks.STONE_BRICKS);}
        put(l,o,3,1,0,Blocks.STONE_BRICKS);put(l,o,3,1,8,Blocks.STONE_BRICKS);
        set(l,o,2,1,4,AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP));
        put(l,o,3,1,1,Blocks.WATER);
        gear(l,o,2,2,4,true);gear(l,o,3,2,5,false);gear(l,o,3,3,5,true);gear(l,o,4,3,6,false);gear(l,o,4,4,6,false);
        var fire=pos(o,5,1,6);l.setBlockAndUpdate(fire,AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL,HeatLevel.SMOULDERING));
        set(l,o,5,2,6,AllBlocks.BASIN.getDefaultState());set(l,o,5,4,6,AllBlocks.MECHANICAL_MIXER.getDefaultState());
        var coal=new ItemStack(Items.COAL);
        var lit=BlazeBurnerBlock.tryInsert(l.getBlockState(fire),l,fire,coal,false,true,false);
        check(lit.getResult().consumesAction()&&coal.isEmpty(),"normal coal did not light captured burner");
        for(int z:new int[]{4,7})set(l,o,8,1,z,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.NORTH));
        put(l,o,8,1,6,Blocks.CRAFTING_TABLE);
        var stock=cabinet(l,o,7);
        stock.setItem(0,new ItemStack(item(TUBE),5));stock.setItem(1,new ItemStack(Items.DRIED_KELP,5));
        stock.setItem(2,new ItemStack(Items.COPPER_INGOT,4));stock.setItem(3,new ItemStack(item(ZINC),4));stock.setItem(4,new ItemStack(Items.COAL,4));
        stock.setItem(5,new ItemStack(Items.IRON_NUGGET,2));stock.setItem(6,new ItemStack(Items.WHITE_WOOL));stock.setItem(7,new ItemStack(item("create:empty_blaze_burner")));
        stock.setItem(8,new ItemStack(Items.QUARTZ));stock.setItem(9,new ItemStack(Items.REDSTONE,8));stock.setItem(10,new ItemStack(item("create:sand_paper")));
        stock.setItem(11,new ItemStack(item("create:iron_sheet")));stock.setItem(12,new ItemStack(item("create:raw_zinc")));
        stock.setChanged();
        var in=basin(l,o).getInputInventory();
        check(ItemHandlerHelper.insertItemStacked(in,new ItemStack(Items.COPPER_INGOT),false).isEmpty()
          &&ItemHandlerHelper.insertItemStacked(in,new ItemStack(item(ZINC)),false).isEmpty(),"basin did not take the two assay ingots");
        sign(l,o,1,2,"WATER DRIVE","8 RPM at rim","Double twice","32 at mixer");
        sign(l,o,5,2,"THE FIRST BRASS","1 copper + 1 zinc","in a heated basin","yields 2 brass");
        sign(l,o,6,7,"CAPTURED BLAZE","Bring from Nether","Feed coal here","No blaze cake");
        sign(l,o,8,3,"SAMPLE BARREL","Two funnels and","one spare brass","from first melt");
        sign(l,o,9,7,"REPEAT SUPPLY","Tube / brass /","dried kelp make","two brass funnels");
    }
    public static String inspect(ServerLevel l,BlockPos o){
        var wheel=(WaterWheelBlockEntity)l.getBlockEntity(pos(o,2,1,4));var mix=(KineticBlockEntity)l.getBlockEntity(pos(o,5,4,6));
        var fire=(BlazeBurnerBlockEntity)l.getBlockEntity(pos(o,5,1,6));var b=basin(l,o);var shelf=cabinet(l,o,4);
        return "wheel="+wheel.getGeneratedSpeed()+" RPM, mixer="+mix.getSpeed()+" RPM, heat="+fire.getHeatLevelFromBlock()+", fuelTicks="+fire.getRemainingBurnTime()
          +", basin(inCopper="+count(b.getInputInventory(),Items.COPPER_INGOT)+",inZinc="+count(b.getInputInventory(),item(ZINC))+",outBrass="+count(b.getOutputInventory(),item(BRASS))+"), sample(brass="+shelf.countItem(item(BRASS))+",funnels="+shelf.countItem(item(FUNNEL))+")";
    }
    /** Called during fixture setup only. Pays with actual produced metal, then leaves an unautomated
     * workbench, loaded supply cabinet and empty basin for a visitor to repeat the physical process. */
    public static boolean finish(ServerLevel l,BlockPos o,ServerPlayer p){
        var shelf=cabinet(l,o,4);if(shelf.countItem(item(FUNNEL))==2&&shelf.countItem(item(BRASS))==1)return true;
        var out=basin(l,o).getOutputInventory();if(count(out,item(BRASS))<2)return false;
        var stock=cabinet(l,o,7);
        check(shelf.isEmpty()&&stock.getItem(0).is(item(TUBE))&&stock.getItem(1).is(Items.DRIED_KELP),"unexpected first-batch supplies");
        var batch=take(out,item(BRASS),2);check(batch.getCount()==2,"fixture could not take two actual brass");
        var bench=new CraftingMenu(0,p.getInventory(),ContainerLevelAccess.create(l,pos(o,8,1,6)));
        bench.getSlot(1).set(stock.removeItem(0,1));bench.getSlot(4).set(batch.split(1));bench.getSlot(7).set(stock.removeItem(1,1));
        check(bench.getSlot(0).getItem().is(item(FUNNEL))&&bench.getSlot(0).getItem().getCount()==2,"native funnel result missing");
        bench.clicked(0,0,ClickType.PICKUP,p);
        check(bench.getCarried().is(item(FUNNEL))&&bench.getCarried().getCount()==2&&bench.getSlot(1).getItem().isEmpty()
            &&bench.getSlot(4).getItem().isEmpty()&&bench.getSlot(7).getItem().isEmpty(),"workbench did not pay exactly one recipe");
        shelf.setItem(0,bench.getCarried());bench.setCarried(ItemStack.EMPTY);shelf.setItem(1,batch);shelf.setChanged();stock.setChanged();
        return true;
    }
}
