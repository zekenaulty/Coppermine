package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Navigation must return the physical tool and supplies, never a result preview or a fresh replacement tool. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationNavigationGameTests {
    @GameTest(template="test_room",timeoutTicks=40)
    public static void returningFromToolingKeepsTheExactToolAndSuppliesAndRejectsStaleActions(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        bench.table.setItem(ProjectTableEntity.GRID,new ItemStack(Items.IRON_INGOT,19));
        var player=bench.p;
        // NeoForge inspects negotiated channel attributes while opening a menu. Keep its real menu lifecycle,
        // and replace only the socket transport, as the other native GUI GameTests do.
        var wire=player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server,wire,player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){/* no client at this endpoint */}
        };
        var menu=new ToolmakingMenu(7,player.getInventory(),bench.table);
        var tool=OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,500);
        tool=OmniTool.invest(tool,Items.GOLD_INGOT);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Workshop heirloom"));
        tool.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),2);
        tool.setDamageValue(71);
        var original=tool.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(tool);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,7));
        h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.preview().getDamageValue()<original.getDamageValue(),
                "fixture must contain a distinct, unpaid repair preview");

        h.assertTrue(!menu.clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH),"a menu that is not the active menu accepted navigation");
        player.containerMenu=menu;
        h.assertTrue(!menu.clickMenuButton(player,999),"unknown action accepted");
        menu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!menu.clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH),"navigation accepted a carried stack");
        menu.setCarried(ItemStack.EMPTY);
        player.setPos(bench.at.getX()+64,bench.at.getY(),bench.at.getZ());
        h.assertTrue(!menu.clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH),"remote navigation accepted");
        h.assertTrue(ItemStack.matches(menu.getSlot(ToolmakingMenu.TOOL).getItem(),original)
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==7,"a rejected action changed bench inputs");
        player.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);

        h.assertTrue(menu.clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH),"valid navigation was refused");
        h.assertTrue(player.containerMenu instanceof ProjectTableMenu,"did not return to the shared Workbench");
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"physical inputs remained in the closed bench");
        h.assertTrue(!menu.clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH),"a stale navigation action ran twice");

        // Count both normal inventory returns and any native drop fallback; neither may duplicate the inputs.
        int tools=0,copper=0;
        for(var stack:player.getInventory().items) {
            if(OmniTool.is(stack)) { tools+=stack.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(stack,original),"inventory tool lost identity, XP, wear, name or enchantments"); }
            if(stack.is(Items.COPPER_INGOT)) copper+=stack.getCount();
        }
        for(var drop:h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(bench.at).inflate(4))) {
            var stack=drop.getItem();
            if(OmniTool.is(stack)) { tools+=stack.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(stack,original),"returned tool was replaced or repaired without payment"); }
            if(stack.is(Items.COPPER_INGOT)) copper+=stack.getCount();
        }
        h.assertTrue(tools==1&&copper==7,"navigation lost or duplicated inputs: tools="+tools+", copper="+copper);
        h.assertTrue(bench.table.countItem(Items.IRON_INGOT)==19,"navigation changed shared supplies");
        h.succeed();
    }
}
