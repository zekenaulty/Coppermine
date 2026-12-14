package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Read-only presentation of the pistol's saved fittings and actual use state. */
public final class FlintlockAppearance {
    public static final int GEAR_FRAMES=64;
    public static final int LOADED_FRAME=48;
    private FlintlockAppearance() {}

    /** Quantized, bounded choices: render caches never retain a player or a mutable stack. */
    public record State(int trim,boolean barrel,boolean action,boolean sight,boolean broken,
                        boolean cocked,int gearFrame,int reloadTilt,int recoil) {
        public List<String> parts() {
            var parts=new ArrayList<String>(10);
            parts.add("body");
            if(trim>=1)parts.add("mastery_3");
            if(trim>=2)parts.add("mastery_7");
            if(barrel)parts.add("barrel");
            if(action)parts.add("action");
            if(sight)parts.add("sight");
            parts.add("gear");
            parts.add(cocked?"cock_up":"cock_down");
            if(broken)parts.add("broken");
            return List.copyOf(parts);
        }
    }

    /**
     * Loading turns three quarters of a revolution; the server-confirmed shot
     * completes it. Neither an idle weapon nor an item displayed in a GUI ticks.
     */
    public static State of(ItemStack stack,boolean using,float usedTicks,long gameTime,float partialTick) {
        boolean broken=FlintlockPistol.broken(stack),loaded=FlintlockPistol.loaded(stack);
        int rank=PistolProgression.rank(stack),frame=loaded?LOADED_FRAME:0,tilt=0,recoil=0;
        boolean cocked=loaded;
        float partial=Mth.clamp(partialTick,0,1);
        long firedAt=FlintlockPistol.lastFiredAt(stack);
        float sinceFire=firedAt<0?-1:gameTime-firedAt+partial;
        if(!broken&&using&&!loaded) {
            float progress=Mth.clamp((usedTicks+partial)/Math.max(1,FlintlockPistol.reloadTicks(stack)),0,1);
            frame=Math.min(LOADED_FRAME,(int)(progress*LOADED_FRAME));
            tilt=Math.round(Mth.sin(progress*Mth.PI)*12);
            cocked=progress>=.5f;
        } else if(!broken&&sinceFire>=0&&sinceFire<FlintlockPistol.SHOT_ANIMATION_TICKS) {
            float progress=sinceFire/FlintlockPistol.SHOT_ANIMATION_TICKS;
            frame=(LOADED_FRAME+(int)(progress*(GEAR_FRAMES-LOADED_FRAME)))%GEAR_FRAMES;
            recoil=Math.round(Mth.sin(Mth.sqrt(progress)*Mth.PI)*12);
            cocked=false;
        }
        return new State(rank>=7?2:rank>=3?1:0,
            PistolProgression.fitted(stack,"barrel")>0,PistolProgression.fitted(stack,"action")>0,
            PistolProgression.fitted(stack,"sight")>0,broken,cocked,frame,tilt,recoil);
    }
}
