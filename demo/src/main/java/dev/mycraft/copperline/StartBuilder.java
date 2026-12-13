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
 * useful stations: broad sky terraces, a coastal cove, or a small, lantern-lit stone hollow.
 * Coordinates are relative to the spawn's standing level: y 0 stands on the ground at y -1.
 *
 * <pre>
 *            N   generator house (stone brick, fireproof)
 *   cane farm W  +  E  wheat farm
 *            S   sheltered workbench, oak tree
 * </pre>
 */
public final class StartBuilder {
    private StartBuilder(){}
    /** The generator's cobble spot, relative to the spawn: mine it and it refills. */
    public static final BlockPos GEN_SPOT=new BlockPos(-1,0,-7);
    public static final BlockPos BARREL=new BlockPos(1,0,6),
            WHEAT_SPRING=new BlockPos(5,0,-4), CANE_SPRING=new BlockPos(-6,0,-4);
    /** In a Copperline Hub world, the gate back to the hub stands here. */
    public static final BlockPos HUB_GATE=new BlockPos(-3,0,-3);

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
    private static void workshop(WorldStarts.Kind kind){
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
        set(-1,0,6,b(ProjectTableContent.BLOCK.get()));
        set(0,0,6,b(Blocks.FURNACE).setValue(FurnaceBlock.FACING,Direction.NORTH));
        set(BARREL.getX(),0,BARREL.getZ(),b(Blocks.BARREL).setValue(BarrelBlock.FACING,Direction.UP));
        set(0,2,6,b(Blocks.LANTERN).setValue(LanternBlock.HANGING,true));
        if(l.getBlockEntity(o.offset(BARREL)) instanceof BarrelBlockEntity barrel){
            int slot=0;
            for(var s:List.of(new ItemStack(Items.STONE_PICKAXE),new ItemStack(Items.STONE_AXE),new ItemStack(StartContent.STONE_HAMMER.get()),
                    new ItemStack(Items.STONE_SHOVEL),new ItemStack(Items.STONE_HOE),
                    // No pots: the first wood and wheat come from saplings in the grass and the sown field. Pots wait for clay.
                    new ItemStack(Items.OAK_SAPLING,6),new ItemStack(Items.BIRCH_SAPLING,3),new ItemStack(Items.SPRUCE_SAPLING,3),
                    new ItemStack(Items.BREAD,12),new ItemStack(Items.WHEAT_SEEDS,8),new ItemStack(Items.SUGAR_CANE,4),
                    new ItemStack(Items.KELP,2),new ItemStack(Items.BAMBOO),new ItemStack(Items.CACTUS),new ItemStack(Items.SWEET_BERRIES,2),
                    new ItemStack(Items.MELON_SEEDS),new ItemStack(Items.PUMPKIN_SEEDS),new ItemStack(Items.BONE_MEAL,8),
                    new ItemStack(Items.TORCH,16),new ItemStack(Items.BUCKET),new ItemStack(Items.DIRT,8),new ItemStack(Items.SAND,4),
                    new ItemStack(StartContent.SPRING_ITEM.get()),new ItemStack(ExpeditionContent.SEEDS.get(),2),
                    new ItemStack(CompanionContent.COMPANION.get()),new ItemStack(ToolmakingContent.OMNI_TOOL.get()))){
                barrel.setItem(slot++,s);
            }
        }
    }

    // ---------------- finishing touches ----------------
    private static void tree(){
        var at=o.offset(7,0,7);
        set(7,-1,7,b(Blocks.GRASS_BLOCK));
        l.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(TreeFeatures.OAK)
            .ifPresent(h->h.value().place(l,l.getChunkSource().getGenerator(),RandomSource.create(9L),at));
    }
    private static void connectFences(){
        // Fences placed with UPDATE_CLIENTS don't join up; refresh their shapes once.
        for(int x=1;x<=9;x++)for(int z=-4;z<=4;z++){
            var at=o.offset(x,0,z);var s=l.getBlockState(at);
            if(s.getBlock() instanceof FenceBlock||s.getBlock() instanceof FenceGateBlock)l.setBlock(at,Block.updateFromNeighbourShapes(s,l,at),Block.UPDATE_CLIENTS);
        }
    }
}
