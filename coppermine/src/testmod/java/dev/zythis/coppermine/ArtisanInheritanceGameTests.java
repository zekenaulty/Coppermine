package dev.zythis.coppermine;

import java.util.ArrayList;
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
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ArtisanInheritanceGameTests {
    private static IntegrationPlan plan(GameTestHelper h) {
        return (IntegrationPlan) h.getLevel().getRecipeManager().byKey(Copperline.id("integration/artisan_golem")).orElseThrow().value();
    }
    private static List<ItemStack> donors(IntegrationPlan plan) {
        return plan.getIngredients().stream().map(i->i.isEmpty()?ItemStack.EMPTY:i.getItems()[0].copy()).toList();
    }
    private static CraftingInput grid(IntegrationPlan plan,List<ItemStack> parts) {
        return CraftingInput.of(plan.shape().getWidth(),plan.shape().getHeight(),parts);
    }
    private static void cargo(ItemStack donor,CompoundTag tag) { donor.set(FanModuleContent.CARGO.get(),CustomData.of(tag)); }
    private static CompoundTag practice(long whole,double fraction) {
        var skills=new CompoundTag(); skills.putLong("assembly",whole);skills.putDouble("assembly_fraction",fraction);
        var data=new CompoundTag();data.put("GolemSkills",skills);return data;
    }
    @GameTest(template="test_room")
    public static void trainedDonorsKeepFractionalPracticeStockAndFluidAfterRelocation(GameTestHelper h) {
        var level=h.getLevel();var regs=level.registryAccess();
        var plan=plan(h);var parts=donors(plan);
        var one=practice(27,.75);var two=practice(2,.5);
        two.getCompound("GolemSkills").putLong("mixing",18);
        var learned=new CompoundTag();learned.putInt("create:precision_mechanism",64);two.put("RecipePractice",learned);
        one.put("FluidBuffer",new FluidStack(Fluids.WATER,750).save(regs));
        var tank=new net.neoforged.neoforge.fluids.capability.templates.FluidTank(2000);
        tank.setFluid(new FluidStack(Fluids.WATER,1250));two.put("BasinFluid",tank.writeToNBT(regs,new CompoundTag()));
        var a=new ItemStack(ToolmakingContent.OMNI_TOOL.get());a.set(DataComponents.CUSTOM_NAME,Component.literal("Ada"));a.setDamageValue(7);
        a.set(ToolmakingContent.OMNI_ID.get(),java.util.UUID.randomUUID());
        a.set(ToolmakingContent.OMNI_XP.get(),new OmniTool.Experience(java.util.Map.of(OmniTool.Function.WOODCUTTING,42L)));
        var b=a.copy();b.set(DataComponents.CUSTOM_NAME,Component.literal("Reed"));
        b.set(ToolmakingContent.OMNI_ID.get(),java.util.UUID.randomUUID());
        var mounted=net.minecraft.core.NonNullList.withSize(AbstractMechanicalGolemEntity.UPGRADE_SLOTS,ItemStack.EMPTY);
        for(int i=0;i<mounted.size();i++) {
            var fitting=new ItemStack(Items.COPPER_INGOT);
            fitting.set(DataComponents.CUSTOM_NAME,Component.literal("Fitting "+i));
            mounted.set(i,fitting);
        }
        one.put("GolemUpgrades",net.minecraft.world.ContainerHelper.saveAllItems(new CompoundTag(),mounted,regs));
        var spare=mounted.getFirst().copy();
        spare.set(DataComponents.CUSTOM_NAME,Component.literal("Spare fitting"));
        var secondMount=net.minecraft.core.NonNullList.of(ItemStack.EMPTY,spare);
        two.put("GolemUpgrades",net.minecraft.world.ContainerHelper.saveAllItems(new CompoundTag(),secondMount,regs));
        cargo(parts.get(0),one);cargo(parts.get(1),two);
        parts.get(0).set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(a)));
        parts.get(1).set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(b,new ItemStack(Items.COPPER_INGOT,17))));
        var input=grid(plan,parts);
        h.assertTrue(plan.matches(input,level)&&plan.blockers(Integer.MAX_VALUE,input,regs)==0,"trained donors rejected");
        var result=plan.assemble(input,regs);var pos=h.absolutePos(new BlockPos(2,2,2));
        level.setBlockAndUpdate(pos,ArtisanGolemContent.BLOCK.get().defaultBlockState());
        var artisan=(ArtisanGolemEntity)level.getBlockEntity(pos);artisan.applyComponentsFromItemStack(result);
        h.assertTrue(artisan.skillExperience(GolemSkills.Discipline.ASSEMBLY)==30 && artisan.skillLevel(GolemSkills.Discipline.ASSEMBLY)==1
            && artisan.skillExperience(GolemSkills.Discipline.MIXING)==18,"discipline XP or level differs");
        h.assertTrue(artisan.recipes.percent(net.minecraft.resources.ResourceLocation.parse("create:precision_mechanism"))==8,"lost donor recipe mastery");
        h.assertTrue(artisan.tank.getFluidAmount()==2000 &&
            artisan.buffer().countItem(Items.COPPER_INGOT)==18,"missing fluid, loose stock or spare fitting");
        var relocated=new ItemStack(ArtisanGolemContent.ITEM.get());relocated.applyComponents(artisan.collectComponents());
        var tag=relocated.get(FanModuleContent.CARGO.get()).copyTag();
        h.assertTrue(tag.getCompound("GolemSkills").getDouble("assembly_fraction")==.25,"fractional practice lost");
        var pos2=pos.east(2);level.setBlockAndUpdate(pos2,ArtisanGolemContent.BLOCK.get().defaultBlockState());
        var next=(ArtisanGolemEntity)level.getBlockEntity(pos2);next.applyComponentsFromItemStack(relocated);
        for(int i=0;i<mounted.size();i++)h.assertTrue(ItemStack.matches(next.upgrades.get(i),mounted.get(i)),"changed fitted upgrade");
        h.assertTrue(!next.buffer().tryWithdrawMatching(s->ItemStack.isSameItemSameComponents(spare,s),1).isEmpty(),
            "relocation lost the fifth fitting");
        h.assertTrue(!next.buffer().tryWithdrawMatching(s->ItemStack.isSameItemSameComponents(a,s),1).isEmpty()
            && !next.buffer().tryWithdrawMatching(s->ItemStack.isSameItemSameComponents(b,s),1).isEmpty(),"tools merged or changed");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void workshopRefusesPaidWorkIncompatibleFluidOrOverflowBeforeSpending(GameTestHelper h) {
        var plan=plan(h);var parts=donors(plan);var r=h.getLevel().registryAccess();
        var paid=practice(5,.5);paid.putBoolean("ProcessCommitted",true);cargo(parts.get(1),paid);
        var input=grid(plan,parts);
        h.assertTrue(plan.blockers(Integer.MAX_VALUE,input,r)==ArtisanInheritance.BUSY && plan.assemble(input,r).isEmpty(),"paid order could be consumed");
        h.assertTrue(parts.get(1).get(FanModuleContent.CARGO.get()).copyTag().equals(paid),"preview changed donor");
        var fluid=new CompoundTag();fluid.put("FluidBuffer",new FluidStack(Fluids.WATER,1000).save(r));cargo(parts.get(0),fluid);
        var other=new CompoundTag();var basin=new net.neoforged.neoforge.fluids.capability.templates.FluidTank(2000);
        basin.setFluid(new FluidStack(Fluids.LAVA,1000));other.put("BasinFluid",basin.writeToNBT(r,new CompoundTag()));cargo(parts.get(1),other);
        h.assertTrue(plan.blockers(Integer.MAX_VALUE,input,r)==ArtisanInheritance.FLUID,"mixed fluids lost");
        parts.get(1).remove(FanModuleContent.CARGO.get());
        var groups=new ArrayList<ItemStack>();
        for(int i=0;i<28;i++){var book=new ItemStack(Items.BOOK);book.set(DataComponents.CUSTOM_NAME,Component.literal("Manual "+i));groups.add(book);}
        parts.get(2).set(DataComponents.CONTAINER,ItemContainerContents.fromItems(groups));
        h.assertTrue(plan.blockers(Integer.MAX_VALUE,input,r)==IntegrationPlan.STORED_CONTENTS && plan.assemble(input,r).isEmpty(),"overflow produced an artisan");
        h.succeed();
    }
}
