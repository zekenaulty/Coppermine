package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native paid shots, combat events and service transactions qualify each physical pistol's slaying record. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PistolMasteryGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "PistolSlayer"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
        player.setYRot(0); player.setXRot(0); player.getFoodData().setFoodLevel(17);
        return player;
    }

    private static ItemStack pistol(ServerPlayer player) {
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol); PistolProgression.refresh(pistol);
        player.setItemInHand(MAIN, pistol);
        return pistol;
    }

    private static void seed(ItemStack pistol, EntityType<?> type, int kills) {
        for (int i = 0; i < kills; i++) PistolMastery.recordKill(pistol, type);
    }

    private static <T extends Mob> T target(GameTestHelper h, EntityType<T> type, float health) {
        var target = type.create(h.getLevel()); var at = h.absolutePos(new BlockPos(3, 4, 6));
        target.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        target.setNoAi(true); target.setNoGravity(true); target.setPersistenceRequired();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); target.setHealth(health);
        if (target.getAttribute(Attributes.ARMOR) != null) target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        // Prevent sunlight from becoming an unrelated finisher during deferred death checks.
        target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        h.assertTrue(h.getLevel().addFreshEntity(target), "mastery target did not enter the level");
        return target;
    }

    /** Isolates native damage-event combinations; the first case separately drives a real paid reload and trigger. */
    private static FlintlockShot source(GameTestHelper h, ServerPlayer player, ItemStack pistol) {
        var shot = new FlintlockShot(h.getLevel(), player, pistol);
        shot.setPos(player.getEyePosition()); shot.setNoGravity(true); shot.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(h.getLevel().addFreshEntity(shot), "mastery source did not enter the level");
        return shot;
    }

    private static void hurt(GameTestHelper h, ServerPlayer player, FlintlockShot shot, Mob target, float amount) {
        target.invulnerableTime = 0;
        h.assertTrue(target.hurt(h.getLevel().damageSources().thrown(shot, player), amount), "native pistol-source damage was rejected");
    }

    private static void fly(FlintlockShot shot) {
        shot.setNoGravity(true); shot.setDeltaMovement(new Vec3(0, 0, FlintlockShot.SPEED));
        for (int i = 0; i < 6 && !shot.isRemoved(); i++) shot.tick();
    }

    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .003, message + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void paidBeltShotAwardsOneSpeciesKillAndBothPlayerSkillsToTheirProperOwners(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player);
        var belt = new ItemStack(BeltContent.BELT.get()); var beltData = BeltContent.read(belt); beltData.putInt("Pages", 1);
        var stock = BeltContent.storage(beltData, player.registryAccess());
        h.assertTrue(BeltContent.insert(stock, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2)).isEmpty(), "belt fixture refused ammunition");
        BeltContent.saveStorage(belt, beltData, stock, player.registryAccess());
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else player.setItemInHand(InteractionHand.OFF_HAND, belt);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 7));
        player.giveExperiencePoints(300); int currency = player.totalExperience;
        h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, MAIN).consumesAction() && player.isUsingItem(), "paid reload did not start");
        for (int i = 0; i < FlintlockPistol.reloadTicks(pistol); i++) player.doTick();
        player.releaseUsingItem();
        h.assertTrue(FlintlockPistol.loaded(pistol)
                && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()) == 1
                && player.getInventory().getItem(1).getCount() == 7, "reload did not pay exactly one belt cartridge");
        var target = target(h, EntityType.CREEPER, 1);
        h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, MAIN).consumesAction(), "loaded trigger did not fire");
        var shots = h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(12), s -> s.getOwner() == player);
        h.assertTrue(shots.size() == 1 && !FlintlockPistol.loaded(pistol) && pistol.getDamageValue() == 1, "shot did not consume exactly its paid chamber and wear");
        var shot = shots.getFirst(); var other = new ItemStack(FlintlockContent.PISTOL.get()); PistolProgression.identify(other);
        player.getInventory().setItem(2, pistol); player.setItemInHand(MAIN, other);
        fly(shot);
        h.assertTrue(target.isDeadOrDying() && PistolMastery.kills(pistol, EntityType.CREEPER) == 0,
                "native collision missed, or slaying was paid before death cancellation could finish");
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 1 && PistolMastery.rank(pistol, EntityType.CREEPER) == 1
                    && PistolMastery.kills(other, EntityType.CREEPER) == 0 && PistolMastery.kills(pistol, EntityType.ZOMBIE) == 0,
                    "confirmed kill did not train only the firing pistol and actual species");
            h.assertTrue(PistolProgression.experience(pistol) == 4 && PistolProgression.experience(other) == 0
                    && MarksmanshipSkill.marks(player) == 4 && CombatSkills.marks(player, false) == 12
                    && CombatSkills.marks(player, true) == 0, "one pistol kill duplicated or lost existing player/item practice");
            h.assertTrue(player.totalExperience == currency && pistol.getDamageValue() == 1
                    && player.getInventory().getItem(1).getCount() == 7
                    && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()) == 1,
                    "slaying consumed ammunition again, spent currency, or duplicated shot wear");
            target.discard(); h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void damageUsesOnlyTheVictimsSpeciesAndStopsAtTwentyPercent(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player);
        seed(pistol, EntityType.CREEPER, 80); seed(pistol, EntityType.ZOMBIE, 6);
        h.assertTrue(PistolMastery.rank(pistol, EntityType.CREEPER) == 10 && PistolMastery.rank(pistol, EntityType.ZOMBIE) == 3
                && PistolMastery.rank(pistol, EntityType.SKELETON) == 0, "species rank thresholds or maximum differ");
        var creeper = target(h, EntityType.CREEPER, 100); var first = source(h, player, pistol);
        hurt(h, player, first, creeper, 10); close(h, 100 - creeper.getHealth(), 12, "mastered creeper bonus escaped its cap");
        first.discard(); creeper.discard();
        var zombie = target(h, EntityType.ZOMBIE, 100); var second = source(h, player, pistol);
        hurt(h, player, second, zombie, 10); close(h, 100 - zombie.getHealth(), 10.6, "zombie inherited another species' rank");
        second.discard(); zombie.discard();
        var skeleton = target(h, EntityType.SKELETON, 100); var third = source(h, player, pistol);
        hurt(h, player, third, skeleton, 10); close(h, 100 - skeleton.getHealth(), 10, "untrained skeleton received slaying damage");
        h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 80 && PistolMastery.kills(pistol, EntityType.ZOMBIE) == 6
                && PistolMastery.kills(pistol, EntityType.SKELETON) == 0, "nonlethal hits granted slaying credit");
        third.discard(); skeleton.discard(); h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void savedShotKeepsItsLaunchMasteryAcrossGrowthAndWeaponSwap(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); seed(pistol, EntityType.CREEPER, 3);
        var shot = source(h, player, pistol); var saved = shot.saveWithoutId(new CompoundTag()); shot.discard();
        seed(pistol, EntityType.CREEPER, 52); // The original pistol reaches rank ten after this rank-two shot departed.
        var other = new ItemStack(FlintlockContent.PISTOL.get()); PistolProgression.identify(other);
        seed(other, EntityType.CREEPER, 55); player.getInventory().setItem(2, pistol); player.setItemInHand(MAIN, other);
        var restored = FlintlockContent.SHOT.get().create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true));
        var target = target(h, EntityType.CREEPER, 100); fly(restored);
        close(h, 100 - target.getHealth(), 12 * 1.04, "saved shot recomputed mastery from either current pistol");
        h.assertTrue(PistolProgression.experience(pistol) == 4 && PistolProgression.experience(other) == 0
                && PistolMastery.kills(pistol, EntityType.CREEPER) == 55 && PistolMastery.kills(other, EntityType.CREEPER) == 55,
                "saved nonlethal shot trained the swapped weapon or granted a kill");
        restored.discard(); target.discard(); h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void lateCanceledDeathPaysNothingAndTheLaterRealKillStillCounts(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); var target = target(h, EntityType.CREEPER, 1);
        Consumer<LivingDeathEvent> cancel = event -> {
            if (event.getEntity() == target) { event.setCanceled(true); target.setHealth(1); }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        var releaseCancel = TestResources.listener(cancel);
        var first = source(h, player, pistol);
        try { hurt(h, player, first, target, 10); }
        catch (Throwable failure) { releaseCancel.run(); throw failure; }
        first.discard();
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(target.getHealth() == 1 && PistolMastery.kills(pistol, EntityType.CREEPER) == 0,
                        "a late LOWEST listener canceled death after slaying was already awarded");
            } finally { releaseCancel.run(); }
            var second = source(h, player, pistol); hurt(h, player, second, target, 10); second.discard();
            h.runAfterDelay(2, () -> {
                h.assertTrue(target.isDeadOrDying() && PistolMastery.kills(pistol, EntityType.CREEPER) == 1,
                        "canceled death exhausted the victim's later legitimate kill credit");
                target.discard(); h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void nativeTotemResurrectionDefersSlayingUntilARealDeath(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); var target = target(h, EntityType.CREEPER, 1);
        target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        var first = source(h, player, pistol); hurt(h, player, first, target, 10); first.discard();
        h.assertTrue(target.isAlive() && target.getHealth() > 0 && target.getOffhandItem().isEmpty(),
                "native lethal damage did not consume the held totem and resurrect the target");
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 0,
                    "a totem-protected lethal hit was incorrectly counted as slaying");
            // Remove only the totem's remaining protection so the next shot is an ordinary lethal encounter.
            target.removeAllEffects(); target.setAbsorptionAmount(0); target.setHealth(1);
            var second = source(h, player, pistol); hurt(h, player, second, target, 10); second.discard();
            h.runAfterDelay(2, () -> {
                h.assertTrue(target.isDeadOrDying() && PistolMastery.kills(pistol, EntityType.CREEPER) == 1,
                        "resurrection consumed future kill eligibility or awarded the later death more than once");
                target.discard(); h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void canceledBlockedAndAbsorbedHitsDoNotBecomeKillsOrClaimAnotherFinisher(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); seed(pistol, EntityType.ZOMBIE, 55);
        var target = target(h, EntityType.ZOMBIE, 100); var shot = source(h, player, pistol);
        Consumer<LivingIncomingDamageEvent> cancel = event -> { if (event.getEntity() == target) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        try { target.hurt(h.getLevel().damageSources().thrown(shot, player), 10); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        close(h, target.getHealth(), 100, "slaying bypassed a late damage cancellation");
        target.setYRot(180); target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        target.startUsingItem(InteractionHand.OFF_HAND); for (int i = 0; i < 6; i++) target.tick();
        h.assertTrue(target.isBlocking(), "hostile shield fixture is not blocking");
        target.hurt(h.getLevel().damageSources().thrown(shot, player), 10);
        close(h, target.getHealth(), 100, "slaying bypassed the native shield");
        target.stopUsingItem(); target.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20); target.setAbsorptionAmount(20);
        hurt(h, player, shot, target, 10);
        close(h, target.getHealth(), 100, "absorption-only fixture unexpectedly lost health");
        close(h, target.getAbsorptionAmount(), 8, "native absorption did not receive the bounded species bonus");
        h.assertTrue(PistolMastery.kills(pistol, EntityType.ZOMBIE) == 55, "blocked or absorption-only damage granted a kill");
        target.setAbsorptionAmount(0); target.setHealth(1); target.invulnerableTime = 0;
        h.assertTrue(target.hurt(h.getLevel().damageSources().genericKill(), 100), "non-pistol finisher failed");
        shot.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.ZOMBIE) == 55, "an earlier pistol hit stole a later environmental kill");
            target.discard(); h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void wildNeutralMobsDevelopTheirOwnRecordWithoutFundingHostilePlayerSkills(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); var cow = target(h, EntityType.COW, 1);
        var shot = source(h, player, pistol); hurt(h, player, shot, cow, 10); shot.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.COW) == 1 && PistolMastery.rank(pistol, EntityType.COW) == 1
                    && PistolMastery.kills(pistol, EntityType.CREEPER) == 0, "wild neutral kill was lost or assigned to a hostile species");
            h.assertTrue(MarksmanshipSkill.marks(player) == 0 && CombatSkills.marks(player, false) == 0
                    && PistolProgression.experience(pistol) == 0, "neutral slaying generated unrelated hostile player/item practice");
            cow.discard(); h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void alliedMobsOwnedPetsAndCopperlineWorkersNeverTrainSlaying(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player);
        var ally = target(h, EntityType.CREEPER, 1); var pet = target(h, EntityType.WOLF, 1);
        pet.setOwnerUUID(player.getUUID()); pet.setTame(true, true); pet.setHealth(1);
        var worker = target(h, MobileGolemContent.TYPE.get(), 1);
        var team = h.getLevel().getScoreboard().addPlayerTeam("slay_" + UUID.randomUUID().toString().substring(0, 8));
        h.getLevel().getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
        h.getLevel().getScoreboard().addPlayerToTeam(ally.getScoreboardName(), team);
        try {
            for (var mob : List.of(ally, pet, worker)) {
                var shot = source(h, player, pistol); hurt(h, player, shot, mob, 10); shot.discard();
            }
        } catch (Throwable failure) { h.getLevel().getScoreboard().removePlayerTeam(team); throw failure; }
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 0 && PistolMastery.kills(pistol, EntityType.WOLF) == 0
                        && PistolMastery.kills(pistol, MobileGolemContent.TYPE.get()) == 0,
                        "a friendly mob, owned pet or workshop worker trained slaying");
                h.succeed();
            } finally {
                h.getLevel().getScoreboard().removePlayerTeam(team); ally.discard(); pet.discard(); worker.discard();
            }
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void creativeFakeAndSpectatorOriginsCannotBecomeTrainingShotsLater(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player);
        for (var mode : List.of(GameType.CREATIVE, GameType.SPECTATOR)) {
            player.setGameMode(mode); var shot = source(h, player, pistol); player.setGameMode(GameType.SURVIVAL);
            var target = target(h, EntityType.CREEPER, 1); hurt(h, player, shot, target, 10); shot.discard(); target.discard();
        }
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "FakeSlayer"));
        var fakePistol = pistol(fake); var fakeShot = source(h, fake, fakePistol);
        var fakeTarget = target(h, EntityType.CREEPER, 1); hurt(h, fake, fakeShot, fakeTarget, 10); fakeShot.discard(); fakeTarget.discard();
        var changed = source(h, player, pistol); player.setGameMode(GameType.CREATIVE);
        var target = target(h, EntityType.CREEPER, 1); hurt(h, player, changed, target, 10); changed.discard(); target.discard();
        player.setGameMode(GameType.SURVIVAL);
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 0 && PistolMastery.kills(fakePistol, EntityType.CREEPER) == 0,
                    "an ineligible launch or impact trained after changing game mode");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void replayedAndUnwitnessedDeathsCannotDuplicateOrFabricateSlaying(GameTestHelper h) {
        var player = actor(h); var pistol = pistol(player); var target = target(h, EntityType.CREEPER, 1);
        var shot = source(h, player, pistol); var damage = h.getLevel().damageSources().thrown(shot, player);
        hurt(h, player, shot, target, 10); shot.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 1, "fixture did not earn its first confirmed kill");
            var victimSave = target.saveWithoutId(new CompoundTag()); target.discard();
            var restored = EntityType.CREEPER.create(h.getLevel()); restored.load(victimSave);
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(restored, damage));
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(restored, damage));
            var unwitnessed = target(h, EntityType.ZOMBIE, 1); unwitnessed.setHealth(0);
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(unwitnessed, damage));
            h.runAfterDelay(2, () -> {
                h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == 1 && PistolMastery.kills(pistol, EntityType.ZOMBIE) == 0,
                        "replayed corpse or unwitnessed synthetic death created slaying credit");
                restored.discard(); unwitnessed.discard(); h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void nativeRepairsFittingsInvestmentAndItemSavingKeepTheWholeSlayingHistory(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h); var pistol = pistol(bench.p);
        for (int i = 0; i < 16; i++) PistolProgression.onConfirmedHit(pistol, 1);
        seed(pistol, EntityType.CREEPER, 10); seed(pistol, EntityType.COW, 3);
        pistol.set(DataComponents.CUSTOM_NAME, Component.literal("The Remembering Cog"));
        pistol.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING), 1);
        CustomData.update(DataComponents.CUSTOM_DATA, pistol, tag -> tag.putString("ForeignMod", "kept"));
        pistol.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(new ItemStack(FlintlockContent.CARTRIDGE.get())));
        pistol.setDamageValue(200); var original = pistol.copy();
        var input = CraftingInput.of(2, 1, List.of(pistol, new ItemStack(Items.COPPER_INGOT)));
        var recipe = h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel()).orElseThrow();
        var repaired = recipe.value().assemble(input, h.getLevel().registryAccess());
        h.assertTrue(repaired.getDamageValue() == 72 && ItemStack.matches(original, pistol), "native repair changed its input or repair amount");
        history(h, original, repaired);
        var menu = new ToolmakingMenu(31, bench.p.getInventory(), bench.table); bench.p.containerMenu = menu;
        menu.getSlot(ToolmakingMenu.TOOL).set(repaired); menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.BARREL.get()));
        history(h, original, menu.preview());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p); var fitted = menu.getCarried();
        h.assertTrue(PistolProgression.fitted(fitted, "barrel") == 1, "native Equipment transaction did not fit the earned barrel");
        history(h, original, fitted); menu.setCarried(ItemStack.EMPTY);
        menu.getSlot(ToolmakingMenu.TOOL).set(fitted); menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT));
        h.assertTrue(menu.clickMenuButton(bench.p, ToolmakingMenu.CHOOSE_INVEST), "investment fixture did not select core work");
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p); var invested = menu.getCarried();
        h.assertTrue(PistolProgression.investments(invested) == 1, "native investment failed"); history(h, original, invested);
        var saved = ItemStack.parse(h.getLevel().registryAccess(), invested.save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(ItemStack.matches(saved, invested), "native item serialization changed the developed pistol"); history(h, original, saved);
        var anvil = new AnvilMenu(32, bench.p.getInventory()); anvil.getSlot(0).set(saved);
        anvil.setItemName("A New Name, The Same History"); anvil.getSlot(1).set(new ItemStack(Items.COPPER_INGOT));
        var renamed = anvil.getSlot(2).getItem();
        h.assertTrue(!renamed.isEmpty() && PistolMastery.kills(renamed, EntityType.CREEPER) == 10
                && PistolMastery.kills(renamed, EntityType.COW) == 3 && Objects.equals(PistolProgression.id(original), PistolProgression.id(renamed)),
                "native anvil rename or repair discarded the species record");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void freshLegacyAndMalformedSavedStateStayReadOnlyAndWithinRankBounds(GameTestHelper h) {
        var fresh = new ItemStack(FlintlockContent.PISTOL.get()); var untouched = fresh.copy();
        h.assertTrue(PistolMastery.kills(fresh, EntityType.CREEPER) == 0 && PistolMastery.rank(fresh, EntityType.CREEPER) == 0
                && PistolMastery.entries(fresh).isEmpty() && PistolProgression.id(fresh) == null && ItemStack.matches(fresh, untouched),
                "read-only mastery inspection assigned identity or invented a legacy slaying history");
        int[] thresholds = {0, 1, 3, 6, 10, 15, 21, 28, 36, 45, 55};
        for (int rank = 0; rank < thresholds.length; rank++)
            h.assertTrue(PistolMastery.threshold(rank) == thresholds[rank] && PistolMastery.rank(thresholds[rank]) == rank,
                    "cumulative slaying milestones drifted at rank " + rank);
        var player = actor(h); var pistol = pistol(player);
        CustomData.update(DataComponents.CUSTOM_DATA, pistol, tag -> {
            var data = new CompoundTag(); var kills = new CompoundTag(); data.putInt("Version", 1);
            kills.putInt("minecraft:creeper", Integer.MAX_VALUE); kills.putInt("minecraft:zombie", -7);
            kills.putString("minecraft:skeleton", "invalid"); kills.putInt("missing:nonexistent_mob", 55);
            data.put("Kills", kills); tag.put("FlintlockMastery", data);
        });
        var malformed = pistol.copy();
        h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == PistolMastery.MAX_KILLS
                && PistolMastery.rank(pistol, EntityType.CREEPER) == 10 && PistolMastery.kills(pistol, EntityType.ZOMBIE) == 0
                && PistolMastery.kills(pistol, EntityType.SKELETON) == 0 && PistolMastery.entries(pistol).size() == 1
                && ItemStack.matches(pistol, malformed), "malformed history escaped bounds or read-only inspection rewrote the stack");
        PistolMastery.recordKill(pistol, EntityType.CREEPER);
        h.assertTrue(PistolMastery.kills(pistol, EntityType.CREEPER) == PistolMastery.MAX_KILLS, "capped kill counter overflowed");
        var shot = source(h, player, pistol);
        var shotData = shot.getPersistentData().getCompound("CopperminePistolMasteryShot");
        var ranks = shotData.getCompound("Ranks"); ranks.putInt("minecraft:creeper", Integer.MAX_VALUE); ranks.putInt("minecraft:zombie", -7);
        shotData.put("Ranks", ranks); shot.getPersistentData().put("CopperminePistolMasteryShot", shotData);
        var saved = shot.saveWithoutId(new CompoundTag()); shot.discard();
        var restored = FlintlockContent.SHOT.get().create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true));
        var target = target(h, EntityType.CREEPER, 100); hurt(h, player, restored, target, 10);
        close(h, 100 - target.getHealth(), 12, "malformed saved shot escaped the twenty-percent damage cap");
        restored.discard(); target.discard();
        var legacy = new FlintlockShot(h.getLevel(), player, pistol);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(legacy, h.getLevel(), true));
        var legacyVictim = target(h, EntityType.ZOMBIE, 1); hurt(h, player, legacy, legacyVictim, 10); legacy.discard();
        h.runAfterDelay(2, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.ZOMBIE) == 0, "legacy projectile was enrolled retrospectively on world load");
            legacyVictim.discard(); h.succeed();
        });
    }

    private static void history(GameTestHelper h, ItemStack before, ItemStack after) {
        h.assertTrue(!after.isEmpty() && Objects.equals(PistolProgression.id(before), PistolProgression.id(after))
                && PistolProgression.experience(before) == PistolProgression.experience(after)
                && PistolMastery.kills(after, EntityType.CREEPER) == 10 && PistolMastery.kills(after, EntityType.COW) == 3,
                "service replaced pistol identity, ordinary XP or independent species history");
        for (var component : List.of(DataComponents.CUSTOM_NAME, DataComponents.ENCHANTMENTS, DataComponents.CHARGED_PROJECTILES))
            h.assertTrue(Objects.equals(before.get(component), after.get(component)), "slaying service lost component " + component);
        h.assertTrue(DriveBattery.data(after).getString("ForeignMod").equals("kept"), "slaying service overwrote unrelated item data");
    }
}
