package dev.zythis.coppermine;

import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Appearance reads persisted gameplay state; it must never mint, repair, develop or rename the tool. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniToolAppearanceGameTests {
    @GameTest(template="test_room",timeoutTicks=20)
    public static void defaultAndLegacyLooksDoNotWriteAnItemOrInventFittings(GameTestHelper h) {
        var plain=new ItemStack(ToolmakingContent.OMNI_TOOL.get());
        var before=plain.save(h.getLevel().registryAccess());
        h.assertTrue(OmniToolAppearance.parts(plain).equals(List.of("base_0")),"uninitialised JEI/creative stack is not the basic tool");
        h.assertTrue(OmniTool.id(plain)==null&&before.equals(plain.save(h.getLevel().registryAccess())),
            "rendering assigned an identity or rewrote item components");
        h.assertTrue(OmniToolAppearance.parts(ItemStack.EMPTY).isEmpty()
            &&OmniToolAppearance.parts(new ItemStack(Items.IRON_PICKAXE)).isEmpty()
            &&OmniToolAppearance.parts(null).isEmpty(),"another item acquired Omni geometry");

        var legacy=plain.copy();
        legacy.set(ToolmakingContent.OMNI_UPGRADES.get(),OmniTool.Upgrades.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,new CompoundTag()).getOrThrow());
        var migratedMode=OmniTool.Mode.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,net.minecraft.nbt.StringTag.valueOf("till")).getOrThrow();
        h.assertTrue(migratedMode==OmniTool.Mode.TILL,"a saved Till mode did not load as Till (#400)");
        legacy.set(ToolmakingContent.OMNI_MODE.get(),migratedMode);
        var saved=legacy.save(h.getLevel().registryAccess());
        h.assertTrue(OmniToolAppearance.parts(legacy).equals(List.of("base_0")),"an uninstalled mode invented a fitted head");
        h.assertTrue(saved.equals(legacy.save(h.getLevel().registryAccess())),"reading legacy upgrades migrated the stack");
        boolean immutable=false;
        try { OmniToolAppearance.parts(plain).add("impact_2"); }
        catch(UnsupportedOperationException expected) { immutable=true; }
        h.assertTrue(immutable,"shared model part lists must be immutable");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void chassisUsesTheEarnedGradeAndCapsEachFunctionAtMastery(GameTestHelper h) {
        int[][] levels={{4},{5},{10,1},{10,2},{10,10,1},{10,10,2},{10,10,10,4},{10,10,10,5}};
        int[] expected={0,1,1,2,2,3,3,4};
        for(int i=0;i<levels.length;i++) {
            var tool=levels(levels[i]);
            h.assertTrue(OmniToolAppearance.of(tool).grade()==expected[i]
                &&OmniToolAppearance.parts(tool).getFirst().equals("base_"+expected[i]),"wrong chassis at grade boundary "+i);
        }
        var postMastery=levels(20,20,20);
        h.assertTrue(OmniTool.totalLevels(postMastery)==60&&OmniToolAppearance.of(postMastery).grade()==3,
            "post-mastery work falsely unlocked the Legendary chassis without another function");
        h.assertTrue(OmniToolAppearance.of(levels(20,2)).grade()==2,"raw levels bypassed the per-function mastery cap");

        var look=OmniToolAppearance.of(postMastery);
        var renamed=postMastery.copy();renamed.set(DataComponents.CUSTOM_NAME,Component.literal("The same heirloom"));
        renamed.set(ToolmakingContent.OMNI_CORE.get(),Items.NETHERITE_INGOT);OmniTool.refresh(renamed);
        h.assertTrue(look.equals(OmniToolAppearance.of(renamed)),"name or metal tint changed the earned chassis/attachment cache key");
        var twin=levels(20,20,20);
        h.assertTrue(!OmniTool.id(twin).equals(OmniTool.id(postMastery))&&look.equals(OmniToolAppearance.of(twin)),
            "individual identity leaked into the bounded visual cache key");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void realFittingLevelsSelectSmallPartsAndSurviveWearRepairAndSaving(GameTestHelper h) {
        var sharpened=levels(10,2);
        for(int level=1;level<=OmniTreatment.Treatment.HONED.maxLevel;level++) {
            sharpened=OmniTool.treat(sharpened,OmniTreatment.Treatment.HONED);
            int shape=level>=3?2:1;
            h.assertTrue(OmniToolAppearance.of(sharpened).honed()==shape
                &&OmniToolAppearance.parts(sharpened).contains("honed_"+shape),"wrong Honed edge at installed level "+level);
        }
        var earlyImpact=OmniTool.treat(levels(),OmniTreatment.Treatment.IMPACT);
        var refinedImpact=OmniTool.treat(levels(10,2),OmniTreatment.Treatment.IMPACT);
        h.assertTrue(OmniToolAppearance.of(earlyImpact).impact()==1&&OmniToolAppearance.of(refinedImpact).impact()==2
            &&OmniTool.treatment(earlyImpact,OmniTreatment.Treatment.IMPACT)==1
            &&OmniTool.treatment(refinedImpact,OmniTreatment.Treatment.IMPACT)==1
            &&OmniTool.attack(earlyImpact)==OmniTool.attack(refinedImpact),"refined housing invented a second Impact level or combat bonus");

        var tool=levels(10,10,10);
        for(var function:List.of(OmniTool.Function.ENGINEERING,OmniTool.Function.TILLING,OmniTool.Function.SHEARING))tool=OmniTool.add(tool,function);
        for(var treatment:List.of(OmniTreatment.Treatment.HONED,OmniTreatment.Treatment.HONED,OmniTreatment.Treatment.HONED,
            OmniTreatment.Treatment.IMPACT,OmniTreatment.Treatment.COUNTERBALANCE,OmniTreatment.Treatment.COUNTERBALANCE,
            OmniTreatment.Treatment.GEARED_DRIVE,OmniTreatment.Treatment.GEARED_DRIVE,OmniTreatment.Treatment.SAW_ARBOR))tool=OmniTool.treat(tool,treatment);
        var expected=List.of("base_3","engineering","drive","honed_2","impact_2","counterweight","saw","tilling","shearing");
        h.assertTrue(OmniToolAppearance.parts(tool).equals(expected),"installed work and combat fittings did not assemble in stable order");
        OmniAttachments.save(tool,OmniAttachments.Type.SURVEY_CORD,new ItemStack(FieldKitContent.SURVEY_CORD.get()),h.getLevel().registryAccess());
        OmniAttachments.save(tool,OmniAttachments.Type.SURVEY_COMPASS,new ItemStack(ExpeditionContent.COMPASS.get()),h.getLevel().registryAccess());
        for(var mode:OmniTool.Mode.values()) {
            tool.set(ToolmakingContent.OMNI_MODE.get(),mode);
            var parts=OmniToolAppearance.parts(tool);
            h.assertTrue(parts.subList(0,expected.size()).equals(expected),"mode "+mode+" hid a fitting");
            h.assertTrue(mode==OmniTool.Mode.SMART||mode==OmniTool.Mode.MINE?parts.equals(expected):parts.getLast().equals("mode_"+mode.getSerializedName()),
                    "missing selected head "+mode);
        }
        tool.set(ToolmakingContent.OMNI_MODE.get(),OmniTool.Mode.SMART);
        h.assertTrue(OmniToolAppearance.parts(tool).equals(expected),"stale attachment after returning to hammer");
        var blade=OmniTool.treat(tool,OmniTreatment.Treatment.CLOCKWORK_BLADE);
        h.assertTrue(OmniToolAppearance.parts(blade).getLast().equals("blade")
            &&!OmniToolAppearance.of(tool).blade(),"Clockwork Blade must appear only on the fitted stack");
        // Supply the visual record without awarding gameplay benefits. Leave gaps between the winning strikes.
        CustomData.update(DataComponents.CUSTOM_DATA,blade,data->data.putInt(OmniToolAppearance.TEMPER_KEY,0x1a1));
        var marked=blade.save(h.getLevel().registryAccess());
        var restored=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)marked);
        var layers=OmniToolAppearance.parts(restored);
        h.assertTrue(layers.subList(expected.size(),layers.size()).equals(
            List.of("blade","temper_copper","temper_obsidian","temper_netherite")),
            "missed strata or an unknown bit changed the visible marks");
        h.assertTrue(marked.equals(restored.save(h.getLevel().registryAccess())),
            "appearance modified utility attachments or the stored marks");
        var id=OmniTool.id(tool);var upgrades=OmniTool.upgrades(tool);var xp=OmniTool.experience(tool);
        tool.set(DataComponents.CUSTOM_NAME,Component.literal("Field clockwork"));
        tool.setDamageValue(tool.getMaxDamage()-1);
        var before=tool.save(h.getLevel().registryAccess());
        var broken=OmniToolAppearance.parts(tool);
        h.assertTrue(broken.size()==expected.size()+1&&broken.subList(0,expected.size()).equals(expected)
            &&broken.getLast().equals("broken"),"wear reset the tool's development instead of adding its broken overlay");
        h.assertTrue(before.equals(tool.save(h.getLevel().registryAccess())),"the broken preview repaired or otherwise changed the item");
        var loaded=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)before);
        h.assertTrue(OmniToolAppearance.of(loaded).equals(OmniToolAppearance.of(tool)),"save/reload lost visible development");
        var repaired=OmniTool.repair(loaded,1);
        h.assertTrue(OmniToolAppearance.parts(repaired).equals(expected)&&id.equals(OmniTool.id(repaired))
            &&upgrades.equals(OmniTool.upgrades(repaired))&&xp.equals(OmniTool.experience(repaired))
            &&repaired.getHoverName().getString().equals("Field clockwork"),"mending lost the same tool or its fitted appearance");
        h.succeed();
    }

    private static ItemStack levels(int... levels) {
        var tool=OmniToolGameTests.fresh();var xp=new EnumMap<OmniTool.Function,Long>(OmniTool.Function.class);
        for(int i=0;i<levels.length;i++) {
            var function=OmniTool.Function.values()[i];xp.put(function,OmniTool.LEVELS[levels[i]]);
            if(levels[i]>0&&function.addOn())tool=OmniTool.add(tool,function);
        }
        tool.set(ToolmakingContent.OMNI_XP.get(),new OmniTool.Experience(xp));OmniTool.refresh(tool);return tool;
    }
}
