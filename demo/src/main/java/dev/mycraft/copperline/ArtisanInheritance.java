package dev.mycraft.copperline;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/** Stages one composite on fresh storage. A blocked preview never changes a donor or exposes a partial result. */
final class ArtisanInheritance {
    static final int BUSY = 4096, FLUID = 8192, IDENTITY = 16384;
    private static final Set<String> DONOR_FIELDS = Set.of("RecipePractice","LastPractice","GolemSkills","PracticedSkill","OrderFabricationKnowledge",
        "GolemUpgrades","SubCrafts","StockQuantity","KeepStock","ProcessTarget","ProcessRecipe","ProcessHeat","ProcessState","Batches",
        "Remaining","Total","BasinFluid","TargetProduct","SelectedRecipe","CommittedKeepOnly","StepCommitted",
        "CompletedSteps","StepProgress","FluidBuffer","BatchesCompleted","GolemStatus","StepKind","StepDetail");
    record Result(int blocker, ItemStack output) {}

    private final HolderLookup.Provider registries;
    private final NonNullList<ItemStack> upgrades = NonNullList.withSize(AbstractMechanicalGolemEntity.UPGRADE_SLOTS, ItemStack.EMPTY);
    private final ProjectTableEntity buffer = new ProjectTableEntity(BlockPos.ZERO, ProjectTableContent.BLOCK.get().defaultBlockState());
    private final FluidTank tank = new FluidTank(ArtisanGolemEntity.TANK);
    private final RecipePractice practice=new RecipePractice();
    private final HashMap<String,BigDecimal> xp = new HashMap<>();
    private Component name;
    private DyeColor finish;
    private long batches, subCrafts;
    private int mounts;

    private ArtisanInheritance(HolderLookup.Provider registries) { this.registries=registries; }

    static Result combine(ItemStack product, List<ItemStack> parts, HolderLookup.Provider registries) {
        var merge = new ArtisanInheritance(registries);
        for (var part : parts) {
            if (part.isEmpty()) continue;
            int blocker = merge.accept(part);
            if (blocker != 0) return new Result(blocker, ItemStack.EMPTY);
        }
        return new Result(0, merge.finish(product.copy()));
    }

    private int accept(ItemStack part) {
        if (!(part.getItem() instanceof GolemBlockItem)) {
            return RefineryUpgrade.hasStock(part) ? IntegrationPlan.STORED_CONTENTS : 0;
        }
        if (part.has(DataComponents.BLOCK_ENTITY_DATA) || part.has(DataComponents.CONTAINER_LOOT)) return IntegrationPlan.STORED_CONTENTS;
        var donorName = part.get(DataComponents.CUSTOM_NAME);
        var donorPaint = part.get(DataComponents.BASE_COLOR);
        if (donorName != null && name != null && !name.equals(donorName)
            || donorPaint != null && finish != null && donorPaint != finish) return IDENTITY;
        if (donorName != null) name=donorName;
        if (donorPaint != null) finish=donorPaint;
        var cargo = part.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY).copyTag();
        if (cargo.getBoolean("ProcessCommitted") || cargo.getBoolean("StepCommitted")
            || cargo.contains("CommittedStepItem") || cargo.contains("CommittedBase") || cargo.contains("ActiveWorkpiece")
            || cargo.contains("PendingOutput") || cargo.contains("ProcessProducts") || cargo.contains("ProcessFluids")
            || cargo.contains("PrepRecipe") || cargo.getInt("CompletedSteps") > 0) return BUSY;
        if (!DONOR_FIELDS.containsAll(cargo.getAllKeys())) return IntegrationPlan.STORED_CONTENTS;
        var contents=part.get(DataComponents.CONTAINER);
        if (contents != null) for (var stack : contents.nonEmptyItems()) {
            if (!stow(stack)) return IntegrationPlan.STORED_CONTENTS;
        }
        for (var entry : cargo.getCompound("GolemUpgrades").getList("Items", Tag.TAG_COMPOUND)) {
            var stack = ItemStack.parse(registries, entry);
            if (stack.isEmpty()) return IntegrationPlan.STORED_CONTENTS;
            if (mounts < upgrades.size()) upgrades.set(mounts++,stack.get());
            else if (!stow(stack.get())) return IntegrationPlan.STORED_CONTENTS;
        }
        if (cargo.contains("BasinFluid")) {
            var source = new FluidTank(Integer.MAX_VALUE);
            source.readFromNBT(registries, cargo.getCompound("BasinFluid"));
            if (!addFluid(source.getFluid())) return FLUID;
        }
        if (cargo.contains("FluidBuffer") && !addFluid(FluidStack.parseOptional(registries,cargo.getCompound("FluidBuffer"))))
            return FLUID;
        practice.merge(cargo);
        var skills=cargo.getCompound("GolemSkills");
        for (String field : skills.getAllKeys()) {
            // Bought tree nodes are not merged: the heir buys again from the combined practice, so nothing doubles.
            // Reward ledgers are not merged either: the heir starts its own dry streak (#259).
            if (field.equals(GolemSkills.TALENTS) || field.equals(GolemSkills.LEDGERS)) continue;
            String key=field.endsWith("_fraction") ? field.substring(0,field.length()-9) : field;
            if (GolemSkills.Discipline.read(key,null)==null) return IntegrationPlan.STORED_CONTENTS;
        }
        for (var skill : GolemSkills.Discipline.values()) {
            String key=skill.id();
            double fraction=skills.getDouble(key+"_fraction");
            long whole=skills.getLong(key);
            if (whole<0 || !Double.isFinite(fraction) || fraction<0 || fraction>=1) return IntegrationPlan.STORED_CONTENTS;
            var sum=xp.getOrDefault(key, BigDecimal.ZERO).add(BigDecimal.valueOf(whole)).add(BigDecimal.valueOf(fraction));
            if (sum.toBigInteger().bitLength()>63) return IntegrationPlan.STORED_CONTENTS;
            xp.put(key,sum);
        }
        try {
            batches=Math.addExact(batches,Math.addExact(cargo.getLong("Batches"),cargo.getLong("BatchesCompleted")));
            subCrafts=Math.addExact(subCrafts,cargo.getLong("SubCrafts"));
        } catch (ArithmeticException overflow) { return IntegrationPlan.STORED_CONTENTS; }
        return 0;
    }

    private boolean stow(ItemStack item) { return buffer.depositDrawer(-1,item.copy(),false).isEmpty(); }
    private boolean addFluid(FluidStack fluid) {
        return !fluid.isEmpty() && tank.fill(fluid,IFluidHandler.FluidAction.EXECUTE)==fluid.getAmount();
    }

    private ItemStack finish(ItemStack out) {
        var cargo = new CompoundTag();
        practice.write(cargo);
        var skills = new CompoundTag();
        xp.forEach((key,total)->{
            long whole=total.longValue();
            if (whole>0) skills.putLong(key,whole);
            double fraction=total.remainder(BigDecimal.ONE).doubleValue();
            if (fraction>0) skills.putDouble(key+"_fraction",Math.min(Math.nextDown(1d),fraction));
        });
        if (!skills.isEmpty()) cargo.put("GolemSkills",skills);
        if (mounts>0) cargo.put("GolemUpgrades",ContainerHelper.saveAllItems(new CompoundTag(),upgrades,registries));
        if (!buffer.isFactoryDefault()) cargo.put("Buffer",buffer.saveCustomOnly(registries));
        if (!tank.isEmpty()) cargo.put("Basin",tank.writeToNBT(registries,new CompoundTag()));
        if (batches>0) cargo.putLong("Batches",batches);
        if (subCrafts>0) cargo.putLong("SubCrafts",subCrafts);
        if (!cargo.isEmpty()) out.set(FanModuleContent.CARGO.get(),CustomData.of(cargo));
        if (name!=null) out.set(DataComponents.CUSTOM_NAME,name);
        if (finish!=null) out.set(DataComponents.BASE_COLOR,finish);
        return out;
    }
}
