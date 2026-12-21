package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.Objects;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Paid Gathering fittings use the actual early Equipment menu and keep existing capacity and duplicate guards. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GatheringEquipmentGameTests {
    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench) {
        var menu=new ToolmakingMenu(7,bench.p.getInventory(),bench.table);
        bench.p.containerMenu=menu;
        menu.broadcastChanges();
        return menu;
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void chuteGatheringFitsAtAPlainTableAndPaysOnce(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
        h.assertTrue(!bench.table.hasModule(StationModule.TOOLMAKING),"fixture unexpectedly has Toolmaking");
        var tool=OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,90);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Generator companion"));
        tool.setDamageValue(17);var original=tool.copy();
        var belt=new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var linked=BeltContent.read(belt);linked.putUUID("Tool",OmniTool.id(original));BeltContent.write(belt,linked);
        bench.p.setItemInHand(InteractionHand.OFF_HAND,belt);
        var chutes=new ItemStack(AllBlocks.CHUTE.get().asItem(),3);
        menu.getSlot(ToolmakingMenu.TOOL).set(tool);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).mayPlace(chutes),"Equipment refused a real chute in its material slot");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(chutes);
        for(int i=0;i<3;i++)menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.TREAT&&menu.detail()==1
                &&OmniTool.treatment(menu.preview(),OmniTreatment.Treatment.GATHERING)==1,
                "the plain table did not preview one chute for Gathering");
        h.assertTrue(ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==3,"an unpaid preview changed its inputs");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        var fitted=menu.getCarried();var paid=fitted.copy();
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2
                &&OmniTool.treatment(fitted,OmniTreatment.Treatment.GATHERING)==1&&OmniTool.room(fitted)==0,
                "Gathering did not consume exactly one chute and one earned treatment slot");
        h.assertTrue(Objects.equals(OmniTool.id(original),OmniTool.id(fitted))
                &&OmniTool.experience(original).equals(OmniTool.experience(fitted))
                &&fitted.getHoverName().equals(original.getHoverName())&&fitted.getDamageValue()==original.getDamageValue(),
                "the fitting replaced tool identity, experience, name or wear");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(ItemStack.matches(paid,menu.getCarried())&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,
                "taking the empty result charged twice or changed the fitted tool");
        var drops=new java.util.ArrayList<ItemEntity>();
        drops.add(new ItemEntity(h.getLevel(),bench.at.getX(),bench.at.getY(),bench.at.getZ(),new ItemStack(Items.COBBLESTONE,2)));
        OmniTool.treatDrops(fitted,h.getLevel(),bench.p,drops);
        h.assertTrue(drops.isEmpty()&&BeltContent.storage(BeltContent.read(belt),bench.p.registryAccess()).typeCount(Items.COBBLESTONE)==2
                &&bench.p.getInventory().countItem(Items.COBBLESTONE)==0,"fitting Gathering broke the tool's existing belt link");

        menu.setCarried(ItemStack.EMPTY);menu.getSlot(ToolmakingMenu.TOOL).set(fitted);
        for(var alternative:new ItemStack[]{new ItemStack(AllBlocks.CHUTE.get().asItem(),2),new ItemStack(Items.HOPPER,2)}) {
            menu.getSlot(ToolmakingMenu.MATERIAL).set(alternative);
            h.assertTrue(menu.status()==ToolmakingMenu.AT_MAX&&menu.preview().isEmpty(),"a second Gathering fitting was offered");
            menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
            h.assertTrue(menu.getCarried().isEmpty()&&ItemStack.matches(paid,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                    &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"duplicate Gathering consumed a fitting");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void chuteUsesEarnedCapacityAndHopperRemainsAnEarlyAlternative(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
        var full=OmniTool.treat(OmniToolGameTests.fresh(),OmniTreatment.Treatment.HASTE);
        var before=full.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(full);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(AllBlocks.CHUTE.get().asItem(),2));
        h.assertTrue(OmniTool.room(full)==0&&menu.status()==ToolmakingMenu.NEEDS_ROOM&&menu.preview().isEmpty(),
                "the chute bypassed the tool's occupied treatment capacity");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getCarried().isEmpty()&&ItemStack.matches(before,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"a blocked fitting consumed an input");

        var grown=OmniToolGameTests.withXp(full,OmniTool.Function.MINING,220);var toolId=OmniTool.id(grown);
        menu.getSlot(ToolmakingMenu.TOOL).set(grown);
        h.assertTrue(menu.status()==ToolmakingMenu.TREAT&&OmniTool.room(grown)==1,"earned capacity did not enable Gathering");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,bench.p);
        var delivered=bench.p.getInventory().items.stream()
                .filter(s->OmniTool.is(s)&&Objects.equals(OmniTool.id(s),toolId)).toList();
        h.assertTrue(delivered.size()==1&&OmniTool.treatment(delivered.getFirst(),OmniTreatment.Treatment.HASTE)==1
                &&OmniTool.treatment(delivered.getFirst(),OmniTreatment.Treatment.GATHERING)==1
                &&menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,
                "shift-taking Gathering did not deliver one developed tool for one chute");

        menu.getSlot(ToolmakingMenu.TOOL).set(OmniToolGameTests.fresh());
        var hoppers=new ItemStack(Items.HOPPER,2);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).mayPlace(hoppers),"the existing hopper alternative was removed");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(hoppers);
        h.assertTrue(menu.status()==ToolmakingMenu.TREAT&&!bench.table.hasModule(StationModule.TOOLMAKING),
                "the hopper lost its early Equipment fitting");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(OmniTool.treatment(menu.getCarried(),OmniTreatment.Treatment.GATHERING)==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"the hopper alternative did not pay exactly once");
        h.succeed();
    }
}
