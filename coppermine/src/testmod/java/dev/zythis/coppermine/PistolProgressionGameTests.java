package dev.zythis.coppermine;

import java.util.List;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native Equipment, repair, enchantment and identity contracts for one growing, already-loaded pistol. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PistolProgressionGameTests {
    private static ItemStack pistol(GameTestHelper h,int hits){
        var stack=new ItemStack(FlintlockContent.PISTOL.get());
        PistolProgression.identify(stack);PistolProgression.refresh(stack);practice(stack,hits);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal("Old Copper"));
        stack.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),1);
        CustomData.update(DataComponents.CUSTOM_DATA,stack,t->t.putString("OtherMod","preserved"));
        var round=new ItemStack(FlintlockContent.CARTRIDGE.get());
        round.set(DataComponents.CUSTOM_NAME,Component.literal("Paid before service"));
        CustomData.update(DataComponents.CUSTOM_DATA,round,t->t.putInt("Lot",7));
        stack.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(round));
        return stack;
    }
    private static void practice(ItemStack stack,int hits){for(int i=0;i<hits;i++)PistolProgression.onConfirmedHit(stack,1);}
    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench){
        var menu=new ToolmakingMenu(17,bench.p.getInventory(),bench.table);bench.p.containerMenu=menu;return menu;
    }
    private static void history(GameTestHelper h,ItemStack before,ItemStack after){
        h.assertTrue(Objects.equals(PistolProgression.id(before),PistolProgression.id(after))
                &&PistolProgression.experience(before)==PistolProgression.experience(after),"service replaced the pistol or its earned practice");
        for(var component:List.of(DataComponents.CUSTOM_NAME,DataComponents.ENCHANTMENTS,DataComponents.CHARGED_PROJECTILES))
            h.assertTrue(Objects.equals(before.get(component),after.get(component)),"service lost component "+component);
        h.assertTrue(DriveBattery.data(after).getString("OtherMod").equals("preserved"),"service overwrote foreign data");
        var rounds=after.getOrDefault(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.EMPTY).getItems();
        h.assertTrue(rounds.size()==1&&rounds.getFirst().getCount()==1,"service created or removed a paid chamber round");
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void plainEquipmentRepairsAndInvestsWithoutSpendingPlayerXpOrChangingThePaidChamber(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);var pistol=pistol(h,16);
        bench.p.totalExperience=123;bench.p.experienceLevel=9;bench.p.experienceProgress=.5f;
        pistol.setDamageValue(257);var before=pistol.copy();
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).mayPlace(pistol),"the ordinary Equipment bench refused the pistol");
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,4));
        for(int i=0;i<3;i++)menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.detail()==3&&menu.preview().getDamageValue()==0,
                "257 wear did not quote exactly three copper at 128 points per ingot");
        h.assertTrue(ItemStack.matches(before,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==4,"preview spent an input or mutated a loaded pistol");
        history(h,before,menu.preview());
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);var repaired=menu.getCarried();
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1
                &&repaired.getDamageValue()==0,"taking repair did not pay exactly the quoted physical inputs");
        history(h,before,repaired);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"empty result charged twice");
        menu.setCarried(ItemStack.EMPTY);repaired.setDamageValue(33);before=repaired.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(repaired);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,64));
        h.assertTrue(menu.canChooseCoreWork()&&menu.clickMenuButton(bench.p,ToolmakingMenu.CHOOSE_INVEST),"damaged pistol cannot choose investment instead of repair");
        h.assertTrue(menu.status()==ToolmakingMenu.INVEST&&menu.preview().getDamageValue()==33
                &&menu.preview().getMaxDamage()==repaired.getMaxDamage()+24,"investment silently repaired the pistol or failed to add capacity");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);var invested=menu.getCarried();
        h.assertTrue(PistolProgression.investments(invested)==1&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==63,
                "one copper investment was not charged once");
        history(h,before,invested);
        h.assertTrue(bench.p.totalExperience==123&&bench.p.experienceLevel==9&&bench.p.experienceProgress==.5f,
                "ordinary Equipment consumed or awarded the player's spendable XP");
        var round=ItemStack.parse(h.getLevel().registryAccess(),invested.save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(ItemStack.matches(round,invested),"native save/reload lost invested or loaded state");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void earnedFittingsUseTheSamePistolAndRecheckTheLiveToolmakingGate(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);var pistol=pistol(h,0);
        menu.getSlot(ToolmakingMenu.TOOL).set(pistol);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.BARREL.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.PISTOL_RANK&&menu.detail()==2&&menu.preview().isEmpty(),"an untrained gun bypassed its barrel rank");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"unearned fitting spent a part");
        practice(pistol,16);menu.getSlot(ToolmakingMenu.TOOL).set(pistol);var before=pistol.copy();
        h.assertTrue(PistolProgression.rank(pistol)==2&&menu.status()==ToolmakingMenu.PISTOL_FIT
                &&menu.preview().getMaxDamage()==pistol.getMaxDamage()+180,"earned barrel did not open at a plain table");
        history(h,before,menu.preview());menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);pistol=menu.getCarried();
        h.assertTrue(PistolProgression.fitted(pistol,"barrel")==1&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,
                "barrel was not installed for one part");
        menu.setCarried(ItemStack.EMPTY);menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        h.assertTrue(menu.preview().isEmpty()&&menu.status()==ToolmakingMenu.NOTHING_TO_DO,"duplicate barrel was offered");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.ACTION.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"clockwork action bypassed its module");
        h.assertTrue(bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"could not install the tooling fixture");
        menu.broadcastChanges();h.assertTrue(menu.status()==ToolmakingMenu.PISTOL_RANK&&menu.detail()==4,"module bypassed the separate earned-rank gate");
        practice(pistol,48);menu.getSlot(ToolmakingMenu.TOOL).set(pistol);before=pistol.copy();
        h.assertTrue(PistolProgression.rank(pistol)==4&&!menu.preview().isEmpty(),"rank-four action was not offered");
        bench.table.resetMachine(bench.p);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2
                &&ItemStack.matches(before,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"stale result bypassed live module removal");
        menu.broadcastChanges();h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE,"removed module left a stale available preview");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);pistol=menu.getCarried();
        history(h,before,pistol);
        h.assertTrue(PistolProgression.fitted(pistol,"action")==1&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,
                "restored module did not fit exactly one action");
        menu.setCarried(ItemStack.EMPTY);practice(pistol,80);menu.getSlot(ToolmakingMenu.TOOL).set(pistol);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(FlintlockContent.SIGHT.get(),2));before=pistol.copy();
        h.assertTrue(PistolProgression.rank(pistol)==6&&PistolProgression.capacity(pistol)==3&&!menu.preview().isEmpty(),
                "rank six did not have room for its third fitting");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);pistol=menu.getCarried();history(h,before,pistol);
        h.assertTrue(PistolProgression.usedSlots(pistol)==3&&PistolProgression.fitted(pistol,"sight")==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"sight payment or third fitting was lost");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void practiceHasBoundedStatsAndCopperDevelopmentDoesNotChangeExistingEquipmentRules(GameTestHelper h){
        var pistol=new ItemStack(FlintlockContent.PISTOL.get());var pristine=pistol.copy();
        h.assertTrue(PistolProgression.id(pistol)==null&&PistolProgression.rank(pistol)==0&&PistolProgression.damage(pistol)==12
                &&PistolProgression.reloadTicks(pistol)==50&&PistolProgression.inaccuracy(pistol)==1.8f
                &&PistolProgression.maxDurability(pistol)==512&&PistolProgression.usedSlots(pistol)==0,"fresh flintlock stats or read-only identity differ");
        PistolProgression.onConfirmedHit(pistol,0);
        h.assertTrue(ItemStack.matches(pristine,pistol),"rendering/stat queries or a zero-work grant mutated an untouched item");
        practice(pistol,400);
        h.assertTrue(PistolProgression.experience(pistol)==1600&&PistolProgression.rank(pistol)==10,"400 confirmed hits did not reach rank ten");
        var id=PistolProgression.id(pistol);
        for(var fitting:List.of(FlintlockContent.BARREL,FlintlockContent.ACTION,FlintlockContent.SIGHT)){
            var plan=ToolmakingMenu.planAtTable(pistol,new ItemStack(fitting.get()),null,false,true);
            h.assertTrue(!plan.result().isEmpty()&&plan.materialUse()==1,"mastered fitting was not a one-part operation");pistol=plan.result();
        }
        for(int i=0;i<16;i++){
            var plan=ToolmakingMenu.planAtTable(pistol,new ItemStack(Items.COPPER_INGOT,64),null,true,false);
            h.assertTrue(!plan.result().isEmpty()&&plan.materialUse()==1+(i+1)/2,"copper investment did not retain its bounded increasing cost");pistol=plan.result();
        }
        h.assertTrue(Math.abs(PistolProgression.damage(pistol)-(16+.1*OmniTool.falloff(16)))<.0001&&PistolProgression.reloadTicks(pistol)==32
                &&Math.abs(PistolProgression.inaccuracy(pistol)-1.08f)<.0001f&&pistol.getMaxDamage()==812+Math.round(24*OmniTool.falloff(16)),
                "mastery exceeded the flintlock damage/reload limits or missed its fitted stats");
        // #899 removed the shared 16-step limit. The next copper step continues the same price and repeat curve.
        var next=ToolmakingMenu.planAtTable(pistol,new ItemStack(Items.COPPER_INGOT,64),null,true,false);
        h.assertTrue(next.status()==ToolmakingMenu.INVEST&&next.materialUse()==9&&PistolProgression.investments(next.result())==17
                &&Math.abs(PistolProgression.damage(next.result())-(16+.1*OmniTool.falloff(17)))<.0001,"seventeenth investment left the copper curve");
        practice(pistol,100);h.assertTrue(PistolProgression.rank(pistol)==10&&PistolProgression.id(pistol).equals(id)
                &&Math.abs(PistolProgression.damage(pistol)-(16+.1*OmniTool.falloff(16)))<.0001&&PistolProgression.reloadTicks(pistol)==32,"later practice replaced identity or escaped stat caps");
        var helmet=new ItemStack(EquipmentContent.HELMET.get());helmet.setDamageValue(100);
        var armorPlan=ToolmakingMenu.planAtTable(helmet,new ItemStack(Items.COPPER_INGOT),null,false,false);
        h.assertTrue(armorPlan.result().getDamageValue()==20&&EquipmentProgress.is(armorPlan.result())
                &&!PistolProgression.is(armorPlan.result()),"pistol repair changed the existing armor contract");
        var omni=OmniToolGameTests.fresh();omni.setDamageValue(100);
        var omniPlan=ToolmakingMenu.planAtTable(omni,new ItemStack(Items.COPPER_INGOT),null,false,false);
        h.assertTrue(omniPlan.result().getDamageValue()==10&&!EquipmentProgress.is(pistol),"pistol integration changed Omni copper service or armor progression eligibility");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void nativeRepairAndMergePathsPreserveTheLoadedGunWithoutCombiningTwoHistories(GameTestHelper h){
        var pistol=pistol(h,16);pistol.setDamageValue(257);var before=pistol.copy();var level=h.getLevel();
        var input=CraftingInput.of(2,2,List.of(pistol,new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT),ItemStack.EMPTY));
        var recipe=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        h.assertTrue(recipe.value() instanceof PistolRepairRecipe,"ordinary grid did not find the persistent pistol repair");
        var repaired=recipe.value().assemble(input,level.registryAccess());
        h.assertTrue(repaired.getDamageValue()==1&&ItemStack.matches(before,pistol),"grid repair lost exact copper value or mutated its original");history(h,before,repaired);
        var excess=CraftingInput.of(3,1,List.of(repaired,new ItemStack(Items.COPPER_INGOT),new ItemStack(Items.COPPER_INGOT)));
        h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,excess,level).isEmpty(),"grid repair accepted unnecessary copper");
        var other=pistol(h,0);other.setDamageValue(10);
        var merged=CraftingInput.of(2,1,List.of(pistol,other));
        h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,merged,level).isEmpty(),"vanilla repair merged two pistol histories and chambers");
        var player=OmniToolGameTests.smith(h);var anvil=new AnvilMenu(20,player.getInventory());
        anvil.getSlot(0).set(pistol);
        // AnvilScreen seeds the name field from slot zero and sends it to the server menu.
        anvil.setItemName(pistol.getHoverName().getString());anvil.getSlot(1).set(other);
        h.assertTrue(anvil.getSlot(2).getItem().isEmpty(),"anvil accepted two persistent pistols");
        anvil.getSlot(1).set(new ItemStack(Items.COPPER_INGOT));
        var anvilRepair=anvil.getSlot(2).getItem();
        h.assertTrue(!anvilRepair.isEmpty()&&anvilRepair.getDamageValue()<pistol.getDamageValue(),"native anvil cannot repair with copper");history(h,before,anvilRepair);
        anvil.setItemName("");var unnamedRepair=anvil.getSlot(2).getItem();
        h.assertTrue(!unnamedRepair.isEmpty()&&!unnamedRepair.has(DataComponents.CUSTOM_NAME)
                &&unnamedRepair.getDamageValue()==anvilRepair.getDamageValue(),"intentionally blank anvil name did not remove only the custom name");
        var unnamedBefore=before.copy();unnamedBefore.remove(DataComponents.CUSTOM_NAME);history(h,unnamedBefore,unnamedRepair);
        h.assertTrue(ItemStack.matches(before,pistol),"anvil rename preview mutated the original pistol");
        anvil.setItemName(pistol.getHoverName().getString());history(h,before,anvil.getSlot(2).getItem());
        var grindstone=new GrindstoneMenu(21,player.getInventory());grindstone.getSlot(0).set(pistol);grindstone.getSlot(1).set(other);
        h.assertTrue(grindstone.getSlot(2).getItem().isEmpty(),"grindstone accepted two persistent pistols");
        grindstone.getSlot(1).set(ItemStack.EMPTY);var clean=grindstone.getSlot(2).getItem();
        h.assertTrue(!clean.isEmpty()&&!clean.isEnchanted()&&Objects.equals(PistolProgression.id(pistol),PistolProgression.id(clean))
                &&PistolProgression.experience(pistol)==PistolProgression.experience(clean)
                &&Objects.equals(pistol.get(DataComponents.CHARGED_PROJECTILES),clean.get(DataComponents.CHARGED_PROJECTILES))
                &&DriveBattery.data(clean).getString("OtherMod").equals("preserved"),"single-item disenchant lost identity, practice, chamber or foreign state");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void optionalMendingRepairsTheSamePistolWhileTheBenchRemainsIndependentOfXp(GameTestHelper h){
        var pistol=pistol(h,16);var enchantments=h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for(var key:List.of(Enchantments.UNBREAKING,Enchantments.MENDING))
            h.assertTrue(pistol.supportsEnchantment(enchantments.getOrThrow(key)),"pistol does not support optional durability enchantment "+key.location());
        h.assertTrue(!pistol.supportsEnchantment(enchantments.getOrThrow(Enchantments.QUICK_CHARGE))
                &&!pistol.supportsEnchantment(enchantments.getOrThrow(Enchantments.MULTISHOT)),"crossbow enchantments escaped the single-shot flintlock contract");
        pistol.enchant(enchantments.getOrThrow(Enchantments.MENDING),1);pistol.setDamageValue(64);var before=pistol.copy();
        var player=OmniToolGameTests.smith(h);player.setItemSlot(EquipmentSlot.MAINHAND,pistol);
        var orb=new ExperienceOrb(h.getLevel(),player.getX(),player.getY(),player.getZ(),3);orb.playerTouch(player);
        h.assertTrue(player.getMainHandItem().getDamageValue()<64&&PistolProgression.experience(player.getMainHandItem())==64,
                "native Mending did not repair, or converted currency XP into pistol practice");
        history(h,before,player.getMainHandItem());
        h.succeed();
    }
}
