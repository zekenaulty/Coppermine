package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Common-side appearance contracts: previews cannot develop, identify, repair or rename equipment. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorAppearanceGameTests {
    @GameTest(template="test_room",timeoutTicks=20)
    public static void creativeAndJeiAppearanceReadsNeverWriteEquipment(GameTestHelper h) {
        for(var item:List.of(EquipmentContent.HELMET.get(),EquipmentContent.CHEST.get(),EquipmentContent.LEGS.get(),EquipmentContent.BOOTS.get())){
            var armor=new ItemStack(item);var saved=armor.save(h.getLevel().registryAccess());
            h.assertTrue(ArmorAppearance.of(armor).parts().equals(List.of("base_0")),"plain armor invented development or fittings");
            h.assertTrue(ArmorAppearance.coreColor(armor)==(0xff000000|OmniMaterial.COPPER.color()),"plain armor lost its copper core");
            h.assertTrue(ArmorAppearance.texture(armor).getPath().endsWith("clockwork_0.png"),"plain armor selected a higher atlas");
            h.assertTrue(saved.equals(armor.save(h.getLevel().registryAccess()))&&!EquipmentProgress.data(armor).hasUUID("Id"),
                "render inspection assigned an identity or rewrote item components");
        }
        h.assertTrue(ArmorAppearance.of(null).parts().isEmpty()&&ArmorAppearance.of(ItemStack.EMPTY).parts().isEmpty()
            &&ArmorAppearance.of(new ItemStack(EquipmentContent.HARNESS.get())).parts().isEmpty(),"another item acquired armor geometry");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void eachVisibleStageStartsAtItsEarnedRankAndIgnoresItemIdentity(GameTestHelper h) {
        for(int rank=0;rank<=EquipmentProgress.MAX_RANK;rank++){
            var armor=new ItemStack(EquipmentContent.CHEST.get());
            EquipmentProgress.experience(armor,"Protection",(int)EquipmentProgress.experienceForRank(rank));
            var state=ArmorAppearance.of(armor);
            h.assertTrue(state.tier()==rank/3&&state.parts().equals(List.of("base_"+(rank/3))),"wrong visible stage at rank "+rank);
            if(rank>0&&rank%3==0){
                var almost=new ItemStack(EquipmentContent.CHEST.get());
                EquipmentProgress.experience(almost,"Protection",(int)EquipmentProgress.experienceForRank(rank)-1);
                h.assertTrue(ArmorAppearance.of(almost).tier()==rank/3-1,"visible stage unlocked before its earned boundary");
            }
            var renamed=armor.copy();renamed.set(DataComponents.CUSTOM_NAME,Component.literal("Clockwork heirloom"));
            EquipmentProgress.identity(renamed);
            h.assertTrue(state.equals(ArmorAppearance.of(renamed)),"names or identity entered the bounded appearance cache key");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void realFittingsCoreWearAndRepairKeepOnePersistedAppearance(GameTestHelper h) {
        var armor=new ItemStack(EquipmentContent.HELMET.get());
        EquipmentProgress.experience(armor,"Protection",(int)EquipmentProgress.experienceForRank(12));
        for(var fitting:List.of(EquipmentContent.PLATE.get(),EquipmentContent.DAMPER.get(),EquipmentContent.DAMPER.get(),EquipmentContent.LINING.get()))
            armor=EquipmentProgress.plan(armor,new ItemStack(fitting),false).result();
        var expected=List.of("base_4","laminate_1","lining_1","damper_2");
        h.assertTrue(ArmorAppearance.of(armor).parts().equals(expected),"installed fittings did not select their small overlays");
        var beforeCore=ArmorAppearance.of(armor);
        for(int i=0;i<OmniMaterial.of(Items.IRON_INGOT).core().orElseThrow().units();i++)
            armor=EquipmentProgress.plan(armor,new ItemStack(Items.IRON_INGOT,64),true).result();
        h.assertTrue(ArmorAppearance.of(armor).equals(beforeCore)
                &&ArmorAppearance.coreColor(armor)==(0xff000000|OmniMaterial.of(Items.IRON_INGOT).color()),
            "core material changed the earned silhouette or failed to tint its own accents");
        var id=EquipmentProgress.identity(armor);armor.setDamageValue(armor.getMaxDamage()-1);
        var saved=armor.save(h.getLevel().registryAccess());
        var worn=ArmorAppearance.of(armor);
        h.assertTrue(worn.worn()&&worn.parts().getLast().equals("worn")&&worn.parts().subList(0,4).equals(expected),
            "worn condition reset trained geometry or discarded fittings");
        h.assertTrue(saved.equals(armor.save(h.getLevel().registryAccess())),"appearance repaired worn armor while rendering");
        var loaded=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)saved);
        h.assertTrue(worn.equals(ArmorAppearance.of(loaded)),"save/reload lost the equipped appearance");
        // Gear repairs with its own core metal. This helmet's core is now iron.
        var repaired=EquipmentProgress.plan(loaded,new ItemStack(Items.IRON_INGOT,64),false).result();
        h.assertTrue(ArmorAppearance.of(repaired).parts().equals(expected)&&id.equals(EquipmentProgress.identity(repaired)),
            "repair replaced the same item or erased its earned appearance");
        h.succeed();
    }
}
