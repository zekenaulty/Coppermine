package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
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
            && ExplorationSkill.visit(saved,"coppermine:home_sky",-1,-1) && saved.getLong("Charted")==17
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
        // The spawn ring extends beyond this 8-wide template. Keep native entity ticks alive
        // in its bounded approach, owning only additional tickets introduced by this fixture.
        var covered=new ArrayList<ChunkPos>();
        var min=new ChunkPos(seal.offset(-13,0,-13)); var max=new ChunkPos(seal.offset(13,0,13));
        h.testInfo.addListener(new GameTestListener(){
            private boolean closed;
            private void close() {
                if(closed)return;closed=true;
                try {
                    vaultGuards(level,seal).forEach(Entity::discard);
                    var ledger=SurveyVault.Ledger.of(level);
                    ledger.sites.remove(seal.asLong());ledger.setDirty();
                } finally {
                    for(var chunk:covered)TestChunkHolds.release(level,chunk.x,chunk.z);
                }
            }
            @Override public void testStructureLoaded(GameTestInfo info){}
            @Override public void testPassed(GameTestInfo info,GameTestRunner runner){close();}
            @Override public void testFailed(GameTestInfo info,GameTestRunner runner){close();}
            @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){close();}
        });
        for(int x=min.x;x<=max.x;x++)for(int z=min.z;z<=max.z;z++) {
            TestChunkHolds.hold(level,x,z);
            covered.add(new ChunkPos(x,z));
        }
        TestChunkHolds.prepareEntityTerrain(level,covered);
        for(var pos:BlockPos.betweenClosed(seal.offset(-4,-1,-4),seal.offset(4,2,4)))
            level.setBlockAndUpdate(pos,pos.getY()==seal.getY()-1?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(seal,ExpeditionContent.VAULT.get().defaultBlockState());
        var first=actor(h,"FirstScout"); var second=actor(h,"SecondScout");
        var roster=new ArrayList<Raider>();
        var ledger=SurveyVault.Ledger.of(level);
        // The guards can land in different chunks. Terrain alone does not make both entities
        // visible to a UUID lookup. Check readiness before the first use, not after the roster read.
        h.startSequence().thenWaitUntil(()->{
            for(var chunk:covered) TestChunkHolds.assertEntitiesReady(h,level,chunk);
        }).thenExecute(()->{
            SurveyVault.open(level,seal,first); SurveyVault.open(level,seal,second);
            roster.addAll(vaultGuards(level,seal));
            var encounter=ledger.sites.get(seal.asLong());
            h.assertTrue(encounter!=null,"missing shared encounter at "+seal);
            h.assertTrue(roster.size()>=2 && roster.size()<=3 && roster.size()==Integer.bitCount(encounter.roster)
                && encounter.issued==encounter.roster,"wrong shared roster at "+seal+": visible="+roster.size()
                +", issued mask="+encounter.issued+", roster mask="+encounter.roster);
            roster.forEach(guard->guard.setNoAi(true));
            roster.getFirst().kill();
        }).thenWaitUntil(()->h.assertTrue(Integer.bitCount(ledger.sites.get(seal.asLong()).fallen)==1,
            "waiting for the first guard's actual defeat to reach the ledger")).thenExecute(()->{
            var saved=SurveyVault.Ledger.load(ledger.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
            h.assertTrue(Integer.bitCount(saved.sites.get(seal.asLong()).fallen)==1,"one defeated guard did not survive a ledger round trip");
            SurveyVault.open(level,seal,second);
            var left=vaultGuards(level,seal);
            h.assertTrue(left.size()==roster.size()-1,"a defeated guard respawned");
            left.forEach(Entity::kill);
        }).thenWaitUntil(()->{
            var encounter=ledger.sites.get(seal.asLong());
            h.assertTrue(encounter.fallen==encounter.roster,"waiting for the remaining guards' actual defeats to reach the ledger");
        }).thenExecute(()->{
            var result=SurveyVault.open(level,seal,first);
            // With Lootr the barrel keeps its loot table so each player rolls their own share.
            h.assertTrue(level.getBlockEntity(seal) instanceof BarrelBlockEntity b
                && (SurveyVault.lootr() ? SurveyVault.CACHE.equals(b.getLootTable()) : b.getLootTable()==null && !b.isEmpty()),
                "vault did not open into a supply barrel: "+result);
            level.setBlockAndUpdate(seal,ExpeditionContent.VAULT.get().defaultBlockState());
            SurveyVault.open(level,seal,second);
            h.assertTrue(level.getBlockState(seal).is(ExpeditionContent.VAULT.get()),"second visitor minted a duplicate cache");
        }).thenSucceed();
    }
    private static List<Raider> vaultGuards(ServerLevel level,BlockPos seal) {
        var guards=new ArrayList<Raider>();
        for(int slot=0;slot<3;slot++)
            if(level.getEntity(SurveyVault.guardId(level,seal,slot)) instanceof Raider guard)guards.add(guard);
        return guards;
    }
}
