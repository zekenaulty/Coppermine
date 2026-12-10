package dev.mycraft.copperline;

/**
 * Each compressed tier packs four mills of the tier below it. Sealed tiers carry their own water
 * reservoir (the buckets in their fabrication plan) and run without a current underneath.
 */
public enum WaterMillTier {
    COMPACT("compact_water_mill","standard",false,1,false),
    HEAVY("heavy_water_mill","heavy",true,1,false),
    ADVANCED_COMPACT("advanced_compact_water_mill","advanced_compact",false,4,true),
    ADVANCED_HEAVY("advanced_heavy_water_mill","advanced_heavy",true,4,true),
    INDUSTRIAL_COMPACT("industrial_compact_water_mill","industrial_compact",false,16,true),
    INDUSTRIAL_HEAVY("industrial_heavy_water_mill","industrial_heavy",true,16,true);

    public final String id, key;
    /** Large water wheels inside (native 4 RPM, six doublings) instead of ordinary ones. */
    public final boolean large;
    /** How many first-tier, four-wheel mills this block is worth. */
    public final int mills;
    public final boolean sealed;
    WaterMillTier(String id,String key,boolean large,int mills,boolean sealed){
        this.id=id;this.key=key;this.large=large;this.mills=mills;this.sealed=sealed;
    }
}
