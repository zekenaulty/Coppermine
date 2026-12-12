package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Copperline start, laid out like a small homestead around the spawn point. Every world type shares the same
 * camp; only the ground differs: a tapered floating island, a sand island in the sea, or a lit hall carved into the
 * stone. Coordinates are relative to the spawn's standing level: y 0 stands on the ground at y -1.
 *
 * <pre>
 *            N   generator house (stone brick, fireproof)
 *   cane farm W  +  E  wheat farm
 *            S   workshop pergola, pots, oak tree
 * </pre>
 */
public final class StartBuilder {
    private StartBuilder(){}
    /** The generator's cobble spot, relative to the spawn: mine it and it refills. */
    public static final BlockPos GEN_SPOT=new BlockPos(-1,0,-7);
    public static final BlockPos BARREL=new BlockPos(1,0,6), TREE_POT=new BlockPos(-3,0,4), CROP_POT=new BlockPos(3,0,4),
            WHEAT_SPRING=new BlockPos(5,0,-4), CANE_SPRING=new BlockPos(-6,0,-4);
    /** In a Copperline Hub world, the gate back to the hub stands here. */
    public static final BlockPos HUB_GATE=new BlockPos(-3,0,-3);
    public static final int RADIUS=11;

    private static ServerLevel l;
    private static BlockPos o;
    private static void set(int x,int y,int z,BlockState s){l.setBlock(o.offset(x,y,z),s,Block.UPDATE_CLIENTS);}
    private static void live(int x,int y,int z,BlockState s){l.setBlockAndUpdate(o.offset(x,y,z),s);} // fluids that must flow
    private static BlockState b(Block block){return block.defaultBlockState();}

    public static BlockPos build(ServerLevel level,BlockPos origin,WorldStarts.Kind kind){
        l=level;o=origin.immutable();
        try{
            ground(kind);
            paths(kind);
            generator();
            wheatFarm();
            caneFarm();
            workshop();
            lanterns();
            tree();
            flowers(kind);
            return o;
        }finally{l=null;o=null;}
    }

    // ---------------- ground ----------------
    private static void ground(WorldStarts.Kind kind){
        var rng=RandomSource.create(6421L);
        switch(kind){
            case SKY->{
                // A floating island: grass over three dirt layers, tapering to a stone keel.
                for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
                    double r=Math.sqrt(x*x+z*z)+rng.nextDouble()*0.8;
                    if(r>RADIUS+0.3)continue;
                    set(x,-1,z,b(Blocks.GRASS_BLOCK));
                    int depth=(int)Math.round((RADIUS-r)*0.85)+2;
                    for(int d=2;d<=depth;d++)set(x,-d,z,b(d<=4?Blocks.DIRT:d<=6?Blocks.STONE:rng.nextInt(4)==0?Blocks.ANDESITE:Blocks.COBBLESTONE));
                }
            }
            case OCEAN->{
                // A sand island rising from the sea floor, with a grassy middle and a beach ring.
                for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
                    double r=Math.sqrt(x*x+z*z)+rng.nextDouble()*0.8;
                    if(r>RADIUS+0.3)continue;
                    for(int y=-1;y>=-(WorldStarts.START_Y-20);y--){
                        var at=o.offset(x,y,z);
                        if(y<-3&&!l.getBlockState(at).is(Blocks.WATER))break;
                        set(x,y,z,b(Blocks.SAND));
                    }
                    if(r<=RADIUS-3){set(x,-1,z,b(Blocks.GRASS_BLOCK));set(x,-2,z,b(Blocks.DIRT));set(x,-3,z,b(Blocks.DIRT));}
                }
            }
            case STONE->{
                // A hall carved into the stone: a grass floor, stone-brick walls, pillars and a lit ceiling.
                int r=RADIUS+1,top=10;
                for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
                    boolean wall=Math.abs(x)==r||Math.abs(z)==r;
                    set(x,-1,z,b(wall?Blocks.STONE_BRICKS:Blocks.GRASS_BLOCK));
                    if(!wall)set(x,-2,z,b(Blocks.DIRT));
                    for(int y=0;y<top;y++)set(x,y,z,wall?b(y%4==3?Blocks.CHISELED_STONE_BRICKS:Blocks.STONE_BRICKS):b(Blocks.AIR));
                    set(x,top,z,b((x%4==0&&z%4==0&&!wall)?Blocks.GLOWSTONE:Blocks.STONE_BRICKS));
                }
                for(int sx:new int[]{-8,8})for(int sz:new int[]{-8,8})for(int y=0;y<top;y++)set(sx,y,sz,b(Blocks.POLISHED_ANDESITE));
            }
        }
    }
    private static void paths(WorldStarts.Kind kind){
        var path=kind==WorldStarts.Kind.STONE?b(Blocks.POLISHED_ANDESITE):b(Blocks.DIRT_PATH);
        for(int i=-6;i<=6;i++){set(i,-1,0,path);set(0,-1,i,path);}
    }

    // ---------------- the generator house (north) ----------------
    /**
     * Lava source, cobble spot, a channel over a one-block hole, water source, in a stone-brick house. The water
     * drops into the hole before it can reach the lava, so it never makes obsidian. Lava is roofed and walled in
     * stone brick, and nothing flammable is within reach, so it can't start fires.
     */
    private static void generator(){
        var brick=b(Blocks.STONE_BRICKS);
        int z=GEN_SPOT.getZ(),x0=GEN_SPOT.getX()-1; // lava at x0
        for(int x=x0-1;x<=x0+4;x++){
            set(x,-1,z,brick);set(x,-2,z,brick);
            set(x,0,z-1,brick);set(x,0,z+1,brick);           // trench walls
            set(x,1,z-1,brick);                              // back wall, two high
            set(x,-1,z-1,brick);set(x,-1,z+1,brick);
        }
        set(x0-1,0,z,brick);set(x0+4,0,z,brick);set(x0-1,1,z,brick);set(x0+4,1,z,brick);
        set(x0+2,-1,z,b(Blocks.AIR));set(x0+2,-2,z,brick);   // the hole under the channel
        set(x0,1,z,b(Blocks.STONE_BRICK_SLAB));               // roof over the lava
        set(x0+3,1,z,b(Blocks.STONE_BRICK_SLAB));             // and over the water
        set(x0+1,0,z,b(Blocks.AIR));set(x0+2,0,z,b(Blocks.AIR));
        live(x0,0,z,b(Blocks.LAVA));
        live(x0+3,0,z,b(Blocks.WATER));
        // A stone-brick wall post with a lantern at the path's north end.
        set(0,0,-6,b(Blocks.STONE_BRICK_WALL));set(0,1,-6,b(Blocks.LANTERN));
    }

    // ---------------- the wheat farm (east) ----------------
    private static void wheatFarm(){
        var rng=RandomSource.create(77L);
        int cx=5,cz=0;
        for(int x=cx-2;x<=cx+2;x++)for(int z=cz-2;z<=cz+2;z++){
            if(x==cx&&z==cz){set(x,-1,z,b(Blocks.WATER));continue;}
            set(x,-1,z,b(Blocks.FARMLAND).setValue(FarmBlock.MOISTURE,7));
            set(x,0,z,b(Blocks.WHEAT).setValue(CropBlock.AGE,rng.nextInt(8)));
        }
        set(cx,0,cz,b(Blocks.LILY_PAD));
        // A fence with a gate facing the spawn path.
        for(int x=cx-3;x<=cx+3;x++)for(int z=cz-3;z<=cz+3;z++){
            if(Math.abs(x-cx)!=3&&Math.abs(z-cz)!=3)continue;
            if(x==cx-3&&z==cz){set(x,0,z,b(Blocks.OAK_FENCE_GATE).setValue(FenceGateBlock.FACING,Direction.WEST));continue;}
            set(x,0,z,b(Blocks.OAK_FENCE));
        }
        set(WHEAT_SPRING.getX(),-1,WHEAT_SPRING.getZ(),b(Blocks.STONE_BRICKS));
        set(WHEAT_SPRING.getX(),0,WHEAT_SPRING.getZ(),b(StartContent.SPRING.get()));
        connectFences();
    }
    // ---------------- the cane farm (west) ----------------
    private static void caneFarm(){
        int cx=-6;
        for(int z=-3;z<=3;z++){
            set(cx,-1,z,b(Blocks.WATER));
            for(int side:new int[]{-1,1}){
                set(cx+side,-1,z,b(Blocks.SAND));set(cx+side,-2,z,b(Blocks.SAND));
                if(z%2==0){set(cx+side,0,z,b(Blocks.SUGAR_CANE));if(z==0)set(cx+side,1,z,b(Blocks.SUGAR_CANE));}
            }
        }
        set(cx,-2,-3,b(Blocks.STONE_BRICKS));
        set(CANE_SPRING.getX(),-1,CANE_SPRING.getZ(),b(Blocks.STONE_BRICKS));
        set(CANE_SPRING.getX(),0,CANE_SPRING.getZ(),b(StartContent.SPRING.get()));
    }

    // ---------------- the workshop (south) ----------------
    private static void workshop(){
        // An oak pergola: plank floor, log posts, a slab roof, and the bench inside.
        for(int x=-2;x<=2;x++)for(int z=5;z<=7;z++){
            set(x,-1,z,b(Blocks.OAK_PLANKS));
            set(x,3,z,b(Blocks.OAK_SLAB).setValue(SlabBlock.TYPE,SlabType.BOTTOM));
        }
        for(int x:new int[]{-2,2})for(int z:new int[]{5,7})for(int y=0;y<3;y++)set(x,y,z,b(Blocks.STRIPPED_OAK_LOG));
        set(-1,0,6,b(Blocks.CRAFTING_TABLE));
        set(0,0,6,b(Blocks.FURNACE).setValue(FurnaceBlock.FACING,Direction.NORTH));
        set(BARREL.getX(),0,BARREL.getZ(),b(Blocks.BARREL).setValue(BarrelBlock.FACING,Direction.UP));
        set(0,2,6,b(Blocks.LANTERN).setValue(LanternBlock.HANGING,true));
        if(l.getBlockEntity(o.offset(BARREL)) instanceof BarrelBlockEntity barrel){
            int slot=0;
            for(var s:List.of(new ItemStack(Items.STONE_PICKAXE),new ItemStack(Items.STONE_AXE),new ItemStack(StartContent.STONE_HAMMER.get()),
                    new ItemStack(Items.STONE_SHOVEL),new ItemStack(Items.STONE_HOE),
                    new ItemStack(GardenContent.CROP_POT_ITEM.get(),8),new ItemStack(GardenContent.TREE_POT_ITEM.get(),8),
                    new ItemStack(Items.OAK_SAPLING,4),new ItemStack(Items.BIRCH_SAPLING,2),new ItemStack(Items.SPRUCE_SAPLING,2),
                    new ItemStack(Items.BREAD,12),new ItemStack(Items.WHEAT_SEEDS,8),new ItemStack(Items.SUGAR_CANE,4),
                    new ItemStack(Items.KELP,2),new ItemStack(Items.BAMBOO),new ItemStack(Items.CACTUS),new ItemStack(Items.SWEET_BERRIES,2),
                    new ItemStack(Items.MELON_SEEDS),new ItemStack(Items.PUMPKIN_SEEDS),new ItemStack(Items.BONE_MEAL,16),
                    new ItemStack(Items.TORCH,16),new ItemStack(Items.BUCKET),new ItemStack(Items.DIRT,8),new ItemStack(Items.SAND,4),new ItemStack(Items.OAK_LOG,8),
                    new ItemStack(StartContent.SPRING_ITEM.get())))barrel.setItem(slot++,s);
        }
        // A tree pot and a crop pot by the workshop, in dirt, watered and already growing.
        set(TREE_POT.getX(),0,TREE_POT.getZ(),b(GardenContent.TREE_POT.get()));
        if(l.getBlockEntity(o.offset(TREE_POT)) instanceof GardenPotEntity tree){tree.setSoil(new ItemStack(Items.DIRT));tree.pour(GardenPotEntity.WATER_CAPACITY);tree.plant(new ItemStack(Items.OAK_SAPLING));}
        set(CROP_POT.getX(),0,CROP_POT.getZ(),b(GardenContent.CROP_POT.get()));
        if(l.getBlockEntity(o.offset(CROP_POT)) instanceof GardenPotEntity crop){crop.setSoil(new ItemStack(Items.DIRT));crop.pour(GardenPotEntity.WATER_CAPACITY);crop.plant(new ItemStack(Items.WHEAT_SEEDS));}
    }

    // ---------------- finishing touches ----------------
    private static void lanterns(){
        for(var p:List.of(new BlockPos(6,0,0),new BlockPos(-6,0,6),new BlockPos(0,0,8),new BlockPos(6,0,6))){
            if(!l.getBlockState(o.offset(p)).isAir())continue;
            set(p.getX(),0,p.getZ(),b(Blocks.OAK_FENCE));set(p.getX(),1,p.getZ(),b(Blocks.LANTERN));
        }
    }
    private static void tree(){
        var at=o.offset(7,0,7);
        set(7,-1,7,b(Blocks.GRASS_BLOCK));
        l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(TreeFeatures.OAK)
            .ifPresent(h->h.value().place(l,l.getChunkSource().getGenerator(),RandomSource.create(9L),at));
    }
    private static void flowers(WorldStarts.Kind kind){
        var rng=RandomSource.create(31L);
        var kinds=List.of(Blocks.POPPY,Blocks.DANDELION,Blocks.CORNFLOWER,Blocks.OXEYE_DAISY,Blocks.ALLIUM);
        for(int i=0;i<18;i++){
            int x=rng.nextInt(2*RADIUS-3)-(RADIUS-2),z=rng.nextInt(RADIUS-3)+3; // south half only: well away from the lava
            var at=o.offset(x,0,z);
            if(l.getBlockState(at).isAir()&&l.getBlockState(at.below()).is(Blocks.GRASS_BLOCK))set(x,0,z,b(kinds.get(rng.nextInt(kinds.size()))));
        }
    }
    private static void connectFences(){
        // Fences placed with UPDATE_CLIENTS don't join up; refresh their shapes once.
        for(int x=1;x<=9;x++)for(int z=-4;z<=4;z++){
            var at=o.offset(x,0,z);var s=l.getBlockState(at);
            if(s.getBlock() instanceof FenceBlock||s.getBlock() instanceof FenceGateBlock)l.setBlock(at,Block.updateFromNeighbourShapes(s,l,at),Block.UPDATE_CLIENTS);
        }
    }
}
