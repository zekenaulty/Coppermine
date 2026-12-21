package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Exercises the blocks actually emitted by the chunk renderer, independently of its room masks. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DungeonGeometryGameTests {
    private record Room(int x, int floor, int z) {}
    private record Foot(int x, int twiceY, int z) {
        long key() { return BlockPos.asLong(x, twiceY, z); }
    }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void purposefulRoomsHaveUsableDoorRoutesAndCompactEmptyCenters(GameTestHelper h) {
        for (long seed : new long[]{0, -198665923, 716492}) {
            var layout = new DungeonLayout(seed);
            var samples = samples(layout);
            h.assertTrue(samples.size() == DungeonLayout.Profile.values().length, "sample set misses a room purpose");
            for (var entry : samples.entrySet()) {
                var room = entry.getValue();
                var volume = render(layout, room, 1, false);
                var start = new Foot(32, (room.floor + 1) * 2, 32);
                h.assertTrue(volume.stands(start), "no usable center in " + entry.getKey());
                var reached = volume.walk(start);
                for (var face : Direction.Plane.HORIZONTAL) {
                    if (!layout.open(room.x, room.floor, room.z, face)) continue;
                    var door = door(face, room.floor + 1);
                    h.assertTrue(reached.contains(door.key()), "blocked player route to " + face + " in " + entry.getKey() + " " + room);
                }
                if (entry.getKey() != DungeonLayout.Profile.HOLD && entry.getKey() != DungeonLayout.Profile.STAIRWELL
                    && entry.getKey() != DungeonLayout.Profile.VAULT) {
                    int floor = 0;
                    for (int x=0; x<64; x++) for (int z=0; z<64; z++)
                        if (volume.stands(new Foot(x, (room.floor + 1) * 2, z))) floor++;
                    var geology = new DungeonCavern(layout, room.x, room.floor, room.z, entry.getKey());
                    if (!geology.ownsRoom() && !geology.hasMouth())
                        h.assertTrue(floor < 900, "enclosed chamber occupies the old hall's empty volume: " + entry.getKey() + " " + floor);
                    for (int x=30; x<=34; x++) for (int z=30; z<=34; z++)
                        h.assertTrue(volume.stands(new Foot(x, (room.floor + 1) * 2, z)), "fittings obstruct the center of " + entry.getKey());
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=120)
    public static void cavernVaultOpensAcrossItsSeamsAndCarriesTheNextDeckAboveIt(GameTestHelper h) {
        var layout = new DungeonLayout(716492);
        var site = new Room(65,64,0);
        h.assertTrue(layout.vault(65,64,0), "lost the first Hold's east vault fixture");
        var volume = render(layout,site,2,false);
        h.assertTrue(Arrays.equals(volume.blocks,render(layout,site,2,true).blocks),
            "carving the vault roof or the viaduct depends on neighbouring chunks");
        var heights = new HashSet<Integer>();
        int high = 0;
        for (int x=5; x<=58; x++) for (int z=5; z<=58; z++) {
            int clear = 0;
            while (clear < 30 && volume.getBlockState(new BlockPos(x,65+clear,z)).isAir()) clear++;
            heights.add(clear);
            if (clear > 20) high++;
        }
        h.assertTrue(heights.size() >= 14 && high > 180,
            "court needs a varied roof rising through the upper deck, heights=" + heights + ", high columns=" + high);
        var start = new Foot(32,162,32);
        var crossing = volume.walk(start);
        for (var face : Direction.Plane.HORIZONTAL) {
            h.assertTrue(crossing.contains(door(face,81).key()), "viaduct misses its " + face + " exit");
            var adjacent = render(layout,new Room(site.x + face.getStepX(),64,site.z + face.getStepZ()),1,false);
            int throat = 0;
            for (int span=8; span<56; span++) {
                int x=face.getStepX() == 0 ? span : face == Direction.WEST ? 0 : 63;
                int z=face.getStepZ() == 0 ? span : face == Direction.NORTH ? 0 : 63;
                int nx=face.getStepX() == 0 ? x : 63-x, nz=face.getStepZ() == 0 ? z : 63-z;
                if (volume.getBlockState(new BlockPos(x,72,z)).isAir()
                    && adjacent.getBlockState(new BlockPos(nx,72,nz)).isAir()) throat++;
            }
            h.assertTrue(throat >= 10, "court narrows to a corridor at the " + face + " seam");
        }
        for (int x=5; x<=58; x++) {
            h.assertTrue(volume.stands(new Foot(x,162,32)), "upper walking surface missing at " + x);
            if (Math.abs(x-32) <= 3) continue;
            for (int z : new int[]{29,35})
                h.assertTrue(!volume.getBlockState(new BlockPos(x,81,z)).isAir(), "open viaduct edge at " + x);
        }
        var legacy = new Volume(64,32);
        for (int floor : new int[]{64,80})
            new DungeonArchitecture(layout,65,floor,0,true).paint(0,0,63,63,legacy::set);
        h.assertTrue(!legacy.getBlockState(new BlockPos(25,78,25)).isAir(), "cut through a pre-existing court roof");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void pavingMeetsEveryRotatedGateAndTurnsAwayFromBlindWalls(GameTestHelper h) {
        var volume = render(new DungeonLayout(716492),new Room(65,64,0),1,false);
        var center = new BlockPos(32,64,32);
        for (var rotation : Rotation.values()) {
            Map<BlockPos,Block> markers = new HashMap<>();
            for (int x=0; x<64; x+=16) for (int z=0; z<64; z+=16) {
                var clip = new BoundingBox(x,64,z,x+15,79,z+15);
                DungeonGenerator.courtMarkers(center,rotation,clip,(pos,block) -> {
                    h.assertTrue(clip.isInside(pos) && markers.put(pos,block) == null,"marker crossed chunk clip");
                    h.assertTrue(volume.stands(new Foot(pos.getX(),130,pos.getZ())), "marker buried under a ledge");
                });
            }
            h.assertTrue(markers.size()==16,"incomplete circuit markers");
            var gate = rotation.rotate(Direction.WEST);
            h.assertTrue(markers.get(center.relative(gate,21)) == Blocks.WAXED_CUT_COPPER
                && markers.get(center.relative(gate,23)) == Blocks.OCHRE_FROGLIGHT, "inward chevron missed the real gate");
            for (var side : Direction.Plane.HORIZONTAL) {
                // Walk from each spoke along the straight paving, then around its chamfered corner.
                for (int step=0; step<=22; step++) {
                    var pos = center.relative(side,22-Math.max(0,step-10)).relative(side.getClockWise(),step);
                    var surface = volume.getBlockState(pos);
                    h.assertTrue(surface.is(Blocks.DEEPSLATE_BRICKS) || surface.is(Blocks.CRACKED_DEEPSLATE_BRICKS),
                        "circuit missing at " + pos);
                    h.assertTrue(volume.stands(new Foot(pos.getX(),130,pos.getZ())), "circuit obstructed at " + pos);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void aWideApproachClosesOutsideTheBridgeRailsBeforeTheDrop(GameTestHelper h) {
        var layout = new DungeonLayout(716492);
        var volume = render(layout,new Room(66,64,-5),2,false);
        var shoulder = new Foot(0,162,36);
        h.assertTrue(volume.stands(shoulder), "lost the broad west entrance outside the south rail");
        // The wide rock shelf funnels foot traffic onto the crossing before the vault opens under it.
        for (var step : volume.walk(shoulder)) {
            var feet = BlockPos.of(step);
            if (feet.getY() != 162) continue;
            for (var face : Direction.Plane.HORIZONTAL) {
                var side = new BlockPos(feet.getX(),80,feet.getZ()).relative(face);
                h.assertTrue(!volume.getBlockState(side).isAir() || !volume.getBlockState(side.above()).isAir(),
                    "unprotected step into the vault at " + side);
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void physicalStairsJoinEveryDeckWithoutBlockingTheGroundPassage(GameTestHelper h) {
        var layout = new DungeonLayout(716492);
        for (int floor=DungeonLayout.LOWEST; floor<DungeonLayout.HIGHEST; floor+=DungeonLayout.DECK) {
            Room room = null;
            for (int x=-4; x<0; x++) for (int z=0; z<4; z++)
                if (layout.stairsUp(x, floor, z)) room = new Room(x, floor, z);
            h.assertTrue(room != null, "no physical stair fixture for deck " + floor);
            var volume = render(layout, room, 2, false);
            if (floor == DungeonLayout.LOWEST || floor == DungeonLayout.HOME_FLOOR)
                h.assertTrue(Arrays.equals(volume.blocks, render(layout, room, 2, true).blocks),
                    "upper-deck carving depends on stair/chunk generation order at " + floor);
            var start = new Foot(32, (floor + 1) * 2, 32);
            var reached = volume.walk(start);
            var upstairs = new Foot(32, (floor + DungeonLayout.DECK + 1) * 2, 32);
            h.assertTrue(reached.contains(upstairs.key()), "stair geometry disconnects decks " + floor + " and " + (floor+16));
            var descended = volume.walk(upstairs);
            h.assertTrue(descended.contains(start.key()), "upper landing has no safe return at deck " + floor);
            for (int level : new int[]{floor, floor + DungeonLayout.DECK}) {
                for (var face : Direction.Plane.HORIZONTAL) {
                    if (layout.open(room.x, level, room.z, face))
                        h.assertTrue(reached.contains(door(face, level + 1).key()), "stair support cuts off " + face + " on deck " + level);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void clippedGenerationKeepsSeamsReservationsAndWorldCaps(GameTestHelper h) {
        var layout = new DungeonLayout(-198665923);
        for (var room : samples(layout).values()) {
            var whole = render(layout, room, 1, false);
            var reversed = render(layout, room, 1, true);
            h.assertTrue(Arrays.equals(whole.blocks, reversed.blocks), "chunk order changed room geometry " + room);
        }
        for (int x=-5; x<=4; x++) for (var face : new Direction[]{Direction.EAST, Direction.SOUTH}) {
            int z=-1, nx=x+face.getStepX(), nz=z+face.getStepZ();
            var one = render(layout, new Room(x, 64, z), 1, false);
            var two = render(layout, new Room(nx, 64, nz), 1, true);
            boolean open = layout.open(x, 64, z, face);
            h.assertTrue(open == layout.open(nx, 64, nz, face.getOpposite()), "inconsistent seam decision");
            for (int width=30; width<=34; width++) for (int y=65; y<=68; y++) {
                int ax=face==Direction.EAST?63:width, az=face==Direction.SOUTH?63:width;
                int bx=face==Direction.EAST?0:width, bz=face==Direction.SOUTH?0:width;
                h.assertTrue(one.getBlockState(new BlockPos(ax,y,az)).isAir()==open
                    && two.getBlockState(new BlockPos(bx,y,bz)).isAir()==open, "door geometry disagrees across a chunk/region seam");
            }
        }
        var first = layout.firstVault(64,0);
        var court = render(layout, new Room(first.getX()/64,64,first.getZ()/64),1,false);
        for (int x=12; x<=52; x++) for (int z=12; z<=52; z++) for (int y=65; y<=77; y++)
            h.assertTrue(court.getBlockState(new BlockPos(x,y,z)).isAir(), "court decoration invades a rotated template at " + x + "," + y + "," + z);
        var hold = render(layout,new Room(64,64,0),1,false);
        for (int x=33; x<=42; x++) for (int z=33; z<=42; z++) for (int y=65; y<=71; y++)
            h.assertTrue(hold.getBlockState(new BlockPos(x,y,z)).isAir(), "Hold construction envelope was occupied");
        var reached = hold.walk(new Foot(37,130,32));
        for (var face : Direction.Plane.HORIZONTAL) if (layout.open(64,64,0,face))
            h.assertTrue(reached.contains(door(face,65).key()), "Hold doorway cannot reach " + face);

        var cap = new Volume(DungeonLayout.HIGHEST,16);
        for (int x=0; x<64; x++) for (int z=0; z<64; z++) cap.set(x,319,z,Blocks.BEDROCK.defaultBlockState());
        new DungeonArchitecture(layout,0,DungeonLayout.HIGHEST,0).paint(0,0,63,63,cap::set);
        for (int x=0; x<64; x++) for (int z=0; z<64; z++)
            h.assertTrue(cap.getBlockState(new BlockPos(x,319,z)).is(Blocks.BEDROCK), "architecture broke the upper world cap");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=40)
    public static void holdsHaveAnEarlyReachableVaultAndBoundedSameDeckBearings(GameTestHelper h) {
        for (long seed : new long[]{0,-198665923,716492,Long.MIN_VALUE,Long.MAX_VALUE}) {
            var layout = new DungeonLayout(seed);
            for (int index : new int[]{0,1,31,32,1024,219999}) {
                var home = DungeonContent.plot(index);
                int hx=Math.floorDiv(home.getX(),64), hz=Math.floorDiv(home.getZ(),64);
                var first = layout.firstVault(hx,hz);
                int vx=Math.floorDiv(first.getX(),64), vz=Math.floorDiv(first.getZ(),64);
                h.assertTrue(layout.vault(vx,64,vz)&&!layout.stairsUp(vx,64,vz)&&!layout.stairsUp(vx,48,vz), "first vault overlaps a flight");
                Set<Long> reachable = new HashSet<>();
                reachable.add(BlockPos.asLong(hx,0,hz));
                for (int step=0; step<2; step++) {
                    var next = new HashSet<>(reachable);
                    for (long key : reachable) {
                        var cell=BlockPos.of(key);
                        for (var face : Direction.Plane.HORIZONTAL) if (layout.open(cell.getX(),64,cell.getZ(),face))
                            next.add(BlockPos.asLong(cell.getX()+face.getStepX(),0,cell.getZ()+face.getStepZ()));
                    }
                    reachable=next;
                }
                h.assertTrue(reachable.contains(BlockPos.asLong(vx,0,vz)), "first vault requires more than two graph edges");
                var bearing = layout.nearestVault(home).orElseThrow();
                h.assertTrue(bearing.getY()==65&&Math.abs(Math.floorDiv(bearing.getX(),64)-hx)<=DungeonLayout.BEARING_RADIUS
                    &&Math.abs(Math.floorDiv(bearing.getZ(),64)-hz)<=DungeonLayout.BEARING_RADIUS, "unbounded or wrong-deck vault bearing");
            }
        }
        h.succeed();
    }

    private static Map<DungeonLayout.Profile,Room> samples(DungeonLayout layout) {
        Map<DungeonLayout.Profile,Room> result = new EnumMap<>(DungeonLayout.Profile.class);
        result.put(DungeonLayout.Profile.HOLD,new Room(64,64,0));
        for (int floor : new int[]{64,80}) for (int x=-6; x<6; x++) for (int z=-6; z<6; z++) {
            var room=new Room(x,floor,z);
            result.putIfAbsent(layout.profile(x,floor,z),room);
        }
        return result;
    }

    private static Volume render(DungeonLayout layout, Room room, int decks, boolean reverse) {
        var volume = new Volume(room.floor,decks*16);
        for (int d=0; d<decks; d++) {
            int floor=room.floor+(reverse?decks-1-d:d)*16;
            var architecture = new DungeonArchitecture(layout,room.x,floor,room.z);
            if (!reverse) architecture.paint(0,0,63,63,volume::set);
            else for (int chunk=15; chunk>=0; chunk--) {
                int x=chunk%4*16,z=chunk/4*16;
                architecture.paint(x,z,x+15,z+15,(u,y,v,state)->{
                    if(u<x||u>x+15||v<z||v>z+15||y<floor||y>=floor+16)
                        throw new AssertionError("Architecture wrote outside its chunk/deck clip");
                    volume.set(u,y,v,state);
                });
            }
        }
        return volume;
    }

    private static Foot door(Direction face,int feet) {
        return new Foot(face==Direction.WEST?0:face==Direction.EAST?63:32,feet*2,
            face==Direction.NORTH?0:face==Direction.SOUTH?63:32);
    }

    /** A solid host volume and real Minecraft collision shapes, with no duplicate architectural masks. */
    private static final class Volume implements BlockGetter {
        private final int bottom,height;
        private final BlockState[] blocks;
        Volume(int bottom,int height) {
            this.bottom=bottom;this.height=height;blocks=new BlockState[64*64*height];
            Arrays.fill(blocks,Blocks.STONE.defaultBlockState());
        }
        void set(int x,int y,int z,BlockState state) { blocks[(y-bottom)*4096+z*64+x]=state; }
        @Override public BlockState getBlockState(BlockPos pos) {
            int x=pos.getX(),y=pos.getY()-bottom,z=pos.getZ();
            return x<0||x>=64||z<0||z>=64||y<0||y>=height?Blocks.STONE.defaultBlockState():blocks[y*4096+z*64+x];
        }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public int getHeight() { return height; }
        @Override public int getMinBuildHeight() { return bottom; }

        boolean stands(Foot foot) {
            double feet=foot.twiceY/2.0;
            if(foot.x<0||foot.x>=64||foot.z<0||foot.z>=64||feet<bottom||feet+1.8>=bottom+height
                ||!clear(foot.x+.5,feet,foot.z+.5))return false;
            for(int y=(int)Math.floor(feet-1.5);y<=Math.floor(feet);y++) {
                var pos=new BlockPos(foot.x,y,foot.z);
                for(var box:getBlockState(pos).getCollisionShape(this,pos).toAabbs())
                    if(Math.abs(y+box.maxY-feet)<1e-6&&box.minX<=.5&&box.maxX>=.5&&box.minZ<=.5&&box.maxZ>=.5)return true;
            }
            return false;
        }

        private boolean clear(double x,double feet,double z) {
            var body=new AABB(x-.3,feet,z-.3,x+.3,feet+1.8,z+.3);
            for(int bx=(int)Math.floor(body.minX);bx<=Math.floor(body.maxX);bx++)
                for(int bz=(int)Math.floor(body.minZ);bz<=Math.floor(body.maxZ);bz++)
                    for(int by=(int)Math.floor(feet)-1;by<=Math.floor(body.maxY);by++) {
                        var pos=new BlockPos(bx,by,bz);var state=getBlockState(pos);
                        if(by>=feet&&!state.getFluidState().isEmpty())return false;
                        for(var box:state.getCollisionShape(this,pos).toAabbs())if(box.move(pos).intersects(body))return false;
                    }
            return true;
        }

        Set<Long> walk(Foot start) {
            Set<Long> reached=new HashSet<>();var queue=new ArrayDeque<Foot>();
            if(!stands(start))return reached;
            reached.add(start.key());queue.add(start);
            while(!queue.isEmpty()) {
                var at=queue.removeFirst();
                for(var face:Direction.Plane.HORIZONTAL)for(int rise:new int[]{0,1,-1,2,-2}) {
                    var next=new Foot(at.x+face.getStepX(),at.twiceY+rise,at.z+face.getStepZ());
                    if(reached.contains(next.key())||!stands(next))continue;
                    if(Math.abs(rise)==2) {
                        var a=BlockPos.containing(at.x,at.twiceY/2.0-.01,at.z);
                        var b=BlockPos.containing(next.x,next.twiceY/2.0-.01,next.z);
                        if(!(getBlockState(a).getBlock() instanceof StairBlock)&&!(getBlockState(b).getBlock() instanceof StairBlock))continue;
                    }
                    if(!clear((at.x+next.x)/2.0+.5,Math.max(at.twiceY,next.twiceY)/2.0,(at.z+next.z)/2.0+.5))continue;
                    reached.add(next.key());queue.add(next);
                }
            }
            return reached;
        }
    }
}
