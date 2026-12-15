package dev.mycraft.copperline.client;

import dev.mycraft.copperline.PassiveSkillEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

public final class HeartHud {
    private HeartHud(){}
    // Light and shadow bands follow the seven-pixel interior of a vanilla heart.
    private static final int[] COLORS={0xff13dbee,0xffb579ff,0xffff8271,0xff60e695,0xffffb43c};
    public static int render(GuiGraphics g,Player p,int x,int y,int tier,int ticks,int regen,int hp,int old,int absorption,boolean blink){
        int per=tier+2;
        int containers=10+(int)p.getAttributeValue(PassiveSkillEffects.EXTRA_HEARTS);
        int hearts=Math.max(containers,Mth.ceil(p.getMaxHealth()/per));
        int total=hearts+(absorption+1)/2;
        int rows=(total+9)/10,step=Math.max(3,Math.min(10,10-(rows-3)));
        int color=COLORS[(tier-1)%COLORS.length];
        String hardcore=p.level().getLevelData().isHardcore()?"hardcore_":"";
        String status=p.hasEffect(MobEffects.POISON)?"poisoned_":p.hasEffect(MobEffects.WITHER)?"withered_":p.isFullyFrozen()?"frozen_":"";
        var container=sprite("container"+(hardcore.isEmpty()?"":"_hardcore")+(blink?"_blinking":""));
        for(int i=total-1;i>=0;i--){
            int left=x+(i%10)*8,top=y-i/10*step;
            if(i<hearts&&hp<=4)top+=Math.floorMod(i*13+ticks/2,3)/2;
            if(regen>=0&&i==ticks%(hearts+5))top-=2;
            g.blitSprite(container,left,top,9,9);
            if(i>=hearts){
                var type=status.equals("withered_")?status:"absorbing_";
                g.blitSprite(sprite(type+hardcore+(absorption-2*(i-hearts)==1?"half":"full")),left,top,9,9);
            }else{
                if(blink)fill(g,left,top,old-i*per,per,0xffffffff,status,hardcore,true);
                fill(g,left,top,hp-i*per,per,color,status,hardcore,false);
            }
        }
        // The numeral distinguishes repeated colors and remains readable through status effects.
        label(g,x,y,tier,color);
        return (rows-1)*step+10;
    }
    public static void label(GuiGraphics g,int x,int y,int tier,int color){
        String label="T"+tier;
        var font=Minecraft.getInstance().font;
        g.drawString(font,label,x-font.width(label)-3,y,color);
    }
    private static ResourceLocation sprite(String name){return ResourceLocation.withDefaultNamespace("hud/heart/"+name);}
    private static void fill(GuiGraphics g,int x,int y,int hp,int per,int color,String status,String hardcore,boolean blink){
        if(hp<=0)return;
        int width=hp>=per?7:Math.clamp(Math.round(7f*hp/per),1,6);
        if(width<7)g.enableScissor(x,y,x+1+width,y+9);
        if(!status.isEmpty())g.blitSprite(sprite(status+hardcore+"full"+(blink?"_blinking":"")),x,y,9,9);
        else{
            int dark=0xff000000|((color&0xfefefe)>>1);
            g.fill(x+2,y+1,x+4,y+2,color);g.fill(x+5,y+1,x+7,y+2,color);
            g.fill(x+1,y+2,x+8,y+5,color);g.fill(x+2,y+5,x+7,y+6,color);
            g.fill(x+3,y+6,x+6,y+7,dark);g.fill(x+4,y+7,x+5,y+8,dark);
            g.fill(x+1,y+2,x+3,y+3,0xffffffff);
            if(!hardcore.isEmpty()){
                g.fill(x+2,y+3,x+4,y+4,dark);g.fill(x+5,y+3,x+7,y+4,dark);
            }
        }
        if(width<7)g.disableScissor();
    }
}
