package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** A single saved native piece whose writes are clipped to the generating chunk, including tree canopies.
 * The envelope is derived from the composed pieces before any blocks are generated. */
final class SurveyTerrainPiece extends StructurePiece {
    private final ExplorationSites.Site site;
    private final int west,east,north,south,headroom;
    private final double phase;
    private final int variant;
    private final int reach;
    private final AstraIsland island;
    private final boolean commons,discovery,terraces;

    SurveyTerrainPiece(ExplorationSites.Site site,BoundingBox interior){
        this(site,interior,false);
    }

    SurveyTerrainPiece(ExplorationSites.Site site,BoundingBox interior,boolean commons){
        this(site,extent(site,interior),interior==null?10:Math.max(12,interior.maxY()-site.center().getY()+5),commons);
    }

    private static int[] extent(ExplorationSites.Site site,BoundingBox interior){
        var o=site.center();
        return interior==null?new int[]{0,0,0,0}:new int[]{
            Math.max(0,o.getX()-interior.minX()), Math.max(0,interior.maxX()-o.getX()),
            Math.max(0,o.getZ()-interior.minZ()), Math.max(0,interior.maxZ()-o.getZ())};
    }

    private SurveyTerrainPiece(ExplorationSites.Site site,int[] edges,int headroom,boolean commons){
        super(SurveyStructure.TERRAIN.get(),0,commons?BoundingBox.fromCorners(site.center().offset(-47,-36,-47),
            site.center().offset(47,22,47)):bounds(site,edges,headroom));
        this.commons=commons;
        terraces=commons;
        discovery=isDiscovery(site,edges);
        this.site=site;west=edges[0];east=edges[1];north=edges[2];south=edges[3];this.headroom=headroom;
        phase=((site.seed()>>>21)&1023)*Math.PI/512;
        variant=site.terrain().form().ordinal();
        island=AstraIsland.choose(site);
        reach=island==null?site.terrain().reach(site.size()):island.radius(site);
    }

    private static boolean isDiscovery(ExplorationSites.Site site,int[] edges){
        return site.type()==ExplorationSites.Type.LANDFORM && edges[0]+edges[1]>0 && !SurveyStructure.discovery(site).isEmpty();
    }

    private static BoundingBox bounds(ExplorationSites.Site site,int[] edges,int headroom){
        var o=site.center();
        // Attached cave galleries can run 46 blocks beyond the settlement footprint.
        int naturalReach=site.terrain().reach(site.size());
        int margin=site.type()==ExplorationSites.Type.LANDFORM?(int)Math.ceil((naturalReach+13)/.76)+3:naturalReach+15;
        if(site.environment()==WorldStarts.Kind.STONE)margin=Math.max(52,margin);
        if (AstraIsland.choose(site)!=null) {
            // Landforms have no rectangular reservation. A village also
            // reserves enough space for a pier past its southern shore.
            margin=isDiscovery(site,edges)?25:site.type()==ExplorationSites.Type.LANDFORM?108:38;
            headroom=Math.max(25,headroom);
        }
        return new BoundingBox(o.getX()-edges[0]-margin,o.getY()-36,o.getZ()-edges[2]-margin,
            o.getX()+edges[1]+margin,o.getY()+Math.max(25,headroom+12),o.getZ()+edges[3]+margin);
    }

    SurveyTerrainPiece(CompoundTag tag){
        super(SurveyStructure.TERRAIN.get(),tag);
        site=new ExplorationSites.Site(ExplorationSites.Type.valueOf(tag.getString("Site")), BlockPos.of(tag.getLong("Anchor")),
            tag.getInt("Size"),tag.getLong("ShapeSeed"),WorldStarts.Kind.valueOf(tag.getString("WorldKind")),SurveyTerrainProfile.read(tag,tag.getLong("ShapeSeed")));
        west=tag.getInt("West");east=tag.getInt("East");north=tag.getInt("North");south=tag.getInt("South");headroom=tag.getInt("Headroom");
        phase=((site.seed()>>>21)&1023)*Math.PI/512;
        variant=site.terrain().form().ordinal();
        commons=tag.getBoolean("Landfall");
        terraces=tag.getBoolean("Terraces");
        discovery=tag.getBoolean("Discovery");
        island=tag.contains("AstraIsland")?AstraIsland.read(tag.getString("AstraIsland")):null;
        reach=island==null?site.terrain().reach(site.size()):island.radius(site);
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context,CompoundTag tag){
        site.terrain().write(tag);
        if(discovery)tag.putBoolean("Discovery",true);
        if(commons)tag.putBoolean("Landfall",true);
        if(terraces)tag.putBoolean("Terraces",true);
        if(island!=null)tag.putString("AstraIsland",island.save());
        tag.putString("Site",site.type().name());tag.putString("WorldKind",site.environment().name());tag.putLong("Anchor",site.center().asLong());
        tag.putInt("Size",site.size());tag.putLong("ShapeSeed",site.seed());
        tag.putInt("West",west);tag.putInt("East",east);tag.putInt("North",north);tag.putInt("South",south);tag.putInt("Headroom",headroom);
    }
    ExplorationSites.Site site(){return site;}

    // Signed distance from the guaranteed settlement deck. The rippling edge never cuts into a house or farm.
    private double deckDistance(int x,int z){
        double dx=Math.max(-west-x,x-east),dz=Math.max(-north-z,z-south);
        return Math.hypot(Math.max(dx,0),Math.max(dz,0))+Math.min(0,Math.max(dx,dz));
    }

    /** Positive inside the shoreline. Three shapes have an elongated ridge, a crescent bay, or a shelf of rock fingers. */
    private double shoreline(int x,int z,double deck){
        if(discovery)return 12+site.size()*3+2*Math.sin(x*.24+phase)+2*Math.cos(z*.3-phase)-deck;
        if(commons)return 8+1.5*Math.sin(x*.27+phase)+Math.sin(z*.37)-deck;
        if(island!=null)return island.coast(x,z,variant,phase,reach,deck,site.type()==ExplorationSites.Type.LANDFORM);
        double a=Math.atan2(z,x), edge=reach+4*Math.sin(3*a+phase)+2.7*Math.sin(5*a-phase)+1.8*Math.cos(x*.23+z*.19+phase);
        if(site.type()!=ExplorationSites.Type.LANDFORM) return edge-deck;
        double longitudinal=(variant==0?x:z)*.76, lateral=(variant==0?z:x)*1.15;
        double distance=Math.hypot(longitudinal,lateral);
        double coast=edge-distance;
        if(variant==1)coast=Math.min(coast,Math.hypot(x-reach*.85,z-reach*.35)-reach*.46);
        if(variant==2)coast+=4*Math.cos((x-z)*.18+phase);
        return coast;
    }

    private int landHeight(int x,int z,double inward,double deck){
        boolean ocean=site.environment()==WorldStarts.Kind.OCEAN;
        if(discovery)return deck<=3?0:island.height(x,z,inward,deck,phase,false,ocean);
        if(commons)return ocean && deck>3 ? -Math.max(0,(int)Math.ceil((4-inward)*.6)) : 0;
        if(island!=null)return island.height(x,z,inward,deck,phase,site.type()==ExplorationSites.Type.LANDFORM,ocean);
        if(site.type()!=ExplorationSites.Type.LANDFORM && deck <=5) return 0;
        double rise=.8 + .65*Math.sin(x*.13+phase)+.6*Math.cos(z*.17-phase);
        int base=(int)Math.floor(Math.min(1,inward/11)*rise*3);
        if(site.type()!=ExplorationSites.Type.LANDFORM) base=(int)Math.round(base*Math.min(1,(deck-5)/8));
        if(ocean)base-=Math.max(0,(int)Math.ceil((7-inward)*.65));
        return base;
    }

    // Main grotto, two offset chambers and two meandering passages that leave the central chamber through rock arches.
    // All heights are measured from the common walkable floor; the passages meet both chambers at that elevation.
    private int vault(int x,int z,double deck){
        double inward=shoreline(x,z,deck);
        int clearance=site.type()==ExplorationSites.Type.LANDFORM?8+site.size()*2:headroom;
        double dome=inward<0?0:Math.min(1,(inward+1)/10)*clearance;
        if(inward>4)dome+=2+2*Math.sin(x*.105+phase)*Math.cos(z*.13);
        double mirror=(site.seed()&8)==0?1:-1;
        for(int side=-1;side<=1;side+=2){
            int edge=side<0?west:east;
            double lane=x*side-edge;
            if(lane<3 || lane>50)continue;
            double axis=mirror*side*(8+6*Math.sin(lane*.095+phase));
            double offset=Math.abs(z-axis);
            double bore=4.6-offset+(1.1*Math.sin(lane*.23));
            double room=1-Math.pow((lane-35)/12,2)-Math.pow((z-axis)/9,2);
            dome=Math.max(dome,Math.max(bore>0&&lane<=36?3+bore*.55:0,room>0?2+7*Math.sqrt(room):0));
        }
        return (int)Math.floor(dome);
    }

    boolean hasTerraces() { return terraces; }

    // Commission work also happens in lofts, cellars and on the pier. Use the saved
    // island footprint independently of the stricter discovery height test.
    boolean villageLand(BlockPos pos) {
        if (site.type()!=ExplorationSites.Type.VILLAGE || !boundingBox.isInside(pos)
                || (site.environment()!=WorldStarts.Kind.SKY && site.environment()!=WorldStarts.Kind.OCEAN)) return false;
        int x=pos.getX()-site.center().getX(), z=pos.getZ()-site.center().getZ();
        return shoreline(x,z,deckDistance(x,z))>=0 || (commons && site.environment()==WorldStarts.Kind.OCEAN
            && x>=-46 && x<=-34 && z>=8 && z<=11);
    }

    boolean containsVisitor(BlockPos pos){
        int x=pos.getX()-site.center().getX(),y=pos.getY()-site.center().getY(),z=pos.getZ()-site.center().getZ();
        double deck=deckDistance(x,z);
        if(site.environment()==WorldStarts.Kind.STONE){int roof=vault(x,z,deck);return roof>1&&y>=-1&&y<=roof+2;}
        double inside=shoreline(x,z,deck);
        return inside>=0&&Math.abs(y-landHeight(x,z,inside,deck))<=12;
    }

    @Override public void postProcess(WorldGenLevel level,StructureManager structures,ChunkGenerator generator,RandomSource random,
            BoundingBox clip,ChunkPos chunk,BlockPos pivot){
        var o=site.center();
        var at=new BlockPos.MutableBlockPos();
        boolean cave=site.environment()==WorldStarts.Kind.STONE;
        for(int x=Math.max(clip.minX(),boundingBox.minX());x<=Math.min(clip.maxX(),boundingBox.maxX());x++){
            for(int z=Math.max(clip.minZ(),boundingBox.minZ());z<=Math.min(clip.maxZ(),boundingBox.maxZ());z++){
                int dx=x-o.getX(), dz=z-o.getZ();
                double deck=deckDistance(dx,dz);
                long bits=net.minecraft.util.Mth.getSeed(dx,(int)site.seed(),dz) ^ site.seed();
                boolean build=(discovery||site.type()!=ExplorationSites.Type.LANDFORM)&&deck<=3;
                if(cave){
                    int height=vault(dx,dz,deck);
                    if(height<2)continue;
                    int floor=o.getY();
                    for(int y=1;y<=height;y++)set(level,at,x,floor+y,z,Blocks.CAVE_AIR.defaultBlockState());
                    var ground=build?Blocks.GRASS_BLOCK:((bits&15)==0?Blocks.MOSSY_COBBLESTONE:((bits&3)==0?Blocks.TUFF:Blocks.MOSS_BLOCK));
                    set(level,at,x,floor,z,ground.defaultBlockState());
                    // A repeatable mineral seam in the cavern crown provides real block light around every village.
                    if(Math.floorMod(x,8)==2 && Math.floorMod(z,8)==2)
                        set(level,at,x,floor+height+1,z,(variant==2?Blocks.SHROOMLIGHT:Blocks.GLOWSTONE).defaultBlockState());
                    if(!build && height>=4 && (bits&63)==7)set(level,at,x,floor+1,z,Blocks.RED_MUSHROOM.defaultBlockState());
                    continue;
                }
                double inward=shoreline(dx,dz,deck);
                if(inward<0)continue;
                int top=o.getY()+landHeight(dx,dz,inward,deck);
                boolean ocean=site.environment()==WorldStarts.Kind.OCEAN;
                int thickness=Math.clamp(2+(int)(inward*.60+Math.min(5,inward*.3)*Math.sin(dx*.12+phase)*Math.cos(dz*.16)),2,34);
                if(island!=null) {
                    int rise=top-o.getY();
                    int ribs=(int)(5*Math.sin(dx*.14+phase)*Math.cos(dz*.17));
                    thickness=Math.clamp(rise+7+(int)(inward*.68)+ribs,4,rise+36);
                }
                boolean beach=ocean&&top<=64&&(!commons||inward<6);
                for(int d=0;d<thickness;d++){
                    Block block;
                    if(d==0)block=beach?Blocks.SAND:Blocks.GRASS_BLOCK;
                    else if(beach && d<=2)block=Blocks.SANDSTONE;
                    else if(d<=2&&inward>2)block=Blocks.DIRT;
                    else if(island!=null && (d<4 || Math.floorMod(d+(int)(3*Math.sin(.13*dx+.09*dz)),11)<3))block=island.rock();
                    else if((d+((int)(3*Math.sin(dx*.20+phase)+1.8*Math.cos(dz*.11))))%9==0)block=variant==2?Blocks.CALCITE:Blocks.ANDESITE;
                    else block=variant==1&&d>9?Blocks.TUFF:Blocks.STONE;
                    set(level,at,x,top-d,z,block.defaultBlockState());
                }
                if(!build&&!beach&&inward>3&&(bits&15)==1)
                    set(level,at,x,top+1,z,((bits&128)==0?Blocks.SHORT_GRASS:island!=null?island.bloom():variant==2?Blocks.AZURE_BLUET:Blocks.POPPY).defaultBlockState());
            }
        }
        if(!cave){
            if(commons){
                if(site.environment()==WorldStarts.Kind.SKY)guardDeck(level,clip);
                return;
            }
            grove(level,clip);
            if(discovery){
                if(site.environment()==WorldStarts.Kind.OCEAN)landing(level,clip);
                return;
            }
            if(island!=null)landmark(level,clip);
            if(site.type()!=ExplorationSites.Type.LANDFORM){
                if(site.environment()==WorldStarts.Kind.SKY) guardDeck(level,clip);
                else landing(level,clip);
            }
        }
    }

    private void landmark(WorldGenLevel level,BoundingBox clip){
        var o=site.center();
        boolean open=site.type()==ExplorationSites.Type.LANDFORM;
        int z=open?0:south+7;
        int x=open?0:8;
        if(!clip.intersects(o.getX()+x-3,o.getZ()+z-1,o.getX()+x+3,o.getZ()+z+1))return;
        int y=0;
        for(int a=-3;a<=3;a++){
            double deck=deckDistance(x+a,z);
            y=Math.max(y,landHeight(x+a,z,shoreline(x+a,z,deck),deck));
        }
        var center=o.offset(x,y,z);
        boolean arch=island.marker().equals("arch");
        for(int a=-3;a<=3;a++){
            double deck=deckDistance(x+a,z);
            int foot=landHeight(x+a,z,shoreline(x+a,z,deck),deck)-y;
            int rise=arch?(Math.abs(a)==3?6:0):Math.max(0,3-Math.abs(a));
            for(int h=foot;h<=rise;h++){
                var pos=center.offset(a,h,0);
                if(clip.isInside(pos))level.setBlock(pos,island.rock().defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            if(arch){
                var pos=center.offset(a,7-Math.abs(a)/2,0);
                if(clip.isInside(pos))level.setBlock(pos,Blocks.STONE_BRICKS.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
        }
        int top=arch?8:island.marker().equals("lantern")?8:4;
        for(int h=arch?8:4;h<=top;h++){
            var pos=center.above(h);
            var block=h==top?Blocks.LANTERN:h==top-1?Blocks.OCHRE_FROGLIGHT:Blocks.STONE_BRICKS;
            if(clip.isInside(pos))level.setBlock(pos,block.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
    }

    private void guardDeck(WorldGenLevel level,BoundingBox clip){
        // Put the rail on the supported plateau, away from entrances and the village jigsaw's own roads.
        var o=site.center();
        int x0=-west-3,x1=east+3,z0=-north-3,z1=south+3;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++){
            if(x!=x0&&x!=x1&&z!=z0&&z!=z1)continue;
            var p=o.offset(x,1,z);
            if(!clip.isInside(p))continue;
            boolean end=z==z0||z==z1;
            var rail=Blocks.SPRUCE_FENCE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CrossCollisionBlock.NORTH,!end&&z>z0||z==z1&&(x==x0||x==x1))
                .setValue(net.minecraft.world.level.block.CrossCollisionBlock.SOUTH,!end&&z<z1||z==z0&&(x==x0||x==x1))
                .setValue(net.minecraft.world.level.block.CrossCollisionBlock.WEST,end&&x>x0)
                .setValue(net.minecraft.world.level.block.CrossCollisionBlock.EAST,end&&x<x1);
            if(end&&x==0)rail=Blocks.SPRUCE_FENCE_GATE.defaultBlockState();
            level.setBlock(p,rail,Block.UPDATE_CLIENTS);
        }
    }

    private void landing(WorldGenLevel level,BoundingBox clip){
        // A mooring projects past the waterline; two short pilings touch the submerged shelf.
        var o=site.center();
        int tip=south;
        while(tip<south+45 && shoreline(0,tip,deckDistance(0,tip))>0)tip++;
        for(int z=south+2;z<=tip+4;z++)for(int x=-1;x<=1;x++){
            var p=o.offset(x,0,z);
            if(!clip.isInside(p))continue;
            level.setBlock(p,Blocks.SPRUCE_PLANKS.defaultBlockState(),Block.UPDATE_CLIENTS);
            level.setBlock(p.above(),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            level.setBlock(p.above(2),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            if(Math.abs(x)==1&&(z==tip+4||z==tip)){
                for(int dy=-4;dy<=1;dy++)level.setBlock(p.above(dy),Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),Block.UPDATE_CLIENTS);
                if(z==tip+4)level.setBlock(p.above(2),Blocks.LANTERN.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void set(WorldGenLevel level,BlockPos.MutableBlockPos pos,int x,int y,int z,BlockState state){
        level.setBlock(pos.set(x,y,z),state,Block.UPDATE_CLIENTS);
    }

    /** Trees are site-local coordinates, evaluated identically in every overlapping chunk. */
    private void grove(WorldGenLevel level,BoundingBox clip){
        var rng=RandomSource.create(site.seed()^0x5EEDEDEL);
        var o=site.center();
        boolean birch=variant==1;
        var leaves=(island!=null?island.leaves():birch?Blocks.BIRCH_LEAVES:Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
        var log=(island!=null?island.log():birch?Blocks.BIRCH_LOG:Blocks.OAK_LOG).defaultBlockState();
        int w=west+east+reach*2,s=north+south+reach*2;
        for(int i=0;i<(island==null?14+site.size()*8:Math.max(48,w*s/200));i++){
            int x=rng.nextInt(w)-west-reach,z=rng.nextInt(s)-north-reach,h=3+rng.nextInt(3);
            if(island!=null){
                if(Math.abs(x)<6 || (Math.abs(x-8)<=6 && Math.abs(z-south-7)<=4))continue;
                h+=island.trees().equals("spruce")?4:2;
            }
            double deck=deckDistance(x,z),land=shoreline(x,z,deck);
            if(land<8||(discovery||site.type()!=ExplorationSites.Type.LANDFORM)&&deck<=6)continue;
            var trunk=o.offset(x,landHeight(x,z,land,deck),z);
            // Trees on the sea-facing lip have drowned foliage and obstruct boat landings.
            if(site.environment()==WorldStarts.Kind.OCEAN&&trunk.getY()<65)continue;
            if(trunk.getX()+2<clip.minX()||trunk.getX()-2>clip.maxX()||trunk.getZ()+2<clip.minZ()||trunk.getZ()-2>clip.maxZ())continue;
            boolean pine=island!=null&&island.trees().equals("spruce");
            for(int dy=pine?3:h-2;dy<=h+1;dy++){
                int r=dy==h+1?1:pine?Math.min(2,1+(h-dy)%3):2;
                for(int a=-r;a<=r;a++)for(int b=-r;b<=r;b++){
                    if(Math.abs(a)+Math.abs(b)>r+1)continue;
                    var branch=trunk.offset(a,dy,b);
                    if(clip.isInside(branch)&&level.getBlockState(branch).canBeReplaced())level.setBlock(branch,leaves,Block.UPDATE_CLIENTS);
                }
            }
            for(int j=1;j<=h;j++){
                var p=trunk.above(j);
                if(clip.isInside(p))level.setBlock(p,log,Block.UPDATE_CLIENTS);
            }
        }
    }
}
