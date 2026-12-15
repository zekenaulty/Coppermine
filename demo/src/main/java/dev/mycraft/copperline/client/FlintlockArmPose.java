package dev.mycraft.copperline.client;

import dev.mycraft.copperline.FlintlockPistol;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

/** Constructor parameters for the client-only enum entry; loading this class touches no registries. */
public final class FlintlockArmPose {
    public static final EnumProxy<HumanoidModel.ArmPose> AIM=new EnumProxy<>(HumanoidModel.ArmPose.class,
        false,(IArmPoseTransformer)FlintlockArmPose::apply);
    private FlintlockArmPose() {}

    private static void apply(HumanoidModel<?> model,LivingEntity entity,HumanoidArm arm) {
        var limb=arm==HumanoidArm.RIGHT?model.rightArm:model.leftArm;
        float side=arm==HumanoidArm.RIGHT?1:-1;
        boolean loading=entity.isUsingItem()&&FlintlockPistol.is(entity.getUseItem());
        limb.xRot=-Mth.HALF_PI+model.head.xRot*.85f+(loading?.3f:0);
        limb.yRot=model.head.yRot+(loading?-.2f:.04f)*side;
        limb.zRot=.055f*side;
    }
}
