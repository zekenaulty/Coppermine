package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.gametest.*;
import java.util.Objects;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class AssayQuestGameTests {
    private static Item item(String resource) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(resource)).orElseThrow();
    }
    private static boolean has(ServerPlayer p,String fact) {return Copperline.has(p,"assay/"+fact);}
    private static void hold(ServerPlayer p,int slot,Item item,int count) {
        var stack=new ItemStack(item,count);
        p.getInventory().setItem(slot,stack);
        // The server owns real inventory and advancement listeners. The synthetic player's GUI has no client ticks.
        CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),stack);
    }
    private static boolean folioContains(ServerPlayer p,String line) {
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var book=p.getInventory().getItem(i).get(DataComponents.WRITTEN_BOOK_CONTENT);
            if(book!=null && book.getPages(false).stream().anyMatch(page->page.getString().contains(line)))return true;
        }
        return false;
    }
    private static FurnaceBlockEntity furnace(GameTestHelper h,BlockPos rel,ItemStack input) {
        var at=h.absolutePos(rel);var level=h.getLevel();
        level.setBlockAndUpdate(at,Blocks.FURNACE.defaultBlockState());
        var furnace=(FurnaceBlockEntity)level.getBlockEntity(at);
        furnace.setItem(0,input);furnace.setItem(1,new ItemStack(Items.COAL));return furnace;
    }
    private static void collect(GameTestHelper h,ServerPlayer p,AbstractFurnaceBlockEntity f,Item result,int count) {
        var at=f.getBlockPos();p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.25);
        var m=Objects.requireNonNull(f.createMenu(7,p.getInventory(),p));
        p.containerMenu=m;
        h.assertTrue(m.getSlot(2).getItem().is(result)&&m.getSlot(2).getItem().getCount()==count,"wrong actual furnace output: "+m.getSlot(2).getItem());
        int before=p.getInventory().countItem(result);
        m.clicked(2,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(f.getItem(2).isEmpty()&&p.getInventory().countItem(result)==before+count,"actual result-slot collection failed");
        m.removed(p);p.containerMenu=p.inventoryMenu;
    }
    @GameTest(template="test_room",timeoutTicks=265)
    public static void eitherFurnaceCanSignAPileReceiptOnlyWhenThePlayerCollectsIt(GameTestHelper h) {
        var level=h.getLevel();
        var dry=item("coppermine:iron_fines_pile");var washed=item("coppermine:washed_iron_grain_pile");
        var players=new ServerPlayer[2]; var regular=new AbstractFurnaceBlockEntity[2];var blast=new AbstractFurnaceBlockEntity[2];
        for(int i=0;i<2;i++){
            var p=players[i]=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"PileClerk"+i));
            hold(p,11,dry,1);hold(p,12,washed,1);
            hold(p,13,item("coppermine:copper_fines"),1);hold(p,14,item("coppermine:zinc_fines_pile"),1);
            h.assertTrue(has(p,"first_sample")&&has(p,"wheel_trial")&&!has(p,"mill_batch"),"dry piles and loose grades must count while mill credit remains independent");
            var milestone=level.getServer().getAdvancements().get(Copperline.id("assay/mill_batch"));
            h.assertTrue(p.getAdvancements().getOrStartProgress(milestone).getCriterion("held_dry_pile").isDone(),"packed lot failed the weigh-in");
            regular[i]=furnace(h,new BlockPos(2+i,3,2),p.getInventory().removeItem(i==0?11:12,1));
            var pos=h.absolutePos(new BlockPos(2+i,3,4));
            level.setBlockAndUpdate(pos,Blocks.BLAST_FURNACE.defaultBlockState());
            blast[i]=(AbstractFurnaceBlockEntity)level.getBlockEntity(pos);
            blast[i].setItem(0,p.getInventory().removeItem(i==0?12:11,1));blast[i].setItem(1,new ItemStack(Items.COAL));
            hold(p,15,Items.IRON_INGOT,2);
        }
        h.runAtTickTime(115,()->{
            for(int i=0;i<2;i++){
                var p=players[i];
                h.assertTrue(!has(p,"dry_receipt")&&!has(p,"wash_receipt"),"holding a pile or an ingot signed a furnace receipt");
                collect(h,p,blast[i],Items.IRON_INGOT,1);
                h.assertTrue(has(p,"wash_receipt")==(i==0)&&has(p,"dry_receipt")==(i==1),"blast collection signed the wrong grade");
            }
        });
        h.runAtTickTime(220,()->{
            for(int i=0;i<2;i++){
                var p=players[i];collect(h,p,regular[i],Items.IRON_INGOT,1);
                h.assertTrue(has(p,"dry_receipt")&&has(p,"wash_receipt"),"bulk smelting failed to finish both receipts");
            }
            h.succeed();
        });
    }
    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",timeoutTicks=540,batch="ftb_party_signedAssayReceiptsAndFirstWheelPair")
    public static void signedAssayReceiptsAndFirstWheelPair(GameTestHelper h) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var level=h.getLevel();
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"AssayClerk"));
        var mate=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"AssayPorter"));
        CommissionRewardGameTests.login(p);CommissionRewardGameTests.login(mate);
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(p,"Assay-"+p.getUUID().toString().substring(0,8));
        party.join(mate);
        var team=CommissionRewardGameTests.team(p);
        h.assertTrue(team==CommissionRewardGameTests.team(mate),"players do not share the assay commission");
        Journal.issue(p);
        var wheel=new CommissionRewardGameTests.Supply("assay.wheel_commission","assay_crushing_wheels",item("create:crushing_wheel"),2);
        var prop=new CommissionRewardGameTests.Supply("assay.dry_receipt","assay_fan_propeller",item("create:propeller"),1);
        var bucket=new CommissionRewardGameTests.Supply("assay.dry_receipt","assay_water_bucket",Items.BUCKET,1);
        var hopper=new CommissionRewardGameTests.Supply("assay.dispatch","assay_receiving_hopper",Items.HOPPER,1);
        var fine=item("coppermine:iron_fines");var grain=item("coppermine:washed_iron_grain");
        var chapter=CommissionRewardGameTests.quest("assay.wheel_commission").getChapter();
        hold(p,11,Items.IRON_INGOT,1);hold(p,12,Items.IRON_NUGGET,2);
        CommissionRewardGameTests.claim(p,wheel.reward());CommissionRewardGameTests.claim(p,prop.reward());
        h.assertTrue(!has(p,"first_sample")&&!has(p,"dry_receipt")&&!has(p,"mill_batch")&&!has(p,"wash_receipt")
                &&!folioContains(p,"I collected the dry assay")&&p.getInventory().countItem(wheel.item())==0
                &&p.getInventory().countItem(prop.item())==0,"unrelated metal unlocked a receipt, journal page or supply");
        hold(p,13,fine,8);hold(p,14,fine,1);
        var batch=Objects.requireNonNull(level.getServer().getAdvancements().get(Copperline.id("assay/mill_batch")));
        var progress=p.getAdvancements().getOrStartProgress(batch);
        h.assertTrue(has(p,"first_sample"),"holding iron fines did not award first_sample");
        h.assertTrue(!Objects.requireNonNull(progress.getCriterion("held_nine_together")).isDone(),"split stacks of eight and one satisfied the nine-in-one requirement");
        h.assertTrue(folioContains(p,"I have handled the iron fines"),"first_sample was earned but the existing signed folio did not gain its page");
        p.getInventory().removeItemNoUpdate(14);hold(p,13,fine,9);
        h.assertTrue(progress.getCriterion("held_nine_together").isDone()&&!has(p,"mill_batch"),"a weighed lot without a working mill earned the commission");
        // Only the existing external Create credit is seeded. The separate connected fixture places and operates the actual mill.
        var mill=Objects.requireNonNull(level.getServer().getAdvancements().get(ResourceLocation.parse("create:millstone")));
        p.getAdvancements().award(mill,"0");
        CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),p.getInventory().getItem(13));
        h.assertTrue(has(p,"mill_batch")&&folioContains(p,"My mill has run"),"existing Create credit and measured batch failed to update the folio");
        var plain=furnace(h,new BlockPos(2,3,2),new ItemStack(Items.RAW_IRON));
        var dry=furnace(h,new BlockPos(3,3,2),p.getInventory().removeItem(13,1));
        // Passing real items into a real furnace is sufficient to test receipts. Powered washer outputs are tested in OreAssayMachineGameTests.
        hold(p,15,grain,1);
        var wash=Objects.requireNonNull(level.getServer().getAdvancements().get(Copperline.id("assay/wash_receipt")));
        h.assertTrue(!p.getAdvancements().getOrStartProgress(wash).getCriterion("handled_two_grains").isDone(),"one washed grain counted as two");
        hold(p,15,grain,2);
        var wet=furnace(h,new BlockPos(4,3,2),p.getInventory().removeItem(15,2));
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.runAtTickTime(35,()->{
            h.assertTrue(!has(p,"wash_receipt")&&!has(p,"dry_receipt")&&!team.isCompleted(chapter),"the mill alone closed a furnace receipt or the chapter");
            CommissionRewardGameTests.claimOnce(h,p,wheel);CommissionRewardGameTests.claim(mate,wheel.reward());
            h.assertTrue(team.isRewardClaimed(mate.getUUID(),wheel.reward())&&mate.getInventory().countItem(wheel.item())==0,
                    "second teammate duplicated first wheel pair");
            CommissionRewardGameTests.claim(p,bucket.reward());
            h.assertTrue(p.getInventory().countItem(Items.BUCKET)==0,"dry assay supplies awarded without smelting");
        });
        h.runAtTickTime(230,()->{
            collect(h,p,plain,Items.IRON_INGOT,1);
            h.assertTrue(!has(p,"dry_receipt")&&!has(p,"wash_receipt"),"collecting an unrelated recipe signed an assay receipt");
            collect(h,p,dry,Items.IRON_NUGGET,1);
            h.assertTrue(has(p,"dry_receipt")&&!has(p,"wash_receipt")&&folioContains(p,"I collected the dry assay")
                    &&!folioContains(p,"I handled two clean iron grains"),"dry recipe failed to update the original folio independently");
        });
        h.runAtTickTime(270,()->{
            CommissionRewardGameTests.claimOnce(h,p,prop);CommissionRewardGameTests.claimOnce(h,p,bucket);
            h.assertTrue(!team.isCompleted(chapter),"unfinished wet and crushing trials closed the chapter");
        });
        h.runAtTickTime(430,()->{
            collect(h,p,wet,Items.IRON_NUGGET,2);
            h.assertTrue(has(p,"wash_receipt")&&folioContains(p,"I handled two clean iron grains"),"wet recipe and two grains failed to sign the native folio");
            h.assertTrue(!has(p,"wheel_trial"),"iron grades by themselves logged copper and zinc");
            hold(p,16,item("coppermine:copper_fines"),1);
            h.assertTrue(!has(p,"wheel_trial"),"wheel trial accepted missing zinc");
            hold(p,17,item("coppermine:zinc_fines"),1);
            h.assertTrue(has(p,"wheel_trial")&&folioContains(p,"I held iron, copper and zinc fines together"),"holding all three outputs failed to record the wheel trial");
        });
        h.runAtTickTime(466,()->{
            h.assertTrue(team.isCompleted(CommissionRewardGameTests.quest("assay.wash_receipt"))
                    &&team.isCompleted(CommissionRewardGameTests.quest("assay.wheel_trial"))
                    &&team.isCompleted(chapter)&&!team.isCompleted(CommissionRewardGameTests.quest("assay.dispatch")),
                    "finishing both assay branches should close the chapter before optional freight");
            CommissionRewardGameTests.claim(p,hopper.reward());
            h.assertTrue(!team.isRewardClaimed(p.getUUID(),hopper.reward())&&p.getInventory().countItem(Items.HOPPER)==0,
                    "the completed laboratory chapter paid a freight reward before the shipment");
            // AssayFreightGameTests covers a real accepted shipment. Start this FTB check at the same persisted event.
            Copperline.record(p,Copperline.ASSAY_DELIVERED);
            h.assertTrue(has(p,"sample_delivered")&&folioContains(p,"A single freight receipt covers"),"delivery event did not reach the personal folio");
        });
        h.runAtTickTime(510,()->{
            h.assertTrue(team.isCompleted(CommissionRewardGameTests.quest("assay.dispatch"))&&team.isCompleted(chapter),
                    "the recorded delivery did not complete the optional dispatch card");
            CommissionRewardGameTests.claimOnce(h,p,hopper);
            CommissionRewardGameTests.claim(mate,hopper.reward());
            h.assertTrue(team.isRewardClaimed(mate.getUUID(),hopper.reward())&&p.getInventory().countItem(Items.HOPPER)==1
                    &&mate.getInventory().countItem(Items.HOPPER)==0,"one team received more than one receiving hopper");
            h.succeed();
        });
    }
}
