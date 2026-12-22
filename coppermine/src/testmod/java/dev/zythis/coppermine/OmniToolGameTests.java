package dev.zythis.coppermine;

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
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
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
        h.assertTrue(s.canPerformAction(ItemAbilities.PICKAXE_DIG)&&!s.canPerformAction(ItemAbilities.AXE_STRIP)
            &&!s.canPerformAction(ItemAbilities.SHOVEL_FLATTEN)&&s.canPerformAction(ItemAbilities.SHOVEL_DOUSE)&&!s.canPerformAction(ItemAbilities.HOE_TILL)
            &&!s.canPerformAction(ItemAbilities.SHEARS_HARVEST),"smart right-click douses but never paths or strips (#400), and waits for added till/shear");
        h.assertTrue(s.getHoverName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc&&tc.getKey().equals("item.coppermine.omni_tool.named"),"name "+s.getHoverName());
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
        var nugget=new ItemStack(com.simibubi.create.AllItems.COPPER_NUGGET.get());
        var block=new ItemStack(Items.COPPER_BLOCK);
        var mixed=CraftingInput.of(3,1,List.of(s,new ItemStack(Items.COPPER_INGOT),nugget));
        var mended=rm.getRecipeFor(RecipeType.CRAFTING,mixed,l).orElseThrow().value().assemble(mixed,l.registryAccess());
        h.assertTrue(mended.getDamageValue()==s.getDamageValue()-per*10/9,"a nugget must be worth one ninth of an ingot");
        var blockPlan=ToolmakingMenu.plan(s,block.copyWithCount(3),null);
        h.assertTrue(blockPlan.materialUse()==1&&!blockPlan.result().isDamaged(),"block repair should take one block and fully mend the tool");
        var waste=CraftingInput.of(3,1,List.of(s,block,nugget));
        h.assertTrue(rm.getRecipeFor(RecipeType.CRAFTING,waste,l).isEmpty(),"block repair consumed an unnecessary nugget");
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
        // Saved explicit modes load as themselves again (#400); Smart's contextual right-click resolves turning, Shift-till, offhand fallback and wrenching.
        for(String savedName:new String[]{"mine","strip","path","till","shear","wrench","link","smart"}){
            var parsed=OmniTool.Mode.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,net.minecraft.nbt.StringTag.valueOf(savedName)).getOrThrow();
            h.assertTrue(parsed.getSerializedName().equals(savedName),"saved mode "+savedName+" loaded as "+parsed);
        }
        var l=h.getLevel();var p=smith(h);p.setItemSlot(EquipmentSlot.MAINHAND,fresh());
        var log=h.absolutePos(new BlockPos(2,2,2));
        l.setBlockAndUpdate(log,Blocks.OAK_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,Direction.Axis.X));
        var hit=new BlockHitResult(Vec3.atCenterOf(log),Direction.UP,log,false);
        // 1. Plain right-click turns a lying log with its bark on (#400): Smart never strips, and turning teaches no woodcutting.
        p.setShiftKeyDown(false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        h.assertTrue(l.getBlockState(log).is(Blocks.OAK_LOG)
            &&l.getBlockState(log).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS)==Direction.Axis.Z,
            "smart right-click stripped the log or did not turn it: "+l.getBlockState(log));
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING)==0&&p.getMainHandItem().getDamageValue()==0,
            "turning a log should neither teach woodcutting nor wear: "+OmniTool.experience(p.getMainHandItem()));
        // 2. Grass/dirt: Smart makes no paths (#400), crouched without TILLING or plain; Path mode does that.
        var grass=log.east();l.setBlockAndUpdate(grass,Blocks.GRASS_BLOCK.defaultBlockState());l.setBlockAndUpdate(grass.above(),Blocks.AIR.defaultBlockState());
        var grassHit=new BlockHitResult(Vec3.atCenterOf(grass),Direction.UP,grass,false);
        p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,grassHit);
        h.assertTrue(l.getBlockState(grass).is(Blocks.GRASS_BLOCK),"Shift-clicking grass without TILLING flattened it anyway");
        p.setShiftKeyDown(false);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,grassHit);
        h.assertTrue(l.getBlockState(grass).is(Blocks.GRASS_BLOCK)&&p.getMainHandItem().getDamageValue()==0,
            "plain Smart right-click on grass made a path or wore the tool: "+l.getBlockState(grass));
        // 3. Once TILLING is added, Shift + right-click tills grass into farmland.
        var tiller=OmniTool.add(p.getMainHandItem(),OmniTool.Function.TILLING);
        h.assertTrue(tiller.canPerformAction(ItemAbilities.HOE_TILL)&&tiller.canPerformAction(ItemAbilities.HOE_DIG),"tilling abilities missing");
        p.setItemSlot(EquipmentSlot.MAINHAND,tiller);
        p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,grassHit);
        h.assertTrue(l.getBlockState(grass).is(Blocks.FARMLAND),"Shift + right-click with TILLING did not till grass into farmland");
        // 4. Non-rotatable stone returns PASS so offhand torches still place normally.
        var stone=grass.east();l.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(stone.above(),Blocks.AIR.defaultBlockState());
        p.setShiftKeyDown(false);
        var stoneRes=p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(stone),Direction.UP,stone,false));
        h.assertTrue(!stoneRes.consumesAction(),"smart right-click consumed click on plain stone and would block offhand items");
        h.succeed();
    }
    static ItemStack withMode(ItemStack s,OmniTool.Mode m){var out=s.copy();out.set(ToolmakingContent.OMNI_MODE.get(),m);return out;}

    @GameTest(template="test_room",timeoutTicks=40)
    public static void theBenchInvestsWithFalloffReforgesTheCoreAndAddsFunctions(GameTestHelper h){
        var l=h.getLevel();var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));t.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var p=smith(h);var m=new ToolmakingMenu(1,p.getInventory(),t);p.containerMenu=m;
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
        // Four iron units are already invested. A sample chooses that core once the player earns Mining 3.
        m.getSlot(ToolmakingMenu.TOOL).set(withXp(four,OmniTool.Function.MINING,OmniTool.LEVELS[3]));
        h.assertTrue(m.status()==ToolmakingMenu.PREPAID_CORE,"status "+m.status());
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,p);
        var iron=m.getCarried();m.setCarried(ItemStack.EMPTY);
        h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==left&&OmniTool.upgrades(iron).units(Items.IRON_INGOT)==4,
            "prepaid reforge charged an extra investment");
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
    public static void coreChoiceAndFullInventoryPreserveToolAndMaterial(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);
        var p=bench.p;
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var m=new ToolmakingMenu(2,p.getInventory(),bench.table);
        p.containerMenu=m;
        var tool=fresh();
        var toolId=OmniTool.id(tool);
        tool.setDamageValue(1);
        m.getSlot(ToolmakingMenu.TOOL).set(tool);
        m.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,8));
        h.assertTrue(m.canChooseCoreWork()&&m.status()==ToolmakingMenu.REPAIR&&m.preview().getDamageValue()==0,
            "missing default repair");
        h.assertTrue(m.clickMenuButton(p,ToolmakingMenu.CHOOSE_INVEST)&&m.status()==ToolmakingMenu.INVEST,
            "bench forced a repair on a worn tool");
        h.assertTrue(m.clickMenuButton(p,ToolmakingMenu.CHOOSE_REPAIR)&&m.status()==ToolmakingMenu.REPAIR
            &&m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8,"preview spent metal");
        m.clickMenuButton(p,ToolmakingMenu.CHOOSE_INVEST);
        for(int slot=0;slot<36;slot++)p.getInventory().setItem(slot,new ItemStack(Items.COBBLESTONE,64));
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8
            &&ItemStack.matches(tool,m.getSlot(ToolmakingMenu.TOOL).getItem()),"full pack ate a material or tool");
        p.getInventory().setItem(0,ItemStack.EMPTY);
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        var delivered=p.getInventory().getItem(0);
        h.assertTrue(toolId.equals(OmniTool.id(delivered))&&delivered.getDamageValue()==1
            &&OmniTool.upgrades(delivered).units(Items.COPPER_INGOT)==4,"missing paid investment");
        h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty()&&m.preview().isEmpty(),"wrong payment");
        h.assertTrue(!m.getSlot(ToolmakingMenu.MATERIAL).mayPlace(delivered),"second tool accepted as a material");
        m.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,p);
        h.assertTrue(m.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"empty result charged again");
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
        g.configureProduction(ProductionSettings.CONTINUOUS);
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(Items.STRIPPED_OAK_LOG)==4,"waiting for stripped logs · "+g.status()+" · damage "+g.fittedTool().getDamageValue());
            var fitted=g.fittedTool();
            h.assertTrue(OmniTool.is(fitted)&&id.equals(OmniTool.id(fitted))&&!OmniTool.broken(fitted),"not the same, mended tool: "+fitted);
            h.assertTrue(OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING)==4,"golem use should teach woodcutting: "+OmniTool.experience(fitted));
            h.assertTrue(t.countItem(Items.IRON_AXE)==1&&g.toolChanges()==0,"it swapped the worn tool for the axe");
            h.assertTrue(t.countItem(Items.COPPER_INGOT)==0&&g.repairs()>=1,"mended with copper: "+t.countItem(Items.COPPER_INGOT)+" left, "+g.repairs()+" repairs");
        });
    }

    @GameTest(template="test_room",timeoutTicks=250)
    public static void artisanChoosesReachableOmniForStrippingOverItsMountedAxeAndWorkshopSaw(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var legacy=new ItemStack(Items.IRON_AXE);
        legacy.set(DataComponents.CUSTOM_NAME,Component.literal("The shop axe"));
        artisan.tool.setStackInSlot(0,legacy.copy());
        var chest=GolemReachGameTests.chest(h,artisan.getBlockPos().above());
        var omni=fresh();chest.setItem(0,omni.copy());
        table.depositDrawer(-1,com.simibubi.create.AllBlocks.MECHANICAL_SAW.asStack(),false);
        AdvancedWorksGameTests.put(table,"minecraft:oak_log",3);
        artisan.select(new ItemStack(Items.STRIPPED_OAK_LOG),Copperline.id("strip/minecraft/stripped_oak_log"));
        artisan.configureProduction(ProductionSettings.CONTINUOUS);
        h.succeedWhen(()->{
            h.assertTrue(table.countItem(Items.STRIPPED_OAK_LOG)==3,"waiting for shipping · "+artisan.status());
            var fitted=artisan.fittedTool();
            h.assertTrue(OmniTool.id(omni).equals(OmniTool.id(fitted))&&OmniTool.experience(fitted).get(OmniTool.Function.WOODCUTTING)==3,"wrong stripping tool or lost XP");
            h.assertTrue(chest.getItem(0).isEmpty()&&artisan.buffer().countItem(Items.IRON_AXE)==1
                    &&ItemStack.matches(legacy,artisan.buffer().drawerPreview(ProjectTableEntity.GRID))
                    &&table.countItem(com.simibubi.create.AllBlocks.MECHANICAL_SAW.get().asItem())==1,"tool exchange lost an item or its name");
        });
    }

    @GameTest(template="test_room",timeoutTicks=320)
    public static void artisanStowsAnUnrepairableToolThenReclaimsItWhenCoreStockArrives(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        var artisan=ArtisanGolemGameTests.artisan(h,table,Direction.NORTH);
        var chest=GolemReachGameTests.chest(h,artisan.getBlockPos().above());
        var tool=fresh();tool.setDamageValue(tool.getMaxDamage()-1);artisan.tool.setStackInSlot(0,tool.copy());
        table.depositDrawer(-1,new ItemStack(Items.IRON_AXE),false);
        AdvancedWorksGameTests.put(table,"minecraft:oak_log",1);
        artisan.select(new ItemStack(Items.STRIPPED_OAK_LOG),Copperline.id("strip/minecraft/stripped_oak_log"));
        artisan.configureProduction(ProductionSettings.CONTINUOUS);
        h.startSequence().thenWaitUntil(()->h.assertTrue(table.countItem(Items.STRIPPED_OAK_LOG)==1,"waiting for ordinary fallback · "+artisan.status()))
        .thenExecute(()->{
            h.assertTrue(artisan.fittedTool().is(Items.IRON_AXE)&&artisan.buffer().countItem(tool.getItem())==1,"worn Omni-Tool disappeared");
            chest.setItem(0,new ItemStack(Items.COPPER_INGOT));
        }).thenIdle(24).thenExecute(()->AdvancedWorksGameTests.put(table,"minecraft:oak_log",1))
        .thenWaitUntil(()->h.assertTrue(table.countItem(Items.STRIPPED_OAK_LOG)==2,"recovered strip order stalled · "+artisan.status()))
        .thenExecute(()->{
            var back=artisan.fittedTool();
            h.assertTrue(OmniTool.id(tool).equals(OmniTool.id(back))&&OmniTool.experience(back).get(OmniTool.Function.WOODCUTTING)==1
                    &&chest.getItem(0).isEmpty()&&artisan.buffer().countItem(Items.IRON_AXE)==1,"returned core was not spent on the original tool");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=380)
    public static void gardenerLearnsTwoPaidHeadsAndMendsOneWorkingOmniForBothPots(GameTestHelper h){
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));var g=GolemReachGameTests.gardener(h,table);
        var crop=GolemReachGameTests.cropPot(h,g.getBlockPos().east());
        var treePos=g.getBlockPos().west();h.getLevel().setBlockAndUpdate(treePos,GardenContent.TREE_POT.get().defaultBlockState());
        var tree=(GardenPotEntity)h.getLevel().getBlockEntity(treePos);
        GardenGameTests.sow(crop,new ItemStack(Items.WHEAT_SEEDS));GardenGameTests.sow(tree,new ItemStack(Items.OAK_SAPLING));
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var tool=withXp(fresh(),OmniTool.Function.MINING,81);tool.set(DataComponents.CUSTOM_NAME,Component.literal("Rootstock"));
        table.depositDrawer(-1,tool.copy(),false);
        g.tools.setStackInSlot(GardenerGolemEntity.HOE,new ItemStack(Items.WOODEN_HOE));
        g.tools.setStackInSlot(GardenerGolemEntity.SHEARS,new ItemStack(Items.SHEARS));
        var smith=smith(h);
        h.startSequence().thenIdle(25).thenExecute(()->{
            h.assertTrue(table.countItem(tool.getItem())==1&&!g.tools.getStackInSlot(GardenerGolemEntity.HOE).isEmpty(),"worker skipped the player's fitting lesson");
            Copperline.child(Copperline.data(smith),"Harvest").putLong("Marks",HarvestSkill.START[HarvestSkill.START.length-1]);
            g.learnFittings(smith);
        }).thenWaitUntil(()->h.assertTrue(OmniTool.has(g.fittedTool(OmniTool.Function.SHEARING),OmniTool.Function.SHEARING)
                &&OmniTool.has(g.fittedTool(OmniTool.Function.TILLING),OmniTool.Function.TILLING),"waiting for the two commissioned heads"))
        .thenExecute(()->{
            var fitted=g.fittedTool(OmniTool.Function.TILLING);
            h.assertTrue(fitted==g.fittedTool(OmniTool.Function.SHEARING)&&g.tools.getStackInSlot(GardenerGolemEntity.SHEARS).isEmpty(),"duplicated the two-headed tool");
            h.assertTrue(table.countItem(Items.SHEARS)==0&&table.countItem(Items.WOODEN_HOE)==0&&table.countItem(tool.getItem())==0,"wrong donor payment");
            fitted.setDamageValue(fitted.getMaxDamage()-1);
            var chest=GolemReachGameTests.chest(h,g.getBlockPos().above());chest.setItem(0,new ItemStack(Items.COPPER_INGOT,1));
        }).thenWaitUntil(()->h.assertTrue(g.toolRepairs()==1,"waiting for copper repair from reach"))
        .thenExecute(()->{for(int i=0;i<8;i++){crop.boneMeal();tree.boneMeal();}})
        .thenWaitUntil(()->h.assertTrue(g.harvests()>=2,"waiting for both harvests · "+g.status()))
        .thenExecute(()->{
            var finalTool=g.fittedTool(OmniTool.Function.SHEARING);var xp=OmniTool.experience(finalTool);
            h.assertTrue(OmniTool.id(tool).equals(OmniTool.id(finalTool))&&finalTool.getHoverName().getString().equals("Rootstock")
                    &&xp.get(OmniTool.Function.MINING)==81&&xp.get(OmniTool.Function.TILLING)==1&&xp.get(OmniTool.Function.SHEARING)==1,
                    "incorrect identity or training on two real harvests");
            h.assertTrue(table.countItem(Items.WHEAT)>=2&&table.countItem(Items.OAK_LEAVES)==2,"missing physical tool bonuses");
        }).thenSucceed();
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
