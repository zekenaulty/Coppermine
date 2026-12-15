package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native damage and player saves exercise source-independent, cumulative Defense practice. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class DefensePracticeGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"DefensePractice"));
        var wire=p.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        p.setGameMode(GameType.SURVIVAL);p.setShiftKeyDown(false);p.setNoGravity(true);
        var at=h.absolutePos(new BlockPos(3,4,3));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);p.setHealth(100);p.getFoodData().setFoodLevel(17);
        for(int i=0;i<61;i++)p.tick();
        return p;
    }

    private static ItemStack chest(ServerPlayer p) {
        var gear=new ItemStack(EquipmentContent.CHEST.get());p.setItemSlot(EquipmentSlot.CHEST,gear);p.doTick();return gear;
    }

    private static void paid(GameTestHelper h,ServerPlayer p,ItemStack armor,long expected,String context) {
        h.assertTrue(DefenseSkill.marks(p)==expected&&EquipmentProgress.defenseExperience(armor)==expected,
                context+": player="+DefenseSkill.marks(p)+", armor="+EquipmentProgress.defenseExperience(armor)+", expected="+expected);
    }

    private static void hurt(GameTestHelper h,ServerPlayer p,DamageSource source,float damage) {
        p.invulnerableTime=0;
        h.assertTrue(p.hurt(source,damage),"native damage was rejected: "+source);
    }

    @GameTest(template="test_room")
    public static void environmentalDamageTrainsThePlayerAndOnlyArmorWornForItsRealHealthLoss(GameTestHelper h) {
        var sources=h.getLevel().damageSources();
        for(var source:List.of(sources.fall(),sources.onFire(),sources.lava(),sources.drown(),sources.inWall(),
                sources.freeze(),sources.starve(),sources.magic(),sources.wither(),sources.explosion(null,null))) {
            var p=actor(h);var gear=chest(p);var helmet=new ItemStack(EquipmentContent.HELMET.get());
            var stored=new ItemStack(EquipmentContent.CHEST.get());p.getInventory().setItem(8,stored);
            p.setItemSlot(EquipmentSlot.HEAD,helmet);p.doTick();float before=p.getHealth();
            hurt(h,p,source,4);
            double lost=(double)before-p.getHealth();long expected=(long)Math.floor(2*lost);
            h.assertTrue(lost>0&&expected>0,"source did not remove measurable health: "+source);
            paid(h,p,gear,expected,"environmental source "+source);
            h.assertTrue(EquipmentProgress.defenseExperience(helmet)==expected&&EquipmentProgress.defenseExperience(stored)==0,
                    "environmental damage multiplied player practice or trained stored equipment: "+source);
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void alliedAndSelfAttributedHealthDamageAlsoTrainDefense(GameTestHelper h) {
        var p=actor(h);var gear=chest(p);var mob=EntityType.ZOMBIE.create(h.getLevel());
        var team=h.getLevel().getScoreboard().addPlayerTeam("defense_"+UUID.randomUUID().toString().substring(0,8));
        try {
            h.getLevel().getScoreboard().addPlayerToTeam(p.getScoreboardName(),team);
            h.getLevel().getScoreboard().addPlayerToTeam(mob.getScoreboardName(),team);
            h.assertTrue(p.isAlliedTo(mob),"allied damage fixture has no shared team");
            float before=p.getHealth();hurt(h,p,h.getLevel().damageSources().mobAttack(mob),4);
            long expected=(long)Math.floor(2*((double)before-p.getHealth()));
            h.assertTrue(expected>0,"allied damage did not reach health");paid(h,p,gear,expected,"allied hit");
        } finally {h.getLevel().getScoreboard().removePlayerTeam(team);}
        var self=actor(h);var selfArmor=chest(self);float before=self.getHealth();
        var server=self.server;boolean pvp=server.isPvpAllowed();
        try { server.setPvpAllowed(true);hurt(h,self,h.getLevel().damageSources().playerAttack(self),4); }
        finally { server.setPvpAllowed(pvp); }
        long expected=(long)Math.floor(2*((double)before-self.getHealth()));
        h.assertTrue(expected>0,"self-attributed native hit did not reach health");paid(h,self,selfArmor,expected,"self-attributed hit");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void fractionalDefensePracticeCarriesThroughAPlayerSaveWithoutRoundingEveryHitUp(GameTestHelper h) {
        ServerPlayer[] current={actor(h)};chest(current[0]);
        for(int i=1;i<=4;i++) {
            final int hit=i;
            h.runAfterDelay(i,()->{
                var p=current[0];var armor=p.getItemBySlot(EquipmentSlot.CHEST);float before=p.getHealth();
                hurt(h,p,h.getLevel().damageSources().fall(),.125f);
                h.assertTrue(before-p.getHealth()==.125f,"fractional fixture did not lose one eighth health");
                paid(h,p,armor,hit==4?1:0,"fractional hit "+hit);
                if(hit==2) {
                    var saved=p.saveWithoutId(new CompoundTag());var restored=actor(h);restored.load(saved);
                    current[0]=restored;
                    paid(h,restored,restored.getItemBySlot(EquipmentSlot.CHEST),0,"saved fractional practice");
                }
                if(hit==4) {
                    var bulk=actor(h);var bulkArmor=chest(bulk);
                    hurt(h,bulk,h.getLevel().damageSources().fall(),.5f);
                    paid(h,bulk,bulkArmor,1,"one half-health hit matches four eighth-health hits");h.succeed();
                }
            });
        }
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void defenseCapsOneTickWithoutBankingExcessAndLethalHitsCreditOnlyRemainingHealth(GameTestHelper h) {
        var p=actor(h);var armor=chest(p);var source=h.getLevel().damageSources().fall();
        hurt(h,p,source,20.375f);paid(h,p,armor,16,"large hit cap");
        hurt(h,p,source,4);paid(h,p,armor,16,"second actual hit in the same tick");
        var lethal=actor(h);var lastArmor=chest(lethal);lethal.setHealth(1.25f);
        hurt(h,lethal,source,100);
        h.assertTrue(lethal.getHealth()==0,"overkill fixture survived");
        paid(h,lethal,lastArmor,2,"lethal hit may credit only the remaining one and a quarter health");
        h.runAfterDelay(1,()->{
            hurt(h,p,source,.25f);paid(h,p,armor,16,"capped damage must not leave excess practice for the next hit");
        });
        h.runAfterDelay(2,()->{
            hurt(h,p,source,.25f);paid(h,p,armor,17,"two later quarter-health hits accumulate one point");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void partialAbsorptionTrainsOnlyTheHealthLostAndCarriesThatFraction(GameTestHelper h) {
        var p=actor(h);var armor=chest(p);p.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);p.setAbsorptionAmount(2.75f);
        float before=p.getHealth();var source=h.getLevel().damageSources().fall();hurt(h,p,source,3);
        h.assertTrue(before-p.getHealth()==.25f&&p.getAbsorptionAmount()==0,"partial absorption fixture lost the wrong health");
        paid(h,p,armor,0,"absorbed damage must not contribute practice");
        h.runAfterDelay(1,()->{
            hurt(h,p,source,.25f);paid(h,p,armor,1,"two actual quarter-health losses make one point");h.succeed();
        });
    }
}
