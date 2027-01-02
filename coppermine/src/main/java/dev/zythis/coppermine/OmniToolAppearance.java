package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Read-only visual projection of the existing tool. No model state is saved back onto an item. */
public final class OmniToolAppearance {
    private static final State NONE=new State(OmniTool.Mode.SMART,-1,false,false,0,0,false,false,false,false,false,false,0);
    // Bit order is stable. Each inlay is independent, so a tool may skip strata.
    static final String TEMPER_KEY="OmniTempers";
    public static final List<String> INLAYS=List.of("copper","iron","deepslate","gold",
        "redstone","obsidian","diamond","netherite");
    private OmniToolAppearance() {}

    /**
     * Bounded model choices, suitable as a cache key. Grade -1 means this is not an Omni-Tool.
     * Metal colour, enchantment glint and names retain their existing rendering paths.
     */
    public record State(OmniTool.Mode mode,int grade,boolean engineering,boolean drive,int honed,int impact,
                        boolean counterweight,boolean saw,boolean tilling,boolean shearing,boolean broken,
                        boolean blade,int temperMask) {
        /** Stable assembly order shared by the inventory icon and held model. */
        public List<String> parts() {
            if(grade<0)return List.of();
            var parts=new ArrayList<String>(10);
            parts.add("base_"+grade);
            if(engineering)parts.add("engineering");
            if(drive)parts.add("drive");
            if(honed>0)parts.add("honed_"+honed);
            if(impact>0)parts.add("impact_"+impact);
            if(counterweight)parts.add("counterweight");
            if(saw)parts.add("saw");
            if(tilling)parts.add("tilling");
            if(shearing)parts.add("shearing");
            if(blade)parts.add("blade");
            // Smart and Mine show the plain hammer head; every other mode fits its own head.
            if(mode!=OmniTool.Mode.SMART&&mode!=OmniTool.Mode.MINE)parts.add("mode_"+mode.getSerializedName());
            for(int i=0;i<INLAYS.size();i++)
                if((temperMask & (1<<i))!=0)parts.add("temper_"+INLAYS.get(i));
            if(broken)parts.add("broken");
            return List.copyOf(parts);
        }
    }

    /** Reads even an uninitialised creative/JEI stack without assigning its identity or refreshing its stats. */
    public static State of(ItemStack stack) {
        if(stack==null||!OmniTool.is(stack))return NONE;
        int grade=OmniTool.grade(stack);
        int honed=OmniTool.treatment(stack,OmniTreatment.Treatment.HONED);
        boolean impact=OmniTool.treatment(stack,OmniTreatment.Treatment.IMPACT)>0;
        var mode=OmniTool.mode(stack);
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);
        return new State(OmniTool.modeAvailable(stack,mode)?mode:OmniTool.Mode.SMART,grade,
            OmniTool.has(stack,OmniTool.Function.ENGINEERING),
            OmniTool.treatment(stack,OmniTreatment.Treatment.GEARED_DRIVE)>0,
            honed<=0?0:honed>=3?2:1,
            // Impact has one gameplay level. A Rare-or-better tool refines that installed head's
            // housing; the second model does not promise another upgrade level or extra damage.
            impact?(grade>=2?2:1):0,
            OmniTool.treatment(stack,OmniTreatment.Treatment.COUNTERBALANCE)>0,
            OmniTool.treatment(stack,OmniTreatment.Treatment.SAW_ARBOR)>0,
            OmniTool.has(stack,OmniTool.Function.TILLING),
            OmniTool.has(stack,OmniTool.Function.SHEARING),
            OmniTool.broken(stack),
            OmniTool.treatment(stack,OmniTreatment.Treatment.CLOCKWORK_BLADE)>0,
            data.contains(TEMPER_KEY)?data.copyTag().getInt(TEMPER_KEY) & 0xff:0);
    }

    public static List<String> parts(ItemStack stack) { return of(stack).parts(); }
}
