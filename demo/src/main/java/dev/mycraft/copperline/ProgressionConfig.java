package dev.mycraft.copperline;

import java.util.EnumMap;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.ModConfigSpec;

/** World tuning lives with the other server settings. The active profile never follows a queued switch. */
final class ProgressionConfig {
    private ProgressionConfig() {}

    record Mining(boolean classic, boolean capByOperator, boolean requireProof,
                  int rawRank, int mineralRank, int goldRank, int diamondRank,
                  int goldOneIn, int diamondOneIn, int dustOneIn) {
        boolean raw(int rank) { return rawRank > 0 && rank >= rawRank; }
        boolean minerals(int rank) { return mineralRank > 0 && rank >= mineralRank; }
        boolean gold(int rank) { return goldRank > 0 && rank >= goldRank && goldOneIn > 0; }
        boolean diamond(int rank) { return diamondRank > 0 && rank >= diamondRank; }
        int effectiveRank(int worker, int operator) { return capByOperator ? Math.min(worker, operator) : worker; }
    }

    record Building(int benchXpPercent, int reservePercent, boolean restrictDividends) {}

    static Mining defaults(IndustrialProfile profile) {
        return switch (profile) {
            case EASY -> new Mining(true, false, false, 3, 6, 6, 9, 28, 15, 15);
            case NORMAL -> new Mining(false, true, false, 4, 6, 7, 11, 28, 128, 15);
            case EXPERT -> new Mining(false, true, true, 5, 7, 9, 15, 28, 256, 15);
            case EXTREME -> new Mining(false, true, true, 0, 0, 0, 0, 28, 256, 15);
        };
    }

    private static final EnumMap<IndustrialProfile, Options> PROFILES = new EnumMap<>(IndustrialProfile.class);

    static void define(ModConfigSpec.Builder builder) {
        builder.comment("Settings apply to new rewards in the active industrial profile.",
                "Stop the server or close the save before editing. Zero rank disables that family of bonus finds.",
                "These settings never remove native ore drops or paid processing outputs.").push("progression");
        for (var mode : IndustrialProfile.values()) {
            builder.push(mode.id());
            PROFILES.put(mode, new Options(builder, mode));
            builder.pop();
        }
        builder.pop();
    }

    private static final class Options {
        final ModConfigSpec.BooleanValue classic, cap, proof, onePair, restrict;
        final ModConfigSpec.IntValue raw, mineral, gold, diamond, goldOdds, diamondOdds, dustOdds, bench, reserve, defenseTicks;

        Options(ModConfigSpec.Builder b, IndustrialProfile mode) {
            var m = defaults(mode);
            boolean easy = mode == IndustrialProfile.EASY;
            onePair = b.comment("Grant one starter companion and Omni-Tool per founding team across Hub homes.")
                    .define("oneStarterPair", !easy);
            defenseTicks = b.comment("Game ticks to restore one of 24 Defense practice points for non-hostile damage.",
                    "Zero allows unlimited training. Hostile monsters always give full practice.")
                    .defineInRange("defenseRefillTicks", easy ? 0 : 100, 0, 72000);
            b.push("mining");
            classic = b.comment("Original pocket tables and stack sizes. Overrides rank and rarity settings below.",
                    "Set false to use tuned pockets. The operator limit is independent.").define("classicPockets", m.classic);
            cap = b.comment("Use the lower Mining trade rank of a linked worker and its operator for bonus eligibility.")
                    .define("capByOperator", m.capByOperator);
            proof = b.comment("Require proof of gold and diamond work for personal rare finds as well.",
                    "Tuned companions always need proof and only find fines and coal dust.").define("requireProof", m.requireProof);
            raw = b.defineInRange("rawMetalRank", m.rawRank, 0, 40);
            mineral = b.comment("Redstone, lapis and quartz.").defineInRange("mineralRank", m.mineralRank, 0, 40);
            gold = b.defineInRange("goldRank", m.goldRank, 0, 40);
            diamond = b.comment("Applies to personal diamonds and companion coal dust.")
                    .defineInRange("diamondRank", m.diamondRank, 0, 40);
            goldOdds = b.comment("One single rare item per N eligible pockets on average. Rolls are mutually exclusive.")
                    .defineInRange("goldOneIn", m.goldOneIn, 2, 1000000);
            diamondOdds = b.defineInRange("diamondOneIn", m.diamondOneIn, 2, 1000000);
            dustOdds = b.defineInRange("companionDustOneIn", m.dustOneIn, 2, 1000000);
            b.pop();
            b.push("building");
            bench = b.comment("Percent of the Project Table dividend XP bonus.").defineInRange("benchXpPercent", easy ? 100 : 50, 0, 100);
            reserve = b.comment("Maximum matching block returns as a percent of qualifying placements.")
                    .defineInRange("reservePercent", easy ? 50 : mode == IndustrialProfile.NORMAL ? 35 : 25, 0, 50);
            restrict = b.comment("Keep bonus gifts from skipping workshop production.").define("restrictDividends", !easy);
            b.pop();
        }
    }

    private static <T> T read(ModConfigSpec.ConfigValue<T> value) {
        return CopperlineConfig.SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    private static Options current(MinecraftServer server) {
        // Config registration is complete before a server opens a world.
        return PROFILES.get(IndustrialProfile.active(server));
    }

    static Mining mining(MinecraftServer server) {
        var o = current(server);
        return new Mining(read(o.classic), read(o.cap), read(o.proof), read(o.raw), read(o.mineral),
                read(o.gold), read(o.diamond), read(o.goldOdds), read(o.diamondOdds), read(o.dustOdds));
    }

    static int defenseRefillTicks(MinecraftServer server) { return read(current(server).defenseTicks); }
    static boolean oneStarterPair(MinecraftServer server) { return read(current(server).onePair); }
    static boolean capByOperator(MinecraftServer server) { return read(current(server).cap); }

    static Building building(MinecraftServer server) {
        var o = current(server);
        return new Building(read(o.bench), read(o.reserve), read(o.restrict));
    }
}
