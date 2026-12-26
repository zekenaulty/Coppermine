package dev.zythis.coppermine;

import dev.architectury.event.events.common.TickEvent;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

/** Real paid hand use, material selection, tier inheritance and shared throughput. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class CumulativeHandSiftingGameTests {
    private static final InteractionHand MAIN=InteractionHand.MAIN_HAND, OFF=InteractionHand.OFF_HAND;
    private static final List<RefineryMesh> TIERS=List.of(RefineryMesh.FIBER,RefineryMesh.IRON,
            RefineryMesh.COPPER,RefineryMesh.BRASS,RefineryMesh.GOLD,RefineryMesh.DIAMOND,RefineryMesh.NETHERITE);
    private static final List<Item> FEEDS=List.of(Items.COBBLESTONE,Items.SAND,Items.GRAVEL);
    private static Item item(String id){return AdvancedWorksGameTests.item("coppermine:"+id);}
    static void use(ServerPlayer p){p.gameMode.useItem(p,p.serverLevel(),p.getMainHandItem(),MAIN);}
    static void ready(ServerPlayer p){for(int i=0;i<40;i++)p.getCooldowns().tick();}
    static ServerPlayer actor(GameTestHelper h,BlockPos stream){
        var p=RollCrusherGameTests.actor(h.getLevel());
        p.setPos(stream.getX()+.5,stream.getY()+1.05,stream.getZ()+.5);p.setXRot(90);p.setYRot(0);
        return p;
    }
    private static BlockPos makeRiver(GameTestHelper h){
        var source=h.absolutePos(new BlockPos(2,15,3));var stream=source.east();
        HydraulicRigGameTests.flume(h.getLevel(),source,Direction.EAST,1,4);
        return stream;
    }
    static void river(GameTestHelper h,Consumer<BlockPos> work){
        var stream=makeRiver(h);
        h.startSequence().thenWaitUntil(()->h.assertTrue(h.getLevel().getFluidState(stream).getFlow(h.getLevel(),stream)
                .horizontalDistanceSqr()>.01,"waiting for real horizontal flow"))
                .thenExecute(()->work.accept(stream)).thenSucceed();
    }
    private static SiftingRecipe recipe(GameTestHelper h,Item feed,RefineryMesh kind){
        var found=SiftingRecipe.find(h.getLevel(),new ItemStack(feed),kind.sample());
        h.assertTrue(found.isPresent(),"missing loaded feed/mesh recipe: "+feed+" / "+kind);
        return found.orElseThrow().value();
    }
    private static void guaranteed(GameTestHelper h,SiftingRecipe r,Item item,int count){
        int actual=r.results().stream().filter(d->d.item()==item&&d.chance()==100).mapToInt(SiftingRecipe.Drop::count).sum();
        h.assertTrue(actual==count,"wrong guaranteed amount of "+item+" for "+r.input()+" / "+r.mesh()+": "+actual);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void meshUpgradeCraftsRequireThePreviousFrameAndAllMaterials(GameTestHelper h){
        var level=h.getLevel();var manager=level.getRecipeManager();
        var materials=List.of(AdvancedWorksGameTests.item("create:iron_sheet"),
                AdvancedWorksGameTests.item("create:copper_sheet"),AdvancedWorksGameTests.item("create:brass_sheet"),
                AdvancedWorksGameTests.item("create:golden_sheet"),Items.DIAMOND,item("netherite_sheet"));
        for(int tier=1;tier<TIERS.size();tier++){
            var kind=TIERS.get(tier);var material=materials.get(tier-1);
            h.assertTrue(material!=Items.AIR,"mesh upgrade material is not registered");
            var slots=net.minecraft.core.NonNullList.withSize(9,ItemStack.EMPTY);
            slots.set(1,new ItemStack(material));slots.set(4,TIERS.get(tier-1).sample());slots.set(7,new ItemStack(material));
            if(kind==RefineryMesh.BRASS){slots.set(3,new ItemStack(Items.QUARTZ));slots.set(5,new ItemStack(Items.QUARTZ));}
            if(kind==RefineryMesh.DIAMOND){slots.set(3,new ItemStack(Items.DIAMOND));slots.set(5,new ItemStack(Items.DIAMOND));}
            var grid=CraftingInput.of(3,3,slots);var craft=manager.getRecipeFor(RecipeType.CRAFTING,grid,level);
            h.assertTrue(craft.isPresent(),"loaded upgrade does not accept its complete material cost: "+kind);
            var out=craft.orElseThrow().value().assemble(grid,level.registryAccess());
            h.assertTrue(out.is(kind.sample().getItem())&&out.getCount()==1,"upgrade crafted the wrong mesh or extra copies");
            h.assertTrue(craft.get().value().getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty),"upgrade returned the old frame or paid material");
            slots.set(4,tier==1?RefineryMesh.IRON.sample():RefineryMesh.FIBER.sample());
            h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING,CraftingInput.of(3,3,slots),level).isEmpty(),"wrong or skipped frame bypassed "+kind+" progression");
            slots.set(4,TIERS.get(tier-1).sample());slots.set(7,ItemStack.EMPTY);
            h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING,CraftingInput.of(3,3,slots),level).isEmpty(),"incomplete material cost bought "+kind);
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void loadedMeshLadderRetainsEveryEarlierDropAndItsChance(GameTestHelper h){
        for(var feed:FEEDS){
            SiftingRecipe previous=null;
            for(var kind:TIERS){
                var r=recipe(h,feed,kind);
                h.assertTrue(r.results().stream().noneMatch(drop->drop.item()==FoldstoneContent.GRAIN.get()),
                        "hand-only grain leaked into a powered screen recipe");
                if(previous!=null)for(var drop:previous.results())
                    h.assertTrue(r.results().contains(drop),kind+" lost "+drop+" from "+feed);
                h.assertTrue(r.results().size()<=SiftingRecipe.MAX_RESULTS,"recipe exceeds supported output capacity");
                h.assertTrue(r.results().stream().noneMatch(d->d.item()==Items.DIAMOND||d.item()==Items.BLAZE_ROD
                        ||d.item()==Items.NETHERITE_SCRAP||d.item()==Items.ENDER_PEARL),"mesh bypasses a later resource route");
                previous=r;
            }
            guaranteed(h,recipe(h,feed,RefineryMesh.IRON),item("tin_fines"),1);
            guaranteed(h,recipe(h,feed,RefineryMesh.COPPER),item("luminous_grit"),feed==Items.SAND?2:1);
            guaranteed(h,recipe(h,feed,RefineryMesh.BRASS),item("lapis_concentrate"),1);
            guaranteed(h,recipe(h,feed,RefineryMesh.GOLD),item("gold_fines"),1);
            guaranteed(h,recipe(h,feed,RefineryMesh.DIAMOND),Items.AMETHYST_SHARD,1);
            // Netherite adds one rare roll on gravel only (#430); sand and cobble keep Diamond's exact results.
            var netherite=recipe(h,feed,RefineryMesh.NETHERITE).results();var diamond=recipe(h,feed,RefineryMesh.DIAMOND).results();
            var fleck=new SiftingRecipe.Drop(item("netherite_fleck"),1,1);
            h.assertTrue(feed==Items.GRAVEL?netherite.size()==diamond.size()+1&&netherite.getLast().equals(fleck):netherite.equals(diamond),
                    "netherite "+feed+" results are not Diamond's plus the gravel fleck: "+netherite);
        }
        var first=recipe(h,Items.COBBLESTONE,RefineryMesh.FIBER);
        h.assertTrue(first.results().size()==2,"first cobble assay gained an early specialty");
        guaranteed(h,first,Items.ANDESITE,1);guaranteed(h,first,Items.IRON_NUGGET,1);
        guaranteed(h,recipe(h,Items.SAND,RefineryMesh.FIBER),item("quartz_chips"),2);
        guaranteed(h,recipe(h,Items.SAND,RefineryMesh.FIBER),item("clay_dust"),1);
        guaranteed(h,recipe(h,Items.GRAVEL,RefineryMesh.FIBER),item("quartz_chips"),1);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void aHandfulOfSandEarnsTheSampleSheetWithoutARefinery(GameTestHelper h){
        var stream=makeRiver(h);var p=actor(h,stream);
        CommissionRewardGameTests.login(p);
        var team=CommissionRewardGameTests.team(p);
        var card=CommissionRewardGameTests.quest("quarryworks.coarse_sample");
        var refinery=CommissionRewardGameTests.quest("quarryworks.made_refinery");
        h.assertTrue(card.isVisible(team)&&team.canStartTasks(card)&&!team.isCompleted(card),
                "fresh hand sifter must see an unearned sample");
        h.onEachTick(()->TickEvent.PLAYER_POST.invoker().tick(p));
        h.startSequence().thenWaitUntil(()->h.assertTrue(h.getLevel().getFluidState(stream).getFlow(h.getLevel(),stream)
                .horizontalDistanceSqr()>.01,"waiting for real horizontal flow"))
        .thenExecute(()->{
            p.setItemInHand(MAIN,RefineryMesh.FIBER.sample());
            p.setItemInHand(OFF,new ItemStack(Items.SAND,4));
            use(p);
            var chips=item("quartz_chips");
            h.assertTrue(p.getOffhandItem().isEmpty()&&p.getInventory().countItem(chips)>=2,"sand rinse did not pay chips");
            // Deliver the inventory notification for the actual payout on the synthetic player's connection.
            int slot=p.getInventory().findSlotMatchingItem(new ItemStack(chips));
            h.assertTrue(slot>=0,"missing sample stack");
            CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),p.getInventory().getItem(slot));
        }).thenWaitUntil(()->h.assertTrue(team.isCompleted(card),"waiting for the FTB quartz sample"))
        .thenExecute(()->{
            h.assertTrue(!team.isCompleted(refinery)&&Copperline.has(p,"assay/first_quartz_chips")
                    &&Copperline.has(p,"quarry/first_hand_sift"),"hand route lost its facts or credited the refinery");
            CommissionRewardGameTests.claimOnce(h,p,new CommissionRewardGameTests.Supply(
                    "quarryworks.coarse_sample","quarry_sieve_sheet",CopperlineGameTests.sheet(),1));
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void everyHandMeshPaysFourOfEachFeedAndKeepsItsGuaranteedProducts(GameTestHelper h){
        river(h,stream->{
            for(var kind:TIERS)for(var feed:FEEDS){
                var p=actor(h,stream);var named=kind.sample();
                named.set(DataComponents.CUSTOM_NAME,Component.literal("Reusable "+kind.label()+" sieve"));
                var before=named.copy();p.setItemInHand(MAIN,named);p.setItemInHand(OFF,new ItemStack(feed,6));
                use(p);
                h.assertTrue(p.getOffhandItem().is(feed)&&p.getOffhandItem().getCount()==2,
                        "did not pay exactly four "+feed+" with "+kind);
                h.assertTrue(ItemStack.matches(p.getMainHandItem(),before),"hand sifting altered the physical mesh");
                for(var drop:recipe(h,feed,kind).results())if(drop.chance()==100)
                    h.assertTrue(p.getInventory().countItem(drop.item())>=drop.count(),kind+" omitted "+drop.item()+" from "+feed);
                for(var other:TIERS)h.assertTrue(p.getCooldowns().isOnCooldown(other.sample().getItem()),"missing shared cooldown for "+other);
                h.assertTrue(MiningSkill.marks(p)==2&&Copperline.has(p,"quarry/first_hand_sift"),"paid assay omitted practice/journal receipt");
                h.assertTrue(p.getInventory().countItem(FoldstoneContent.GRAIN.get())==1&&FoldstoneContent.discovered(p)
                        &&Copperline.has(p,FoldstoneContent.DISCOVERY),"first paid "+feed+" with "+kind+" did not deliver one grain");
                use(p);h.assertTrue(p.getOffhandItem().getCount()==2&&MiningSkill.marks(p)==2,"repeat use during cooldown paid again");
            }
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void changingMeshCannotSkipTheHandSiftingCooldown(GameTestHelper h){
        river(h,stream->{
            var p=actor(h,stream);p.setItemInHand(MAIN,RefineryMesh.FIBER.sample());p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,12));
            use(p);p.setItemInHand(MAIN,RefineryMesh.DIAMOND.sample());use(p);
            h.assertTrue(p.getOffhandItem().getCount()==8&&MiningSkill.marks(p)==2,"swapping to diamond skipped cooldown");
            for(int i=0;i<39;i++)p.getCooldowns().tick();use(p);
            h.assertTrue(p.getOffhandItem().getCount()==8,"second material finished the rinse too soon");
            p.getCooldowns().tick();use(p);
            h.assertTrue(p.getOffhandItem().getCount()==4&&MiningSkill.marks(p)==4
                    &&p.getInventory().countItem(Items.AMETHYST_SHARD)>=1,"diamond mesh did not resume after the shared rinse");
        });
    }

    static ItemStack belt(ServerPlayer p){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0,belt);
        return belt;
    }
    private static CountedTableDrawer stock(ServerPlayer p,ItemStack belt){return BeltContent.storage(BeltContent.read(belt),p.registryAccess());}
    private static void add(ServerPlayer p,ItemStack belt,ItemStack feed){
        var data=BeltContent.read(belt);var stock=BeltContent.storage(data,p.registryAccess());
        if(!BeltContent.insert(stock,feed).isEmpty())throw new IllegalStateException("fixture storage full");
        BeltContent.saveStorage(belt,data,stock,p.registryAccess());
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void selectedSandAndGravelUseOnlyMatchingBeltStockAtomically(GameTestHelper h){
        river(h,stream->{
            var p=actor(h,stream);var belt=belt(p);p.setItemInHand(MAIN,RefineryMesh.FIBER.sample());
            add(p,belt,new ItemStack(Items.COBBLESTONE,16));add(p,belt,new ItemStack(Items.GRAVEL,16));add(p,belt,new ItemStack(Items.SAND));
            p.setItemInHand(OFF,new ItemStack(Items.SAND,2));var before=belt.copy();use(p);
            h.assertTrue(ItemStack.matches(belt,before)&&p.getOffhandItem().getCount()==2&&MiningSkill.marks(p)==0,
                    "short sand handful partially paid or substituted cobble/gravel");
            add(p,belt,new ItemStack(Items.SAND));use(p);var after=stock(p,belt);
            h.assertTrue(p.getOffhandItem().isEmpty()&&after.typeCount(Items.SAND)==0&&after.typeCount(Items.COBBLESTONE)==16
                    &&after.typeCount(Items.GRAVEL)==16&&after.typeCount(item("quartz_chips"))==2
                    &&after.typeCount(item("clay_dust"))==1,"selected sand used wrong stock or wrong feed's yield");
            ready(p);p.setItemInHand(OFF,new ItemStack(Items.GRAVEL,2));use(p);after=stock(p,belt);
            h.assertTrue(p.getOffhandItem().isEmpty()&&after.typeCount(Items.GRAVEL)==14&&after.typeCount(Items.COBBLESTONE)==16
                    &&after.typeCount(item("quartz_chips"))==3,"selected gravel did not use hand-first matching belt stock");
            ready(p);use(p);after=stock(p,belt);
            h.assertTrue(after.typeCount(Items.COBBLESTONE)==12&&after.typeCount(Items.GRAVEL)==14
                    &&after.typeCount(Items.ANDESITE)==1&&after.typeCount(Items.IRON_NUGGET)==1,
                    "belt-only fallback did not retain cobble-first selection");
        });
    }

    @GameTest(template="test_room",timeoutTicks=220)
    public static void beltOnlySandAndGravelWorkWithoutCobblestone(GameTestHelper h){
        river(h,stream->{
            var p=actor(h,stream);var belt=belt(p);p.setItemInHand(MAIN,RefineryMesh.GOLD.sample());
            add(p,belt,new ItemStack(Items.SAND,4));add(p,belt,new ItemStack(Items.GRAVEL,4));
            use(p);var after=stock(p,belt);
            h.assertTrue(after.typeCount(Items.SAND)==0&&after.typeCount(Items.GRAVEL)==4
                    &&after.typeCount(item("quartz_chips"))==2&&after.typeCount(item("gold_fines"))>=1,"belt-only sand did not pay gold mesh");
            ready(p);use(p);after=stock(p,belt);
            h.assertTrue(after.typeCount(Items.GRAVEL)==0&&after.typeCount(item("quartz_chips"))==3
                    &&after.typeCount(item("gold_fines"))>=2&&MiningSkill.marks(p)==4,"belt-only gravel did not pay next eligible feed");
        });
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void everyMeshGuardsSandAndGravelFromOffhandPlacement(GameTestHelper h){
        var level=h.getLevel();var floor=h.absolutePos(new BlockPos(3,15,3));level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        var hit=new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false);
        for(var kind:TIERS)for(var feed:FEEDS){
            var p=RollCrusherGameTests.actor(level);p.setPos(floor.getX()+2.5,floor.getY()+1,floor.getZ()+.5);
            p.setItemInHand(MAIN,kind.sample());p.setItemInHand(OFF,new ItemStack(feed,8));
            for(int attempt=0;attempt<2;attempt++){
                if(attempt==1)p.getCooldowns().addCooldown(p.getMainHandItem().getItem(),40);
                p.gameMode.useItemOn(p,level,p.getOffhandItem(),OFF,hit);
                h.assertTrue(level.isEmptyBlock(floor.above())&&p.getOffhandItem().getCount()==8,"fallback placed "+feed+" while holding "+kind);
            }
            p.setItemInHand(MAIN,ItemStack.EMPTY);p.gameMode.useItemOn(p,level,p.getOffhandItem(),OFF,hit);
            h.assertTrue(!level.isEmptyBlock(floor.above())&&p.getOffhandItem().getCount()==7,"putting mesh away did not restore ordinary placement");
            level.setBlockAndUpdate(floor.above(),Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }
}
