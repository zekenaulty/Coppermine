package dev.zythis.coppermine;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server-side rates, in {@code config/coppermine-server.toml} or its per-world {@code serverconfig} override. Read through the helpers: they fall back to defaults until loaded. */
public final class CopperlineConfig {
    private CopperlineConfig(){}
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.IntValue BATCH_MAX;
    static final ModConfigSpec.DoubleValue BATCH_EXTRA_WORK;
    static final ModConfigSpec.DoubleValue GOLEM_SKILL_XP_RATE,GOLEM_SKILL_SPEED_PER_LEVEL,GOLEM_SKILL_MAX_BONUS;
    static final ModConfigSpec.BooleanValue GOLEM_CRAFT_DIVIDENDS;
    static final ModConfigSpec.IntValue GRID_MAX;
    private static final ModConfigSpec.IntValue RECLAMATION_COST, RECLAMATION_TICKS;
    private static final ModConfigSpec.DoubleValue REFINERY_EFFICIENCY, DIAMOND_CHANCE;
    static final ModConfigSpec.DoubleValue REPAIR_PER_UNIT,INVEST_BASE_COST,INVEST_COST_GROWTH,INVEST_FALLOFF,XP_RATE;
    static final ModConfigSpec.DoubleValue COPPER_BENCH_REPAIR_PER_UNIT;
    static final ModConfigSpec.IntValue MAINTENANCE_XP_PER_PULSE;
    static final ModConfigSpec.BooleanValue PLAYTEST_EQUIPMENT_KIT;
    static final ModConfigSpec.BooleanValue PROVING_GROUND_OPEN;
    static final ModConfigSpec.ConfigValue<String> PROVING_GROUND_FOLDER;
    static final ModConfigSpec.IntValue WORLD_EDIT_PERMISSION,WORLD_EDIT_MAX_BLOCKS;
    static final ModConfigSpec.BooleanValue WORLD_EDIT_EXPORT;
    static final ModConfigSpec.ConfigValue<String> WORLD_EDIT_EXPORT_ROOT;
    static final ModConfigSpec.IntValue TILLING_RANK,SHEARING_RANK,ENGINEERING_RANK,LEVELS_PER_SLOT;
    static final ModConfigSpec.IntValue SPRING_CAPACITY,FLIGHT_COST;
    static final ModConfigSpec.IntValue MOBILE_RANGE;
    static final ModConfigSpec.IntValue VILLAGE_GAP_CHUNKS;
    static final ModConfigSpec.IntValue WILDS_MAX_SEARCHES;
    static final ModConfigSpec.IntValue WILDS_RESERVE_SIZE;
    static final ModConfigSpec.DoubleValue WINDING_RATE,FLIGHT_SCALE,GEAR_ARMOR_CAP,GEAR_TOUGHNESS_CAP;
    static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> ARMOR_MILESTONES;
    static{
        var b=new ModConfigSpec.Builder();
        RECLAMATION_COST=b.comment("Fresh source items discarded per point of vanilla XP on a running Work Belt.")
                .defineInRange("advancedRefinery.reclamationItemsPerXp",64,1,1_000_000);
        RECLAMATION_TICKS=b.comment("Minimum game ticks between Reclamation payments per player. Extra whole points expire.")
                .defineInRange("advancedRefinery.reclamationCooldownTicks",100,1,1_000_000);
        DIAMOND_CHANCE=b.comment("Diamond chance per mineral washed after station level 5 and 128 Mining XP. Zero disables.")
                .defineInRange("advancedRefinery.masteryDiamondChance",0.0001,0.0,1.0);
        REFINERY_EFFICIENCY=b.comment("Fraction of each component line's throughput retained when integrated into the Advanced Refinery. Also scales source startup time.")
                .defineInRange("advancedRefinery.sourceEfficiency",0.85,0.1,1.0);
        b.comment("Golem crafting batches: a golem crafts as many at once as its stock and the order allow.").push("golems");
        BATCH_MAX=b.comment("Most crafts in one batch. A batch is also capped at one stack of its product.")
                .defineInRange("batchMax",64,1,64);
        BATCH_EXTRA_WORK=b.comment("Work for each craft after the first in a batch, as a fraction of one craft's work.",
                "1 means batching saves no time; 0 means a whole batch takes as long as one craft.")
                .defineInRange("batchExtraWork",0.25,0.0,1.0);
        GOLEM_SKILL_XP_RATE=b.comment("Worker experience per successful recipe run, assembly step or gardening action. Idle and failed work earn nothing.")
                .defineInRange("skillXpRate",1.0,0.0,100.0);
        GOLEM_SKILL_SPEED_PER_LEVEL=b.comment("Additional work speed per level in the active discipline. Levels above ten add a quarter of this rate. Does not change shaft RPM or stress.")
                .defineInRange("skillSpeedPerLevel",0.04,0.0,0.25);
        GOLEM_SKILL_MAX_BONUS=b.comment("Maximum additional work speed from a worker's own skills. Tool bonuses remain separate and action-specific.")
                .defineInRange("skillMaxBonus",0.5,0.0,1.0);
        GOLEM_CRAFT_DIVIDENDS=b.comment("Golem crafting rolls the Building bench dividends a player's crafts roll, with the golem's own talents.",
                "The gift goes to the workstation's drawer or storage in reach. Off: golem crafts pay no dividends.")
                .define("craftDividends",true);
        MOBILE_RANGE=b.comment("Maximum distance of an explicitly registered mobile worker port. Loaded chunks only; at most eight ports per worker.").defineInRange("mobileRange",32,4,48);
        b.pop();
        b.comment("The Advanced Refinery's crafting grid (Mechanical Crafting Module).").push("craftingGrid");
        GRID_MAX=b.comment("Largest grid side. The grid is the largest square the fitted Mechanical Crafters fill, up to this.")
                .defineInRange("maxSize",9,3,9);
        b.pop();
        b.comment("The Omni-Tool: repair, material investment at the Toolmaking Module, and use experience.").push("omniTool");
        REPAIR_PER_UNIT=b.comment("Durability one unit of the tool's base material restores, as a fraction of its maximum.")
                .defineInRange("repairPerUnit",0.25,0.01,1.0);
        COPPER_BENCH_REPAIR_PER_UNIT=b.comment("Durability one copper core unit restores during manual Project Table servicing only.",
                "Does not change crafting-grid, anvil, golem or portable repair, or repair of later cores.")
                .defineInRange("copperBenchRepairPerUnit",0.5,0.01,1.0);
        MAINTENANCE_XP_PER_PULSE=b.comment("Maximum banked XP an enabled maintenance fitting may spend each second.",
                "The player's protected balance and explicitly assigned remaining allowance also apply. Each point repairs two durability.")
                .defineInRange("maintenanceXpPerPulse",4,1,64);
        INVEST_BASE_COST=b.comment("Items the first investment of a material costs.")
                .defineInRange("investBaseCost",1.0,1.0,64.0);
        INVEST_COST_GROWTH=b.comment("Each investment of the same material costs this much more, as a fraction of the base cost.",
                "With 0.5 the first five cost 1, 2, 2, 3 and 3.")
                .defineInRange("investCostGrowth",0.5,0.0,8.0);
        INVEST_FALLOFF=b.comment("Diminishing returns: each further unit of one material adds this fraction of the previous unit's bonus.",
                "0.8 caps a material at five times its first unit; 1 means no falloff.")
                .defineInRange("investFalloff",0.8,0.0,1.0);
        XP_RATE=b.comment("Multiplier on all tool experience from use, by players and golems.")
                .defineInRange("xpRate",1.0,0.0,100.0);
        TILLING_RANK=b.comment("Harvest rank a player needs to add tilling (with a hoe) to their tool.")
                .defineInRange("tillingHarvestRank",2,1,10);
        SHEARING_RANK=b.comment("Harvest rank a player needs to add shearing (with shears) to their tool.")
                .defineInRange("shearingHarvestRank",3,1,10);
        ENGINEERING_RANK=b.comment("Building rank a player needs to add engineering (with a Create Wrench) to their tool.")
                .defineInRange("engineeringRank",2,1,10);
        LEVELS_PER_SLOT=b.comment("Tool levels (summed over its functions) for each treatment slot beyond the first.")
                .defineInRange("levelsPerTreatmentSlot",3,1,50);
        b.pop();
        b.push("equipment");
        SPRING_CAPACITY=b.comment("Drive units in one spring cell. Matrix and core tiers hold four and sixteen cells.")
                .defineInRange("springCapacity",24000,1000,1000000);
        FLIGHT_COST=b.comment("Drive units per flight tick in Survey. Cruise and Express add 10 and 20.")
                .defineInRange("flightCost",16,1,500);
        WINDING_RATE=b.comment("Drive units wound per RPM per tick at a turning refinery Toolmaking bench, capped at 256.")
                .defineInRange("windingRate",.5,.05,4);
        FLIGHT_SCALE=b.defineInRange("flightSpeedScale",1,.25,1.5);
        GEAR_ARMOR_CAP=b.comment("Most armor that metals, training and laminate together add to one piece.",
                "Replaces armorBonusCap. Minecraft counts at most 30 armor in total: 12 from a full copper suit,",
                "up to 2.5 from Plated Poise, and 3.75 more on each of four pieces.")
                .defineInRange("armorImprovementCap",3.75,0.0,30.0);
        GEAR_TOUGHNESS_CAP=b.comment("Most toughness that cores and metals together add to one piece. Minecraft counts at most 20 in total.")
                .defineInRange("toughnessImprovementCap",3.0,0.0,20.0);
        ARMOR_MILESTONES=b.comment("What repeated payments of one metal are worth on armor, as steps:weight, rising from left to right.",
                "A metal's armor and toughness are multiplied by the weight. At default prices a plain, tier I, II, III or IV",
                "block buys 4, 16, 52, 160 or 484 steps. Diamond steps count twice and netherite three times.",
                "Armor already earned under the earlier curve keeps its value. Durability and enchantability use investFalloff.")
                .defineListAllowEmpty("armorMilestones",ArmorCurve.DEFAULT,()->"600:12",ArmorCurve::validEntry);
        b.pop();
        b.push("playtesting");
        PLAYTEST_EQUIPMENT_KIT=b.comment("Issue one base clockwork armor set and a usable basic storage belt per player, including existing saves.",
                "Enabled for this playtest pack. Disable for ordinary Survival starts; claimed kits are never issued again automatically.")
                .define("playtestEquipmentKit",true);
        PROVING_GROUND_OPEN=b.comment("Let any player use a Proving Gate and the /coppermine qa commands. Off keeps the Proving Ground,",
                "its exports and its live templates to operators.")
                .define("provingGroundOpen",true);
        PROVING_GROUND_FOLDER=b.comment("Absolute folder for Proving Ground exports, history and the agent's inbox. Empty uses qa/ in the game folder.")
                .define("provingGroundFolder","");
        b.pop();
        b.push("worldEdit");
        WORLD_EDIT_PERMISSION=b.comment("Command permission level a player needs in addition to carrying a WorldEdit Wand.",
                "0 lets any wand holder edit. Set 2 to keep WorldEdit to operators who also carry the wand.")
                .defineInRange("permissionLevel",0,0,4);
        WORLD_EDIT_MAX_BLOCKS=b.comment("Most positions one WorldEdit operation may read or change: a selection, clipboard, shape, stack or move.")
                .defineInRange("maxBlocks",1_048_576,1,50_000_000);
        WORLD_EDIT_EXPORT=b.comment("Allow 'template save --export' and 'template pool add' to write into a Coppermine source checkout.",
                "Exports need a resources folder: exportRoot, or coppermine/src/main/resources found above the game directory.")
                .define("export",true);
        WORLD_EDIT_EXPORT_ROOT=b.comment("Absolute resources folder for exports. Empty searches upward from the game directory.")
                .define("exportRoot","");
        b.pop();
        b.comment("Wilds home searches: finding a native village and a fresh clearing beside it.").push("wilds");
        WILDS_MAX_SEARCHES=b.comment("Searches that may run at once, one per team. They share one chunk-loading budget,",
                "so more searches do not load more terrain per tick; each just gets a smaller share.")
                .defineInRange("maxConcurrentSearches",6,1,32);
        WILDS_RESERVE_SIZE=b.comment("Clearings prepared in the background while players are online and nobody is searching,",
                "so a new team can be given one at once. Each is checked again before use; 0 turns this off.")
                .defineInRange("reserveSize",2,0,8);
        b.pop();
        VILLAGE_GAP_CHUNKS=b.comment("Target clear chunks between the edges of new villages in all worlds.",
                "Allows for island shores, caves and streets. Actual gaps vary with layout and terrain.",
                "0 keeps the original placement rules. Reopen the world to apply. Existing villages stay put.")
                .worldRestart().defineInRange("worldgen.villageGapChunks",40,0,96);
        ProgressionConfig.define(b);
        SPEC=b.build();
    }
    static int villageGapChunks(){return get(VILLAGE_GAP_CHUNKS);}
    static int wildsReserveSize(){return SPEC.isLoaded()?WILDS_RESERVE_SIZE.get():WILDS_RESERVE_SIZE.getDefault();}
    static int wildsMaxSearches(){return SPEC.isLoaded()?WILDS_MAX_SEARCHES.get():WILDS_MAX_SEARCHES.getDefault();}
    static int batchMax(){return SPEC.isLoaded()?BATCH_MAX.get():BATCH_MAX.getDefault();}
    static int mobileRange(){return SPEC.isLoaded()?MOBILE_RANGE.get():MOBILE_RANGE.getDefault();}
    static double golemSkillXpRate(){return get(GOLEM_SKILL_XP_RATE);}
    static float golemSkillSpeedPerLevel(){return (float)get(GOLEM_SKILL_SPEED_PER_LEVEL);}
    static float golemSkillMaxBonus(){return (float)get(GOLEM_SKILL_MAX_BONUS);}
    static boolean golemCraftDividends(){return SPEC.isLoaded()?GOLEM_CRAFT_DIVIDENDS.get():GOLEM_CRAFT_DIVIDENDS.getDefault();}
    static float batchExtraWork(){return (float)(double)(SPEC.isLoaded()?BATCH_EXTRA_WORK.get():BATCH_EXTRA_WORK.getDefault());}
    static int gridMax(){return SPEC.isLoaded()?GRID_MAX.get():GRID_MAX.getDefault();}
    static int reclamationCost(){return get(RECLAMATION_COST);}
    static int reclamationTicks(){return get(RECLAMATION_TICKS);}
    static double diamondChance(){return get(DIAMOND_CHANCE);}
    static double refineryEfficiency(){return get(REFINERY_EFFICIENCY);}
    private static double get(ModConfigSpec.DoubleValue v){return SPEC.isLoaded()?v.get():v.getDefault();}
    private static int get(ModConfigSpec.IntValue v){return SPEC.isLoaded()?v.get():v.getDefault();}
    static double repairPerUnit(){return get(REPAIR_PER_UNIT);}
    static double copperBenchRepairPerUnit(){return get(COPPER_BENCH_REPAIR_PER_UNIT);}
    static int maintenanceXpPerPulse(){return get(MAINTENANCE_XP_PER_PULSE);}
    public static boolean playtestEquipmentKit(){return SPEC.isLoaded()?PLAYTEST_EQUIPMENT_KIT.get():PLAYTEST_EQUIPMENT_KIT.getDefault();}
    public static boolean provingGroundOpen(){return SPEC.isLoaded()?PROVING_GROUND_OPEN.get():PROVING_GROUND_OPEN.getDefault();}
    public static String provingGroundFolder(){return SPEC.isLoaded()?PROVING_GROUND_FOLDER.get():PROVING_GROUND_FOLDER.getDefault();}
    public static int worldEditPermission(){return get(WORLD_EDIT_PERMISSION);}
    public static int worldEditMaxBlocks(){return get(WORLD_EDIT_MAX_BLOCKS);}
    public static boolean worldEditExport(){return SPEC.isLoaded()?WORLD_EDIT_EXPORT.get():WORLD_EDIT_EXPORT.getDefault();}
    public static String worldEditExportRoot(){return SPEC.isLoaded()?WORLD_EDIT_EXPORT_ROOT.get():WORLD_EDIT_EXPORT_ROOT.getDefault();}
    static double investBaseCost(){return get(INVEST_BASE_COST);}
    static double investCostGrowth(){return get(INVEST_COST_GROWTH);}
    static double investFalloff(){return get(INVEST_FALLOFF);}
    static double xpRate(){return get(XP_RATE);}
    static int tillingRank(){return get(TILLING_RANK);}
    static int shearingRank(){return get(SHEARING_RANK);}
    static int engineeringRank(){return get(ENGINEERING_RANK);}
    static int levelsPerSlot(){return get(LEVELS_PER_SLOT);}
    static int springCapacity(){return get(SPRING_CAPACITY);}
    static int flightCost(){return get(FLIGHT_COST);}
    static double windingRate(){return get(WINDING_RATE);}
    public static double flightScale(){return get(FLIGHT_SCALE);}
    static double gearArmorCap(){return get(GEAR_ARMOR_CAP);}
    static double gearToughnessCap(){return get(GEAR_TOUGHNESS_CAP);}
    static java.util.List<? extends String> armorMilestones(){return SPEC.isLoaded()?ARMOR_MILESTONES.get():ArmorCurve.DEFAULT;}
    /** Work for {@code crafts} runs of a recipe whose single run costs {@code one}. */
    static float batchWork(float one,int crafts){return one*(1+Math.max(0,crafts-1)*batchExtraWork());}
}
