package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.EventHooks;

/** A recipe matched to reserved station stock and, for placed manual work, the operator's personal supplies. */
final class ProjectCrafting {
    private ProjectCrafting() {}
    record Plan(RecipeHolder<CraftingRecipe> recipe, CraftingInput.Positioned grid, List<ItemStack> fullGrid,
                int[] source, ItemStack output, ProjectPlayerIngredients personal) {}

    static Plan plan(ServerPlayer player, ProjectTableEntity table) {
        return plan(player,table,null);
    }
    static Plan plan(ServerPlayer player, ProjectTableEntity table, ResourceLocation priorRecipe) {
        return plan(player.serverLevel(),player,table,priorRecipe,false);
    }
    record Reserved(CraftingInput.Positioned positioned,List<ItemStack> grid,int[] source,ProjectPlayerIngredients personal){}
    static boolean canPin(ServerPlayer player, ProjectTableEntity table) {
        var current = plan(player,table);
        if (current == null) return false;
        // The physical grid may contain large stacks; a pin records a single unit in each occupied cell.
        // Check that normalization still names a valid recipe with the same output before saving a pattern.
        var normalized = plan(player.serverLevel(),player,table,current.recipe().id(),true);
        return normalized != null && current.recipe().id().equals(normalized.recipe().id())
                && ItemStack.matches(current.output(),normalized.output());
    }
    private static Plan plan(ServerLevel level, ServerPlayer player, ProjectTableEntity table, ResourceLocation priorRecipe, boolean normalize) {
        var personal=table.isPinned()?ProjectPlayerIngredients.capture(player,table):null;
        var reserved=reserve(table,normalize,false,personal);
        return reserved==null?null:match(level,player,reserved,priorRecipe);
    }
    static Reserved reserve(ProjectTableEntity table,boolean normalize){return reserve(table,normalize,false);}
    static Reserved reserve(ProjectTableEntity table,boolean normalize,boolean automated){
        return reserve(table,normalize,automated,null);
    }
    private static Reserved reserve(ProjectTableEntity table,boolean normalize,boolean automated,ProjectPlayerIngredients personal){
        int tableSlots=table.isPinned()?ProjectTableEntity.GRID+table.drawerSlots():9;
        int[] source = new int[9], used = new int[tableSlots+(personal==null?0:personal.size())];
        Arrays.fill(source, -1);
        var grid = new ArrayList<ItemStack>(9);
        for (int i = 0; i < 9; ++i) {
            var real = table.getItem(i);
            var wanted = table.isPinned() ? table.pattern(i) : normalize ? real.copyWithCount(1) : real;
            grid.add(wanted.copy());
            if (!wanted.isEmpty() && ItemStack.isSameItemSameComponents(wanted, real)) {
                source[i] = i;
                ++used[i];
            }
        }
        for (int i = 0; i < 9; ++i) {
            var wanted = grid.get(i);
            if (wanted.isEmpty() || source[i] >= 0) continue;
            // Real grid, station drawer, then the manual operator's inventory and belt; reserve each unit once.
            for (int s = 0; s < used.length; ++s) {
                var candidate=s<tableSlots?table.getItem(s):personal.item(s-tableSlots);
                int count=s>=tableSlots?personal.count(s-tableSlots)
                    :s<ProjectTableEntity.GRID?candidate.getCount():automated?table.automationCount(s):table.drawerCount(s);
                if (count>used[s] && ItemStack.isSameItemSameComponents(wanted,candidate)) {
                    source[i] = s; ++used[s]; break;
                }
            }
            if (source[i] < 0) return null;
        }
        var positioned = CraftingInput.ofPositioned(3, 3, grid);
        return positioned.input().isEmpty()?null:new Reserved(positioned,grid,source,personal);
    }
    static Plan match(ServerLevel level,ServerPlayer player,Reserved reserved,ResourceLocation priorRecipe){
        var positioned=reserved.positioned();var input=positioned.input();
        var integration = level.getRecipeManager().getRecipeFor(IntegrationContent.PLANS.get(),input,level);
        var match = integration.isPresent() ? integration : priorRecipe == null ? level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                : level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level, priorRecipe);
        if (match.isEmpty()) return null;
        var recipe = match.get();
        if (recipe.value() instanceof IntegrationPlan plan) {
            if (player==null || plan.blockers(IntegrationPlan.Mastery.earned(player),input,level.registryAccess()) != 0) return null;
        } else if (player!=null) {
            if(!new ResultContainer().setRecipeUsed(level,player,recipe))return null;
        } else if(!recipe.value().isSpecial() && level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING)) {
            return null; // No player recipe book authorizes a normal recipe on this unattended port.
        }
        var out = recipe.value().assemble(input, level.registryAccess());
        return out.isEmpty() || !out.isItemEnabled(level.enabledFeatures()) ? null
                : new Plan(recipe, positioned,reserved.grid(),reserved.source(),out,reserved.personal());
    }

    /** Generate remainders against the exact positioned recipe before mutating any inventory. */
    static List<ItemStack> remaining(Plan plan, ServerPlayer player) {
        var previous = CommonHooks.getCraftingPlayer();
        CommonHooks.setCraftingPlayer(player);
        try {
            return plan.recipe.value().getRemainingItems(plan.grid.input()).stream().map(ItemStack::copy).toList();
        } finally { CommonHooks.setCraftingPlayer(previous); }
    }

    /** Player crafts may refund a container to the owner's bag if the table cannot keep it. */
    static List<ItemStack> payManual(ProjectTableEntity table,Plan plan,List<ItemStack> remainders,long expectedRevision,ServerPlayer player){
        if(table.isRemoved()||table.revision()!=expectedRevision)return null;
        var personal=plan.personal();
        if(personal!=null&&!personal.matches())return null;
        var refunds=new ArrayList<ItemStack>();
        var tx=ProjectCraftPayment.plan(table,plan,remainders,refunds);
        if(tx==null||table.isRemoved()||table.revision()!=expectedRevision||personal!=null&&!personal.matches())return null;
        if(personal!=null)personal.commit();
        tx.commit(null,plan.output(),player); // keep an unrelated, already-paid machine batch
        return refunds;
    }

    static void award(Plan plan, ItemStack made, ServerPlayer player, ProjectTableMenu menu) {
        made.onCraftedBy(player.serverLevel(), player, made.getCount());
        // Observers receive the recipe's physical 3x3 arrangement, including slots supplied from stock.
        var items = NonNullList.withSize(9,ItemStack.EMPTY);
        for (int i=0; i<9; i++) items.set(i,plan.fullGrid.get(i).copy());
        var ingredients = new TransientCraftingContainer(menu,3,3,items);
        EventHooks.firePlayerCraftingEvent(player, made, ingredients);
        var holder = new ResultContainer();
        holder.setRecipeUsed(plan.recipe);
        holder.awardUsedRecipes(player, plan.fullGrid);
    }
}
