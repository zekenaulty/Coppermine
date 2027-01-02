package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Clockwork Shotgun through native item use: paid rounds, real pellets and blasts, fittings and the bench. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ClockworkShotgunGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    static ServerPlayer actor(GameTestHelper h, BlockPos local) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(),
            "Gunner" + UUID.randomUUID().toString().substring(0, 5)));
        var at = h.absolutePos(local);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setShiftKeyDown(false);
        player.setNoGravity(true);
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0);
        player.setXRot(0);
        return player;
    }

    static ItemStack shotgun(int hits) {
        var gun = new ItemStack(FlintlockContent.SHOTGUN.get());
        PistolProgression.identify(gun);
        PistolProgression.refresh(gun);
        for (int i = 0; i < hits; i++) PistolProgression.onConfirmedHit(gun, 1);
        return gun;
    }

    static ItemStack fitted(GameTestHelper h, ItemStack gun, ItemStack fitting) {
        var plan = PistolProgression.plan(gun, fitting, false);
        h.assertTrue(plan.status() == ToolmakingMenu.PISTOL_FIT, "fitting was refused with status " + plan.status());
        return plan.result();
    }

    static Zombie zombie(GameTestHelper h, BlockPos local, float health) {
        var zombie = EntityType.ZOMBIE.create(h.getLevel());
        var at = h.absolutePos(local);
        zombie.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setPersistenceRequired();
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        zombie.setHealth(health);
        h.assertTrue(h.getLevel().addFreshEntity(zombie), "zombie fixture did not enter the level");
        return zombie;
    }

    static List<FlintlockShot> shells(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(40),
            shot -> shot.getOwner() == player && !shot.isRemoved());
    }

    /** A native hold-and-release reload of one round. */
    static void load(GameTestHelper h, ServerPlayer player, ItemStack gun) {
        int before = FlintlockPistol.rounds(gun);
        for (int tick = 0; tick < FlintlockPistol.SHOT_ANIMATION_TICKS; tick++) player.getCooldowns().tick();
        var use = player.gameMode.useItem(player, player.level(), gun, MAIN);
        h.assertTrue(use.consumesAction() && player.isUsingItem(), "native reload did not start: " + use + ", using "
            + player.isUsingItem() + ", alive " + player.isAlive() + ", mode " + player.gameMode.getGameModeForPlayer()
            + ", next " + FlintlockPistol.nextRound(player, gun, false) + ", held " + player.getMainHandItem() + ", rounds " + before
            + ", broken " + FlintlockPistol.broken(gun) + ", max " + gun.getMaxDamage());
        for (int tick = 0; tick < FlintlockPistol.reloadTicks(gun); tick++) player.doTick();
        player.releaseUsingItem();
        h.assertTrue(FlintlockPistol.rounds(gun) == before + 1, "reload did not seat one round");
    }

    static void fire(GameTestHelper h, ServerPlayer player, ItemStack gun) {
        for (int tick = 0; tick < FlintlockPistol.SHOT_ANIMATION_TICKS; tick++) player.getCooldowns().tick();
        h.assertTrue(player.gameMode.useItem(player, player.level(), gun, MAIN).consumesAction(), "loaded shotgun did not fire");
    }

    @GameTest(template = "works_lot", timeoutTicks = 100)
    public static void pelletsLandAsOneHitPerTargetAndThinOutWithRange(GameTestHelper h) {
        var player = actor(h, new BlockPos(12, 2, 1));
        var gun = shotgun(0);
        player.setItemInHand(MAIN, gun);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 3));
        h.assertTrue(FlintlockPistol.reloadTicks(gun) == 70, "a fresh shotgun should load in 70 ticks, 40% over the pistol, not "
            + FlintlockPistol.reloadTicks(gun));
        float pellet = (PistolProgression.damage(gun) + FlintlockRound.IRON.bonus) * ClockworkShotgun.PELLET_SHARE;

        // Close in, every pellet finds the zombie: one hit of six pellets, one credit, one practice award.
        var near = zombie(h, new BlockPos(12, 2, 4), 100);
        load(h, player, gun);
        h.assertTrue(player.getInventory().getItem(1).getCount() == 2, "loading did not pay exactly one cartridge");
        long marks = MarksmanshipSkill.marks(player);
        fire(h, player, gun);
        h.assertTrue(Math.abs((100 - near.getHealth()) - ClockworkShotgun.PELLETS * pellet) < .01,
            "six pellets did not land as one hit: lost " + (100 - near.getHealth()));
        h.assertTrue(MarksmanshipSkill.marks(player) == marks + 4 && PistolProgression.experience(gun) == 4,
            "one shot at one zombie was credited more than once: marks " + MarksmanshipSkill.marks(player)
                + ", practice " + PistolProgression.experience(gun));
        h.assertTrue(shells(player).isEmpty() && !FlintlockPistol.loaded(gun) && gun.getDamageValue() == 1,
            "a pellet shell lingered, or the chamber or wear is wrong");
        near.discard();

        // At 22 blocks the ring has opened past the zombie: only the centre pellet lands.
        var far = zombie(h, new BlockPos(12, 2, 23), 100);
        load(h, player, gun);
        fire(h, player, gun);
        h.assertTrue(Math.abs((100 - far.getHealth()) - pellet) < .01, "only the centre pellet should reach 22 blocks: lost "
            + (100 - far.getHealth()));
        far.discard();

        // Beyond the 24-block reach nothing lands.
        var beyond = zombie(h, new BlockPos(12, 2, 27), 100);
        load(h, player, gun);
        fire(h, player, gun);
        h.assertTrue(beyond.getHealth() == 100 && player.getInventory().getItem(1).isEmpty(),
            "a pellet reached past 24 blocks, or the rounds were not all spent");
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 100)
    public static void blastRoundsBurstNearTheMuzzleAndSpareTheShooterPetsLootAndTerrain(GameTestHelper h) {
        var level = h.getLevel();
        var player = actor(h, new BlockPos(12, 2, 1));
        var gun = shotgun(0);
        player.setItemInHand(MAIN, gun);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(FlintlockRound.BLAST), 1));

        // Nothing on the aim line: the round bursts 4 blocks out, beside one zombie and well short of another.
        var caught = zombie(h, new BlockPos(13, 2, 6), 100);
        var distant = zombie(h, new BlockPos(12, 2, 14), 100);
        var wolf = EntityType.WOLF.create(level);
        var wolfAt = h.absolutePos(new BlockPos(11, 2, 5));
        wolf.setPos(wolfAt.getX() + .5, wolfAt.getY(), wolfAt.getZ() + .5);
        wolf.setNoAi(true);
        wolf.setNoGravity(true);
        wolf.tame(player);
        h.assertTrue(level.addFreshEntity(wolf) && player.getUUID().equals(wolf.getOwnerUUID()), "pet fixture is not the shooter's");
        float wolfHealth = wolf.getHealth();
        var lootAt = h.absolutePos(new BlockPos(12, 3, 5));
        var loot = new ItemEntity(level, lootAt.getX() + .5, lootAt.getY() + .2, lootAt.getZ() + .5, new ItemStack(Items.COBBLESTONE), 0, 0, 0);
        loot.setNoGravity(true);
        loot.setNeverPickUp();
        h.assertTrue(level.addFreshEntity(loot), "loot fixture did not enter the level");
        var glass = new BlockPos(12, 1, 5);
        h.setBlock(glass, Blocks.GLASS);

        load(h, player, gun);
        fire(h, player, gun);
        h.assertTrue(caught.getHealth() < 100, "the zombie beside the burst point was not caught");
        h.assertTrue(distant.getHealth() == 100, "the burst reached a zombie 12 blocks out");
        h.assertTrue(wolf.getHealth() == wolfHealth && wolf.getDeltaMovement().lengthSqr() < 1e-6, "the shooter's pet was hurt or pushed");
        h.assertTrue(!loot.isRemoved() && loot.getDeltaMovement().lengthSqr() < 1e-6, "dropped loot was destroyed or pushed");
        h.assertBlockPresent(Blocks.GLASS, glass);
        h.assertTrue(PistolProgression.experience(gun) == 4 && shells(player).isEmpty(),
            "the blast did not train the gun once, or its shell lingered");

        // The shield decides who a blast may touch: never the shooter, its pets or loose items; a hostile it may.
        var shield = new FlintlockShot.Shield(player, 0);
        h.assertTrue(shield.spares(player) && shield.spares(wolf) && shield.spares(loot) && !shield.spares(caught),
            "the blast shield spares the wrong entities");

        // Point-blank, the round bursts on the zombie in front of the muzzle rather than 4 blocks out.
        caught.discard();
        var close = zombie(h, new BlockPos(12, 2, 3), 100);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(FlintlockRound.BLAST), 1));
        load(h, player, gun);
        fire(h, player, gun);
        h.assertTrue(close.getHealth() < 100 && distant.getHealth() == 100, "a point-blank blast did not burst on the target in front");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void doubleBarrelFitsAtTheBenchPersistsAndFiresBothBarrelsAsOneHit(GameTestHelper h) {
        var gun = shotgun(64);
        var identity = PistolProgression.id(gun);
        h.assertTrue(PistolProgression.rank(gun) == 4, "fixture is not rank 4");
        var doubleBarrel = new ItemStack(FlintlockContent.DOUBLE_BARREL.get());
        h.assertTrue(PistolProgression.requiresModule(gun, doubleBarrel), "the Double Barrel should need a Toolmaking Module");

        // Fit it through the real Equipment bench.
        var bench = new ProjectTableGameTests.Bench(h);
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var menu = new ToolmakingMenu(29, bench.p.getInventory(), bench.table);
        bench.p.containerMenu = menu;
        menu.getSlot(ToolmakingMenu.TOOL).set(gun);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(doubleBarrel);
        menu.broadcastChanges();
        h.assertTrue(menu.status() == ToolmakingMenu.PISTOL_FIT && !menu.preview().isEmpty(), "bench did not offer the fitting: " + menu.status());
        menu.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, bench.p);
        var taken = menu.getCarried().copy();
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(ClockworkShotgun.is(taken) && PistolProgression.chamberSize(taken) == 2
            && identity.equals(PistolProgression.id(taken)), "the fitted shotgun lost its identity or chamber");

        // The fitting and a seated round survive a save.
        var player = actor(h, new BlockPos(3, 4, 1));
        player.setItemInHand(MAIN, taken);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 5));
        load(h, player, taken);
        var saved = taken.save(h.getLevel().registryAccess());
        var restored = ItemStack.parseOptional(h.getLevel().registryAccess(), (CompoundTag) saved);
        h.assertTrue(PistolProgression.chamberSize(restored) == 2 && FlintlockPistol.rounds(restored) == 1,
            "the Double Barrel or its seated round did not persist");

        // Crouching tops up the second barrel; a crouching pull with both seated fires both as one hit.
        player.setShiftKeyDown(true);
        load(h, player, taken);
        h.assertTrue(FlintlockPistol.full(taken), "the second barrel was not seated");
        var target = zombie(h, new BlockPos(3, 4, 4), 200);
        float pellet = (PistolProgression.damage(taken) + FlintlockRound.IRON.bonus) * ClockworkShotgun.PELLET_SHARE;
        long marks = MarksmanshipSkill.marks(player);
        fire(h, player, taken);
        h.assertTrue(Math.abs((200 - target.getHealth()) - 2 * ClockworkShotgun.PELLETS * pellet) < .02,
            "both barrels did not land as one hit: lost " + (200 - target.getHealth()));
        h.assertTrue(!FlintlockPistol.loaded(taken) && taken.getDamageValue() == 2 && MarksmanshipSkill.marks(player) == marks + 4,
            "a double pull did not empty both barrels, wear twice and credit the target once");

        // A plain pull fires one barrel and keeps the other.
        player.setShiftKeyDown(false);
        load(h, player, taken);
        player.setShiftKeyDown(true);
        load(h, player, taken);
        player.setShiftKeyDown(false);
        target.invulnerableTime = 0;
        fire(h, player, taken);
        h.assertTrue(FlintlockPistol.rounds(taken) == 1 && taken.getDamageValue() == 3, "a plain pull did not fire exactly one barrel");
        h.succeed();
    }

    @GameTest(template = "works_lot", timeoutTicks = 100)
    public static void slugsSpecialPelletsAndFittingRulesKeepTheShotgunApartFromThePistol(GameTestHelper h) {
        var gun = shotgun(200);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        for (int i = 0; i < 200; i++) PistolProgression.onConfirmedHit(pistol, 1);
        h.assertTrue(PistolProgression.plan(gun, new ItemStack(FlintlockContent.MAGAZINE.get()), false).status() == ToolmakingMenu.PISTOL_WRONG_GUN
            && PistolProgression.plan(gun, new ItemStack(FlintlockContent.FOCUS.get()), false).status() == ToolmakingMenu.PISTOL_CORE
            && PistolProgression.plan(pistol, new ItemStack(FlintlockContent.DOUBLE_BARREL.get()), false).status() == ToolmakingMenu.PISTOL_WRONG_GUN,
            "a pistol-only or shotgun-only fitting was not refused on the other weapon, or a copper shotgun took a Solar Focus");
        // Shared fittings still fit, and a choke tightens the cone.
        var sighted = fitted(h, gun, new ItemStack(FlintlockContent.SIGHT.get()));
        h.assertTrue(ClockworkShotgun.spread(sighted) < ClockworkShotgun.spread(gun), "a Precision Sight did not choke the cone");
        h.assertTrue(PistolProgression.chamberSize(pistol) == 1 && FlintlockPistol.reloadTicks(pistol) < FlintlockPistol.reloadTicks(gun),
            "the pistol's own chamber or reload changed");

        var player = actor(h, new BlockPos(12, 2, 1));
        player.setItemInHand(MAIN, gun);
        for (var round : List.of(FlintlockRound.PIERCING, FlintlockRound.SHOCK)) {
            player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(round), 1));
            load(h, player, gun);
            fire(h, player, gun);
            var flying = shells(player);
            h.assertTrue(flying.size() == 1 && flying.getFirst().round() == round
                    && flying.getFirst().saveWithoutId(new CompoundTag()).getDouble("Reach") == ClockworkShotgun.RANGE,
                round + " did not fly as a single slug with the shotgun's reach");
            flying.getFirst().discard();
        }

        var target = zombie(h, new BlockPos(12, 2, 4), 100);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.round(FlintlockRound.INCENDIARY), 1));
        load(h, player, gun);
        fire(h, player, gun);
        h.assertTrue(target.getHealth() < 100 && target.getRemainingFireTicks() > 0 && shells(player).isEmpty(),
            "incendiary pellets did not hit, ignite and resolve");
        h.succeed();
    }
}
