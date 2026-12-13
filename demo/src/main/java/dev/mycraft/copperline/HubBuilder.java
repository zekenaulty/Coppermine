package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/** The Millwright's Exchange: a walkable, working clockwork campus, with room for a future mobile crew. */
public final class HubBuilder {
    public static final int RADIUS=38;
    public static final BlockPos SKY=new BlockPos(0,-1,-29),STONE=new BlockPos(-29,-1,0),OCEAN=new BlockPos(29,-1,0),SPAWN=new BlockPos(0,0,31);
    public static final BlockPos WHEEL=new BlockPos(-24,1,-20),GAUGE=new BlockPos(-15,6,-19),MILL=new BlockPos(16,0,-19),MILLSTONE=new BlockPos(17,1,-19);
    public static final BlockPos SOLAR_RECEIVER=new BlockPos(19,0,18),COBBLE=new BlockPos(-18,0,19);
    private final ServerLevel level;
    private final BlockPos origin;
    private HubBuilder(ServerLevel level,BlockPos origin){this.level=level;this.origin=origin.immutable();}
    private void set(int x,int y,int z,BlockState state){level.setBlock(origin.offset(x,y,z),state,Block.UPDATE_CLIENTS);}
    private void put(int x,int y,int z,Block block){set(x,y,z,block.defaultBlockState());}
    private void at(BlockPos pos,BlockState state){set(pos.getX(),pos.getY(),pos.getZ(),state);}
    public static BlockPos build(ServerLevel level,BlockPos origin){
        var hub=new HubBuilder(level,origin);
        hub.deck();hub.tower();hub.crown();
        hub.pavilion(-19,-19);hub.pavilion(19,-19);hub.pavilion(-19,19);hub.pavilion(19,19);
        hub.gate(SKY,HubContent.Home.SKY,Blocks.SMOOTH_QUARTZ,Blocks.LIGHT_BLUE_STAINED_GLASS);
        hub.gate(STONE,HubContent.Home.STONE,Blocks.POLISHED_TUFF,Blocks.AMETHYST_BLOCK);
        hub.gate(OCEAN,HubContent.Home.OCEAN,Blocks.PRISMARINE_BRICKS,Blocks.CYAN_STAINED_GLASS);
        hub.waterworks();hub.compactMill();hub.firstWorkshop();hub.skyfire();hub.gardens();
        hub.lectern(0,0,27,Direction.SOUTH);
        hub.crew(ArtisanGolemContent.BLOCK.get(),-3,0,27,Direction.SOUTH,"Ada's apprentice - start with the field manual",DyeColor.ORANGE);
        hub.crew(ProcessGolemContent.PRESS.get(),3,0,27,Direction.SOUTH,"Cogsworth - the next shift starts here",DyeColor.CYAN);
        return origin.offset(SPAWN);
    }
    private void deck(){
        // Rebuild only the public design envelope; homes and the stone start are never part of this builder.
        for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
            double d=Math.hypot(x,z);if(d>RADIUS+.4)continue;
            for(int y=0;y<=40;y++)put(x,y,z,Blocks.AIR);
            boolean path=Math.abs(x)<=2||Math.abs(z)<=2||Math.abs(Math.abs(x)-Math.abs(z))<=1;
            Block top=d>RADIUS-1?Blocks.POLISHED_BLACKSTONE_BRICKS:path?Blocks.SMOOTH_STONE:
                d>27.5&&d<28.5||d>10.5&&d<11.5?Blocks.WAXED_CUT_COPPER:
                ((Math.floorDiv(x,4)+Math.floorDiv(z,4))&1)==0?Blocks.DEEPSLATE_TILES:Blocks.POLISHED_DEEPSLATE;
            put(x,-1,z,top);put(x,-2,z,Blocks.DEEPSLATE_BRICKS);
            if(d>RADIUS-1){put(x,0,z,Blocks.STONE_BRICK_WALL);if((Math.abs(x)+Math.abs(z))%9==0){put(x,1,z,Blocks.POLISHED_BLACKSTONE_BRICK_WALL);put(x,2,z,Blocks.LANTERN);}}
            // A ribbed keel and copper rim remain visible from below and from the outer walks.
            int depth=(Math.abs(x)<=2||Math.abs(z)<=2||Math.abs(Math.abs(x)-Math.abs(z))<=1)?2+(int)((RADIUS-d)/5):2;
            for(int y=3;y<=depth;y++)put(x,-y,z,y==depth?Blocks.WAXED_CUT_COPPER:Blocks.DEEPSLATE_BRICKS);
            if(d>RADIUS-1&&((x+z)&1)==0)put(x,-2,z,Blocks.WAXED_EXPOSED_CUT_COPPER);
            if(path&&((x%7==0&&Math.abs(z)==2)||(z%7==0&&Math.abs(x)==2)))put(x,-1,z,Blocks.SEA_LANTERN);
        }
        for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
            var p=origin.offset(x,0,z);var s=level.getBlockState(p);
            if(s.getBlock() instanceof WallBlock)level.setBlock(p,Block.updateFromNeighbourShapes(s,level,p),Block.UPDATE_CLIENTS);
        }
    }
    private void tower(){
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            put(x,0,z,Math.max(Math.abs(x),Math.abs(z))==4?Blocks.POLISHED_BLACKSTONE_BRICKS:Blocks.WATER);
            put(x,-1,z,Blocks.PRISMARINE_BRICKS);
        }
        put(0,0,0,StartContent.SPRING.get());
        // A real sealed water mill drives a visible vertical axle through the tower.
        set(0,1,0,WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        set(1,1,0,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        for(int y=2;y<=19;y++)set(1,y,0,AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        for(int y:new int[]{5,9,13,17})set(1,y,0,AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        for(int x:new int[]{-3,3})for(int z:new int[]{-3,3}){
            for(int y=1;y<=18;y++)put(x,y,z,y%4==1?Blocks.WAXED_CUT_COPPER:Blocks.POLISHED_BLACKSTONE_BRICKS);
            put(x,19,z,Blocks.SEA_LANTERN);put(x,20,z,Blocks.WAXED_CUT_COPPER);
        }
        for(int y:new int[]{4,8,12,18})for(int v=-4;v<=4;v++)for(int side:new int[]{-1,1}){
            put(v,y,side*4,(v&1)==0?Blocks.WAXED_CUT_COPPER:Blocks.WAXED_EXPOSED_CUT_COPPER);
            put(side*4,y,v,(v&1)==0?Blocks.WAXED_CUT_COPPER:Blocks.WAXED_EXPOSED_CUT_COPPER);
        }
        // Four readable clock faces, ivory hour marks around dark dials, at the top of the open mechanism.
        for(Direction face:Direction.Plane.HORIZONTAL){
            var right=face.getClockWise();
            for(int u=-2;u<=2;u++)for(int v=-2;v<=2;v++){
                var p=new BlockPos(0,15,0).relative(face,4).relative(right,u).above(v);
                at(p,(Math.max(Math.abs(u),Math.abs(v))==2?Blocks.SMOOTH_QUARTZ:Blocks.POLISHED_BLACKSTONE).defaultBlockState());
            }
            for(int v=0;v<=1;v++)at(new BlockPos(0,15+v,0).relative(face,5),Blocks.WAXED_CUT_COPPER.defaultBlockState());
            at(new BlockPos(0,15,0).relative(face,5).relative(right),Blocks.WAXED_CUT_COPPER.defaultBlockState());
        }
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)if(Math.abs(x)+Math.abs(z)<=6){put(x,20,z,Blocks.WAXED_CUT_COPPER);if(Math.max(Math.abs(x),Math.abs(z))<=2)put(x,21,z,Blocks.WAXED_WEATHERED_CUT_COPPER);}
        put(0,22,0,Blocks.SEA_LANTERN);put(0,23,0,Blocks.LIGHTNING_ROD);
        for(int x:new int[]{-7,7})for(int z:new int[]{-7,7}){
            for(int y=0;y<=6;y++)put(x,y,z,y%3==0?Blocks.WAXED_CUT_COPPER:Blocks.POLISHED_BLACKSTONE_BRICK_WALL);
            put(x,7,z,Blocks.SEA_LANTERN);put(x,8,z,Blocks.WAXED_CUT_COPPER);
        }
    }
    private void crown(){
        // A toothed architectural copper halo crowns the real shaftwork; its open spokes frame the sky.
        for(int x=-8;x<=8;x++)for(int y=-8;y<=8;y++){
            double radius=Math.hypot(x,y),angle=Math.atan2(y,x);
            boolean tooth=Math.cos(angle*12)>.25;
            boolean rim=radius>=5&&radius<=(tooth?7.5:6.3);
            boolean spoke=radius<5&&(Math.abs(x)<=.5||Math.abs(y)<=.5||Math.abs(x-y)<=.5);
            if(rim||spoke)put(1+x,29+y,0,radius<5?Blocks.WAXED_EXPOSED_CUT_COPPER:Blocks.WAXED_CUT_COPPER);
            if(rim&&(x==0||y==0))put(1+x,29+y,-1,Blocks.SEA_LANTERN);
        }
        for(int y=20;y<=29;y++)set(1,y,0,AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        set(1,29,0,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        set(1,29,-1,AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        for(int side:new int[]{-1,1}){
            for(int n=0;n<=5;n++){
                put(side*(7+n),7-n/3,7+n,Blocks.WAXED_EXPOSED_CUT_COPPER);
                put(side*(7+n),7-n/3,-7-n,Blocks.WAXED_EXPOSED_CUT_COPPER);
            }
        }
    }
    private void pavilion(int cx,int cz){
        for(int x=-7;x<=7;x++)for(int z=-7;z<=7;z++){
            if(Math.abs(x)==7||Math.abs(z)==7)put(cx+x,5,cz+z,Blocks.WAXED_CUT_COPPER);
            else if(Math.abs(x)==6||Math.abs(z)==6)set(cx+x,5,cz+z,Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
            if(Math.abs(x)==7&&Math.abs(z)==7){for(int y=0;y<5;y++)put(cx+x,y,cz+z,y==0?Blocks.WAXED_CUT_COPPER:Blocks.STRIPPED_DARK_OAK_LOG);put(cx+x,4,cz+z,Blocks.SHROOMLIGHT);}
        }
        // A light, broken roof keeps machines and solar arrays visible and leaves wide patrol aisles.
        for(int n=-5;n<=5;n+=2){put(cx+n,6,cz-7,Blocks.WAXED_CUT_COPPER);put(cx+n,6,cz+7,Blocks.WAXED_CUT_COPPER);}
        for(int x:new int[]{-5,5}){put(cx+x,4,cz-6,Blocks.CHAIN);set(cx+x,3,cz-6,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));}
    }
    private void gate(BlockPos center,HubContent.Home home,Block paving,Block accent){
        for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){
            int edge=Math.max(Math.abs(dx),Math.abs(dz));if(edge==4&&Math.abs(dx)==4&&Math.abs(dz)==4)continue;
            put(center.getX()+dx,-1,center.getZ()+dz,edge==4?Blocks.WAXED_CUT_COPPER:edge==3?paving:accent);
            if(edge<=1)set(center.getX()+dx,-1,center.getZ()+dz,HubContent.gateFor(home).defaultBlockState());
            if(edge==4&&Math.abs(dx)==3&&Math.abs(dz)==4)put(center.getX()+dx,0,center.getZ()+dz,Blocks.LANTERN);
        }
        // Three low destination silhouettes make the floor gates legible from across the exchange.
        int x=center.getX(),z=center.getZ();
        if(home==HubContent.Home.SKY){for(int dx:new int[]{-4,4}){put(x+dx,0,z-3,Blocks.QUARTZ_PILLAR);put(x+dx,1,z-3,Blocks.QUARTZ_PILLAR);put(x+dx,2,z-3,Blocks.SEA_LANTERN);}}
        if(home==HubContent.Home.STONE){for(int dz:new int[]{-4,4}){put(x-3,0,z+dz,Blocks.POLISHED_TUFF);put(x-3,1,z+dz,Blocks.AMETHYST_BLOCK);put(x-3,2,z+dz,Blocks.SMALL_AMETHYST_BUD);}}
        if(home==HubContent.Home.OCEAN){for(int dz:new int[]{-4,4}){put(x+3,0,z+dz,Blocks.PRISMARINE_BRICKS);put(x+3,1,z+dz,Blocks.SEA_LANTERN);}}
    }
    private void flume(BlockPos start,Direction direction,int width,int length){
        var right=direction.getCounterClockWise();
        for(int n=-1;n<=length;n++)for(int w=-1;w<=width;w++){
            var p=start.relative(direction,n).relative(right,w);
            at(p.below(),Blocks.PRISMARINE_BRICKS.defaultBlockState());
            at(p,(n==-1||n==length||w==-1||w==width?Blocks.PRISMARINE_BRICKS:Blocks.AIR).defaultBlockState());
        }
        for(int w=0;w<width;w++)level.setBlockAndUpdate(origin.offset(start.relative(right,w)),Blocks.WATER.defaultBlockState());
    }
    private void waterworks(){
        flume(WHEEL.below().north(3),Direction.SOUTH,4,7);
        for(int i=0;i<4;i++)at(WHEEL.east(i),AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        var gear=WHEEL.east(4);
        for(int i=0;i<5;i++){
            at(gear,AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
            var small=gear.above().relative(i%2==0?Direction.SOUTH:Direction.NORTH);
            at(small,AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));gear=small.east();
        }
        at(GAUGE,AllBlocks.STRESSOMETER.getDefaultState().setValue(BlockStateProperties.FACING,Direction.UP).setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE,true));
        // A viewing stair beside, rather than through, the transmission.
        for(int n=0;n<=5;n++)for(int z=-21;z<=-20;z++){
            int x=-9-n;for(int y=0;y<n;y++)put(x,y,z,Blocks.DEEPSLATE_BRICKS);
            set(x,n,z,Blocks.WAXED_CUT_COPPER_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.WEST));
        }
        for(int x=-16;x<=-14;x++)put(x,5,-21,Blocks.SMOOTH_STONE);
        put(-26,-1,-20,Blocks.WAXED_CUT_COPPER);
        crew(ArtisanGolemContent.BLOCK.get(),-26,0,-20,Direction.EAST,"Rivet - inspect the wheel hub with copper",DyeColor.YELLOW);
        lectern(-20,0,-15,Direction.SOUTH);
    }
    private void compactMill(){
        flume(new BlockPos(14,-1,-19),Direction.EAST,1,6);
        at(MILL,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        at(MILL.east(),AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        at(MILLSTONE,AllBlocks.MILLSTONE.getDefaultState());
        if(level.getBlockEntity(origin.offset(MILLSTONE)) instanceof MillstoneBlockEntity mill)mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE,8));
        put(20,0,-18,Blocks.CRAFTING_TABLE);
        crew(ProcessGolemContent.MIXER.get(),20,0,-17,Direction.NORTH,"Mica - follow cobble through sand and gravel",DyeColor.LIGHT_BLUE);
        lectern(23,0,-15,Direction.SOUTH);
    }
    private void firstWorkshop(){
        for(int x=-21;x<=-15;x++)for(int z=18;z<=21;z++)put(x,0,z,Blocks.STONE_BRICKS);
        // Safely enclosed lava and a falling-water drain, matching the homestead's lesson.
        at(COBBLE,Blocks.COBBLESTONE.defaultBlockState());at(COBBLE.west(),Blocks.LAVA.defaultBlockState());put(-19,1,19,Blocks.STONE_BRICKS);
        at(COBBLE.east(),Blocks.AIR.defaultBlockState());at(COBBLE.east().above(),Blocks.WATER.defaultBlockState());
        for(var p:new BlockPos[]{COBBLE.above(),COBBLE.east(2).above(),COBBLE.east().north().above(),COBBLE.east().south().above()})at(p,Blocks.STONE_BRICKS.defaultBlockState());
        at(COBBLE.east().below(),Blocks.AIR.defaultBlockState());at(COBBLE.south(),Blocks.AIR.defaultBlockState());
        put(-22,0,16,Blocks.CRAFTING_TABLE);put(-19,0,16,Blocks.COMPOSTER);
        set(-17,0,16,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,Direction.SOUTH));
        set(-17,-1,16,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.SOUTH));put(-17,-1,17,Blocks.CHEST);
        crew(ArtisanGolemContent.BLOCK.get(),-22,0,17,Direction.NORTH,"Pip - mesh in hand, cobble offhand",DyeColor.WHITE);
        lectern(-23,0,23,Direction.SOUTH);
    }
    private void skyfire(){
        // A nine-panel thermal demonstration, with a real receiver under the basin and a storage branch.
        for(int x=14;x<=16;x++)for(int z=17;z<=19;z++)put(x,0,z,SolarThermalContent.SOLAR_PANEL.get());
        for(int x=17;x<=18;x++)put(x,0,18,SolarThermalContent.CONDUIT.get());
        at(SOLAR_RECEIVER,SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        put(18,0,19,SolarThermalContent.THERMAL_CELL.get());
        put(19,1,18,AllBlocks.BASIN.get());put(19,3,18,AllBlocks.MECHANICAL_MIXER.get());
        // Sealed water rotation powers the mixer from an accessible rear gearbox.
        set(20,4,20,WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.Z));
        set(20,4,19,AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
        set(20,3,19,AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Y));
        if(level.getBlockEntity(origin.offset(20,4,20)) instanceof CompactWaterMillEntity engine){
            var gearing=new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());
            gearing.set(MillGearing.OUTPUT_RPM.get(),Math.max(8,CompactWaterMillEntity.outputRpm(false)/2));
            engine.applyComponentsFromItemStack(gearing);
        }
        put(22,0,18,Blocks.CRAFTING_TABLE);
        crew(ProcessGolemContent.PRESS.get(),22,0,19,Direction.NORTH,"Ember - nine mirrors, one Kindled receiver",DyeColor.RED);
        lectern(23,0,23,Direction.SOUTH);
    }
    private void gardens(){
        for(int x:new int[]{-11,11})for(int z:new int[]{-11,11}){
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++){
                boolean rim=Math.max(Math.abs(dx),Math.abs(dz))==2;
                put(x+dx,0,z+dz,rim?Blocks.WAXED_CUT_COPPER:Blocks.MOSS_BLOCK);
                if(!rim)put(x+dx,1,z+dz,(dx+dz)%2==0?Blocks.AZALEA:Blocks.FLOWERING_AZALEA);
            }
            for(int y=2;y<=4;y++)put(x,y,z,Blocks.OAK_LOG);
            for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int y=4;y<=5;y++)if(Math.abs(dx)+Math.abs(dz)<4)
                set(x+dx,y,z+dz,Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true));
            put(x,6,z,Blocks.FLOWERING_AZALEA_LEAVES);
        }
        for(int x:new int[]{-29,29})for(int z:new int[]{-13,13}){
            for(int dx=-1;dx<=1;dx++)for(int dz=-3;dz<=3;dz++){
                boolean edge=Math.abs(dx)==1||Math.abs(dz)==3;
                put(x+dx,0,z+dz,edge?Blocks.WAXED_EXPOSED_CUT_COPPER:Blocks.MOSS_BLOCK);
                if(!edge)put(x+dx,1,z+dz,dz%2==0?Blocks.BLUE_ORCHID:Blocks.AZALEA);
            }
        }
        for(int side:new int[]{-1,1})for(int n=5;n<=8;n++){
            for(int other:new int[]{-1,1}){
                put(side*n,-2,other*n,Blocks.PRISMARINE_BRICKS);
                put(side*n,-1,other*n,Blocks.WATER);
                put(side*n,0,other*n,Blocks.LIGHT_BLUE_STAINED_GLASS);
            }
        }
        for(int x:new int[]{-7,7})for(int z:new int[]{-26,26}){put(x,0,z,Blocks.FLOWER_POT);put(x,0,z,Blocks.POTTED_AZALEA);}
    }
    private void lectern(int x,int y,int z,Direction facing){
        set(x,y,z,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,facing).setValue(LecternBlock.HAS_BOOK,true));
        if(level.getBlockEntity(origin.offset(x,y,z)) instanceof LecternBlockEntity be)be.setBook(WorkshopManual.book());
    }
    private void crew(Block block,int x,int y,int z,Direction facing,String name,DyeColor color){
        set(x,y,z,block.defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,facing));
        if(level.getBlockEntity(origin.offset(x,y,z)) instanceof AbstractMechanicalGolemEntity golem){golem.rename(Component.literal(name));golem.repaint(color);}
    }
}
