package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.OmniToolGameTests.fresh;
import static dev.zythis.coppermine.OmniToolGameTests.smith;
import static dev.zythis.coppermine.OmniToolGameTests.withXp;

/**
 * What levelling an Omni-Tool brings beyond speed and wear: room for treatments, grades from Common to Legendary, and
 * seasoned and mastered functions that bring the skills' finds sooner. Also the alloys a tool is built from.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniToolLevelingGameTests {
    @GameTest(template="test_room")
    public static void craftedFittingsChangeTheHeldToolAndOnlyToolDrivenWork(GameTestHelper h){
        var level=h.getLevel();
        var bare=fresh();
        var smith=OmniToolGameTests.smith(h);
        var table=WorkshopPlanningGameTests.table(h,new BlockPos(4,3,4));
        var artisan=ArtisanGolemGameTests.artisan(h,table,net.minecraft.core.Direction.NORTH);
        var bearing=new ItemStack(ToolmakingContent.TOOL_DRIVE_BEARING.get());
        var grip=new ItemStack(ToolmakingContent.COUNTERWEIGHT_GRIP.get());
        var impact=new ItemStack(ToolmakingContent.IMPACT_HEAD.get());
        for(var fitting:List.of(bearing,grip,impact)){
            var key=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(fitting.getItem());
            var recipe=level.getRecipeManager().byKey(key).orElseThrow().value();
            h.assertTrue(recipe.getResultItem(level.registryAccess()).is(fitting.getItem()),"missing crafting result "+key);
            var plan=ToolmakingMenu.plan(bare,fitting,smith);
            h.assertTrue(plan.status()==ToolmakingMenu.TREAT && plan.materialUse()==1 &&
                OmniTool.id(bare).equals(OmniTool.id(plan.result())),"fitting did not retain the tool identity");
        }
        var heavier=ToolmakingMenu.plan(bare,impact,smith).result();
        var quicker=ToolmakingMenu.plan(bare,grip,smith).result();
        var geared=ToolmakingMenu.plan(bare,bearing,smith).result();
        var damage=net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
        var swing=net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED;
        h.assertTrue(Math.abs(heldBonus(heavier,damage)-heldBonus(bare,damage)-1)<.001 &&
            heldBonus(heavier,swing)==heldBonus(bare,swing),"impact changed the wrong combat attribute");
        h.assertTrue(Math.abs(heldBonus(quicker,swing)-heldBonus(bare,swing)-.25)<.001 &&
            heldBonus(quicker,damage)==heldBonus(bare,damage),"grip changed the wrong combat attribute");
        h.assertTrue(ToolmakingMenu.plan(quicker,bearing,smith).status()==ToolmakingMenu.NEEDS_ROOM &&
            ToolmakingMenu.plan(heavier,impact,smith).status()==ToolmakingMenu.AT_MAX,"fitting exceeded capacity");
        var stone=Blocks.STONE.defaultBlockState();
        h.assertTrue(Math.abs(geared.getDestroySpeed(stone)/bare.getDestroySpeed(stone)-1.10)<.001,"bearing mining rate");
        artisan.tool.setStackInSlot(0,bare);
        float cutting=artisan.workSpeed(64,GolemSkills.Discipline.WOODCUTTING);
        float crafting=artisan.workSpeed(64,GolemSkills.Discipline.CRAFTING);
        artisan.tool.setStackInSlot(0,geared);
        h.assertTrue(Math.abs(artisan.workSpeed(64,GolemSkills.Discipline.WOODCUTTING)/cutting-1.10)<.001 &&
            artisan.workSpeed(64,GolemSkills.Discipline.CRAFTING)==crafting,"bearing sped up an unrelated job or skipped tool work");
        h.succeed();
    }

    private static double heldBonus(ItemStack stack,net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute){
        return stack.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().stream()
            .filter(entry->entry.attribute().equals(attribute) && entry.slot()==net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
            .mapToDouble(entry->entry.modifier().amount()).sum();
    }

    static ItemStack treated(ItemStack s,OmniTreatment.Treatment t,int level){
        var out=s.copy();var u=OmniTool.upgrades(s);
        var m=new java.util.HashMap<>(u.treatments());m.put(t,level);
        out.set(ToolmakingContent.OMNI_UPGRADES.get(),new OmniTool.Upgrades(u.invested(),u.added(),m));
        OmniTool.refresh(out);return out;
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void roseGoldAndSteelAreMixedAndSteelIsACore(GameTestHelper h){
        var rm=h.getLevel().getRecipeManager();
        for(var id:new String[]{"mixing/rose_gold_ingot","mixing/steel_ingot","steel_block","steel_nugget","rose_gold_block","rose_gold_ingot_from_nuggets"})
            h.assertTrue(rm.byKey(Copperline.id(id)).isPresent(),"recipe missing: "+id);
        var steel=(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?>)rm.byKey(Copperline.id("mixing/steel_ingot")).get().value();
        var rose=(com.simibubi.create.content.processing.recipe.ProcessingRecipe<?,?>)rm.byKey(Copperline.id("mixing/rose_gold_ingot")).get().value();
        h.assertTrue(steel.getRequiredHeat()==com.simibubi.create.content.processing.recipe.HeatCondition.SUPERHEATED,"steel should need superheat");
        h.assertTrue(rose.getRequiredHeat()==com.simibubi.create.content.processing.recipe.HeatCondition.HEATED,"rose gold should need heat");
        h.assertTrue(steel.getIngredients().stream().anyMatch(i->i.test(new ItemStack(AdvancedWorksGameTests.item("coppermine:coal_dust")))),"steel takes coal dust");
        var steelIngot=MetallurgyContent.STEEL_INGOT.get();
        var core=OmniMaterial.of(steelIngot).core().orElseThrow();
        h.assertTrue(core.tier()==1&&core.durability()>OmniMaterial.of(Items.IRON_INGOT).core().get().durability()&&core.miningLevel()==4,"steel core "+core);
        h.assertTrue(OmniMaterial.of(MetallurgyContent.ROSE_GOLD_INGOT.get()).trait().orElse(null)==OmniMaterial.Trait.ATTUNED,"rose gold is attuned");
        h.assertTrue(MetallurgyContent.STEEL_BLOCK.get().defaultBlockState().is(BlockTags.NEEDS_IRON_TOOL)
            &&MetallurgyContent.STEEL_BLOCK.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE),"steel block mining tags");
        // A copper tool grows into steel: reforged once four are invested and its mining level is four.
        var s=withXp(fresh(),OmniTool.Function.MINING,480);
        for(int i=0;i<3;i++)s=OmniTool.invest(s,steelIngot);
        h.assertTrue(OmniTool.reforges(s,steelIngot),"the fourth steel should reforge at mining 4");
        s=OmniTool.invest(s,steelIngot);
        h.assertTrue(OmniTool.core(s)==steelIngot&&s.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())
            &&!s.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState()),"steel mines at iron tier");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void anAttunedToolLearnsFaster(GameTestHelper h){
        var s=fresh();var rose=MetallurgyContent.ROSE_GOLD_INGOT.get();
        for(int i=0;i<OmniMaterial.TRAIT_UNITS;i++)s=OmniTool.invest(s,rose);
        h.assertTrue(OmniTool.traits(s).contains(OmniMaterial.Trait.ATTUNED),"four rose gold should attune");
        OmniTool.grant(s,OmniTool.Function.MINING,8,null,h.getLevel().random);
        h.assertTrue(OmniTool.experience(s).get(OmniTool.Function.MINING)==10,"eight work should teach ten: "+OmniTool.experience(s));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void treatmentsTakeRoomThatLevellingOpens(GameTestHelper h){
        var p=smith(h);var s=fresh();
        h.assertTrue(OmniTool.capacity(s)==1&&OmniTool.room(s)==1,"a new tool has one slot");
        var few=ToolmakingMenu.plan(s,new ItemStack(Items.REDSTONE,15),p);
        h.assertTrue(few.status()==ToolmakingMenu.NEEDS_MORE&&few.detail()==16,"haste takes sixteen redstone: "+few);
        var plan=ToolmakingMenu.plan(s,new ItemStack(Items.REDSTONE,20),p);
        h.assertTrue(plan.status()==ToolmakingMenu.TREAT&&plan.materialUse()==16,"redstone should work in haste: "+plan);
        var hasty=plan.result();
        h.assertTrue(OmniTool.treatment(hasty,OmniTreatment.Treatment.HASTE)==1&&Math.abs(hasty.getDestroySpeed(Blocks.STONE.defaultBlockState())-4.5f*1.06f)<1e-4,
            "haste 1 should be 6% faster: "+hasty.getDestroySpeed(Blocks.STONE.defaultBlockState()));
        // No room for a second until the tool has three levels.
        var full=ToolmakingMenu.plan(hasty,new ItemStack(Items.REDSTONE_BLOCK,2),p);
        h.assertTrue(full.status()==ToolmakingMenu.NEEDS_ROOM&&full.detail()==3,"a full tool should say three more levels: "+full);
        var grown=withXp(hasty,OmniTool.Function.MINING,220);
        h.assertTrue(OmniTool.capacity(grown)==2,"three levels should open a second slot");
        var again=ToolmakingMenu.plan(grown,new ItemStack(Items.REDSTONE_BLOCK,2),p);
        h.assertTrue(again.status()==ToolmakingMenu.TREAT&&OmniTool.treatment(again.result(),OmniTreatment.Treatment.HASTE)==2,"two redstone blocks should be another level: "+again);
        var max=treated(withXp(fresh(),OmniTool.Function.MINING,14000),OmniTreatment.Treatment.GATHERING,1);
        h.assertTrue(ToolmakingMenu.plan(max,new ItemStack(Items.HOPPER),p).status()==ToolmakingMenu.AT_MAX,"gathering has one level");
        // The others: honed hits harder, reinforced wears less; everything else on the tool is kept.
        var honed=treated(fresh(),OmniTreatment.Treatment.HONED,2);
        h.assertTrue(OmniTool.attack(honed)==3.5f&&honed.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().stream().anyMatch(e->e.modifier().amount()==3.5),"honed 2 should add one attack");
        var tough=treated(fresh(),OmniTreatment.Treatment.REINFORCED,3);
        h.assertTrue(Math.abs(OmniTool.wearSkip(tough,OmniTool.Function.MINING)-.24)<1e-6,"reinforced 3 should shrug 24%: "+OmniTool.wearSkip(tough,OmniTool.Function.MINING));
        var bronze=withXp(tough,OmniTool.Function.MINING,14000);
        for(int i=0;i<OmniMaterial.TRAIT_UNITS;i++)bronze=OmniTool.invest(bronze,MetallurgyContent.BRONZE_INGOT.get());
        h.assertTrue(OmniTool.wearSkip(treated(bronze,OmniTreatment.Treatment.REINFORCED,5),OmniTool.Function.MINING)==OmniTool.MAX_WEAR_SKIP,"wear skip is capped");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void totalLevelsRaiseTheGrade(GameTestHelper h){
        var s=withXp(fresh(),OmniTool.Function.MINING,480);
        h.assertTrue(OmniTool.grade(s)==0&&s.get(DataComponents.RARITY)==Rarity.COMMON,"four levels is still common");
        s=withXp(s,OmniTool.Function.DIGGING,30);
        h.assertTrue(OmniTool.totalLevels(s)==5&&OmniTool.grade(s)==1&&s.get(DataComponents.RARITY)==Rarity.UNCOMMON,"five levels should be uncommon");
        h.assertTrue(s.getMaxDamage()==198&&OmniTool.enchantability(s)==14&&Math.abs(OmniTool.baseSpeed(s)-4.5f*1.05f)<1e-4,"+1: durability "+s.getMaxDamage()+", enchantability "+OmniTool.enchantability(s));
        h.assertTrue(s.getHoverName().getContents() instanceof TranslatableContents tc&&tc.getKey().equals("item.coppermine.omni_tool.graded")&&tc.getArgs()[1].equals(1),"name should read +1: "+s.getHoverName());
        var legend=fresh();
        for(var f:OmniTool.Function.values())legend=withXp(legend,f,14000);
        h.assertTrue(OmniTool.grade(legend)==4&&legend.get(DataComponents.RARITY)==Rarity.EPIC,"fifty levels should be legendary");
        var three=fresh();
        for(var f:List.of(OmniTool.Function.MINING,OmniTool.Function.WOODCUTTING,OmniTool.Function.DIGGING))three=withXp(three,f,14000);
        h.assertTrue(OmniTool.grade(three)==3,"thirty levels in the built-in three is very rare, not legendary");
        // A tool worn to its last point keeps it after the grade raises its maximum.
        var worn=withXp(fresh(),OmniTool.Function.MINING,480);worn.setDamageValue(worn.getMaxDamage()-1);
        worn=withXp(worn,OmniTool.Function.DIGGING,30);
        h.assertTrue(worn.getMaxDamage()==198&&!OmniTool.broken(worn),"a bigger maximum leaves the tool a little use");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void seasonedAndMasteredToolsBringFindsSooner(GameTestHelper h){
        var stone=Blocks.STONE.defaultBlockState();var log=Blocks.OAK_LOG.defaultBlockState();var dirt=Blocks.DIRT.defaultBlockState();
        var green=fresh();
        var seasoned=withXp(fresh(),OmniTool.Function.MINING,960);
        var mastered=withXp(fresh(),OmniTool.Function.MINING,14000);
        h.assertTrue(OmniTool.relief(green,OmniTool.Function.MINING)==0&&OmniTool.relief(seasoned,OmniTool.Function.MINING)==3
            &&OmniTool.relief(mastered,OmniTool.Function.MINING)==6,"relief by level");
        h.assertTrue(OmniTool.dryLimit(12,green,stone)==12&&OmniTool.dryLimit(12,seasoned,stone)==9&&OmniTool.dryLimit(12,mastered,stone)==6,"pocket due sooner");
        h.assertTrue(OmniTool.dryLimit(12,mastered,log)==12,"mining mastery does nothing for logs");
        h.assertTrue(OmniTool.dryLimit(5,mastered,stone)==4,"never below four strokes");
        h.assertTrue(OmniTool.dryLimit(12,new ItemStack(Items.IRON_PICKAXE),stone)==12,"an ordinary pick");
        var worn=mastered.copy();worn.setDamageValue(worn.getMaxDamage()-1);
        h.assertTrue(OmniTool.dryLimit(12,worn,stone)==12,"a worn-out tool helps nothing");
        var digger=withXp(fresh(),OmniTool.Function.DIGGING,960);
        h.assertTrue(OmniTool.prospects(digger,dirt)&&!OmniTool.prospects(green,dirt)&&!OmniTool.prospects(digger,stone),"prospecting");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aSeasonedDiggerProspectsNaturalSoilForMining(GameTestHelper h){
        var l=h.getLevel();var p=smith(h);p.setGameMode(GameType.SURVIVAL);
        var at=h.absolutePos(new BlockPos(2,2,2));
        p.setItemSlot(EquipmentSlot.MAINHAND,fresh());
        l.setBlockAndUpdate(at,Blocks.DIRT.defaultBlockState());
        h.assertTrue(p.gameMode.destroyBlock(at),"dig failed");
        h.assertTrue(MiningSkill.marks(p)==0,"a green tool's soil counted for Mining");
        p.setItemSlot(EquipmentSlot.MAINHAND,withXp(fresh(),OmniTool.Function.DIGGING,960));
        l.setBlockAndUpdate(at,Blocks.DIRT.defaultBlockState());
        h.assertTrue(p.gameMode.destroyBlock(at),"dig failed");
        h.assertTrue(MiningSkill.marks(p)==1,"natural soil should be a Mining stroke: "+MiningSkill.marks(p));
        // Soil a player placed is not.
        l.setBlockAndUpdate(at,Blocks.DIRT.defaultBlockState());MiningSkill.markPlaced(l,at);
        h.assertTrue(p.gameMode.destroyBlock(at),"dig failed");
        h.assertTrue(MiningSkill.marks(p)==1&&!MiningSkill.isPlaced(l,at),"placed soil counted, or its flag was left behind: "+MiningSkill.marks(p));
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void searingSmeltsAndGatheringPocketsWhatTheToolBreaks(GameTestHelper h){
        var l=h.getLevel();var p=smith(h);p.setGameMode(GameType.SURVIVAL);
        var drops=new ArrayList<ItemEntity>();
        drops.add(new ItemEntity(l,0,0,0,new ItemStack(Items.RAW_IRON,2)));
        drops.add(new ItemEntity(l,0,0,0,new ItemStack(Items.STICK)));
        OmniTool.treatDrops(treated(fresh(),OmniTreatment.Treatment.SEARING,1),l,p,drops);
        h.assertTrue(drops.get(0).getItem().is(Items.IRON_INGOT)&&drops.get(0).getItem().getCount()==2&&drops.get(1).getItem().is(Items.STICK),"searing: "+drops);
        // A real break: the ore's raw iron comes out an ingot, in the player's pack.
        var tool=treated(treated(fresh(),OmniTreatment.Treatment.SEARING,1),OmniTreatment.Treatment.GATHERING,1);
        p.setItemSlot(EquipmentSlot.MAINHAND,tool);
        var at=h.absolutePos(new BlockPos(2,2,2));l.setBlockAndUpdate(at,Blocks.IRON_ORE.defaultBlockState());
        h.assertTrue(p.gameMode.destroyBlock(at),"mining the ore failed");
        h.assertTrue(p.getInventory().countItem(Items.IRON_INGOT)>=1,"no ingot in the pack");
        h.assertTrue(l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(2)).isEmpty(),"something dropped on the ground");
        h.assertTrue(OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.MINING)==3,"the ore should still teach mining");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void treatmentsSurviveTheCodec(GameTestHelper h){
        var s=treated(treated(fresh(),OmniTreatment.Treatment.HASTE,3),OmniTreatment.Treatment.SEARING,1);
        s=OmniTool.invest(s,Items.GOLD_INGOT);
        var back=ItemStack.parseOptional(h.getLevel().registryAccess(),(net.minecraft.nbt.CompoundTag)s.save(h.getLevel().registryAccess()));
        h.assertTrue(OmniTool.upgrades(back).equals(OmniTool.upgrades(s))&&OmniTool.upgrades(back).treatments().equals(Map.of(OmniTreatment.Treatment.HASTE,3,OmniTreatment.Treatment.SEARING,1)),"lost treatments: "+OmniTool.upgrades(back));
        // A tool from before treatments reads with none.
        var old=OmniTool.Upgrades.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,new net.minecraft.nbt.CompoundTag()).getOrThrow();
        h.assertTrue(old.treatments().isEmpty()&&old.treated()==0,"old tools");
        h.succeed();
    }
}
