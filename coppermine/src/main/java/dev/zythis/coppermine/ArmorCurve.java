package dev.zythis.coppermine;

import java.util.List;

/** What repeated payments of one metal are worth in armor and toughness (#1007): milestones of steps and weight,
 * joined by straight lines and flat after the last. A metal's listed armor times the weight is its bonus.
 *
 * Default prices make one plain, tier I, II, III or IV block buy 4, 16, 52, 160 or 484 steps exactly. Each step up to
 * tier III is worth more than the one before, then a long tail finishes at tier IV. */
record ArmorCurve(List<Double> steps,List<Double> weights){
    static final List<String> DEFAULT=List.of("4:0.08","16:0.44","52:1.88","160:8.36","484:11.6");
    private static final ArmorCurve FALLBACK=parse(DEFAULT);
    private static volatile List<? extends String> source;
    private static volatile ArmorCurve parsed=FALLBACK;

    static boolean validEntry(Object entry){
        return entry instanceof String text&&numbers(text)!=null;
    }
    private static double[] numbers(String text){
        var parts=text.split(":",-1);
        if(parts.length!=2)return null;
        try{
            double step=Double.parseDouble(parts[0].trim()),weight=Double.parseDouble(parts[1].trim());
            return step>0&&weight>0&&Double.isFinite(step)&&Double.isFinite(weight)?new double[]{step,weight}:null;
        }catch(NumberFormatException ignored){return null;}
    }

    /** Null unless both strictly rise. A flat stretch would refuse every step across it and lock out the rest. */
    static ArmorCurve parse(List<? extends String> entries){
        var steps=new java.util.ArrayList<Double>(List.of(0d));
        var weights=new java.util.ArrayList<Double>(List.of(0d));
        for(var entry:entries){
            var n=numbers(entry);
            if(n==null||n[0]<=steps.getLast()||n[1]<=weights.getLast())return null;
            steps.add(n[0]);weights.add(n[1]);
        }
        return new ArmorCurve(List.copyOf(steps),List.copyOf(weights));
    }

    static ArmorCurve configured(){
        var now=CopperlineConfig.armorMilestones();
        if(!now.equals(source)){
            var curve=parse(now);
            if(curve==null)com.mojang.logging.LogUtils.getLogger()
                .warn("equipment.armorMilestones must rise from left to right. Using the default curve instead of {}",now);
            parsed=curve==null?FALLBACK:curve;
            source=List.copyOf(now);
        }
        return parsed;
    }

    double weight(double at){
        if(at<=0)return 0;
        for(int i=1;i<steps.size();i++){
            double end=steps.get(i);
            if(at>end)continue;
            double start=steps.get(i-1),from=weights.get(i-1);
            return from+(weights.get(i)-from)*(at-start)/(end-start);
        }
        return weights.getLast();
    }

    /** Scarce metals climb faster: each step counts as many as the metal's core tier (diamond two, netherite three). */
    static int pace(OmniMaterial metal){
        return metal.core().filter(ArmorInvestments::reachable).map(c->Math.max(1,c.tier())).orElse(1);
    }
}
