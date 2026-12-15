package dev.mycraft.copperline.mixin.client;

import dev.mycraft.copperline.PassiveSkillEffects;
import dev.mycraft.copperline.client.HeartHud;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keep vanilla health tracking, hurt timing, and the separate armor, mount and air layers. */
@Mixin(Gui.class)
abstract class HeartHudMixin {
    @Shadow public int leftHeight;
    @Shadow private int tickCount;

    @Inject(method="renderHearts",at=@At("HEAD"),cancellable=true)
    private void copperline$strongHearts(GuiGraphics graphics,Player player,int x,int y,int spacing,int regen,
                                        float maximum,int current,int previous,int absorption,boolean blink,CallbackInfo ci){
        int tier=(int)player.getAttributeValue(PassiveSkillEffects.HEART_TIER);
        if(tier==0){
            if(player.getAttributeValue(PassiveSkillEffects.EXTRA_HEARTS)>0)HeartHud.label(graphics,x,y,0,0xffff6666);
            return;
        }
        int height=HeartHud.render(graphics,player,x,y,tier,tickCount,regen,current,previous,absorption,blink);
        leftHeight=graphics.guiHeight()-y+height;
        ci.cancel();
    }
}
