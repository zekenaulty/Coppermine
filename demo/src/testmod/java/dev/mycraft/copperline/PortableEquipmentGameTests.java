package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Paid native Equipment and entity interactions, including capability changes after preview. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class PortableEquipmentGameTests {
    private static ToolmakingMenu equipment(ProjectTableGameTests.Bench bench,ServerPlayer player){
        var menu=new ToolmakingMenu(9,player.getInventory(),bench.table);
        player.containerMenu=menu;
        menu.broadcastChanges();
        return menu;
    }

    private static CompanionGolem companion(ServerPlayer owner){
        var golem=CompanionContent.TYPE.get().create(owner.serverLevel());
        golem.moveTo(owner.getX()+1,owner.getY(),owner.getZ(),0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        return golem;
    }

    private static CompanionWorkshop unpack(ItemStack packed,ServerPlayer owner){
        var workshop=companion(owner).workshop();
        workshop.load(packed.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound("Workshop"));
        return workshop;
    }

    private static void fitting(CompanionGolem golem,ServerPlayer owner,ItemStack part,boolean secondary){
        owner.setShiftKeyDown(secondary);
        owner.setItemInHand(InteractionHand.MAIN_HAND,part);
        golem.mobInteract(owner,InteractionHand.MAIN_HAND);
        owner.setShiftKeyDown(false);
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void ordinaryEquipmentFitsAPackedCompanionWithItsActualTable(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;
        var golem=companion(owner);
        golem.setCustomName(Component.literal("Copper porter"));
        golem.workshop().cargo.setStackInSlot(0,new ItemStack(Items.BREAD,6));
        var packed=CompanionRecovery.pack(h.getLevel(),golem);
        CustomData.update(DataComponents.CUSTOM_DATA,packed,data->data.putString("ForeignAttachment","keep me"));
        var original=packed.copy();
        var donorTable=new ProjectTableEntity(BlockPos.ZERO,ProjectTableContent.BLOCK.get().defaultBlockState());
        donorTable.setLevel(h.getLevel());
        donorTable.installDrawer(new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        donorTable.depositDrawer(-1,new ItemStack(Items.COPPER_INGOT,47),false);
        donorTable.setItem(0,new ItemStack(Items.OAK_LOG));
        donorTable.setPinned(true);
        var donor=new ItemStack(ProjectTableContent.ITEM.get());
        donorTable.saveToItem(donor,h.getLevel().registryAccess());
        var donorBefore=donor.copy();
        var menu=equipment(bench,owner);
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).mayPlace(packed)
                &&menu.getSlot(ToolmakingMenu.MATERIAL).mayPlace(donor),"Equipment slots refused a companion or Project Table");
        menu.getSlot(ToolmakingMenu.TOOL).set(packed);menu.getSlot(ToolmakingMenu.MATERIAL).set(donor);
        h.assertTrue(menu.status()==ToolmakingMenu.GOLEM_FIT&&!menu.preview().isEmpty()
                &&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&ItemStack.matches(donorBefore,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),"unpaid workshop preview mutated its body or table");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        var fitted=menu.getCarried();var restored=unpack(fitted,owner);
        h.assertTrue(menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty()
                &&restored.table()!=null&&restored.table().drawerSlots()==54&&restored.table().countItem(Items.COPPER_INGOT)==47
                &&restored.table().isPinned()&&restored.table().getItem(0).is(Items.OAK_LOG)
                &&restored.cargo.getStackInSlot(0).getCount()==6,"taking the result lost table state or did not consume exactly its donor");
        var before=original.get(DataComponents.CUSTOM_DATA).copyTag();var after=fitted.get(DataComponents.CUSTOM_DATA).copyTag();
        before.remove("Workshop");after.remove("Workshop");
        h.assertTrue(before.equals(after)&&original.getHoverName().equals(fitted.getHoverName())
                &&CompanionRecovery.mayDeploy(owner,fitted),"Equipment work changed the companion's identity, name, ownership, or ticket");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void refineryUpgradeRechecksTheToolGateAtPickupAndPaysOnce(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;var golem=companion(owner);
        var workshop=golem.workshop();
        workshop.fit(new ItemStack(ProjectTableContent.ITEM.get()),false);
        workshop.fit(new ItemStack(ProjectTableContent.BARREL_DRAWER.get()),false);
        workshop.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,29),false);
        workshop.table().setItem(0,new ItemStack(Items.OAK_LOG));workshop.table().setPinned(true);
        var packed=CompanionRecovery.pack(h.getLevel(),golem);var original=packed.copy();
        var menu=equipment(bench,owner);
        menu.getSlot(ToolmakingMenu.TOOL).set(packed);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get(),2));
        h.assertTrue(menu.status()==ToolmakingMenu.NEEDS_MODULE&&menu.preview().isEmpty(),"plain Equipment bypassed the refinery Toolmaking gate");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"blocked refinery consumed a donor");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.GOLEM_FIT&&!menu.preview().isEmpty(),"Toolmaking did not enable the refinery upgrade");
        bench.table.resetMachine(owner);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,owner);
        h.assertTrue(ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"stale preview bypassed removal of the Toolmaking Module");
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));menu.broadcastChanges();
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,owner);
        ItemStack received=ItemStack.EMPTY;
        for(var item:owner.getInventory().items)if(item.is(CompanionContent.COMPANION.get()))received=item;
        var restored=unpack(received,owner);
        h.assertTrue(!received.isEmpty()&&restored.refinery()!=null&&restored.table().drawerSlots()==54
                &&restored.table().countItem(Items.IRON_INGOT)==29&&restored.table().isPinned()
                &&restored.table().getItem(0).is(Items.OAK_LOG)&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,
                "shift pickup lost the original workshop or spent the wrong number of refineries");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,owner);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"empty result charged a second refinery");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void foreignAndRevokedCompanionBodiesCannotTakeEquipmentResults(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;var stranger=bench.viewer("Visitor");
        var golem=companion(owner);var packed=CompanionRecovery.pack(h.getLevel(),golem);
        var foreign=equipment(bench,stranger);
        foreign.getSlot(ToolmakingMenu.TOOL).set(packed.copy());
        foreign.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.ITEM.get()));
        h.assertTrue(foreign.status()==ToolmakingMenu.GOLEM_DENIED&&foreign.preview().isEmpty(),"another player could modify the bound companion");
        foreign.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,stranger);
        h.assertTrue(foreign.getCarried().isEmpty()&&foreign.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1,"foreign body fitting consumed material");
        var menu=equipment(bench,owner);
        menu.getSlot(ToolmakingMenu.TOOL).set(packed.copy());
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.ITEM.get()));
        h.assertTrue(!menu.preview().isEmpty(),"current owner could not preview the body upgrade");
        var deployed=companion(owner);deployed.deploy(owner,packed);
        CompanionRecovery.deployed(h.getLevel(),deployed);
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        h.assertTrue(menu.getCarried().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==1
                &&ItemStack.matches(packed,menu.getSlot(ToolmakingMenu.TOOL).getItem()),"an active or superseded body used a stale packed preview");
        menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.GOLEM_DENIED&&menu.preview().isEmpty(),"revocation did not clear the stale result");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void companionRightClickUpgradesRespectOwnershipCapacityAndGrade(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;var golem=companion(owner);
        var stranger=bench.viewer("Visitor");
        var forbidden=new ItemStack(ProjectTableContent.ITEM.get());
        fitting(golem,stranger,forbidden,false);
        h.assertTrue(golem.workshop().table()==null&&forbidden.getCount()==1,"visitor fitted an owner's companion");
        var tables=new ItemStack(ProjectTableContent.ITEM.get(),2);fitting(golem,owner,tables,false);
        h.assertTrue(golem.workshop().table()!=null&&tables.getCount()==1,"right-click did not pay one Project Table");
        fitting(golem,owner,tables,false);
        h.assertTrue(tables.getCount()==1,"duplicate Project Table was consumed");
        var skippedGrade=new ItemStack(ProjectTableContent.MATRICES.get(1).get());fitting(golem,owner,skippedGrade,false);
        h.assertTrue(skippedGrade.getCount()==1&&golem.workshop().table().matrixStacks()==0,"matrix grade prerequisite was bypassed");
        var matrices=new ItemStack(ProjectTableContent.MATRICES.get(0).get(),5);fitting(golem,owner,matrices,false);
        h.assertTrue(matrices.getCount()==1&&golem.workshop().table().matrixStacks()==16,"matrix stack did not consume exactly four open sockets");
        fitting(golem,owner,matrices,false);
        h.assertTrue(matrices.getCount()==1,"full matrix grade consumed another fitting");
        fitting(golem,owner,skippedGrade,false);
        h.assertTrue(skippedGrade.isEmpty()&&golem.workshop().table().matrixStacks()==40,"next matrix grade did not open after its prerequisite");
        var drawers=new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),ProjectTableEntity.MAX_EXTRA+1);
        for(int n=0;n<ProjectTableEntity.MAX_EXTRA+1;n++)fitting(golem,owner,drawers,false);
        h.assertTrue(drawers.getCount()==1&&golem.workshop().table().drawerSlots()==(ProjectTableEntity.MAX_EXTRA+1)*ProjectTableEntity.PAGE,
                "drawer fitting exceeded capacity or charged for a full workshop");
        var mechanical=new ItemStack(GridCraftingContent.MODULE.get());fitting(golem,owner,mechanical,false);
        h.assertTrue(!mechanical.isEmpty()&&!golem.workshop().table().hasModule(StationModule.MECHANICAL_CRAFTING),"plain portable table accepted a refinery-only module");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void companionRefineryPartsKeepTheirComponentsAndRejectDuplicateSockets(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;var golem=companion(owner);
        var refinery=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());fitting(golem,owner,refinery,false);
        h.assertTrue(refinery.isEmpty()&&golem.workshop().refinery()!=null,"right-click failed to fit the paid refinery");
        var plant=golem.workshop().refinery();
        var mesh=new ItemStack(RefinerContent.COPPER_MESH.get());mesh.set(DataComponents.CUSTOM_NAME,Component.literal("Fine copper weave"));
        var expected=mesh.copy();fitting(golem,owner,mesh,false);
        h.assertTrue(mesh.isEmpty()&&ItemStack.matches(expected,plant.meshes.getStackInSlot(RefineryMesh.COPPER.ordinal()-1)),"refinery mesh was not paid or lost its components");
        var duplicate=expected.copy();fitting(golem,owner,duplicate,false);
        h.assertTrue(ItemStack.matches(expected,duplicate),"duplicate mesh socket consumed its donor");
        var mechanical=new ItemStack(GridCraftingContent.MODULE.get());fitting(golem,owner,mechanical,false);
        var crafters=new ItemStack(com.simibubi.create.AllBlocks.MECHANICAL_CRAFTER.get(),3);fitting(golem,owner,crafters,true);
        h.assertTrue(mechanical.isEmpty()&&plant.table().hasModule(StationModule.MECHANICAL_CRAFTING)&&crafters.isEmpty(),"portable mechanical module or fed crafters were not installed");
        var core=new ItemStack(AdvancedWorksContent.COG_CORES.getFirst().get());fitting(golem,owner,core,false);
        h.assertTrue(core.isEmpty()&&plant.driveMultiplier()>1,"right-click cog core did not improve the portable drive");
        var mill=new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());mill.set(DataComponents.CUSTOM_NAME,Component.literal("Packed engine"));
        var millBefore=mill.copy();fitting(golem,owner,mill,true);
        h.assertTrue(mill.isEmpty()&&plant.engines.count(0)==1&&golem.workshop().gear.getStackInSlot(CompanionWorkshop.ENGINE).isEmpty(),
                "sneak fitting did not install the mill in the refinery rack");
        var hearth=new ItemStack(SolarThermalContent.HEARTH.get());hearth.set(DataComponents.CUSTOM_NAME,Component.literal("Field hearth"));
        var hearthBefore=hearth.copy();fitting(golem,owner,hearth,false);
        var secondHearth=hearthBefore.copy();fitting(golem,owner,secondHearth,false);
        h.assertTrue(hearth.isEmpty()&&!secondHearth.isEmpty()&&ItemStack.matches(hearthBefore,plant.hearth.sample()),"hearth fitting lost components or accepted two hearths");
        var restored=unpack(CompanionRecovery.pack(h.getLevel(),golem),owner);
        h.assertTrue(ItemStack.matches(expected,restored.refinery().meshes.getStackInSlot(RefineryMesh.COPPER.ordinal()-1))
                &&ItemStack.matches(millBefore,restored.refinery().engines.remove(0))
                &&ItemStack.matches(hearthBefore,restored.refinery().hearth.sample())&&restored.refinery().driveMultiplier()==plant.driveMultiplier(),
                "portable refinery parts changed or disappeared during packing");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void packedCompanionRejectsConflictingWorkshopsAndDuplicatePartsWithoutPayment(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;var golem=companion(owner);
        golem.workshop().fit(new ItemStack(ProjectTableContent.ITEM.get()),false);
        golem.workshop().table().depositDrawer(-1,new ItemStack(Items.DIAMOND,2),false);
        var packed=CompanionRecovery.pack(h.getLevel(),golem);var original=packed.copy();
        var donor=new AdvancedRefineryEntity(BlockPos.ZERO,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        donor.setLevel(h.getLevel());
        donor.table().depositDrawer(-1,new ItemStack(Items.EMERALD,3),false);
        var plant=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());plant.applyComponents(donor.collectComponents());var plantBefore=plant.copy();
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var menu=equipment(bench,owner);menu.getSlot(ToolmakingMenu.TOOL).set(packed);menu.getSlot(ToolmakingMenu.MATERIAL).set(plant);
        h.assertTrue(menu.preview().isEmpty(),"two occupied workshops were merged without a supported transfer");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        h.assertTrue(menu.getCarried().isEmpty()&&ItemStack.matches(original,menu.getSlot(ToolmakingMenu.TOOL).getItem())
                &&ItemStack.matches(plantBefore,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),"refused workshop collision consumed or changed either donor");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(ProjectTableContent.ITEM.get(),2));
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.QUICK_MOVE,owner);
        h.assertTrue(menu.preview().isEmpty()&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount()==2,"duplicate companion table was charged");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void shiftClickRoutesASpringCellIntoTheCompanionFittingSlot(GameTestHelper h){
        var bench=new ProjectTableGameTests.Bench(h);var owner=bench.p;
        var packed=CompanionRecovery.pack(h.getLevel(),companion(owner));
        var battery=new ItemStack(EquipmentContent.CELL_MATRIX.get());
        battery.set(DataComponents.CUSTOM_NAME,Component.literal("Expedition reserve"));
        DriveBattery.set(battery,333);
        var expected=battery.copy();
        owner.getInventory().setItem(9,battery);
        var menu=equipment(bench,owner);
        var tool=OmniToolGameTests.fresh();
        h.assertTrue(!menu.getSlot(ToolmakingMenu.MATERIAL).mayPlace(tool),"an empty bench accepted an Omni-Tool as material");
        menu.getSlot(ToolmakingMenu.TOOL).set(packed);
        h.assertTrue(menu.getSlot(ToolmakingMenu.MATERIAL).mayPlace(tool),"a companion's tool socket refused an Omni-Tool fitting");
        menu.clicked(ToolmakingMenu.PLAYER_FIRST,0,ClickType.QUICK_MOVE,owner);
        h.assertTrue(owner.getInventory().getItem(9).isEmpty()
                &&ItemStack.matches(expected,menu.getSlot(ToolmakingMenu.MATERIAL).getItem())
                &&menu.status()==ToolmakingMenu.GOLEM_FIT,"shift-click tried to replace the body instead of fitting its spring cell");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        var fitted=menu.getCarried();
        h.assertTrue(ItemStack.matches(expected,unpack(fitted,owner).battery())&&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),
                "spring fitting changed the cell's stored charge or did not pay its donor");
        menu.setCarried(ItemStack.EMPTY);menu.getSlot(ToolmakingMenu.TOOL).set(fitted);
        menu.getSlot(ToolmakingMenu.MATERIAL).set(expected.copy());
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        h.assertTrue(menu.getCarried().isEmpty()&&ItemStack.matches(expected,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),
                "a second spring cell replaced the occupied socket or was consumed");
        menu.getSlot(ToolmakingMenu.MATERIAL).set(ItemStack.EMPTY);
        owner.getInventory().setItem(9,tool);var expectedTool=tool.copy();
        menu.clicked(ToolmakingMenu.PLAYER_FIRST,0,ClickType.QUICK_MOVE,owner);
        h.assertTrue(owner.getInventory().getItem(9).isEmpty()
                &&ItemStack.matches(expectedTool,menu.getSlot(ToolmakingMenu.MATERIAL).getItem()),
                "shift-click did not route the Omni-Tool to the companion's fitting slot");
        menu.clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,owner);
        h.assertTrue(ItemStack.matches(expectedTool,unpack(menu.getCarried(),owner).tool())
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),
                "companion tool fitting lost the Omni identity or failed its payment");
        h.succeed();
    }
}
