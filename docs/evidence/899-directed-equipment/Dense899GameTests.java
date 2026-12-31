package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Directed QA only. Run on its own in a disposable GameTest server with default config. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class Dense899GameTests {
    private static ItemStack newItem(boolean shotgun) {
        var g = new ItemStack(shotgun ? FlintlockContent.SHOTGUN.get() : FlintlockContent.PISTOL.get());
        PistolProgression.identify(g);
        PistolProgression.refresh(g);
        return g;
    }

    @GameTest(template="test_room",batch="deep899")
    public static void denseHistoryAndCustomPrices(GameTestHelper h) {
        var metals = new ArrayList<Item>();
        BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP).keySet().stream().sorted()
            .forEach(k -> metals.add(BuiltInRegistries.ITEM.get(k)));
        metals.remove(Items.NETHERITE_INGOT);
        metals.add(Items.NETHERITE_INGOT);
        var access = h.getLevel().registryAccess();
        for (boolean shotgun : List.of(false,true)) {
            String kind = shotgun ? "shotgun" : "pistol";
            var one = newItem(shotgun);
            var full = newItem(shotgun);
            for (int i=0; i<400; i++) PistolProgression.onConfirmedHit(full,1);
            full = ToolmakingMenu.planAtTable(full,new ItemStack(FlintlockContent.BARREL.get()),null,false,true).result();
            full = ToolmakingMenu.quote(full,new ItemStack(com.simibubi.create.AllItems.POLISHED_ROSE_QUARTZ.get(),4),null,true,true,true).result();
            int spent = 0;
            for (var metal : metals) {
                one = ToolmakingMenu.planAtTable(one,new ItemStack(metal,1),null,true,true).result();
                var offer = new ItemStack(metal,ToolmakingMenu.QUOTE_UNITS);
                var plan = ToolmakingMenu.quote(full,offer,null,true,true,true);
                spent += plan.materialUse();
                full = plan.result();
                h.assertTrue(!one.isEmpty() && !full.isEmpty(),kind+" blocked "+metal);
                h.assertTrue(ToolmakingMenu.quote(full,offer,null,true,true,false).result().isEmpty(),kind+" still increasing "+metal);
            }
            h.assertTrue(PistolProgression.investments(one)==metals.size(),kind+" missing a metal");
            System.out.println("ITEM899 "+kind+"-one "+one.save(access));
            System.out.println("ITEM899 "+kind+"-full "+full.save(access));
            System.out.println("CHECK899 "+kind+" metals="+metals.size()+" paid="+spent+" credits="+PistolProgression.investments(full)
                +" material="+Metalwork.bonus(full).damage()+" damage="+PistolProgression.damage(full));
            for (boolean reverse : List.of(false,true)) {
                var order = new ArrayList<>(metals);
                if (reverse) java.util.Collections.reverse(order);
                var copy = newItem(shotgun);
                for (int i=0; i<400; i++) PistolProgression.onConfirmedHit(copy,1);
                copy = ToolmakingMenu.planAtTable(copy,new ItemStack(FlintlockContent.BARREL.get()),null,false,true).result();
                copy = ToolmakingMenu.quote(copy,new ItemStack(com.simibubi.create.AllItems.POLISHED_ROSE_QUARTZ.get(),4),null,true,true,true).result();
                int items = 0;
                for (int pass=1; pass<=5; pass++) {
                    int oldCount = PistolProgression.investments(copy);
                    for (var metal : order) {
                        var plan = ToolmakingMenu.quote(copy,new ItemStack(metal,ToolmakingMenu.QUOTE_UNITS),null,true,true,true);
                        if (plan.result().isEmpty()) continue;
                        items += plan.materialUse();
                        copy = plan.result();
                    }
                    int credits = PistolProgression.investments(copy);
                    System.out.println("ORDER899 "+kind+" reverse="+reverse+" pass="+pass+" paid="+items+" credits="+credits
                        +" material="+Metalwork.bonus(copy).damage()+" damage="+PistolProgression.damage(copy));
                    if (credits==oldCount) break;
                }
            }
            var bench = new ProjectTableGameTests.Bench(h);
            bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
            var bag = bench.p.getInventory();
            var menu = new ToolmakingMenu(7,bag,bench.table);
            bench.p.containerMenu = menu;
            var gun = newItem(shotgun);
            menu.getSlot(ToolmakingMenu.TOOL).set(gun.copy());
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,8));
            int old = menu.action(true);
            h.assertTrue(menu.cost(false)==1 && menu.cost(true)==8,"initial "+kind);
            double base = CopperlineConfig.investBaseCost(), growth = CopperlineConfig.investCostGrowth(), fall = CopperlineConfig.investFalloff();
            try {
                CopperlineConfig.INVEST_BASE_COST.set(2d);
                CopperlineConfig.INVEST_COST_GROWTH.set(0d);
                CopperlineConfig.INVEST_FALLOFF.set(1d);
                h.assertTrue(!menu.clickMenuButton(bench.p,old) && ItemStack.matches(gun,menu.workpiece())
                    && menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==8,kind+" sold stale quote");
                int live = menu.action(true);
                var quoted = menu.preview(true).copy();
                h.assertTrue(live!=old && menu.cost(false)==2 && menu.cost(true)==8
                    && PistolProgression.investments(quoted)==4 && Metalwork.bonus(quoted).damage()==1f
                    && PistolProgression.tier(quoted)==0 && Metalwork.paid(quoted,Items.IRON_INGOT)==4,kind+" wrong flat price");
                h.assertTrue(menu.clickMenuButton(bench.p,live) && !menu.clickMenuButton(bench.p,live)
                    && !menu.getSlot(ToolmakingMenu.MATERIAL).hasItem() && bag.countItem(Items.IRON_INGOT)==0
                    && bag.countItem(gun.getItem())==1 && bag.findSlotMatchingItem(quoted)>=0,kind+" settlement");
                var tender = new ItemStack(ResourceCompression.tierItem(Items.IRON_BLOCK,3));
                var plan = ToolmakingMenu.quote(quoted,tender,null,true,true,true);
                var next = plan.result();
                h.assertTrue(PistolProgression.investments(next)==260 && plan.materialUse()==1
                    && Metalwork.payment(tender).value()-plan.change()==512
                    && Arrays.equals(ArmorInvestments.credits(PistolProgression.data(next)).getIntArray("minecraft:iron_ingot"),new int[]{0,260})
                    && ItemStack.matches(next,ItemStack.parse(access,next.save(access)).orElseThrow()),kind+" 256-step payment");
                System.out.println("CHECK899 "+kind+" stale refused, 8 iron spent for 4 credits, +1 damage, replay refused, 256 more for 512 with change "+plan.change());
            } finally {
                CopperlineConfig.INVEST_BASE_COST.set(base);
                CopperlineConfig.INVEST_COST_GROWTH.set(growth);
                CopperlineConfig.INVEST_FALLOFF.set(fall);
            }
        }
        h.succeed();
    }
}
