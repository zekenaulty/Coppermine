package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.HeartProgress.*;
import static dev.mycraft.copperline.SkillTrees.Skill.COMBAT;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class HeartsGameTests {
    private static ServerPlayer actor(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"HeartTester"));
        p.setGameMode(GameType.SURVIVAL);
        Copperline.child(Copperline.data(p),"Combat").putLong("Marks",Long.MAX_VALUE);
        return p;
    }
    @GameTest(template="test_room")
    public static void healthRowsTiersAndNativeSaves(GameTestHelper h){
        var p=actor(h);p.setHealth(1);
        h.assertTrue(SkillTrees.node(61).id().equals(COUNT)&&p.getMaxHealth()==20,"initial hearts or catalog index");
        for(int i=1;i<=20;i++){
            var result=SkillTrees.purchase(p,COUNT);
            h.assertTrue(result.success()&&result.amount()==64L*i&&p.getHealth()==1&&p.getMaxHealth()==20+2*i
                &&p.getAttributeValue(PassiveSkillEffects.EXTRA_HEARTS)==i,"whole heart rank "+i);
            if(i<20)h.assertTrue(!SkillTrees.purchase(p,STRENGTH).success(),"strength opened before 30 hearts");
        }
        long spent=SkillTrees.spent(p,COMBAT);
        h.assertTrue(!SkillTrees.purchase(p,COUNT).success()&&SkillTrees.spent(p,COMBAT)==spent,"charged for rank 21");
        for(int tier=1;tier<=2;tier++){
            var result=SkillTrees.purchase(p,STRENGTH);
            h.assertTrue(result.success()&&result.amount()==128L*tier*tier&&p.getMaxHealth()==60+30*tier
                &&p.getHealth()==1&&p.getAttributeValue(PassiveSkillEffects.HEART_TIER)==tier,"strength tier "+tier);
        }
        p.setHealth(101);
        var loaded=actor(h);loaded.load(p.saveWithoutId(new CompoundTag()));
        var clone=CopperlineGameTests.actor(h.getLevel(),p.getGameProfile());clone.restoreFrom(p,false);
        for(var restored:new ServerPlayer[]{loaded,clone}){
            PassiveSkillEffects.refresh(restored);
            h.assertTrue(restored.getMaxHealth()==120&&restored.getAttributeValue(PassiveSkillEffects.HEART_TIER)==2,
                "death or relog lost strength");
        }
        h.assertTrue(loaded.getHealth()==101,"save boundary clamped current health");
        loaded.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(10);loaded.setAbsorptionAmount(5);
        loaded.getAttribute(Attributes.MAX_HEALTH).addOrUpdateTransientModifier(
            new AttributeModifier(Copperline.id("external_test"),4,AttributeModifier.Operation.ADD_VALUE));
        h.assertTrue(SkillTrees.reset(loaded,COMBAT).success()&&loaded.getHealth()==24&&loaded.getMaxHealth()==24
            &&loaded.getAbsorptionAmount()==5&&loaded.getAttributeValue(PassiveSkillEffects.HEART_TIER)==0,"reset or external modifiers");
        for(int i=2;i<MAX_TIER;i++)h.assertTrue(SkillTrees.purchase(p,STRENGTH).success(),"early limit "+i);
        spent=SkillTrees.spent(p,COMBAT);
        h.assertTrue(p.getMaxHealth()==1020&&!SkillTrees.purchase(p,STRENGTH).success()&&SkillTrees.spent(p,COMBAT)==spent,"over-cap charge");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void veteranMigrationIsOnceOnlyAndRefundsOnlyItsOwnSpend(GameTestHelper h){
        for(int old:new int[]{1,10,20,21,Integer.MAX_VALUE}){
            var p=actor(h);var data=SkillTrees.allocation(p,COMBAT);var ranks=Copperline.child(data,"Ranks");
            data.putInt("Format",1);ranks.putInt(STRENGTH,old);ranks.putInt("combat_slayer",1);
            int extra=Math.min(old,20);
            long actual=old==Integer.MAX_VALUE?128:128L*old*(old+1)*(2*old+1)/6;
            data.putLong("Spent",actual+24);
            PassiveSkillEffects.refresh(p);var saved=data.copy();PassiveSkillEffects.refresh(p);
            h.assertTrue(saved.equals(data)&&SkillTrees.rank(p,COUNT)==extra&&SkillTrees.rank(p,STRENGTH)==0
                &&SkillTrees.spent(p,COMBAT)==24+Math.min(actual,32L*extra*(extra+1))
                &&SkillTrees.rank(p,"combat_slayer")==1&&p.getMaxHealth()==20+2*extra,"migration "+old);
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void externalModifiersAreIncludedInHealthLimitAndPreview(GameTestHelper h){
        var p=actor(h);
        var health=p.getAttribute(Attributes.MAX_HEALTH);
        health.addOrUpdateTransientModifier(new AttributeModifier(Copperline.id("external_double"),1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        h.assertTrue(projected(p,1,0)==44,"projected purchase ignored multiplier");
        for(int i=0;i<20;i++)h.assertTrue(SkillTrees.purchase(p,COUNT).success(),"blocked heart "+i);
        for(int i=0;i<15;i++)h.assertTrue(SkillTrees.purchase(p,STRENGTH).success(),"blocked tier "+i);
        long before=SkillTrees.spent(p,COMBAT);
        h.assertTrue(p.getMaxHealth()==1020&&projected(p,20,16)==1080&&!SkillTrees.purchase(p,STRENGTH).success()
            &&SkillTrees.spent(p,COMBAT)==before,"charged beyond external health limit");
        h.succeed();
    }
}
