package dev.zythis.coppermine;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Integration at the chamber boundary, including live reload, actual shots and deterministic settlement. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CartridgeConservationGameTests {
    // The first eight native random draws are below .25, including wear and pellet angle draws.
    private static final long FAVORABLE = 35267;

    private static void train(GameTestHelper h, ServerPlayer player) {
        Copperline.child(Copperline.data(player), "Marksmanship").putLong("Marks", 5000);
        for (int i = 0; i < 2; i++)
            h.assertTrue(SkillTrees.purchase(player, "marksmanship_ballistics").success(), "missing Ballistics");
        for (int i = 1; i <= 5; i++) {
            var result = SkillTrees.purchase(player, "marksmanship_conservation");
            h.assertTrue(result.success() && Math.abs(SkillTrees.value(player, "marksmanship_conservation") - .05 * i) < 1e-8,
                "bad conservation rank " + i + " " + result.message());
        }
    }

    private static ItemStack fitted(GameTestHelper h, ItemStack gun, Item fitting) {
        var plan = PistolProgression.plan(gun, new ItemStack(fitting), false);
        h.assertTrue(plan.status() == ToolmakingMenu.PISTOL_FIT, "fitting refused " + plan.status());
        return plan.result();
    }

    private static ItemStack restored(ServerPlayer player, ItemStack gun) {
        return ItemStack.parse(player.registryAccess(), gun.save(player.registryAccess())).orElseThrow();
    }

    private static ItemStack named(FlintlockRound round) {
        var stack = round.stack();
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Workshop " + round.key()));
        return stack;
    }

    private static int count(ServerPlayer player, ItemStack example) {
        return player.getInventory().countItem(example.getItem());
    }

    @GameTest(template = "test_room")
    public static void paidBeltCartridgeReturnsToSurvivalShooterAfterWeaponHandoff(GameTestHelper h) {
        var loader = FlintlockGameTests.actor(h, "Loader");
        var shooter = FlintlockGameTests.actor(h, "Shooter");
        var round = named(FlintlockRound.IRON);
        var gun = FlintlockGameTests.equip(loader);
        FlintlockGameTests.belt(h, loader, round.copy());
        FlintlockGameTests.reload(h, loader);
        h.assertTrue(FlintlockPistol.count(loader, FlintlockRound.IRON) == 0, "belt did not pay");
        loader.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var handed = restored(loader, gun);
        shooter.setItemInHand(InteractionHand.MAIN_HAND, handed);
        train(h, shooter);
        long marks = MarksmanshipSkill.marks(shooter);
        shooter.getRandom().setSeed(FAVORABLE);
        FlintlockGameTests.fire(h, shooter).discard();
        h.assertTrue(count(shooter, round) == 1 && shooter.getInventory().items.stream().anyMatch(s -> ItemStack.matches(s, round))
            && FlintlockPistol.count(loader, FlintlockRound.IRON) == 0, "wrong owner, amount or components on conserved miss");
        h.assertTrue(FlintlockPistol.reloadTicks(handed) == 50 && handed.getDamageValue() == 1
            && shooter.getCooldowns().isOnCooldown(handed.getItem()) && MarksmanshipSkill.marks(shooter) == marks
            && PistolProgression.experience(handed) == 0, "conservation changed cadence, wear or practice");
        CartridgeConservation.discharge(shooter, handed, 1, 1);
        h.assertTrue(count(shooter, round) == 1, "empty chamber replayed a saved receipt");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void allPhysicalCartridgesKeepComponentsAndSolarCannotReturn(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Metal");
        var gun = FlintlockGameTests.equip(player);
        var data = PistolProgression.data(gun);
        data.putString("Core", "minecraft:netherite_ingot");
        data.putLong("Practice", PistolProgression.threshold(10));
        PistolProgression.write(gun, data);
        int tested = 0;
        for (var kind : FlintlockRound.values()) {
            if (!kind.carried()) continue;
            var item = named(kind);
            player.setItemInHand(InteractionHand.OFF_HAND, item.copy());
            h.assertTrue(CartridgeConservation.load(player, gun) && player.getOffhandItem().isEmpty(), "failed offhand " + kind);
            CartridgeConservation.discharge(player, gun, 1, 1);
            h.assertTrue(count(player, item) == 1 && player.getInventory().items.stream().anyMatch(s -> ItemStack.matches(s, item)),
                "failed exact recovery " + kind);
            h.assertTrue(CartridgeConservation.load(player, gun), "could not reuse a saved " + kind);
            CartridgeConservation.discharge(player, gun, 1, 0);
            h.assertTrue(count(player, item) == 0, "zero chance still refunded " + kind);
            tested++;
        }
        var solar = fitted(h, gun, FlintlockContent.FOCUS.get());
        PistolProgression.addCharge(solar, PistolProgression.BEAM_COST);
        PistolProgression.select(solar, FlintlockRound.SOLAR);
        h.assertTrue(tested == 13 && CartridgeConservation.load(player, solar), "missing solar or physical kind");
        CartridgeConservation.discharge(player, solar, 1, 1);
        h.assertTrue(PistolProgression.charge(solar) == 0 && count(player, FlintlockRound.SOLAR.stack()) == 0,
            "conservation returned a beam or energy");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void freeLegacyAndSubstitutedLoadsCannotBorrowAPaidReceipt(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Mixed");
        var gun = FlintlockGameTests.equip(player);
        var data = PistolProgression.data(gun);
        data.putLong("Practice", PistolProgression.threshold(10));
        PistolProgression.write(gun, data);
        gun = fitted(h, gun, FlintlockContent.MAGAZINE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        var item = named(FlintlockRound.IRON);
        gun.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(List.of(item.copy())));
        player.getInventory().setItem(1, item.copy());
        player.getAbilities().instabuild = true;
        h.assertTrue(CartridgeConservation.load(player, gun) && count(player, item) == 1, "free chamber charged player");
        player.getAbilities().instabuild = false;
        h.assertTrue(CartridgeConservation.load(player, gun) && count(player, item) == 0, "last seat not paid");
        gun = restored(player, gun);
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        CartridgeConservation.discharge(player, gun, 2, 1);
        h.assertTrue(count(player, item) == 0 && FlintlockPistol.rounds(gun) == 1, "free or legacy seat paid out");
        CartridgeConservation.discharge(player, gun, 1, 1);
        h.assertTrue(count(player, item) == 1, "legitimate trailing receipt did not advance");
        h.assertTrue(CartridgeConservation.load(player, gun), "reload failed");
        gun.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(List.of(FlintlockRound.IRON.stack())));
        CartridgeConservation.discharge(player, gun, 1, 1);
        h.assertTrue(count(player, item) == 0, "receipt applied to a different component set");
        player.getInventory().setItem(1, item.copy());
        h.assertTrue(CartridgeConservation.load(player, gun), "reload before creative transition failed");
        player.getAbilities().instabuild = true;
        CartridgeConservation.discharge(player, gun, 1, 1);
        player.getAbilities().instabuild = false;
        h.assertTrue(count(player, item) == 0 && !CartridgeConservation.waiting(player), "creative fire made supplies");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void blockedConservationPersistsOnceForTheShooter(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Wait");
        var gun = FlintlockGameTests.equip(player);
        var round = named(FlintlockRound.FROST);
        player.getInventory().setItem(1, round.copy());
        h.assertTrue(CartridgeConservation.load(player, gun), "frost load failed");
        for (int i = 1; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        CartridgeConservation.discharge(player, gun, 1, 1);
        CartridgeConservation.retry(player);
        h.assertTrue(CartridgeConservation.waiting(player) && count(player, round) == 0, "full inventory lost the waiting return");
        var next = CopperlineGameTests.actor(h.getLevel(), player.getGameProfile());
        next.getPersistentData().put(Player.PERSISTED_NBT_TAG, player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).copy());
        next.getAbilities().instabuild = true;
        CartridgeConservation.retry(next);
        h.assertTrue(CartridgeConservation.waiting(next), "creative transition removed a deferred round");
        next.getAbilities().instabuild = false;
        CartridgeConservation.retry(next);
        CartridgeConservation.retry(next);
        h.assertTrue(!CartridgeConservation.waiting(next) && count(next, round) == 1
            && next.getInventory().items.stream().anyMatch(s -> ItemStack.matches(s, round)), "retry duplicated or changed the saved item");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void rejectedAndPartialShotgunLaunchOnlyRefundsSpentShells(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Double");
        train(h, player);
        var gun = fitted(h, ClockworkShotgunGameTests.shotgun(64), FlintlockContent.DOUBLE_BARREL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        var first = named(FlintlockRound.IRON);
        var last = named(FlintlockRound.SHOCK);
        player.getInventory().setItem(1, first.copy());
        player.getInventory().setItem(2, last.copy());
        h.assertTrue(CartridgeConservation.load(player, gun) && CartridgeConservation.load(player, gun), "double load failed");
        player.setShiftKeyDown(true);
        int[] accepted = { 0 };
        Consumer<EntityJoinLevelEvent> refuse = event -> {
            if (event.getEntity() instanceof FlintlockShot shell && shell.getOwner() == player && accepted[0]-- <= 0)
                event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, refuse);
        try {
            var before = gun.copy();
            gun.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            h.assertTrue(ItemStack.matches(before, gun) && count(player, first) + count(player, last) == 0,
                "rejected launch changed payment or gun");
            accepted[0] = 1;
            player.getRandom().setSeed(FAVORABLE);
            gun.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            h.assertTrue(FlintlockPistol.rounds(gun) == 1 && ItemStack.matches(FlintlockPistol.chamber(gun).getFirst(), last)
                && gun.getDamageValue() == 1 && count(player, first) == 1 && count(player, last) == 0,
                "pellets or refused second launch changed settlement");
        } finally {
            NeoForge.EVENT_BUS.unregister(refuse);
        }
        CartridgeConservation.discharge(player, gun, 1, 1);
        h.assertTrue(count(player, last) == 1, "rejected shell lost its receipt");
        h.succeed();
    }

    @GameTest(template = "works_lot")
    public static void mergedBlastConservesBothPaidChambersToAnAcceptingBelt(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Blast");
        var at = h.absolutePos(new BlockPos(12, 4, 8));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        train(h, player);
        var gun = fitted(h, ClockworkShotgunGameTests.shotgun(64), FlintlockContent.DOUBLE_BARREL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        var belt = FlintlockGameTests.belt(h, player, named(FlintlockRound.BLAST).copyWithCount(2));
        var data = BeltContent.read(belt);
        data.putInt("FilterMode", 0);
        BeltContent.write(belt, data);
        for (int i = 1; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        h.assertTrue(CartridgeConservation.load(player, gun) && CartridgeConservation.load(player, gun)
            && FlintlockPistol.count(player, FlintlockRound.BLAST) == 0, "unpaid blast");
        player.setShiftKeyDown(true);
        player.getRandom().setSeed(FAVORABLE);
        gun.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
        h.assertTrue(!FlintlockPistol.loaded(gun) && gun.getDamageValue() == 2
            && FlintlockPistol.count(player, FlintlockRound.BLAST) == 2 && !CartridgeConservation.waiting(player),
            "a merged blast did not spend and conserve two paid rounds independently");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void automaticBeltPaymentCanBeConservedOnceAfterReopening(GameTestHelper h) {
        var player = FlintlockGameTests.actor(h, "Auto");
        var pistol = FlintlockGameTests.equip(player);
        var data = PistolProgression.data(pistol);
        data.putLong("Practice", PistolProgression.threshold(10));
        PistolProgression.write(pistol, data);
        var gun = fitted(h, pistol, FlintlockContent.LOADER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        var item = named(FlintlockRound.PIERCING);
        FlintlockGameTests.belt(h, player, item.copy());
        FlintlockPistol.autoLoad(player, gun);
        h.assertTrue(!FlintlockPistol.loaded(gun) && FlintlockPistol.count(player, FlintlockRound.PIERCING) == 1, "preview took a round");
        h.runAfterDelay(FlintlockPistol.reloadTicks(gun) + 1, () -> {
            FlintlockPistol.autoLoad(player, gun);
            h.assertTrue(FlintlockPistol.loaded(gun) && FlintlockPistol.count(player, FlintlockRound.PIERCING) == 0, "auto-load cost");
            var loaded = restored(player, gun);
            player.setItemInHand(InteractionHand.MAIN_HAND, loaded);
            CartridgeConservation.discharge(player, loaded, 1, 1);
            h.assertTrue(count(player, item) == 1 && !FlintlockPistol.loaded(loaded), "automatic refund bypassed reload");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void independentConservationRollsMatchFiveRanksAndDoubleBlastOdds(GameTestHelper h) {
        var random = RandomSource.create(376);
        int samples = 65536;
        for (int rank = 1; rank <= 5; rank++) {
            double p = .05 * rank;
            int[] results = new int[3];
            for (int i = 0; i < samples; i++) {
                int saved = (CartridgeConservation.saves(random, p) ? 1 : 0) + (CartridgeConservation.saves(random, p) ? 1 : 0);
                results[saved]++;
            }
            double[] expected = { (1-p)*(1-p), 2*p*(1-p), p*p };
            for (int i = 0; i < results.length; i++)
                h.assertTrue(Math.abs(results[i] / (double) samples - expected[i]) < .01, "bad double-shot rate at rank " + rank);
        }
        h.succeed();
    }
}
