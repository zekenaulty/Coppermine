package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectAutoCraftGameTests {
    private static void expect(GameTestHelper h,ItemStack s,Item item,int n,String message){
        h.assertTrue(s.is(item)&&s.getCount()==n,message+" / "+s);
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void simulatedAndCompetingPullsShareOnlyPaidExactComponents(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;
        var mine=ProjectTableGameTests.marked(Items.OAK_LOG,"Ada",2);
        var other=ProjectTableGameTests.marked(Items.OAK_LOG,"Dock",8);
        t.setItem(4,mine.copyWithCount(1));
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty(),"unpinned grid was a machine template");
        var manual=b.open(b.p);b.pin(manual);t.setItem(4,ItemStack.EMPTY);t.setItem(9,other.copy());t.setItem(10,mine.copy());
        manual.broadcastChanges();
        long revision=t.revision();var snapshot=t.saveCustomOnly(h.getLevel().registryAccess());
        var visible=ProjectAutoCraft.peek(t);expect(h,visible,Items.OAK_PLANKS,4,"preview changed the batch");
        visible.setCount(61);visible.set(DataComponents.CUSTOM_NAME,Component.literal("tampered"));
        expect(h,ProjectAutoCraft.extract(t,64,true),Items.OAK_PLANKS,4,"poller mutated later offers");
        expect(h,ProjectAutoCraft.extract(t,1,true),Items.OAK_PLANKS,1,"single-item simulated result");
        h.assertTrue(ProjectAutoCraft.extract(t,0,false).isEmpty()&&t.revision()==revision&&snapshot.equals(t.saveCustomOnly(h.getLevel().registryAccess())),"read/simulation changed table data");
        h.assertTrue(t.beginAutoCraft(),"could not lock test table");
        try{
            b.normal(manual,b.p);
            h.assertTrue(ProjectAutoCraft.extract(t,4,false).isEmpty()&&manual.getCarried().isEmpty()&&t.getItem(10).getCount()==2,
                    "reentrant menu or port started a second transaction");
        }finally{t.endAutoCraft();}
        expect(h,ProjectAutoCraft.extract(t,1,false),Items.OAK_PLANKS,1,"first pickup");
        expect(h,t.bufferedCraft(),Items.OAK_PLANKS,3,"prepaid remainder");
        h.assertTrue(t.practice.total()==1,"partial pickup did not award exactly one paid run");
        h.assertTrue(ItemStack.matches(t.getItem(9),other)&&ItemStack.matches(t.getItem(10),mine.copyWithCount(1)),"spent a different named item or two logs");
        expect(h,ProjectAutoCraft.extract(t,64,false),Items.OAK_PLANKS,3,"second caller overdrew the paid batch");
        h.assertTrue(t.practice.total()==1,"collecting leftovers trained the table again");
        h.assertTrue(t.bufferedCraft().isEmpty()&&t.getItem(10).getCount()==1,"draining leftover crafted an extra batch");
        expect(h,ProjectAutoCraft.extract(t,2,false),Items.OAK_PLANKS,2,"second paid craft");t.setPinned(false);
        expect(h,ProjectAutoCraft.extract(t,64,false),Items.OAK_PLANKS,2,"unpinning erased paid items");
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ItemStack.matches(t.getItem(9),other)&&!Copperline.has(b.p,"field/project_table"),"unpaid or personal award leaked");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void fullDrawerRefusesTheEntireHoneyBottleCraft(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var level=h.getLevel();
        b.item(4,Items.HONEY_BOTTLE,2);b.pin(b.open(b.p));for(int i=9;i<36;i++)b.table.setItem(i,ProjectTableGameTests.marked(Items.COBBLESTONE,"Sample "+i,64));
        var saved=t.saveCustomOnly(level.registryAccess());long rev=t.revision();
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,1,true).isEmpty()&&ProjectAutoCraft.extract(t,1,false).isEmpty()
                &&rev==t.revision()&&saved.equals(t.saveCustomOnly(level.registryAccess())),"failed or simulated bottle return consumed honey or made sugar");
        t.setItem(35,new ItemStack(Items.GLASS_BOTTLE,63));
        expect(h,ProjectAutoCraft.peek(t),Items.SUGAR,3,"legal bottle remainder should enable sugar");
        expect(h,ProjectAutoCraft.extract(t,2,false),Items.SUGAR,2,"sugar extraction");expect(h,t.bufferedCraft(),Items.SUGAR,1,"paid third sugar");
        b.slot(35,new ItemStack(Items.GLASS_BOTTLE,64));b.slot(4,new ItemStack(Items.HONEY_BOTTLE,1));
        expect(h,ProjectAutoCraft.extract(t,50,false),Items.SUGAR,1,"drain remaining sugar");
        expect(h,ProjectAutoCraft.extract(t,50,false),Items.SUGAR,3,"last honey leaves its own slot free");
        b.slot(4,new ItemStack(Items.GLASS_BOTTLE));b.slot(35,new ItemStack(Items.GLASS_BOTTLE,64));
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&t.pattern(4).is(Items.HONEY_BOTTLE),"glass bottle became the pinned ingredient");h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void outputPortsRefusePersonalMasteryLimitedCraftsAndMapMutation(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var level=h.getLevel();var menu=b.open(b.p);
        Item c=Items.CHEST,hop=Items.HOPPER,i=Items.COPPER_INGOT;Item[] plan={c,hop,c,hop,Items.FURNACE,hop,i,c,i};
        for(int j=0;j<9;j++)b.item(j,plan[j],1);Copperline.record(b.p,Copperline.KILN);b.pin(menu);
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,64,false).isEmpty()&&t.countItem(hop)==3
                &&!Copperline.has(b.p,"integration/made_kiln"),"pin owner lent their mastery to an unattended machine");
        t.setPinned(false);t.clearContent();b.item(4,Items.OAK_LOG,2);b.pin(menu);
        expect(h,ProjectAutoCraft.extract(t,1,false),Items.OAK_PLANKS,1,"ordinary craft unavailable");
        var rule=level.getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);boolean old=rule.get();
        try{
            rule.set(true,level.getServer());expect(h,ProjectAutoCraft.extract(t,64,false),Items.OAK_PLANKS,3,"limited crafting erased an already-paid batch");
            h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,64,false).isEmpty()&&t.countItem(Items.OAK_LOG)==1,"machine bypassed limited crafting");
        }finally{rule.set(old,level.getServer());}
        t.setPinned(false);t.clearContent();for(int j=0;j<9;j++)b.item(j,Items.PAPER,1);
        var map=MapItem.create(level,b.at.getX(),b.at.getZ(),(byte)0,false,false);t.setItem(4,map);b.pin(menu);
        h.assertTrue(ProjectCrafting.plan(b.p,t).output().has(DataComponents.MAP_POST_PROCESSING),"test pin is not a pending map operation");
        int id=level.getFreeMapId().id();
        h.assertTrue(ProjectAutoCraft.peek(t).isEmpty()&&ProjectAutoCraft.extract(t,1,true).isEmpty()&&ProjectAutoCraft.extract(t,1,false).isEmpty()
                &&level.getFreeMapId().id()==id+1&&t.countItem(Items.PAPER)==8&&ItemStack.matches(t.getItem(4),map),"a probe allocated map IDs or consumed the map");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void sameTickReplacementRechecksRecipeIdAndOutputComponents(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);var t=b.table;var manager=h.getLevel().getRecipeManager();
        b.item(4,Items.OAK_LOG,1);b.pin(b.open(b.p));expect(h,ProjectAutoCraft.peek(t),Items.OAK_PLANKS,4,"initial preview");
        ResourceLocation id=ProjectCrafting.plan(b.p,t).recipe().id();
        var prior=List.copyOf(manager.getRecipes());var replacement=new ArrayList<RecipeHolder<?>>();
        for(var entry:prior)if(!entry.id().equals(id))replacement.add(entry);
        var custom=ProjectTableGameTests.marked(Items.PAPER,"Updated invoice",3);
        var ingredients=NonNullList.of(Ingredient.EMPTY,Ingredient.of(Items.OAK_LOG));
        replacement.add(new RecipeHolder<>(id,new ShapelessRecipe("",CraftingBookCategory.MISC,custom.copy(),ingredients)));
        try{
            manager.replaceRecipes(replacement);
            h.assertTrue(ItemStack.matches(ProjectAutoCraft.peek(t),custom)&&ItemStack.matches(ProjectAutoCraft.extract(t,1,true),custom.copyWithCount(1)),"stale output advertised after same-ID replacement");
            h.assertTrue(ItemStack.matches(ProjectAutoCraft.extract(t,1,false),custom.copyWithCount(1))&&t.getItem(4).isEmpty(),"real extraction spent against stale recipe or returned stale components");
        }finally{manager.replaceRecipes(prior);}
        h.assertTrue(ItemStack.matches(ProjectAutoCraft.extract(t,64,false),custom.copyWithCount(2))&&ProjectAutoCraft.peek(t).isEmpty(),"reloading changed or duplicated already-paid output");
        h.succeed();
    }
}
