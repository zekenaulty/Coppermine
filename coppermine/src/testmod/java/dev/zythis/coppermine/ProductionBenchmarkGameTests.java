package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

import static dev.zythis.coppermine.CobbleforgeEntity.Track.*;
import static dev.zythis.coppermine.ProductionBenchmark.*;

/**
 * One Expert hour at a fresh Cobbleforge (#395): by hand with a Stone Hammer or a plain copper Omni-Tool, and by a
 * linked companion. Each scenario runs twice with different seeds. Values the two runs agree on are exact; the rest
 * are seeded random rewards. Every run seeds the random sources it draws from, so a run always reproduces itself.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProductionBenchmarkGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BATCH = "benchmark";
    private static final long SEED = 395, CHECK_SEED = 70_395;
    private static final IndustrialProfile PROFILE = IndustrialProfile.EXPERT;

    /** A stone floor, clear air above it and a fresh Cobbleforge at (3,2,3) backed by stone. */
    private static BlockPos forge(GameTestHelper h) {
        var level = h.getLevel();
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) {
            level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState());
            for (int y = 2; y <= 3; y++) level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState());
        }
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, StartContent.COBBLEFORGE.get().defaultBlockState());
        level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
        return pos;
    }

    /** What the forge itself pays over its first {@code cuts} cuts, by its own schedule. */
    private record ForgeSchedule(long gravel, long sand, long screened, long xp) {
        static ForgeSchedule of(long cuts, long screens) {
            long gravel = 0, sand = 0, screened = 0, xp = 0;
            for (long cut = 1; cut <= cuts; cut++) {
                if (CobbleforgeEntity.pays(cut, 1, 16, 6)) gravel++;
                if (CobbleforgeEntity.pays(cut, 2, 24, 8)) sand++;
                if (CobbleforgeEntity.pays(cut, 3, 32, 12)) xp++;
            }
            for (long screen = 1; screen <= screens; screen++) if (CobbleforgeEntity.pays(screen, 1, 12, 4)) screened++;
            return new ForgeSchedule(gravel, sand, screened, xp);
        }
    }

    /** The forge's own products. Pockets never pay these, so their totals follow the forge's schedule exactly. */
    private static final java.util.Set<String> FORGE_ITEMS = java.util.Set.of("minecraft:cobblestone", "minecraft:gravel", "minecraft:sand");

    private static void setup(Report report, long seed) {
        report.setup("profile_rules", PROFILE.id()).setup("ticks", HOUR).setup("seed", seed)
                .setup("revision", System.getenv().getOrDefault("GITHUB_SHA", "local"))
                .setup("rules_note", "Expert progression rules; recipes as loaded by the GameTest server (Normal)");
    }

    /** Fail unless the mining rules in force are the profile's own, so a run never measures the wrong profile. */
    private static void rulesInForce(GameTestHelper h, Report report) {
        var live = ProgressionConfig.mining(h.getLevel().getServer());
        h.assertTrue(live.equals(ProgressionConfig.defaults(PROFILE)), report.scenario + ": the mining rules in force are "
                + live + ", not " + PROFILE.id() + "'s " + ProgressionConfig.defaults(PROFILE));
        report.setup("rules_verified", PROFILE.id() + " mining rules in force: " + live);
    }

    private static final SkillTrees.Skill MINING = SkillTrees.Skill.MINING;
    private static final long POINTS = 10_000, PERMILLE = 1_000;

    /**
     * Talent ranks, purchase timing, XP and the bonuses in force: unchecked, for the comparison the owner asked for on
     * #395. {@code ranks} reads a node's rank, {@code value} its active bonus, for a player or a companion alike.
     */
    private static void talents(Report report, java.util.function.ToIntFunction<SkillTrees.Node> ranks,
                                java.util.function.ToDoubleFunction<String> value, long earned, long spent, int pocketRank) {
        report.info("skill.mining_earned", earned);
        report.info("skill.mining_spent", spent);
        report.info("skill.mining_unspent", SkillTrees.remaining(earned, spent));
        report.info("pocket_rank", pocketRank);
        report.info("bonus.pocket_chance_points_per_10000", Math.round(POINTS * (value.applyAsDouble("mining_prospector")
                + value.applyAsDouble("mining_prospecting_mastery"))));
        report.info("bonus.pocket_yield_permille", Math.round(PERMILLE * (value.applyAsDouble("mining_mastery")
                + value.applyAsDouble("mining_rich_seams"))));
        report.info("bonus.speed_rhythm_permille", Math.round(PERMILLE * value.applyAsDouble("mining_rhythm")));
        for (var node : SkillTrees.nodes()) {
            int rank = ranks.applyAsInt(node);
            if (rank > 0) report.info("talent." + node.id(), rank);
        }
    }

    /**
     * The player's side of the matched comparison: buy what a companion buys, in its order, as soon as the player can,
     * through the same purchase the skill tree screen sends. Each purchase is timed and its effect checked: Quarry
     * Rhythm must make the next stroke faster on the forge, and the pocket nodes must raise the bonus the find roll uses.
     */
    private static void buyLikeACompanion(GameTestHelper h, Report report, net.minecraft.server.level.ServerPlayer p,
                                          BlockPos pos, long tick) {
        var level = h.getLevel();
        boolean bought = true;
        while (bought) {
            bought = false;
            for (var node : GolemTalentPolicy.order(MINING)) {
                if (!SkillTrees.lockReason(p, node).isEmpty()) continue;
                float slower = level.getBlockState(pos).getDestroyProgress(p, level, pos);
                double before = SkillTrees.value(p, node.id());
                var result = SkillTrees.purchase(p, node.id());
                h.assertTrue(result.success(), report.scenario + ": the player could not buy " + node.id() + ": " + result.message());
                report.info("bought." + node.id() + ".rank_" + result.rank() + "_at_tick", tick);
                h.assertTrue(SkillTrees.value(p, node.id()) > before, report.scenario + ": " + node.id() + " rank "
                        + result.rank() + " did not raise its bonus");
                if (node.id().equals("mining_rhythm")) {
                    float faster = level.getBlockState(pos).getDestroyProgress(p, level, pos);
                    h.assertTrue(faster > slower, report.scenario + ": Quarry Rhythm rank " + result.rank()
                            + " did not speed up the next stroke on the forge (" + slower + " to " + faster + ")");
                    report.info("bought.mining_rhythm.rank_" + result.rank() + "_stroke_speed_permille", Math.round(PERMILLE * faster / slower));
                }
                bought = true;
                break;
            }
        }
    }

    // ---------------- by hand ----------------

    /**
     * An hour of strokes by one fresh survival player. {@code held} uses vanilla's held-attack cadence for the tool's
     * real break speed on the forge; otherwise the issue's 30 strokes a minute. Worn hammers are replaced and a worn
     * Omni-Tool is mended with its core material, both counted as costs.
     */
    private static Report hand(GameTestHelper h, String scenario, Supplier<ItemStack> fresh, boolean held, long seed) {
        return hand(h, scenario, fresh, held, false, seed);
    }

    /** {@code buy}: spend Mining XP as a companion would, as soon as the player can (see {@link #buyLikeACompanion}). */
    private static Report hand(GameTestHelper h, String scenario, Supplier<ItemStack> fresh, boolean held, boolean buy, long seed) {
        var level = h.getLevel();
        var pos = forge(h);
        var p = CopperlineGameTests.actor(level, new GameProfile(
                UUID.nameUUIDFromBytes((scenario + seed).getBytes(StandardCharsets.UTF_8)), "Benchmark"));
        p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        p.setOnGround(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, fresh.get());
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var mining = Copperline.child(Copperline.data(p), "Mining");
        var report = new Report(scenario);
        setup(report, seed);
        report.setup("cadence", held ? "held attack (vanilla client loop)" : "reference, 30 strokes a minute");
        report.setup("talents", buy ? "buys the companion's Mining nodes in its order, as soon as allowed" : "none bought");
        // An Omni-Tool grows faster as it works, and its growth draws fractional XP at random: everything that counts
        // strokes then moves a little with the seed.
        java.util.function.ObjLongConsumer<String> count = OmniTool.is(fresh.get()) ? report::near : report::exact;
        var box = new AABB(pos).inflate(2);
        long elapsed = 0, strokes = 0, tools = 1, repairs = 0, repairUnits = 0, refused = 0, pockets = 0, firstTicks = -1, lastTicks = -1;
        var inventory = p.getInventory();
        p.getRandom().setSeed(seed);
        level.getRandom().setSeed(seed);
        apply(PROFILE);
        try {
            rulesInForce(h, report);
            while (true) {
                var tool = p.getMainHandItem();
                if (tool.isEmpty()) {
                    p.setItemInHand(InteractionHand.MAIN_HAND, fresh.get());
                    tools++;
                } else if (OmniTool.broken(tool)) {
                    int units = OmniTool.repairUnits(tool);
                    p.setItemInHand(InteractionHand.MAIN_HAND, OmniTool.repair(tool, units));
                    repairs++;
                    repairUnits += units;
                }
                int ticks = held ? heldStrokeTicks(level.getBlockState(pos).getDestroyProgress(p, level, pos)) : REFERENCE_STROKE_TICKS;
                if (elapsed + ticks > HOUR) break;
                elapsed += ticks;
                if (firstTicks < 0) firstTicks = ticks;
                lastTicks = ticks;
                // In play each stroke lands on its own game tick; this run makes them all in one test tick.
                mining.remove("LastStroke");
                long cuts = forge.xp(FORGING);
                if (!p.gameMode.destroyBlock(pos) || forge.xp(FORGING) != cuts + 1) {
                    refused++;
                    continue;
                }
                strokes++;
                for (var drop : level.getEntitiesOfClass(ItemEntity.class, box)) {
                    count.accept("dropped." + id(drop.getItem()), drop.getItem().getCount());
                    drop.discard();
                }
                boolean found = false;
                for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                    var stack = inventory.getItem(slot);
                    if (slot == inventory.selected || stack.isEmpty()) continue;
                    report.seeded("pocket." + id(stack), stack.getCount());
                    inventory.setItem(slot, ItemStack.EMPTY);
                    found = true;
                }
                if (found) pockets++;
                if (buy) buyLikeACompanion(h, report, p, pos, elapsed);
            }
        } finally {
            clear();
        }
        talents(report, node -> SkillTrees.rank(p, node), id -> SkillTrees.value(p, id), SkillTrees.earned(p, MINING),
                SkillTrees.spent(p, MINING), MiningSkill.rank(p));
        if (buy) for (var node : GolemTalentPolicy.order(MINING)) {
            int rank = SkillTrees.rank(p, node);
            if (rank > 0) report.seeded("talent." + node.id(), rank);
        }
        var schedule = ForgeSchedule.of(forge.xp(FORGING), forge.xp(SCREENING));
        count.accept("strokes", strokes);
        report.exact("stroke_ticks.first", firstTicks);
        count.accept("stroke_ticks.last", lastTicks);
        count.accept("ticks_used", elapsed);
        report.exact("refused_strokes", refused);
        count.accept("forge.forging", forge.xp(FORGING));
        report.exact("forge.screening", forge.xp(SCREENING));
        count.accept("forge.honing", forge.xp(HONING));
        count.accept("xp.forge", schedule.xp);
        report.seeded("xp.mining", p.totalExperience - schedule.xp);
        count.accept("practice.mining_marks", MiningSkill.marks(p));
        count.accept("practice.mining_rank", MiningSkill.rank(p));
        report.exact("cost.tools", tools);
        count.accept("cost.repairs", repairs);
        count.accept("cost.repair_units", repairUnits);
        report.seeded("pockets", pockets);
        var omni = p.getMainHandItem();
        if (OmniTool.is(omni)) count.accept("tool.mining_level", OmniTool.level(omni, OmniTool.Function.MINING));
        convert(report);
        return report;
    }

    // ---------------- by companion ----------------

    /**
     * An hour of one fresh linked companion with a fresh copper Omni-Tool, run on the real per-tick path. Its storage
     * is emptied into the tally every tick (free storage). A stack of copper ingots stays in its cargo, from which it
     * mends its own tool (adequate repairs); the ingots it uses are the repair cost.
     */
    private static Report companion(GameTestHelper h, String scenario, long seed, int ticks) {
        return companion(h, scenario, seed, ticks, true);
    }

    /** {@code autoBuy} false holds the companion's talent auto-buy for the whole hour; it still earns its XP. */
    private static Report companion(GameTestHelper h, String scenario, long seed, int ticks, boolean autoBuy) {
        return companion(h, scenario, seed, ticks, new Crew(autoBuy, 0, 0, false), null);
    }

    /**
     * Who works the hour. An {@code operatorRank} or {@code workerRank} above zero starts that one on the lowest Mining
     * practice of the rank; zero starts it fresh. {@code proofs} gives the operator the gold and carbon proofs.
     */
    private record Crew(boolean autoBuy, int operatorRank, int workerRank, boolean proofs) {
        String operator(net.minecraft.server.level.ServerPlayer owner) {
            return (operatorRank == 0 ? "fresh survival player" : "survival player") + " (Mining rank " + MiningSkill.rank(owner) + ")"
                    + (proofs ? ", gold and carbon proofs" : "");
        }
        String worker() {
            return (workerRank == 0 ? "fresh companion" : "companion with Mining rank " + workerRank + " practice, its talents bought")
                    + ", fresh copper Omni-Tool, " + (autoBuy ? "default talent auto-buy"
                    : "talent auto-buy held for the hour (a test-only hold; the game has no switch)");
        }
    }

    /** The least Mining practice that reaches {@code rank}. */
    private static long marksFor(int rank) {
        long low = 0, high = 1L << 40;
        while (low < high) {
            long middle = (low + high) >>> 1;
            if (MiningSkill.rank(middle) >= rank) high = middle; else low = middle + 1;
        }
        return low;
    }

    /** {@code line}: a refinery that gets every cobblestone the companion stores, on the tick it is stored. */
    private static Report companion(GameTestHelper h, String scenario, long seed, int ticks, Crew crew, QuarryBenchmarkGameTests.Line line) {
        boolean autoBuy = crew.autoBuy();
        var level = h.getLevel();
        var pos = forge(h);
        var owner = IntegratedKilnGameTests.actor(h, pos.south());
        owner.setGameMode(GameType.SURVIVAL);
        if (crew.operatorRank() > 0) Copperline.child(Copperline.data(owner), "Mining").putLong("Marks", marksFor(crew.operatorRank()));
        if (crew.proofs()) for (var proof : java.util.List.of(MiningProof.GOLD, MiningProof.CARBON))
            ProductionMastery.of(owner.server).prove(new ProductionMastery.Credit(owner.getUUID(), IndustrialProfile.active(owner.server), proof));
        var golem = CompanionContent.TYPE.get().create(level);
        golem.moveTo(pos.south(), 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        h.assertTrue(golem.workshop().fit(OmniToolGameTests.fresh(), false) == 1, "fixture could not fit the Omni-Tool");
        if (crew.workerRank() > 0) golem.workshop().skills.award(GolemSkills.Discipline.MINING, marksFor(crew.workerRank()));
        h.assertTrue(level.addFreshEntity(golem), "fixture could not deploy the companion");
        CompanionRecovery.deployed(level, golem);
        golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE, level.dimension(), pos));
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var kit = golem.workshop();
        var cargo = kit.cargo;
        var repair = OmniTool.repairItem(kit.tool());
        var report = new Report(scenario);
        setup(report, seed);
        report.setup("worker", crew.worker()).setup("operator", crew.operator(owner));
        int ownerXp = owner.totalExperience;
        long ownerMarks = MiningSkill.marks(owner), supplied = 0, pockets = 0, forbidden = 0, unmatched = 0, buffer = 0;
        var statuses = new TreeMap<String, Long>();
        golem.getRandom().setSeed(seed);
        level.getRandom().setSeed(seed);
        apply(PROFILE);
        if (!autoBuy) holdTalents();
        var mining = GolemTalentPolicy.order(MINING);
        var ranks = mining.stream().mapToInt(kit.skills::rank).toArray();
        try {
            rulesInForce(h, report);
            for (int tick = 0; tick < ticks; tick++) {
                supplied += topUp(cargo, repair);
                golem.tickCount++;
                golem.workshopStep(level);
                long before = forge.xp(FORGING);
                golem.workStep(level, owner);
                var work = golem.work();
                statuses.merge(work == null ? "RELEASED" : work.status.name(), 1L, Long::sum);
                var stored = drain(cargo, repair);
                if (line != null) {
                    buffer += stored.getOrDefault("minecraft:cobblestone", 0L);
                    buffer -= line.offer((int) Math.min(64, buffer));
                    line.tick();
                }
                for (int i = 0; i < ranks.length; i++) {
                    int rank = kit.skills.rank(mining.get(i));
                    for (int r = ranks[i] + 1; r <= rank; r++) report.info("bought." + mining.get(i).id() + ".rank_" + r + "_at_tick", tick + 1);
                    ranks[i] = rank;
                }
                long cut = forge.xp(FORGING);
                if (cut == before) {
                    if (!stored.isEmpty()) unmatched++;
                    continue;
                }
                // The forge's own products are exact; anything else this cut stored is a pocket find.
                var rules = MiningPockets.worker(owner, kit.skills);
                boolean found = false;
                for (var entry : stored.entrySet()) {
                    if (FORGE_ITEMS.contains(entry.getKey())) {
                        report.exact("stored." + entry.getKey(), entry.getValue());
                        continue;
                    }
                    found = true;
                    report.seeded("pocket." + entry.getKey(), entry.getValue());
                    var stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            net.minecraft.resources.ResourceLocation.parse(entry.getKey())));
                    if (!rules.allows(stack)) forbidden++;
                }
                if (found) pockets++;
            }
        } finally {
            clear();
        }
        long cuts = forge.xp(FORGING);
        var schedule = ForgeSchedule.of(cuts, 0);
        report.exact("schedule.minecraft:cobblestone", cuts);
        report.exact("schedule.minecraft:gravel", schedule.gravel);
        report.exact("schedule.minecraft:sand", schedule.sand);
        report.exact("forge.forging", cuts);
        report.exact("forge.honing", forge.xp(HONING));
        report.seeded("pockets", pockets);
        report.exact("unmatched_store_ticks", unmatched);
        report.exact("forbidden_finds", forbidden);
        statuses.forEach((status, count) -> report.exact("ticks." + status.toLowerCase(java.util.Locale.ROOT), count));
        var skills = kit.skills;
        report.seeded("practice.worker_mining_xp", skills.experience(GolemSkills.Discipline.MINING));
        report.seeded("practice.worker_mining_level", skills.level(GolemSkills.Discipline.MINING));
        for (var node : SkillTrees.nodes()) {
            int rank = skills.rank(node);
            if (rank > 0) report.seeded("talent." + node.id(), rank);
        }
        report.exact("owner.xp_gained", owner.totalExperience - ownerXp);
        report.exact("owner.mining_marks_gained", MiningSkill.marks(owner) - ownerMarks);
        long left = 0;
        for (int slot = 0; slot < cargo.getSlots(); slot++)
            if (cargo.getStackInSlot(slot).is(repair)) left += cargo.getStackInSlot(slot).getCount();
        report.seeded("cost.repair_units", supplied + 64 - left);
        report.seeded("tool.mining_level", OmniTool.level(kit.tool(), OmniTool.Function.MINING));
        talents(report, skills::rank, skills::talent, skills.earned(MINING), skills.spent(MINING), MiningPockets.worker(owner, skills).rank());
        report.info("bonus.speed_discipline_permille", Math.round(PERMILLE * skills.speedBonus(GolemSkills.Discipline.MINING)));
        report.info("bonus.speed_tool_permille", Math.round(PERMILLE * OmniTool.golemBonus(kit.tool(), OmniTool.Function.MINING)));
        report.info("operator_mining_rank", MiningSkill.rank(owner));
        if (line != null) {
            line.finish(report);
            report.exact("line.idle_ticks", line.idleTicks());
            report.exact("line.cobblestone_waiting_outside", buffer);
        }
        convert(report);
        golem.discard();
        return report;
    }

    /** Keep a full stack of the repair material in the first cargo slot; returns how many were added. */
    private static long topUp(net.neoforged.neoforge.items.ItemStackHandler cargo, net.minecraft.world.item.Item repair) {
        var stack = cargo.getStackInSlot(0);
        if (!stack.isEmpty() && !stack.is(repair)) throw new IllegalStateException("cargo slot 0 holds " + stack);
        int missing = 64 - stack.getCount();
        if (missing > 0) cargo.setStackInSlot(0, new ItemStack(repair, 64));
        return missing == 64 ? 0 : missing;
    }

    /** Empty every cargo slot but the repair stack, returning what was there by item id. */
    private static Map<String, Long> drain(net.neoforged.neoforge.items.ItemStackHandler cargo, net.minecraft.world.item.Item repair) {
        var out = new TreeMap<String, Long>();
        for (int slot = 0; slot < cargo.getSlots(); slot++) {
            var stack = cargo.getStackInSlot(slot);
            if (stack.isEmpty() || slot == 0 && stack.is(repair)) continue;
            out.merge(id(stack), (long) stack.getCount(), Long::sum);
            cargo.setStackInSlot(slot, ItemStack.EMPTY);
        }
        return out;
    }

    /** Whole ingots a player could craft from the nuggets found, nine to one. Informational, not checked. */
    private static void convert(Report report) {
        for (var nugget : new String[] {"minecraft:iron_nugget", "create:copper_nugget", "create:zinc_nugget", "minecraft:gold_nugget"}) {
            long count = report.seeded.getOrDefault("pocket." + nugget, 0L);
            if (count > 0) report.converted.put(nugget.substring(nugget.indexOf(':') + 1).replace("_nugget", "_ingots_from_nuggets"), count / 9);
        }
    }

    /** Run a scenario with two seeds, require their exact values to agree, log it and check it against the baseline. */
    static void benchmark(GameTestHelper h, java.util.function.LongFunction<Report> run,
                                  java.util.function.Consumer<Report> invariants) {
        var report = run.apply(SEED);
        var check = run.apply(CHECK_SEED);
        LOG.info(report.line());
        h.assertTrue(report.exact.equals(check.exact), report.scenario + ": values marked exact changed with the seed, so "
                + "they are random. Seed " + SEED + ": " + report.exact + "; seed " + CHECK_SEED + ": " + check.exact);
        h.assertTrue(report.near.keySet().equals(check.near.keySet()) && report.near.keySet().stream().allMatch(key -> {
                    long a = report.near.get(key), b = check.near.get(key);
                    return Math.abs(a - b) <= ProductionBenchmark.nearBand(Math.max(Math.abs(a), Math.abs(b)));
                }), report.scenario + ": values marked near moved more than one percent with the seed. Seed " + SEED + ": "
                + report.near + "; seed " + CHECK_SEED + ": " + check.near);
        invariants.accept(report);
        var problems = compare(report, baseline());
        h.assertTrue(problems.isEmpty(), report.scenario + " differs from the baseline: " + String.join("; ", problems));
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkStoneHammerAtTheReferenceCadence(GameTestHelper h) {
        benchmark(h, seed -> hand(h, "forge_hand_stone_hammer_reference", () -> new ItemStack(StartContent.STONE_HAMMER.get()), false, seed),
                r -> stoneHammer(h, r));
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkStoneHammerHeld(GameTestHelper h) {
        benchmark(h, seed -> hand(h, "forge_hand_stone_hammer_held", () -> new ItemStack(StartContent.STONE_HAMMER.get()), true, seed),
                r -> stoneHammer(h, r));
    }

    /** The hammer turns the forge's cobble into gravel before the forge adds its bonus gravel and sand, and finds nothing. */
    private static void stoneHammer(GameTestHelper h, Report r) {
        long cuts = r.get("forge.forging");
        var schedule = ForgeSchedule.of(cuts, r.get("forge.screening"));
        h.assertTrue(r.get("dropped.minecraft:gravel") == cuts + schedule.gravel
                        && r.get("dropped.minecraft:sand") == schedule.sand + schedule.screened
                        && r.get("dropped.minecraft:cobblestone") == 0 && r.get("forge.screening") == cuts,
                r.scenario + ": drops do not follow the hammer conversion and forge schedule: " + r.exact);
        h.assertTrue(r.seeded.isEmpty() || r.seeded.keySet().stream().allMatch(k -> r.seeded.get(k) == 0),
                r.scenario + ": a Stone Hammer is not a pickaxe and must find no pockets or mining XP: " + r.seeded);
        h.assertTrue(r.get("practice.mining_marks") == 0, r.scenario + ": a Stone Hammer earned Mining practice");
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkCopperOmniToolHeld(GameTestHelper h) {
        benchmark(h, seed -> hand(h, "forge_hand_copper_omni_held", OmniToolGameTests::fresh, true, seed), r -> {
            long cuts = r.get("forge.forging");
            var schedule = ForgeSchedule.of(cuts, 0);
            h.assertTrue(r.get("dropped.minecraft:cobblestone") == cuts && r.get("dropped.minecraft:gravel") == schedule.gravel
                            && r.get("dropped.minecraft:sand") == schedule.sand && r.get("forge.honing") == cuts,
                    r.scenario + ": drops do not follow the forge schedule: " + r.exact);
            h.assertTrue(r.get("practice.mining_marks") >= cuts, r.scenario + ": each stroke should earn Mining practice");
        });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkCompanionWithCopperOmniTool(GameTestHelper h) {
        benchmark(h, seed -> companion(h, "forge_companion_copper_omni", seed, HOUR), r -> {
            h.assertTrue(r.get("owner.xp_gained") == 0 && r.get("owner.mining_marks_gained") == 0,
                    r.scenario + ": the owner earned XP or Mining practice from companion cuts");
            h.assertTrue(r.get("forbidden_finds") == 0 && r.get("unmatched_store_ticks") == 0,
                    r.scenario + ": a find the rules forbid, or items stored without a cut");
            for (var item : FORGE_ITEMS)
                h.assertTrue(r.get("stored." + item) == r.get("schedule." + item), r.scenario + ": stored " + r.get("stored." + item)
                        + " " + item + " but the forge's schedule pays " + r.get("schedule." + item));
        });
    }

    // ---------------- the matched talent comparison (#395) ----------------

    /**
     * The player of {@link #benchmarkCopperOmniToolHeld}, spending Mining XP on the four nodes a companion buys, in the
     * companion's order, as soon as prerequisites and points allow. Everything else matches: seeds, a fresh copper
     * Omni-Tool, held attack, the hour and the repairs.
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkCopperOmniToolHeldBuyingTalents(GameTestHelper h) {
        benchmark(h, seed -> hand(h, "forge_hand_copper_omni_held_buying_talents", OmniToolGameTests::fresh, true, true, seed), r -> {
            long cuts = r.get("forge.forging");
            var schedule = ForgeSchedule.of(cuts, 0);
            h.assertTrue(r.get("dropped.minecraft:cobblestone") == cuts && r.get("dropped.minecraft:gravel") == schedule.gravel
                            && r.get("dropped.minecraft:sand") == schedule.sand && r.get("forge.honing") == cuts,
                    r.scenario + ": drops do not follow the forge schedule: " + r.exact);
            for (var node : GolemTalentPolicy.order(MINING))
                h.assertTrue(r.get("talent." + node.id()) > 0, r.scenario + ": the player never bought " + node.id());
            h.assertTrue(r.info.get("skill.mining_spent") > 0, r.scenario + ": the player spent no Mining XP");
        });
    }

    /** The companion of {@link #benchmarkCompanionWithCopperOmniTool} with its talent auto-buy held for the hour. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkCompanionWithTalentsHeld(GameTestHelper h) {
        benchmark(h, seed -> companion(h, "forge_companion_copper_omni_talents_held", seed, HOUR, false), r -> {
            h.assertTrue(r.get("owner.xp_gained") == 0 && r.get("owner.mining_marks_gained") == 0,
                    r.scenario + ": the owner earned XP or Mining practice from companion cuts");
            h.assertTrue(r.get("forbidden_finds") == 0 && r.get("unmatched_store_ticks") == 0,
                    r.scenario + ": a find the rules forbid, or items stored without a cut");
            h.assertTrue(r.info.get("skill.mining_spent") == 0 && r.info.keySet().stream().noneMatch(k -> k.startsWith("talent.")),
                    r.scenario + ": the held companion bought talents: " + r.info);
            h.assertTrue(r.info.get("skill.mining_earned") > 0, r.scenario + ": the held companion earned no Mining XP");
        });
    }

    /** What every working companion's hour must satisfy: nothing for the owner, no forbidden find, no lost or extra forge drop. */
    private static void companionHour(GameTestHelper h, Report r) {
        h.assertTrue(r.get("owner.xp_gained") == 0 && r.get("owner.mining_marks_gained") == 0,
                r.scenario + ": the owner earned XP or Mining practice from companion cuts");
        h.assertTrue(r.get("forbidden_finds") == 0 && r.get("unmatched_store_ticks") == 0,
                r.scenario + ": a find the rules forbid, or items stored without a cut");
        for (var item : FORGE_ITEMS)
            h.assertTrue(r.get("stored." + item) == r.get("schedule." + item), r.scenario + ": stored " + r.get("stored." + item)
                    + " " + item + " but the forge's schedule pays " + r.get("schedule." + item));
    }

    // ---------------- operator ranks, proofs and a fed Quarry (#395, slice 3) ----------------

    /** The fresh companion under a rank 5 operator, where Expert first lets a companion find raw metals. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkCompanionWithRankFiveOperator(GameTestHelper h) {
        benchmark(h, seed -> companion(h, "forge_companion_copper_omni_operator_rank_5", seed, HOUR, new Crew(true, 5, 0, false), null), r -> {
            companionHour(h, r);
            h.assertTrue(r.info.get("operator_mining_rank") == 5 && r.info.get("pocket_rank") == 5, r.scenario + ": wrong ranks: " + r.info);
            h.assertTrue(r.get("pocket.minecraft:raw_iron") > 0 && r.get("pocket.minecraft:redstone") == 0,
                    r.scenario + ": rank 5 should find raw metals and no minerals: " + r.seeded);
        });
    }

    /** A veteran pair at rank 15, where Expert's last pocket opens, without and then with the operator's proofs. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkVeteranCompanionWithoutProofs(GameTestHelper h) {
        benchmark(h, seed -> companion(h, "forge_companion_copper_omni_rank_15_no_proofs", seed, HOUR, new Crew(true, 15, 15, false), null), r -> {
            companionHour(h, r);
            h.assertTrue(r.get("pocket.coppermine:gold_fines") == 0 && r.get("pocket.coppermine:coal_dust") == 0,
                    r.scenario + ": gold fines or coal dust without a proof: " + r.seeded);
        });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void benchmarkVeteranCompanionWithProofs(GameTestHelper h) {
        benchmark(h, seed -> companion(h, "forge_companion_copper_omni_rank_15_proofs", seed, HOUR, new Crew(true, 15, 15, true), null), r -> {
            companionHour(h, r);
            h.assertTrue(r.get("pocket.coppermine:gold_fines") > 0 && r.get("pocket.coppermine:coal_dust") > 0,
                    r.scenario + ": both proofs should open gold fines and coal dust: " + r.seeded);
        });
    }

    /** One fresh companion's cobblestone as a Quarry's only feed, moved from its cargo to the intake with no delay. */
    private static void feedsAQuarry(GameTestHelper h, int rpm) {
        var plants = QuarryBenchmarkGameTests.plants(h, 5, rpm, RefineryMesh.NONE); // above the forge's floor and clearance
        String name = "companion_feeds_quarry_" + rpm + "rpm";
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(Math.abs(plants[0].getSpeed()) == rpm && Math.abs(plants[1].getSpeed()) == rpm,
                        "refineries not up to speed: " + plants[0].getSpeed() + ", " + plants[1].getSpeed()))
                .thenExecute(() -> {
                    var next = new java.util.ArrayDeque<>(java.util.List.of(plants));
                    benchmark(h, seed -> companion(h, name, seed, HOUR, new Crew(true, 0, 0, false),
                            new QuarryBenchmarkGameTests.Line(h, name, next.pop(), rpm, RefineryMesh.NONE)), r -> {
                        companionHour(h, r);
                        h.assertTrue(r.get("feed.cobblestone") + r.get("line.cobblestone_waiting_outside") <= r.get("forge.forging"),
                                r.scenario + ": the line took more cobblestone than the companion cut: " + r.exact);
                    });
                });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkCompanionFeedsAQuarryAt128Rpm(GameTestHelper h) { feedsAQuarry(h, 128); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkCompanionFeedsAQuarryAt256Rpm(GameTestHelper h) { feedsAQuarry(h, 256); }

    // ---------------- calibration in real ticks ----------------

    /**
     * The fast runs above step the companion inside one test tick. Here the same companion and seed are stepped once per
     * real game tick, with the world ticking between, and must produce exactly what the fast run produced.
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 700)
    public static void companionInRealTicksMatchesTheFastRun(GameTestHelper h) {
        int ticks = 600;
        var fast = companion(h, "calibration_fast", SEED, ticks);
        var level = h.getLevel();
        var pos = forge(h);
        var owner = IntegratedKilnGameTests.actor(h, pos.south());
        owner.setGameMode(GameType.SURVIVAL);
        var golem = CompanionContent.TYPE.get().create(level);
        golem.moveTo(pos.south(), 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        h.assertTrue(golem.workshop().fit(OmniToolGameTests.fresh(), false) == 1, "fixture could not fit the Omni-Tool");
        h.assertTrue(level.addFreshEntity(golem), "fixture could not deploy the companion");
        CompanionRecovery.deployed(level, golem);
        golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE, level.dimension(), pos));
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var kit = golem.workshop();
        var repair = OmniTool.repairItem(kit.tool());
        var real = new TreeMap<String, Long>();
        int[] tick = {0};
        golem.getRandom().setSeed(SEED);
        h.onEachTick(() -> {
            if (tick[0] >= ticks) return;
            tick[0]++;
            topUp(kit.cargo, repair);
            apply(PROFILE);
            // The world draws on the level's random between ticks, so finds may differ from the fast run. The cut count
            // and the forge's own drops depend on neither, and must match it exactly.
            try {
                golem.workshopStep(level);
                golem.workStep(level, owner);
            } finally {
                clear();
            }
            drain(kit.cargo, repair).forEach((item, count) -> real.merge(item, count, Long::sum));
        });
        h.succeedWhen(() -> {
            h.assertTrue(tick[0] >= ticks, "still running");
            long cuts = forge.xp(FORGING);
            h.assertTrue(cuts == fast.get("forge.forging"), "real ticks cut " + cuts + " times, the fast run " + fast.get("forge.forging"));
            for (var item : FORGE_ITEMS)
                h.assertTrue(real.getOrDefault(item, 0L) == fast.get("stored." + item),
                        "real ticks stored " + real.getOrDefault(item, 0L) + " " + item + ", the fast run " + fast.get("stored." + item));
        });
    }

    /**
     * The held cadence assumes the server accepts a stroke as soon as the client's progress reaches one. Start and stop
     * a real break through the server's own packet handler with its game-mode clock ticking, at the modelled tick.
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void theServerAcceptsStrokesAtTheModelledHeldCadence(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "Calibrate"));
        p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        p.setOnGround(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StartContent.STONE_HAMMER.get()));
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        float progress = level.getBlockState(pos).getDestroyProgress(p, level, pos);
        int breakTicks = heldStrokeTicks(progress) - 6;
        h.assertTrue(progress < 1 && breakTicks > 1, "a Stone Hammer should take several ticks on a forge: " + progress);
        int sequence = 0;
        for (int stroke = 1; stroke <= 3; stroke++) {
            p.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, Direction.SOUTH,
                    level.getMaxBuildHeight(), ++sequence);
            for (int t = 0; t < breakTicks; t++) p.gameMode.tick();
            p.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK, Direction.SOUTH,
                    level.getMaxBuildHeight(), ++sequence);
            h.assertTrue(forge.xp(FORGING) == stroke, "the server refused stroke " + stroke + " after " + breakTicks + " ticks");
            for (int t = 0; t < 6; t++) p.gameMode.tick();
        }
        h.succeed();
    }
}
