package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Netherite Mesh (#430): Diamond's results plus a rare gravel fleck, nine of which craft one Ancient Debris. The
 * upgrade craft and paid hand use are covered with every other tier in {@link CumulativeHandSiftingGameTests}.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class NetheriteMeshGameTests {
    private static ItemStack fleck(int count){return new ItemStack(RefinerContent.NETHERITE_FLECK.get(),count);}
    private static CraftingInput grid(int flecks){
        var slots=NonNullList.withSize(9,ItemStack.EMPTY);
        for(int i=0;i<flecks;i++)slots.set(i,fleck(1));
        return CraftingInput.of(3,3,slots);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void nineFlecksCraftOneAncientDebris(GameTestHelper h){
        var level=h.getLevel();var manager=level.getRecipeManager();
        var full=grid(9);var craft=manager.getRecipeFor(RecipeType.CRAFTING,full,level);
        h.assertTrue(craft.isPresent(),"nine Netherite Flecks craft nothing");
        var out=craft.orElseThrow().value().assemble(full,level.registryAccess());
        h.assertTrue(out.is(Items.ANCIENT_DEBRIS)&&out.getCount()==1,"nine flecks made "+out);
        h.assertTrue(craft.get().value().getRemainingItems(full).stream().allMatch(ItemStack::isEmpty),"the debris craft left flecks behind");
        h.assertTrue(manager.getRecipeFor(RecipeType.CRAFTING,grid(8),level).isEmpty(),"eight flecks already make debris");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void gravelFindsAFleckInAboutOneRollInAHundredAndMasteryCanDoubleIt(GameTestHelper h){
        var level=h.getLevel();var mesh=RefineryMesh.NETHERITE.sample();
        for(var feed:List.of(Items.COBBLESTONE,Items.SAND))
            h.assertTrue(SiftingRecipe.find(level,new ItemStack(feed),mesh).orElseThrow().value().results().stream()
                    .noneMatch(d->d.item()==RefinerContent.NETHERITE_FLECK.get()),"a Netherite "+feed+" rinse can find a fleck");
        var gravel=SiftingRecipe.find(level,new ItemStack(Items.GRAVEL),mesh).orElseThrow().value();
        // A fixed seed keeps the count exact from run to run; the bounds only check the rate is about one in a hundred.
        var random=RandomSource.create(430);int found=0,uranium=0;
        for(int roll=0;roll<4000;roll++)for(var stack:gravel.roll(random)){
            if(stack.is(RefinerContent.NETHERITE_FLECK.get()))found+=stack.getCount();
            if(stack.is(CompactReactorContent.FLECK.get()))uranium+=stack.getCount();
        }
        h.assertTrue(found>=15&&found<=70,"4,000 Netherite gravel rolls found "+found+" flecks, not about 40");
        h.assertTrue(uranium>=40&&uranium<=125,"the Netherite Mesh lost Diamond's uranium roll: "+uranium+" in 4,000");
        // Quarry and Streamcraft Mastery give each hand-sifted item a chance of a second; at the cap a fleck always doubles.
        h.assertTrue(PassiveSkillEffects.richer(random,fleck(1),1.0).getCount()==2,"mastery did not double a hand-sifted fleck");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void netheritePartsSurviveFireAndLava(GameTestHelper h){
        h.assertTrue(RefineryMesh.NETHERITE.sample().has(DataComponents.FIRE_RESISTANT),"the Netherite Mesh burns");
        h.assertTrue(fleck(1).has(DataComponents.FIRE_RESISTANT),"a Netherite Fleck burns");
        h.assertTrue(!RefineryMesh.DIAMOND.sample().has(DataComponents.FIRE_RESISTANT),"fire resistance spread to the other meshes");
        h.succeed();
    }

    /** Every recipe from the first Fiber Mesh to a netherite ingot, by the route the mesh opens. */
    private static final List<String> ROUTE=List.of("coppermine:fiber_mesh","coppermine:iron_mesh","coppermine:copper_mesh",
            "coppermine:brass_mesh","coppermine:gold_mesh","coppermine:diamond_mesh","coppermine:pressing/netherite_sheet",
            "coppermine:netherite_mesh","coppermine:sifting/netherite_mesh","coppermine:ancient_debris_from_flecks",
            "minecraft:netherite_scrap","minecraft:netherite_ingot");

    /** One recipe and one rate everywhere (#430): no profile's recipe pack replaces any step of the route. */
    @GameTest(template="test_room",timeoutTicks=40)
    public static void theNetheriteRouteIsTheSameInEveryProfile(GameTestHelper h) throws Exception {
        var manager=h.getLevel().getRecipeManager();
        for(var id:ROUTE)h.assertTrue(manager.byKey(ResourceLocation.parse(id)).isPresent(),"the route's "+id+" recipe is not loaded");
        for(var mode:IndustrialProfile.values()){
            if(mode==IndustrialProfile.NORMAL)continue; // Normal is the base data and adds no profile pack
            try(var pack=IndustrialRecipePack.pack(mode).open()){
                for(var id:ROUTE){
                    var key=ResourceLocation.parse(id);
                    h.assertTrue(pack.getResource(PackType.SERVER_DATA,key.withPath("recipe/"+key.getPath()+".json"))==null,
                            mode.id()+" replaces the route's "+id+" recipe");
                }
            }
        }
        h.succeed();
    }

    /** A Netherite Mesh line runs unattended to scrap: the refinery packs nine flecks into debris and its kiln fires it. */
    @GameTest(template="test_room",timeoutTicks=1200)
    public static void anAdvancedRefineryPacksFlecksAndFiresTheDebrisToScrap(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),128);
        plant.cobbleEnabled=plant.deepslateEnabled=false;
        var table=plant.table();
        AdvancedWorksGameTests.put(table,"coppermine:netherite_fleck",19);
        h.succeedWhen(()->{
            h.assertTrue(table.countItem(Items.NETHERITE_SCRAP)==2&&table.countItem(Items.ANCIENT_DEBRIS)==0,
                    "waiting for two scrap, have "+table.countItem(Items.NETHERITE_SCRAP)+" · "+plant.status());
            h.assertTrue(table.countItem(RefinerContent.NETHERITE_FLECK.get())==1,"the odd fleck was spent or lost");
        });
    }

    /** Refine fires Ancient Debris whatever its source (#430 owner decision): debris the player stores is no exception. */
    @GameTest(template="test_room",timeoutTicks=1200)
    public static void refineFiresDebrisThePlayerStoredToo(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),128);
        plant.cobbleEnabled=plant.deepslateEnabled=false;
        var table=plant.table();
        AdvancedWorksGameTests.put(table,"minecraft:ancient_debris",2);
        h.succeedWhen(()->h.assertTrue(table.countItem(Items.NETHERITE_SCRAP)==2&&table.countItem(Items.ANCIENT_DEBRIS)==0,
                "waiting for the stored debris to fire, have "+table.countItem(Items.NETHERITE_SCRAP)+" scrap · "+plant.status()));
    }

    /** With Refine paused, stored debris and flecks stay as they are; resuming the same plant then fires them. */
    @GameTest(template="test_room",timeoutTicks=2000)
    public static void pausedRefineLeavesStoredDebrisAndFlecksAlone(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(3,2,3),128);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        var table=plant.table();
        AdvancedWorksGameTests.put(table,"minecraft:ancient_debris",2);
        AdvancedWorksGameTests.put(table,"coppermine:netherite_fleck",9);
        h.runAtTickTime(800,()->{
            h.assertTrue(table.countItem(Items.ANCIENT_DEBRIS)==2&&table.countItem(RefinerContent.NETHERITE_FLECK.get())==9
                    &&table.countItem(Items.NETHERITE_SCRAP)==0,"paused Refine touched stored debris or flecks · "+plant.status());
            plant.refiningEnabled=true;
        });
        h.runAtTickTime(801,()->h.succeedWhen(()->h.assertTrue(table.countItem(Items.NETHERITE_SCRAP)==3
                &&table.countItem(Items.ANCIENT_DEBRIS)==0&&table.countItem(RefinerContent.NETHERITE_FLECK.get())==0,
                "resumed Refine has not fired everything yet, have "+table.countItem(Items.NETHERITE_SCRAP)+" scrap · "+plant.status())));
    }
}
