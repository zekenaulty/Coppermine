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
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Copperline start, laid out like a small homestead around the spawn point. Every world type shares the same
 * useful stations: broad sky terraces, a coastal cove, or a small, lantern-lit stone hollow.
 * Coordinates are relative to the spawn's standing level: y 0 stands on the ground at y -1.
 *
 * <pre>
 *            N   Cobbleforge on a stone-brick apron
 *   cane farm W  +  E  wheat farm
 *            S   sheltered workbench, oak tree
 * </pre>
 */
public final class StartBuilder {
    private StartBuilder(){}
    /** The renewable mining face, relative to the spawn. */
    public static final BlockPos GEN_SPOT=new BlockPos(-1,0,-7);
    public static final BlockPos BARREL=new BlockPos(1,0,6),
            WHEAT_SPRING=new BlockPos(5,0,-4), CANE_SPRING=new BlockPos(-6,0,-4);
    /** In a Copperline Hub world, the gate back to the hub stands here. */
    public static final BlockPos HUB_GATE=new BlockPos(-3,0,-3);

    private static ServerLevel l;
    private static BlockPos o;
    private static void set(int x,int y,int z,BlockState s){l.setBlock(o.offset(x,y,z),s,Block.UPDATE_CLIENTS);}
    private static BlockState b(Block block){return block.defaultBlockState();}

    public static BlockPos build(ServerLevel level,BlockPos origin,WorldStarts.Kind kind){
        var spawn=buildPlot(level,origin,kind);
        stock(level,spawn,true);
        return spawn;
    }

    /** A gate stocks its barrel only after the landing has passed its checks. */
    static BlockPos buildPlot(ServerLevel level,BlockPos origin,WorldStarts.Kind kind){
        l=level;o=origin.immutable();
        try{
            ground(kind);
            paths(kind);
            cobbleforge();
            wheatFarm();
            caneFarm();
            workshop(kind);
            tree();
            if(kind==WorldStarts.Kind.STONE)new StoneHollow(l,o).finish();
            else if(kind!=WorldStarts.Kind.WILDS)new IslandHomestead(l,o,kind).finish();
            return o;
        }finally{l=null;o=null;}
    }

    // ---------------- ground ----------------
    private static void ground(WorldStarts.Kind kind){
        switch(kind){
            case SKY,OCEAN->new IslandHomestead(l,o,kind).ground();
            case STONE->new StoneHollow(l,o).carve();
            case WILDS->WildsHomestead.grade(l,o);
        }
    }
    private static void paths(WorldStarts.Kind kind){
        if(kind==WorldStarts.Kind.STONE){new StoneHollow(l,o).paths();return;}
        if(kind==WorldStarts.Kind.WILDS){WildsHomestead.paths(l,o);return;}
        new IslandHomestead(l,o,kind).paths();
    }

    // ---------------- the Cobbleforge (north) ----------------
    private static void cobbleforge(){
        int x=GEN_SPOT.getX(),z=GEN_SPOT.getZ();
        // Flush with the path. Leave all four sides clear for the miner or a drill.
        for(int dx=-2;dx<=2;dx++)for(int dz=-1;dz<=1;dz++)
            set(x+dx,-1,z+dz,b(dx==0||dz==0?Blocks.POLISHED_ANDESITE:Blocks.STONE_BRICKS));
        for(int dx:new int[]{-2,2}){
            set(x+dx,0,z-1,b(Blocks.STONE_BRICK_WALL));
            set(x+dx,1,z-1,b(Blocks.LANTERN));
        }
        set(x,0,z,b(StartContent.COBBLEFORGE.get()));
    }

    // ---------------- the wheat farm (east) ----------------
    private static void wheatFarm(){
        var rng=RandomSource.create(77L);
        int cx=5,cz=0;
        for(int x=cx-2;x<=cx+2;x++)for(int z=cz-2;z<=cz+2;z++){
            if(x==cx&&z==cz){set(x,-1,z,b(Blocks.WATER));continue;}
            set(x,-1,z,b(Blocks.FARMLAND).setValue(FarmBlock.MOISTURE,7));
        }
        set(cx,0,cz,b(Blocks.LILY_PAD));
        // Freshly graded hillside cells can still have their old underground light. Sow after
        // the soil and water are in place without making adjacent crops recheck that stale light.
        for(int x=cx-2;x<=cx+2;x++)for(int z=cz-2;z<=cz+2;z++){
            if(x==cx&&z==cz)continue;
            l.setBlock(o.offset(x,0,z),b(Blocks.WHEAT).setValue(CropBlock.AGE,rng.nextInt(8)),
                    Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        }
        set(WHEAT_SPRING.getX(),-1,WHEAT_SPRING.getZ(),b(Blocks.STONE_BRICKS));
        set(WHEAT_SPRING.getX(),0,WHEAT_SPRING.getZ(),b(StartContent.SPRING.get()));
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
    private static void canopy(WorldStarts.Kind kind){
        boolean stone=kind==WorldStarts.Kind.STONE;
        Block floor=kind==WorldStarts.Kind.OCEAN?Blocks.SMOOTH_SANDSTONE:Blocks.STONE_BRICKS;
        Block roof=kind==WorldStarts.Kind.OCEAN?Blocks.SMOOTH_SANDSTONE_SLAB:
                stone?Blocks.STONE_BRICK_SLAB:Blocks.ANDESITE_SLAB;
        // Each shelter uses its own masonry. Rear-only island piers leave the north note row open.
        for(int x=-2;x<=2;x++)for(int z=5;z<=7;z++){
            set(x,-1,z,b(floor));
            set(x,3,z,b(roof).setValue(SlabBlock.TYPE,SlabType.BOTTOM));
        }
        if(stone){
            for(int x=-2;x<=2;x++)for(int y=0;y<3;y++)set(x,y,7,b(Blocks.STONE_BRICKS));
            for(int x:new int[]{-2,2})for(int y=0;y<3;y++)set(x,y,6,b(Blocks.POLISHED_ANDESITE));
        }else{
            for(int x:new int[]{-2,2})for(int y=0;y<3;y++)set(x,y,7,
                    b(kind==WorldStarts.Kind.OCEAN?Blocks.CUT_SANDSTONE:Blocks.POLISHED_ANDESITE));
        }
    }

    // The Wilds have hostile nights. Enclose the shared bench in the southern end of the graded clearing.
    private static void fort(){
        var slit=b(Blocks.GLASS_PANE).setValue(IronBarsBlock.EAST,true).setValue(IronBarsBlock.WEST,true);
        for(int x=-4;x<=4;x++)for(int z=4;z<=9;z++){
            boolean side=Math.abs(x)==4,end=z==4||z==9,corner=side&&end;
            set(x,-1,z,b(side||end?Blocks.STONE_BRICKS:Blocks.SPRUCE_PLANKS));
            set(x,3,z,b(side||end?Blocks.DEEPSLATE_BRICKS:Blocks.SPRUCE_PLANKS));
            if(!side&&!end)continue;
            boolean window=end&&Math.abs(x)==2||side&&z==6;
            set(x,0,z,b(Blocks.COBBLESTONE));
            set(x,1,z,window?(side?slit.rotate(Rotation.CLOCKWISE_90):slit)
                    :b(corner?Blocks.POLISHED_BASALT:Blocks.STONE_BRICKS));
            set(x,2,z,b(corner?Blocks.POLISHED_BASALT:Blocks.STONE_BRICKS));
            // Raised corner turrets and a low, alternating parapet.
            if(corner||((x+z)&1)==0)set(x,4,z,b(Blocks.STONE_BRICKS));
            if(corner)set(x,5,z,b(Blocks.DEEPSLATE_TILE_SLAB));
        }
        var door=b(Blocks.SPRUCE_DOOR).setValue(DoorBlock.FACING,Direction.NORTH);
        set(0,0,4,door);
        set(0,1,4,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        set(0,2,4,b(Blocks.CHISELED_STONE_BRICKS));
        // A lit hood over the entrance, clear of the wheat and the cane.
        for(int x=-1;x<=1;x++){
            set(x,3,3,b(Blocks.DEEPSLATE_TILE_STAIRS).setValue(StairBlock.FACING,Direction.SOUTH));
            if(x!=0)set(x,2,3,b(Blocks.LANTERN).setValue(LanternBlock.HANGING,true));
        }
        for(int x:new int[]{-3,3}){
            set(x,0,4,b(Blocks.MOSSY_STONE_BRICKS));
            set(x,1,4,b(Blocks.SPRUCE_PLANKS));
            set(x,2,4,b(Blocks.SPRUCE_PLANKS));
            set(x,4,7,b(Blocks.LANTERN));
        }
        var bed=b(Blocks.RED_BED).setValue(BedBlock.FACING,Direction.SOUTH);
        set(-3,0,7,bed.setValue(BedBlock.PART,BedPart.FOOT));
        set(-3,0,8,bed.setValue(BedBlock.PART,BedPart.HEAD));
    }

    private static void workshop(WorldStarts.Kind kind){
        if(kind==WorldStarts.Kind.WILDS)fort();
        else canopy(kind);
        set(-1,0,6,b(ProjectTableContent.BLOCK.get()));
        set(0,0,6,b(Blocks.FURNACE).setValue(FurnaceBlock.FACING,Direction.NORTH));
        set(BARREL.getX(),0,BARREL.getZ(),b(Blocks.BARREL).setValue(BarrelBlock.FACING,Direction.UP));
        set(0,2,6,b(Blocks.LANTERN).setValue(LanternBlock.HANGING,true));
    }

    static boolean stock(ServerLevel level,BlockPos origin,boolean includePair){
        if(level.getBlockEntity(origin.offset(BARREL)) instanceof BarrelBlockEntity barrel && barrel.isEmpty()){
            int slot=0;
            for(var s:List.of(new ItemStack(Items.STONE_PICKAXE),new ItemStack(Items.STONE_AXE),new ItemStack(StartContent.STONE_HAMMER.get()),
                    new ItemStack(Items.STONE_SHOVEL),new ItemStack(Items.STONE_HOE),
                    // No pots: the first wood and wheat come from saplings in the grass and the sown field. Pots wait for clay.
                    new ItemStack(Items.OAK_SAPLING,6),new ItemStack(Items.BIRCH_SAPLING,3),new ItemStack(Items.SPRUCE_SAPLING,3),
                    new ItemStack(Items.BREAD,12),new ItemStack(Items.WHEAT_SEEDS,8),new ItemStack(Items.SUGAR_CANE,4),
                    new ItemStack(Items.KELP,2),new ItemStack(Items.BAMBOO),new ItemStack(Items.CACTUS),new ItemStack(Items.SWEET_BERRIES,2),
                    new ItemStack(Items.MELON_SEEDS),new ItemStack(Items.PUMPKIN_SEEDS),new ItemStack(Items.BONE_MEAL,8),
                    new ItemStack(Items.TORCH,16),new ItemStack(Items.BUCKET),new ItemStack(Items.DIRT,8),new ItemStack(Items.SAND,4),
                    new ItemStack(StartContent.SPRING_ITEM.get()),new ItemStack(ExpeditionContent.SEEDS.get(),2))){
                barrel.setItem(slot++,s);
            }
            if(includePair){
                barrel.setItem(slot++,new ItemStack(CompanionContent.COMPANION.get()));
                barrel.setItem(slot,new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
            }
            return true;
        }
        return false;
    }

    // ---------------- finishing touches ----------------
    private static void tree(){
        var at=o.offset(7,0,7);
        set(7,-1,7,b(Blocks.GRASS_BLOCK));
        l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(TreeFeatures.OAK)
            .ifPresent(h->h.value().place(l,l.getChunkSource().getGenerator(),RandomSource.create(9L),at));
    }
}
