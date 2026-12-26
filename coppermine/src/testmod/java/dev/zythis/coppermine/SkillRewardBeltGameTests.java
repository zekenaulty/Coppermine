package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native breaks, mesh uses and crafting transactions pay earned materials without changing their bonus rolls. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillRewardBeltGameTests {
    private static final InteractionHand MAIN=InteractionHand.MAIN_HAND, OFF=InteractionHand.OFF_HAND;
    private static ServerPlayer actor(GameTestHelper h,BlockPos at){
        var p=RollCrusherGameTests.actor(h.getLevel());p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+2.5);return p;
    }
    private static ItemStack wear(ServerPlayer p){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data=BeltContent.read(belt);data.putInt("FilterMode",1);data.putBoolean("Pickup",false);BeltContent.write(belt,data);
        p.setItemInHand(OFF,belt);return belt;
    }
    private static CountedTableDrawer stock(ServerPlayer p,ItemStack belt){return BeltContent.storage(BeltContent.read(belt),p.registryAccess());}
    private static long count(ServerPlayer p,ItemStack belt,Item item){return belt.isEmpty()?0:stock(p,belt).typeCount(item);}
    private static void stock(ServerPlayer p,ItemStack belt,Item item,int amount){
        var data=BeltContent.read(belt);var drawer=BeltContent.storage(data,p.registryAccess());var remaining=new ItemStack(item,amount);
        while(!remaining.isEmpty()){
            var part=remaining.split(Math.min(remaining.getCount(),remaining.getMaxStackSize()));
            if(!BeltContent.insert(drawer,part).isEmpty())throw new IllegalStateException("Skill fixture exceeds belt storage");
        }
        BeltContent.saveStorage(belt,data,drawer,p.registryAccess());
    }
    private static void delivered(GameTestHelper h,ServerPlayer p,ItemStack belt,Item item,long inBelt,int inInventory){
        h.assertTrue(count(p,belt,item)==inBelt&&p.getInventory().countItem(item)==inInventory,
                "wrong reward destination/count for "+item+": belt="+count(p,belt,item)+", inventory="+p.getInventory().countItem(item));
    }
    private static void fullBackpack(ServerPlayer p){for(int i=0;i<p.getInventory().items.size();i++)p.getInventory().items.set(i,new ItemStack(Items.DIRT,64));}
    private static void inStream(GameTestHelper h,Consumer<BlockPos> test){
        var source=h.absolutePos(new BlockPos(2,15,3));var stream=source.east();HydraulicRigGameTests.flume(h.getLevel(),source,Direction.EAST,1,4);
        h.startSequence().thenWaitUntil(()->h.assertTrue(h.getLevel().getFluidState(stream).getFlow(h.getLevel(),stream).horizontalDistanceSqr()>.01,"waiting for native stream"))
                .thenExecute(()->test.accept(stream)).thenSucceed();
    }
    private static ServerPlayer sifter(GameTestHelper h,BlockPos stream){
        var p=actor(h,stream);p.setPos(stream.getX()+.5,stream.getY()+1.05,stream.getZ()+.5);p.setXRot(90);p.setYRot(0);
        p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));
        // Measure the seeded trade roll without the first-sift advancement or Ada's separate copper parcel.
        Copperline.data(p).putBoolean(FoldstoneContent.RECEIPT,true);
        Copperline.record(p,"quarry/first_hand_sift");return p;
    }
    private static void use(ServerPlayer p){p.gameMode.useItem(p,p.serverLevel(),p.getMainHandItem(),MAIN);}
    private static Map<Item,Integer> pocket(){return Map.of(AllItems.COPPER_NUGGET.get(),4,AllItems.ZINC_NUGGET.get(),4,Items.COAL,2,Items.FLINT,3);}

    @GameTest(template="test_room")
    public static void realOrePocketSplitsAtBeltCapacityAndOnlyRollsOncePerTick(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,15,2));var plain=actor(h,at);plain.setItemInHand(MAIN,new ItemStack(Items.IRON_PICKAXE));
        Copperline.child(Copperline.data(plain),"Mining").putInt("Dry",11);level.setBlockAndUpdate(at,Blocks.IRON_ORE.defaultBlockState());
        h.assertTrue(plain.gameMode.destroyBlock(at),"no-belt ore break failed");delivered(h,plain,ItemStack.EMPTY,Items.RAW_IRON,0,1);
        var p=actor(h,at);p.setItemInHand(MAIN,new ItemStack(Items.IRON_PICKAXE));var belt=wear(p);var d=Copperline.child(Copperline.data(p),"Mining");
        d.putLong("Marks",384);d.putInt("Dry",11);int capacity=stock(p,belt).capacity(new ItemStack(Items.RAW_IRON));stock(p,belt,Items.RAW_IRON,capacity-1);
        level.setBlockAndUpdate(at,Blocks.IRON_ORE.defaultBlockState());h.assertTrue(p.gameMode.destroyBlock(at),"belt ore break failed");
        delivered(h,p,belt,Items.RAW_IRON,capacity,1);int xp=p.totalExperience;
        level.setBlockAndUpdate(at,Blocks.IRON_ORE.defaultBlockState());h.assertTrue(p.gameMode.destroyBlock(at),"second ore break failed");
        delivered(h,p,belt,Items.RAW_IRON,capacity,1);
        h.assertTrue(MiningSkill.marks(p)==390&&p.totalExperience==xp&&xp>=MiningSkill.pocketXp(4),"belt routing duplicated the same-tick pocket or changed trade credit");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void realHandSiftPaysBaseMineralsAndForcedPocketToBeltOrBackpack(GameTestHelper h){
        inStream(h,stream->{
            for(boolean equipped:new boolean[]{true,false}){
                var p=sifter(h,stream);var belt=equipped?wear(p):ItemStack.EMPTY;
                if(equipped)stock(p,belt,Items.COBBLESTONE,8);else p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,8));
                Copperline.child(Copperline.data(p),"Mining").putInt("Dry",11);p.getRandom().setSeed(5);int xp=p.totalExperience;
                // Forced first pocket: seed 5 selects exactly four copper nuggets after the stroke-XP roll.
                use(p);delivered(h,p,belt,Items.ANDESITE,equipped?1:0,equipped?0:1);delivered(h,p,belt,Items.IRON_NUGGET,equipped?1:0,equipped?0:1);
                delivered(h,p,belt,AllItems.COPPER_NUGGET.get(),equipped?4:0,equipped?0:4);
                h.assertTrue(MiningSkill.marks(p)==2&&p.totalExperience==xp+MiningSkill.pocketXp(1),"hand-sift pocket changed its skill or XP award");
                use(p);delivered(h,p,belt,AllItems.COPPER_NUGGET.get(),equipped?4:0,equipped?0:4);
                h.assertTrue((equipped?count(p,belt,Items.COBBLESTONE):p.getOffhandItem().getCount())==4&&MiningSkill.marks(p)==2,"cooldown duplicated the hand-sift payment");
            }
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void seededStreamFleckUsesBeltThenItsFullGroupFallsBack(GameTestHelper h){
        inStream(h,stream->{
            var dust=BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));h.assertTrue(dust!=Items.AIR,"coal-dust fleck fixture missing");
            for(boolean full:new boolean[]{false,true}){
                var p=sifter(h,stream);var belt=wear(p);stock(p,belt,Items.COBBLESTONE,4);int capacity=stock(p,belt).capacity(new ItemStack(dust));
                if(full)stock(p,belt,dust,capacity);
                var d=Copperline.child(Copperline.data(p),"Mining");d.putLong("Marks",32);d.putBoolean("Found",true);d.putInt("Dry",0);p.getRandom().setSeed(3);int xp=p.totalExperience;
                // Rank 2, seed 3: no pocket, no stroke XP, successful fleck roll, one coal dust.
                use(p);delivered(h,p,belt,dust,full?capacity:1,full?1:0);delivered(h,p,belt,Items.ANDESITE,1,0);delivered(h,p,belt,Items.IRON_NUGGET,1,0);
                h.assertTrue(MiningSkill.marks(p)==34&&d.getInt("Dry")==1&&p.totalExperience==xp,"fleck fixture became a pocket or changed its trade award");
                use(p);delivered(h,p,belt,dust,full?capacity:1,full?1:0);
            }
        });
    }

    @GameTest(template="test_room")
    public static void ripeWheatFindSplitsEachGiftAndDoesNotRepeatWithinTheTick(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(2,15,2));var p=actor(h,at);var belt=wear(p);
        int capacity=stock(p,belt).capacity(new ItemStack(Items.WHEAT_SEEDS));stock(p,belt,Items.WHEAT_SEEDS,capacity-1);
        Copperline.child(Copperline.data(p),"Harvest").putInt("Dry",9);level.setBlockAndUpdate(at.below(),Blocks.FARMLAND.defaultBlockState());
        for(int n=0;n<2;n++){
            level.setBlockAndUpdate(at,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));h.assertTrue(p.gameMode.destroyBlock(at),"ripe harvest failed");
            delivered(h,p,belt,Items.WHEAT,1,0);delivered(h,p,belt,Items.WHEAT_SEEDS,capacity,1);
        }
        h.assertTrue(HarvestSkill.marks(p)==4&&p.totalExperience>=HarvestSkill.findXp(1),"harvest gift routing changed marks or lost find XP");h.succeed();
    }

    private static void furnace(GameTestHelper h,ServerPlayer p,CraftingMenu menu){
        menu.setCarried(ItemStack.EMPTY);for(int slot:new int[]{1,2,3,4,6,7,8,9})menu.getSlot(slot).set(new ItemStack(Items.COBBLESTONE));menu.broadcastChanges();
        // Forced dividend: seed 3 has no stroke XP and selects four cobblestone at rank 1 in Normal.
        p.getRandom().setSeed(3);menu.clicked(0,0,ClickType.PICKUP,p);h.assertTrue(menu.getCarried().is(Items.FURNACE)&&menu.getCarried().getCount()==1,"native furnace craft failed");
    }
    @GameTest(template="test_room",timeoutTicks=40)
    public static void nativeCraftingDividendDefersPartialBeltThenRetriesWithoutFillingSelectedHand(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,15,3));h.getLevel().setBlockAndUpdate(at,Blocks.CRAFTING_TABLE.defaultBlockState());var p=actor(h,at);var belt=wear(p);
        var gift=Items.COBBLESTONE;int capacity=stock(p,belt).capacity(new ItemStack(gift));stock(p,belt,gift,capacity-1);fullBackpack(p);p.setItemInHand(MAIN,ItemStack.EMPTY);
        var menu=new CraftingMenu(10,p.getInventory(),ContainerLevelAccess.create(h.getLevel(),at));p.containerMenu=menu;
        var d=Copperline.child(Copperline.data(p),"Building");d.putInt("Dry",9);var before=belt.copy();furnace(h,p,menu);
        h.assertTrue(ItemStack.matches(belt,before)&&p.getInventory().countItem(gift)==0&&p.getMainHandItem().isEmpty()
                &&BuilderSkill.marks(p)==3&&p.totalExperience==0&&!d.getBoolean("Found")&&d.getInt("Dry")==10,
                "full backpack caused a partial dividend, lost pending credit or filled the selected hand");
        h.runAfterDelay(1,()->{
            p.getInventory().items.set(9,ItemStack.EMPTY);furnace(h,p,menu);delivered(h,p,belt,gift,capacity,3);
            h.assertTrue(p.getMainHandItem().isEmpty()&&BuilderSkill.marks(p)==6&&p.totalExperience==BuilderSkill.dividendXp(1)
                    &&d.getBoolean("Found")&&d.getInt("Dry")==0,"retry lost the held dividend or paid it twice");
            menu.clicked(0,0,ClickType.PICKUP,p);delivered(h,p,belt,gift,capacity,3);h.assertTrue(BuilderSkill.marks(p)==6,"empty result credited a second craft");h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void fullDestinationsKeepBaseAndPocketDropFallbackWithoutLossOrDuplication(GameTestHelper h){
        inStream(h,stream->{
            var p=sifter(h,stream);var belt=wear(p);stock(p,belt,Items.COBBLESTONE,4);
            for(var item:pocket().keySet())stock(p,belt,item,stock(p,belt).capacity(new ItemStack(item)));
            for(var item:new Item[]{Items.ANDESITE,Items.IRON_NUGGET})stock(p,belt,item,stock(p,belt).capacity(new ItemStack(item)));
            fullBackpack(p);p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));Copperline.child(Copperline.data(p),"Mining").putInt("Dry",11);use(p);use(p);
            var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3));
            var bonus=drops.stream().filter(e->pocket().containsKey(e.getItem().getItem())).toList();
            h.assertTrue(drops.size()==3&&bonus.size()==1&&bonus.getFirst().getItem().getCount()==pocket().get(bonus.getFirst().getItem().getItem())
                    &&drops.stream().filter(e->e.getItem().is(Items.ANDESITE)).mapToInt(e->e.getItem().getCount()).sum()==1
                    &&drops.stream().filter(e->e.getItem().is(Items.IRON_NUGGET)).mapToInt(e->e.getItem().getCount()).sum()==1,
                    "full destinations lost or duplicated base minerals or the forced panning pocket");
            for(var item:pocket().keySet())delivered(h,p,belt,item,stock(p,belt).capacity(new ItemStack(item)),0);
            delivered(h,p,belt,Items.ANDESITE,stock(p,belt).capacity(new ItemStack(Items.ANDESITE)),0);
            delivered(h,p,belt,Items.IRON_NUGGET,stock(p,belt).capacity(new ItemStack(Items.IRON_NUGGET)),0);
            h.assertTrue(count(p,belt,Items.COBBLESTONE)==0&&MiningSkill.marks(p)==2,"dropped payout changed the four-cobble payment or credited two sifts");drops.forEach(ItemEntity::discard);
        });
    }
}
