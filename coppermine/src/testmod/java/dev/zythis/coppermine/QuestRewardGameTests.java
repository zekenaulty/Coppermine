package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import static dev.zythis.coppermine.CommissionRewardGameTests.*;

/** Real FTB claims retain their receipts and overflow policy; native parcels retain their atomic retry. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class QuestRewardGameTests {
    private static ServerPlayer actor(GameTestHelper h,String name){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));login(p);
        var at=h.absolutePos(new BlockPos(2,3,2));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);return p;
    }
    private static ItemStack belt(){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));return belt;
    }
    private static ItemStack wear(ServerPlayer p){var belt=belt();p.setItemInHand(InteractionHand.OFF_HAND,belt);return belt;}
    private static CountedTableDrawer stock(ServerPlayer p,ItemStack belt){return BeltContent.storage(BeltContent.read(belt),p.registryAccess());}
    private static void stock(ServerPlayer p,ItemStack belt,ItemStack item){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,p.registryAccess());var remaining=item.copy();
        while(!remaining.isEmpty()){
            var part=remaining.split(Math.min(remaining.getCount(),remaining.getMaxStackSize()));
            if(!BeltContent.insert(drawer,part).isEmpty())throw new IllegalStateException("Reward fixture exceeds belt capacity");
        }
        BeltContent.saveStorage(belt,data,drawer,p.registryAccess());
    }
    private static void complete(GameTestHelper h,ServerPlayer p,Supply supply){
        // Completion is local to this actor's team; never edit the shared published reward or quest definitions.
        team(p).setCompleted(supply.reward().getQuest().id,new Date());
        h.assertTrue(team(p).isCompleted(supply.reward().getQuest())&&team(p).isRewardReadyToClaim(p.getUUID(),supply.reward()),"reward fixture not claimable");
    }
    private static void fullBackpack(ServerPlayer p){
        for(int i=0;i<p.getInventory().items.size();i++)p.getInventory().items.set(i,new ItemStack(Items.DIRT,64));
    }
    private static ItemReward detached(ItemStack sample,int count){
        // Not added to the shared quest file: variant/large-count fixtures still run FTB's actual ItemReward.claim.
        return new ItemReward(UUID.randomUUID().getMostSignificantBits()&Long.MAX_VALUE,quest(BENCH),sample.copyWithCount(1),count);
    }
    private static ItemReward unique(ServerPlayer p,ItemStack sample){
        var reward=detached(sample,1);var tag=new CompoundTag();reward.writeData(tag,p.registryAccess());
        tag.putBoolean("only_one",true);reward.readData(tag,p.registryAccess());return reward;
    }

    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",batch="ftb_party_curiosBeltReceivesEarnedTeamClaimOnceWithoutGatheringGates")
    public static void curiosBeltReceivesEarnedTeamClaimOnceWithoutGatheringGates(GameTestHelper h) throws CommandSyntaxException{
        var p=actor(h,"BeltPay");var mate=actor(h,"BeltMate");var belt=belt();
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(p,"Belt-"+p.getUUID().toString().substring(0,8));party.join(mate);
        CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        var data=BeltContent.read(belt);data.putInt("Magnet",1);data.putBoolean("Pickup",false);data.putInt("FilterMode",1);
        BeltContent.write(belt,data);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        var supply=STOCK.get(1);var reward=supply.reward();
        h.assertTrue(team(p)==team(mate)&&BeltContent.equipped(p)==belt&&!BeltContent.accepts(data,new ItemStack(supply.item()))&&!data.hasUUID("Tool"),"fixture did not share the party or disable gathering gates");
        claim(p,reward);h.assertTrue(stock(p,belt).empty()&&!team(p).isRewardClaimed(p.getUUID(),reward),"unearned claim moved stock");
        complete(h,p,supply);claim(p,reward);claim(p,reward);claim(mate,reward);
        h.assertTrue(stock(p,belt).typeCount(supply.item())==supply.count()&&p.getInventory().countItem(supply.item())==0
                &&mate.getInventory().countItem(supply.item())==0&&team(p).isRewardClaimed(mate.getUUID(),reward),"belt claim duplicated or lost the team receipt");
        var reload=new TeamData(team(p).getTeamId(),ServerQuestFile.INSTANCE);reload.deserializeNBT(team(p).serializeNBT());
        h.assertTrue(reload.isRewardClaimed(p.getUUID(),reward)&&reload.isRewardClaimed(mate.getUUID(),reward),"belt destination lost saved team receipt");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void noEquippedStorageBeltKeepsNativeInventoryDelivery(GameTestHelper h){
        var p=actor(h,"PocketPay");complete(h,p,STOCK.get(1));claim(p,STOCK.get(1).reward());
        h.assertTrue(p.getInventory().countItem(Items.COPPER_INGOT)==1,"no-belt claim missed inventory");
        var carried=belt();p.getInventory().items.set(9,carried);claim(p,STOCK.get(0).reward());
        h.assertTrue(BeltContent.equipped(p).isEmpty()&&stock(p,carried).empty()&&p.getInventory().countItem(Items.BARREL)==1,"carried belt intercepted an unequipped claim");
        p.getInventory().items.set(9,ItemStack.EMPTY);p.getInventory().selected=8;
        p.setItemInHand(InteractionHand.MAIN_HAND,carried);complete(h,p,STOCK.get(6));claim(p,STOCK.get(6).reward());
        h.assertTrue(stock(p,carried).empty()&&p.getInventory().countItem(Items.PAPER)==3,"main-hand belt counted as worn storage");
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(BeltContent.BELT.get()));complete(h,p,STOCK.get(5));claim(p,STOCK.get(5).reward());
        h.assertTrue(p.getInventory().countItem(Items.COPPER_INGOT)==3,"zero-page belt swallowed a reward");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void exactBeltCapacitySplitsRemainderAndFullGroupsFallThrough(GameTestHelper h){
        var p=actor(h,"SplitPay");var belt=wear(p);var copper=new ItemStack(Items.COPPER_INGOT);int capacity=stock(p,belt).capacity(copper);
        stock(p,belt,copper.copyWithCount(capacity-1));complete(h,p,STOCK.get(5));claim(p,STOCK.get(5).reward());claim(p,STOCK.get(5).reward());
        h.assertTrue(stock(p,belt).exactCount(copper)==capacity&&p.getInventory().countItem(Items.COPPER_INGOT)==1,"partial belt capacity did not split exactly once");
        var full=actor(h,"FullBeltPay");var packed=wear(full);int groups=stock(full,packed).size();
        for(int n=0;n<groups;n++){
            var filler=new ItemStack(Items.COBBLESTONE);filler.set(DataComponents.CUSTOM_NAME,Component.literal("Occupied "+n));stock(full,packed,filler);
        }
        complete(h,full,STOCK.get(0));claim(full,STOCK.get(0).reward());
        h.assertTrue(stock(full,packed).typeCount(Items.COBBLESTONE)==groups&&stock(full,packed).typeCount(Items.BARREL)==0
                &&full.getInventory().countItem(Items.BARREL)==1,"full belt lost stock or intercepted the inventory fallback");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void fullBeltAndBackpackKeepFtbDropFallbackAndOneReceipt(GameTestHelper h){
        var p=actor(h,"DropPay");var belt=wear(p);var copper=new ItemStack(Items.COPPER_INGOT);int capacity=stock(p,belt).capacity(copper);
        stock(p,belt,copper.copyWithCount(capacity));fullBackpack(p);complete(h,p,STOCK.get(5));
        claim(p,STOCK.get(5).reward());claim(p,STOCK.get(5).reward());
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3),e->e.getItem().is(Items.COPPER_INGOT));
        h.assertTrue(stock(p,belt).exactCount(copper)==capacity&&p.getInventory().countItem(Items.COPPER_INGOT)==0
                &&drops.stream().mapToInt(e->e.getItem().getCount()).sum()==2&&team(p).isRewardClaimed(p.getUUID(),STOCK.get(5).reward()),
                "full destinations lost or duplicated the original FTB dropped remainder");
        drops.forEach(ItemEntity::discard);h.succeed();
    }

    @GameTest(template="test_room")
    public static void largeComponentRewardsPersistAndOnlyOneMatchesExactBeltItem(GameTestHelper h){
        var p=actor(h,"NamedPay");var belt=wear(p);var named=new ItemStack(Items.COPPER_INGOT);
        named.set(DataComponents.CUSTOM_NAME,Component.literal("Founder's copper"));
        CustomData.update(DataComponents.CUSTOM_DATA,named,t->t.putInt("Commission",7));var original=named.copy();
        h.assertTrue(detached(named,130).claim(p,false)&&detached(new ItemStack(Items.COPPER_INGOT),7).claim(p,false),"native reward refused named stock");
        h.assertTrue(stock(p,belt).exactCount(named)==130&&stock(p,belt).exactCount(new ItemStack(Items.COPPER_INGOT))==7
                &&ItemStack.matches(named,original)&&p.getInventory().countItem(Items.COPPER_INGOT)==0,"large grant lost components, source stack or legal chunk count");
        h.assertTrue(!unique(p,named).claim(p,false),"only-one reward ignored an exact copy in belt storage");
        var different=named.copy();CustomData.update(DataComponents.CUSTOM_DATA,different,t->t.putInt("Commission",8));
        h.assertTrue(unique(p,different).claim(p,false)&&!unique(p,different).claim(p,false),"only-one confused distinct component variants or issued a second copy");
        var round=ItemStack.parse(p.registryAccess(),belt.save(p.registryAccess())).orElseThrow();
        h.assertTrue(stock(p,round).exactCount(named)==130&&stock(p,round).exactCount(different)==1
                &&stock(p,round).exactCount(new ItemStack(Items.COPPER_INGOT))==7,"named reward groups did not survive belt save/load");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void nestedStorageRewardsStayWholeInPlayerInventory(GameTestHelper h){
        var p=actor(h,"ParcelPay");var worn=wear(p);var parcel=new ItemStack(Items.BARREL);
        parcel.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND,3))));
        var spare=belt();var shulker=new ItemStack(Items.SHULKER_BOX);
        for(var gift:List.of(parcel,spare,shulker)){
            h.assertTrue(detached(gift,1).claim(p,false)&&p.getInventory().contains(gift),"nested-storage fallback lost the full reward components");
        }
        h.assertTrue(stock(p,worn).empty(),"quest delivery bypassed nested-container restrictions");h.succeed();
    }

    @GameTest(template="test_room")
    public static void livePortableRecipeSeesRewardStockAndConsumesItOnce(GameTestHelper h){
        var p=actor(h,"BenchPay");var belt=wear(p);BeltWorkshopGameTests.socket(belt);BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),p);
        var table=BeltWorkshop.live(p,belt).table();table.setItem(0,new ItemStack(Items.OAK_PLANKS));table.setItem(3,new ItemStack(Items.OAK_PLANKS));table.setPinned(true);
        table.removeItem(0,1);table.removeItem(3,1);table.setChanged();var menu=new ProjectTableMenu(9,p.getInventory(),table);p.containerMenu=menu;menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().isEmpty(),"empty pinned plan had a result before reward");
        h.assertTrue(detached(new ItemStack(Items.OAK_PLANKS),4).claim(p,false),"FTB refused portable crafting stock");menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(Items.STICK),"open portable recipe did not see received quest materials");menu.clicked(0,0,ClickType.PICKUP,p);
        h.assertTrue(menu.getCarried().is(Items.STICK)&&menu.getCarried().getCount()==4&&stock(p,belt).typeCount(Items.OAK_PLANKS)==2,
                "portable craft duplicated or discarded reward stock");
        var restored=ItemStack.parse(p.registryAccess(),belt.save(p.registryAccess())).orElseThrow();p.setItemInHand(InteractionHand.OFF_HAND,restored);
        h.assertTrue(!menu.stillValid(p)&&BeltWorkshop.live(p,restored).table().countItem(Items.OAK_PLANKS)==2,"portable reward/craft stock failed save/reopen");h.succeed();
    }

    @GameTest(template="test_room")
    public static void nativeParcelRefusesPartialBeltPaymentThenRetriesAtomically(GameTestHelper h){
        var p=actor(h,"AtomicPay");var belt=wear(p);var gift=new ItemStack(Items.COPPER_INGOT,3);int capacity=stock(p,belt).capacity(gift);
        stock(p,belt,gift.copyWithCount(capacity-1));fullBackpack(p);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var before=belt.copy();var source=gift.copy();
        h.assertTrue(!RewardDelivery.giveToBackpack(p,gift)&&ItemStack.matches(belt,before)&&ItemStack.matches(gift,source)
                &&p.getInventory().countItem(Items.COPPER_INGOT)==0&&p.getMainHandItem().isEmpty(),"deferred native parcel partially paid or filled the active hand");
        p.getInventory().items.set(9,ItemStack.EMPTY);
        h.assertTrue(RewardDelivery.giveToBackpack(p,gift)&&stock(p,belt).exactCount(gift)==capacity
                &&p.getInventory().countItem(Items.COPPER_INGOT)==2&&p.getMainHandItem().isEmpty()&&ItemStack.matches(gift,source),
                "native retry did not pay exactly one complete parcel across belt and backpack");h.succeed();
    }

    @GameTest(template="test_room")
    public static void villageInspectionDefersFullDestinationsThenPaysBeltAndLedgerOnce(GameTestHelper h){
        var level=h.getLevel();var p=actor(h,"VillageBeltPay");var belt=wear(p);var reward=VillageBlueprint.WALK.reward.get();int capacity=stock(p,belt).capacity(reward);
        stock(p,belt,reward.copyWithCount(capacity));var anchor=h.absolutePos(new BlockPos(6,3,2));p.setPos(anchor.getX()+.5,anchor.getY(),anchor.getZ()+.5);p.setYRot(90);
        level.setBlock(anchor.offset(1,0,-1),Blocks.BELL.defaultBlockState(),3);var resident=EntityType.VILLAGER.create(level);
        h.assertTrue(resident!=null,"villager fixture missing");resident.setNoAi(true);resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.MASON));
        resident.moveTo(anchor.getX()+2.5,anchor.getY(),anchor.getZ()+.5,0,0);level.addFreshEntity(resident);
        h.runAfterDelay(3,()->{
            p.setShiftKeyDown(true);NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p,InteractionHand.MAIN_HAND,resident));
            var commands=level.getServer().getCommands();commands.performPrefixedCommand(p.createCommandSourceStack(),"coppermine village walk");var plan=VillageBlueprint.WALK;
            for(var cell:plan.cells(anchor,Direction.WEST)){
                var block=switch(cell.symbol()){case 'F'->Blocks.STONE_BRICKS;case 'P'->Blocks.OAK_FENCE;case 'L'->Blocks.LANTERN;default->Blocks.AIR;};
                level.setBlock(cell.pos(),block.defaultBlockState(),3);
            }
            fullBackpack(p);commands.performPrefixedCommand(p.createCommandSourceStack(),"coppermine village inspect");
            h.assertTrue(p.totalExperience==0&&MiningSkill.marks(p)==0&&!Copperline.has(p,"village/walk")&&stock(p,belt).exactCount(reward)==capacity,
                    "full destinations partially claimed a village commission");
            var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,p.registryAccess());h.assertTrue(drawer.withdraw(0,1,false).getCount()==1,"failed to free reward space");
            BeltContent.saveStorage(belt,data,drawer,p.registryAccess());commands.performPrefixedCommand(p.createCommandSourceStack(),"coppermine village inspect");
            commands.performPrefixedCommand(p.createCommandSourceStack(),"coppermine village inspect");var ledger=Copperline.data(p).getCompound("VillageCommissions");
            var settlement=resident.getPersistentData().getString("CopperlineSettlement");
            h.assertTrue(stock(p,belt).exactCount(reward)==capacity&&p.getInventory().countItem(reward.getItem())==0&&p.totalExperience==plan.xp&&MiningSkill.marks(p)==plan.marks
                    &&ledger.getCompound("Reputation").getInt(settlement)==plan.reputation&&ledger.getCompound("Trust").getInt(resident.getUUID().toString())==plan.trust
                    &&Copperline.has(p,"village/walk"),"belt delivery did not pay one complete native commission and record its receipt");resident.discard();h.succeed();
        });
    }
}
