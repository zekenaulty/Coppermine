package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HeaterAssemblyGameTests {
    private static final String RECEIPT = "fanworks/made_electric_kiln_heater";
    private static final int LESSONS = IntegrationPlan.Mastery.KILN.bit | IntegrationPlan.Mastery.BLAST.bit;

    private static ItemStack charged(ItemStack item, int fe) {
        if (fe != 0) {
            var tag = new CompoundTag();
            tag.putInt("StoredEnergy", fe);
            item.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        }
        return item;
    }

    private static List<ItemStack> parts(int fe) {
        var wire = new ItemStack(LightingContent.WIRE_ITEM.get());
        var tube = new ItemStack(AllItems.ELECTRON_TUBE.get());
        return List.of(wire.copy(), tube.copy(), wire.copy(),
                charged(new ItemStack(PowerContent.BATTERIES.getFirst().get()), fe),
                new ItemStack(FanModuleContent.THERMAL_EXCHANGER.get()), new ItemStack(AllBlocks.BRASS_CASING.asItem()),
                wire.copy(), tube.copy(), wire.copy());
    }

    private static void stage(ProjectTableGameTests.Bench b, List<ItemStack> parts) {
        for (int i = 0; i < 9; i++) b.table.setItem(i, parts.get(i).copy());
    }

    private static void unchanged(ProjectTableGameTests.Bench b, List<ItemStack> parts) {
        for (int i = 0; i < 9; i++) b.slot(i, parts.get(i));
        b.h.assertTrue(!Copperline.has(b.p, RECEIPT), "refusal issued a heater receipt");
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void heaterUsesExchangerLessonsAndPaysOnlyForTheExactPreview(GameTestHelper h) {
        var plan = FabricationKnowledgeGameTests.plan(h, "electric_kiln_heater");
        h.assertTrue(plan.missing(0) == LESSONS && plan.requires().equals(
                FabricationKnowledgeGameTests.plan(h, "thermal_exchanger").requires()), "wrong heater lessons for this profile");
        var b = new ProjectTableGameTests.Bench(h);
        var full = parts(16_384);
        stage(b, full);
        Copperline.record(b.p, Copperline.KILN);
        var locked = b.open(b.p);
        h.assertTrue(locked.missingMastery() == IntegrationPlan.Mastery.BLAST.bit && locked.getSlot(0).getItem().isEmpty(),
                "heater bypassed the depot trial");
        Copperline.record(b.p, FanCommission.HOT);
        var menu = b.open(b.p);
        var expected = charged(new ItemStack(PowerContent.HEATER.get()), 16_384);
        h.assertTrue(ItemStack.matches(menu.getSlot(0).getItem(), expected), "preview lost the full charge");
        for (int i = 0; i < 36; i++) b.p.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        b.shift(menu, b.p);
        unchanged(b, full);
        var excess = parts(16_385);
        b.table.setItem(3, excess.get(3).copy());
        b.normal(menu, b.p);
        unchanged(b, excess);
        h.assertTrue(menu.getCarried().isEmpty(), "a stale preview paid with a different battery");
        for (int fe : new int[]{16_384, 113, 0}) {
            stage(b, parts(fe));
            b.sync(menu);
            b.normal(menu, b.p);
            h.assertTrue(ItemStack.matches(menu.getCarried(), charged(new ItemStack(PowerContent.HEATER.get()), fe))
                    && b.table.isEmpty(), "expected one heater and no remaining parts at " + fe + " FE");
            menu.setCarried(ItemStack.EMPTY);
        }
        h.assertTrue(Copperline.has(b.p, RECEIPT) && !Copperline.has(b.p, "fanworks/made_exchanger"),
                "craft should sign only the optional heater receipt");
        h.succeed();
    }

    private static void refuse(ProjectTableGameTests.Bench b, List<ItemStack> parts) {
        var plan = FabricationKnowledgeGameTests.plan(b.h, "electric_kiln_heater");
        var input = CraftingInput.of(3, 3, parts);
        b.h.assertTrue(plan.matches(input, b.h.getLevel()) && plan.assemble(input, b.h.getLevel().registryAccess()).isEmpty(),
                "shape must still identify the plan but assembly must reject unsafe parts");
        stage(b, parts);
        var menu = b.open(b.p);
        var problem = IntegrationPlan.transferProblem(menu.missingMastery(), parts);
        b.h.assertTrue(menu.getSlot(0).getItem().isEmpty() && problem != null, "unsafe parts need a blocked preview and reason");
        b.normal(menu, b.p);
        unchanged(b, parts);
        b.h.assertTrue(menu.getCarried().isEmpty(), "unsafe parts paid for a heater");
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void heaterRejectsWetNamedOrMalformedPartsWithoutTakingAnything(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        Copperline.record(b.p, Copperline.KILN);
        Copperline.record(b.p, FanCommission.HOT);
        var at = b.at.east();
        h.getLevel().setBlockAndUpdate(at, FanModuleContent.THERMAL_EXCHANGER.get().defaultBlockState());
        var exchanger = (ThermalExchangeEntity) h.getLevel().getBlockEntity(at);
        exchanger.tank().fill(new FluidStack(Fluids.LAVA, 1), FluidAction.EXECUTE);
        var wet = parts(7);
        wet.get(4).applyComponents(exchanger.collectComponents());
        h.assertTrue(wet.get(4).has(FanModuleContent.CARGO.get()), "missing packed lava fixture");
        refuse(b, wet);
        for (int i : new int[]{0, 3, 4}) {
            var named = parts(7);
            named.get(i).set(DataComponents.CUSTOM_NAME, Component.literal("Keep me"));
            refuse(b, named);
        }
        var malformed = parts(0);
        var tag = new CompoundTag();
        tag.putLong("StoredEnergy", 7L);
        malformed.get(3).set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        refuse(b, malformed);
        tag.putInt("StoredEnergy", 7);
        tag.putString("Unknown", "Keep me");
        malformed.get(3).set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        refuse(b, malformed);
        refuse(b, parts(-1));
        refuse(b, parts(16_385));
        refuse(b, parts(200_000));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void workerSimulatesAndPaysTheActualBatteryOnce(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var plan = FabricationKnowledgeGameTests.plan(h, "electric_kiln_heater");
        for (int fe : new int[]{200_000, 9_792}) {
            table.clearContent();
            var stock = parts(fe);
            for (var stack : stock) h.assertTrue(table.depositDrawer(-1, stack.copy(), false).isEmpty(), "fixture deposit failed");
            long before = table.revision();
            var trial = GolemFabrication.run(h.getLevel(), plan, LESSONS, List.of(table), true, true);
            h.assertTrue(table.revision() == before, "simulation changed stock");
            var paid = GolemFabrication.run(h.getLevel(), plan, LESSONS, List.of(table), true, false);
            if (fe == 200_000) {
                h.assertTrue(trial.product().isEmpty() && paid.product().isEmpty() && table.revision() == before
                        && paid.blocker().contains("183,616"), "worker must report the exact discharge and spend nothing");
            } else {
                int slot = table.nextSupplySlot(ProjectTableEntity.GRID);
                var expected = charged(new ItemStack(PowerContent.HEATER.get()), fe);
                h.assertTrue(ItemStack.matches(trial.product(), expected) && ItemStack.matches(paid.product(), expected)
                        && slot >= 0 && ItemStack.matches(table.withdrawDrawer(slot, 1, false), expected) && table.isEmpty(),
                        "worker did not exchange the nine parts for exactly one charged heater");
            }
        }
        h.succeed();
    }
}
