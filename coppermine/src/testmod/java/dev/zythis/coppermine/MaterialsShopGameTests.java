package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.Date;
import java.util.UUID;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

import static dev.zythis.coppermine.CommissionRewardGameTests.*;

/** Discovery is personal and permanent; the shop still charges actual XP and respects real inventory room. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MaterialsShopGameTests {
    private static ServerPlayer actor(GameTestHelper h,String name){
        return CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
    }
    private static ItemStack item(String id){return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));}
    static MiningShop.Offer offer(String id){
        return MiningShop.STOCK.stream().filter(o->o.shelf()==MiningShop.Shelf.MATERIALS
            &&o.itemId().equals(ResourceLocation.parse(id))).findFirst().orElseThrow();
    }
    private static void acquire(ServerPlayer player,String id){
        var stack=item(id);player.getInventory().setItem(9,stack);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player,player.getInventory(),stack);
    }
    private static ItemStack belt(){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));return belt;
    }
    private static CountedTableDrawer stock(ServerPlayer player,ItemStack belt){
        return BeltContent.storage(BeltContent.read(belt),player.registryAccess());
    }
    private static void seed(ServerPlayer player,ItemStack belt,ItemStack supply){
        var data=BeltContent.read(belt);var stock=BeltContent.storage(data,player.registryAccess());var rest=supply.copy();
        while(!rest.isEmpty())if(!BeltContent.insert(stock,rest.split(Math.min(rest.getCount(),rest.getMaxStackSize()))).isEmpty())
            throw new IllegalStateException("Material fixture exceeds belt capacity");
        BeltContent.saveStorage(belt,data,stock,player.registryAccess());
    }
    private static void fill(ServerPlayer player,ItemStack belt){
        for(int n=0;n<stock(player,belt).size();n++){
            var stone=new ItemStack(Items.COBBLESTONE);stone.set(DataComponents.CUSTOM_NAME,Component.literal("Occupied "+n));seed(player,belt,stone);
        }
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void everyNewMaterialStartsLockedExceptEmeraldAndDirectCommandsCannotBypassIt(GameTestHelper h) throws Exception {
        var player=actor(h,"MaterialBuyer");player.giveExperiencePoints(5000);
        var command=player.server.getCommands().getDispatcher();var source=player.createCommandSourceStack().withPermission(0);
        h.assertTrue(command.execute("coppermine shop materials",source)==1,"materials chat shelf is unavailable");
        int forms=0;
        for(var offer:MiningShop.STOCK)if(offer.shelf()==MiningShop.Shelf.MATERIALS){
            forms++;h.assertTrue(offer.item()!=Items.AIR&&offer.count()==1,"missing material or unexpected parcel size");
            if(offer.item()==Items.EMERALD)continue;
            long before=MiningShop.points(player);
            h.assertTrue(!offer.unlocked(player)&&command.execute("coppermine shop buy "+offer.id()+" stack",source)==0
                &&MiningShop.points(player)==before&&player.getInventory().countItem(offer.item())==0,
                "locked material spent XP or bypassed first acquisition: "+offer.id());
        }
        var emerald=offer("minecraft:emerald");long before=MiningShop.points(player);
        h.assertTrue(forms==22&&emerald.unlock().isEmpty()&&command.execute("coppermine shop buy "+emerald.id(),source)==1
            &&MiningShop.points(player)==before-emerald.cost()&&player.getInventory().countItem(Items.EMERALD)==1,
            "emerald was gated or charged incorrectly");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void exactNativeIngotAndSheetDiscoveriesPersistAfterConsumptionAndSavedReload(GameTestHelper h){
        var player=actor(h,"MetalHistory");var ingot=offer("coppermine:bronze_ingot");var sheet=offer("coppermine:bronze_sheet");
        acquire(player,"coppermine:bronze_ingot");
        h.assertTrue(ingot.unlocked(player)&&!sheet.unlocked(player)&&Copperline.has(player,MiningShop.stockFact(ingot)),
            "native ingot criterion failed, unlocked its sheet, or missed quest-book stock");
        player.getInventory().clearContent();player.getAdvancements().save();
        var saved=player.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var restored=CopperlineGameTests.actor(h.getLevel(),player.getGameProfile());restored.load(saved);
        restored.getAdvancements().reload(player.server.getAdvancements());
        h.assertTrue(ingot.unlocked(restored)&&!sheet.unlocked(restored)&&restored.getInventory().isEmpty(),
            "consumption or saved reload lost discovery or inferred a sheet");
        acquire(restored,"coppermine:bronze_sheet");restored.getInventory().clearContent();
        h.assertTrue(!sheet.unlocked(restored),"holding a sheet was enough without any pressing");
        Copperline.record(restored,WorksCredit.PRESSING);MiningShop.restock(restored);
        h.assertTrue(sheet.unlocked(restored)&&Copperline.has(restored,MiningShop.stockFact(sheet)),"native sheet acquisition did not persist");
        var independent=actor(h,"SheetFirst");acquire(independent,"coppermine:steel_sheet");Copperline.record(independent,WorksCredit.PRESSING);
        h.assertTrue(offer("coppermine:steel_sheet").unlocked(independent)&&!offer("coppermine:steel_ingot").unlocked(independent),
            "getting a sheet implicitly unlocked its ingot");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void anActualFtbRewardIntoCuriosBeltUnlocksWithoutAnyVanillaMaterialSlot(GameTestHelper h){
        var player=actor(h,"BeltDiscovery");login(player);var belt=belt();
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        var supply=STOCK.get(1);team(player).setCompleted(supply.reward().getQuest().id,new Date());
        h.assertTrue(!offer("minecraft:copper_ingot").unlocked(player),"fixture started with copper discovery");
        claim(player,supply.reward());claim(player,supply.reward());
        h.assertTrue(stock(player,belt).typeCount(Items.COPPER_INGOT)==1&&player.getInventory().countItem(Items.COPPER_INGOT)==0
            &&offer("minecraft:copper_ingot").unlocked(player)&&!offer("create:copper_sheet").unlocked(player)
            &&Copperline.has(player,MiningShop.stockFact(offer("minecraft:copper_ingot"))),
            "FTB belt reward missed discovery, duplicated payment, or granted a sheet");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void refusedAndPartialBeltDeliveriesOnlyWitnessActuallyOwnedStock(GameTestHelper h){
        var refused=actor(h,"RefusedMetal");var full=belt();refused.setItemInHand(InteractionHand.OFF_HAND,full);fill(refused,full);
        for(int i=0;i<refused.getInventory().items.size();i++)refused.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        var reward=item("coppermine:bronze_ingot");var before=full.copy();
        h.assertTrue(ItemStack.matches(reward,RewardDelivery.offerToBelt(refused,reward))
            &&!RewardDelivery.giveToBackpack(refused,reward)&&!offer("coppermine:bronze_ingot").unlocked(refused)
            &&ItemStack.matches(before,full),"refused reward changed storage or granted acquisition");
        var partial=actor(h,"PartialMetal");var belt=belt();partial.setItemInHand(InteractionHand.OFF_HAND,belt);
        int capacity=stock(partial,belt).capacity(reward);seed(partial,belt,reward.copyWithCount(capacity-1));
        var left=RewardDelivery.offerToBelt(partial,reward.copyWithCount(2));
        h.assertTrue(left.getCount()==1&&stock(partial,belt).exactCount(reward)==capacity
            &&offer("coppermine:bronze_ingot").unlocked(partial)&&partial.getInventory().countItem(reward.getItem())==0,
            "partial belt acceptance lost units or missed the real acquisition");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void reconciliationUsesLiveHandsCursorAndBeltWithoutOpeningNestedOrForeignCopies(GameTestHelper h){
        var player=actor(h,"LegacyMetal");var carried=belt();seed(player,carried,item("coppermine:steel_ingot"));
        player.getInventory().setItem(9,carried);ShopDiscovery.reconcile(player);
        h.assertTrue(!offer("coppermine:steel_ingot").unlocked(player)&&ShopDiscovery.observeBelt(player,carried.copy())==0,
            "backpack carrier or preview copy was treated as an equipped supply inventory");
        player.getInventory().setItem(9,ItemStack.EMPTY);player.setItemInHand(InteractionHand.OFF_HAND,carried);
        var before=carried.copy();ShopDiscovery.reconcile(player);
        h.assertTrue(offer("coppermine:steel_ingot").unlocked(player)&&ItemStack.matches(before,carried),"legacy worn stock was consumed or missed");
        Copperline.record(player,WorksCredit.PRESSING);player.containerMenu.setCarried(item("coppermine:rose_gold_sheet"));ShopDiscovery.reconcile(player);
        h.assertTrue(offer("coppermine:rose_gold_sheet").unlocked(player)&&!offer("coppermine:rose_gold_ingot").unlocked(player),
            "real cursor stock failed exact-form acquisition");
        var other=actor(h,"ForeignMetal");
        h.assertTrue(ShopDiscovery.observeBelt(other,carried)==0&&!offer("coppermine:steel_ingot").unlocked(other),"foreign belt granted discovery");
        other.setGameMode(GameType.SPECTATOR);
        h.assertTrue(!ShopDiscovery.observe(other,item("minecraft:diamond")),"spectator earned discovery from the service");
        var fake=FakePlayerFactory.getMinecraft(h.getLevel());
        h.assertTrue(!ShopDiscovery.observe(fake,item("minecraft:diamond")),"automation earned player discovery from the service");h.succeed();
    }

    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",timeoutTicks=120,batch="ftb_party_sharingQuestBookProgressDoesNotGrantAnotherPlayersMaterialPurchase")
    public static void sharingQuestBookProgressDoesNotGrantAnotherPlayersMaterialPurchase(GameTestHelper h) throws Exception {
        var first=actor(h,"FirstMetal");var second=actor(h,"SecondMetal");login(first);login(second);
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(first,"Metal-"+first.getUUID().toString().substring(0,8));party.join(second);
        var brass=offer("create:brass_ingot");var card=quest("supply_shelf.offer."+brass.id());
        var shared=team(first);
        h.assertTrue(shared==team(second)&&!card.isVisible(shared),"fresh party could already see locked brass");
        acquire(first,"create:brass_ingot");MiningShop.restock(first);second.giveExperiencePoints(200);
        long before=MiningShop.points(second);
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(first));
        h.startSequence().thenWaitUntil(()->h.assertTrue(shared.isCompleted(card),"waiting for party brass card"))
        .thenExecute(()->{
            h.assertTrue(card.isVisible(team(second))&&brass.unlocked(first)&&!brass.unlocked(second)
                &&!Copperline.has(second,MiningShop.stockFact(brass))&&MiningShop.buy(second,brass)==0
                &&MiningShop.points(second)==before&&second.getInventory().countItem(brass.item())==0,
                "shared book failed to show brass or bypassed personal material acquisition");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void materialPurchasesKeepExactXpChargesCapacityAndPermanentSkillMarks(GameTestHelper h) throws Exception {
        var player=actor(h,"MaterialCosts");acquire(player,"coppermine:bronze_ingot");player.getInventory().clearContent();
        var bronze=offer("coppermine:bronze_ingot");player.giveExperiencePoints(bronze.cost()*2+1);
        Copperline.child(Copperline.data(player),"Mining").putLong("Marks",128);
        long marks=MiningSkill.marks(player);var command=player.server.getCommands().getDispatcher();var source=player.createCommandSourceStack().withPermission(0);
        h.assertTrue(command.execute("coppermine shop buy "+bronze.id()+" 4",source)==2
            &&MiningShop.points(player)==1&&player.getInventory().countItem(bronze.item())==2&&MiningSkill.marks(player)==marks,
            "bulk metal purchase overspent currency, paid the wrong quantity or spent skill marks");
        player.giveExperiencePoints(100);
        for(int i=0;i<player.getInventory().items.size();i++)player.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        long before=MiningShop.points(player);
        h.assertTrue(MiningShop.buy(player,bronze)==0&&MiningShop.points(player)==before,"full inventory paid for an unstowed metal");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void immediateMaintenanceRecordsTheFirstBeltIngotBeforeItIsConsumed(GameTestHelper h){
        var player=OmniToolGameTests.smith(h);var tool=OmniMaintenance.install(OmniToolGameTests.fresh());var belt=belt();
        var data=BeltContent.read(belt);data.putUUID("Tool",OmniTool.id(tool));BeltContent.write(belt,data);
        seed(player,belt,new ItemStack(Items.COPPER_INGOT));
        player.setItemInHand(InteractionHand.MAIN_HAND,tool);player.setItemInHand(InteractionHand.OFF_HAND,belt);
        tool.setDamageValue(tool.getMaxDamage()-1);
        h.assertTrue(!offer("minecraft:copper_ingot").unlocked(player),"fixture already observed the copper ingot");
        h.assertTrue(OmniMaintenance.repairOnce(player)&&stock(player,belt).typeCount(Items.COPPER_INGOT)==0
            &&offer("minecraft:copper_ingot").unlocked(player)&&!offer("create:copper_sheet").unlocked(player)
            &&MiningShop.points(player)==0,"immediate repair lost first acquisition, granted sheet access or awarded currency");h.succeed();
    }
}
