package dev.zythis.coppermine;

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
    public static final BlockPos DUNGEON_GATE = new BlockPos(8,-1,26);
    public static final BlockPos WILDS_GATE = new BlockPos(-7,-1,15);
    public static final BlockPos ASSAY_TABLE = new BlockPos(-13,1,23);
    public static final BlockPos ASSAY_CRUSHER = new BlockPos(-22,3,23);
    public static final BlockPos SHOWCASE_KILN = new BlockPos(22,2,12);
    private final ServerLevel level;
    private final BlockPos origin;
    private HubBuilder(ServerLevel level,BlockPos origin){this.level=level;this.origin=origin.immutable();}
    private void set(int x,int y,int z,BlockState state){
        var pos=origin.offset(x,y,z);
        level.setBlock(pos,BlockConnections.inPlace(level,pos,state),Block.UPDATE_CLIENTS);
    }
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
        hub.exchangeTree();
        hub.wildsGate();
        hub.production();
        hub.farm();
        hub.dungeonGate();
        hub.lectern(0,0,27,Direction.SOUTH);
        hub.crew(ArtisanGolemContent.BLOCK.get(),-3,0,27,Direction.SOUTH,"Ada's apprentice - start with the field manual",DyeColor.ORANGE);
        hub.crew(ProcessGolemContent.PRESS.get(),3,0,27,Direction.SOUTH,"Cogsworth - the next shift starts here",DyeColor.CYAN);
        return origin.offset(SPAWN);
    }
    private void deck(){
        // Rebuild only the public design envelope; homes and the stone start are never part of this builder.
        for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
            double d=Math.hypot(x,z);if(d>RADIUS+.4)continue;
            for(int y=0;y<=40;y++){
                if (level.getBlockEntity(origin.offset(x,y,z)) instanceof LecternBlockEntity lectern) {
                    lectern.setBook(ItemStack.EMPTY);
                }
                put(x,y,z,Blocks.AIR);
            }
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
        // Two-wide stairs rise behind the drive, clear of all five gear pairs.
        for(int n=0;n<=5;n++)for(int z=-22;z<=-21;z++){
            int x=-9-n;
            for(int y=0;y<n;y++)put(x,y,z,Blocks.DEEPSLATE_BRICKS);
            set(x,n,z,Blocks.WAXED_CUT_COPPER_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.WEST));
        }
        for(int x=-17;x<=-15;x++)for(int z=-22;z<=-21;z++)put(x,5,z,Blocks.SMOOTH_STONE);
        for(int x=-14;x<=-12;x++)for(int z=-22;z<=-21;z++)for(int y=6;y<=7;y++)put(x,y,z,Blocks.AIR);
        for(int z=-22;z<=-21;z++){
            put(-13,5,z,Blocks.AIR);
            put(-12,5,z,Blocks.AIR);
        }
        for (int side : new int[]{-23,-20}) {
            for (int y=6;y<=8;y++) put(-12,y,side,Blocks.WAXED_EXPOSED_CUT_COPPER);
        }
        for (int z=-23;z<=-20;z++) put(-12,8,z,Blocks.WAXED_CUT_COPPER);
        for(int x=-17;x<=-14;x++)put(x,6,-23,Blocks.IRON_BARS);
        put(-17,6,-22,Blocks.LANTERN);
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
    private void exchangeTree() {
        // A single broad oak anchors the south court. Its crown ends before the tower's basin and lamps.
        int centerZ = 13;
        for (int x = -4; x <= 4; x++) for (int z = -3; z <= 3; z++) {
            if (x * x + z * z > 18) continue;
            put(x, -1, centerZ + z, Blocks.ROOTED_DIRT);
            if (x * x + z * z >= 12) put(x, 0, centerZ + z, Blocks.WAXED_WEATHERED_CUT_COPPER);
        }
        for (int y = 0; y <= 7; y++) {
            put(0,y,centerZ,Blocks.DARK_OAK_LOG);
            if (y <= 3) put(1,y,centerZ,Blocks.DARK_OAK_LOG);
        }
        for (int side : new int[]{-1,1}) for (int step = 1; step <= 3; step++) {
            set(side*step, 4+step, centerZ, Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
        }
        for (int x = -5; x <= 5; x++) for (int z = -4; z <= 4; z++) for (int y = 6; y <= 10; y++) {
            if (x*x + z*z*1.35 + (y-8)*(y-8)*3 > 29) continue;
            var at = origin.offset(x,y,centerZ+z);
            if (!level.isEmptyBlock(at)) continue;
            var leaf = (x+z+y)%7==0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES;
            set(x,y,centerZ+z,leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true));
        }
        for (int x : new int[]{-5,5}) for (int z = 8; z <= 19; z++) put(x,-1,z,Blocks.SMOOTH_STONE);
    }

    private void dungeonGate() {
        int x=DUNGEON_GATE.getX(), z=DUNGEON_GATE.getZ();
        for (int dx=-2; dx<=2; dx++) for (int dz=-2; dz<=2; dz++)
            put(x+dx,-1,z+dz,Math.max(Math.abs(dx),Math.abs(dz))==2?Blocks.POLISHED_DEEPSLATE:Blocks.AMETHYST_BLOCK);
        at(DUNGEON_GATE,DungeonContent.GATE.get().defaultBlockState());
        put(x-2,0,z-2,Blocks.SOUL_LANTERN);
        put(x+2,0,z-2,Blocks.SOUL_LANTERN);
    }

    private void wildsGate() {
        int x=WILDS_GATE.getX(), z=WILDS_GATE.getZ();
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            put(x+dx,-1,z+dz,Math.abs(dx)==Math.abs(dz)?Blocks.MOSSY_STONE_BRICKS:Blocks.MOSS_BLOCK);
        }
        at(WILDS_GATE,HubContent.WILDS_GATE.get().defaultBlockState());
        put(x,0,z-1,Blocks.LANTERN);
    }

    /** Updates an existing Exchange without rebuilding its other exhibits or editing a customized court. */
    static boolean addWildsGate(ServerLevel level, BlockPos origin) {
        var at = origin.offset(WILDS_GATE);
        if (level.getBlockState(at).is(HubContent.WILDS_GATE.get())) return false;
        for (int dx=-1; dx<=1; dx++) for (int dz=-1; dz<=1; dz++) {
            var floor = at.offset(dx,0,dz);
            var state = level.getBlockState(floor);
            if (!level.isEmptyBlock(floor.above()) || !(state.is(Blocks.DEEPSLATE_TILES)
                    || state.is(Blocks.POLISHED_DEEPSLATE) || state.is(Blocks.WAXED_CUT_COPPER)
                    || state.is(Blocks.SMOOTH_STONE))) return false;
        }
        new HubBuilder(level,origin).wildsGate();
        return true;
    }

    private void farm() {
        for (int x=9; x<=15; x++) for (int z=7; z<=11; z++) {
            boolean edge=x==9||x==15||z==7||z==11;
            if (edge) {
                put(x,-1,z,Blocks.MUD_BRICKS);
                if (x!=12||z!=11) put(x,0,z,Blocks.WAXED_EXPOSED_CUT_COPPER);
            } else if (x==12&&z==9) {
                put(x,-1,z,Blocks.WATER);
                put(x,-2,z,Blocks.MUD_BRICKS);
            } else {
                set(x,-1,z,Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
                set(x,0,z,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,Math.floorMod(x+z,4)+4));
            }
        }
        put(10,0,12,Blocks.COMPOSTER);
        put(11,0,12,Blocks.CRAFTING_TABLE);
        crew(GardenContent.GARDENER.get(),11,0,13,Direction.NORTH,"Barley - harvest, replant, and compost",DyeColor.GREEN);
        lectern(14,0,12,Direction.SOUTH);
    }

    private void production() {
        int x = ASSAY_CRUSHER.getX(), z = ASSAY_CRUSHER.getZ();
        var crucible = ASSAY_CRUSHER.above(5);
        var column = ASSAY_CRUSHER.above(3);
        var front = Direction.SOUTH;
        at(crucible, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState().setValue(CobbleCrucibleBlock.FACING,front));
        at(crucible.below(),Blocks.HOPPER.defaultBlockState());
        at(column,RefinerContent.MILLING_COLUMN.get().defaultBlockState().setValue(DryRefinerBlock.FACING,front));
        if (level.getBlockEntity(origin.offset(column)) instanceof MillingColumnEntity mill) mill.setOrder(MillingColumnEntity.GRAVEL);
        at(column.below(),AllBlocks.CHUTE.getDefaultState());
        at(ASSAY_CRUSHER.above(),Blocks.HOPPER.defaultBlockState());
        var wheel = AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        at(ASSAY_CRUSHER.west(),wheel);
        at(ASSAY_CRUSHER.east(),wheel);
        drive(ASSAY_CRUSHER.west().south(),Direction.Axis.Z,64,true);
        drive(ASSAY_CRUSHER.east().north(),Direction.Axis.Z,64,false);
        drive(crucible.east(),Direction.Axis.X,64,false);
        drive(column.east(),Direction.Axis.X,64,false);

        at(ASSAY_CRUSHER.below(),Blocks.HOPPER.defaultBlockState());
        at(ASSAY_CRUSHER.below(2),AllBlocks.CHUTE.getDefaultState());
        var start=ASSAY_CRUSHER.below(3);
        var end=ASSAY_TABLE.west().below();
        var pulley=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        at(start,pulley);
        at(end,pulley);
        com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem.createBelts(level,origin.offset(start),origin.offset(end));
        drive(start.south(),Direction.Axis.Z,64,true);
        at(ASSAY_TABLE,ProjectTableContent.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front));
        if (level.getBlockEntity(origin.offset(ASSAY_TABLE)) instanceof ProjectTableEntity table) {
            for (int i=0;i<2;i++) table.installDrawer(true);
            table.setSideMode(MachineItemSides.Face.RIGHT, ProjectTableEntity.PortMode.INPUT);
        }
        at(end.above(),AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
            .setValue(com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,Direction.WEST)
            .setValue(com.simibubi.create.content.logistics.funnel.BeltFunnelBlock.SHAPE,
                com.simibubi.create.content.logistics.funnel.BeltFunnelBlock.Shape.PULLING));
        crew(ArtisanGolemContent.BLOCK.get(),x+9,1,z-1,front,"Gauge - receive your assay here",DyeColor.ORANGE);
        put(x+9,0,z-1,Blocks.DEEPSLATE_BRICKS);
        lectern(x+4,0,z+2,front);

        var kiln=SHOWCASE_KILN;
        at(kiln,IntegrationContent.KILN.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front));
        if (level.getBlockEntity(origin.offset(kiln)) instanceof IntegratedKilnEntity furnace)
            furnace.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        at(kiln.below(),FanModuleContent.THERMAL_EXCHANGER.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING,front));
        if (level.getBlockEntity(origin.offset(kiln.below())) instanceof ThermalExchangeEntity exchanger) {
            exchanger.tank().fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        }
        at(kiln.below(2),Blocks.DEEPSLATE_BRICKS.defaultBlockState());
        drive(kiln.below().east(),Direction.Axis.X,64,false);
        var feed = kiln.above(2);
        at(feed,FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState().setValue(CobbleCrucibleBlock.FACING,front));
        at(feed.below(),Blocks.HOPPER.defaultBlockState());
        drive(feed.east(),Direction.Axis.X,64,false);
    }

    private void drive(BlockPos at, Direction.Axis axis, int rpm, boolean reverse) {
        var generator=WaterMillContent.ADVANCED_COMPACT.get();
        set(at.getX(),at.getY(),at.getZ(),generator.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,axis));
        if (level.getBlockEntity(origin.offset(at)) instanceof CompactWaterMillEntity mill) {
            var gearing=new ItemStack(generator);
            gearing.set(MillGearing.OUTPUT_RPM.get(),rpm);
            gearing.set(MillGearing.REVERSED.get(),reverse);
            mill.applyComponentsFromItemStack(gearing);
        }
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
