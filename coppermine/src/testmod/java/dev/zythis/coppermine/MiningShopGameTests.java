package dev.zythis.coppermine;

import java.util.UUID;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public class MiningShopGameTests {
    @GameTest(template="test_room")
    public static void supplyShelfChargesCurrentBarAndChecksWitness(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"ShelfBuyer"));
        var source=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();
        h.assertTrue(cmd.execute("coppermine shop",source)==1,"shelf missing for ordinary players");
        p.giveExperiencePoints(19);
        p.onEnchantmentPerformed(new ItemStack(Items.BOOK),2);
        h.assertTrue(p.totalExperience>=12 && MiningShop.points(p)<4,"fixture needs historical XP after enchanting");
        var progress=p.experienceProgress;
        h.assertTrue(cmd.execute("coppermine shop buy supper",source)==0 && p.experienceProgress==progress
                && p.getInventory().countItem(Items.BREAD)==0,"shelf spent historical XP");
        p.setExperienceLevels(2);p.setExperiencePoints(1);
        h.assertTrue(MiningShop.points(p)==17 && cmd.execute("coppermine shop buy andesite",source)==1
                && MiningShop.points(p)==5 && p.getInventory().countItem(Items.ANDESITE)==4,"level-crossing payment");
        // Both sides of each vanilla XP curve change.
        for(int[] sample:new int[][]{{16,352},{17,394},{31,1507},{32,1628}}){
            p.setExperienceLevels(sample[0]);p.setExperiencePoints(2);
            h.assertTrue(MiningShop.points(p)==sample[1]+2 && cmd.execute("coppermine shop buy torches",source)==1
                    && MiningShop.points(p)==sample[1]-4,"wrong XP rate at level "+sample[0]);
        }
        long before=MiningShop.points(p);
        h.assertTrue(cmd.execute("coppermine shop buy drill",source)==0 && MiningShop.points(p)==before,"bypassed mill witness");
        Copperline.record(p,RefinerCommission.MILL);
        before=MiningShop.points(p); // filing this drawing also pays its one-time 12 XP
        h.assertTrue(cmd.execute("coppermine shop buy drill",source)==1 && MiningShop.points(p)==before-48
                && p.getInventory().countItem(AllBlocks.MECHANICAL_DRILL.asItem())==1,"witnessed drill sale");
        for(int i=0;i<p.getInventory().items.size();i++)p.getInventory().items.set(i,new ItemStack(Items.STONE,64));
        h.assertTrue(cmd.execute("coppermine shop buy torches",source)==0 && MiningShop.points(p)==before-48
                && p.getInventory().countItem(Items.TORCH)==0,"charged for a parcel without room");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void bulkSinksKineticPartsWheelsAndMasteredMachinesObeyGates(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"SinkBuyer"));
        var src=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();

        // Shelf navigation tabs work for ordinary players.
        for(String tab:java.util.stream.Stream.concat(java.util.Arrays.stream(MiningShop.Shelf.values())
                .map(MiningShop.Shelf::commandName),java.util.stream.Stream.of("all")).toList()){
            h.assertTrue(cmd.execute("coppermine shop "+tab,src)==1,"shop tab failed: "+tab);
        }

        p.giveExperiencePoints(1200);
        long start=MiningShop.points(p);
        // Cobble is immediately available at 16 for 24 XP (1.5 XP / cobble).
        h.assertTrue(cmd.execute("coppermine shop buy cobble",src)==1
            &&p.getInventory().countItem(Items.COBBLESTONE)==16
            &&MiningShop.points(p)==start-24,"immediate cobble sink failed");

        // Gated rock, kinetics, wheels and compact machines refuse before their ranks or witnesses.
        for(String locked:new String[]{"deepslate","shaft","cogwheel","large_cogwheel","casing",
                "water_wheel","large_water_wheel","crushing_wheels","kiln","quarry_refinery"}){
            long bal=MiningShop.points(p);
            h.assertTrue(cmd.execute("coppermine shop buy "+locked,src)==0&&MiningShop.points(p)==bal,
                "locked shop offer bypassed gate: "+locked);
        }

        // Unlock Mining 3 (128 marks) and Building 3 (128 marks) for deepslate and kinetic parts.
        Copperline.child(Copperline.data(p),"Mining").putLong("Marks",128);
        Copperline.child(Copperline.data(p),"Building").putLong("Marks",128);
        h.assertTrue(!offer("casing").unlocked(p),"a building rank alone revealed an industrial casing");
        discover(p,"casing");
        long beforeParts=MiningShop.points(p);
        h.assertTrue(cmd.execute("coppermine shop buy deepslate",src)==1
            &&cmd.execute("coppermine shop buy shaft",src)==1
            &&cmd.execute("coppermine shop buy cogwheel",src)==1
            &&cmd.execute("coppermine shop buy large_cogwheel",src)==1
            &&cmd.execute("coppermine shop buy casing",src)==1,"unlocked kinetic/rock sinks failed");
        h.assertTrue(MiningShop.points(p)==beforeParts-(16+12+12+16+18)
            &&p.getInventory().countItem(Items.COBBLED_DEEPSLATE)==8
            &&p.getInventory().countItem(AllBlocks.SHAFT.asItem())>=8
            &&p.getInventory().countItem(AllBlocks.COGWHEEL.asItem())>=4
            &&p.getInventory().countItem(AllBlocks.LARGE_COGWHEEL.asItem())>=4
            &&p.getInventory().countItem(AllBlocks.ANDESITE_CASING.asItem())>=2,"kinetic/rock sink counts or XP wrong");

        // Unlock wheel trials and compact machine fabrications and verify high-tier purchases.
        Copperline.record(p,"hydraulics/first_turn");
        Copperline.record(p,RefinerCommission.ROLLS);
        Copperline.record(p,"integration/made_kiln");
        Copperline.record(p,"quarry/made_refinery");
        h.assertTrue(!offer("crushing_wheels").unlocked(p),"a public demonstration alone unlocked wheel sets");
        discover(p,"crushing_wheels");
        long beforeMachines=MiningShop.points(p);
        h.assertTrue(cmd.execute("coppermine shop buy water_wheel",src)==1
            &&cmd.execute("coppermine shop buy large_water_wheel",src)==1
            &&cmd.execute("coppermine shop buy crushing_wheels",src)==1
            &&cmd.execute("coppermine shop buy kiln",src)==1
            &&cmd.execute("coppermine shop buy quarry_refinery",src)==1,"mastered wheels or machines purchase failed");
        h.assertTrue(MiningShop.points(p)==beforeMachines-(20+32+160+128+256)
            &&p.getInventory().countItem(AllBlocks.WATER_WHEEL.asItem())==1
            &&p.getInventory().countItem(AllBlocks.LARGE_WATER_WHEEL.asItem())==1
            &&p.getInventory().countItem(AllBlocks.CRUSHING_WHEEL.asItem())==2
            &&p.getInventory().countItem(IntegrationContent.KILN_ITEM.get())==1
            &&p.getInventory().countItem(RefinerContent.QUARRY_REFINERY.get().asItem())==1,"purchased wheel/machine counts or XP wrong");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void theQuestBookShelfStocksAParcelOnceItUnlocks(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"ShelfWatcher"));
        for(var o:MiningShop.STOCK)if(!o.unlock().isEmpty())
            h.assertTrue(h.getLevel().getServer().getAdvancements().get(Copperline.id(MiningShop.stockFact(o)))!=null,"no stock advancement for "+o.id());
        h.assertTrue(MiningShop.restock(p)==0&&!Copperline.has(p,"shop/offer/deepslate"),"a new player saw locked parcels");
        Copperline.child(Copperline.data(p),"Mining").putLong("Marks",128);
        h.assertTrue(MiningShop.restock(p)>=1&&Copperline.has(p,"shop/offer/deepslate"),"Mining 3 did not stock deepslate");
        h.assertTrue(!Copperline.has(p,"shop/offer/obsidian"),"obsidian stocked before Mining 6");
        h.assertTrue(MiningShop.restock(p)==0,"restocking twice should announce nothing new");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void buyingFourStopsWhenTheXpRunsOut(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"BulkBuyer"));
        var src=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();
        p.giveExperiencePoints(24*4+10);
        long start=MiningShop.points(p);
        h.assertTrue(cmd.execute("coppermine shop buy cobble 4",src)==4&&MiningShop.points(p)==start-96
                &&p.getInventory().countItem(Items.COBBLESTONE)==64,"four cobble parcels");
        h.assertTrue(cmd.execute("coppermine shop buy torches 4",src)==1&&MiningShop.points(p)==start-102,"should stop after the one it could pay for");
        h.assertTrue(cmd.execute("coppermine shop buy torches 4",src)==0,"nothing left to pay with");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void buyingAStackBuysWhatTheXpAllows(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"StackBuyer"));
        var src=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();
        var cobble=MiningShop.STOCK.stream().filter(o->o.id().equals("cobble")).findFirst().orElseThrow();
        h.assertTrue(MiningShop.parcelsPerStack(cobble)==4,"a stack of cobble is four parcels of sixteen");
        p.giveExperiencePoints(200);
        long start=MiningShop.points(p);
        h.assertTrue(cmd.execute("coppermine shop buy cobble stack",src)==4&&p.getInventory().countItem(Items.COBBLESTONE)==64
                &&MiningShop.points(p)==start-96,"a full stack of cobble");
        p.setExperienceLevels(0);p.setExperiencePoints(0);p.giveExperiencePoints(50);
        h.assertTrue(cmd.execute("coppermine shop buy cobble stack",src)==2&&p.getInventory().countItem(Items.COBBLESTONE)==96
                &&MiningShop.points(p)==2,"short of a stack, it should buy the two parcels it can afford");
        h.succeed();
    }

    private static MiningShop.Offer offer(String id){
        return MiningShop.STOCK.stream().filter(o->o.id().equals(id)).findFirst().orElseThrow();
    }
    private static void discover(ServerPlayer p,String id){
        var item = new ItemStack(offer(id).item());
        p.getInventory().setItem(9,item);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),item);
        p.getInventory().setItem(9,ItemStack.EMPTY);
    }

    private static ServerPlayer buyer(GameTestHelper h,String name){
        return CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
    }
    private static void balance(ServerPlayer player,int points){
        player.setExperienceLevels(0);player.setExperiencePoints(0);player.giveExperiencePoints(points);
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void nativeXpGrantsStayExactWithoutRoundingEnchantingFractions(GameTestHelper h){
        var p=buyer(h,"WalletPrecision");
        for(int grant:new int[]{1024,3584,4096,5000,12000}){
            balance(p,grant);
            h.assertTrue(MiningShop.points(p)==grant,"native XP float roundoff lost a spendable point from "+grant);
            h.assertTrue(MiningShop.spendPoints(p,384,0)&&MiningShop.points(p)==grant-384,
                "native grant did not retain its exact whole-point balance after a debit: "+grant);
            h.assertTrue(MiningShop.spendPoints(p,grant-384,0)&&MiningShop.points(p)==0,
                "spending the rest of a native grant left a phantom point or refused payment: "+grant);
        }
        p.setExperienceLevels(15);p.experienceProgress=.5f;
        p.onEnchantmentPerformed(new ItemStack(Items.BOOK),3);
        h.assertTrue(p.experienceLevel==12&&MiningShop.points(p)==231,"enchanting must retain its half-point bar fraction");
        h.assertTrue(MiningShop.spendPoints(p,40,0)&&MiningShop.points(p)==191
            &&Math.abs((double)p.experienceProgress*p.getXpNeededForNextLevel()-4.5)<0.0001,
            "whole-point purchase rounded away enchanting's genuine fractional remainder");
        p.setExperienceLevels(1_000_000);p.experienceProgress=.625f;
        long level=p.experienceLevel,base=(9*level*level-325*level+4440)/2;
        double inBar=(double)p.experienceProgress*p.getXpNeededForNextLevel();
        h.assertTrue(inBar-Math.floor(inBar)==.25&&MiningShop.points(p)==base+(long)inBar,
            "XP tolerance grew with level and rounded a genuine quarter point");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void recoverySuppliesAreImmediatelyBuyableWithoutDiscoveriesOrSkillMarks(GameTestHelper h) throws Exception {
        var p=buyer(h,"RecoveryBuyer");
        var command=p.server.getCommands().getDispatcher();var source=p.createCommandSourceStack().withPermission(0);
        record Supply(String id,Item item,int cost){}
        var recovery=List.of(new Supply("oak_sapling",Items.OAK_SAPLING,4),new Supply("wheat_seeds",Items.WHEAT_SEEDS,2),
            new Supply("dirt",Items.DIRT,2),new Supply("water_bucket",Items.WATER_BUCKET,32));
        for(var supply:recovery){
            var offer=offer(supply.id());
            h.assertTrue(offer.unlock().isEmpty()&&offer.unlocked(p)&&offer.count()==1&&offer.cost()==supply.cost(),
                "recovery supply needs a discovery or has the wrong parcel: "+supply.id());
            h.assertTrue(command.execute("coppermine shop buy "+supply.id(),source)==0&&p.getInventory().countItem(supply.item())==0,
                "recovery supply was free: "+supply.id());
        }
        h.assertTrue(MiningShop.STOCK.stream().noneMatch(o->o.item()==Items.LAVA_BUCKET),"the shelf bypassed the first crucible lava lesson");
        p.giveExperiencePoints(40);
        long mining=MiningSkill.marks(p),harvest=HarvestSkill.marks(p),building=BuilderSkill.marks(p);
        for(var supply:recovery){
            long before=MiningShop.points(p);
            h.assertTrue(command.execute("coppermine shop buy "+supply.id(),source)==1
                &&MiningShop.points(p)==before-supply.cost()&&p.getInventory().countItem(supply.item())==1,
                "recovery purchase quantity or charge: "+supply.id());
        }
        h.assertTrue(MiningShop.points(p)==0&&MiningSkill.marks(p)==mining&&HarvestSkill.marks(p)==harvest&&BuilderSkill.marks(p)==building,
            "recovery purchases spent permanent skill marks or failed exact XP payment");
        h.assertTrue(MiningShop.parcelsPerStack(offer("water_bucket"))==1,"an unstackable water bucket requested multiple parcels");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void exactTwoItemParcelsAndWaterBucketsStopAtRealInventoryCapacity(GameTestHelper h){
        var p=buyer(h,"ParcelRoom");Copperline.child(Copperline.data(p),"Building").putLong("Marks",128);
        Copperline.record(p,GearTrain.LESSON);
        var gearbox=offer("compound_gearbox_2");
        h.assertTrue(gearbox.count()==2&&gearbox.cost()==55&&MiningShop.parcelsPerStack(gearbox)==32,
            "the 27.5 XP gearbox lost its exact whole-XP parcel");
        for(int slot=0;slot<p.getInventory().items.size();slot++)p.getInventory().setItem(slot,new ItemStack(Items.STONE,64));
        p.getInventory().setItem(0,new ItemStack(gearbox.item(),63));balance(p,200);
        h.assertTrue(MiningShop.buy(p,gearbox,4)==0&&MiningShop.points(p)==200&&p.getInventory().countItem(gearbox.item())==63,
            "one free item position accepted or charged for half a two-item parcel");
        p.getInventory().setItem(0,new ItemStack(gearbox.item(),62));
        h.assertTrue(MiningShop.buy(p,gearbox,4)==1&&MiningShop.points(p)==145&&p.getInventory().countItem(gearbox.item())==64,
            "bulk parcels did not stop after filling the last two positions");
        p.getInventory().clearContent();balance(p,110);
        h.assertTrue(MiningShop.buy(p,gearbox,4)==2&&MiningShop.points(p)==0&&p.getInventory().countItem(gearbox.item())==4,
            "fractional unit value rounded, overspent XP, or delivered the wrong bulk quantity");
        for(int slot=0;slot<p.getInventory().items.size();slot++)p.getInventory().setItem(slot,new ItemStack(Items.STONE,64));
        p.getInventory().setItem(0,ItemStack.EMPTY);balance(p,128);
        h.assertTrue(MiningShop.buy(p,offer("water_bucket"),4)==1&&MiningShop.points(p)==96&&p.getInventory().countItem(Items.WATER_BUCKET)==1,
            "unstackable recovery water was charged beyond its one available inventory slot");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void newGearingWaitsForItsComponentAccessAndMillDiscoveryStaysExact(GameTestHelper h){
        var p=buyer(h,"PartsAndMills");p.giveExperiencePoints(12000);
        for(String id:List.of("mill_gear_stage","five_stage_gear_train","six_stage_gear_train","compound_gearbox","omni_gearbox")){
            long before=MiningShop.points(p);
            h.assertTrue(MiningShop.buy(p,offer(id))==0&&MiningShop.points(p)==before,"new gearing bypassed component access: "+id);
        }
        Copperline.child(Copperline.data(p),"Building").putLong("Marks",32);
        for(String id:List.of("mill_gear_stage","five_stage_gear_train","six_stage_gear_train")){
            h.assertTrue(!offer(id).unlocked(p),"Building 2 skipped the first "+id);
            discover(p,id);
            h.assertTrue(offer(id).unlocked(p),"a discovered gear was missing from Building 2");
        }
        Copperline.child(Copperline.data(p),"Building").putLong("Marks",128);
        for(int stage=1;stage<=6;stage++){
            String id="compound_gearbox"+(stage>1?"_"+stage:"");
            h.assertTrue(!offer(id).unlocked(p),"Building 3 unlocked an unbuilt ratio");
            discover(p,id);
            h.assertTrue(!offer(id).unlocked(p),"a compound tier opened before the two-stage gear train lesson (#268)");
        }
        Copperline.record(p,GearTrain.LESSON);
        for(int stage=1;stage<=6;stage++){
            String id="compound_gearbox"+(stage>1?"_"+stage:"");
            h.assertTrue(offer(id).unlocked(p),"Building 3 and the gear train lesson did not open a discovered compound tier");
        }
        discover(p,"omni_gearbox");
        h.assertTrue(!offer("omni_gearbox").unlocked(p),"Omni gearbox skipped the existing gearbox witness");
        Copperline.record(p,"hydraulics/geared_line");
        h.assertTrue(offer("omni_gearbox").unlocked(p),"gearbox witness did not unlock the Omni Shaft Gearbox");
        // Even inherited fabrication receipts cannot substitute for owning the exact new mill.
        Copperline.record(p,"hydraulics/industrial_heavy_mill");
        var ids=List.of("advanced_compact_water_mill","advanced_heavy_water_mill","industrial_compact_water_mill","industrial_heavy_water_mill");
        for(String id:ids){
            long before=MiningShop.points(p);
            h.assertTrue(!offer(id).unlocked(p)&&MiningShop.buy(p,offer(id))==0&&MiningShop.points(p)==before,
                "a rank or inherited mill receipt bypassed exact acquisition: "+id);
        }
        for(int index=0;index<ids.size();index++){
            var offer=offer(ids.get(index));var sample=new ItemStack(offer.item());
            p.getInventory().setItem(9,sample);CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),sample);
            p.getInventory().clearContent();
            h.assertTrue(offer.unlocked(p)&&Copperline.has(p,MiningShop.stockFact(offer)),"consuming an acquired mill lost personal stock access");
            for(int later=index+1;later<ids.size();later++)h.assertTrue(!offer(ids.get(later)).unlocked(p),"owning one mill unlocked another tier");
            long before=MiningShop.points(p);
            h.assertTrue(MiningShop.buy(p,offer)==1&&MiningShop.points(p)==before-offer.cost()
                &&p.getInventory().countItem(offer.item())==1,"replacement mill spent the wrong XP or missed delivery");
            p.getInventory().clearContent();
        }
        p.getAdvancements().save();var saved=p.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var restored=CopperlineGameTests.actor(h.getLevel(),p.getGameProfile());restored.load(saved);
        restored.getAdvancements().reload(p.server.getAdvancements());
        for(String id:ids)h.assertTrue(offer(id).unlocked(restored)&&Copperline.has(restored,MiningShop.stockFact(offer(id))),
            "saved reload lost the exact mill discovery or its stable stock ID: "+id);
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void aSolarLessonCannotBuyTheFirstConduitPanelOrReceiver(GameTestHelper h) throws Exception {
        var p=buyer(h,"SunShop");
        Copperline.record(p,SolarThermalContent.SOLAR_KINDLED);
        balance(p,2000);
        var cmd=p.server.getCommands().getDispatcher();
        var source=p.createCommandSourceStack().withPermission(0);
        for(String id:List.of("conduit","solar_panel","solar_receiver","tool_drive_bearing","brass_casing","copper_casing")){
            var o=offer(id);
            long before=MiningShop.points(p);
            Copperline.record(p,MiningShop.stockFact(o));
            h.assertTrue(cmd.execute("coppermine shop buy "+id+" stack",source)==0 && MiningShop.points(p)==before,
                    "a stale stock fact bypassed discovery for "+id);
            discover(p,id);
            h.assertTrue(cmd.execute("coppermine shop buy "+id+" 2",source)==2 && MiningShop.points(p)==before-2L*o.cost()
                    && p.getInventory().countItem(o.item())==2*o.count(),"bad parcel or charge for "+id);
            h.assertTrue(ProductionMastery.count(p,o.itemId())==0,"XP purchases or discovery counted as production");
        }
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void industrialPricesAndVisibilityMatchAllFourServerPolicies(GameTestHelper h){
        var p=buyer(h,"ProfileShop");
        var profiles=IndustrialProfile.values();
        for(var mode:profiles){
            var pages=MiningShop.listings(mode);
            for(int i=0;i<MiningShop.STOCK.size();i++){
                var o=MiningShop.STOCK.get(i);
                var terms=o.prices().get(mode);
                h.assertTrue(pages.get(i).cost()==terms.price(),"JEI differs from server for "+o.id());
                if(terms.units()>0)h.assertTrue(ProductionMastery.tracks(o.itemId()),"no proof source "+o.id());
                if(!terms.sold())h.assertTrue(o.denial(p,mode)!=null,"could buy a factory-only item "+o.id());
                if(!o.shelf().industrial())h.assertTrue(terms.price()==o.cost() && terms.units()==0,
                        "profile changed a recovery or bulk parcel "+o.id());
            }
        }
        for(String id:List.of("crushing_wheels","advanced_refinery","refinery_works","quarry_refinery","mill_gear_stage",
                "six_stage_gear_train","compound_gearbox_6","solar_receiver","brass_sheet")){
            var o=offer(id);
            for(var hard:List.of(IndustrialProfile.EXPERT,IndustrialProfile.EXTREME))
                h.assertTrue(!o.prices().get(hard).sold(),"assembly bypass available on "+hard+" for "+id);
        }
        var casing=offer("brass_casing");
        discover(p,casing.id());
        h.assertTrue(casing.denial(p,IndustrialProfile.NORMAL)==null && casing.denial(p,IndustrialProfile.EASY)==null,
                "Easy and Normal still gated this known casing");
        for(var hard:List.of(IndustrialProfile.EXPERT,IndustrialProfile.EXTREME)){
            int threshold=hard==IndustrialProfile.EXPERT?8:256;
            var credit=new ProductionMastery.Credit(p.getUUID(),hard,casing.itemId());
            var product=List.of(new ItemStack(casing.item()));
            credit.delivered(h.getLevel(),product,threshold-1);
            h.assertTrue(casing.denial(p,hard).contains((threshold-1)+"/"+threshold),
                    "wrong profile or threshold for "+hard);
            credit.delivered(h.getLevel(),product,1);
            h.assertTrue(casing.denial(p,hard)==null,"reached threshold but failed to open "+hard);
        }
        h.assertTrue(casing.prices().get(IndustrialProfile.EASY).price()==20
                && casing.prices().get(IndustrialProfile.NORMAL).price()==24
                && casing.prices().get(IndustrialProfile.EXPERT).price()==36
                && casing.prices().get(IndustrialProfile.EXTREME).price()==48, "unexpected brass casing price");
        h.succeed();
    }

    private static CraftingInput input(CraftingRecipe recipe){
        var items=new ArrayList<ItemStack>();
        for(var ingredient:recipe.getIngredients())items.add(ingredient.isEmpty()?ItemStack.EMPTY:ingredient.getItems()[0].copyWithCount(1));
        if(recipe instanceof IntegrationPlan plan)return CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),items);
        if(recipe instanceof ShapedRecipe shaped)return CraftingInput.of(shaped.getWidth(),shaped.getHeight(),items);
        while(items.size()<9)items.add(ItemStack.EMPTY);
        return CraftingInput.of(3,3,items);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void everyNewPriceMatchesTheLoadedRecipeAndItsActualReturnedContainers(GameTestHelper h) throws Exception {
        com.google.gson.JsonObject pricing;
        try(var stream=MiningShop.class.getResourceAsStream("/data/coppermine/copperline/shop_pricing.json")){
            if(stream==null)throw new IllegalStateException("Missing recipe pricing audit");
            pricing=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        // Every added unit value is an exact half point or whole point; multiply
        // throughout by two so live recipe verification uses integer arithmetic.
        var halfPoints=new HashMap<Item,Long>();
        var pricedOffers=new ArrayList<String>();
        for(var anchor:pricing.getAsJsonArray("anchors"))pricedOffers.add(anchor.getAsString());
        for(var entry:pricing.getAsJsonArray("offers"))pricedOffers.add(entry.getAsJsonObject().get("offer").getAsString());
        for(String id:pricedOffers){
            var offer=offer(id);
            h.assertTrue((2L*offer.cost())%offer.count()==0,"test pricing scale needs finer exact units: "+id);
            halfPoints.put(offer.item(),2L*offer.cost()/offer.count());
        }
        var manager=h.getLevel().getRecipeManager();var regs=h.getLevel().registryAccess();
        var bucket=(CraftingRecipe)manager.byKey(ResourceLocation.parse("minecraft:bucket")).orElseThrow().value();
        var bucketOutput=bucket.assemble(input(bucket),regs);long bucketValue=0;int irons=0;
        for(var ingredient:bucket.getIngredients())if(!ingredient.isEmpty()){
            h.assertTrue(ingredient.getItems().length==1&&ingredient.getItems()[0].is(Items.IRON_INGOT),"bucket recipe has an unpriced ingredient");
            bucketValue+=halfPoints.get(Items.IRON_INGOT);irons++;
        }
        h.assertTrue(irons==3&&bucketOutput.is(Items.BUCKET)&&bucketOutput.getCount()==1&&bucketValue==48
            &&bucket.getRemainingItems(input(bucket)).stream().allMatch(ItemStack::isEmpty),"returned bucket is not worth exactly three iron ingots");
        halfPoints.put(Items.BUCKET,bucketValue);
        int checked=0;
        for(var entry:pricing.getAsJsonArray("offers")){
            var rule=entry.getAsJsonObject();var offer=offer(rule.get("offer").getAsString());
            for(var recipeName:rule.getAsJsonArray("recipes")){
                var id=ResourceLocation.parse(recipeName.getAsString());
                var recipe=(CraftingRecipe)manager.byKey(id).orElseThrow().value();var grid=input(recipe);
                h.assertTrue(recipe.matches(grid,h.getLevel()),"pricing fixture does not match live recipe "+id);
                var output=recipe.assemble(grid,regs);long gross=0,credit=0;int expectedBuckets=0;
                for(var ingredient:recipe.getIngredients())if(!ingredient.isEmpty()){
                    h.assertTrue(ingredient.getItems().length==1,"live recipe gained an unreviewed ingredient alternative: "+id);
                    var stack=ingredient.getItems()[0];
                    h.assertTrue(halfPoints.containsKey(stack.getItem()),"live recipe gained an unpriced input: "+id+" / "+stack);
                    gross+=halfPoints.get(stack.getItem());
                    if(stack.is(Items.WATER_BUCKET))expectedBuckets++;
                }
                int actualBuckets=0;
                for(var remainder:recipe.getRemainingItems(grid))if(!remainder.isEmpty()){
                    h.assertTrue(remainder.is(Items.BUCKET),"live recipe gained an unreviewed returned item: "+id+" / "+remainder);
                    credit+=bucketValue*remainder.getCount();actualBuckets+=remainder.getCount();
                }
                h.assertTrue(actualBuckets==expectedBuckets,"water bucket return differs from the priced credit: "+id);
                h.assertTrue(output.is(offer.item())&&output.getCount()>0
                    &&2L*offer.cost()*output.getCount()==(gross-credit)*offer.count(),
                    "shop price differs from actual ingredients minus returned containers: "+id);
                checked++;
            }
        }
        h.assertTrue(checked==22,"not all new part and mill recipe alternatives were checked");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void eachNewMillReallyReturnsItsCreditedBucketsAtTheProjectTable(GameTestHelper h){
        var ids=List.of("advanced_compact_water_mill","advanced_heavy_water_mill","industrial_compact_water_mill","industrial_heavy_water_mill");
        for(int index=0;index<ids.size();index++){
            var offer=offer(ids.get(index));var table=WorkshopPlanningGameTests.table(h,new BlockPos(2+index%2*3,2,2+index/2*3));
            var p=buyer(h,"MillBuckets"+index);var at=table.getBlockPos();p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.3);
            Copperline.data(p).putInt("FabricationKnowledge",Integer.MAX_VALUE);
            var plan=(IntegrationPlan)h.getLevel().getRecipeManager().byKey(Copperline.id("integration/"+ids.get(index))).orElseThrow().value();
            var grid=input(plan);int buckets=0;
            h.assertTrue(grid.width()==3&&grid.height()==3&&!offer.unlocked(p),"mill fixture is malformed or already discovered");
            for(int slot=0;slot<grid.size();slot++){
                var stack=grid.getItem(slot).copy();table.setItem(slot,stack);if(stack.is(Items.WATER_BUCKET))buckets++;
            }
            var menu=new ProjectTableMenu(80+index,p.getInventory(),table);p.containerMenu=menu;menu.broadcastChanges();
            h.assertTrue(menu.getSlot(0).getItem().is(offer.item()),"Project Table did not preview "+offer.id());
            menu.clicked(0,0,ClickType.PICKUP,p);
            h.assertTrue(menu.getCarried().is(offer.item())&&menu.getCarried().getCount()==1,"Project Table did not make exactly one "+offer.id());
            h.assertTrue(table.countItem(Items.BUCKET)+p.getInventory().countItem(Items.BUCKET)==buckets
                &&buckets==(index%2==0?1:3),"the actual paid mill craft did not return its priced buckets: "+offer.id());
            for(var ingredient:plan.getIngredients())if(!ingredient.isEmpty()){
                var item=ingredient.getItems()[0].getItem();
                h.assertTrue(table.countItem(item)+p.getInventory().countItem(item)==0,"mill fabrication did not pay its full ingredients: "+offer.id());
            }
            ShopDiscovery.reconcile(p);menu.setCarried(ItemStack.EMPTY);
            h.assertTrue(offer.unlocked(p)&&Copperline.has(p,MiningShop.stockFact(offer)),"real fabrication did not persist replacement discovery: "+offer.id());
        }
        h.succeed();
    }
}
