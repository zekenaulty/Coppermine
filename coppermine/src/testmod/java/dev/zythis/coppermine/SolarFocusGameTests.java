package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #998: the shotgun's solar rays, what they cost, and the belt refinery's Solar Coupler for both guns. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SolarFocusGameTests {
    private static final String BATCH = "solar_focus";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final long COST = PistolProgression.BEAM_COST;

    // ---------------- fixtures ----------------
    /** Rank 10 with a diamond core and a Solar Focus; a shotgun also gets its Double Barrel. */
    private static ItemStack solar(GameTestHelper h, boolean shotgun, long joules) {
        var gun = new ItemStack(shotgun ? FlintlockContent.SHOTGUN.get() : FlintlockContent.PISTOL.get());
        PistolProgression.identify(gun);
        PistolProgression.refresh(gun);
        for (int i = 0; i < 400; i++) PistolProgression.onConfirmedHit(gun, 1);
        h.assertTrue(PistolProgression.plan(gun, new ItemStack(FlintlockContent.FOCUS.get()), false).status() == ToolmakingMenu.PISTOL_CORE,
            "a copper core took a Solar Focus");
        var plan = ToolmakingMenu.quote(gun, new ItemStack(Items.DIAMOND, ToolmakingMenu.QUOTE_UNITS), null, true, true, true);
        h.assertTrue(!plan.result().isEmpty(), "the diamond core was refused: " + plan.status());
        gun = ClockworkShotgunGameTests.fitted(h, plan.result(), new ItemStack(FlintlockContent.FOCUS.get()));
        if (shotgun) gun = ClockworkShotgunGameTests.fitted(h, gun, new ItemStack(FlintlockContent.DOUBLE_BARREL.get()));
        h.assertTrue(PistolProgression.laser(gun) && PistolProgression.charge(gun) == 0, "the Solar Focus did not fit empty");
        PistolProgression.addCharge(gun, joules);
        return gun;
    }

    private static float ray(ItemStack gun) { return share(gun, FlintlockRound.SOLAR); }

    private static float share(ItemStack gun, FlintlockRound round) {
        return (PistolProgression.damage(gun) + round.bonus) * ClockworkShotgun.PELLET_SHARE;
    }

    /** Seats one round through the paid path without player ticks, whose glowstone trickle would blur what it cost. */
    private static void seat(GameTestHelper h, ServerPlayer player, ItemStack gun, int charges, String label) {
        long before = PistolProgression.charge(gun);
        h.assertTrue(CartridgeConservation.load(player, gun) && PistolProgression.charge(gun) == before - charges * COST,
            label + ": " + before + " J became " + PistolProgression.charge(gun) + " J");
    }

    private static void close(GameTestHelper h, double expected, double actual, String label) {
        System.out.printf("[#998] %s: predicted %.2f, measured %.2f%n", label, expected, actual);
        h.assertTrue(Math.abs(actual - expected) < .05, label + " dealt " + actual + " of " + expected);
    }

    private static boolean starts(ServerPlayer player, ItemStack gun) {
        for (int tick = 0; tick < FlintlockPistol.SHOT_ANIMATION_TICKS; tick++) player.getCooldowns().tick();
        player.gameMode.useItem(player, player.level(), gun, MAIN);
        boolean using = player.isUsingItem();
        player.stopUsingItem();
        return using;
    }

    // ---------------- the scattergun ----------------
    @GameTest(template = "works_lot", timeoutTicks = 100, batch = BATCH)
    public static void aShotgunChargesSelectsAndKeepsASolarFocus(GameTestHelper h) {
        var player = ClockworkShotgunGameTests.actor(h, new BlockPos(12, 2, 1));
        var gun = solar(h, true, 0);
        player.setItemInHand(MAIN, gun);
        FlintlockPistol.solarCharge(player, gun);
        h.assertTrue(PistolProgression.charge(gun) >= PistolProgression.CORE_WATTS, "the glowstone core did not charge a shotgun");

        var cellPos = h.absolutePos(new BlockPos(10, 2, 2));
        h.getLevel().setBlockAndUpdate(cellPos, SolarThermalContent.THERMAL_CELL.get().defaultBlockState());
        var cell = (ThermalStore) h.getLevel().getBlockEntity(cellPos);
        cell.insertJoules(100_000);
        player.setShiftKeyDown(true);
        long before = PistolProgression.charge(gun);
        gun.useOn(new UseOnContext(player, MAIN, new BlockHitResult(Vec3.atCenterOf(cellPos), Direction.UP, cellPos, false)));
        h.assertTrue(PistolProgression.charge(gun) == before + 100_000 && cell.storedJoules() == 0, "a shotgun did not draw a cell's stored heat");
        player.setShiftKeyDown(false);

        // The wheel reaches solar fire beside ordinary rounds, and the choice and heat survive a save.
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 4));
        h.assertTrue(FlintlockPistol.choices(player, gun).equals(List.of(FlintlockRound.IRON, FlintlockRound.SOLAR)),
            "the wheel offers " + FlintlockPistol.choices(player, gun));
        for (int i = 0; i < 3 && PistolProgression.selected(gun) != FlintlockRound.SOLAR; i++) FlintlockPistol.cycleRound(player, 1);
        h.assertTrue(PistolProgression.selected(gun) == FlintlockRound.SOLAR, "the wheel never chose solar fire");
        ClockworkShotgunGameTests.load(h, player, gun);
        var saved = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) gun.save(h.getLevel().registryAccess()));
        h.assertTrue(ItemStack.matches(saved, gun) && FlintlockRound.of(FlintlockPistol.chamber(saved).getFirst()) == FlintlockRound.SOLAR
            && PistolProgression.charge(saved) == PistolProgression.charge(gun) && PistolProgression.selected(saved) == FlintlockRound.SOLAR
            && FlintlockAppearance.of(saved, false, 0, 0, 0).parts().containsAll(List.of("laser", "double")),
            "a saved shotgun lost its beam, heat, choice or look");
        h.assertTrue(player.getInventory().getItem(1).getCount() == 4, "seating a beam spent a cartridge");
        h.succeed();
    }

    /** One 20 kJ charge per barrel, paid when it is seated. */
    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void eachBarrelSpendsOneChargeAndFiresSixRays(GameTestHelper h) {
        var player = ClockworkShotgunGameTests.actor(h, new BlockPos(12, 2, 1));
        var target = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 4), 1000);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 4));

        // Empty: nothing seats, and the cartridges beside it are left alone.
        var gun = solar(h, true, COST - 1);
        PistolProgression.select(gun, FlintlockRound.SOLAR);
        player.setItemInHand(MAIN, gun);
        h.assertTrue(!starts(player, gun) && !FlintlockPistol.loaded(gun) && PistolProgression.charge(gun) == COST - 1
            && player.getInventory().getItem(1).getCount() == 4, "a shotgun one joule short loaded something");

        // One charge: one barrel, then nothing for the second.
        gun = solar(h, true, COST);
        PistolProgression.select(gun, FlintlockRound.SOLAR);
        player.setItemInHand(MAIN, gun);
        seat(h, player, gun, 1, "one barrel");
        player.setShiftKeyDown(true);
        h.assertTrue(!starts(player, gun) && FlintlockPistol.rounds(gun) == 1, "a second barrel loaded without a charge");
        player.setShiftKeyDown(false);
        float expected = 6 * ray(gun), health = target.getHealth();
        long marks = MarksmanshipSkill.marks(player);
        ClockworkShotgunGameTests.fire(h, player, gun);
        close(h, expected, health - target.getHealth(), "solar shotgun, one barrel, six rays of " + expected / 6);
        h.assertTrue(ClockworkShotgunGameTests.shells(player).isEmpty() && !FlintlockPistol.loaded(gun) && gun.getDamageValue() == 1,
            "the rays flew as a slug, or one barrel cost more than one wear");
        h.assertTrue(MarksmanshipSkill.marks(player) == marks + 4, "six rays on one creature trained more than once");

        // Two charges: both barrels, twelve rays, one hit.
        PistolProgression.addCharge(gun, 2 * COST - PistolProgression.charge(gun));
        for (int i = 0; i < 2; i++) seat(h, player, gun, 1, "both barrels");
        player.setShiftKeyDown(true);
        h.assertTrue(PistolProgression.charge(gun) == 0, "two barrels did not spend exactly two charges");
        long stored = PistolProgression.charge(gun);
        target.invulnerableTime = 0;
        expected = 12 * ray(gun);
        health = target.getHealth();
        ClockworkShotgunGameTests.fire(h, player, gun);
        close(h, expected, health - target.getHealth(), "solar shotgun, both barrels, twelve rays");
        h.assertTrue(PistolProgression.charge(gun) == stored && !FlintlockPistol.loaded(gun) && gun.getDamageValue() == 3,
            "firing paid again, or left a barrel loaded");

        // A cartridge in one barrel and a beam in the other: each pays its own way.
        PistolProgression.addCharge(gun, COST);
        PistolProgression.select(gun, FlintlockRound.IRON);
        seat(h, player, gun, 0, "an iron round");
        h.assertTrue(player.getInventory().getItem(1).getCount() == 3, "an iron round did not spend exactly one cartridge");
        PistolProgression.select(gun, FlintlockRound.SOLAR);
        seat(h, player, gun, 1, "the second barrel's beam");
        h.assertTrue(player.getInventory().getItem(1).getCount() == 3, "the beam spent a cartridge");
        target.invulnerableTime = 0;
        expected = 6 * ray(gun) + 6 * share(gun, FlintlockRound.IRON);
        health = target.getHealth();
        ClockworkShotgunGameTests.fire(h, player, gun);
        close(h, expected, health - target.getHealth(), "one iron barrel and one solar barrel");

        // Letting go early, or swapping away with a beam seated, neither spends nor loses a charge.
        PistolProgression.addCharge(gun, 2 * COST);
        stored = PistolProgression.charge(gun);
        starts(player, gun);
        h.assertTrue(PistolProgression.charge(gun) == stored && !FlintlockPistol.loaded(gun), "an abandoned reload spent heat");
        seat(h, player, gun, 1, "the last beam");
        stored = PistolProgression.charge(gun);
        player.getInventory().selected = 2;
        player.getInventory().selected = 0;
        PistolProgression.select(gun, FlintlockRound.IRON);
        h.assertTrue(PistolProgression.charge(gun) == stored && FlintlockRound.of(FlintlockPistol.chamber(gun).getFirst()) == FlintlockRound.SOLAR,
            "swapping away or choosing another round changed the seated beam");
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void raysStopAtCoverSplitBetweenTargetsAndEndAtTheirReach(GameTestHelper h) {
        var player = ClockworkShotgunGameTests.actor(h, new BlockPos(12, 2, 1));
        var gun = solar(h, true, PistolProgression.CHARGE_CAPACITY);
        PistolProgression.select(gun, FlintlockRound.SOLAR);
        player.setItemInHand(MAIN, gun);

        // Two zombies side by side share one barrel's six rays, each hit once.
        var left = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 7), 1000);
        var right = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 7), 1000);
        left.setPos(left.getX() - .31, left.getY(), left.getZ());
        right.setPos(right.getX() + .31, right.getY(), right.getZ());
        float ray = ray(gun);
        ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        float first = (1000 - left.getHealth()) / ray, second = (1000 - right.getHealth()) / ray;
        System.out.printf("[#998] split target: %.2f and %.2f rays%n", first, second);
        h.assertTrue(first > .9 && second > .9 && first + second < 6.01 && Math.abs(first - Math.round(first)) < .01
            && Math.abs(second - Math.round(second)) < .01, "one barrel split as " + first + " and " + second + " rays");
        left.discard();
        right.discard();

        // A wall takes every ray.
        var hidden = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 7), 1000);
        var wall = new ArrayList<BlockPos>();
        for (int x = 9; x <= 15; x++) for (int y = 2; y <= 6; y++) wall.add(h.absolutePos(new BlockPos(x, y, 5)));
        for (var at : wall) h.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        h.assertTrue(hidden.getHealth() == 1000, "a ray passed through a wall");
        for (var at : wall) h.getLevel().removeBlock(at, false);
        hidden.discard();

        // At 22 blocks only the centre ray lands; past 24 none does, unlike the pistol's beam.
        var far = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 23), 1000);
        ray = ray(gun);
        ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        close(h, ray, 1000 - far.getHealth(), "the centre ray at 22 blocks");
        far.discard();
        var beyond = ClockworkShotgunGameTests.zombie(h, new BlockPos(12, 2, 27), 1000);
        ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        h.assertTrue(beyond.getHealth() == 1000, "a shotgun ray reached past 24 blocks");

        var pistol = solar(h, false, COST);
        PistolProgression.select(pistol, FlintlockRound.SOLAR);
        player.setItemInHand(MAIN, pistol);
        float beam = PistolProgression.damage(pistol) + FlintlockRound.SOLAR.bonus;
        ClockworkShotgunGameTests.load(h, player, pistol);
        ClockworkShotgunGameTests.fire(h, player, pistol);
        var flying = ClockworkShotgunGameTests.shells(player);
        h.assertTrue(flying.size() == 1, "the pistol fired " + flying.size() + " beams");
        for (int i = 0; i < 60 && !flying.getFirst().isRemoved(); i++) flying.getFirst().tick();
        close(h, beam, 1000 - beyond.getHealth(), "the pistol's single beam at 26 blocks");
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 200, batch = BATCH)
    public static void raysAddUpOnDragonPartsBreakCrystalsAndCreditOneFlyingKill(GameTestHelper h) {
        var player = FirearmBossDamageGameTests.shooter(h);
        var gun = solar(h, true, PistolProgression.CHARGE_CAPACITY);
        PistolProgression.select(gun, FlintlockRound.SOLAR);
        player.setItemInHand(MAIN, gun);
        player.setShiftKeyDown(true);

        var at = h.absolutePos(new BlockPos(12, 40, 10));
        var crystal = new EndCrystal(h.getLevel(), at.getX() + .5, at.getY(), at.getZ() + .5);
        h.assertTrue(h.getLevel().addFreshEntity(crystal), "the crystal did not enter the level");
        FirearmBossDamageGameTests.face(player, crystal, 2);
        for (int i = 0; i < 2; i++) ClockworkShotgunGameTests.load(h, player, gun);
        ClockworkShotgunGameTests.fire(h, player, gun);
        h.assertTrue(crystal.isRemoved(), "twelve rays left an End Crystal standing");

        var dragon = FirearmBossDamageGameTests.dragon(h);
        FirearmBossDamageGameTests.face(player, FirearmBossDamageGameTests.part(dragon, "head"), 1);
        float head = pull(h, player, gun, dragon, 12 * ray(gun), "twelve rays into a dragon's head");
        FirearmBossDamageGameTests.renew(dragon);
        // From here the cone is wider than the head, so some rays find the neck behind it or nothing.
        FirearmBossDamageGameTests.face(player, FirearmBossDamageGameTests.part(dragon, "head"), 11);
        float mixed = pull(h, player, gun, dragon, -1, "twelve rays from eleven blocks");
        h.assertTrue(mixed > 2 * ray(gun) && mixed < head - ray(gun), "rays split across dragon parts dealt " + mixed);

        // Killed in flight: one confirmed kill, after the tick, and none for shooting the corpse.
        FirearmBossDamageGameTests.renew(dragon);
        FirearmBossDamageGameTests.face(player, FirearmBossDamageGameTests.part(dragon, "head"), 1);
        dragon.setHealth(20);
        int kills = PistolMastery.kills(gun, EntityType.ENDER_DRAGON);
        for (int i = 0; i < 2; i++) ClockworkShotgunGameTests.load(h, player, gun);
        dragon.invulnerableTime = 0;
        ClockworkShotgunGameTests.fire(h, player, gun);
        h.assertTrue(dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING, "the rays did not defeat a flying dragon");
        h.runAfterDelay(1, () -> {
            h.assertTrue(PistolMastery.kills(gun, EntityType.ENDER_DRAGON) == kills + 1, "a solar kill in flight earned "
                + (PistolMastery.kills(gun, EntityType.ENDER_DRAGON) - kills) + " credits");
            dragon.discard();
            h.succeed();
        });
    }

    private static float pull(GameTestHelper h, ServerPlayer player, ItemStack gun, LivingEntity target, float expected, String label) {
        for (int i = 0; i < 2; i++) ClockworkShotgunGameTests.load(h, player, gun);
        target.invulnerableTime = 0;
        float before = target.getHealth();
        ClockworkShotgunGameTests.fire(h, player, gun);
        if (expected >= 0) close(h, expected, before - target.getHealth(), label);
        else System.out.printf("[#998] %s: measured %.2f%n", label, before - target.getHealth());
        return before - target.getHealth();
    }

    // ---------------- the Solar Coupler ----------------
    private record Worn(ServerPlayer player, ItemStack belt, AdvancedRefineryEntity plant) {}

    private static Worn worn(GameTestHelper h, ItemStack hearth) {
        var work = BeltGolemGameTests.workshop(h);
        var player = work.player();
        var belt = work.belt();
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(BeltContent.COUPLER.get()), player) == 1 && SolarCoupler.installed(belt),
            "a belt refinery refused the Solar Coupler: " + BeltWorkshop.refusal(belt, new ItemStack(BeltContent.COUPLER.get()), player));
        var plant = BeltWorkshop.live(player, belt).refinery();
        if (!hearth.isEmpty()) h.assertTrue(plant.installHearth(hearth), "the belt refused a Solar Hearth");
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.CHEST, belt);
        return new Worn(player, belt, plant);
    }

    /** Belt ticks until {@code gun} holds {@code joules}, without the gun's own glowstone core. */
    private static int ticks(Worn worn, ItemStack gun, long joules, int limit) {
        int ticks = 0;
        while (PistolProgression.charge(gun) < joules && ticks < limit) {
            BeltWorkshop.tick(worn.player);
            ticks++;
        }
        return ticks;
    }

    @GameTest(template = "test_room", timeoutTicks = 200, batch = BATCH)
    public static void theCouplerNeedsARefineryAndFitsOnce(GameTestHelper h) {
        var player = new ProjectTableGameTests.Bench(h).p;
        var part = new ItemStack(BeltContent.COUPLER.get());
        var bare = new ItemStack(BeltContent.BELT.get());
        h.assertTrue(BeltWorkshop.fitting(part) && BeltWorkshop.requiresModule(part) && BeltWorkshop.fit(bare, part, player) == 0
            && !SolarCoupler.installed(bare) && BeltWorkshop.refusal(bare, part, player).contains("Advanced Refinery"),
            "a belt without a refinery took the Coupler");
        var worn = worn(h, ItemStack.EMPTY);
        h.assertTrue(BeltWorkshop.fit(worn.belt, part, worn.player) == 0
            && BeltWorkshop.refusal(worn.belt, part, worn.player).contains("already"), "a second Coupler was swallowed");
        // It survives the workshop's own saves and a reload of the item.
        BeltWorkshop.live(worn.player, worn.belt).changed();
        var saved = ItemStack.parseOptional(h.getLevel().registryAccess(), (net.minecraft.nbt.CompoundTag) worn.belt.save(h.getLevel().registryAccess()));
        h.assertTrue(SolarCoupler.installed(worn.belt) && SolarCoupler.installed(saved), "saving the belt lost its Coupler");
        h.succeed();
    }

    /** Ticks from empty to one round and to a double pull, for each Hearth, and nothing without one. */
    @GameTest(template = "test_room", timeoutTicks = 200, batch = BATCH)
    public static void spareHearthHeatChargesBothGunsAtTheirStatedRates(GameTestHelper h) {
        int[] one = {0, 25, 20, 20};
        for (int tier = 0; tier < SolarThermalContent.HEARTHS.size(); tier++)
            for (boolean shotgun : new boolean[] {false, true}) {
                var worn = worn(h, new ItemStack(SolarThermalContent.HEARTHS.get(tier).get()));
                var gun = solar(h, shotgun, 0);
                worn.player.setItemInHand(MAIN, gun);
                int single = ticks(worn, gun, COST, 400), pair = single + ticks(worn, gun, 2 * COST, 400);
                System.out.printf("[#998] %s, %s on the belt: one charge after %d ticks, two after %d (Coupler alone)%n",
                    shotgun ? "shotgun" : "pistol", worn.plant.hearth.sample().getHoverName().getString(), single, pair);
                h.assertTrue(one[tier] == 0 ? PistolProgression.charge(gun) == 0 : single == one[tier] && pair == 2 * one[tier],
                    "hearth " + tier + " charged one round in " + single + " ticks and two in " + pair);
            }
        // A plain Solar Hearth held at Kindled spares its last kilowatt.
        var capped = SolarThermalContent.HEARTHS.getFirst().get().asItem().getDefaultInstance();
        var data = new net.minecraft.nbt.CompoundTag();
        data.putString("Cap", HeatLevel.KINDLED.getSerializedName());
        capped.set(FanModuleContent.CARGO.get(), net.minecraft.world.item.component.CustomData.of(data));
        var worn = worn(h, capped);
        var gun = solar(h, true, 0);
        worn.player.setItemInHand(MAIN, gun);
        h.assertTrue(ticks(worn, gun, COST, 800) == 400, "a Kindled Solar Hearth should spare 1 kW");
        h.succeed();
    }

    /** One allowance for every gun, and the kiln keeps the heat level and the stored heat it had. */
    @GameTest(template = "test_room", timeoutTicks = 200, batch = BATCH)
    public static void theCouplerCountsHeatOnceAndStopsWithItsSource(GameTestHelper h) {
        var worn = worn(h, new ItemStack(SolarThermalContent.MASTER_HEARTH.get()));
        var hearth = worn.plant.hearth;
        var shotgun = solar(h, true, PistolProgression.CHARGE_CAPACITY - 300);
        var pistol = solar(h, false, 0);
        worn.player.setItemInHand(MAIN, shotgun);
        worn.player.getInventory().setItem(5, pistol);
        long made = (hearth.watts() - SolarThermalNetwork.wattsForLevel(HeatLevel.SEETHING)) / 20;
        BeltWorkshop.tick(worn.player);
        h.assertTrue(PistolProgression.charge(shotgun) == PistolProgression.CHARGE_CAPACITY && PistolProgression.charge(pistol) == 700,
            "the held gun did not fill first, or the guns took more than one allowance: " + PistolProgression.charge(pistol));
        h.assertTrue(hearth.storedJoules() == made - 1_000 && hearth.heatLevel() == HeatLevel.SEETHING,
            "the heat was counted twice: hearth kept " + hearth.storedJoules() + " of " + made);

        // Full guns leave every joule to the hearth, and stored heat is never spent on them.
        PistolProgression.addCharge(pistol, PistolProgression.CHARGE_CAPACITY);
        long stored = hearth.storedJoules();
        BeltWorkshop.tick(worn.player);
        h.assertTrue(hearth.storedJoules() == stored + made, "full guns still drew heat");

        // A plain Solar Hearth drawing on its cells to hold full heat has nothing to spare.
        var small = worn(h, new ItemStack(SolarThermalContent.HEARTH.get()));
        var cell = new ItemStack(SolarThermalContent.REINFORCED_CELL.get());
        var heat = new net.minecraft.nbt.CompoundTag();
        heat.putLong("StoredJoules", 1_000_000);
        cell.set(FanModuleContent.CARGO.get(), net.minecraft.world.item.component.CustomData.of(heat));
        h.assertTrue(small.plant.installThermalCell(cell), "the belt refused a thermal cell");
        var gun = solar(h, true, 0);
        small.player.setItemInHand(MAIN, gun);
        BeltWorkshop.tick(small.player);
        h.assertTrue(small.plant.hearth.heatLevel() == HeatLevel.SEETHING && small.plant.thermalCells.storedJoules() == 1_000_000 - 700
            && PistolProgression.charge(gun) == 0, "the Coupler spent the kiln's stored heat");

        // Stopped, the refinery still has a hot hearth. With the hearth out or the belt off, the guns get nothing.
        PistolProgression.addCharge(pistol, -PistolProgression.CHARGE_CAPACITY);
        var work = BeltWorkshop.live(worn.player, worn.belt);
        if (work.running()) work.toggleRunning();
        BeltWorkshop.tick(worn.player);
        h.assertTrue(PistolProgression.charge(pistol) == 1_000, "a stopped refinery's hearth gave " + PistolProgression.charge(pistol));
        worn.player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        BeltWorkshop.tick(worn.player);
        h.assertTrue(PistolProgression.charge(pistol) == 1_000, "a belt that came off still charged a gun");
        worn.player.setItemSlot(EquipmentSlot.CHEST, worn.belt);
        var removed = BeltWorkshop.live(worn.player, worn.belt).refinery().hearth.remove();
        h.assertTrue(!removed.isEmpty(), "the hearth did not come out");
        BeltWorkshop.tick(worn.player);
        h.assertTrue(PistolProgression.charge(pistol) == 1_000, "a refinery without a hearth still charged a gun");
        // The gun's own core carries on.
        FlintlockPistol.solarCharge(worn.player, pistol);
        h.assertTrue(PistolProgression.charge(pistol) >= 2_000, "the glowstone core stopped");
        h.succeed();
    }

    private static BeltWorkshop twin(GameTestHelper h, ServerPlayer player) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltWorkshopGameTests.socket(belt);
        for (var part : java.util.List.of(AdvancedWorksContent.REFINERY_ITEM.get(), BeltContent.COUPLER.get()))
            h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(part), player) == 1, "the second belt refused " + part);
        var work = BeltWorkshop.live(player, belt);
        h.assertTrue(work.refinery().installHearth(new ItemStack(SolarThermalContent.MASTER_HEARTH.get())), "the second belt refused its Hearth");
        work.changed();
        return work;
    }

    /** Joules in a belt's hearth, read through whichever session owns the belt now. */
    private static long stored(ServerPlayer player, ItemStack belt) { return BeltWorkshop.live(player, belt).refinery().hearth.storedJoules(); }

    /** One belt worn and its twin offhand: the worn one alone pays for each joule, through a swap, a removal and a full Focus. */
    @GameTest(template = "test_room", timeoutTicks = 200, batch = BATCH)
    public static void onlyTheWornBeltFeedsAGunWhenASecondIsHeld(GameTestHelper h) {
        for (boolean shotgun : new boolean[] {false, true}) {
            var label = shotgun ? "shotgun: " : "pistol: ";
            var worn = worn(h, new ItemStack(SolarThermalContent.MASTER_HEARTH.get()));
            var player = worn.player;
            var a = worn.belt;
            var b = twin(h, player).belt();
            h.assertTrue(!BeltContent.read(a).getUUID("BeltId").equals(BeltContent.read(b).getUUID("BeltId")), "the belts share an identity");
            long made = (worn.plant.hearth.watts() - SolarThermalNetwork.wattsForLevel(HeatLevel.SEETHING)) / 20;
            var gun = solar(h, shotgun, 0);
            player.setItemInHand(MAIN, gun);

            // A alone, then A with B held: the same rate, and nothing from B.
            for (int i = 0; i < 5; i++) BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == 5_000 && stored(player, a) == 5 * (made - 1_000), label + "one worn belt did not balance");
            player.setItemInHand(InteractionHand.OFF_HAND, b);
            var held = b.copy();
            for (int i = 0; i < 5; i++) BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == 10_000 && stored(player, a) == 10 * (made - 1_000), label + "a held belt changed the worn one's rate");
            h.assertTrue(ItemStack.matches(held, b) && stored(player, b) == 0, label + "the held belt ran too");

            // Swapped with the Focus half charged, B pays from its first tick and A stops.
            player.setItemSlot(EquipmentSlot.CHEST, b);
            player.setItemInHand(InteractionHand.OFF_HAND, a);
            for (int i = 0; i < 5; i++) BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == 15_000 && stored(player, b) == 5 * (made - 1_000)
                && stored(player, a) == 10 * (made - 1_000), label + "the swap drew twice, from the old belt or not at all: gun "
                + PistolProgression.charge(gun) + ", worn " + stored(player, b) + ", held " + stored(player, a));

            // A seated round keeps what it was paid; only the remaining 5 kJ of room is filled and the rest stays in B.
            PistolProgression.addCharge(gun, PistolProgression.CHARGE_CAPACITY - 15_300);
            BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == PistolProgression.CHARGE_CAPACITY && stored(player, b) == 6 * made - 5_300,
                label + "a nearly full Focus did not return the rest to its belt");
            seat(h, player, gun, 1, label + "after a full Focus");
            long after = PistolProgression.charge(gun), heat = stored(player, b);
            h.assertTrue(after == PistolProgression.CHARGE_CAPACITY - COST, label + "seating a round cost " + (PistolProgression.CHARGE_CAPACITY - after));
            BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == after + 1_000 && stored(player, b) == heat + made - 1_000, label + "a seated round upset the count");

            // With nothing worn, the held belt's workshop runs on but its Coupler does not.
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            long idle = stored(player, a);
            BeltWorkshop.tick(player);
            h.assertTrue(PistolProgression.charge(gun) == after + 1_000, label + "a belt in the offhand charged the gun with none worn");
            h.assertTrue(stored(player, a) == idle + made, label + "the held belt lost heat that no gun received");
            FlintlockPistol.solarCharge(player, gun);
            h.assertTrue(PistolProgression.charge(gun) >= after + 2_000, label + "the gun's own core stopped");
        }
        h.succeed();
    }
}
