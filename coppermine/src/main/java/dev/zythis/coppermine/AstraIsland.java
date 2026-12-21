package dev.zythis.coppermine;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Data chosen at structure planning time and frozen into the saved terrain piece. */
record AstraIsland(String name, String crest, String trees, String strata, String flowers,
                   String marker, String shoulder, String scale, String story) {
    private static final Gson JSON = new Gson();
    private static final JsonObject DESIGNS = load();

    private static JsonObject load() {
        try (var stream = AstraIsland.class.getResourceAsStream("/data/coppermine/copperline/astra_islands.json")) {
            if (stream == null) throw new IllegalStateException("Missing Astra island profiles");
            return JSON.fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject.class);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static AstraIsland choose(ExplorationSites.Site site) {
        if ((site.environment()!=WorldStarts.Kind.SKY && site.environment()!=WorldStarts.Kind.OCEAN)
                || site.type()==ExplorationSites.Type.DUNGEON) return null;
        var id=(site.environment().name()+"_"+site.terrain().form().name()).toLowerCase(Locale.ROOT);
        return JSON.fromJson(DESIGNS.get(id),AstraIsland.class);
    }

    String save() { return JSON.toJson(this); }
    static AstraIsland read(String value) { return JSON.fromJson(value,AstraIsland.class); }

    int radius(ExplorationSites.Site site) {
        int grade=switch(scale) { case "vast" -> 2; case "grand" -> 1; default -> 0; };
        if (site.type()==ExplorationSites.Type.LANDFORM) return 38+grade*5+site.size()*9;
        return 24+grade+site.size()*2;
    }

    double coast(int x,int z,int form,double phase,int radius,double deck,boolean open) {
        double a=Math.atan2(z,x);
        double wave=switch(shoulder) {
            case "swept" -> 4*Math.sin(2*a+phase)+2*Math.cos(5*a-phase);
            case "broken" -> 3*Math.cos(5*a+phase)+2*Math.sin(9*a)+Math.sin(.4*x+.28*z);
            default -> 3*Math.sin(3*a+phase)+Math.cos(4*a);
        };
        if (!open) {
            double cut=switch(form) {
                case 1 -> 9*Math.pow(Math.max(0,Math.cos(a-.4)),6);
                case 2 -> 4*(1+Math.sin(.16*x+.12*z+phase));
                default -> 3*(1+Math.sin(2*a));
            };
            // Leave a navigable shelf outside the estate fence. Opposing
            // village shores stay inside their 14-chunk minimum separation.
            return Math.clamp(radius+wave-cut,13,32)-deck;
        }
        double u=x*Math.cos(phase)+z*Math.sin(phase),v=z*Math.cos(phase)-x*Math.sin(phase);
        double land=radius+wave-Math.hypot(u*.82,v);
        if (form==1) land=Math.min(land,Math.hypot(u-radius*.91,v)-radius*.52);
        if (form==2) land+=Math.sin(v*.22+phase)*Math.max(0,u/radius)*7;
        return Math.min(land,105-Math.max(Math.abs(x),Math.abs(z)));
    }

    int height(int x,int z,double inward,double deck,double phase,boolean open,boolean ocean) {
        if (!open && deck<=5) return 0;
        double wave=.5+.25*Math.sin(.095*x+phase)+.25*Math.cos(.13*z-phase);
        double crestHeight=switch(crest) {
            case "steps" -> 2*Math.floor(6*wave);
            case "spire" -> 3+17*wave*wave*wave;
            default -> 2+10*wave*Math.abs(Math.cos(.06*x+phase));
        };
        double factor=Math.clamp(inward/16,0,1);
        if (!open) factor*=Math.clamp((deck-5)/12,0,1);
        if (!open && z>0) factor*=Math.clamp((Math.abs(x)-3)/9.0,0,1);
        return (int)Math.floor(crestHeight*factor)-(ocean?(int)Math.ceil(Math.max(0,8-inward)*.64):0);
    }

    Block rock() {
        return switch(strata) {
            case "granite" -> Blocks.GRANITE;
            case "chalk" -> Blocks.CALCITE;
            case "basalt" -> Blocks.BASALT;
            default -> Blocks.TUFF;
        };
    }
    Block bloom() {
        return switch(flowers) {
            case "gold" -> Blocks.DANDELION;
            case "blue" -> Blocks.CORNFLOWER;
            default -> Blocks.PINK_TULIP;
        };
    }
    Block log() {
        return switch(trees) {
            case "birch" -> Blocks.BIRCH_LOG;
            case "cherry" -> Blocks.CHERRY_LOG;
            case "spruce" -> Blocks.SPRUCE_LOG;
            default -> Blocks.OAK_LOG;
        };
    }
    Block leaves() {
        return switch(trees) {
            case "birch" -> Blocks.BIRCH_LEAVES;
            case "cherry" -> Blocks.CHERRY_LEAVES;
            case "spruce" -> Blocks.SPRUCE_LEAVES;
            default -> Blocks.OAK_LEAVES;
        };
    }
}
