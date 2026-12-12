package dev.mycraft.copperline;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public class MiningShopGameTests {
    @GameTest(template="test_room")
    public static void supplyShelfChargesCurrentBarAndChecksWitness(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"ShelfBuyer"));
        var source=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();
        h.assertTrue(cmd.execute("copperline shop",source)==1,"shelf missing for ordinary players");
        p.giveExperiencePoints(19);
        p.onEnchantmentPerformed(new ItemStack(Items.BOOK),2);
        h.assertTrue(p.totalExperience>=12 && MiningShop.points(p)<4,"fixture needs historical XP after enchanting");
        var progress=p.experienceProgress;
        h.assertTrue(cmd.execute("copperline shop buy supper",source)==0 && p.experienceProgress==progress
                && p.getInventory().countItem(Items.BREAD)==0,"shelf spent historical XP");
        p.setExperienceLevels(2);p.setExperiencePoints(1);
        h.assertTrue(MiningShop.points(p)==17 && cmd.execute("copperline shop buy andesite",source)==1
                && MiningShop.points(p)==5 && p.getInventory().countItem(Items.ANDESITE)==4,"level-crossing payment");
        // Both sides of each vanilla XP curve change.
        for(int[] sample:new int[][]{{16,352},{17,394},{31,1507},{32,1628}}){
            p.setExperienceLevels(sample[0]);p.setExperiencePoints(2);
            h.assertTrue(MiningShop.points(p)==sample[1]+2 && cmd.execute("copperline shop buy torches",source)==1
                    && MiningShop.points(p)==sample[1]-4,"wrong XP rate at level "+sample[0]);
        }
        long before=MiningShop.points(p);
        h.assertTrue(cmd.execute("copperline shop buy drill",source)==0 && MiningShop.points(p)==before,"bypassed mill witness");
        Copperline.record(p,RefinerCommission.MILL);
        before=MiningShop.points(p); // filing this drawing also pays its one-time 12 XP
        h.assertTrue(cmd.execute("copperline shop buy drill",source)==1 && MiningShop.points(p)==before-48
                && p.getInventory().countItem(AllBlocks.MECHANICAL_DRILL.asItem())==1,"witnessed drill sale");
        for(int i=0;i<p.getInventory().items.size();i++)p.getInventory().items.set(i,new ItemStack(Items.STONE,64));
        h.assertTrue(cmd.execute("copperline shop buy torches",source)==0 && MiningShop.points(p)==before-48
                && p.getInventory().countItem(Items.TORCH)==0,"charged for a parcel without room");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void bulkSinksKineticPartsWheelsAndMasteredMachinesObeyGates(GameTestHelper h) throws Exception {
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"SinkBuyer"));
        var src=p.createCommandSourceStack().withPermission(0);
        var cmd=h.getLevel().getServer().getCommands().getDispatcher();

        // Shelf navigation tabs work for ordinary players.
        for(String tab:new String[]{"supplies","tools","machines","all"}){
            h.assertTrue(cmd.execute("copperline shop "+tab,src)==1,"shop tab failed: "+tab);
        }

        p.giveExperiencePoints(1200);
        long start=MiningShop.points(p);
        // Cobble is immediately available at 16 for 24 XP (1.5 XP / cobble).
        h.assertTrue(cmd.execute("copperline shop buy cobble",src)==1
            &&p.getInventory().countItem(Items.COBBLESTONE)==16
            &&MiningShop.points(p)==start-24,"immediate cobble sink failed");

        // Gated rock, kinetics, wheels and compact machines refuse before their ranks or witnesses.
        for(String locked:new String[]{"deepslate","shaft","cogwheel","large_cogwheel","casing",
                "water_wheel","large_water_wheel","crushing_wheels","kiln","quarry_refinery"}){
            long bal=MiningShop.points(p);
            h.assertTrue(cmd.execute("copperline shop buy "+locked,src)==0&&MiningShop.points(p)==bal,
                "locked shop offer bypassed gate: "+locked);
        }

        // Unlock Mining 3 (128 marks) and Building 3 (128 marks) for deepslate and kinetic parts.
        Copperline.child(Copperline.data(p),"Mining").putLong("Marks",128);
        Copperline.child(Copperline.data(p),"Building").putLong("Marks",128);
        long beforeParts=MiningShop.points(p);
        h.assertTrue(cmd.execute("copperline shop buy deepslate",src)==1
            &&cmd.execute("copperline shop buy shaft",src)==1
            &&cmd.execute("copperline shop buy cogwheel",src)==1
            &&cmd.execute("copperline shop buy large_cogwheel",src)==1
            &&cmd.execute("copperline shop buy casing",src)==1,"unlocked kinetic/rock sinks failed");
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
        long beforeMachines=MiningShop.points(p);
        h.assertTrue(cmd.execute("copperline shop buy water_wheel",src)==1
            &&cmd.execute("copperline shop buy large_water_wheel",src)==1
            &&cmd.execute("copperline shop buy crushing_wheels",src)==1
            &&cmd.execute("copperline shop buy kiln",src)==1
            &&cmd.execute("copperline shop buy quarry_refinery",src)==1,"mastered wheels or machines purchase failed");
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
        h.assertTrue(cmd.execute("copperline shop buy cobble 4",src)==4&&MiningShop.points(p)==start-96
                &&p.getInventory().countItem(Items.COBBLESTONE)==64,"four cobble parcels");
        h.assertTrue(cmd.execute("copperline shop buy torches 4",src)==1&&MiningShop.points(p)==start-102,"should stop after the one it could pay for");
        h.assertTrue(cmd.execute("copperline shop buy torches 4",src)==0,"nothing left to pay with");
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
        h.assertTrue(cmd.execute("copperline shop buy cobble stack",src)==4&&p.getInventory().countItem(Items.COBBLESTONE)==64
                &&MiningShop.points(p)==start-96,"a full stack of cobble");
        p.setExperienceLevels(0);p.setExperiencePoints(0);p.giveExperiencePoints(50);
        h.assertTrue(cmd.execute("copperline shop buy cobble stack",src)==2&&p.getInventory().countItem(Items.COBBLESTONE)==96
                &&MiningShop.points(p)==2,"short of a stack, it should buy the two parcels it can afford");
        h.succeed();
    }
}
