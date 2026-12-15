package dev.mycraft.copperline;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Equipment previews use a detached workshop and never deploy a body or change its recovery ticket. */
final class CompanionEquipment {
    private CompanionEquipment() {}

    static boolean canWork(ItemStack packed,ServerPlayer player){
        if(player==null||!packed.is(CompanionContent.COMPANION.get())||!player.isAlive()||player.isSpectator())return false;
        var tag=packed.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return (!tag.hasUUID("Operator")||player.getUUID().equals(tag.getUUID("Operator")))
                &&CompanionRecovery.mayDeploy(player,packed);
    }

    /** Mutate only the caller's copy. The original body, full donor, and recovery ledger stay untouched. */
    static int fit(ItemStack packed,ItemStack material,ServerPlayer player){
        if(!canWork(packed,player)||!CompanionWorkshop.fitting(material))return 0;
        var holder=CompanionContent.TYPE.get().create(player.serverLevel());
        if(holder==null)return 0;
        var data=packed.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var workshop=holder.workshop();
        workshop.load(data.getCompound("Workshop"));
        int used=workshop.fit(material,true);
        if(used<=0)return 0;
        data.put("Workshop",workshop.save());
        packed.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        return used;
    }
}
