package dev.mycraft.copperline;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real menu transactions for the early Equipment bench, including payment and changing table capabilities. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class EquipmentWorkbenchGameTests {
    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench) {
        var menu=new ToolmakingMenu(7,bench.p.getInventory(),bench.table);
        bench.p.containerMenu=menu;
        menu.broadcastChanges();
        return menu;
    }

    /** Exercise native menu opening/closing without requiring a remote client connection. */
    private static void localConnection(ServerPlayer player) {
        var wire=player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server,wire,player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
        };
    }

    private static void sameHistory(GameTestHelper h,ItemStack before,ItemStack after) {
        for(var component:List.of(ToolmakingContent.OMNI_ID.get(),ToolmakingContent.OMNI_XP.get(),
                ToolmakingContent.OMNI_CORE.get(),ToolmakingContent.OMNI_UPGRADES.get(),
                DataComponents.CUSTOM_NAME,DataComponents.ENCHANTMENTS))
            h.assertTrue(Objects.equals(before.get(component),after.get(component)),"equipment work lost "+component);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aPlainTableOpensEquipmentAndRejectsInvalidNavigation(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);localConnection(bench.p);
        var menu=bench.open(bench.p);
        h.assertTrue(!bench.table.hasModule(StationModule.TOOLMAKING),"fixture unexpectedly has a tooling module");
        menu.setCarried(new ItemStack(Items.STICK));
        h.assertTrue(!menu.clickMenuButton(bench.p,ProjectTableMenu.OPEN_TOOLMAKING),"navigation accepted a carried item");
        menu.setCarried(ItemStack.EMPTY);
        bench.p.setPos(bench.at.getX()+64,bench.at.getY(),bench.at.getZ());
        h.assertTrue(!menu.clickMenuButton(bench.p,ProjectTableMenu.OPEN_TOOLMAKING),"remote table navigation was accepted");
        bench.p.setPos(bench.at.getX()+.5,bench.at.getY(),bench.at.getZ()+1.5);
        h.assertTrue(menu.clickMenuButton(bench.p,ProjectTableMenu.OPEN_TOOLMAKING),"the plain table refused Equipment");
        h.assertTrue(bench.p.containerMenu instanceof ToolmakingMenu&&bench.p.containerMenu.stillValid(bench.p),
                "Equipment did not open at the plain table");
        h.assertTrue(!menu.clickMenuButton(bench.p,ProjectTableMenu.OPEN_TOOLMAKING),"a stale table menu reopened Equipment");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void copperBenchServicePaysHalfDurabilityPerIngotOnlyWhenTaken(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
        var tool=OmniToolGameTests.fresh();
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("First companion"));
        tool.enchant(h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.UNBREAKING),2);
        tool.setDamageValue(179);var original=tool.copy();
        h.assertTrue(tool.getMaxDamage()==180,"fixture is not the initial copper core");
        menu.getSlot(ToolmakingMenu.TOOL).set(tool);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,1));
        h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.detail()==1&&menu.preview().getDamageValue()==89,
                "one workshop ingot did not restore half the copper core");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.COPPER_INGOT,3));
        for(int i=0;i<3;i++)menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.detail()==2&&menu.preview().getDamageValue()==0,
                "full workshop repair did not quote exactly two ingots");
        h.assertTrue(ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==3,"an unpaid preview changed its inputs");
        var field=ToolmakingMenu.plan(original,new ItemStack(Items.COPPER_INGOT,3),bench.p);
        h.assertTrue(field.materialUse()==3&&field.result().getDamageValue()==44,"generic quarter repair received the workshop benefit");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        var repaired=menu.getCarried();
        h.assertTrue(!repaired.isEmpty()&&repaired.getDamageValue()==0&&menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"repair did not pay exactly the quoted two ingots");
        sameHistory(h,original,repaired);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"an empty result charged twice");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void lowCopperServiceRatesWaitForAUsefulNuggetBatchBeforeCharging(GameTestHelper h) {
        double prior=CopperlineConfig.COPPER_BENCH_REPAIR_PER_UNIT.get();
        try {
            CopperlineConfig.COPPER_BENCH_REPAIR_PER_UNIT.set(.01);
            var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
            var tool=OmniToolGameTests.fresh();tool.setDamageValue(20);var original=tool.copy();
            var nugget=com.simibubi.create.AllItems.COPPER_NUGGET.get();
            h.assertTrue(OmniMaintenance.copperBenchRepairPer(tool)==2,"fixture must restore two durability per full copper unit");
            menu.getSlot(ToolmakingMenu.TOOL).set(tool);
            for(int count:new int[]{1,4}) {
                menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(nugget,count));
                h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MORE&&menu.detail()==5&&menu.preview().isEmpty(),
                        "a sub-durability batch offered a paid repair or fell back to the ordinary rate");
                menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
                h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==count
                        &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),
                        "an insufficient copper batch consumed its material or changed the tool");
            }
            h.assertTrue(ToolmakingMenu.plan(original,new ItemStack(nugget),bench.p).result().getDamageValue()==15,
                    "the bench setting changed ordinary field repair");
            menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(nugget,5));
            h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.detail()==5&&menu.preview().getDamageValue()==19
                    &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"a sufficient copper batch failed its nonmutating preview");
            menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
            h.assertTrue(menu.getCarried().getDamageValue()==19&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),
                    "the useful nugget batch was not charged exactly once");
            sameHistory(h,original,menu.getCarried());
        } finally { CopperlineConfig.COPPER_BENCH_REPAIR_PER_UNIT.set(prior); }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aPlainTableKeepsAdvancedMetallurgyAndPrecisionTreatmentsGated(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);var original=OmniToolGameTests.fresh();
        menu.getSlot(ToolmakingMenu.TOOL).set(original);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,3));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"iron investment bypassed the module");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==3
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"blocked metallurgy consumed an input");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ToolmakingContent.TOOL_DRIVE_BEARING.get()));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"precision drive treatment bypassed the module");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.REDSTONE,16));
        h.assertTrue(menu.status()==ToolmakingMenu.TREAT&&!menu.preview().isEmpty(),"basic redstone treatment was gated");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(OmniTool.treatment(menu.getCarried(),OmniTreatment.Treatment.HASTE)==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"early treatment was not applied for its exact payment");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void attachmentFittingPaysTheActualItemAndPreservesItsSavedState(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
        var tool=OmniMaintenance.install(OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,500));
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Route keeper"));tool.setDamageValue(23);
        var original=tool.copy();var cord=new ItemStack(FieldKitContent.SURVEY_CORD.get());
        cord.set(DataComponents.CUSTOM_NAME,Component.literal("Home survey"));
        CustomData.update(DataComponents.CUSTOM_DATA,cord,data->{
            var mark=Copperline.child(data,SurveyCordItem.MARK);
            mark.putString("dimension",h.getLevel().dimension().location().toString());
            mark.putLong("pos",new BlockPos(25,70,-8).asLong());
        });
        var donor=cord.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(tool);menu.getSlot(ToolmakingMenu.MATERIAL).set(cord);
        h.assertTrue(menu.status()==ToolmakingMenu.ATTACH&&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&ItemStack.matches(donor,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),"attachment preview changed its inputs");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        var attached=menu.getCarried();
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty()
                &&ItemStack.matches(donor,OmniAttachments.attachment(attached,OmniAttachments.Type.SURVEY_CORD,bench.p.registryAccess())),
                "the fitted survey item lost components or was not paid");
        sameHistory(h,original,attached);
        h.assertTrue(attached.getDamageValue()==23&&OmniMaintenance.installed(attached)
                &&OmniMaintenance.settings(attached).equals(OmniMaintenance.settings(original)),"attachment fitting changed wear or maintenance settings");
        menu.setCarried(ItemStack.EMPTY);menu.getSlot(ToolmakingMenu.TOOL).set(attached);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(donor.copy());
        h.assertTrue(menu.status()==ToolmakingMenu.NOTHING_TO_DO&&menu.preview().isEmpty(),"duplicate attachment was offered");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(ItemStack.matches(donor,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),"duplicate fitting consumed its donor");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void aPlainTableAddsABeltDrawerWithoutLosingStockOrItsToolLink(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);var menu=equipment(bench);
        var belt=new ItemStack(BeltContent.BELT.get());belt.set(DataComponents.CUSTOM_NAME,Component.literal("Working stock"));
        BeltContent.identify(belt);BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data=BeltContent.read(belt);data.putUUID("Tool",UUID.randomUUID());
        var stock=BeltContent.storage(data,bench.p.registryAccess());
        h.assertTrue(BeltContent.insert(stock,new ItemStack(Items.IRON_INGOT,37)).isEmpty(),"fixture stock did not fit");
        BeltContent.saveStorage(belt,data,stock,bench.p.registryAccess());var original=belt.copy();
        menu.getSlot(ToolmakingMenu.TOOL).set(belt);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),3));
        h.assertTrue(menu.status()==ToolmakingMenu.BELT_FIT&&BeltContent.pages(BeltContent.read(menu.preview()))==2
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"drawer preview changed the original belt");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);var fitted=menu.getCarried();
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2
                &&BeltContent.pages(BeltContent.read(fitted))==2,"drawer fitting did not consume exactly one drawer");
        var before=BeltContent.read(original);var after=BeltContent.read(fitted);before.remove("Pages");after.remove("Pages");
        h.assertTrue(before.equals(after)&&fitted.getHoverName().equals(original.getHoverName())
                &&BeltContent.storage(BeltContent.read(fitted),bench.p.registryAccess()).typeCount(Items.IRON_INGOT)==37,
                "drawer fitting lost belt identity, link, name or stored supplies");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void removingTheModuleBlocksPickupAndRefreshesItsPreview(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));var menu=equipment(bench);
        var original=OmniToolGameTests.fresh();var toolId=OmniTool.id(original);
        menu.getSlot(ToolmakingMenu.TOOL).set(original);menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(Items.IRON_INGOT,3));
        h.assertTrue(menu.status()==ToolmakingMenu.INVEST&&!menu.preview().isEmpty(),"module did not enable iron investment");
        bench.table.resetMachine(bench.p);
        h.assertTrue(!bench.table.hasModule(StationModule.TOOLMAKING),"fixture could not remove the module");
        // Check payment against the live table before the next normal server synchronization.
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,bench.p);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==3
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"stale result bypassed module removal");
        menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"removed module left a stale preview");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.INVEST&&!menu.preview().isEmpty(),"installed module did not refresh the available work");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,bench.p);
        ItemStack delivered=ItemStack.EMPTY;
        for(var item:bench.p.getInventory().items)if(OmniTool.is(item))delivered=item;
        h.assertTrue(!delivered.isEmpty()&&toolId.equals(OmniTool.id(delivered))
                &&OmniTool.upgrades(delivered).units(Items.IRON_INGOT)==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"restored capability did not complete one paid investment");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void closingEquipmentReturnsPhysicalInputsWithoutGrantingItsPreview(GameTestHelper h) {
        var bench=new ProjectTableGameTests.Bench(h);localConnection(bench.p);var menu=equipment(bench);
        var tool=OmniToolGameTests.withXp(OmniToolGameTests.fresh(),OmniTool.Function.MINING,500);
        tool.setDamageValue(52);tool.set(DataComponents.CUSTOM_NAME,Component.literal("Unfinished service"));
        var original=tool.copy();menu.getSlot(ToolmakingMenu.TOOL).set(tool);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(OmniMaintenance.FITTING.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.SERVICE_FIT&&OmniMaintenance.installed(menu.preview())
                &&!OmniMaintenance.installed(original),"fixture has no unpaid maintenance preview");
        bench.p.closeContainer();
        h.assertTrue(bench.p.containerMenu==bench.p.inventoryMenu&&menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"closing left physical inputs in the Equipment menu");
        int tools=0,fittings=0;
        for(var item:bench.p.getInventory().items) {
            if(OmniTool.is(item)){tools+=item.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(item,original),"inventory return granted unpaid work or lost history");}
            if(OmniMaintenance.isFitting(item))fittings+=item.getCount();
        }
        for(var entity:h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(bench.at).inflate(4))) {
            var item=entity.getItem();
            if(OmniTool.is(item)){tools+=item.getCount();h.assertTrue(ItemStack.isSameItemSameComponents(item,original),"fallback drop granted unpaid work or lost history");}
            if(OmniMaintenance.isFitting(item))fittings+=item.getCount();
        }
        h.assertTrue(tools==1&&fittings==2,"closing lost or duplicated equipment inputs: tools="+tools+", fittings="+fittings);
        h.succeed();
    }
}
