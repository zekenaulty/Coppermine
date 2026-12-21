package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Disposable union fixture: the independently staged paid pistol uses the shipped passive-tree ownership contract. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillPistolIntegrationGameTests {
    @GameTest(template="test_room", timeoutTicks=80)
    public static void integratedPaidPistolRetainsLaunchTalentsAcrossRefundAndTrainsEachOwnerOnce(GameTestHelper h) {
        ServerPlayer player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "UnionArcher"));
        var connection = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, connection, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); player.setNoGravity(true);
        player.setShiftKeyDown(false); player.setGameMode(GameType.SURVIVAL); player.setYRot(0); player.setXRot(0);
        Copperline.child(Copperline.data(player), "Marksmanship").putLong("Marks", 3200);
        Copperline.child(Copperline.data(player), "Combat").putLong("Marks", 10000);
        player.giveExperiencePoints(300); long money = MiningShop.points(player);
        h.assertTrue(SkillTrees.purchase(player, "combat_slayer").success()
            && SkillTrees.purchase(player, "marksmanship_ballistics").success(), "union fixture could not buy its two offensive passives");

        var pistol = new ItemStack(FlintlockContent.PISTOL.get()); PistolProgression.identify(pistol);
        player.setItemInHand(InteractionHand.MAIN_HAND, pistol);
        var belt = new ItemStack(BeltContent.BELT.get()); var beltData = BeltContent.read(belt); beltData.putInt("Pages", 1);
        var stock = BeltContent.storage(beltData, player.registryAccess());
        h.assertTrue(BeltContent.insert(stock, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2)).isEmpty(), "belt did not accept paid ammunition");
        BeltContent.saveStorage(belt, beltData, stock, player.registryAccess());
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else player.setItemInHand(InteractionHand.OFF_HAND, belt);
        h.assertTrue(BeltContent.equipped(player) == belt, "actual equipped belt was not installed");
        player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 7));
        h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, InteractionHand.MAIN_HAND).consumesAction()
            && player.isUsingItem(), "native pistol reload did not start");
        for (int tick = 0; tick < FlintlockPistol.reloadTicks(pistol); tick++) player.doTick();
        player.releaseUsingItem();
        h.assertTrue(FlintlockPistol.loaded(pistol)
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()) == 1
            && player.getInventory().getItem(1).getCount() == 7, "reload did not pay exactly one belt cartridge before inventory ammunition");

        var target = EntityType.ZOMBIE.create(h.getLevel()); var targetAt = h.absolutePos(new BlockPos(3, 4, 6));
        target.setPos(targetAt.getX() + .5, targetAt.getY(), targetAt.getZ() + .5);
        target.setNoAi(true); target.setNoGravity(true); target.setPersistenceRequired();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60); target.setHealth(60); target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.assertTrue(h.getLevel().addFreshEntity(target), "native hostile target could not enter world");
        h.assertTrue(player.gameMode.useItem(player, player.level(), pistol, InteractionHand.MAIN_HAND).consumesAction(), "native paid trigger failed");
        var shots = h.getLevel().getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(12), shot -> shot.getOwner() == player);
        h.assertTrue(shots.size() == 1 && !FlintlockPistol.loaded(pistol) && pistol.getDamageValue() == 1,
            "trigger did not create one shot, empty the chamber and pay one wear");
        var shot = shots.getFirst();
        h.assertTrue(shot.trainingShot() && MarksmanshipSkill.shotRank(shot) == 10, "paid launch missed shared ranged provenance");
        var saved = shot.saveWithoutId(new CompoundTag()); shot.discard();
        player.getInventory().setItem(2, pistol); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        h.assertTrue(SkillTrees.reset(player, SkillTrees.Skill.COMBAT).success()
            && SkillTrees.reset(player, SkillTrees.Skill.MARKSMANSHIP).success(), "refund fixture failed");
        var restored = FlintlockContent.SHOT.get().create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        // The registered original UUID may persist until the next world tick. Restore and exercise native collision directly.
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true));
        restored.setNoGravity(true); restored.setDeltaMovement(new Vec3(0, 0, FlintlockShot.SPEED));
        for (int tick = 0; tick < 6 && !restored.isRemoved(); tick++) restored.tick();
        h.assertTrue(Math.abs((60 - target.getHealth()) - 12 * 1.10 * 1.06) < .002,
            "the actual pistol collision lost, doubled or recomputed its launch rank/passives after refund");
        h.assertTrue(MarksmanshipSkill.marks(player) == 3204 && CombatSkills.marks(player, false) == 10004
            && CombatSkills.marks(player, true) == 0 && PistolProgression.experience(pistol) == 4,
            "the hit did not train each intended player/item owner exactly once, or trained the swapped sword");
        h.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.MARKSMANSHIP) == 0
            && SkillTrees.available(player, SkillTrees.Skill.MARKSMANSHIP) == 3204 && MiningShop.points(player) == money
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(FlintlockContent.CARTRIDGE.get()) == 1
            && player.getInventory().getItem(1).getCount() == 7 && pistol.getDamageValue() == 1,
            "impact spent currency, reused a cartridge, repeated wear, or lost refunded skill XP");
        restored.tick(); restored.tick();
        h.assertTrue(MarksmanshipSkill.marks(player) == 3204 && CombatSkills.marks(player, false) == 10004
            && PistolProgression.experience(pistol) == 4, "a spent projectile paid practice again");
        restored.discard(); target.discard(); h.succeed();
    }
}
