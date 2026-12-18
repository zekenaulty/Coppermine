package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** Read-only presentation of a flintlock weapon's saved fittings and actual use state. */
public final class FlintlockAppearance {
    public static final int GEAR_FRAMES=64;
    public static final int LOADED_FRAME=48;
    /** Core trims by the core metal's material name; copper and unknown cores show the body's own copper. */
    public static final List<String> CORES=List.of("bronze","iron","steel","diamond","netherite");
    private FlintlockAppearance() {}

    /** Quantized, bounded choices: render caches never retain a player or a mutable stack. */
    public record State(int trim,int core,boolean barrel,boolean action,boolean sight,boolean repair,boolean loader,
                        boolean magazine,boolean laser,boolean doubled,boolean broken,boolean cocked,int gearFrame,int reloadTilt,int recoil) {
        public static final State IDLE=new State(0,0,false,false,false,false,false,false,false,false,false,false,0,0,0);
        public List<String> parts() {
            var parts=new ArrayList<String>(16);
            parts.add("body");
            if(trim>=1)parts.add("mastery_3");
            if(trim>=2)parts.add("mastery_7");
            if(core>=1&&core<=CORES.size())parts.add("core_"+CORES.get(core-1));
            if(repair)parts.add("repair");
            if(barrel)parts.add("barrel");
            if(action)parts.add("action");
            if(sight)parts.add("sight");
            if(loader)parts.add("loader");
            if(magazine)parts.add("magazine");
            if(laser)parts.add("laser");
            if(doubled)parts.add("double");
            parts.add("gear");
            parts.add(cocked?"cock_up":"cock_down");
            if(broken)parts.add("broken");
            return List.copyOf(parts);
        }
    }

    /**
     * Loading turns three quarters of a revolution; the server-confirmed shot
     * completes it. An Auto-Loader turns it by its own progress, held or not.
     * Neither an idle weapon nor an item displayed in a GUI ticks.
     */
    public static State of(ItemStack stack,boolean using,float usedTicks,long gameTime,float partialTick) {
        boolean broken=FlintlockPistol.broken(stack),loaded=FlintlockPistol.loaded(stack);
        int rank=PistolProgression.rank(stack),frame=loaded?LOADED_FRAME:0,tilt=0,recoil=0;
        boolean cocked=loaded;
        float partial=Mth.clamp(partialTick,0,1);
        long firedAt=FlintlockPistol.lastFiredAt(stack);
        float sinceFire=firedAt<0?-1:gameTime-firedAt+partial;
        float auto=FlintlockPistol.loadingProgress(stack,gameTime);
        if(!broken&&using&&!FlintlockPistol.full(stack)) {
            float progress=Mth.clamp((usedTicks+partial)/Math.max(1,FlintlockPistol.reloadTicks(stack)),0,1);
            frame=Math.min(LOADED_FRAME,(int)(progress*LOADED_FRAME));
            tilt=Math.round(Mth.sin(progress*Mth.PI)*12);
            cocked=loaded||progress>=.5f;
        } else if(!broken&&auto>=0&&!(sinceFire>=0&&sinceFire<FlintlockPistol.SHOT_ANIMATION_TICKS)) {
            frame=Math.min(LOADED_FRAME,(int)(auto*LOADED_FRAME));
            cocked=loaded||auto>=.5f;
        } else if(!broken&&sinceFire>=0&&sinceFire<FlintlockPistol.SHOT_ANIMATION_TICKS) {
            float progress=sinceFire/FlintlockPistol.SHOT_ANIMATION_TICKS;
            frame=(LOADED_FRAME+(int)(progress*(GEAR_FRAMES-LOADED_FRAME)))%GEAR_FRAMES;
            recoil=Math.round(Mth.sin(Mth.sqrt(progress)*Mth.PI)*12);
            cocked=false;
        }
        var material=OmniMaterial.of(PistolProgression.coreItem(stack));
        int core=material==null?0:CORES.indexOf(material.material())+1;
        return new State(rank>=7?2:rank>=3?1:0,core,
            PistolProgression.fitted(stack,"barrel")>0,PistolProgression.fitted(stack,"action")>0,
            PistolProgression.fitted(stack,"sight")>0,PistolProgression.fitted(stack,"repair")>0,
            PistolProgression.fitted(stack,"loader")>0,PistolProgression.fitted(stack,"magazine")>0,
            PistolProgression.laser(stack),PistolProgression.fitted(stack,"double")>0,broken,cocked,frame,tilt,recoil);
    }
}
