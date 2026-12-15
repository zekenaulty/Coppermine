package dev.mycraft.copperline;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/** Region trees join at shared boundary doors. Vertical stairs are selected by the lower deck. */
final class DungeonLayout {
    static final int ROOM = 64, DECK = 16, REGION = 4;
    static final int LOWEST = -48, HIGHEST = 304, HOME_FLOOR = 64;
    static final int BEARING_RADIUS = 8;
    enum Profile { HOLD, STAIRWELL, VAULT, GALLERY, JUNCTION, CISTERN, CRYPT, WORKHALL }
    private final long seed;

    DungeonLayout(long seed) { this.seed = seed; }

    int choice(int x, int y, int z, int salt, int count) {
        long mixed = seed ^ Mth.getSeed(x, y + salt * 523, z) ^ (salt * 0x9e3779b97f4a7c15L);
        return Math.floorMod(mix(mixed), count);
    }

    // Centres are aligned to 64 blocks. Passing packed coordinates straight to the pool's
    // 48-bit RNG can exclude half the six halls on an entire deck and fix the annex forever.
    long courtSeed(BlockPos center, boolean legacyTerrain) {
        long packed = seed ^ center.asLong();
        return legacyTerrain ? packed : mix(packed ^ 0x9e3779b97f4a7c15L);
    }

    private static long mix(long mixed) {
        mixed ^= mixed >>> 30;
        mixed *= 0xbf58476d1ce4e5b9L;
        mixed ^= mixed >>> 27;
        mixed *= 0x94d049bb133111ebL;
        return mixed ^ (mixed >>> 31);
    }

    boolean open(int x, int deck, int z, Direction face) {
        int nx = x + face.getStepX(), nz = z + face.getStepZ();
        if (Math.floorDiv(x, REGION) != Math.floorDiv(nx, REGION)) return Math.floorMod(z, REGION) == 1;
        if (Math.floorDiv(z, REGION) != Math.floorDiv(nz, REGION)) return Math.floorMod(x, REGION) == 1;
        return parent(x, deck, z) == face || parent(nx, deck, nz) == face.getOpposite();
    }

    private Direction parent(int x, int deck, int z) {
        int dx = Math.floorMod(x, REGION) - 1, dz = Math.floorMod(z, REGION) - 1;
        if (dx == 0 && dz == 0) return null;
        if (dz == 0 || dx != 0 && choice(x, deck, z, 1, 2) == 0) return dx > 0 ? Direction.WEST : Direction.EAST;
        return dz > 0 ? Direction.NORTH : Direction.SOUTH;
    }

    boolean stairsUp(int x, int deck, int z) {
        if (deck < LOWEST || deck >= HIGHEST) return false;
        // Alternate between disjoint stairwell sites so two intervening flights cannot collide.
        int pair = Math.floorMod(deck / DECK, 2) == 0 ? 0 : 2;
        return Math.floorMod(x, REGION) == pair + choice(Math.floorDiv(x, REGION), deck, Math.floorDiv(z, REGION), 2, 2)
            && Math.floorMod(z, REGION) == choice(Math.floorDiv(x, REGION), deck, Math.floorDiv(z, REGION), 3, REGION);
    }

    boolean vault(int x, int deck, int z) {
        if (!vaultFits(x, deck, z)) return false;
        int homeX = Math.floorDiv(x, REGION) * REGION, homeZ = Math.floorDiv(z, REGION) * REGION;
        if (reservedHome(homeX, homeZ, deck)) {
            var first = firstVault(homeX, homeZ);
            if (Math.floorDiv(first.getX(), ROOM) == x && Math.floorDiv(first.getZ(), ROOM) == z) return true;
        }
        return choice(x, deck, z, 4, 11) == 0;
    }

    private boolean vaultFits(int x, int deck, int z) {
        return !reservedHome(x, z, deck) && !stairsUp(x, deck, z) && !stairsUp(x, deck - DECK, z);
    }

    /** The region's root is two parent edges from a Hold; its intermediate room is the stair-safe fallback. */
    BlockPos firstVault(int homeX, int homeZ) {
        if (!reservedHome(homeX, homeZ, HOME_FLOOR)) throw new IllegalArgumentException("Not a reserved Dungeon Hold");
        int x = homeX + 1, z = homeZ + 1;
        if (!vaultFits(x, HOME_FLOOR, z)) {
            var direction = parent(homeX, HOME_FLOOR, homeZ);
            x = homeX + direction.getStepX();
            z = homeZ + direction.getStepZ();
        }
        return new BlockPos(x * ROOM + 32, HOME_FLOOR + 1, z * ROOM + 32);
    }

    static int deckAt(int standingY) {
        return Mth.clamp(Math.floorDiv(standingY - 1, DECK) * DECK, LOWEST, HIGHEST);
    }

    /** A court bearing, not a predicted seal position. Template rotation remains owned by the structure pool. */
    Optional<BlockPos> nearestVault(BlockPos from) {
        return nearestVault(from, candidate -> true);
    }

    /** Filter predictions without changing the bounded, same-deck layout search or loading terrain. */
    Optional<BlockPos> nearestVault(BlockPos from, Predicate<BlockPos> candidate) {
        int roomX = Math.floorDiv(from.getX(), ROOM), roomZ = Math.floorDiv(from.getZ(), ROOM), deck = deckAt(from.getY());
        BlockPos nearest = null;
        long best = Long.MAX_VALUE;
        for (int z = roomZ - BEARING_RADIUS; z <= roomZ + BEARING_RADIUS; z++) {
            for (int x = roomX - BEARING_RADIUS; x <= roomX + BEARING_RADIUS; x++) {
                if (!vault(x, deck, z)) continue;
                var center = new BlockPos(x * ROOM + 32, deck + 1, z * ROOM + 32);
                long dx = (long) center.getX() - from.getX(), dz = (long) center.getZ() - from.getZ();
                long distance = dx * dx + dz * dz;
                if (distance < best && candidate.test(center)) { best = distance; nearest = center; }
            }
        }
        return Optional.ofNullable(nearest);
    }

    /** Choose the room's purpose before its surfaces and fittings. The connected passages stay authoritative. */
    Profile profile(int x, int deck, int z) {
        if (reservedHome(x, z, deck)) return Profile.HOLD;
        if (stairsUp(x, deck, z) || stairsUp(x, deck - DECK, z)) return Profile.STAIRWELL;
        if (vault(x, deck, z)) return Profile.VAULT;
        int doors = 0;
        for (var direction : Direction.Plane.HORIZONTAL) if (open(x, deck, z, direction)) doors++;
        if (doors >= 3) return Profile.JUNCTION;
        int variant = choice(x, deck, z, 6, 6);
        boolean straight = open(x, deck, z, Direction.NORTH) && open(x, deck, z, Direction.SOUTH)
            || open(x, deck, z, Direction.EAST) && open(x, deck, z, Direction.WEST);
        if (straight && variant < 3) return Profile.GALLERY;
        return switch (variant % 3) { case 0 -> Profile.CISTERN; case 1 -> Profile.CRYPT; default -> Profile.WORKHALL; };
    }

    /** Adjacent rooms share a material district; different purposes do not become unrelated color swatches. */
    int palette(int x, int deck, int z) {
        return choice(Math.floorDiv(x, REGION), deck, Math.floorDiv(z, REGION), 5, 3);
    }

    static boolean reservedHome(int roomX, int roomZ, int deck) {
        return deck == HOME_FLOOR && roomX > 0 && roomX <= 32 * 64 && roomZ >= 0
            && roomX % 64 == 0 && roomZ % 64 == 0;
    }
}
