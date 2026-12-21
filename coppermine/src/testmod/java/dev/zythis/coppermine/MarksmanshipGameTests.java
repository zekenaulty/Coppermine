package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real weapon releases and native damage events exercise the shared player skill independently of pistol rank. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MarksmanshipGameTests {
    private static final InteractionHand MAIN=InteractionHand.MAIN_HAND;
    private static ServerPlayer actor(GameTestHelper h){
        var player=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Archer"));
        var at=h.absolutePos(new BlockPos(3,4,3));player.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);
        player.setShiftKeyDown(false);player.setNoGravity(true);player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0);player.setXRot(0);return player;
    }
    private static void marks(ServerPlayer player,long marks){Copperline.child(Copperline.data(player),"Marksmanship").putLong("Marks",marks);}
    private static Zombie enemy(GameTestHelper h){
        var zombie=EntityType.ZOMBIE.create(h.getLevel());var at=h.absolutePos(new BlockPos(3,4,6));
        zombie.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);zombie.setNoAi(true);zombie.setNoGravity(true);zombie.setPersistenceRequired();
        zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);zombie.setHealth(60);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.assertTrue(h.getLevel().addFreshEntity(zombie),"hostile target did not enter the level");return zombie;
    }
    private static void useTicks(ServerPlayer player,int ticks){for(int i=0;i<ticks;i++)player.doTick();}
    private static void fly(Projectile projectile){for(int i=0;i<6&&!projectile.isRemoved();i++)projectile.tick();}
    private static AbstractArrow bow(GameTestHelper h,ServerPlayer player,boolean crossbow){
        var area=player.getBoundingBox().inflate(12);
        var prior=h.getLevel().getEntitiesOfClass(AbstractArrow.class,area).stream().map(Projectile::getUUID).collect(Collectors.toSet());
        var weapon=new ItemStack(crossbow?Items.CROSSBOW:Items.BOW);player.setItemInHand(MAIN,weapon);
        player.getInventory().setItem(1,new ItemStack(Items.ARROW,2));
        h.assertTrue(player.gameMode.useItem(player,player.level(),weapon,MAIN).consumesAction()&&player.isUsingItem(),"native bow/crossbow use never started");
        useTicks(player,crossbow?CrossbowItem.getChargeDuration(weapon,player)+1:21);player.releaseUsingItem();
        if(crossbow){
            h.assertTrue(CrossbowItem.isCharged(weapon),"native crossbow failed to load its paid arrow");
            player.gameMode.useItem(player,player.level(),weapon,MAIN);
            h.assertTrue(!CrossbowItem.isCharged(weapon),"native crossbow did not clear its chamber after firing");
        }
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,area,arrow->arrow.getOwner()==player&&!prior.contains(arrow.getUUID()));
        h.assertTrue(arrows.size()==1&&player.getInventory().getItem(1).getCount()==1,"native release did not pay one arrow and create one projectile");
        var arrow=arrows.getFirst();
        // Keep the native fired-from item and collision; remove random critical/spread variance for damage comparison.
        arrow.setCritArrow(false);arrow.setNoGravity(true);arrow.setDeltaMovement(new Vec3(0,0,3));return arrow;
    }
    private static Arrow source(GameTestHelper h,ServerPlayer player){
        var arrow=new Arrow(h.getLevel(),player,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));
        arrow.setPos(player.getEyePosition());arrow.setNoGravity(true);arrow.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(h.getLevel().addFreshEntity(arrow),"damage source did not enter the level");return arrow;
    }
    private static void reset(Zombie target){target.setHealth(60);target.invulnerableTime=0;}

    @GameTest(template="test_room",timeoutTicks=60)
    public static void nativeBowsAndCrossbowsShareMarksAndTheActualDamageBenefitWithoutTrainingAHeldPistol(GameTestHelper h){
        var player=actor(h);var heldPistol=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(heldPistol);
        var target=enemy(h);var first=bow(h,player,false);double nativeDamage=Math.ceil(first.getDeltaMovement().length()*first.getBaseDamage());
        h.assertTrue(MarksmanshipSkill.shotRank(first)==0&&MarksmanshipSkill.marks(player)==0,"launch granted marks or a free rank");
        player.setItemInHand(MAIN,heldPistol);fly(first);
        h.assertTrue(Math.abs((60-target.getHealth())-nativeDamage)<.001&&MarksmanshipSkill.marks(player)==4
                &&PistolProgression.experience(heldPistol)==0,"ordinary bow hit did not credit only player practice at baseline damage");
        first.discard();target.discard();marks(player,3200);
        for(boolean crossbow:new boolean[]{false,true}){
            target=enemy(h);var arrow=bow(h,player,crossbow);nativeDamage=Math.ceil(arrow.getDeltaMovement().length()*arrow.getBaseDamage());
            h.assertTrue(MarksmanshipSkill.shotRank(arrow)==10,"native launch did not snapshot mastered marksmanship");
            player.setItemInHand(MAIN,heldPistol);fly(arrow);
            h.assertTrue(Math.abs((60-target.getHealth())-nativeDamage*1.1)<.002,
                    "shared ten-percent benefit did not reach real "+(crossbow?"crossbow":"bow")+" damage");
            arrow.discard();target.discard();
        }
        h.assertTrue(MarksmanshipSkill.marks(player)==3208&&PistolProgression.experience(heldPistol)==0,
                "both native ranged types did not advance one ledger, or bow damage trained an unrelated held pistol");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void onePaidFlintlockHitTrainsThePlayerAndOnlyItsFiringItemWithoutCurrencyChanges(GameTestHelper h){
        var player=actor(h);marks(player,3200);player.giveExperiencePoints(375);int money=player.totalExperience;
        var pistol=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(pistol);player.setItemInHand(MAIN,pistol);
        player.getInventory().setItem(1,new ItemStack(FlintlockContent.CARTRIDGE.get(),2));
        player.gameMode.useItem(player,player.level(),pistol,MAIN);useTicks(player,FlintlockPistol.reloadTicks(pistol));player.releaseUsingItem();
        h.assertTrue(FlintlockPistol.loaded(pistol)&&player.getInventory().getItem(1).getCount()==1,"native reload failed its real cartridge payment");
        var target=enemy(h);player.gameMode.useItem(player,player.level(),pistol,MAIN);
        var shot=h.getLevel().getEntitiesOfClass(FlintlockShot.class,player.getBoundingBox().inflate(12),s->s.getOwner()==player).getFirst();
        h.assertTrue(MarksmanshipSkill.shotRank(shot)==10,"pistol launch missed the common snapshot");
        player.getInventory().setItem(2,pistol);var other=new ItemStack(FlintlockContent.PISTOL.get());PistolProgression.identify(other);
        player.setItemInHand(MAIN,other);shot.setNoGravity(true);shot.setDeltaMovement(new Vec3(0,0,FlintlockShot.SPEED));fly(shot);
        h.assertTrue(Math.abs((60-target.getHealth())-13.2f)<.002&&MarksmanshipSkill.marks(player)==3204,
                "flintlock did not receive exactly one common damage benefit and one mark award");
        h.assertTrue(PistolProgression.experience(pistol)==4&&PistolProgression.experience(other)==0
                &&player.totalExperience==money&&player.getInventory().getItem(1).getCount()==1,
                "shared skill duplicated item practice, credited the swapped gun, spent another cartridge or changed currency");
        target.discard();h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void launchSnapshotsAndPerTargetCreditsSurviveSavingAndPlayerPracticeSurvivesReloadAndDeath(GameTestHelper h){
        var player=actor(h);marks(player,128);var arrow=bow(h,player,false);arrow.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(MarksmanshipSkill.shotRank(arrow)==2,"rank-two launch snapshot is missing");
        marks(player,3200);player.setItemInHand(MAIN,new ItemStack(Items.STICK));var target=enemy(h);
        h.assertTrue(target.hurt(h.getLevel().damageSources().arrow(arrow,player),8),"native damage fixture did not land");
        h.assertTrue(Math.abs((60-target.getHealth())-8.16f)<.002&&MarksmanshipSkill.marks(player)==3204,
                "in-flight rank changed retroactively or a weapon swap lost the earned hit");
        var saved=arrow.saveWithoutId(new CompoundTag());arrow.discard();
        var restored=EntityType.ARROW.create(h.getLevel());restored.load(saved);restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored,h.getLevel(),true));
        h.assertTrue(MarksmanshipSkill.shotRank(restored)==2,"projectile reload changed the launch rank");
        reset(target);target.hurt(h.getLevel().damageSources().arrow(restored,player),8);
        h.assertTrue(MarksmanshipSkill.marks(player)==3204,"saved projectile credited the same victim twice");
        target.discard();target=enemy(h);target.hurt(h.getLevel().damageSources().arrow(restored,player),8);
        h.assertTrue(MarksmanshipSkill.marks(player)==3208,"a piercing-style second distinct victim could not earn its one mark award");
        var legacy=new Arrow(h.getLevel(),player,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(legacy,h.getLevel(),true));reset(target);
        target.hurt(h.getLevel().damageSources().arrow(legacy,player),8);
        h.assertTrue(MarksmanshipSkill.marks(player)==3208&&Math.abs((60-target.getHealth())-8)<.001,
                "an old saved arrow was retroactively enrolled at current mastery");
        var playerSave=player.saveWithoutId(new CompoundTag());var reloaded=actor(h);reloaded.load(playerSave);
        h.assertTrue(MarksmanshipSkill.marks(reloaded)==3208&&MarksmanshipSkill.rank(reloaded)==10,"ordinary player save/reload lost the shared ledger");
        var clone=CopperlineGameTests.actor(h.getLevel(),player.getGameProfile());clone.restoreFrom(player,false);
        h.assertTrue(MarksmanshipSkill.marks(clone)==3208,"native death restore lost the persisted player skill");
        restored.discard();legacy.discard();target.discard();h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void canceledShieldedAlliedAndIneligibleHitsEarnNoMarksAndKeepNativeDefenses(GameTestHelper h){
        var player=actor(h);marks(player,3200);var target=enemy(h);var arrow=source(h,player);var targetId=target.getUUID();
        Consumer<LivingIncomingDamageEvent> block=event->{if(event.getEntity().getUUID().equals(targetId))event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,block);
        try {
            target.hurt(h.getLevel().damageSources().arrow(arrow,player),8);
            h.assertTrue(target.getHealth()==60&&MarksmanshipSkill.marks(player)==3200,"canceled damage trained the skill or bypassed a protection hook");
        } finally {NeoForge.EVENT_BUS.unregister(block);}
        // Ticking the shield timer also ticks sunlight. A pumpkin stops sunburn without adding armor, as in SkillPassiveGameTests.
        target.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.CARVED_PUMPKIN));
        target.setYRot(180);target.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD));target.startUsingItem(InteractionHand.OFF_HAND);
        for(int i=0;i<6;i++)target.tick();
        h.assertTrue(target.isBlocking(),"native hostile shield fixture did not enter blocking");
        target.hurt(h.getLevel().damageSources().arrow(arrow,player),8);
        h.assertTrue(target.getHealth()==60&&MarksmanshipSkill.marks(player)==3200,"fully shielded hit granted practice");
        target.stopUsingItem();target.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);reset(target);
        target.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.IRON_CHESTPLATE));target.tick();reset(target);
        target.hurt(h.getLevel().damageSources().arrow(arrow,player),8);
        h.assertTrue(60-target.getHealth()>0&&60-target.getHealth()<8.8
                &&MarksmanshipSkill.marks(player)==3204,"shared bonus bypassed native armor or failed to recognize a real mitigated hit");
        target.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);target.tick();arrow.discard();reset(target);
        var team=h.getLevel().getScoreboard().addPlayerTeam("mark_"+UUID.randomUUID().toString().substring(0,8));
        try {
            h.getLevel().getScoreboard().addPlayerToTeam(player.getScoreboardName(),team);
            h.getLevel().getScoreboard().addPlayerToTeam(target.getScoreboardName(),team);
            arrow=source(h,player);target.hurt(h.getLevel().damageSources().arrow(arrow,player),8);
            h.assertTrue(MarksmanshipSkill.marks(player)==3204&&Math.abs((60-target.getHealth())-8)<.001,"allied hostile received skill bonus or trained practice");
            arrow.discard();
        } finally {h.getLevel().getScoreboard().removePlayerTeam(team);}
        reset(target);player.setGameMode(GameType.CREATIVE);arrow=source(h,player);player.setGameMode(GameType.SURVIVAL);
        target.hurt(h.getLevel().damageSources().arrow(arrow,player),8);
        h.assertTrue(MarksmanshipSkill.marks(player)==3204&&Math.abs((60-target.getHealth())-8)<.001,"a creative launch became eligible after changing game mode");
        arrow.discard();reset(target);
        var fake=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"FakeArcher"));
        var fakeArrow=new Arrow(h.getLevel(),fake,new ItemStack(Items.ARROW),new ItemStack(Items.BOW));h.getLevel().addFreshEntity(fakeArrow);
        target.hurt(h.getLevel().damageSources().arrow(fakeArrow,fake),8);
        h.assertTrue(MarksmanshipSkill.marks(fake)==0&&Math.abs((60-target.getHealth())-8)<.001,"fake-player projectile gained a bonus or earned marks");
        fakeArrow.discard();target.discard();h.succeed();
    }
}
