package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.*;

/**
 * The Omni-Tool: one tool that mines as pickaxe, axe and shovel, levels each function by use, is never destroyed,
 * mends with its core material anywhere, develops at the Toolmaking Module, and keeps all of it through repair,
 * storage, packing and golems.
 */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class OmniToolGameTests {
    static ItemStack fresh(){var s=new ItemStack(ToolmakingContent.OMNI_TOOL.get());OmniTool.identify(s);OmniTool.refresh(s);return s;}
    static ServerPlayer smith(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Smith"));
        var at=h.absolutePos(new BlockPos(1,2,1));p.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);return p;
    }
    static ItemStack withXp(ItemStack s,OmniTool.Function f,long xp){
        var out=s.copy();out.set(ToolmakingContent.OMNI_XP.get(),OmniTool.experience(s).add(f,xp));OmniTool.refresh(out);return out;
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void itMinesAsPickaxeAxeAndShovelAtItsCoresTier(GameTestHelper h){
        var s=fresh();
        h.assertTrue(s.getMaxStackSize()==1&&s.getMaxDamage()==180&&OmniTool.core(s)==Items.COPPER_INGOT,"a fresh tool is a copper core: "+s.getMaxDamage());
        h.assertTrue(s.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState())&&!s.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()),"copper mines at stone tier");
        h.assertTrue(s.isCorrectToolForDrops(Blocks.OAK_LOG.defaultBlockState())&&s.getDestroySpeed(Blocks.DIRT.defaultBlockState())==4.5f&&s.getDestroySpeed(Blocks.STONE.defaultBlockState())==4.5f,"pick, axe and shovel at once");
        h.assertTrue(s.is(ItemTags.PICKAXES)&&s.is(ItemTags.AXES)&&s.is(ItemTags.SHOVELS)&&!s.is(ItemTags.HOES),"vanilla tool tags");
        h.assertTrue(s.canPerformAction(ItemAbilities.PICKAXE_DIG)&&!s.canPerformAction(ItemAbilities.AXE_STRIP)&&!s.canPerformAction(ItemAbilities.HOE_TILL),"no right-click action until a mode is chosen");
        h.assertTrue(s.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc&&tc.getKey().equals("item.mycraft.omni_tool.named"),"name "+s.getHoverName());
        var l=h.getLevel();var enchantments=l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for(var e:List.of(Enchantments.EFFICIENCY,Enchantments.UNBREAKING,Enchantments.FORTUNE,Enchantments.SILK_TOUCH,Enchantments.MENDING))
            h.assertTrue(s.supportsEnchantment(enchantments.getOrThrow(e)),"cannot take "+e.location());
        h.assertTrue(s.isEnchantable()&&s.getItem().getEnchantmentValue(s)==12,"enchantability "+s.getItem().getEnchantmentValue(s));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void wearStopsAtTheLastPointAndTheWornToolDoesNothing(GameTestHelper h){
        var p=smith(h);var s=fresh();p.setItemSlot(EquipmentSlot.MAINHAND,s);
        p.getMainHandItem().hurtAndBreak(10_000,p,EquipmentSlot.MAINHAND);
        var worn=p.getMainHandItem();
        h.assertTrue(worn.is(ToolmakingContent.OMNI_TOOL.get())&&worn.getDamageValue()==worn.getMaxDamage()-1&&OmniTool.broken(worn),"the tool broke or did not wear: "+worn+" "+worn.getDamageValue());
        h.assertTrue(worn.getDestroySpeed(Blocks.STONE.defaultBlockState())==1f&&!worn.isCorrectToolForDrops(Blocks.STONE.defaultBlockState()),"a worn-out tool still mines");
        h.assertTrue(!worn.canPerformAction(ItemAbilities.PICKAXE_DIG),"a worn-out tool still acts");
        worn.hurtAndBreak(5,p,EquipmentSlot.MAINHAND);
        h.assertTrue(!p.getMainHandItem().isEmpty()&&p.getMainHandItem().getDamageValue()==worn.getMaxDamage()-1,"more wear destroyed it");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void theRepairRecipeMendsInProportionAndKeepsEverything(GameTestHelper h){
        var l=h.getLevel();var rm=l.getRecipeManager();
        var s=withXp(fresh(),OmniTool.Function.MINING,500);
        s=OmniTool.invest(s,Items.GOLD_INGOT);
        s.set(DataComponents.CUSTOM_NAME,Component.literal("Old Faithful"));
        s.enchant(l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY),2);
        s.setDamageValue(s.getMaxDamage()-1);
        int per=OmniTool.repairPer(s),need=OmniTool.repairUnits(s);
        h.assertTrue(need==4,"a worn-out tool takes four units at a quarter each: "+need);
        var two=CraftingInput.of(3,3,List.of(s,new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY));
        var match=rm.getRecipeFor(RecipeType.CRAFTING,two,l);
        h.assertTrue(match.isPresent()&&match.get().value() instanceof OmniRepairRecipe,"no repair recipe for the tool and two copper");
        var out=match.get().value().assemble(two,l.registryAccess());
        h.assertTrue(out.getDamageValue()==s.getDamageValue()-2*per,"two units should restore two quarters: "+out.getDamageValue());
        for(var c:List.of(ToolmakingContent.OMNI_ID.get(),ToolmakingContent.OMNI_XP.get(),ToolmakingContent.OMNI_UPGRADES.get(),ToolmakingContent.OMNI_CORE.get(),DataComponents.CUSTOM_NAME,DataComponents.ENCHANTMENTS))
            h.assertTrue(java.util.Objects.equals(out.get(c),s.get(c)),"repair lost "+c);
        h.assertTrue(!OmniTool.broken(out)&&out.getDestroySpeed(Blocks.STONE.defaultBlockState())>1f,"a mended tool should work again");
        var five=CraftingInput.of(3,3,List.of(s,new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY));
        h.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,five,l).isEmpty(),"a fifth, unneeded unit was accepted");
        var wrong=CraftingInput.of(2,1,List.of(s,new ItemStack(Items.IRON_INGOT)));
        h.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,wrong,l).isEmpty(),"iron mended a copper-core tool");
        var other=fresh();other.setDamageValue(10);
        var merge=CraftingInput.of(2,1,List.of(s,other));
        h.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,merge,l).isEmpty(),"two tools merged in a crafting grid, losing one");
        h.assertTrue(s.getItem().isValidRepairItem(s,new ItemStack(Items.COPPER_INGOT))&&!s.getItem().isValidRepairItem(s,new ItemStack(Items.IRON_INGOT)),"anvil repair material");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void useTeachesEachFunctionAndItsLevelMakesItFaster(GameTestHelper h){
        var l=h.getLevel();var p=smith(h);var s=fresh();p.setItemSlot(EquipmentSlot.MAINHAND,s);
        var at=h.absolutePos(new BlockPos(2,2,2));
        for(int i=0;i<30;i++){l.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());p.getMainHandItem().mineBlock(l,Blocks.STONE.defaultBlockState(),at,p);}
        var t=p.getMainHandItem();
        h.assertTrue(OmniTool.experience(t).get(OmniTool.Function.MINING)==30&&OmniTool.level(t,OmniTool.Function.MINING)==1,"thirty stone should be mining level 1: "+OmniTool.experience(t));
        h.assertTrue(OmniTool.experience(t).get(OmniTool.Function.WOODCUTTING)==0,"mining taught woodcutting");
        h.assertTrue(t.getDestroySpeed(Blocks.STONE.defaultBlockState())>4.5f&&t.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState())==4.5f,"only mining should be faster");
        // A player-placed block teaches nothing, as for the skills.
        MiningSkill.markPlaced(l,at);
        p.getMainHandItem().mineBlock(l,Blocks.STONE.defaultBlockState(),at,p);
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.MINING)==30,"a placed block taught the tool");
        // Logs teach woodcutting at the harvest skill's value...
        var at2=at.east();
        l.setBlockAndUpdate(at2,Blocks.OAK_LOG.defaultBlockState());p.getMainHandItem().mineBlock(l,Blocks.OAK_LOG.defaultBlockState(),at2,p);
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING)==2,"a log should teach two woodcutting");
        // ...and skill in the hands teaches more: a Harvest rank 6 player half as much again.
        Copperline.child(Copperline.data(p),"Harvest").putLong("Marks",HarvestSkill.START[5]);
        l.setBlockAndUpdate(at2,Blocks.OAK_LOG.defaultBlockState());p.getMainHandItem().mineBlock(l,Blocks.OAK_LOG.defaultBlockState(),at2,p);
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING)==5,"rank 6 should teach three for a log: "+OmniTool.experience(p.getMainHandItem()));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void rightClickActsOnlyInTheChosenMode(GameTestHelper h){
        var l=h.getLevel();var p=smith(h);p.setItemSlot(EquipmentSlot.MAINHAND,fresh());
        var log=h.absolutePos(new BlockPos(2,2,2));l.setBlockAndUpdate(log,Blocks.OAK_LOG.defaultBlockState());
        var hit=new BlockHitResult(Vec3.atCenterOf(log),Direction.UP,log,false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(l.getBlockState(log).is(Blocks.OAK_LOG),"stripped in mining mode");
        // Crouch-use in the air cycles: mine -> strip -> path -> mine (no till or shear until added).
        p.gameMode.useItem(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND);
        h.assertTrue(OmniTool.mode(p.getMainHandItem())==OmniTool.Mode.STRIP,"mode "+OmniTool.mode(p.getMainHandItem()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(l.getBlockState(log).is(Blocks.STRIPPED_OAK_LOG),"strip mode did not strip");
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING)==1&&p.getMainHandItem().getDamageValue()==1,"stripping should teach and wear: "+OmniTool.experience(p.getMainHandItem()));
        p.gameMode.useItem(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND);
        var grass=log.east();l.setBlockAndUpdate(grass,Blocks.GRASS_BLOCK.defaultBlockState());
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(grass),Direction.UP,grass,false));
        h.assertTrue(OmniTool.mode(p.getMainHandItem())==OmniTool.Mode.PATH&&l.getBlockState(grass).is(Blocks.DIRT_PATH),"path mode did not make a path");
        p.gameMode.useItem(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND);
        h.assertTrue(OmniTool.mode(p.getMainHandItem())==OmniTool.Mode.WRENCH,"till and shear should be skipped until added: "+OmniTool.mode(p.getMainHandItem()));
        h.assertTrue(OmniTool.nextMode(p.getMainHandItem())==OmniTool.Mode.MINE,"wrench should cycle back to mine");
        var tiller=OmniTool.add(fresh(),OmniTool.Function.TILLING);
        h.assertTrue(OmniTool.nextMode(withMode(tiller,OmniTool.Mode.PATH))==OmniTool.Mode.TILL&&OmniTool.nextMode(withMode(tiller,OmniTool.Mode.TILL))==OmniTool.Mode.WRENCH,
            "a tool with tilling should offer till after path, and no shear");
        h.assertTrue(withMode(tiller,OmniTool.Mode.TILL).canPerformAction(ItemAbilities.HOE_TILL)&&tiller.canPerformAction(ItemAbilities.HOE_DIG),"tilling added");
        h.succeed();
    }
    static ItemStack withMode(ItemStack s,OmniTool.Mode m){var out=s.copy();out.set(ToolmakingContent.OMNI_MODE.get(),m);return out;}

    @GameTest(template="test_room",timeoutTicks=40)
    public static void theBenchInvestsWithFalloffReforgesTheCoreAndAddsFunctions(GameTestHelper h){
        var l=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var p=smith(h);var m=new ToolmakingMenu(1,p.getInventory(),t);
        var tool=fresh();var id=OmniTool.id(tool);
        m.getSlot(ToolmakingMenu.TOOL).set(tool);m.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,20));
        h.assertTrue(m.status()==ToolmakingMenu.INVEST&&m.detail()==1,"first iron should cost one: "+m.status()+"/"+m.detail());
        int[] costs={1,2,2,3};int left=20;int[] max=new int[5];max[0]=tool.getMaxDamage();
        for(int i=0;i<4;i++){
            var out=m.preview();
            m.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,p);
            left-=costs[i];var carried=m.getCarried();
            h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==left,"unit "+(i+1)+" should cost "+costs[i]+": left "+m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount());
            h.assertTrue(ItemStack.isSameItemSameComponents(carried,out),"took something else than the preview");
            max[i+1]=carried.getMaxDamage();m.setCarried(ItemStack.EMPTY);m.getSlot(ToolmakingMenu.TOOL).set(carried);
        }
        h.assertTrue(max[1]-max[0]>max[2]-max[1]&&max[2]-max[1]>=max[4]-max[3],"each unit should add less: "+java.util.Arrays.toString(max));
        var four=m.getSlot(ToolmakingMenu.TOOL).getItem();
        h.assertTrue(OmniTool.traits(four).contains(OmniMaterial.Trait.KEEN)&&OmniTool.core(four)==Items.COPPER_INGOT,"four iron bring Keen but no reforge without mining level");
        h.assertTrue(m.status()==ToolmakingMenu.CORE_NEEDS_LEVEL&&m.detail()==3,"the bench should say the core needs Mining 3: "+m.status()+"/"+m.detail());
        // Grown into it: the fifth iron reforges the core. Iron then mines diamond and mends the tool.
        m.getSlot(ToolmakingMenu.TOOL).set(withXp(four,OmniTool.Function.MINING,OmniTool.LEVELS[3]));
        h.assertTrue(m.status()==ToolmakingMenu.REFORGE,"status "+m.status());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,p);
        var iron=m.getCarried();m.setCarried(ItemStack.EMPTY);
        h.assertTrue(OmniTool.core(iron)==Items.IRON_INGOT&&iron.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())&&OmniTool.repairItem(iron)==Items.IRON_INGOT,"not reforged around iron");
        h.assertTrue(id.equals(OmniTool.id(iron))&&OmniTool.experience(iron).get(OmniTool.Function.MINING)==OmniTool.LEVELS[3],"the tool lost its identity or experience");
        // A hoe adds tilling for a player of Harvest rank 2.
        m.getSlot(ToolmakingMenu.TOOL).set(iron);m.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_HOE));
        h.assertTrue(m.status()==ToolmakingMenu.NEEDS_RANK&&m.detail()==2&&m.preview().isEmpty(),"a rank 1 player added tilling");
        Copperline.child(Copperline.data(p),"Harvest").putLong("Marks",HarvestSkill.START[1]);
        m.slotsChanged(m.getSlot(ToolmakingMenu.TOOL).container);
        h.assertTrue(m.status()==ToolmakingMenu.ADD_TILLING,"status "+m.status());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,p);
        var tiller=m.getCarried();m.setCarried(ItemStack.EMPTY);
        h.assertTrue(OmniTool.has(tiller,OmniTool.Function.TILLING)&&m.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"tilling not added or hoe not spent");
        // Its core material mends it, as many units as it needs.
        tiller.setDamageValue(tiller.getMaxDamage()-1);
        m.getSlot(ToolmakingMenu.TOOL).set(tiller);m.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,10));
        h.assertTrue(m.status()==ToolmakingMenu.REPAIR&&m.detail()==4&&m.preview().getDamageValue()==0,"repair "+m.status()+"/"+m.detail());
        m.removed(p);
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void toolsStayDistinctAndWholeThroughStorageAndPacking(GameTestHelper h){
        var l=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var a=withXp(fresh(),OmniTool.Function.MINING,100);var b=withXp(fresh(),OmniTool.Function.DIGGING,7);
        b.set(DataComponents.CUSTOM_NAME,Component.literal("Spade"));
        h.assertTrue(t.depositDrawer(-1,a.copy(),false).isEmpty()&&t.depositDrawer(-1,b.copy(),false).isEmpty(),"drawer refused a tool");
        h.assertTrue(t.countItem(ToolmakingContent.OMNI_TOOL.get())==2,"two tools should be counted");
        var back=List.of(t.withdrawDrawer(ProjectTableEntity.GRID,1,false),t.withdrawDrawer(ProjectTableEntity.GRID+1,1,false));
        h.assertTrue(back.stream().anyMatch(s->ItemStack.matches(s,a))&&back.stream().anyMatch(s->ItemStack.matches(s,b)),"the drawer changed or merged tools: "+back);
        // Saved and loaded, as when a world or a packed golem is.
        var saved=ItemStack.parseOptional(l.registryAccess(),(net.minecraft.nbt.CompoundTag)b.save(l.registryAccess()));
        h.assertTrue(ItemStack.matches(saved,b),"saving lost something: "+saved.getComponentsPatch());
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        g.tool.setStackInSlot(0,a.copy());
        var tag=g.saveCustomOnly(l.registryAccess());g.tool.setStackInSlot(0,ItemStack.EMPTY);g.loadCustomOnly(tag,l.registryAccess());
        h.assertTrue(ItemStack.matches(g.fittedTool(),a),"the golem's tool did not survive packing");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=600)
    public static void anArtisanMendsItsWornOutOmniToolAndKeepsUsingIt(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);
        var tool=fresh();var id=OmniTool.id(tool);tool.setDamageValue(tool.getMaxDamage()-1);
        g.tool.setStackInSlot(0,tool);
        AdvancedWorksGameTests.put(t,"minecraft:oak_log",4);AdvancedWorksGameTests.put(t,"minecraft:copper_ingot",4);
        t.depositDrawer(-1,new ItemStack(Items.IRON_AXE),false); // never taken in place of the worn tool
        g.select(new ItemStack(Items.STRIPPED_OAK_LOG),Copperline.id("strip/minecraft/stripped_oak_log"));
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.STRIPPED_OAK_LOG)==4,"waiting for stripped logs · "+g.status()+" · damage "+g.fittedTool().getDamageValue());
            var fitted=g.fittedTool();
            h.assertTrue(OmniTool.is(fitted)&&id.equals(OmniTool.id(fitted))&&!OmniTool.broken(fitted),"not the same, mended tool: "+fitted);
            h.assertTrue(OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING)==4,"golem use should teach woodcutting: "+OmniTool.experience(fitted));
            h.assertTrue(t.countItem(Items.IRON_AXE)==1&&g.toolChanges()==0,"it swapped the worn tool for the axe");
            h.assertTrue(t.countItem(Items.COPPER_INGOT)==0&&g.repairs()>=1,"mended with copper: "+t.countItem(Items.COPPER_INGOT)+" left, "+g.repairs()+" repairs");
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aGardenerUsesAnOmniToolWithTillingAsItsHoe(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,t);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        GardenGameTests.sow(crop,new ItemStack(Items.WHEAT_SEEDS));for(int i=0;i<4;i++)crop.boneMeal();
        var tiller=OmniTool.add(fresh(),OmniTool.Function.TILLING);var id=OmniTool.id(tiller);
        h.assertTrue(!g.tools.isItemValid(GardenerGolemEntity.HOE,fresh())&&g.tools.isItemValid(GardenerGolemEntity.HOE,tiller),"only a tool with tilling fits the hoe slot");
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,tiller);
        h.succeedWhen(()->{
            h.assertTrue(g.harvests()>=1,"waiting for a harvest · "+g.status());
            h.assertTrue(t.countItem(Items.WHEAT)>=2,"the tool should add a wheat: "+t.countItem(Items.WHEAT));
            var hoe=g.tools.getStackInSlot(GardenerGolemEntity.HOE);
            h.assertTrue(id.equals(OmniTool.id(hoe))&&OmniTool.experience(hoe).get(OmniTool.Function.TILLING)>=1,"tilling not learned: "+OmniTool.experience(hoe));
        });
    }
}
