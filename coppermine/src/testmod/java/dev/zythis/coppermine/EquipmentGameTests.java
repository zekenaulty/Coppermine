package dev.zythis.coppermine;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class EquipmentGameTests {
    @GameTest(template="test_room")
    public static void crashSavedFlightGrantIsReclaimedWithoutAnInMemorySession(GameTestHelper h){
        var p=actor(h);var gear=new ItemStack(EquipmentContent.HARNESS.get());DriveBattery.receive(gear,1000);
        p.setItemSlot(EquipmentSlot.CHEST,gear);p.getAbilities().mayfly=false;p.getAbilities().flying=false;
        h.assertTrue(FlightHarness.start(p),"start");
        var saved=p.saveWithoutId(new CompoundTag());var loaded=actor(h);loaded.load(saved);
        FlightHarness.recoverLoadedGrant(loaded);
        h.assertTrue(!FlightHarness.active(loaded)&&!loaded.getAbilities().mayfly&&!loaded.getAbilities().flying
                &&!loaded.getPersistentData().contains("coppermine_harness_flight"),"crash-loaded grant remained free flight");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void fullyPaidCappedEquipmentPromotesItsCoreWhenExperienceArrives(GameTestHelper h){
        var gear=new ItemStack(EquipmentContent.CHEST.get());var iron=new ItemStack(Items.IRON_INGOT,64);var p=actor(h);
        for(int i=0;i<32;i++)gear=ToolmakingMenu.plan(gear,iron,p).result();
        h.assertTrue(EquipmentProgress.units(gear)==32&&EquipmentProgress.data(gear).getInt("CoreTier")==0,"missing 32 iron steps before training");
        var id=EquipmentProgress.identity(gear);EquipmentProgress.experience(gear,"Travel",256);
        h.assertTrue(EquipmentProgress.data(gear).getInt("CoreTier")>=1&&EquipmentProgress.units(gear)==32&&EquipmentProgress.identity(gear).equals(id),"already-paid core required another investment");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void grindstoneRejectsLossyMergingButStillDisenchantsOneDevelopedItem(GameTestHelper h){
        var p=actor(h);var menu=new net.minecraft.world.inventory.GrindstoneMenu(9,p.getInventory());
        var first=new ItemStack(EquipmentContent.HELMET.get());first.setDamageValue(80);EquipmentProgress.experience(first,"Travel",100);
        first.enchant(h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING),1);
        var id=EquipmentProgress.identity(first);var second=first.copy();
        menu.getSlot(0).set(first);menu.getSlot(1).set(second);
        h.assertTrue(menu.getSlot(2).getItem().isEmpty()&&!menu.getSlot(0).getItem().isEmpty()&&!menu.getSlot(1).getItem().isEmpty(),"grindstone accepted a lossy merge");
        menu.getSlot(1).set(ItemStack.EMPTY);var output=menu.getSlot(2).getItem();
        h.assertTrue(!output.isEmpty()&&EquipmentProgress.identity(output).equals(id)&&EquipmentProgress.data(output).getLong("Travel")==100&&!output.isEnchanted(),"single-item disenchant lost development");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void wornEquipmentAndChestFallbackExplorationRetainOneIdentity(GameTestHelper h){
        var p=actor(h);var armor=new ItemStack(EquipmentContent.HELMET.get());
        var id=EquipmentProgress.identity(armor);p.setItemSlot(EquipmentSlot.HEAD,armor);
        armor.hurtAndBreak(10000,p,EquipmentSlot.HEAD);
        h.assertTrue(!armor.isEmpty() && EquipmentProgress.worn(armor) && EquipmentProgress.identity(armor).equals(id),
                "wear destroyed an invested equipment identity");
        var harness=new ItemStack(EquipmentContent.HARNESS.get());p.setItemSlot(EquipmentSlot.CHEST,harness);
        ExplorationSkill.travel(p,832,-194);
        h.assertTrue(EquipmentProgress.data(harness).getLong("Travel")==1,"chest fallback earned two travel credits");
        ExplorationSkill.travel(p,832,-194);
        h.assertTrue(EquipmentProgress.data(harness).getLong("Travel")==1,"revisits farmed gear experience");
        h.succeed();
    }
    private static ServerPlayer actor(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"Pilot"));
        p.setShiftKeyDown(false);return p;
    }
    @GameTest(template="test_room")
    public static void theBenchKeepsEquipmentIdentityAndAccountsForEveryInvestment(GameTestHelper h){
        var gear=new ItemStack(EquipmentContent.HELMET.get());
        var id=EquipmentProgress.identity(gear);
        gear.set(DataComponents.CUSTOM_NAME,Component.literal("Signalman's cap"));
        CustomData.update(DataComponents.CUSTOM_DATA,gear,t->t.putString("OtherMod","kept"));
        var copper=new ItemStack(Items.COPPER_INGOT,16);
        for(int i=0;i<5;i++){
            var plan=ToolmakingMenu.plan(gear,copper,actor(h));
            h.assertTrue(!plan.result().isEmpty() && plan.materialUse()==1+(i+1)/2,"investment cost lost its diminishing returns");
            gear=plan.result();
        }
        h.assertTrue(id.equals(EquipmentProgress.identity(gear)) && EquipmentProgress.units(gear)==5
                && gear.getHoverName().getString().equals("Signalman's cap")
                && DriveBattery.data(gear).getString("OtherMod").equals("kept"),"investment replaced identity or components");
        gear.setDamageValue(180);
        var repair=ToolmakingMenu.plan(gear,copper,actor(h));
        h.assertTrue(repair.materialUse()==3 && repair.result().getDamageValue()==0
                && EquipmentProgress.units(repair.result())==5,"repair consumed the wrong material or cleared investments");
        var fit=ToolmakingMenu.plan(repair.result(),new ItemStack(EquipmentContent.PLATE.get()),actor(h));
        h.assertTrue(EquipmentProgress.fitted(fit.result(),"laminate")==1 && fit.materialUse()==1,"fitting was lost");
        h.assertTrue(ToolmakingMenu.plan(fit.result(),new ItemStack(EquipmentContent.PLATE.get()),actor(h)).result().isEmpty(),
                "second fitting exceeded an untrained item's capacity");
        h.assertTrue(ToolmakingMenu.plan(gear,new ItemStack(EquipmentContent.GOVERNOR.get()),actor(h)).result().isEmpty(),
                "armor consumed a flight-only fitting");
        h.assertTrue(EquipmentContent.HARNESS.get().isValidRepairItem(new ItemStack(EquipmentContent.HARNESS.get()),copper),
                "harness cannot use its documented anvil repair material");
        var round=ItemStack.parse(h.getLevel().registryAccess(),fit.result().save(h.getLevel().registryAccess())).orElseThrow();
        h.assertTrue(ItemStack.matches(round,fit.result()),"equipment failed a native save round trip");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void harnessAndBatteryCompressionKeepChargeAndSourceComponents(GameTestHelper h){
        var chopper=new ItemStack(ChopperContent.ITEM.get());
        chopper.set(DataComponents.CUSTOM_NAME,Component.literal("Kestrel"));
        CustomData.update(DataComponents.CUSTOM_DATA,chopper,t->t.putInt("EngineInspection",7));
        var cell=new ItemStack(EquipmentContent.CELL.get());DriveBattery.receive(cell,7000);
        var sheet=new ItemStack(item("create:brass_sheet"));
        var grid=CraftingInput.of(3,3,List.of(ItemStack.EMPTY,new ItemStack(Items.STRING),ItemStack.EMPTY,
                sheet,chopper,sheet.copy(),ItemStack.EMPTY,cell,ItemStack.EMPTY));
        var recipe=h.getLevel().getRecipeManager().byKey(Copperline.id("rotor_harness")).orElseThrow().value();
        h.assertTrue(((net.minecraft.world.item.crafting.CraftingRecipe)recipe).matches(grid,h.getLevel()),"harness has no working native recipe");
        var harness=((net.minecraft.world.item.crafting.CraftingRecipe)recipe).assemble(grid,h.getLevel().registryAccess());
        h.assertTrue(harness.is(EquipmentContent.HARNESS.get()) && DriveBattery.charge(harness)==7000
                && harness.getHoverName().getString().equals("Kestrel") && DriveBattery.data(harness).getInt("EngineInspection")==7
                && DriveBattery.data(harness).getList("IntegratedParts",10).size()==2,"integrating the boat or cell lost state");
        var c=cell.copy();
        var compress=CraftingInput.of(3,3,List.of(sheet,c,sheet.copy(),c.copy(),new ItemStack(item("create:large_cogwheel")),c.copy(),sheet.copy(),c.copy(),sheet.copy()));
        var matrix=(net.minecraft.world.item.crafting.CraftingRecipe)h.getLevel().getRecipeManager().byKey(Copperline.id("spring_cell_matrix")).orElseThrow().value();
        var result=matrix.assemble(compress,h.getLevel().registryAccess());
        h.assertTrue(result.is(EquipmentContent.CELL_MATRIX.get())&&DriveBattery.charge(result)==28000
                &&DriveBattery.data(result).getList("IntegratedParts",10).size()==4,"compression lost stored drive work");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=80)
    public static void windingIsBoundedByTicksAndStopsWithTheShaft(GameTestHelper h){
        var station=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);
        station.cobbleEnabled=station.deepslateEnabled=station.refiningEnabled=false;
        h.assertTrue(station.table().installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module install");
        var p=actor(h);var menu=new ToolmakingMenu(19,p.getInventory(),station.table());p.containerMenu=menu;
        var cell=new ItemStack(EquipmentContent.CELL.get());menu.getSlot(ToolmakingMenu.TOOL).set(cell);
        for(int i=0;i<20;i++)menu.broadcastChanges();
        h.assertTrue(DriveBattery.charge(cell)<=64,"opening/replanning wound the cell repeatedly within one tick");
        h.runAfterDelay(5,()->{
            menu.broadcastChanges();h.assertTrue(DriveBattery.charge(cell)>0,"turning refinery did not wind its bench");
            h.getLevel().setBlockAndUpdate(station.getBlockPos().west(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(15,()->{
            int before=DriveBattery.charge(cell);
            for(int i=0;i<20;i++)menu.broadcastChanges();
            h.assertTrue(DriveBattery.charge(cell)==before && station.getSpeed()==0,"unpowered bench granted charge");
            menu.removed(p);h.succeed();
        });
    }
    @GameTest(template="test_room")
    public static void harnessAuthorityAndUnequipRestoreVanillaFlight(GameTestHelper h){
        var p=actor(h);var harness=new ItemStack(EquipmentContent.HARNESS.get());DriveBattery.receive(harness,1000);
        h.assertTrue(!FlightHarness.start(p),"unequipped player engaged flight");
        p.setItemSlot(EquipmentSlot.CHEST,harness);
        boolean prior=p.getAbilities().mayfly;
        h.assertTrue(FlightHarness.start(p),"charged worn harness did not engage");
        int paid=DriveBattery.charge(harness);
        FlightHarness.controls(p,ClockworkChopper.RISE);
        FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(DriveBattery.charge(harness)==paid-CopperlineConfig.flightCost() && p.getDeltaMovement().y>0
                && p.getAbilities().mayfly,"server did not own motion and charge");
        p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(!FlightHarness.active(p) && p.getAbilities().mayfly==prior,"unequipping left permanent flight");
        h.succeed();
    }
    @GameTest(template="test_room",batch="harness_refusals")
    public static void eachHarnessRefusalNamesItsOwnNextStepAndCostsNothing(GameTestHelper h){
        var p=actor(h);var harness=new ItemStack(EquipmentContent.HARNESS.get());
        refused(h,p,"Wear a Rotor Harness");
        p.setItemSlot(EquipmentSlot.CHEST,harness);
        refused(h,p,"unwound");
        DriveBattery.receive(harness,32+CopperlineConfig.flightCost()-1);
        refused(h,p,"unwound");
        DriveBattery.receive(harness,1000);
        harness.setDamageValue(harness.getMaxDamage()-1);
        h.assertTrue(EquipmentProgress.worn(harness),"fixture harness was not worn out");
        refused(h,p,"Repair");
        harness.setDamageValue(0);
        var seat=net.minecraft.world.entity.EntityType.PIG.create(h.getLevel());
        seat.setNoAi(true);seat.moveTo(p.position());h.getLevel().addFreshEntity(seat);
        h.assertTrue(p.startRiding(seat,true),"fixture player could not ride");
        refused(h,p,"Dismount");
        p.stopRiding();seat.discard();
        p.getCooldowns().addCooldown(EquipmentContent.HARNESS.get(),10);
        refused(h,p,"resetting");
        p.getCooldowns().removeCooldown(EquipmentContent.HARNESS.get());
        h.assertTrue(FlightHarness.refusal(p,harness)==null && FlightHarness.start(p),"a ready harness was still refused");
        FlightHarness.stop(p,false,"");h.succeed();
    }
    private static void refused(GameTestHelper h,ServerPlayer p,String step){
        var gear=FlightHarness.equipped(p);int charge=DriveBattery.charge(gear);
        var reason=FlightHarness.refusal(p,gear);
        h.assertTrue(reason!=null && reason.getString().contains(step),"refusal did not say "+step+": "+reason);
        h.assertTrue(!FlightHarness.start(p) && !FlightHarness.active(p) && DriveBattery.charge(gear)==charge,step+" refusal engaged or spent charge");
    }
    @GameTest(template="test_room")
    public static void aCuriosBackSlotKeepsTheChestArmorAndDrainsOnlyOneHarness(GameTestHelper h){
        if(!ModList.get().isLoaded("curios")){h.succeed();return;}
        var p=actor(h);var gear=new ItemStack(EquipmentContent.CHEST.get());p.setItemSlot(EquipmentSlot.CHEST,gear);
        var harness=new ItemStack(EquipmentContent.HARNESS.get());DriveBattery.receive(harness,2000);
        var inventory=top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow();
        var back=inventory.getStacksHandler("back").orElseThrow();
        back.getStacks().setStackInSlot(0,harness);
        h.assertTrue(p.getItemBySlot(EquipmentSlot.CHEST).is(gear.getItem()) && FlightHarness.equipped(p)==harness,
                "back slot displaced armor or returned a copied stack");
        h.assertTrue(FlightHarness.start(p),"native Curios harness failed to engage");
        int before=DriveBattery.charge(harness);
        FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(DriveBattery.charge(harness)==before-CopperlineConfig.flightCost(),"slot integration duplicated flight drain");
        back.getStacks().setStackInSlot(0,ItemStack.EMPTY);FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(!FlightHarness.active(p),"removing the back slot left an active controller");
        h.succeed();
    }
    @GameTest(template="test_room")
    public static void depletedAndDimensionChangedHarnessesReleaseTheirController(GameTestHelper h){
        var p=actor(h);var harness=new ItemStack(EquipmentContent.HARNESS.get());DriveBattery.receive(harness,1000);
        p.setItemSlot(EquipmentSlot.CHEST,harness);
        p.getAbilities().mayfly=true;p.getAbilities().setFlyingSpeed(.075f);
        h.assertTrue(FlightHarness.start(p),"initial start");
        DriveBattery.spend(harness,DriveBattery.charge(harness));FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(!FlightHarness.active(p)&&p.getAbilities().mayfly&&p.getAbilities().getFlyingSpeed()==.075f,
                "depletion removed a pre-existing flight ability");
        p.getCooldowns().removeCooldown(EquipmentContent.HARNESS.get());DriveBattery.receive(harness,1000);
        p.getAbilities().mayfly=false;
        h.assertTrue(FlightHarness.start(p),"second start");
        var nether=p.server.getLevel(net.minecraft.world.level.Level.NETHER);
        p.setServerLevel(nether);FlightHarness.tick(new PlayerTickEvent.Post(p));
        h.assertTrue(!FlightHarness.active(p)&&!p.getAbilities().mayfly,"dimension transition retained flight grant");
        p.setServerLevel(h.getLevel());h.succeed();
    }
}
