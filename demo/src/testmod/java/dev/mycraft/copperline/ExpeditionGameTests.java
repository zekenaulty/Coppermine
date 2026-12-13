package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class ExpeditionGameTests {
    private static ServerPlayer actor(GameTestHelper h, String name) {
        return CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(),name));
    }
    @GameTest(template="test_room")
    public static void chartedChunksHaveOneAddressAndOneReward(GameTestHelper h) {
        var p = actor(h,"Scout");
        for (int i=-8;i<8;i++) ExplorationSkill.travel(p,i,-1);
        var atlas = ExplorationSkill.atlas(p);
        h.assertTrue(atlas.getLong("Charted")==16 && p.totalExperience==2,"did not pay for sixteen unique chunks");
        for (int i=7;i>=-8;i--) ExplorationSkill.travel(p,i,-1);
        var saved = atlas.copy();
        h.assertTrue(!ExplorationSkill.visit(saved,p.level().dimension().location().toString(),-1,-1)
            && ExplorationSkill.visit(saved,"mycraft:home_sky",-1,-1) && saved.getLong("Charted")==17
            && p.totalExperience==2,"dimensions, negatives or revisits were counted incorrectly");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void flaxGrowsInEarthAndTheBagKeepsItsContents(GameTestHelper h) {
        var pot = GardenGameTests.pot(h,new BlockPos(2,2,2),false);
        var seeds = new ItemStack(ExpeditionContent.SEEDS.get());
        h.assertTrue(GardenGameTests.sow(pot,seeds),"could not sow flax in ordinary crop soil");
        for(int i=0; i<8; i++) pot.boneMeal();
        var drops=pot.rollHarvest(h.getLevel());
        h.assertTrue(drops.stream().anyMatch(s->s.is(ExpeditionContent.FIBRE.get())),"ripe pot had no flax fibre");
        pot.harvested();
        h.assertTrue(pot.plant().is(ExpeditionContent.SEEDS.get()),"flax had to be replanted after an automatic harvest");
        var sack=new ItemStack(ExpeditionContent.BAG.get());
        var contents=new BundleContents.Mutable(sack.get(DataComponents.BUNDLE_CONTENTS));
        var string=new ItemStack(Items.STRING,32);
        h.assertTrue(contents.tryInsert(string)==32 && string.isEmpty(),"field bag did not accept harvested string");
        sack.set(DataComponents.BUNDLE_CONTENTS,contents.toImmutable());
        var roundTrip=ItemStack.parse(h.getLevel().registryAccess(),sack.save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(ItemStack.matches(sack,roundTrip) && !sack.getItem().canFitInsideContainerItems(),"bag contents or nesting protection failed");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void theSurveyLessonUnlocksReplacementAndItsModesPersist(GameTestHelper h) {
        var level=h.getLevel();
        var p=actor(h,"Surveyor");
        var compass=new ItemStack(ExpeditionContent.COMPASS.get());
        var plan=(IntegrationPlan)level.getRecipeManager().byKey(Copperline.id("integration/survey_compass")).orElseThrow().value();
        int missing = plan.missing(IntegrationPlan.Mastery.earned(p));
        h.assertTrue(IntegrationPlan.Mastery.SURVEY.in(missing) && IntegrationPlan.transferProblem(missing)==null,
                "locked survey plan must report the lesson without a stock transfer error");
        Copperline.record(p,Copperline.SURVEY);
        h.assertTrue(plan.missing(IntegrationPlan.Mastery.earned(p))==0 && SurveyCompass.canReadPostmarks(compass),"survey lesson or postmark tool rejected");
        p.setItemInHand(InteractionHand.MAIN_HAND,compass);
        p.setShiftKeyDown(true);
        for(var m: List.of(SurveyCompass.Mode.LANDFORM,SurveyCompass.Mode.VILLAGE,SurveyCompass.Mode.DUNGEON,SurveyCompass.Mode.POSTMARK)){
            compass.use(level,p,InteractionHand.MAIN_HAND);
            h.assertTrue(SurveyCompass.mode(compass.copy())==m,"lost compass mode "+m);
        }
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=100)
    public static void aVaultHasOneRosterAndOneSharedCache(GameTestHelper h) {
        var level=h.getLevel(); var seal=h.absolutePos(new BlockPos(5,3,5));
        for(var pos:BlockPos.betweenClosed(seal.offset(-4,-1,-4),seal.offset(4,2,4)))
            level.setBlockAndUpdate(pos,pos.getY()==seal.getY()-1?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(seal,ExpeditionContent.VAULT.get().defaultBlockState());
        var first=actor(h,"FirstScout"); var second=actor(h,"SecondScout");
        SurveyVault.open(level,seal,first); SurveyVault.open(level,seal,second);
        var roster=level.getEntitiesOfClass(Raider.class,new AABB(seal).inflate(6),e->e.getPersistentData().contains(SurveyVault.MARK));
        h.assertTrue(roster.size()>=2 && roster.size()<=3,"wrong shared roster: "+roster.size());
        var ledger=SurveyVault.Ledger.of(level);
        roster.getFirst().kill();
        // Native death removal follows entity ticks, which need not match a fixed GameTest delay.
        h.startSequence().thenWaitUntil(()->h.assertTrue(Integer.bitCount(ledger.sites.get(seal.asLong()).fallen)==1,
            "waiting for the first guard's actual defeat to reach the ledger")).thenExecute(()->{
            var saved=SurveyVault.Ledger.load(ledger.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
            h.assertTrue(Integer.bitCount(saved.sites.get(seal.asLong()).fallen)==1,"one defeated guard did not survive a ledger round trip");
            SurveyVault.open(level,seal,second);
            var left=level.getEntitiesOfClass(Raider.class,new AABB(seal).inflate(12),e->e.getPersistentData().contains(SurveyVault.MARK));
            h.assertTrue(left.size()==roster.size()-1,"a defeated guard respawned");
            left.forEach(Entity::kill);
        }).thenWaitUntil(()->{
            var encounter=ledger.sites.get(seal.asLong());
            h.assertTrue(encounter.fallen==encounter.roster,"waiting for the remaining guards' actual defeats to reach the ledger");
        }).thenExecute(()->{
            var result=SurveyVault.open(level,seal,first);
            h.assertTrue(level.getBlockEntity(seal) instanceof BarrelBlockEntity b && b.getLootTable()!=null,
                "vault did not open into a real loot barrel: "+result);
            level.setBlockAndUpdate(seal,ExpeditionContent.VAULT.get().defaultBlockState());
            SurveyVault.open(level,seal,second);
            h.assertTrue(level.getBlockState(seal).is(ExpeditionContent.VAULT.get()),"second visitor minted a duplicate cache");
        }).thenSucceed();
    }
}
