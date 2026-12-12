package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The hub plaza: a round floating platform with a fountain in the middle and three gate arches facing it:
 * Sky Island to the north, Stone Block to the west, Ocean World to the east. Players arrive on the south side.
 * Coordinates are relative to the plaza centre's standing level.
 */
public final class HubBuilder {
    private HubBuilder(){}
    public static final BlockPos SKY=new BlockPos(0,0,-10),STONE=new BlockPos(-10,0,0),OCEAN=new BlockPos(10,0,0),SPAWN=new BlockPos(0,0,7);
    public static final int RADIUS=12;
    private record Theme(HubContent.Home home,BlockPos at,Block pillar,Block lintel,Block glass,String[] words){}

    private static ServerLevel l;private static BlockPos o;
    private static void set(int x,int y,int z,BlockState s){l.setBlock(o.offset(x,y,z),s,Block.UPDATE_CLIENTS);}
    private static BlockState b(Block block){return block.defaultBlockState();}

    /** Builds the plaza around {@code origin} and returns where players arrive. */
    public static BlockPos build(ServerLevel level,BlockPos origin){
        l=level;o=origin.immutable();
        try{
            floor();fountain();
            for(var t:List.of(
                    new Theme(HubContent.Home.SKY,SKY,Blocks.QUARTZ_PILLAR,Blocks.SMOOTH_QUARTZ,Blocks.LIGHT_BLUE_STAINED_GLASS,new String[]{"Sky Island","floating isles","over the void",""}),
                    new Theme(HubContent.Home.STONE,STONE,Blocks.CHISELED_STONE_BRICKS,Blocks.STONE_BRICKS,Blocks.GRAY_STAINED_GLASS,new String[]{"Stone Block","a lit hall dug","into endless stone",""}),
                    new Theme(HubContent.Home.OCEAN,OCEAN,Blocks.PRISMARINE_BRICKS,Blocks.DARK_PRISMARINE,Blocks.CYAN_STAINED_GLASS,new String[]{"Ocean World","a sand island","in the deep sea",""})))
                arch(t);
            lamps();
            sign(0,0,9,8,new String[]{"Copperline","Choose a gate.","Your team's home","is for keeps."});
            return o.offset(SPAWN);
        }finally{l=null;o=null;}
    }
    private static void floor(){
        for(int x=-RADIUS-1;x<=RADIUS+1;x++)for(int z=-RADIUS-1;z<=RADIUS+1;z++){
            double d=Math.sqrt(x*x+z*z);if(d>RADIUS+0.5)continue;
            Block top=d>RADIUS-0.5?Blocks.STONE_BRICKS:d>=4.5&&d<5.5?Blocks.WAXED_CUT_COPPER:((x+z)&1)==0?Blocks.POLISHED_DEEPSLATE:Blocks.DEEPSLATE_TILES;
            set(x,-1,z,b(top));
            // A tapering keel underneath, so the plaza reads as a floating island rather than a sheet.
            int depth=1+(int)Math.round((RADIUS+0.5-d)*0.9);
            for(int y=2;y<=depth;y++)set(x,-y,z,b(y>depth-2?Blocks.COBBLED_DEEPSLATE:Blocks.DEEPSLATE));
            if(d>RADIUS-0.5)set(x,0,z,b(Blocks.STONE_BRICK_WALL)); // a low rim
        }
        // Gaps in the rim are not needed: every way out is a gate.
        for(int x=-RADIUS;x<=RADIUS;x++)for(int z=-RADIUS;z<=RADIUS;z++){
            var at=o.offset(x,0,z);var s=l.getBlockState(at);
            if(s.getBlock() instanceof WallBlock)l.setBlock(at,Block.updateFromNeighbourShapes(s,l,at),Block.UPDATE_CLIENTS);
        }
    }
    private static void fountain(){
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            if(Math.abs(x)==2||Math.abs(z)==2)set(x,0,z,b(Blocks.STONE_BRICK_SLAB).setValue(SlabBlock.TYPE,SlabType.BOTTOM));
            else{set(x,-2,z,b(Blocks.STONE_BRICKS));set(x,-1,z,b(Blocks.WATER));}
        }
        set(0,-1,0,b(StartContent.SPRING.get()));
        set(0,0,0,b(Blocks.CHISELED_STONE_BRICKS));set(0,1,0,b(Blocks.STONE_BRICK_WALL));set(0,2,0,b(Blocks.LANTERN));
    }
    private static void arch(Theme t){
        var at=t.at();boolean alongX=at.getX()==0; // north gate: the arch runs along x; west/east gates run along z
        for(int s=-2;s<=2;s++){
            int x=at.getX()+(alongX?s:0),z=at.getZ()+(alongX?0:s);
            if(Math.abs(s)==2)for(int y=0;y<=3;y++)set(x,y,z,b(t.pillar()));
            else for(int y=1;y<=3;y++)set(x,y,z,b(t.glass()));
            if(Math.abs(s)==1)set(x,0,z,b(t.glass()));
            set(x,4,z,b(s==0?Blocks.SEA_LANTERN:t.lintel()));
        }
        set(at.getX(),0,at.getZ(),HubContent.gateFor(t.home()).defaultBlockState());
        // A sign at the right-hand pillar's foot, facing the fountain.
        int inX=Integer.signum(-at.getX()),inZ=Integer.signum(-at.getZ());
        int sx=at.getX()+inX+(alongX?2:0),sz=at.getZ()+inZ+(alongX?0:2);
        sign(sx,0,sz,inZ>0?0:inX>0?12:4,t.words());
    }
    private static void lamps(){
        for(int sx:new int[]{-1,1})for(int sz:new int[]{-1,1}){
            int x=sx*8,z=sz*8;set(x,0,z,b(Blocks.STONE_BRICK_WALL));set(x,1,z,b(Blocks.STONE_BRICK_WALL));set(x,2,z,b(Blocks.LANTERN));
        }
    }
    private static void sign(int x,int y,int z,int rotation,String[] lines){
        set(x,y,z,b(Blocks.SPRUCE_SIGN).setValue(StandingSignBlock.ROTATION,rotation));
        if(l.getBlockEntity(o.offset(x,y,z)) instanceof SignBlockEntity sign){
            var text=new SignText();for(int i=0;i<4&&i<lines.length;i++)text=text.setMessage(i,Component.literal(lines[i]));
            sign.setText(text,true);sign.setWaxed(true);sign.setChanged();
        }
    }
}
