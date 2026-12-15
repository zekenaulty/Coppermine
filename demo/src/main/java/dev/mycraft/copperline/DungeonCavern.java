package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;

/** Caverns grow through open doorways and, where the next deck has a simple walk, up around a viaduct.
 * Each deck reconstructs its part of the same rock surface without looking in a neighbouring chunk. */
final class DungeonCavern {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
    private static final BlockState BERRIES = Blocks.CAVE_VINES.defaultBlockState()
        .setValue(BlockStateProperties.BERRIES, true).setValue(BlockStateProperties.AGE_25, 25);
    private static final BlockState EAST_WEST = Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()
        .setValue(WallBlock.WEST_WALL, WallSide.LOW).setValue(WallBlock.EAST_WALL, WallSide.LOW);
    private static final BlockState NORTH_SOUTH = Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState()
        .setValue(WallBlock.NORTH_WALL, WallSide.LOW).setValue(WallBlock.SOUTH_WALL, WallSide.LOW);
    private final DungeonLayout layout;
    private final int roomX, roomZ, deck;
    private final boolean vault, open, tall, bridge, built;
    private final boolean north, south, east, west;
    private final boolean spanNorth, spanSouth, spanWest, spanEast;
    private final int northWidth, southWidth, eastWidth, westWidth;
    private final int district;

    DungeonCavern(DungeonLayout layout, int x, int deck, int z, DungeonLayout.Profile profile) {
        this.layout = layout;
        roomX = x;
        roomZ = z;
        this.deck = deck;
        vault = profile == DungeonLayout.Profile.VAULT;
        built = profile == DungeonLayout.Profile.HOLD || profile == DungeonLayout.Profile.STAIRWELL;
        bridge = !built && !vault && deck > DungeonLayout.LOWEST && layout.vault(x, deck - 16, z);
        open = !bridge && broad(layout, x, deck, z, profile);
        tall = vault && deck < DungeonLayout.HIGHEST && canSpan(layout.profile(x, deck + 16, z));
        district = layout.palette(x, deck, z);
        north = layout.open(x, deck, z, Direction.NORTH);
        south = layout.open(x, deck, z, Direction.SOUTH);
        east = layout.open(x, deck, z, Direction.EAST);
        west = layout.open(x, deck, z, Direction.WEST);
        spanNorth = tall && layout.open(x, deck+16, z, Direction.NORTH);
        spanSouth = tall && layout.open(x, deck+16, z, Direction.SOUTH);
        spanWest = tall && layout.open(x, deck+16, z, Direction.WEST);
        spanEast = tall && layout.open(x, deck+16, z, Direction.EAST);
        northWidth = mouth(north, Direction.NORTH);
        southWidth = mouth(south, Direction.SOUTH);
        eastWidth = mouth(east, Direction.EAST);
        westWidth = mouth(west, Direction.WEST);
    }

    private static boolean canSpan(DungeonLayout.Profile profile) {
        return profile != DungeonLayout.Profile.VAULT && profile != DungeonLayout.Profile.STAIRWELL
            && profile != DungeonLayout.Profile.HOLD;
    }

    private static boolean broad(DungeonLayout layout, int x, int y, int z, DungeonLayout.Profile profile) {
        return switch (profile) {
            case VAULT -> true;
            case JUNCTION -> layout.choice(x,y,z,91,3) != 0;
            case CISTERN, GALLERY -> layout.choice(x,y,z,92,3) == 0;
            default -> false;
        };
    }

    boolean ownsRoom() { return open || bridge; }
    boolean hasMouth() { return northWidth + southWidth + eastWidth + westWidth > 0; }

    // Shared face coordinates keep the two halves of a cavern throat aligned. The original central five
    // blocks stay clear where an old save still has a small doorway on the other side.
    private int mouth(boolean connected, Direction face) {
        if (!connected) return 0;
        int x = roomX + face.getStepX(), z = roomZ + face.getStepZ();
        var other = layout.profile(x, deck, z);
        if (!open && !(broad(layout, x, deck, z, other)
                && (other == DungeonLayout.Profile.VAULT || deck == DungeonLayout.LOWEST || !layout.vault(x,deck-16,z)))) return 0;
        int startX = Math.min(roomX,x), startZ = Math.min(roomZ,z);
        return 9 + layout.choice(startX,deck,startZ,face.getAxis() == Direction.Axis.X ? 93 : 94,7);
    }

    void paint(int minX, int minZ, int maxX, int maxZ, DungeonArchitecture.Sink sink) {
        if (!ownsRoom() && !hasMouth()) return;
        for (int u=minX; u<=maxX; u++) for (int v=minZ; v<=maxZ; v++) {
            int dx = u - 32, dz = v - 32;
            int ax = Math.abs(dx), az = Math.abs(dz);
            int edge = Math.min(Math.min(u,63-u),Math.min(v,63-v));
            int throat = Math.max(Math.max(passage(u,dz,westWidth), passage(63-u,dz,eastWidth)),
                Math.max(passage(v,dx,northWidth), passage(63-v,dx,southWidth)));
            if (!ownsRoom() && throat <= 0) continue;
            int wx = roomX * 64 + u, wz = roomZ * 64 + v;
            int base = bridge ? deck - 16 : deck;
            double swell = noise(wx,wz,base,11,95);
            double strata = noise(wx,wz,base,5,96);
            int fleck = layout.choice(wx,base,wz,97,100);
            double rough = strata * 2.7 + (fleck - 50) * .024;
            int radius = Math.max(ax, az);
            boolean court = vault && radius <= 20;
            boolean annex = vault && u >= 6 && u <= 16 && v >= 6 && v <= 16;
            int road = distanceToWalk(dx,dz);
            if (throat > 0 && road > 2) throat = Math.clamp(throat + (int)rough, 2, 14);
            int height = throat;
            int ledge = 0;
            if (open) {
                // Broad lobes break the outline. The finer field cuts back shelves on the same flank.
                double span = vault ? 29 : 21;
                double radial = Math.sqrt(dx*dx + dz*dz);
                double depth = span - radial + 5.5*swell + rough;
                depth = Math.min(depth, edge - 1.8 + strata * 1.4);
                if (vault) depth = Math.max(depth, 25 - radius + 1.8*swell + .55*rough);
                if (depth > 0 && edge > 0) {
                    int dome = (int)(4 + depth * 1.55 + rough);
                    height = Math.max(height, Math.min(dome, (int)(12.2 + 2.1*swell + rough)));
                    ledge = (int)Math.max(0, 5.4 - depth + strata * 2);
                }
                if (vault && radius <= 23) height = Math.max(height, 6);
                if (annex) height = Math.max(height, 9);
                if (court) height = Math.max(height, DungeonArchitecture.COURT_HEADROOM);
                if (road <= 2) height = Math.max(height, 6);
            }
            // The upper room is a gallery suspended across the vault. Don't let the deck seam flatten the roof.
            if (tall || bridge) {
                int dome = crown(dx,dz,swell,rough,edge);
                if (bridge) {
                    height = Math.max(height, dome - 16);
                    if (road <= 3) height = Math.max(height, 6);
                    upper(sink,u,v,height,dome,road,dx,dz,strata,fleck);
                    continue;
                }
                height = Math.max(height,dome);
            }
            if (height <= 0) continue;
            int cap = Math.min(tall ? 29 : 14, height);
            if (road <= 3 || annex || vault && radius <= 23) ledge = 0;
            if (throat > 0 && road > 3) ledge = Math.min(ledge, Math.max(0, 5 - throat));
            if (!court && !annex && road > 3 && (!vault || radius > 23) && strata > .25)
                ledge = Math.max(ledge, (int)(strata * 3.5 + swell));
            paintFloor(sink,u,v,cap,road,ledge,edge,annex,court,strata,fleck);
        }
    }

    private int passage(int depth, int offset, int width) {
        // End each shoulder in solid rock before the dome below can reach this deck (depth 11).
        int length = built || bridge ? 10 : 24;
        if (width == 0 || depth >= length || Math.abs(offset) > 18) return 0;
        double taper = open ? 0 : (double)depth / length;
        double half = width - (width - 2) * taper;
        double arch = half - Math.abs(offset);
        if (arch < 0) return 0;
        return Math.clamp((int)(3 + 1.45 * arch + (1 - taper) * 1.5), Math.abs(offset) <= 2 ? 6 : 3, 13);
    }

    private int distanceToWalk(int dx,int dz) {
        int spoke = distanceToWalk(dx,dz,north,south,west,east);
        if (!vault) return spoke;
        // A road to the centre would dead-end against three of the four possible facades.
        // The loop meets all four rotated thresholds. Chamfer the bends inside the NW annex.
        int radius = Math.max(Math.abs(dx),Math.abs(dz));
        int circuit = Math.max(radius, Math.abs(dx) + Math.abs(dz) - 10);
        return Math.min(Math.abs(circuit - 22), Math.max(spoke, 22 - radius));
    }

    private static int distanceToWalk(int dx,int dz,boolean north,boolean south,boolean west,boolean east) {
        int distance = Math.max(Math.abs(dx),Math.abs(dz));
        if (dx < 0 ? west : east) distance = Math.min(distance,Math.abs(dz));
        if (dz < 0 ? north : south) distance = Math.min(distance,Math.abs(dx));
        return distance;
    }

    private static int crown(int x,int z,double swell,double rough,int edge) {
        double r = Math.sqrt((x + 3*swell)*(x + 3*swell) + z*z*.89);
        double high = 27 - r*r / 35.0 + 4.7*swell + rough;
        return Math.clamp((int)Math.min(high, edge * 1.45),0,29);
    }

    private void upper(DungeonArchitecture.Sink sink, int u, int v, int height, int dome, int road,
                       int dx, int dz, double strata, int fleck) {
        boolean span = road <= 3;
        int reach = Math.max(Math.abs(dx),Math.abs(dz));
        boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
        boolean pier = road == 3 && (corner || reach % 9 == 5);
        // Leave the full deck intact beyond the rim. In the crossing, close every edge, including dead ends.
        if (height <= 0 && dome < 15) return;
        for (int y=0; y<=Math.min(14, height + 2); y++) {
            BlockState state = y > height ? rock(strata,fleck,y) : AIR;
            if (y == 0 && (span || dome < 16)) {
                state = (span ? road == 3 ? Blocks.DEEPSLATE_TILES : road == 2 ? Blocks.WAXED_CUT_COPPER
                    : Blocks.DEEPSLATE_BRICKS : Blocks.TUFF).defaultBlockState();
            }
            if (road == 3 && y == 1)
                state = pier ? Blocks.CHISELED_DEEPSLATE.defaultBlockState() : Math.abs(dx) == 3 ? NORTH_SOUTH : EAST_WEST;
            if (pier && y == 2) state = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
            if (pier && y >= 3 && y <= height) state = Blocks.CHAIN.defaultBlockState();
            sink.set(u,deck+y,v,state);
        }
    }

    private void paintFloor(DungeonArchitecture.Sink sink, int u, int v, int cap, int road, int ledge,
                            int edge, boolean annex, boolean court, double strata, int fleck) {
        int reach = Math.max(Math.abs(u-32),Math.abs(v-32));
        int girder = tall ? distanceToWalk(u-32,v-32,spanNorth,spanSouth,spanWest,spanEast) : 64;
        boolean waypost = road == 3 && edge == 2 && !annex && !court;
        boolean trail = road <= 1;
        boolean moss = district == 0 && strata > -.3;
        boolean pendant = !court && !annex && cap > 7 && cap < 15 && cap - ledge >= 7 && road > 3 && fleck < 3;
        boolean vine = pendant && moss && fleck != 0;
        int tip = cap - 1 - (vine ? Math.floorMod(u * 3 + v, 4) : 0);
        int cross = Math.min(Math.abs(u-32),Math.abs(v-32));
        boolean guide = road == 1 && (vault ? reach == 23 && cross % 9 == 0 || reach == 17 && cross == 14
            : reach % 12 == 6 && open);
        for (int y=0; y<=Math.min(deck == DungeonLayout.HIGHEST ? 14 : 15,cap + 2); y++) {
            BlockState state;
            if (y == 0) {
                if (guide) state = Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                else if (trail) state = (fleck < 18 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS).defaultBlockState();
                else if (road == 2 && fleck < 73) state = Blocks.POLISHED_TUFF.defaultBlockState();
                else state = moss ? Blocks.MOSS_BLOCK.defaultBlockState() : rock(strata,fleck,y);
            } else if (y <= ledge || y > cap) {
                state = y == ledge && moss ? Blocks.MOSS_BLOCK.defaultBlockState() : rock(strata,fleck,y);
            } else state = AIR;
            if (waypost && y <= 3 && y > 0)
                state = (y == 1 ? Blocks.POLISHED_DEEPSLATE : y == 2 ? Blocks.CHISELED_COPPER : Blocks.LANTERN).defaultBlockState();
            if (pendant && y == tip) state = vine ? BERRIES : LANTERN;
            if (pendant && y > tip && y <= cap)
                state = (vine ? Blocks.CAVE_VINES_PLANT : Blocks.CHAIN).defaultBlockState();
            if (open && !court && !annex && moss && road > 3 && edge > 1 && fleck >= 90
                    && y == ledge + 1 && y < cap)
                state = (fleck == 99 ? Blocks.FLOWERING_AZALEA : Blocks.MOSS_CARPET).defaultBlockState();
            if (y == 15 && girder <= 3 && cap >= 15) {
                if (girder == 3) state = Blocks.WAXED_WEATHERED_CUT_COPPER.defaultBlockState();
                else if (reach % 9 == 5) state = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
            }
            if (y == 14 && girder <= 3 && reach % 9 == 5 && cap >= 15)
                state = (girder == 2 ? Blocks.OCHRE_FROGLIGHT : Blocks.DEEPSLATE_TILES).defaultBlockState();
            sink.set(u,deck+y,v,state);
        }
    }

    private BlockState rock(double strata, int fleck, int y) {
        double band = strata + y*.075;
        if (district == 0) {
            if (band > .77 && band < 1.08) return Blocks.CALCITE.defaultBlockState();
            return (fleck < 22 ? Blocks.ANDESITE : Blocks.TUFF).defaultBlockState();
        }
        if (district == 1) {
            if (band > .55 && band < .84) return Blocks.BASALT.defaultBlockState();
            return (fleck < 18 ? Blocks.BLACKSTONE : Blocks.DEEPSLATE).defaultBlockState();
        }
        if (band > .34 && band < .8) return Blocks.DRIPSTONE_BLOCK.defaultBlockState();
        return (fleck < 25 ? Blocks.TUFF : Blocks.STONE).defaultBlockState();
    }

    // Smooth interpolation on a world-space lattice gives neighbouring chunks continuous strata.
    private double noise(int x, int z, int base, int scale, int salt) {
        int i = Math.floorDiv(x,scale), j = Math.floorDiv(z,scale);
        double a = (double)Math.floorMod(x,scale) / scale, b = (double)Math.floorMod(z,scale) / scale;
        a *= a * (3 - 2*a);
        b *= b * (3 - 2*b);
        double near = (1-a)*layout.choice(i,base,j,salt,2048) + a*layout.choice(i+1,base,j,salt,2048);
        double far = (1-a)*layout.choice(i,base,j+1,salt,2048) + a*layout.choice(i+1,base,j+1,salt,2048);
        return (near + (far-near)*b) / 1024 - 1;
    }
}
