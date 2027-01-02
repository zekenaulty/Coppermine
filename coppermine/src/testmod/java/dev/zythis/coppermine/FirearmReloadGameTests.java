package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #998: both guns' loading curve, hand against Auto-Loader, and how Marksmanship eases walking while loading. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FirearmReloadGameTests {
    private static final String BATCH = "firearm_reload";
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final net.minecraft.world.item.Item[] CORES = {Items.COPPER_INGOT, Items.IRON_INGOT, Items.DIAMOND, Items.NETHERITE_INGOT};

    private static ItemStack gun(boolean shotgun, int rank, int tier, boolean action, int haste) {
        var gun = new ItemStack(shotgun ? FlintlockContent.SHOTGUN.get() : FlintlockContent.PISTOL.get());
        var data = new CompoundTag();
        data.putLong("Practice", PistolProgression.threshold(rank));
        data.putString("Core", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(CORES[tier]).toString());
        var fittings = new CompoundTag();
        if (action) fittings.putBoolean(PistolProgression.Fitting.ACTION.key(), true);
        data.put("Fittings", fittings);
        var treatments = new CompoundTag();
        treatments.putInt(OmniTreatment.Treatment.HASTE.getSerializedName(), haste);
        data.put("Treatments", treatments);
        PistolProgression.write(gun, data);
        return gun;
    }

    /** The loading time before this change, in ticks. */
    private static int former(boolean shotgun, int rank, int tier, boolean action, int haste) {
        int base = 50 - 5 * tier - rank - (action ? 8 : 0);
        return Math.max(10, Math.round(base * (1 - .08f * haste) * (shotgun ? 1.4f : 1)));
    }

    /** Every rank, core tier, Action and Haste level: fresh targets met, the finished gun unchanged, nothing slower than before. */
    @GameTest(template = "test_room", batch = BATCH)
    public static void loadingStartsFasterAndEndsWhereItDid(GameTestHelper h) {
        for (boolean shotgun : new boolean[] {false, true}) {
            var label = shotgun ? "shotgun" : "pistol";
            h.assertTrue(FlintlockPistol.reloadTicks(gun(shotgun, 0, 0, false, 0)) == (shotgun ? 50 : 35), label + " fresh load");
            for (int haste = 0; haste <= 5; haste++) {
                var done = gun(shotgun, 10, 3, true, haste);
                h.assertTrue(PistolProgression.rank(done) == 10 && PistolProgression.tier(done) == 3 && PistolProgression.treatment(done, OmniTreatment.Treatment.HASTE) == haste
                    && FlintlockPistol.reloadTicks(done) == former(shotgun, 10, 3, true, haste), label + " finished gun with Haste " + haste + " loads in "
                    + FlintlockPistol.reloadTicks(done) + ", was " + former(shotgun, 10, 3, true, haste));
                for (int tier = 0; tier <= 3; tier++) for (int rank = 0; rank <= 10; rank++) for (boolean action : new boolean[] {false, true}) {
                    int now = FlintlockPistol.reloadTicks(gun(shotgun, rank, tier, action, haste));
                    var build = label + " rank " + rank + " tier " + tier + (action ? " Action" : "") + " Haste " + haste + ": " + now;
                    h.assertTrue(now <= former(shotgun, rank, tier, action, haste), build + " is slower than before");
                    if (rank > 0) h.assertTrue(now <= FlintlockPistol.reloadTicks(gun(shotgun, rank - 1, tier, action, haste)), build + " lost speed on ranking up");
                    if (tier > 0) h.assertTrue(now <= FlintlockPistol.reloadTicks(gun(shotgun, rank, tier - 1, action, haste)), build + " lost speed with a better core");
                    if (action) h.assertTrue(now <= FlintlockPistol.reloadTicks(gun(shotgun, rank, tier, false, haste)), build + " lost speed with the Action");
                    if (haste > 0) h.assertTrue(now <= FlintlockPistol.reloadTicks(gun(shotgun, rank, tier, action, haste - 1)), build + " lost speed with Haste");
                }
            }
            for (int[] b : new int[][] {{0, 0, 0, 0}, {2, 1, 0, 0}, {5, 1, 0, 0}, {5, 2, 1, 0}, {10, 2, 0, 0}, {10, 2, 1, 2}, {10, 3, 1, 0}, {10, 3, 1, 5}})
                System.out.printf("[#998] %s rank %d, tier %d, Action %d, Haste %d: %d -> %d ticks%n", label, b[0], b[1], b[2], b[3],
                    former(shotgun, b[0], b[1], b[2] > 0, b[3]), FlintlockPistol.reloadTicks(gun(shotgun, b[0], b[1], b[2] > 0, b[3])));
        }
        h.succeed();
    }

    /** One round by hand and one by Auto-Loader take the same ticks, and a release one tick early loads nothing. */
    @GameTest(template = "test_room", timeoutTicks = 200, batch = BATCH)
    public static void handAndAutoLoaderTakeTheSameTime(GameTestHelper h) {
        var hands = new java.util.ArrayList<Runnable>();
        int longest = 0;
        for (boolean shotgun : new boolean[] {false, true}) for (boolean grown : new boolean[] {false, true}) {
            var label = (shotgun ? "shotgun" : "pistol") + (grown ? " grown" : " young");
            int rank = grown ? 10 : 5, tier = grown ? 3 : 0;
            var manual = gun(shotgun, rank, tier, grown, 0);
            int ticks = FlintlockPistol.reloadTicks(manual);
            longest = Math.max(longest, ticks);
            var player = ClockworkShotgunGameTests.actor(h, new BlockPos(2, 2, 2));
            player.setItemInHand(MAIN, manual);
            player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2));
            player.gameMode.useItem(player, player.level(), manual, MAIN);
            for (int i = 1; i < ticks; i++) player.doTick();
            player.releaseUsingItem();
            h.assertTrue(FlintlockPistol.rounds(manual) == 0, label + " loaded early");
            player.gameMode.useItem(player, player.level(), manual, MAIN);
            for (int i = 0; i < ticks; i++) player.doTick();
            player.releaseUsingItem();
            h.assertTrue(FlintlockPistol.rounds(manual) == 1, label + " did not load by hand in " + ticks);

            var self = gun(shotgun, rank, tier, grown, 0);
            var data = PistolProgression.data(self);
            data.getCompound("Fittings").putBoolean(PistolProgression.Fitting.LOADER.key(), true);
            PistolProgression.write(self, data);
            h.assertTrue(FlintlockPistol.reloadTicks(self) == ticks && FlintlockPistol.autoLoading(self), label + " Auto-Loader changed the time");
            var carrier = ClockworkShotgunGameTests.actor(h, new BlockPos(4, 2, 4));
            carrier.setItemInHand(MAIN, self);
            carrier.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 1));
            long[] begun = {-1};
            boolean[] done = {false};
            h.onEachTick(() -> {
                if (done[0]) return;
                FlintlockPistol.autoLoad(carrier, self);
                long now = h.getLevel().getGameTime();
                if (begun[0] < 0 && FlintlockPistol.loadingProgress(self, now + 1) > 0) begun[0] = now;
                if (FlintlockPistol.rounds(self) == 0) return;
                done[0] = true;
                h.assertTrue(now - begun[0] == ticks, label + " Auto-Loader took " + (now - begun[0]) + ", by hand " + ticks);
            });
            hands.add(() -> h.assertTrue(done[0], label + " Auto-Loader never finished"));
        }
        h.runAfterDelay(longest + 30, () -> { hands.forEach(Runnable::run); h.succeed(); });
    }

    /** Marksmanship raises walking speed only while a gun is being loaded: from Minecraft's 20% to 60%. */
    @GameTest(template = "test_room", timeoutTicks = 60, batch = BATCH)
    public static void marksmanshipEasesTheLoadingWalkAndNothingElse(GameTestHelper h) {
        for (var weapon : java.util.List.of(FlintlockContent.PISTOL.get(), FlintlockContent.SHOTGUN.get())) {
            var player = ClockworkShotgunGameTests.actor(h, new BlockPos(2, 2, 2));
            player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 8));
            player.getInventory().setItem(2, new ItemStack(Items.STICK));
            for (int rank : new int[] {0, 1, 5, 10}) {
                Copperline.child(Copperline.data(player), "Marksmanship").putLong("Marks", MarksmanshipSkill.threshold(rank));
                GeneralSkills.refresh(player);
                var gun = new ItemStack(weapon);
                player.setItemInHand(MAIN, gun);
                walks(h, player, 1, "not loading");
                player.gameMode.useItem(player, player.level(), gun, MAIN);
                h.assertTrue(player.isUsingItem(), "loading did not start");
                walks(h, player, .2 + .04 * rank, "loading at rank " + rank);
                player.releaseUsingItem();
                walks(h, player, 1, "after an early release");
                player.gameMode.useItem(player, player.level(), gun, MAIN);
                player.doTick();
                player.getInventory().selected = 2;
                player.doTick();
                walks(h, player, 1, "after swapping away");
                player.getInventory().selected = 0;
            }
            // Other used items keep Minecraft's slowdown at rank ten.
            for (var other : java.util.List.of(Items.BOW, Items.SHIELD, Items.BREAD)) {
                player.startUsingItem(MAIN);
                player.stopUsingItem();
                player.setItemInHand(MAIN, new ItemStack(other));
                player.startUsingItem(MAIN);
                walks(h, player, .2, "using " + other);
                player.stopUsingItem();
            }
        }
        h.succeed();
    }

    /** The share of walking input left, after Minecraft's own 20% for any used item. */
    private static void walks(GameTestHelper h, ServerPlayer player, double expected, String label) {
        double share = GeneralSkills.useInputScale(player) * (player.isUsingItem() ? .2 : 1);
        h.assertTrue(Math.abs(share - expected) < 1e-5, label + ": walks at " + share + ", expected " + expected);
    }
}
