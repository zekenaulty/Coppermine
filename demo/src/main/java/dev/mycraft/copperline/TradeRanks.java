package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;

/** Player trade marks share a rank curve, but each trade owns its manual rewards. */
final class TradeRanks {
    static final int[] START = {
        0, 32, 128, 384, 1024, 2304, 4608, 8192, 14336, 24576,
        30000, 36500, 44000, 52500, 62000, 72500, 84000, 96500, 110000, 124500,
        140000, 156500, 174000, 192500, 212000, 232500, 254000, 276500, 300000, 324500,
        350000, 376500, 404000, 432500, 462000, 492500, 524000, 556500, 590000, 624500
    };
    static final int MANUAL_MASTERY = 10;

    private TradeRanks() {}

    static int manual(int rank) {
        return Math.min(MANUAL_MASTERY, rank);
    }

    static int commissionBonus(int rank, int marks) {
        return marks * Math.max(0, rank - MANUAL_MASTERY) / 100;
    }

    static long add(CompoundTag trade, int marks) {
        long next = Math.min(Long.MAX_VALUE - marks, trade.getLong("Marks")) + marks;
        trade.putLong("Marks", next);
        return next;
    }

    static String title(String[] titles, int rank) {
        return rank <= titles.length ? titles[rank - 1] : titles[titles.length - 1] + " " + (rank - MANUAL_MASTERY);
    }
}
