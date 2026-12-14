package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real crafting, native item-use lifetime, paid ammunition, swept impacts and normal combat protection. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class FlintlockGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static ServerPlayer actor(GameTestHelper h, String prefix) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(),
            prefix + UUID.randomUUID().toString().substring(0, 5)));
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setShiftKeyDown(false);
        player.setNoGravity(true);
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0);
        player.setXRot(0);
        return player;
    }

    private static ItemStack equip(ServerPlayer player) {
        var pistol = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(pistol);
        player.setItemInHand(MAIN, pistol);
        return pistol;
    }

    private static void begin(GameTestHelper h, ServerPlayer player) {
        var result = player.gameMode.useItem(player, player.level(), player.getMainHandItem(), MAIN);
        h.assertTrue(result.consumesAction() && player.isUsingItem(), "native use did not start a reload");
    }

    private static void useTicks(ServerPlayer player, int ticks) {
        for (int tick = 0; tick < ticks; tick++) player.doTick();
    }

    private static void reload(GameTestHelper h, ServerPlayer player) {
        begin(h, player);
        useTicks(player, FlintlockPistol.reloadTicks(player.getMainHandItem()));
        player.releaseUsingItem();
        h.assertTrue(FlintlockPistol.loaded(player.getMainHandItem()), "full native reload did not seat one cartridge");
    }

    private static void cooldown(ServerPlayer player) {
        for (int tick = 0; tick < FlintlockPistol.SHOT_ANIMATION_TICKS; tick++) player.getCooldowns().tick();
    }

    private static List<FlintlockShot> shots(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(FlintlockShot.class,
            player.getBoundingBox().inflate(80), shot -> shot.getOwner() == player && !shot.isRemoved());
    }

    private static FlintlockShot fire(GameTestHelper h, ServerPlayer player) {
        h.assertTrue(FlintlockPistol.loaded(player.getMainHandItem()), "fixture is not loaded");
        int previous = shots(player).size();
        var result = player.gameMode.useItem(player, player.level(), player.getMainHandItem(), MAIN);
        var shots = shots(player);
        h.assertTrue(result.consumesAction() && shots.size() == previous + 1
            && !FlintlockPistol.loaded(player.getMainHandItem()) && !player.isUsingItem(),
            "one separate trigger did not create exactly one projectile and empty the chamber");
        return shots.getLast();
    }

    private static ItemStack belt(GameTestHelper h, ServerPlayer player, ItemStack ammunition) {
        var belt = new ItemStack(BeltContent.BELT.get());
        var data = BeltContent.read(belt);
        data.putInt("Pages", 1);
        data.putInt("FilterMode", 1); // Pickup filters do not prevent the owner from feeding a held weapon.
        var stock = BeltContent.storage(data, player.registryAccess());
        h.assertTrue(BeltContent.insert(stock, ammunition).isEmpty(), "belt fixture rejected cartridges");
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        if (ModList.get().isLoaded("curios")) {
            var handler = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow();
            handler.getStacks().setStackInSlot(0, belt);
        } else player.setItemInHand(InteractionHand.OFF_HAND, belt);
        h.assertTrue(BeltContent.equipped(player) == belt, "fixture is not the actual equipped belt");
        return belt;
    }

    private static long beltCount(ServerPlayer player, ItemStack belt) {
        return BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get());
    }

    @GameTest(template = "test_room")
    public static void earlyPistolAndCartridgesUseNativeCraftingAndPayTheirIngredients(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var menu = bench.open(bench.p);
        bench.item(0, Items.IRON_INGOT, 1);
        bench.item(1, Items.IRON_INGOT, 1);
        bench.item(2, Items.COPPER_INGOT, 1);
        bench.item(4, Items.FLINT, 1);
        bench.item(5, AllBlocks.COGWHEEL.asItem(), 1);
        bench.item(7, Items.OAK_PLANKS, 1);
        bench.sync(menu);
        bench.normal(menu, bench.p);
        bench.cursor(menu, FlintlockContent.PISTOL.get(), 1);
        for (int slot = 0; slot < 9; slot++) bench.slot(slot, ItemStack.EMPTY);
        bench.p.closeContainer();
        h.assertTrue(bench.p.getInventory().countItem(FlintlockContent.PISTOL.get()) == 1,
            "closing the actual bench lost or duplicated the first pistol");

        var inventory = bench.p.inventoryMenu;
        var grid = inventory.getCraftSlots();
        grid.setItem(0, new ItemStack(Items.IRON_NUGGET));
        grid.setItem(3, new ItemStack(Items.GUNPOWDER));
        inventory.slotsChanged(grid);
        inventory.clicked(0, 0, ClickType.PICKUP, bench.p);
        h.assertTrue(grid.isEmpty() && inventory.getCarried().is(FlintlockContent.CARTRIDGE.get())
            && inventory.getCarried().getCount() == 4, "the native two-by-two recipe did not spend one nugget and powder for four cartridges");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void fullReloadPaysTheEquippedBeltOnceAndNeverFiresUntilTheNextClick(GameTestHelper h) {
        var player = actor(h, "Loader");
        var pistol = equip(player);
        var named = new ItemStack(FlintlockContent.CARTRIDGE.get(), 2);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Belt charge"));
        var belt = belt(h, player, named);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 3));
        var beltBefore = belt.copy();
        player.giveExperiencePoints(375);
        int money = player.totalExperience;

        begin(h, player);
        useTicks(player, FlintlockPistol.reloadTicks(pistol) - 1);
        player.releaseUsingItem();
        h.assertTrue(!FlintlockPistol.loaded(pistol) && ItemStack.matches(beltBefore, belt)
            && player.getInventory().getItem(1).getCount() == 3, "interrupted reload spent ammunition or rewrote belt storage");
        begin(h, player);
        useTicks(player, FlintlockPistol.reloadTicks(pistol) + 15);
        h.assertTrue(player.isUsingItem() && !FlintlockPistol.loaded(pistol) && beltCount(player, belt) == 2
            && shots(player).isEmpty(), "holding beyond ready automatically paid or fired a charge");
        player.releaseUsingItem();
        var chamber = pistol.get(DataComponents.CHARGED_PROJECTILES).getItems();
        h.assertTrue(FlintlockPistol.loaded(pistol) && chamber.size() == 1
            && ItemStack.matches(chamber.getFirst(), named.copyWithCount(1)) && beltCount(player, belt) == 1
            && player.getInventory().getItem(1).getCount() == 3 && shots(player).isEmpty(),
            "seating the chamber did not preserve and spend exactly one belt cartridge before inventory");
        var restored = ItemStack.parse(h.getLevel().registryAccess(), pistol.save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(ItemStack.matches(restored, pistol), "a loaded pistol lost its chamber or identity during native item serialization");

        var shot = fire(h, player);
        h.assertTrue(pistol.getDamageValue() == 1 && beltCount(player, belt) == 1
            && PistolProgression.experience(pistol) == 0 && player.totalExperience == money,
            "firing charged twice, wore too much, or converted spendable XP into practice");
        player.gameMode.useItem(player, player.level(), pistol, MAIN);
        h.assertTrue(shots(player).size() == 1 && !player.isUsingItem() && beltCount(player, belt) == 1,
            "a repeated trigger bypassed the native cooldown");
        shot.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void fallbackMissingAmmoAndSwappedOrWornWeaponsCannotFinishAnUnpaidReload(GameTestHelper h) {
        var player = actor(h, "Fallback");
        var pistol = equip(player);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2));
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 3));
        reload(h, player);
        h.assertTrue(player.getOffhandItem().getCount() == 1 && player.getInventory().getItem(1).getCount() == 3,
            "offhand cartridges did not precede ordinary inventory");
        fire(h, player).discard();
        cooldown(player);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        reload(h, player);
        h.assertTrue(player.getInventory().getItem(1).getCount() == 2, "inventory fallback did not pay exactly one cartridge");
        fire(h, player).discard();
        cooldown(player);

        begin(h, player);
        useTicks(player, 25);
        player.getInventory().setItem(1, ItemStack.EMPTY);
        useTicks(player, 30);
        player.releaseUsingItem();
        h.assertTrue(!FlintlockPistol.loaded(pistol) && shots(player).isEmpty(), "removing ammunition during reload manufactured a round");
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2));
        begin(h, player);
        useTicks(player, 25);
        player.setItemInHand(MAIN, new ItemStack(Items.STICK));
        useTicks(player, 30);
        player.releaseUsingItem();
        h.assertTrue(!FlintlockPistol.loaded(pistol) && player.getInventory().getItem(1).getCount() == 2,
            "switching the held item completed the abandoned reload");
        player.setItemInHand(MAIN, pistol);
        reload(h, player);
        var id = PistolProgression.id(pistol);
        pistol.hurtAndBreak(100000, player, EquipmentSlot.MAINHAND);
        player.gameMode.useItem(player, player.level(), pistol, MAIN);
        h.assertTrue(!pistol.isEmpty() && FlintlockPistol.broken(pistol) && FlintlockPistol.loaded(pistol)
            && id.equals(PistolProgression.id(pistol)) && shots(player).isEmpty(),
            "wear destroyed the persistent weapon, spent its stored round, or allowed firing while worn");
        h.succeed();
    }

    private static Zombie zombie(GameTestHelper h, BlockPos local) {
        var zombie = EntityType.ZOMBIE.create(h.getLevel());
        var at = h.absolutePos(local);
        zombie.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        zombie.setNoAi(true);
        zombie.setNoGravity(true);
        zombie.setPersistenceRequired();
        h.assertTrue(h.getLevel().addFreshEntity(zombie), "test target did not enter the native level");
        return zombie;
    }

    private static void fly(FlintlockShot shot, int ticks) {
        for (int tick = 0; tick < ticks && !shot.isRemoved(); tick++) shot.tick();
    }

    @GameTest(template = "test_room")
    public static void sweptRoundsStopAtWallsAndTheFirstTargetAndTrainOnlyTheFiringIdentity(GameTestHelper h) {
        var player = actor(h, "Shooter");
        var pistol = equip(player);
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 4));
        var near = zombie(h, new BlockPos(3, 4, 7));
        var far = zombie(h, new BlockPos(3, 4, 10));
        var wall = h.absolutePos(new BlockPos(3, 4, 5));
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
        reload(h, player);
        var blocked = fire(h, player);
        fly(blocked, 15);
        h.assertTrue(blocked.isRemoved() && near.getHealth() == 20 && far.getHealth() == 20
            && PistolProgression.experience(pistol) == 0 && h.getLevel().getBlockState(wall).is(Blocks.STONE),
            "native swept collision passed through a wall, destroyed it or trained from a miss");
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(wall.above(), Blocks.AIR.defaultBlockState());
        cooldown(player);
        reload(h, player);
        var fired = fire(h, player);
        var other = new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(other);
        player.getInventory().setItem(2, pistol);
        player.setItemInHand(MAIN, other);
        fly(fired, 15);
        h.assertTrue(fired.isRemoved() && near.getHealth() < 10 && near.getHealth() >= 7.9f && far.getHealth() == 20,
            "a real shot missed its first target, pierced another, or bypassed normal armor damage");
        h.assertTrue(PistolProgression.experience(pistol) == 4 && PistolProgression.experience(other) == 0,
            "successful hostile damage credited the newly held item instead of the actual firing identity");
        near.setHealth(20);
        near.invulnerableTime = 0;
        fired.onHit(new EntityHitResult(near));
        h.assertTrue(near.getHealth() == 20 && PistolProgression.experience(pistol) == 4,
            "a spent projectile could damage or credit a second impact");
        near.discard();
        far.discard();
        h.succeed();
    }

    private static void contact(ServerPlayer shooter, ItemStack pistol, LivingEntity target) {
        var shot = new FlintlockShot(shooter.level(), shooter, pistol);
        shot.setPos(shooter.getEyePosition());
        shot.onHit(new EntityHitResult(target));
    }

    @GameTest(template = "test_room")
    public static void normalArmorShieldsPvpAndFriendlyFireStillProtectActualTargets(GameTestHelper h) {
        var shooter = actor(h, "PistolA");
        var target = actor(h, "PistolB");
        var pistol = equip(shooter);
        target.setPos(shooter.getX(), shooter.getY(), shooter.getZ() + 4);
        target.setYRot(180);
        target.setXRot(0);
        // Retire Minecraft's login protection before checking actual combat behavior.
        for (int tick = 0; tick < 65; tick++) target.tick();
        var server = h.getLevel().getServer();
        boolean priorPvp = server.isPvpAllowed();
        var scoreboard = h.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("flint_" + UUID.randomUUID().toString().substring(0, 8));
        try {
            server.setPvpAllowed(true);
            contact(shooter, pistol, target);
            float plainDamage = 20 - target.getHealth();
            h.assertTrue(plainDamage >= 11.9f && plainDamage <= 12.1f, "unprotected native player did not receive the real baseline shot");
            target.setHealth(20);
            target.invulnerableTime = 0;
            target.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            // setItemSlot changes the inventory; the next native living tick applies its armor modifiers.
            target.doTick();
            int armor = target.getArmorValue();
            h.assertTrue(armor >= 6, "native chestplate modifiers were not refreshed: armor=" + armor);
            target.invulnerableTime = 0;
            contact(shooter, pistol, target);
            float armoredDamage = 20 - target.getHealth();
            h.assertTrue(armoredDamage > 0 && armoredDamage < plainDamage
                && target.getItemBySlot(EquipmentSlot.CHEST).isDamaged(),
                "shot bypassed native armor absorption or durability: plain=" + plainDamage + ", armored="
                    + armoredDamage + ", armor=" + armor + ", chestWear=" + target.getItemBySlot(EquipmentSlot.CHEST).getDamageValue());
            target.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            target.doTick();
            h.assertTrue(target.getArmorValue() == 0, "removing the chestplate left stale armor modifiers");
            target.setHealth(20);
            target.invulnerableTime = 0;
            target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            target.gameMode.useItem(target, target.level(), target.getOffhandItem(), InteractionHand.OFF_HAND);
            useTicks(target, 6);
            h.assertTrue(target.isBlocking(), "native shield fixture never entered its blocking state");
            contact(shooter, pistol, target);
            h.assertTrue(target.getHealth() == 20 && target.getOffhandItem().isDamaged(),
                "a facing native shield did not absorb the shot and pay normal shield wear");
            target.releaseUsingItem();
            target.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            target.invulnerableTime = 0;
            server.setPvpAllowed(false);
            contact(shooter, pistol, target);
            h.assertTrue(target.getHealth() == 20, "disabled PvP still allowed pistol damage");
            server.setPvpAllowed(true);
            team.setAllowFriendlyFire(false);
            scoreboard.addPlayerToTeam(shooter.getScoreboardName(), team);
            scoreboard.addPlayerToTeam(target.getScoreboardName(), team);
            contact(shooter, pistol, target);
            h.assertTrue(target.getHealth() == 20, "disabled team friendly fire still allowed pistol damage");
            float self = shooter.getHealth();
            contact(shooter, pistol, shooter);
            h.assertTrue(shooter.getHealth() == self && PistolProgression.experience(pistol) == 0,
                "owner collision or PvP impacts trained the weapon");
        } finally {
            scoreboard.removePlayerTeam(team);
            server.setPvpAllowed(priorPvp);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void savedFlightRemainsFiniteAndCreativeOrAlliedHitsDoNotTrainAWeapon(GameTestHelper h) {
        var player = actor(h, "Flight");
        var pistol = equip(player);
        // This vertical flight extends beyond the small test_room template. Own and verify the whole corridor.
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) for (int y = 4; y <= 80; y++)
            h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState());
        var shot = new FlintlockShot(h.getLevel(), player, pistol);
        shot.setPos(player.getEyePosition());
        shot.setDeltaMovement(new Vec3(0, FlintlockShot.SPEED, 0));
        var path = h.getLevel().clip(new ClipContext(shot.position(), shot.position().add(0, FlintlockShot.MAX_RANGE + 1, 0),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shot));
        h.assertTrue(path.getType() == HitResult.Type.MISS,
            "flight fixture contains an obstruction at " + path.getBlockPos() + ": " + h.getLevel().getBlockState(path.getBlockPos()));
        fly(shot, 5);
        var saved = shot.saveWithoutId(new CompoundTag());
        h.assertTrue(!shot.isRemoved() && saved.getInt("ShotAge") == 5 && saved.getDouble("Travelled") > 0
            && saved.hasUUID("Pistol") && saved.getUUID("Pistol").equals(PistolProgression.id(pistol)),
            "flight save omitted its spent lifetime, distance or firing identity: removed=" + shot.isRemoved()
                + ", reason=" + shot.getRemovalReason() + ", age=" + saved.getInt("ShotAge") + ", distance="
                + saved.getDouble("Travelled") + ", savedId=" + (saved.hasUUID("Pistol") ? saved.getUUID("Pistol") : "missing")
                + ", expectedId=" + PistolProgression.id(pistol) + ", position=" + shot.position());
        shot.discard();
        var restored = FlintlockContent.SHOT.get().create(h.getLevel());
        restored.load(saved);
        fly(restored, 60);
        var exhausted = restored.saveWithoutId(new CompoundTag());
        h.assertTrue(restored.isRemoved() && !exhausted.getBoolean("Spent")
            && exhausted.getDouble("Travelled") <= FlintlockShot.MAX_RANGE + .000001
            && exhausted.getInt("ShotAge") <= 60
            && (exhausted.getInt("ShotAge") == 60 || Math.abs(exhausted.getDouble("Travelled") - FlintlockShot.MAX_RANGE) < .000001),
            "saving a projectile reset or escaped its finite flight budget: removed=" + restored.isRemoved()
                + ", hit=" + exhausted.getBoolean("Spent") + ", age=" + exhausted.getInt("ShotAge")
                + ", distance=" + exhausted.getDouble("Travelled"));

        var enemy = zombie(h, new BlockPos(6, 4, 7));
        player.setGameMode(GameType.CREATIVE);
        var creative = new FlintlockShot(h.getLevel(), player, pistol);
        creative.onHit(new EntityHitResult(enemy));
        h.assertTrue(enemy.getHealth() < 20 && PistolProgression.experience(pistol) == 0,
            "creative combat failed to damage normally or farmed item practice");
        player.setGameMode(GameType.SURVIVAL);
        enemy.setHealth(20);
        enemy.invulnerableTime = 0;
        var scoreboard = h.getLevel().getScoreboard();
        var team = scoreboard.addPlayerTeam("range_" + UUID.randomUUID().toString().substring(0, 8));
        try {
            scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
            scoreboard.addPlayerToTeam(enemy.getScoreboardName(), team);
            h.assertTrue(player.isAlliedTo(enemy), "hostile team fixture is not allied to the shooter");
            contact(player, pistol, enemy);
            h.assertTrue(enemy.getHealth() < 20 && PistolProgression.experience(pistol) == 0,
                "damaging an allied hostile farmed pistol practice");
        } finally {
            scoreboard.removePlayerTeam(team);
            enemy.discard();
        }
        h.succeed();
    }
}
