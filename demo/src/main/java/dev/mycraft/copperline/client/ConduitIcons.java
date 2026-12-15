package dev.mycraft.copperline.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;

/** Small original pixel pictograms. Geometry, motion and state remain legible without a texture atlas. */
final class ConduitIcons {
    enum Icon {
        ITEM, FLUID, ENERGY, REDSTONE, INSERT, EXTRACT, ROUND_ROBIN, NEAREST, SELF_FEED, NO_SELF_FEED,
        ALWAYS, WITH_SIGNAL, WITHOUT_SIGNAL, NEVER, DIRECT, RATE, OPEN, CLOSED, ALLOW, DENY,
        EXACT, ANY_DATA, STOCK, NO_STOCK, CLEAR, MINUS, PLUS, INVERT, STRONG, CLEAR_CASING, COPPER_CASING,
        HEAT, HELP
    }

    private ConduitIcons() {}

    static void draw(GuiGraphics g, Icon icon, int x, int y, int ink) {
        switch (icon) {
            case ITEM -> {
                box(g,x+2,y+3,12,11,ink); line(g,x+2,y+7,x+13,y+7,ink);
                box(g,x+7,y+6,2,3,StationUi.WARNING);
            }
            case FLUID -> {
                for(int row=0;row<10;row++){int half=Math.min(5,(row+1)/2);g.fill(x+8-half,y+2+row,x+9+half,y+3+row,ink);}
                g.fill(x+4,y+12,x+13,y+14,ink);g.fill(x+5,y+14,x+12,y+15,ink);
                g.fill(x+5,y+9,x+6,y+12,StationUi.PAPER_LIGHT);
            }
            case ENERGY, STRONG -> {
                for(int row=0;row<6;row++)g.fill(x+8-row/2,y+1+row,x+12-row/2,y+2+row,ink);
                g.fill(x+4,y+7,x+12,y+9,ink);
                for(int row=0;row<6;row++)g.fill(x+8-row/2,y+9+row,x+11-row/2,y+10+row,ink);
                if(icon==Icon.STRONG){g.fill(x+1,y+4,x+3,y+6,ink);g.fill(x+13,y+10,x+15,y+12,ink);}
            }
            case REDSTONE, DIRECT -> {
                g.fill(x+2,y+10,x+7,y+12,ink);g.fill(x+6,y+5,x+8,y+12,ink);g.fill(x+7,y+4,x+14,y+6,ink);
                box(g,x+1,y+9,4,4,ink);box(g,x+11,y+2,4,5,ink);
                if(icon==Icon.DIRECT)g.fill(x+5,y+12,x+11,y+14,StationUi.WARNING);
            }
            case INSERT, EXTRACT -> {
                boolean in=icon==Icon.INSERT;
                box(g,x+(in?10:1),y+2,5,12,ink);
                arrow(g,x+(in?1:6),y+7,8,true,ink);
            }
            case ROUND_ROBIN, NEAREST -> {
                if(icon==Icon.ROUND_ROBIN){
                    line(g,x+3,y+3,x+11,y+3,ink);line(g,x+2,y+4,x+2,y+10,ink);
                    line(g,x+4,y+12,x+12,y+12,ink);line(g,x+13,y+5,x+13,y+11,ink);
                    line(g,x+9,y+1,x+12,y+4,ink);line(g,x+12,y+4,x+9,y+6,ink);
                    line(g,x+6,y+10,x+3,y+12,ink);line(g,x+3,y+12,x+6,y+15,ink);
                }else{arrow(g,x+1,y+7,12,true,ink);g.fill(x+13,y+4,x+15,y+11,ink);}
            }
            case SELF_FEED, NO_SELF_FEED -> {
                box(g,x+2,y+2,5,5,ink);line(g,x+7,y+4,x+13,y+4,ink);line(g,x+13,y+4,x+13,y+12,ink);
                line(g,x+5,y+12,x+13,y+12,ink);line(g,x+5,y+8,x+5,y+12,ink);
                line(g,x+2,y+10,x+5,y+7,ink);line(g,x+5,y+7,x+8,y+10,ink);
                if(icon==Icon.NO_SELF_FEED)line(g,x+1,y+15,x+15,y+1,StationUi.ERROR);
            }
            case ALWAYS -> {
                for(int col=0;col<8;col++)g.fill(x+4+col,y+2+col/2,x+5+col,y+14-col/2,ink);
            }
            case WITH_SIGNAL, WITHOUT_SIGNAL -> {
                g.fill(x+7,y+6,x+10,y+14,StationUi.COPPER);g.fill(x+5,y+2,x+12,y+7,ink);
                g.fill(x+6,y+1,x+11,y+8,ink);
                if(icon==Icon.WITH_SIGNAL){g.fill(x+1,y+3,x+3,y+5,ink);g.fill(x+13,y+3,x+15,y+5,ink);}
                else line(g,x+2,y+14,x+14,y+2,StationUi.WARNING);
            }
            case NEVER -> {g.fill(x+4,y+3,x+7,y+13,ink);g.fill(x+10,y+3,x+13,y+13,ink);}
            case RATE -> {
                g.fill(x+2,y+10,x+5,y+14,ink);g.fill(x+7,y+6,x+10,y+14,ink);g.fill(x+12,y+2,x+15,y+14,ink);
            }
            case OPEN, CLOSED -> {
                box(g,x+1,y+4,5,8,ink);box(g,x+10,y+4,5,8,ink);
                if(icon==Icon.OPEN)g.fill(x+5,y+7,x+11,y+9,ink);
                else{line(g,x+5,y+3,x+11,y+13,StationUi.ERROR);line(g,x+11,y+3,x+5,y+13,StationUi.ERROR);}
            }
            case ALLOW -> {line(g,x+2,y+8,x+6,y+12,ink);line(g,x+6,y+12,x+14,y+3,ink);line(g,x+2,y+9,x+6,y+13,ink);}
            case DENY -> {box(g,x+2,y+2,12,12,ink);line(g,x+3,y+12,x+12,y+3,ink);}
            case EXACT, ANY_DATA -> {
                box(g,x+2,y+2,9,9,ink);box(g,x+6,y+6,9,9,ink);
                if(icon==Icon.EXACT){g.fill(x+8,y+8,x+13,y+9,StationUi.WARNING);g.fill(x+8,y+11,x+13,y+12,StationUi.WARNING);}
            }
            case STOCK, NO_STOCK -> {
                box(g,x+2,y+2,12,13,ink);g.fill(x+4,y+11,x+12,y+13,ink);
                g.fill(x+4,y+7,x+12,y+9,ink);g.fill(x+1,y+3,x+15,y+5,StationUi.WARNING);
                if(icon==Icon.NO_STOCK)line(g,x+2,y+14,x+14,y+2,StationUi.ERROR);
            }
            case CLEAR -> {
                g.fill(x+3,y+4,x+14,y+6,ink);g.fill(x+6,y+2,x+11,y+3,ink);
                line(g,x+4,y+7,x+4,y+14,ink);line(g,x+13,y+7,x+13,y+14,ink);
                line(g,x+4,y+14,x+13,y+14,ink);g.fill(x+7,y+8,x+8,y+12,ink);g.fill(x+10,y+8,x+11,y+12,ink);
            }
            case MINUS, PLUS -> {g.fill(x+3,y+7,x+13,y+9,ink);if(icon==Icon.PLUS)g.fill(x+7,y+3,x+9,y+13,ink);}
            case INVERT -> {
                line(g,x+2,y+4,x+7,y+4,ink);line(g,x+7,y+4,x+7,y+12,ink);
                line(g,x+7,y+12,x+14,y+12,ink);g.fill(x+1,y+3,x+3,y+6,ink);box(g,x+11,y+2,4,4,ink);
            }
            case CLEAR_CASING, COPPER_CASING -> {
                box(g,x+1,y+3,14,10,StationUi.COPPER);
                if(icon==Icon.COPPER_CASING)g.fill(x+3,y+5,x+13,y+11,StationUi.COPPER);
                else{line(g,x+4,y+10,x+8,y+6,ink);line(g,x+9,y+10,x+12,y+7,ink);}
            }
            case HEAT -> {
                line(g,x+4,y+12,x+2,y+9,ink);line(g,x+2,y+9,x+6,y+4,ink);line(g,x+6,y+4,x+7,y+7,ink);
                line(g,x+7,y+7,x+10,y+1,ink);line(g,x+10,y+1,x+13,y+9,ink);line(g,x+13,y+9,x+11,y+13,ink);
                g.fill(x+5,y+8,x+11,y+14,ink);g.fill(x+7,y+10,x+9,y+14,StationUi.WARNING);
            }
            case HELP -> {
                box(g,x+2,y+2,12,12,ink);g.fill(x+7,y+6,x+9,y+11,ink);g.fill(x+7,y+4,x+9,y+5,ink);
            }
        }
    }

    static void face(GuiGraphics g, Direction side, int x, int y, int ink) {
        int top=side==Direction.UP?ink:0xff738379;
        int left=side==Direction.SOUTH||side==Direction.NORTH?ink:0xff5d7165;
        int right=side==Direction.EAST||side==Direction.WEST?ink:0xff485c51;
        for(int row=0;row<4;row++)g.fill(x+6-row*2,y+row,x+7+row*2,y+row+1,top);
        for(int row=0;row<4;row++)g.fill(x+row*2,y+4+row,x+13-row*2,y+5+row,top);
        for(int col=0;col<6;col++){
            int drop=col/2;g.fill(x+col,y+4+drop,x+col+1,y+11+drop,left);
            g.fill(x+7+col,y+6-col/2,x+8+col,y+13-col/2,right);
        }
        if(side==Direction.DOWN)line(g,x+1,y+11,x+7,y+14,ink);
        if(side==Direction.NORTH||side==Direction.WEST)g.fill(x+5,y+7,x+9,y+9,StationUi.PANEL);
    }

    private static void arrow(GuiGraphics g,int x,int y,int length,boolean right,int ink){
        g.fill(x,y,x+length,y+2,ink);int tip=right?x+length-1:x;
        line(g,tip+(right?-3:3),y-3,tip,y,ink);line(g,tip,y+1,tip+(right?-3:3),y+4,ink);
    }
    private static void box(GuiGraphics g,int x,int y,int w,int h,int ink){g.renderOutline(x,y,w,h,ink);}
    private static void line(GuiGraphics g,int x0,int y0,int x1,int y1,int ink){
        int dx=Math.abs(x1-x0),sx=x0<x1?1:-1,dy=-Math.abs(y1-y0),sy=y0<y1?1:-1,error=dx+dy;
        while(true){g.fill(x0,y0,x0+1,y0+1,ink);if(x0==x1&&y0==y1)return;int twice=2*error;
            if(twice>=dy){error+=dy;x0+=sx;}if(twice<=dx){error+=dx;y0+=sy;}}
    }
}
