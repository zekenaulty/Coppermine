package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The Omni-Tool: one tool for the whole journey. It mines like a pickaxe, axe and shovel at once (the block's tags
 * choose), and right-click actions (strip, path, till, shear) happen only in the mode the player chose, so a log is
 * never stripped by accident. Tilling and shearing are added at a Toolmaking Module.
 *
 * <p>Everything about a tool is an item component, so it survives storage, golems, packing and every repair:
 * <ul>
 *   <li>{@code omni_id}: who this tool is (assigned when first made or held).</li>
 *   <li>{@code omni_core}: the material it is built around; sets its harvest tier and base stats, and repairs it.</li>
 *   <li>{@code omni_xp}: experience per function from use. Each level makes that function faster and wear less.</li>
 *   <li>{@code omni_upgrades}: materials invested and treatments worked in at a Toolmaking Module, and the functions
 *       added there.</li>
 *   <li>{@code omni_mode}: the right-click mode.</li>
 * </ul>
 * Durability, mining rules and attack are derived from those and written to the vanilla components by
 * {@link #refresh}, so enchanting, the anvil and every "is this the right tool" check work as on any tool.
 *
 * <p>Levelling does three things beyond the level's own speed and wear: every few levels in total open room for
 * another treatment ({@link #capacity}); totals raise the tool's grade, Common to Legendary, each grade a "+1" to
 * durability, speed and enchantability ({@link #grade}); and a function at level 5 (seasoned) or 10 (mastered) brings
 * the matching skill's finds sooner ({@link #relief}).
 *
 * <p>It is never destroyed: at its last point of durability it stops working (no speed, no drops, no actions) until
 * mended with its core material, at any crafting table, a Project Table, an anvil, or by Mending.
 */
public final class OmniTool extends Item {
    /** A kind of work the tool does. Each has its own experience. */
    public enum Function implements StringRepresentable{
        MINING(BlockTags.MINEABLE_WITH_PICKAXE),WOODCUTTING(BlockTags.MINEABLE_WITH_AXE),DIGGING(BlockTags.MINEABLE_WITH_SHOVEL),
        TILLING(BlockTags.MINEABLE_WITH_HOE),SHEARING(null),
        /** Working Create blocks as their wrench does, in wrench mode: added with a Create Wrench. */
        ENGINEERING(null);
        public final TagKey<Block> mines;
        Function(TagKey<Block> mines){this.mines=mines;}
        /** Added at a Toolmaking Module rather than built in. */
        public boolean addOn(){return this==TILLING||this==SHEARING||this==ENGINEERING;}
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        public static final Codec<Function> CODEC=StringRepresentable.fromEnum(Function::values);
    }
    /**
     * Right-click mode, chosen in Omni Functions (#400). {@link Mode#SMART}, the default, lets the block's own right-click
     * go first, then douses, Shift-tills, shears and turns by target; it never strips, scrapes or removes wax, which change
     * a block for good when a turn may have been meant, and it makes no paths and carves no pumpkins: Path and Shear do. The explicit modes do only their own job: Mine leaves right-click free, Strip, Path,
     * Till and Shear use their function alone, Wrench turns blocks before their own right-click and never strips, and
     * Link works Golem Links. Installed survey instruments claim right-click while selected.
     */
    public enum Mode implements StringRepresentable{
        SMART(null),MINE(null),STRIP(Function.WOODCUTTING),PATH(Function.DIGGING),TILL(Function.TILLING),SHEAR(Function.SHEARING),
        WRENCH(null),LINK(null),SURVEY_CORD(null),SURVEY_COMPASS(null);
        /** The function an explicit mode needs fitted, or null. */
        public final Function function;
        Mode(Function function){this.function=function;}
        public String getSerializedName(){return name().toLowerCase(Locale.ROOT);}
        /** Every saved name loads as its own mode. A name from a newer or older build loads as Smart rather than failing. */
        public static final Codec<Mode> CODEC=Codec.STRING.xmap(name->{
            for(var m:values())if(m.getSerializedName().equals(name))return m;
            return SMART;
        },Mode::getSerializedName);
        /** Whether this is one of the explicit tool modes rather than Smart or a survey instrument. */
        public boolean explicit(){return this!=SMART&&this!=SURVEY_CORD&&this!=SURVEY_COMPASS;}
    }
    /** Experience per function. */
    public record Experience(Map<Function,Long> xp){
        public static final Experience NONE=new Experience(Map.of());
        public static final Codec<Experience> CODEC=Codec.unboundedMap(Function.CODEC,Codec.LONG).xmap(Experience::new,Experience::xp);
        public Experience{xp=Map.copyOf(xp);}
        public long get(Function f){return xp.getOrDefault(f,0L);}
        public Experience add(Function f,long n){var m=new HashMap<>(xp);m.merge(f,n,(a,b)->Math.min(Long.MAX_VALUE-b,a)+b);return new Experience(m);}
    }
    /** Materials invested (units of each), functions added and treatments worked in (levels of each) at a Toolmaking Module. */
    public record Upgrades(Map<Item,Integer> invested,Set<Function> added,Map<OmniTreatment.Treatment,Integer> treatments){
        public static final Upgrades NONE=new Upgrades(Map.of(),Set.of(),Map.of());
        public static final Codec<Upgrades> CODEC=RecordCodecBuilder.create(i->i.group(
            Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(),Codec.INT).optionalFieldOf("invested",Map.of()).forGetter(Upgrades::invested),
            Function.CODEC.listOf().xmap(l->(Set<Function>)new HashSet<>(l),s->List.copyOf(s)).optionalFieldOf("added",Set.of()).forGetter(Upgrades::added),
            Codec.unboundedMap(OmniTreatment.Treatment.CODEC,Codec.INT).optionalFieldOf("treatments",Map.of()).forGetter(Upgrades::treatments)
        ).apply(i,Upgrades::new));
        public Upgrades{invested=Map.copyOf(invested);added=Set.copyOf(added);treatments=Map.copyOf(treatments);}
        public Upgrades(Map<Item,Integer> invested,Set<Function> added){this(invested,added,Map.of());}
        public int units(Item m){return invested.getOrDefault(m,0);}
        public int level(OmniTreatment.Treatment t){return treatments.getOrDefault(t,0);}
        /** Capacity in use: one slot per treatment level. */
        public int treated(){int n=0;for(int l:treatments.values())n+=l;return n;}
        public Upgrades invest(Item m){var i=new HashMap<>(invested);i.merge(m,1,Integer::sum);return new Upgrades(i,added,treatments);}
        public Upgrades add(Function f){var a=new HashSet<>(added);a.add(f);return new Upgrades(invested,a,treatments);}
        public Upgrades treat(OmniTreatment.Treatment t){var m=new HashMap<>(treatments);m.merge(t,1,Integer::sum);return new Upgrades(invested,added,m);}
    }

    /** Experience for each level of a function: level 1 at 30, mastery at 14,000 and ten further levels after mastery. */
    public static final long[] LEVELS={0,30,90,220,480,960,1800,3200,5400,8800,14000,18000,23000,29000,36000,44000,53000,63000,74000,86000,99000};
    public static final int MAX_LEVEL=LEVELS.length-1;
    public static final int MASTERY_LEVEL=10;
    /** Per level of the function at work: mining speed, wear shrugged off, and golem work speed. */
    public static final float SPEED_PER_LEVEL=.08f,WEAR_PER_LEVEL=.04f,GOLEM_PER_LEVEL=.05f;
    /**
     * Total levels (across all functions) for each grade: Common, Uncommon, Rare, Very Rare, Legendary. Legendary needs
     * more than three functions can give, so it asks for tilling or shearing too.
     */
    public static final int[] GRADES={0,5,12,22,35};
    /** Per grade, the tool's "+1": durability and speed in proportion, and enchantability. */
    public static final float GRADE_DURABILITY=.10f,GRADE_SPEED=.05f;
    public static final int GRADE_ENCHANTABILITY=2;
    /** Function levels at which the tool is seasoned and mastered in it, and how many strokes sooner each brings the skill's finds. */
    public static final int SEASONED=5,SEASONED_RELIEF=3,MASTERED_RELIEF=6;
    /** Per treatment level. */
    public static final float HASTE_PER_LEVEL=.06f,REINFORCED_PER_LEVEL=.08f,HONED_PER_LEVEL=.5f;
    /** Most wear any tool shrugs off. */
    public static final double MAX_WEAR_SKIP=.8;
    private static final float ATTACK_SPEED=-2.8f;
    /** The function at work while vanilla code damages the tool, so its level can spare wear. */
    private static final ThreadLocal<Function> WORKING=new ThreadLocal<>();

    public OmniTool(){
        super(new Item.Properties().durability(OmniMaterial.COPPER.core().get().durability()).setNoRepair()
            .component(DataComponents.TOOL,toolFor(OmniMaterial.COPPER.core().get(),OmniMaterial.COPPER.core().get().speed(),f->0,Set.of()))
            .attributes(attributes(OmniMaterial.COPPER.core().get().attack(),ATTACK_SPEED)));
    }

    // ---------------- reading a tool ----------------
    public static boolean is(ItemStack s){return s.getItem() instanceof OmniTool;}
    public static UUID id(ItemStack s){return s.get(ToolmakingContent.OMNI_ID.get());}
    public static Item core(ItemStack s){var c=s.get(ToolmakingContent.OMNI_CORE.get());return c==null||coreOf(c)==null?Items.COPPER_INGOT:c;}
    /** The core's data; the built-in copper core when the data map has none. */
    public static OmniMaterial.Core coreSpec(ItemStack s){var c=coreOf(core(s));return c==null?OmniMaterial.COPPER.core().get():c;}
    private static OmniMaterial.Core coreOf(Item item){
        if(item==Items.COPPER_INGOT&&OmniMaterial.of(item)==null)return OmniMaterial.COPPER.core().get();
        var m=OmniMaterial.of(item);return m==null?null:m.core().orElse(null);
    }
    public static Mode mode(ItemStack s){return s.getOrDefault(ToolmakingContent.OMNI_MODE.get(),Mode.SMART);}
    public static Experience experience(ItemStack s){return s.getOrDefault(ToolmakingContent.OMNI_XP.get(),Experience.NONE);}
    public static Upgrades upgrades(ItemStack s){return s.getOrDefault(ToolmakingContent.OMNI_UPGRADES.get(),Upgrades.NONE);}
    public static int level(long xp){int l=0;while(l<MAX_LEVEL&&xp>=LEVELS[l+1])l++;return l;}
    public static int level(ItemStack s,Function f){return is(s)?level(experience(s).get(f)):0;}
    /** Mining, woodcutting and digging come with every tool; tilling and shearing once added. */
    public static boolean has(ItemStack s,Function f){return is(s)&&(!f.addOn()||upgrades(s).added().contains(f));}
    /** Worn to its last point: it does nothing until mended. */
    public static boolean broken(ItemStack s){return is(s)&&s.isDamageableItem()&&s.getDamageValue()>=s.getMaxDamage()-1;}
    public static boolean usable(ItemStack s){return is(s)&&!broken(s);}
    /** Can do {@code f} right now. */
    public static boolean can(ItemStack s,Function f){return usable(s)&&has(s,f);}

    // ---------------- stats ----------------
    /** Total effect of {@code n} units of one material, in first units: each unit adds less than the last. */
    public static double falloff(int n){
        double d=CopperlineConfig.investFalloff();if(n<=0)return 0;
        return d>=1?n:(1-Math.pow(d,n))/(1-d);
    }
    private static double invested(ItemStack s,ToDoubleFunction<OmniMaterial> stat){
        double total=0;
        for(var e:upgrades(s).invested().entrySet()){var m=OmniMaterial.of(e.getKey());if(m!=null)total+=stat.applyAsDouble(m)*falloff(e.getValue());}
        return total;
    }
    public static int maxDurability(ItemStack s){
        return Math.max(2,(int)Math.round((coreSpec(s).durability()+invested(s,OmniMaterial::durability))*(1+GRADE_DURABILITY*grade(s))));
    }
    public static float baseSpeed(ItemStack s){
        float bonus=HASTE_PER_LEVEL*treatment(s,OmniTreatment.Treatment.HASTE)+driveBonus(s);
        return (coreSpec(s).speed()+(float)invested(s,OmniMaterial::speed))*(1+GRADE_SPEED*grade(s))*(1+bonus);
    }
    private static float scaledLevel(int level){return Math.min(MASTERY_LEVEL,level)+Math.max(0,level-MASTERY_LEVEL)*.25f;}
    public static float speed(ItemStack s,Function f){return baseSpeed(s)*(1+SPEED_PER_LEVEL*scaledLevel(level(s,f)));}
    public static int enchantability(ItemStack s){
        return coreSpec(s).enchantability()+(int)Math.round(invested(s,OmniMaterial::enchantability))+GRADE_ENCHANTABILITY*grade(s);
    }
    public static float attack(ItemStack s){
        return coreSpec(s).attack()+bladeDamage(s)+HONED_PER_LEVEL*treatment(s,OmniTreatment.Treatment.HONED)+treatment(s,OmniTreatment.Treatment.IMPACT);
    }
    public static float bladeDamage(ItemStack s){
        return treatment(s,OmniTreatment.Treatment.CLOCKWORK_BLADE)>0?(float)invested(s,OmniMaterial::damage):0;
    }
    private static float driveBonus(ItemStack s){return .10f*treatment(s,OmniTreatment.Treatment.GEARED_DRIVE);}
    public static int treatment(ItemStack s,OmniTreatment.Treatment t){return is(s)?upgrades(s).level(t):0;}

    // ---------------- what levelling brings ----------------
    /** Levels across every function. */
    public static int totalLevels(ItemStack s){int n=0;for(var f:Function.values())n+=level(s,f);return n;}
    public static int masteryLevels(ItemStack s){int n=0;for(var f:Function.values())n+=Math.min(MASTERY_LEVEL,level(s,f));return n;}
    /** 0 Common, 1 Uncommon, 2 Rare, 3 Very Rare, 4 Legendary: by {@link #masteryLevels}. */
    public static int grade(ItemStack s){return gradeFor(masteryLevels(s));}
    public static int gradeFor(int totalLevels){int g=0;while(g+1<GRADES.length&&totalLevels>=GRADES[g+1])g++;return g;}
    public static Rarity rarity(int grade){return grade<=0?Rarity.COMMON:grade==1?Rarity.UNCOMMON:grade==2?Rarity.RARE:Rarity.EPIC;}
    /** Treatment slots: one to start, and one more for every few levels the tool has earned. */
    public static int capacity(ItemStack s){return 1+masteryLevels(s)/CopperlineConfig.levelsPerSlot();}
    /** Treatment slots free. */
    public static int room(ItemStack s){return Math.max(0,capacity(s)-upgrades(s).treated());}
    /**
     * Strokes sooner the matching skill's next find is due when this tool does {@code f}: none until the tool is
     * seasoned in it (level {@value #SEASONED}), more once mastered (the highest level).
     */
    public static int relief(ItemStack tool,Function f){
        if(f==null||!usable(tool))return 0;
        int l=level(tool,f);return l>=MASTERY_LEVEL?MASTERED_RELIEF:l>=SEASONED?SEASONED_RELIEF:0;
    }
    /** A skill's dry-spell limit {@code base}, shortened by the tool breaking {@code state}. Never below four strokes. */
    public static int dryLimit(int base,ItemStack tool,BlockState state){
        int r=is(tool)?relief(tool,functionFor(tool,state)):0;
        return r==0?base:Math.max(4,base-r);
    }
    /** A tool seasoned in digging turns up Mining's pockets in natural soil as well as stone. */
    public static boolean prospects(ItemStack tool,BlockState state){
        return usable(tool)&&soil(state)>0&&functionFor(tool,state)==Function.DIGGING&&level(tool,Function.DIGGING)>=SEASONED;
    }
    public static Set<OmniMaterial.Trait> traits(ItemStack s){
        var out=EnumSet.noneOf(OmniMaterial.Trait.class);
        for(var e:upgrades(s).invested().entrySet()){
            var m=OmniMaterial.of(e.getKey());if(m!=null&&e.getValue()>=OmniMaterial.TRAIT_UNITS)m.trait().ifPresent(out::add);
        }
        return out;
    }
    /** Chance one point of wear is shrugged off while doing {@code f}. */
    public static double wearSkip(ItemStack s,Function f){
        double skip=(f==null?0:WEAR_PER_LEVEL*scaledLevel(level(s,f)))+(traits(s).contains(OmniMaterial.Trait.ENDURING)?.2:0)
            +REINFORCED_PER_LEVEL*treatment(s,OmniTreatment.Treatment.REINFORCED);
        return Math.min(MAX_WEAR_SKIP,skip);
    }

    private static Tool toolFor(OmniMaterial.Core core,float base,java.util.function.ToIntFunction<Function> level,Set<Function> added){
        var rules=new ArrayList<Tool.Rule>();
        rules.add(Tool.Rule.deniesDrops(core.incorrectFor()));
        if(added.contains(Function.SHEARING)){
            // As shears, quicker with shearing levels: cobweb drops string, leaves and wool come away fast.
            float k=1+SPEED_PER_LEVEL*scaledLevel(level.applyAsInt(Function.SHEARING));
            rules.add(Tool.Rule.minesAndDrops(List.of(Blocks.COBWEB),15*k));
            rules.add(Tool.Rule.overrideSpeed(BlockTags.LEAVES,15*k));
            rules.add(Tool.Rule.overrideSpeed(BlockTags.WOOL,5*k));
            rules.add(Tool.Rule.overrideSpeed(List.of(Blocks.VINE,Blocks.GLOW_LICHEN),2*k));
        }
        for(var f:Function.values()){
            if(f.mines==null||(f.addOn()&&!added.contains(f)))continue;
            rules.add(Tool.Rule.minesAndDrops(f.mines,base*(1+SPEED_PER_LEVEL*scaledLevel(level.applyAsInt(f)))));
        }
        return new Tool(rules,1f,1);
    }
    public static Tool tool(ItemStack s){return toolFor(coreSpec(s),baseSpeed(s),f->level(s,f),upgrades(s).added());}
    private static ItemAttributeModifiers attributes(float attack,float attackSpeed){
        return ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE,new AttributeModifier(BASE_ATTACK_DAMAGE_ID,attack,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED,new AttributeModifier(BASE_ATTACK_SPEED_ID,attackSpeed,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
            .build();
    }
    /** Same mining rules? Compared by what they name, since direct block lists have no equality of their own. */
    private static boolean same(Tool a,Tool b){
        if(a==null||b==null)return a==b;
        if(a.defaultMiningSpeed()!=b.defaultMiningSpeed()||a.damagePerBlock()!=b.damagePerBlock()||a.rules().size()!=b.rules().size())return false;
        for(int i=0;i<a.rules().size();i++){
            Tool.Rule x=a.rules().get(i),y=b.rules().get(i);
            if(!x.speed().equals(y.speed())||!x.correctForDrops().equals(y.correctForDrops()))return false;
            var bx=x.blocks().unwrap().mapRight(l->l.stream().map(net.minecraft.core.Holder::value).toList());
            var by=y.blocks().unwrap().mapRight(l->l.stream().map(net.minecraft.core.Holder::value).toList());
            if(!bx.equals(by))return false;
        }
        return true;
    }
    /** Write the derived vanilla components from the tool's state. Changes nothing that is already right. */
    public static void refresh(ItemStack s){
        if(!is(s))return;
        int max=maxDurability(s);
        if(s.getMaxDamage()!=max)s.set(DataComponents.MAX_DAMAGE,max);
        if(s.getDamageValue()>max-1)s.setDamageValue(max-1);
        var tool=tool(s);if(!same(tool,s.get(DataComponents.TOOL)))s.set(DataComponents.TOOL,tool);
        float attackSpeed=ATTACK_SPEED+.25f*treatment(s,OmniTreatment.Treatment.COUNTERBALANCE);
        var attrs=attributes(attack(s),attackSpeed);if(!attrs.equals(s.get(DataComponents.ATTRIBUTE_MODIFIERS)))s.set(DataComponents.ATTRIBUTE_MODIFIERS,attrs);
        var rarity=rarity(grade(s));if(s.get(DataComponents.RARITY)!=rarity)s.set(DataComponents.RARITY,rarity);
    }
    /** Give the tool its identity if it has none yet. */
    public static UUID identify(ItemStack s){
        if(!is(s))return null;
        var id=id(s);if(id==null){id=UUID.randomUUID();s.set(ToolmakingContent.OMNI_ID.get(),id);}
        return id;
    }

    // ---------------- repair ----------------
    /** The item that mends {@code s}: its core material. Null for anything that is not an Omni-Tool. */
    public static Item repairItem(ItemStack s){return is(s)?core(s):null;}
    /** Durability one unit of the core material restores. */
    public static int repairPer(ItemStack s){return Math.max(1,(int)Math.ceil(s.getMaxDamage()*CopperlineConfig.repairPerUnit()));}
    /** Units of core material that would mend {@code s} completely. */
    public static int repairUnits(ItemStack s){
        if(!is(s)||!s.isDamaged())return 0;
        int per=repairPer(s);return (s.getDamageValue()+per-1)/per;
    }
    /** Repair material measured in ninths of a unit of this tool's active core. */
    static int repairValue(ItemStack tool,ItemStack material){
        if(!is(tool)||material.isEmpty())return 0;
        var core=core(tool);
        if(material.is(core))return 9;
        var profile=OmniMaterial.of(core);
        if(profile==null&&core==Items.COPPER_INGOT)profile=OmniMaterial.COPPER;
        if(profile==null)return 0;
        String name=profile.material();
        if(!name.matches("[a-z0-9_./-]+"))return 0;
        if(material.is(repairTag("nuggets/"+name)))return 1;
        if(material.is(repairTag("storage_blocks/"+name)))return BLOCK_REPAIR_VALUE;
        return 0;
    }
    private static TagKey<Item> repairTag(String path){
        return TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c",path));
    }
    /** What a storage block of the core metal mends, in ninths of an ingot. */
    static final int BLOCK_REPAIR_VALUE=81;
    /** The fewest ninths of core material that mend {@code tool} completely, by {@link #repairPoints}. */
    static int repairNeed(ItemStack tool){
        int damage=tool.getDamageValue();
        if(damage<=0)return 0;
        long per=repairPer(tool);
        int need=(int)Math.min(Integer.MAX_VALUE,(9L*damage+per-1)/per);
        // repairPoints mends at least one point for any material, so the smallest pieces can need fewer than the share says.
        while(need>1&&repairPoints(tool,need-1)>=damage)need--;
        return need;
    }
    static int repairPoints(ItemStack tool,int value){
        return (int)Math.min(Integer.MAX_VALUE,Math.max(value>0?1:0,(long)repairPer(tool)*value/9));
    }
    static int repairMaterialCount(ItemStack tool,ItemStack material){
        int value=repairValue(tool,material);
        if(value==0||!tool.isDamaged())return 0;
        long per=(long)repairPer(tool)*value;
        return (int)Math.min(material.getCount(),(9L*tool.getDamageValue()+per-1)/per);
    }
    static ItemStack repairByValue(ItemStack tool,int value){
        var result=tool.copyWithCount(1);
        result.setDamageValue(Math.max(0,tool.getDamageValue()-repairPoints(tool,value)));
        identify(result);
        refresh(result);
        return result;
    }
    /** {@code s} mended with {@code units} of its core material (at most what it needs); everything else is kept. */
    public static ItemStack repair(ItemStack s,int units){
        return repairByValue(s,9*Math.clamp(units,0,repairUnits(s)));
    }

    // ---------------- investing ----------------
    /** Items the next unit of {@code material} costs. */
    public static int investCost(ItemStack s,Item material){
        return Metalwork.cost(upgrades(s).units(material));
    }
    /** Would one more unit of {@code material} reforge the core around it? (It must also be invested to qualify.) */
    public static boolean reforges(ItemStack s,Item material){
        return qualifiesForCore(s,material,upgrades(s).units(material)+1);
    }
    static boolean prepaidCore(ItemStack s,Item material){
        return qualifiesForCore(s,material,upgrades(s).units(material));
    }
    private static boolean qualifiesForCore(ItemStack s,Item material,int units){
        var m=OmniMaterial.of(material);if(m==null||m.core().isEmpty()||material==core(s))return false;
        var c=m.core().get();
        return units>0&&c.tier()>=coreSpec(s).tier()&&units>=c.units()&&level(s,Function.MINING)>=c.miningLevel();
    }
    static ItemStack reforgePrepaid(ItemStack s,Item material){
        var out=s.copyWithCount(1);
        out.set(ToolmakingContent.OMNI_CORE.get(),material);
        identify(out);refresh(out);return out;
    }
    /** {@code s} with one more unit of {@code material} invested, reforged around it when it qualifies. */
    public static ItemStack invest(ItemStack s,Item material){
        var out=s.copyWithCount(1);boolean reforge=reforges(s,material);
        out.set(ToolmakingContent.OMNI_UPGRADES.get(),upgrades(s).invest(material));
        if(reforge)out.set(ToolmakingContent.OMNI_CORE.get(),material);
        identify(out);refresh(out);return out;
    }
    /** {@code s} with one more level of {@code t}. */
    public static ItemStack treat(ItemStack s,OmniTreatment.Treatment t){
        var out=s.copyWithCount(1);out.set(ToolmakingContent.OMNI_UPGRADES.get(),upgrades(s).treat(t));
        identify(out);refresh(out);return out;
    }
    /** {@code s} with {@code f} added. */
    public static ItemStack add(ItemStack s,Function f){
        var out=s.copyWithCount(1);out.set(ToolmakingContent.OMNI_UPGRADES.get(),upgrades(s).add(f));
        identify(out);refresh(out);return out;
    }

    // ---------------- experience ----------------
    /**
     * Skill in the hands makes the tool learn faster: a tenth more per rank of the player's matching skill (Mining for
     * mining and digging, Harvest for the rest). The skills themselves are not touched: a tool earns no skill marks.
     */
    public static double handBonus(Entity who,Function f){
        if(!(who instanceof ServerPlayer p)||p instanceof FakePlayer)return 1;
        int rank=f==Function.MINING||f==Function.DIGGING?MiningSkill.rank(p):f==Function.ENGINEERING?BuilderSkill.rank(p):HarvestSkill.rank(p);
        return 1+.1*(rank-1);
    }
    /**
     * Add experience for {@code amount} of work in {@code f}, scaled by {@link #handBonus}, an Attuned tool's quarter
     * and the server rate; the fraction is rolled. Levelling up rewrites the tool's stats.
     */
    /** Toolmaking milestones in a player's folio, for the quest book. Golems and creative play record nothing. */
    static final String TURNED="tools/first_turn",INVESTED="tools/invested",TREATED="tools/treated",ADDED="tools/added_function",
            ENGINEER="tools/engineering",GRADED="tools/graded",SEASONED_FACT="tools/seasoned";
    static void witness(Entity who,String fact){
        if(who instanceof ServerPlayer p&&!(p instanceof FakePlayer)&&!p.isCreative()&&!p.isSpectator()&&!Copperline.has(p,fact))Copperline.record(p,fact);
    }
    public static void grant(ItemStack s,Function f,double amount,Entity who,RandomSource random){
        if(!is(s)||f==null||amount<=0||(who instanceof Player p&&(p.isCreative()||p.isSpectator())))return;
        double total=amount*CopperlineConfig.xpRate()*handBonus(who,f)*(traits(s).contains(OmniMaterial.Trait.ATTUNED)?1.25:1);
        long whole=(long)total;if(random.nextDouble()<total-whole)whole++;
        if(whole<=0)return;
        int before=level(s,f),gradeBefore=grade(s),roomBefore=capacity(s);
        identify(s);s.set(ToolmakingContent.OMNI_XP.get(),experience(s).add(f,whole));
        int after=level(s,f);
        if(after==before)return;
        refresh(s);
        if(who instanceof ServerPlayer p&&!(p instanceof FakePlayer)){
            var fn=Component.translatable("omni.coppermine.function."+f.getSerializedName());
            int grade=grade(s);
            if(grade>gradeBefore)witness(p,GRADED);
            if(after>=SEASONED)witness(p,SEASONED_FACT);
            if(grade>gradeBefore){
                p.sendSystemMessage(Component.translatable("message.coppermine.omni_tool.grade",s.getHoverName(),
                    Component.translatable("omni.coppermine.grade."+grade)).withStyle(ChatFormatting.GOLD));
                p.level().playSound(null,p.blockPosition(),SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,SoundSource.PLAYERS,.6f,1.2f);
            }else p.level().playSound(null,p.blockPosition(),SoundEvents.PLAYER_LEVELUP,SoundSource.PLAYERS,.5f,1.4f);
            if((before<SEASONED&&after>=SEASONED)||(before<MASTERY_LEVEL&&after>=MASTERY_LEVEL))
                p.sendSystemMessage(Component.translatable("message.coppermine.omni_tool."+(after>=MASTERY_LEVEL?"mastered":"seasoned"),s.getHoverName(),fn,
                    Component.translatable("omni.coppermine.mastery."+f.getSerializedName())).withStyle(ChatFormatting.GOLD));
            var line=Component.translatable("message.coppermine.omni_tool.level",s.getHoverName(),fn,after);
            if(capacity(s)>roomBefore)line.append(Component.translatable("message.coppermine.omni_tool.room"));
            p.displayClientMessage(line.withStyle(ChatFormatting.GOLD),true);
        }
    }
    /** Which function breaking {@code state} exercises, or null when the tool is not the tool for it. */
    public static Function functionFor(ItemStack s,BlockState state){
        if(has(s,Function.SHEARING)&&(state.is(BlockTags.LEAVES)||state.is(BlockTags.WOOL)||state.is(Blocks.COBWEB)
            ||state.is(Blocks.VINE)||state.is(Blocks.GLOW_LICHEN)))return Function.SHEARING;
        if(state.is(BlockTags.MINEABLE_WITH_PICKAXE))return Function.MINING;
        if(state.is(BlockTags.MINEABLE_WITH_AXE))return Function.WOODCUTTING;
        if(state.is(BlockTags.MINEABLE_WITH_SHOVEL))return Function.DIGGING;
        if(has(s,Function.TILLING)&&!state.is(BlockTags.LEAVES)&&(state.is(BlockTags.MINEABLE_WITH_HOE)||HarvestSkill.value(state)>0))return Function.TILLING;
        return null;
    }
    /**
     * Experience a broken block is worth: the existing skills' own valuation (stone 1, ore 3, a log or ripe crop 2,
     * foliage 1), and 1 for natural soil. Blocks a player placed are worth nothing, as for the skills.
     */
    public static int value(Function f,BlockState state){
        return switch(f){
            case MINING->MiningSkill.value(state);
            case DIGGING->soil(state);
            case WOODCUTTING,TILLING,SHEARING->HarvestSkill.value(state);
            case ENGINEERING->0;
        };
    }
    /** Natural soil worth digging experience. Tracked when placed, like quarry stone. */
    public static int soil(BlockState s){
        if(s.hasBlockEntity())return 0;
        return s.is(BlockTags.DIRT)||s.is(BlockTags.SAND)||s.is(Tags.Blocks.GRAVELS)||s.is(Blocks.CLAY)||s.is(Blocks.SOUL_SAND)
            ||s.is(Blocks.SOUL_SOIL)||s.is(Blocks.SNOW_BLOCK)||s.is(Blocks.FARMLAND)||s.is(Blocks.DIRT_PATH)?1:0;
    }

    // ---------------- treatments at work ----------------
    /** A Searing tool's drops come out smelted; a Gathering tool's go straight to the player who broke the block. */
    public static void treatDrops(ItemStack tool,ServerLevel level,Entity breaker,List<ItemEntity> drops){
        if(treatment(tool,OmniTreatment.Treatment.SEARING)>0)
            for(var e:drops){var out=smelted(level,e.getItem());if(!out.isEmpty())e.setItem(out);}
        if(breaker instanceof ServerPlayer p&&!(p instanceof FakePlayer)&&!p.isSpectator()){
            BeltContent.gather(p,tool,drops);
            if(treatment(tool,OmniTreatment.Treatment.GATHERING)==0)return;
            drops.removeIf(e->{
                var left=e.getItem().copy();p.getInventory().add(left);
                if(left.isEmpty())return true;
                e.setItem(left);return false;
            });
        }
    }
    /** {@code in} as a furnace would make it, or empty when it does not smelt. */
    public static ItemStack smelted(Level level,ItemStack in){
        if(in.isEmpty())return ItemStack.EMPTY;
        return level.getRecipeManager().getRecipeFor(RecipeType.SMELTING,new SingleRecipeInput(in),level).map(r->{
            var out=r.value().getResultItem(level.registryAccess());
            return out.isEmpty()?ItemStack.EMPTY:out.copyWithCount(Math.min(out.getMaxStackSize(),out.getCount()*in.getCount()));
        }).orElse(ItemStack.EMPTY);
    }

    // ---------------- golems ----------------
    /**
     * One use of a golem's tool for {@code f}: Unbreaking and the tool's own wear rules apply, an Omni-Tool gains
     * experience (never a player's skill) and stops at its last point instead of breaking. Returns the tool afterwards;
     * empty when an ordinary tool broke.
     */
    public static ItemStack golemUse(ItemStack t,ServerLevel level,Function f,int amount){
        return golemUse(t,level,f,amount,true);
    }
    /** Reserve wear when an Artisan pays a batch; experience is credited to this same tool after delivery. */
    static ItemStack golemWear(ItemStack t,ServerLevel level,Function f,int amount){
        return golemUse(t,level,f,amount,false);
    }
    static ItemStack golemCombatWear(ItemStack tool,ServerLevel level){
        var out=tool.copy();
        identify(out);
        int wear=EnchantmentHelper.processDurabilityChange(level,out,1);
        out.setDamageValue(Math.min(out.getMaxDamage()-1,out.getDamageValue()+Math.max(0,wear)));
        return out;
    }
    private static ItemStack golemUse(ItemStack t,ServerLevel level,Function f,int amount,boolean learn){
        if(t.isEmpty()||!t.isDamageableItem()||amount<=0)return t;
        var out=t.copy();
        if(is(out)){
            if(f==null||!can(out,f))return out;
            identify(out);
            int wear=EnchantmentHelper.processDurabilityChange(level,out,shrug(out,amount,level.random,f));
            out.setDamageValue(Math.min(out.getMaxDamage()-1,out.getDamageValue()+Math.max(0,wear)));
            if(learn)grant(out,f,amount,null,level.random);
            return out;
        }
        int wear=EnchantmentHelper.processDurabilityChange(level,out,amount);
        int damage=out.getDamageValue()+Math.max(0,wear);
        if(damage>=out.getMaxDamage())return ItemStack.EMPTY;
        out.setDamageValue(damage);return out;
    }
    /** How much faster a golem works with this tool: by its level in {@code f}, and a quarter more when Keen. */
    public static float golemBonus(ItemStack t,Function f){
        if(!can(t,f))return 0;
        return GOLEM_PER_LEVEL*scaledLevel(level(t,f))+(traits(t).contains(OmniMaterial.Trait.KEEN)?.25f:0)+driveBonus(t);
    }
    private static int shrug(ItemStack s,int amount,RandomSource random,Function f){
        double skip=wearSkip(s,f);if(skip<=0||random==null)return amount;
        int left=0;for(int i=0;i<amount;i++)if(random.nextDouble()>=skip)left++;
        return left;
    }

    // ---------------- as an item ----------------
    @Override public <T extends LivingEntity> int damageItem(ItemStack s,int amount,T entity,Consumer<Item> onBroken){
        amount=shrug(s,amount,entity==null?null:entity.getRandom(),WORKING.get());
        int room=Math.max(0,s.getMaxDamage()-1-s.getDamageValue());amount=Math.min(amount,room);
        if(amount>0&&amount==room&&entity instanceof ServerPlayer p){
            p.displayClientMessage(Component.translatable("message.coppermine.omni_tool.worn",s.getHoverName(),core(s).getDescription()).withStyle(ChatFormatting.RED),true);
            p.level().playSound(null,p.blockPosition(),SoundEvents.ITEM_BREAK,SoundSource.PLAYERS,.8f,.7f);
        }
        return amount;
    }
    @Override public float getDestroySpeed(ItemStack s,BlockState state){return broken(s)?1f:super.getDestroySpeed(s,state);}
    @Override public boolean isCorrectToolForDrops(ItemStack s,BlockState state){return !broken(s)&&super.isCorrectToolForDrops(s,state);}
    @Override public boolean canPerformAction(ItemStack s,ItemAbility a){
        if(broken(s))return false;
        if(a==ItemAbilities.PICKAXE_DIG||a==ItemAbilities.AXE_DIG||a==ItemAbilities.SHOVEL_DIG)return true;
        if(a==ItemAbilities.HOE_DIG)return has(s,Function.TILLING);
        var m=mode(s);
        boolean strip=a==ItemAbilities.AXE_STRIP||a==ItemAbilities.AXE_SCRAPE||a==ItemAbilities.AXE_WAX_OFF;
        boolean douse=a==ItemAbilities.SHOVEL_DOUSE;
        boolean path=a==ItemAbilities.SHOVEL_FLATTEN||douse;
        boolean till=a==ItemAbilities.HOE_TILL&&has(s,Function.TILLING);
        boolean shear=ItemAbilities.DEFAULT_SHEARS_ACTIONS.contains(a)&&has(s,Function.SHEARING);
        // An explicit mode offers only its own action, so Wrench, Mine and Link never strip, path, till or shear (#400).
        // Smart leaves grass and pumpkins as they are: it douses campfires but makes no paths, and shears without carving.
        return switch(m){
            case SMART->douse||till||shear&&a!=ItemAbilities.SHEARS_CARVE;
            case STRIP->strip;
            case PATH->path;
            case TILL->till;
            case SHEAR->shear;
            default->false;
        };
    }
    /** Placement as it stood when the block began to break: skill bookkeeping may clear it before the tool is told. */
    private static final ThreadLocal<long[]> PLACED_AT=new ThreadLocal<>();
    static void breaking(ServerLevel level,BlockPos pos){PLACED_AT.set(new long[]{pos.asLong(),MiningSkill.isPlaced(level,pos)?1:0});}
    private static boolean placed(ServerLevel level,BlockPos pos){
        var at=PLACED_AT.get();
        if(at!=null&&at[0]==pos.asLong()){PLACED_AT.remove();return at[1]==1;}
        return MiningSkill.isPlaced(level,pos);
    }
    @Override public boolean mineBlock(ItemStack s,Level level,BlockState state,BlockPos pos,LivingEntity who){
        if(broken(s))return false;
        var f=functionFor(s,state);
        var prior=WORKING.get();WORKING.set(f);
        boolean used;try{used=super.mineBlock(s,level,state,pos,who);}finally{WORKING.set(prior);}
        if(f!=null&&level instanceof ServerLevel sl){
            int v=value(f,state);boolean natural=!placed(sl,pos);
            if(v>0&&natural)grant(s,f,v,who,sl.random);
        }
        return used;
    }
    @Override public boolean hurtEnemy(ItemStack s,LivingEntity target,LivingEntity attacker){return true;}
    @Override public void postHurtEnemy(ItemStack s,LivingEntity target,LivingEntity attacker){s.hurtAndBreak(2,attacker,EquipmentSlot.MAINHAND);}
    /**
     * Before-block hook: {@code Ctrl} / {@code Shift + Ctrl} forces wrench override on anything, conduits open/toggle
     * their ports, Survey Cord measures without flipping switches, and explicit Wrench turns ahead of menus. Smart turns
     * nothing here: a machine's own right-click (its menu, its item slot) goes first, and {@link #useOn} turns it only
     * when the machine had nothing of its own to do (#400).
     */
    @Override public InteractionResult onItemUseFirst(ItemStack s,UseOnContext ctx){
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var state=level.getBlockState(pos);
        var player=ctx.getPlayer();
        if(OmniWrench.ctrlDown(player)){
            if(broken(s))return warnWorn(s,player);
            return OmniWrench.forceUse(ctx);
        }
        // A companion selected for work takes the next Shift-use on a block as its assignment.
        if(player!=null&&player.isShiftKeyDown()){var assigned=CompanionWork.assign(ctx);if(assigned!=InteractionResult.PASS)return assigned;}
        if(player!=null && player.isShiftKeyDown() && (state.is(SolarThermalContent.REMOTE.get()) || state.getBlock() instanceof RemoteCogBlock))
            return RemotePair.use(ctx);
        // Conduits answer the Omni Tool in every mode: use opens a face's ports, crouch-use switches the casing (hub) or closes the face (arm).
        if(state.getBlock() instanceof CopperlineConduitBlock)return CopperlineConduitBlock.omniUse(ctx);
        var m=mode(s);
        if(m==Mode.SURVEY_CORD)return OmniAttachments.measure(ctx);
        if(m==Mode.SURVEY_COMPASS||broken(s))return InteractionResult.PASS;
        if(m==Mode.LINK)return GolemLink.use(ctx);
        // Explicit Wrench turns before the block's own right-click, so a furnace or a Create machine with a menu turns
        // rather than opens. A Create block needs Engineering; without it the block keeps its right-click and useOn says why.
        if(m==Mode.WRENCH){
            if(state.getBlock() instanceof IWrenchable&&!has(s,Function.ENGINEERING))return InteractionResult.PASS;
            return OmniWrench.forceUse(ctx);
        }
        return InteractionResult.PASS;
    }
    @Override public InteractionResult useOn(UseOnContext ctx){
        var s=ctx.getItemInHand();var player=ctx.getPlayer();
        if(OmniWrench.ctrlDown(player))return InteractionResult.PASS;
        var m=mode(s);
        if(m==Mode.SURVEY_CORD)return OmniAttachments.measure(ctx);
        if(m==Mode.SURVEY_COMPASS||m==Mode.MINE)return InteractionResult.PASS;
        if(m!=Mode.SMART)return explicitUse(ctx,s,m);
        var level=ctx.getLevel();var pos=ctx.getClickedPos();var state=level.getBlockState(pos);
        boolean shift=player!=null&&player.isShiftKeyDown();
        if(broken(s)){
            return wouldActOn(ctx,s,state,shift)?warnWorn(s,player):InteractionResult.PASS;
        }
        // Smart reaches here only once the block's own right-click has passed, or when crouching skips it. A Create machine
        // with nothing of its own to do turns, and crouched it comes apart into the inventory, as a Create wrench would (#400).
        if(state.getBlock() instanceof IWrenchable wrenchable&&OmniWrench.autoWrenchable(state.getBlock(),shift))
            return OmniWrench.wrenchCreate(ctx,state,wrenchable);
        // No axe work: stripping, scraping and wax removal can't be undone and a turn may have been meant, so a log turns
        // with its bark on and copper is left alone. Strip mode does them (#400).
        if(shift){
            if(has(s,Function.TILLING)){
                var hoe=useToolAs(ctx,s,Items.IRON_HOE,Function.TILLING);
                if(hoe.consumesAction())return hoe;
            }else if(probeAbility(ctx,state,Items.IRON_HOE,ItemAbilities.HOE_TILL)){
                if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable("message.coppermine.omni_tool.needs_tilling").withStyle(ChatFormatting.YELLOW),true);
                return InteractionResult.FAIL;
            }
        }else{
            var shovel=useToolAs(ctx,s,Items.IRON_SHOVEL,Function.DIGGING);
            if(shovel.consumesAction())return shovel;
        }
        if(has(s,Function.SHEARING)){
            var shears=useToolAs(ctx,s,Items.SHEARS,Function.SHEARING);
            if(shears.consumesAction())return shears;
        }
        if(!(state.getBlock() instanceof IWrenchable)){
            return OmniWrench.turnBlock(ctx,state);
        }
        return InteractionResult.PASS;
    }
    /**
     * An explicit mode's right-click on a block (#400): only its own function, never another's. Wrench reaches here only
     * when nothing turned, and says so rather than falling back to stripping.
     */
    private InteractionResult explicitUse(UseOnContext ctx,ItemStack s,Mode m){
        var player=ctx.getPlayer();
        if(m==Mode.LINK)return broken(s)?warnWorn(s,player):GolemLink.use(ctx);
        if(broken(s))return warnWorn(s,player);
        var state=ctx.getLevel().getBlockState(ctx.getClickedPos());
        if(m==Mode.WRENCH){
            if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable(
                state.getBlock() instanceof IWrenchable?"message.coppermine.omni_tool.needs_engineering":"message.coppermine.omni_tool.does_not_turn",
                state.getBlock().getName()).withStyle(ChatFormatting.YELLOW),true);
            return InteractionResult.FAIL;
        }
        if(m.function==null||!has(s,m.function))return InteractionResult.PASS;
        var as=switch(m){case STRIP->Items.IRON_AXE;case PATH->Items.IRON_SHOVEL;case TILL->Items.IRON_HOE;default->Items.SHEARS;};
        return useToolAs(ctx,s,as,m.function);
    }
    private static InteractionResult warnWorn(ItemStack s,Player player){
        if(player instanceof ServerPlayer p)p.displayClientMessage(Component.translatable("message.coppermine.omni_tool.worn",s.getHoverName(),core(s).getDescription()).withStyle(ChatFormatting.RED),true);
        return InteractionResult.FAIL;
    }
    private InteractionResult useToolAs(UseOnContext ctx,ItemStack s,Item delegate,Function fn){
        var level=ctx.getLevel();
        boolean natural=level instanceof ServerLevel sl&&!MiningSkill.isPlaced(sl,ctx.getClickedPos());
        var prior=WORKING.get();WORKING.set(fn);
        try{
            var r=delegate.useOn(ctx);
            if(r.consumesAction()&&natural)grant(s,fn,1,ctx.getPlayer(),level.random);
            return r;
        }finally{WORKING.set(prior);}
    }
    private static boolean probeAbility(UseOnContext ctx,BlockState state,Item probeItem,ItemAbility ability){
        var probeCtx=new UseOnContext(ctx.getLevel(),ctx.getPlayer(),ctx.getHand(),new ItemStack(probeItem),
            new BlockHitResult(ctx.getClickLocation(),ctx.getClickedFace(),ctx.getClickedPos(),ctx.isInside()));
        return state.getToolModifiedState(probeCtx,ability,true)!=null;
    }
    private static boolean wouldActOn(UseOnContext ctx,ItemStack s,BlockState state,boolean shift){
        if(state.getBlock() instanceof IWrenchable)return OmniWrench.autoWrenchable(state.getBlock(),shift);
        if(shift?probeAbility(ctx,state,Items.IRON_HOE,ItemAbilities.HOE_TILL)
                :probeAbility(ctx,state,Items.IRON_SHOVEL,ItemAbilities.SHOVEL_DOUSE))return true;
        if(has(s,Function.SHEARING)&&(state.getBlock() instanceof net.minecraft.world.level.block.BeehiveBlock&&state.getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL)==5
            ||probeAbility(ctx,state,Items.SHEARS,ItemAbilities.SHEARS_TRIM)))return true;
        return shift?OmniWrench.turn(state,ctx.getLevel(),ctx.getClickedPos(),true)!=null
            :OmniWrench.plan(ctx,state).outcome()==WrenchTurn.Outcome.TURNED;
    }
    @Override public InteractionResult interactLivingEntity(ItemStack s,Player p,LivingEntity target,InteractionHand hand){
        var m=mode(s);
        if(m!=Mode.SMART&&m!=Mode.SHEAR||OmniWrench.ctrlDown(p)||!can(s,Function.SHEARING))return InteractionResult.PASS;
        var prior=WORKING.get();WORKING.set(Function.SHEARING);
        try(var harvest=p instanceof ServerPlayer server?OmniHarvest.shearing(server,s,target):null){
            var r=Items.SHEARS.interactLivingEntity(s,p,target,hand);
            if(r.consumesAction()&&harvest!=null)harvest.sheared();
            if(r.consumesAction()&&!p.level().isClientSide)grant(p.getItemInHand(hand),Function.SHEARING,2,p,p.getRandom());
            return r;
        }finally{WORKING.set(prior);}
    }
    /** Survey Compass uses air right-click; all other modes leave air clicks free for offhand items. */
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
        var s=p.getItemInHand(hand);
        if(mode(s)==Mode.SURVEY_COMPASS&&!OmniWrench.ctrlDown(p))return OmniAttachments.survey(level,p,s);
        // Golem Link in the air reports the linked worker, as its key does.
        if(mode(s)==Mode.LINK&&!p.isShiftKeyDown()&&!broken(s)){
            if(p instanceof ServerPlayer player)GolemLink.inspect(player,s);
            return InteractionResultHolder.sidedSuccess(s,level.isClientSide);
        }
        return InteractionResultHolder.pass(s);
    }
    public static boolean hasSurveyAttachment(ItemStack tool){
        return is(tool)&&(OmniAttachments.has(tool,OmniAttachments.Type.SURVEY_CORD)
            ||OmniAttachments.has(tool,OmniAttachments.Type.SURVEY_COMPASS));
    }
    public static boolean modeAvailable(ItemStack tool,Mode mode){
        if(!is(tool))return false;
        return switch(mode){
            case SURVEY_CORD->OmniAttachments.has(tool,OmniAttachments.Type.SURVEY_CORD);
            case SURVEY_COMPASS->OmniAttachments.has(tool,OmniAttachments.Type.SURVEY_COMPASS);
            default->mode.function==null||has(tool,mode.function);
        };
    }
    public static Mode nextMode(ItemStack s){
        var modes=Mode.values();int i=mode(s).ordinal();
        for(int n=1;n<=modes.length;n++){var m=modes[(i+n)%modes.length];if(modeAvailable(s,m))return m;}
        return Mode.SMART;
    }
    @Override public void inventoryTick(ItemStack s,Level level,Entity holder,int slot,boolean selected){
        if(level.isClientSide||level.dimension()==FoldGallery.DIMENSION||(level.getGameTime()+slot)%40!=0)return;
        identify(s);refresh(s);
    }
    @Override public void onCraftedBy(ItemStack s,Level level,Player p){identify(s);refresh(s);}
    @Override public int getEnchantmentValue(ItemStack s){return enchantability(s);}
    @Override public boolean isValidRepairItem(ItemStack s,ItemStack material){return material.is(core(s));}
    @Override public boolean shouldCauseReequipAnimation(ItemStack from,ItemStack to,boolean slotChanged){
        return slotChanged||!to.is(this)||!java.util.Objects.equals(id(from),id(to));
    }
    @Override public boolean shouldCauseBlockBreakReset(ItemStack from,ItemStack to){
        return !to.is(this)||!java.util.Objects.equals(id(from),id(to))||mode(from)!=mode(to)||broken(from)!=broken(to);
    }
    @Override public Component getName(ItemStack s){
        var m=OmniMaterial.of(core(s));var material=Component.translatable("material.coppermine."+(m==null?"copper":m.material()));
        int g=grade(s);if(g==0)return Component.translatable(getDescriptionId()+".named",material);
        var name=Component.translatable(getDescriptionId()+".graded",material,g);
        return g>=GRADES.length-1?name.withStyle(ChatFormatting.GOLD):name;
    }
    @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag flag){
        EquipmentGuide.condition(s,lines);
        lines.add(Component.translatable("item.coppermine.omni_tool.mode",Component.translatable("omni.coppermine.mode."+mode(s).getSerializedName())).withStyle(ChatFormatting.GRAY));
        int g=grade(s),total=masteryLevels(s);
        var gradeLine=Component.translatable("item.coppermine.omni_tool.grade",Component.translatable("omni.coppermine.grade."+g)).withStyle(rarity(g).color());
        if(g+1<GRADES.length)gradeLine.append(Component.translatable("item.coppermine.omni_tool.next_grade",GRADES[g+1]-total).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(gradeLine);
        var clip=ConduitClipboard.clip(s);
        if(clip!=null)lines.add(Component.translatable("item.coppermine.omni_tool.conduit_clip",ConduitClipboard.describe(clip),clip.size()).withStyle(ChatFormatting.DARK_AQUA));
    }
    public static void appendFunctionTips(ItemStack s,List<Component> lines){
        var xp=experience(s);
        for(var f:Function.values()){
            MutableComponent name=Component.translatable("omni.coppermine.function."+f.getSerializedName());
            if(!has(s,f)){lines.add(name.append(Component.translatable("item.coppermine.omni_tool.not_added")).withStyle(ChatFormatting.DARK_GRAY));continue;}
            long have=xp.get(f);int l=level(have);
            var line=Component.translatable("item.coppermine.omni_tool.function",name,l);
            if(l>=SEASONED)line.append(Component.translatable(l>=MASTERY_LEVEL?"item.coppermine.omni_tool.mastered":"item.coppermine.omni_tool.seasoned"));
            if(l<MAX_LEVEL)line.append(Component.literal("  "+(have-LEVELS[l])+"/"+(LEVELS[l+1]-LEVELS[l])).withStyle(ChatFormatting.DARK_GRAY));
            lines.add(line.withStyle(l>0?ChatFormatting.GOLD:ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("item.coppermine.omni_tool.repair",core(s).getDescription()).withStyle(ChatFormatting.DARK_GRAY));
    }
    public static void appendWorkshopTips(ItemStack s,List<Component> lines){
        EquipmentGuide.history(s,lines);
        var treated=upgrades(s).treatments();
        var slots=Component.translatable("item.coppermine.omni_tool.capacity",upgrades(s).treated(),capacity(s)).withStyle(ChatFormatting.GRAY);
        for(var t:OmniTreatment.Treatment.values()){
            int l=treated.getOrDefault(t,0);if(l<=0)continue;
            slots.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("treatment.coppermine."+t.getSerializedName()).withStyle(ChatFormatting.AQUA));
            if(t.maxLevel>1)slots.append(Component.literal(" "+l).withStyle(ChatFormatting.AQUA));
        }
        lines.add(slots);
        lines.add(Component.translatable("item.coppermine.omni_tool.linked_collection").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(treatment(s,OmniTreatment.Treatment.GATHERING)>0
                ?"treatment.coppermine.gathering.hint":"item.coppermine.omni_tool.gathering_fit").withStyle(ChatFormatting.GRAY));
        for(var t:traits(s))
            lines.add(Component.translatable("trait.coppermine."+t.getSerializedName()).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("trait.coppermine."+t.getSerializedName()+".hint").withStyle(ChatFormatting.GRAY)));
    }
}
