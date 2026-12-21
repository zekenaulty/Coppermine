package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class QuarryPostageGameTests {
    static final String FACT="assay/quarry_postage", CARD="assay.quarry_postage", MANIFEST="quarryPostageManifest";
    static final String ENTRY="I paid the fare from Field to Home";
    static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private static Item grit(){return OreAssayMachineGameTests.id("coppermine:redstone_grit");}
    private record Line(BlockPos home,BlockPos field,BarrelBlockEntity a,BarrelBlockEntity b){}
    private static Line signedLine(GameTestHelper h,ServerPlayer p){
        var l=h.getLevel();var home=h.absolutePos(new BlockPos(1,2,5));var field=h.absolutePos(new BlockPos(5,2,5));
        var d=Copperline.data(p);
        for(var at:List.of(home,field)){
            CopperlineGameTests.station(l,at);
            ((BarrelBlockEntity)l.getBlockEntity(at)).getPersistentData().putUUID(Copperline.OWNER,p.getUUID());
        }
        d.putLong(Copperline.HOME,home.asLong());d.putLong(Copperline.FIELD,field.asLong());d.putBoolean("attuned",true);
        d.putString("homeLabel","East Yard");d.putString("fieldLabel","Deep Cut");
        // Start with a working line. Other tests commission the actual stations.
        for(var step:List.of(Copperline.ORIGIN,Copperline.KILN,Copperline.SURVEY,Copperline.AGE,Copperline.PRESS,Copperline.TUNED))
            Copperline.record(p,step);
        return new Line(home,field,(BarrelBlockEntity)l.getBlockEntity(home),(BarrelBlockEntity)l.getBlockEntity(field));
    }
    private static String book(ServerPlayer p){
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var content=p.getInventory().getItem(i).get(DataComponents.WRITTEN_BOOK_CONTENT);
            if(content!=null)return String.join(" ",content.getPages(false).stream().map(Component::getString).toList());
        }
        return "";
    }
    private static void use(ServerPlayer p,BlockPos pos,ItemStack fare){
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.25);p.setShiftKeyDown(true);p.setItemInHand(HAND,fare);
        p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(HAND),HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false));
    }
    private static ItemStack craftFour(GameTestHelper h,ServerPlayer p,ItemStack material){
        h.assertTrue(material.is(grit())&&material.getCount()>=4,"not enough real grit for the assay");
        var menu=p.inventoryMenu;p.containerMenu=menu;
        for(int i=1;i<=4;i++)menu.getSlot(i).set(material.split(1));
        menu.broadcastChanges();menu.clicked(0,0,ClickType.PICKUP,p);
        var output=menu.getCarried();menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(output.is(Items.REDSTONE)&&output.getCount()==1&&
                output.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("coppermine:quarry_redstone"),
                "the real player 2x2 did not produce a marked vanilla redstone dust");
        for(int i=1;i<=4;i++)h.assertTrue(menu.getSlot(i).getItem().isEmpty(),"an input remained after taking the fare");
        return output;
    }
    private static ItemStack takeFour(Container bin,Item item){
        var stack=new ItemStack(item,0);
        for(int i=0;i<bin.getContainerSize()&&stack.getCount()<4;i++){
            if(bin.getItem(i).is(item))stack.grow(bin.removeItem(i,4-stack.getCount()).getCount());
        }
        return stack;
    }
    @GameTest(template="test_room",timeoutTicks=680)
    public static void oneQuarryBatchSendsItsOwnClaySampleHome(GameTestHelper h){
        var level=h.getLevel();var mid=h.absolutePos(new BlockPos(3,7,3));
        var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        level.setBlockAndUpdate(mid.west(),wheel);level.setBlockAndUpdate(mid.east(),wheel);
        OreAssayMachineGameTests.motor(level,mid.west().south(),Direction.NORTH);
        OreAssayMachineGameTests.motor(level,mid.east().north(),Direction.SOUTH);
        level.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());
        var feed=(Container)level.getBlockEntity(mid.above());var bin=(Container)level.getBlockEntity(mid.below(2));
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"Potter"));
        var route=signedLine(h,p);var dust=OreAssayMachineGameTests.id("coppermine:clay_dust");
        var fare=new ItemStack[]{ItemStack.EMPTY};
        h.startSequence().thenWaitUntil(()->{
            var cs=level.getBlockState(mid);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(cs)&&cs.getValue(CrushingWheelControllerBlock.VALID),"waiting for wheels");
        }).thenExecute(()->feed.setItem(0,new ItemStack(Items.COBBLED_DEEPSLATE,4)))
        .thenWaitUntil(()->h.assertTrue(bin.countItem(grit())>=4&&bin.countItem(Items.GRAVEL)==4,"deepslate not yet crushed")) // plus any 20% bonus grit
        .thenExecute(()->{
            fare[0]=craftFour(h,p,takeFour(bin,grit()));
            feed.setItem(0,takeFour(bin,Items.GRAVEL));
        }).thenWaitUntil(()->{
            h.assertTrue(bin.countItem(dust)==4,"waiting for four dust in receiving barrel");
            // Native hopper transfer order varies with the crusher's optional byproducts.
            for(var metal:List.of("iron","copper","zinc"))h.assertTrue(bin.countItem(OreAssayMachineGameTests.fines(metal))==4,"waiting for "+metal+" fines to reach barrel");
        })
        .thenExecute(()->{
            var clay=takeFour(bin,dust);var menu=p.inventoryMenu;
            for(int i=1;i<=4;i++)menu.getSlot(i).set(clay.split(1));
            menu.broadcastChanges();menu.clicked(0,0,ClickType.PICKUP,p);
            var parcel=menu.getCarried();menu.setCarried(ItemStack.EMPTY);
            h.assertTrue(parcel.is(Items.CLAY_BALL)&&parcel.getCount()==1&&clay.isEmpty(),"personal crafting grid failed to make the parcel");
            route.b.setItem(0,parcel);use(p,route.field,fare[0]);
            h.assertTrue(route.a.countItem(Items.CLAY_BALL)==1&&route.b.isEmpty()&&p.getMainHandItem().isEmpty()
                &&Copperline.has(p,FACT)&&Copperline.data(p).getString(MANIFEST).contains("Clay Ball"),"clay load did not arrive with paid quarry manifest");
            LogUtils.getLogger().info("CLAY SAMPLE: {}",Copperline.data(p).getString(MANIFEST));
        }).thenSucceed();
    }
    private static void absent(GameTestHelper h,ServerPlayer p,String action){
        h.assertTrue(!Copperline.has(p,FACT)&&!Copperline.data(p).contains(MANIFEST)&&!book(p).contains(ENTRY),
                action+" invented a personal quarry receipt");
    }
    @GameTest(template="test_room",timeoutTicks=60)
    public static void quarryPostageCanBeTheVeryFirstTrip(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"QuarryNew"));
        var route=signedLine(h,p);p.getInventory().selected=8;Journal.issue(p);
        var fare=craftFour(h,p,new ItemStack(grit(),4));
        h.assertTrue(Copperline.data(p).getInt("trips")==0&&!Copperline.has(p,Copperline.RETURN_FREIGHT),"fixture has old trips");
        route.b.setItem(3,new ItemStack(Items.GRAVEL));use(p,route.field,fare);
        h.assertTrue(fare.isEmpty()&&route.b.isEmpty()&&route.a.countItem(Items.GRAVEL)==1&&Copperline.has(p,FACT)
                &&Copperline.data(p).getInt("trips")==1&&book(p).contains(ENTRY),"the first ever shipment could not post the quarry receipt");
        h.succeed();
    }
    // Creating a party syncs FTB data to every player in the level; concurrent fixture players have none.
    @GameTest(template="test_room",timeoutTicks=1400,batch="ftb_party_wheelPaidFieldShipmentWritesOnePersonalManifestAndOneCrewComparator")
    public static void wheelPaidFieldShipmentWritesOnePersonalManifestAndOneCrewComparator(GameTestHelper h)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var level=h.getLevel();
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"QuarryClerk"));
        var mate=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"QuarryMate"));
        CommissionRewardGameTests.login(p);CommissionRewardGameTests.login(mate);
        var party=((TeamManagerImpl)FTBTeamsAPI.api().getManager()).createParty(p,"Quarry-"+p.getUUID().toString().substring(0,8));
        party.join(mate);
        var team=CommissionRewardGameTests.team(p);var supply=new CommissionRewardGameTests.Supply(CARD,"assay_receiving_comparator",Items.COMPARATOR,1);
        p.getInventory().selected=8;mate.getInventory().selected=8;Journal.issue(p);Journal.issue(mate);
        var route=signedLine(h,p);
        // This returning operator uses an available workshop without claiming the wheel commission.
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        var mid=h.absolutePos(new BlockPos(3,4,2));var left=mid.west();var right=mid.east();
        var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        level.setBlockAndUpdate(left,wheel);level.setBlockAndUpdate(right,wheel);
        OreAssayMachineGameTests.motor(level,left.south(),Direction.NORTH);OreAssayMachineGameTests.motor(level,right.north(),Direction.SOUTH);
        level.setBlockAndUpdate(mid.below(2),Blocks.BARREL.defaultBlockState());level.setBlockAndUpdate(mid.below(),Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(mid.above(),Blocks.HOPPER.defaultBlockState());
        var feed=(Container)level.getBlockEntity(mid.above());var bin=(Container)level.getBlockEntity(mid.below(2));
        String[] first={""};
        h.startSequence().thenWaitUntil(()->{
            var st=level.getBlockState(mid);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(st)&&st.getValue(CrushingWheelControllerBlock.VALID)
                    &&st.getValue(CrushingWheelControllerBlock.FACING)==Direction.DOWN,"waiting for the downward wheel gap");
        }).thenExecute(()->feed.setItem(0,new ItemStack(Items.COBBLED_DEEPSLATE,12)))
        .thenWaitUntil(()->h.assertTrue(bin.countItem(grit())>=12&&bin.countItem(Items.GRAVEL)==12&&!feed.getItem(0).is(Items.COBBLED_DEEPSLATE),"collecting the actual wheel output"))
        .thenExecute(()->{
            h.assertTrue(!team.isCompleted(CommissionRewardGameTests.quest("assay.wheel_commission"))&&team.isCompleted(CommissionRewardGameTests.quest("resonance.tuned")),
                    "fixture must have tuned freight and no wheel commission");
            h.assertTrue(!Copperline.has(p,"assay/wash_receipt"),"quarry test unexpectedly includes the zinc/wash branch");
            int bonus=bin.countItem(grit())-12; // the 20% second grit rolls
            int index=0;while(!bin.getItem(index).is(grit()))index++;
            var lot=bin.removeItem(index,12);var wrongWay=craftFour(h,p,lot);var firstFare=craftFour(h,p,lot);var secondFare=craftFour(h,p,lot);
            h.assertTrue(lot.isEmpty()&&bin.countItem(grit())==bonus,"unspent or duplicated grit");
            var regular=new ItemStack(Items.REDSTONE);route.b.setItem(0,new ItemStack(Items.GRAVEL));use(p,route.field,regular);
            h.assertTrue(regular.isEmpty()&&route.a.countItem(Items.GRAVEL)==1,"ordinary redstone freight broke");absent(h,p,"Ordinary redstone");
            var named=new ItemStack(Items.REDSTONE);named.set(DataComponents.CUSTOM_NAME,Component.literal("Quarry Redstone"));
            route.b.setItem(0,new ItemStack(Items.STONE));use(p,route.field,named);
            h.assertTrue(named.isEmpty()&&route.a.countItem(Items.STONE)==1,"renamed redstone did not remain ordinary usable freight");absent(h,p,"Renamed redstone");
            use(p,route.home,wrongWay);
            h.assertTrue(wrongWay.isEmpty()&&route.b.countItem(Items.GRAVEL)==1,"wrong-direction freight did not travel normally");absent(h,p,"Home to Field");
            route.b.clearContent();use(p,route.field,firstFare);
            h.assertTrue(firstFare.getCount()==1,"empty cargo spent quarry fare");absent(h,p,"Empty departure");
            var sample=new ItemStack(Items.GRAVEL,3);sample.set(DataComponents.CUSTOM_NAME,Component.literal("Grey Lot"));route.b.setItem(0,sample.copy());
            for(int i=0;i<route.a.getContainerSize();i++)route.a.setItem(i,new ItemStack(Items.DIRT,64));
            use(p,route.field,firstFare);
            h.assertTrue(firstFare.getCount()==1&&ItemStack.matches(sample,route.b.getItem(0)),"full destination modified cargo or spent dust");absent(h,p,"Full station");
            route.a.clearContent();p.getAbilities().instabuild=true;use(p,route.field,firstFare);p.getAbilities().instabuild=false;
            h.assertTrue(firstFare.getCount()==1&&route.b.isEmpty()&&ItemStack.matches(sample,route.a.getItem(0)),"creative/free trip should move cargo without spending dust");absent(h,p,"Free trip");
            CommissionRewardGameTests.claim(p,supply.reward());
            h.assertTrue(!team.isRewardClaimed(p.getUUID(),supply.reward())&&p.getInventory().countItem(Items.COMPARATOR)==0,"premature receiving comparator");
            // Send the actual same cargo home again as a paid trip after an already-travelled route.
            route.b.setItem(4,route.a.removeItem(0,3));int before=Copperline.data(p).getInt("trips");
            use(p,route.field,firstFare);
            h.assertTrue(before>=3&&firstFare.isEmpty()&&route.b.isEmpty()&&ItemStack.matches(sample,route.a.getItem(0))
                    &&Copperline.data(p).getInt("trips")==before+1&&Copperline.has(p,FACT),"paid Field-to-Home shipment did not sign");
            first[0]=Copperline.data(p).getString(MANIFEST);
            h.assertTrue(first[0].contains("3 × Grey Lot")&&first[0].contains("East Yard")&&first[0].contains("Deep Cut")
                    &&book(p).contains(ENTRY)&&book(p).contains(first[0]),"issued journal lacks the personal cargo or addresses: "+first[0]);
            var previous=Copperline.data(p).getString("firstCargo");var trips=Copperline.data(p).getInt("trips");
            route.b.setItem(0,new ItemStack(Items.DIRT,2));Copperline.data(p).putString("homeLabel","New Yard");
            use(p,route.field,secondFare);
            h.assertTrue(secondFare.isEmpty()&&route.a.countItem(Items.DIRT)==2&&Copperline.data(p).getInt("trips")==trips+1
                    &&Copperline.data(p).getString(MANIFEST).equals(first[0])&&book(p).contains(first[0])
                    &&Copperline.data(p).getString("firstCargo").equals(previous),"later fare or relabelling overwrote a first cargo record");
            absent(h,mate,"Teammate's shipment");
        }).thenIdle(35).thenExecute(()->{
            h.assertTrue(team.isCompleted(CommissionRewardGameTests.quest(CARD)),"paid trip did not complete the optional crew card");
            CommissionRewardGameTests.claimOnce(h,p,supply);CommissionRewardGameTests.claim(mate,supply.reward());
            h.assertTrue(team.isRewardClaimed(mate.getUUID(),supply.reward())&&mate.getInventory().countItem(Items.COMPARATOR)==0
                    &&p.getInventory().countItem(Items.COMPARATOR)==1,"one crew received multiple comparators");
            LogUtils.getLogger().info("QUARRY_POSTAGE wheelsInput=12 grit=12 gravel=12 craftedFares=3 teamComparators=1 personalManifest={}",first[0]);
        }).thenSucceed();
    }
}
