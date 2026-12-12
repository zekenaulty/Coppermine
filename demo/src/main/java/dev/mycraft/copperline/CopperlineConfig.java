package dev.mycraft.copperline;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-side rates, in {@code serverconfig/mycraft-server.toml}. Read through the helpers: they fall back to defaults until loaded. */
public final class CopperlineConfig {
    private CopperlineConfig(){}
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue BATCH_MAX;
    static final ModConfigSpec.DoubleValue BATCH_EXTRA_WORK;
    static final ModConfigSpec.IntValue GRID_MAX;
    static{
        var b=new ModConfigSpec.Builder();
        b.comment("Golem crafting batches: a golem crafts as many at once as its stock and the order allow.").push("golems");
        BATCH_MAX=b.comment("Most crafts in one batch. A batch is also capped at one stack of its product.")
                .defineInRange("batchMax",64,1,64);
        BATCH_EXTRA_WORK=b.comment("Work for each craft after the first in a batch, as a fraction of one craft's work.",
                "1 means batching saves no time; 0 means a whole batch takes as long as one craft.")
                .defineInRange("batchExtraWork",0.25,0.0,1.0);
        b.pop();
        b.comment("The Advanced Refinery's crafting grid (Mechanical Crafting Module).").push("craftingGrid");
        GRID_MAX=b.comment("Largest grid side. The grid is the largest square the fitted Mechanical Crafters fill, up to this.")
                .defineInRange("maxSize",9,3,9);
        b.pop();
        SPEC=b.build();
    }
    static int batchMax(){return SPEC.isLoaded()?BATCH_MAX.get():BATCH_MAX.getDefault();}
    static float batchExtraWork(){return (float)(double)(SPEC.isLoaded()?BATCH_EXTRA_WORK.get():BATCH_EXTRA_WORK.getDefault());}
    static int gridMax(){return SPEC.isLoaded()?GRID_MAX.get():GRID_MAX.getDefault();}
    /** Work for {@code crafts} runs of a recipe whose single run costs {@code one}. */
    static float batchWork(float one,int crafts){return one*(1+Math.max(0,crafts-1)*batchExtraWork());}
}
