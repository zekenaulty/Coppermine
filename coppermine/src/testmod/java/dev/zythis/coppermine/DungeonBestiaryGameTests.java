package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonBestiaryGameTests {
    @GameTest(template="test_room")
    public static void guardCrossfireProtectsOnlyItsOwnFormation(GameTestHelper h) {
        var level = h.getLevel();
        var axeman = DungeonBestiary.AXEMAN.get().create(level);
        var warden = DungeonBestiary.WARDEN.get().create(level);
        var goblin = DungeonBestiary.GOBLIN.get().create(level);
        var fighter = CopperlineGameTests.actor(level, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "RingFighter"));
        h.assertTrue(CombatSkills.hostile(warden, fighter), "the Bailiff must qualify for hostile-enemy combat practice");
        h.assertTrue(!CombatSkills.hostile(EntityType.IRON_GOLEM.create(level), fighter), "village guardians must retain their ordinary status");
        for (var mob : new Mob[]{axeman, warden, goblin}) {
            var marker = new CompoundTag();
            marker.putBoolean("Scripted", true);
            marker.putString("World", level.dimension().location().toString());
            marker.putLong("Seal", h.absolutePos(BlockPos.ZERO).asLong());
            mob.getPersistentData().put(SurveyVault.MARK, marker);
        }
        var hit = level.damageSources().mobAttack(axeman);
        float before = warden.getHealth();
        warden.setTarget(goblin);
        h.assertTrue(warden.getTarget() == null, "a guard selected its own goblin as a target");
        warden.hurt(hit, 6);
        h.assertTrue(warden.getHealth() == before, "a guard damaged its own formation");
        axeman.getPersistentData().getCompound(SurveyVault.MARK).putLong("Seal", h.absolutePos(BlockPos.ZERO.above()).asLong());
        warden.hurt(hit, 6);
        h.assertTrue(warden.getHealth() < before, "a different seal's guards gained friendly-fire immunity");
        h.assertTrue(goblin.getBbHeight() < 1.5 && DungeonBestiary.COLOSSUS.get().getHeight() > EntityType.IRON_GOLEM.getHeight(),
            "goblin and colossus silhouettes lost their authored size");
        h.succeed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=300)
    public static void colossusWarnsAllowsADodgeThenStrikesOnTheNextCycle(GameTestHelper h) {
        var site = new SurveyTrialGameTests.Scope(h, 557056);
        site.cover(site.origin.offset(-5,0,-5), site.origin.offset(5,4,5));
        var player = site.actor("HammerTester", true);
        var boss = DungeonBestiary.COLOSSUS.get().create(site.level);
        double x = site.origin.getX() + .5, y = site.origin.getY(), z = site.origin.getZ() + .5;
        h.startSequence().thenWaitUntil(site::ready).thenExecute(() -> {
            boss.moveTo(x,y,z,0,0);
            boss.setNoGravity(true);
            player.setInvulnerable(false);
            player.setPos(x+3,y,z);
            site.level.addFreshEntity(boss);
            boss.setTarget(player);
        }).thenWaitUntil(() -> h.assertTrue(boss.stroke() >= 10, "boss failed to show a wind-up before impact"))
          .thenExecute(() -> {
              h.assertTrue(player.getHealth() == player.getMaxHealth(), "the warning dealt immediate damage");
              var copy = DungeonBestiary.COLOSSUS.get().create(site.level);
              copy.load(boss.saveWithoutId(new CompoundTag()));
              h.assertTrue(copy.stroke() == boss.stroke(), "reloading shortened the hammer warning");
              player.setPos(x+4.25,y,z);
          }).thenWaitUntil(() -> h.assertTrue(boss.stroke() < 0, "first stroke never reached recovery"))
          .thenExecute(() -> {
              h.assertTrue(player.getHealth() == player.getMaxHealth(), "dodging the visible ring still took damage");
              player.setPos(x+3,y,z);
          }).thenWaitUntil(() -> h.assertTrue(boss.stroke() > 0, "boss failed to begin a second stroke after recovery"))
          .thenWaitUntil(() -> h.assertTrue(boss.stroke() < 0 && player.getHealth() < player.getMaxHealth(),
              "standing inside the ring failed to take damage on impact"))
          .thenExecute(boss::discard).thenSucceed();
    }
    private DungeonBestiaryGameTests() {}
}
