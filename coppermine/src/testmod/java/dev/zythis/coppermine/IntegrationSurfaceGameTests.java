package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.*;

/**
 * The shared logic behind Copperline's JEI pages, Jade panel and tooltips: what a packed machine carries, what Ada's
 * shelf sells, and how long a garden pot takes. The pages themselves are client-only; these check the facts they show.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class IntegrationSurfaceGameTests {
    @GameTest(template = "test_room", batch = "jei_guidance", timeoutTicks = 40)
    public static void integrationHelpShowsExactlyTheUnpaidProofs(GameTestHelper h) {
        int plans = 0, pairs = 0;
        var proofs = new HashSet<IntegrationPlan.Mastery>();
        for (var holder : h.getLevel().getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get())) {
            var recipe = (IntegrationPlan) holder.value();
            if (recipe.requires().isEmpty()) continue;
            plans++;
            if (recipe.requires().size() == 2) pairs++;
            proofs.addAll(recipe.requires());
            h.assertTrue(JeiGuidance.steps(recipe, null).equals(recipe.requires()), "browsing assumed a personal unlock");
            for (int subset = 0; subset < 1 << recipe.requires().size(); subset++) {
                int known = 0;
                var expected = new java.util.ArrayList<IntegrationPlan.Mastery>();
                for (int i = 0; i < recipe.requires().size(); i++) {
                    var step = recipe.requires().get(i);
                    if ((subset & 1 << i) != 0) known |= step.bit;
                    else expected.add(step);
                }
                var missing = JeiGuidance.steps(recipe, known);
                var help = JeiGuidance.instructions(missing, true);
                h.assertTrue(missing.equals(expected) && help.isEmpty() == (recipe.missing(known) == 0),
                        "wrong steps at " + holder.id() + " with mask " + known);
                for (var step : missing) {
                    var key = step.advancement.replace('/', '.');
                    h.assertTrue(hasLine(help, "do." + key) && help.stream().anyMatch(line ->
                            line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().equals("jei.coppermine.guide.route")
                            && JeiGuidance.text("book." + key).equals(t.getArgs()[1])), "no route for " + step);
                }
            }
        }
        h.assertTrue(plans == 60 && pairs == 8 && proofs.size() == 13
                && !proofs.contains(IntegrationPlan.Mastery.CRUSHER_GRIT) && !proofs.contains(IntegrationPlan.Mastery.QUARRY_FINES),
                "check the full set of loaded gates, dual proofs and optional runs");
        h.succeed();
    }

    private static boolean hasLine(List<net.minecraft.network.chat.Component> lines, String key) {
        return lines.stream().anyMatch(line -> line.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals("jei.coppermine.guide." + key));
    }

    @GameTest(template = "test_room", batch = "jei_guidance", timeoutTicks = 40)
    public static void shelfHelpSeparatesFactoryStockProofsAndProductionByProfile(GameTestHelper h) {
        for (var mode : IndustrialProfile.values()) {
            for (int i = 0; i < MiningShop.STOCK.size(); i++) {
                var offer = MiningShop.STOCK.get(i);
                var terms = offer.prices().get(mode);
                var lines = JeiGuidance.shelf(i, mode);
                String reason = mode + " " + offer.id();
                h.assertTrue(hasLine(lines, "factory") == !terms.sold() && hasLine(lines, "produce") == (terms.units() > 0),
                        "wrong production rule for " + reason);
                if (!terms.sold()) {
                    h.assertTrue(lines.size() == 3 && hasLine(lines, "make"), "factory-only item offers unlocks " + reason);
                    continue;
                }
                h.assertTrue(hasLine(lines, "or") == (offer.unlock().size() > 1), "wrong alternatives for " + reason);
                for (var alternative : offer.unlock()) for (var condition : alternative) {
                    String key = condition.split(":", 2)[0];
                    if (key.equals("fact")) key = condition.equals("fact:" + MiningShop.stockFact(offer))
                            ? "stock" : "do." + condition.substring(5).replace('/', '.');
                    if (key.equals("obtained")) {
                        h.assertTrue(condition.equals("obtained:" + offer.itemId()), "needs a different item " + reason);
                        key = "obtain";
                    }
                    h.assertTrue(hasLine(lines, key), "missing " + key + " for " + reason);
                }
            }
        }
        h.succeed();
    }

    private static CompoundTag stack(String id,int count){var t=new CompoundTag();t.putString("id",id);t.putInt("count",count);return t;}

    @GameTest(template="test_room",timeoutTicks=20)
    public static void packedMachinesListTheirStockButNotSamples(GameTestHelper h){
        var l=h.getLevel();var regs=l.registryAccess();
        // A real pot: soil, a plant, a lock on the same plant, bone meal. The lock is a sample, not a second seed.
        var at=new BlockPos(2,1,2);h.setBlock(at,GardenContent.CROP_POT.get());
        var pot=(GardenPotEntity)h.getBlockEntity(at);
        pot.setLock(new ItemStack(Items.WHEAT_SEEDS));pot.setSoil(new ItemStack(Items.DIRT));pot.plant(new ItemStack(Items.WHEAT_SEEDS));
        pot.inventory().setStackInSlot(GardenPotEntity.FERTILIZER,new ItemStack(Items.BONE_MEAL,20));
        var packed=new ItemStack(GardenContent.CROP_POT_ITEM.get());pot.saveToItem(packed,regs);
        var stock=PackedContents.of(packed,regs);
        h.assertTrue(count(stock,Items.WHEAT_SEEDS)==1,"the lock was counted as stock: "+stock);
        h.assertTrue(count(stock,Items.DIRT)==1&&count(stock,Items.BONE_MEAL)==20,"pot stock should list soil and bone meal: "+stock);

        // Saved shapes beyond item stacks: a counted drawer, an oversized stack, a fluid, and sample keys.
        var tag=new CompoundTag();tag.putString("id","coppermine:project_table");
        var drawers=new ListTag();var entry=new CompoundTag();entry.putInt("Slot",0);entry.putInt("Quantity",500);entry.put("Type",stack("minecraft:cobblestone",1));drawers.add(entry);
        tag.put("Drawers",drawers);
        tag.put("Big",stack("minecraft:andesite",250));
        tag.put("Spare",stack("minecraft:andesite",6));
        var fluid=new CompoundTag();fluid.putString("id","minecraft:water");fluid.putInt("amount",1000);tag.put("Tank",fluid);
        tag.put("ArtisanTarget",stack("minecraft:diamond",1));
        tag.put("Gone",stack("someone:removed_item",3));
        var table=new ItemStack(ProjectTableContent.ITEM.get());table.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
        stock=PackedContents.of(table,regs);
        h.assertTrue(count(stock,Items.COBBLESTONE)==500,"a drawer's quantity should count: "+stock);
        h.assertTrue(count(stock,Items.ANDESITE)==256,"stacks over 99 should keep their count and merge: "+stock);
        h.assertTrue(count(stock,Items.DIAMOND)==0&&stock.size()==2,"samples, fluids and unknown items are not stock: "+stock);
        h.assertTrue(stock.getFirst().is(Items.COBBLESTONE),"the largest stock should come first");
        h.assertTrue(PackedContents.of(new ItemStack(ProjectTableContent.ITEM.get()),regs).isEmpty(),"an unpacked machine carries nothing");
        h.succeed();
    }
    private static int count(List<ItemStack> stock,net.minecraft.world.item.Item item){int n=0;for(var s:stock)if(s.is(item))n+=s.getCount();return n;}

    @GameTest(template="test_room",timeoutTicks=20)
    public static void theSupplyShelfPageListsEveryOffer(GameTestHelper h){
        var listings=MiningShop.listings();
        h.assertTrue(listings.size()==MiningShop.STOCK.size(),"every offer should have a listing");
        var seen=new HashSet<String>();
        for(int i=0;i<listings.size();i++){
            var l=listings.get(i);var o=MiningShop.STOCK.get(i);
            h.assertTrue(!l.stack().isEmpty()&&l.stack().getCount()==o.count()&&l.cost()==o.cost(),"listing "+o.id()+" should match its offer");
            h.assertTrue((l.requirement()==null)==o.unlock().isEmpty(),"listing "+o.id()+" should say what unlocks it");
            h.assertTrue(seen.add(o.id()),"duplicate shop id "+o.id());
            for(var all:o.unlock())for(var c:all)if(c.startsWith("fact:"))
                h.assertTrue(h.getLevel().getServer().getAdvancements().get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("coppermine",c.substring(5)))!=null,
                        "offer "+o.id()+" waits on a fact no advancement records: "+c);
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void potTimingMatchesHowPotsGrow(GameTestHelper h){
        h.assertTrue(GardenPotEntity.ripenTicks(false,1,false)==GardenPotEntity.CROP_TICKS,"a dry crop takes the full crop time");
        h.assertTrue(GardenPotEntity.ripenTicks(false,2,false)==GardenPotEntity.CROP_TICKS/2,"water halves it");
        h.assertTrue(GardenPotEntity.ripenTicks(true,1,false)==GardenPotEntity.TREE_TICKS,"a tree takes the full tree time");
        // Bone meal: a quarter of a crop every 200 ticks, so 1 + 300/200 = 2.5 growth a tick.
        h.assertTrue(GardenPotEntity.ripenTicks(false,1,true)==480,"bone meal should speed a crop to 480 ticks");
        var l=h.getLevel();
        for(boolean wet:new boolean[]{false,true}){
            var at=new BlockPos(wet?4:2,1,2);h.setBlock(at,GardenContent.CROP_POT.get());
            var pot=(GardenPotEntity)h.getBlockEntity(at);
            pot.setSoil(new ItemStack(Items.DIRT));pot.plant(new ItemStack(Items.WHEAT_SEEDS));if(wet)pot.pour(1000);
            int promised=pot.ticksLeft();
            h.assertTrue(promised==(wet?600:1200)&&pot.rate()==(wet?2:1),"pot promised "+promised+" ticks at rate "+pot.rate());
            var abs=h.absolutePos(at);
            for(int i=0;i<promised-1;i++)GardenPotEntity.tick(l,abs,l.getBlockState(abs),pot);
            h.assertTrue(!pot.ready()&&pot.ticksLeft()==1,"the pot ripened early or late: "+pot.ticksLeft());
            GardenPotEntity.tick(l,abs,l.getBlockState(abs),pot);
            h.assertTrue(pot.ready()&&pot.ticksLeft()==0,"the pot should be ripe when promised");
        }
        h.succeed();
    }
}
