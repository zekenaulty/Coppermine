package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;

/** Pack-authored, shaped fabrication plans. Only the Project Table queries this recipe type. */
public record IntegrationPlan(ShapedRecipe shape, List<Mastery> requires, ResourceLocation receipt) implements CraftingRecipe {
    public static final int STORED_CONTENTS = 8;
    private static final int HEATER_PARTS = 1 << 19, GENERATOR_PARTS = 1 << 20;
    public IntegrationPlan { requires=List.copyOf(requires); }
    public enum Mastery implements StringRepresentable {
        KILN("kiln",Copperline.KILN,1), PRESS("press",Copperline.PRESS,2), RETURN("return_freight",Copperline.RETURN_FREIGHT,4),
        GEARED("geared_line",HydraulicCommission.GEARED,16), HEAVY("heavy_line",HydraulicCommission.HEAVY,32),
        WASH("fan_wash",FanCommission.WET,64), BLAST("fan_blast",FanCommission.HOT,128),
        MILL("quarry_mill",RefinerCommission.MILL,256), ROLLS("quarry_rolls",RefinerCommission.ROLLS,512),
        SOLAR("solar_array",SolarThermalContent.SOLAR_KINDLED,1024),
        /** The first Gardener Golem taught golemwork: the Mixer, Press and Artisan Golem plans. */
        GOLEMWORK("golemwork","quarry/made_gardener_golem",2048),
        SURVEY("survey",Copperline.SURVEY,0x8000),
        /** Optional Works runs. No plan requires them. Keep the bits, which older saves already hold. */
        CRUSHER_GRIT("crusher_grit","quarry/crusher_grit",1<<16),
        QUARRY_FINES("quarry_fines","quarry/quarry_fines",1<<17),
        /** A two-stage cog train read on a gauge (#268): the Compound Gearbox plans. */
        GEAR_TRAIN("gear_train",GearTrain.LESSON,1<<18);
        final String key, advancement; final int bit;
        Mastery(String key,String advancement,int bit){ this.key=key;this.advancement=advancement;this.bit=bit; }
        public String getSerializedName(){return key;}
        public Component description(){return Component.translatable("integration.coppermine.mastery."+key);}
        public static int earned(ServerPlayer player){
            var data=Copperline.data(player);int before=data.getInt("FabricationKnowledge"),mask=before;
            // Construction can use the knowledge already recorded at assignment. A worksite actor
            // must never read advancement state or unlock a plan on the absent player's behalf.
            if (player instanceof GolemOperator) return before;
            for(var m:values())if(Copperline.has(player,m.advancement))mask|=m.bit;
            // Upgrade existing saves from real fabrication receipts, without repeating their demonstrations.
            for(var holder:player.serverLevel().getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get())){
                var plan=(IntegrationPlan)holder.value();var receipt=player.server.getAdvancements().get(plan.receipt());
                if(receipt!=null&&player.getAdvancements().getOrStartProgress(receipt).isDone())
                    for(var requirement:plan.requires())mask|=requirement.bit;
            }
            if(mask!=before){
                data.putInt("FabricationKnowledge",mask);
                PlanUnlocks.changed(player,before,mask);
            }
            return mask;
        }
        public boolean in(int bits){return (bits&bit)!=0;}
    }
    public int missing(int earned){
        int missing=0; for(var m:requires) if(!m.in(earned))missing|=m.bit; return missing;
    }
    /** The Advanced Refinery plan carries a packed Project Table's (and Integrated Kiln's) stock into the new block. */
    boolean carriesStock(){return RefineryUpgrade.isRefinery(shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY));}
    private boolean carriesCrew(){return shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY).is(ArtisanGolemContent.ITEM.get());}
    private boolean heater() { return shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY).is(PowerContent.HEATER.get().asItem()); }
    private boolean fuelCompression() { return FuelGeneratorStore.tier(shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY)) > 0; }
    public List<Component> assemblyHints() {
        if (fuelCompression()) return List.of(Component.translatable("integration.coppermine.fuel_parts"));
        return heater() ? HeaterAssembly.hints() : List.of();
    }
    public static Component transferProblem(int flags) { return transferProblem(flags, List.of()); }
    public static Component transferProblem(int flags, List<ItemStack> parts) {
        if ((flags & GENERATOR_PARTS)!=0) return Component.translatable("integration.coppermine.fuel_parts");
        if ((flags & HEATER_PARTS)!=0) return HeaterAssembly.inspect(parts).problem();
        if ((flags & ArtisanInheritance.BUSY)!=0) return Component.translatable("integration.coppermine.busy_parts");
        if ((flags & ArtisanInheritance.FLUID)!=0) return Component.translatable("integration.coppermine.incompatible_fluids");
        if ((flags & ArtisanInheritance.IDENTITY)!=0) return Component.translatable("integration.coppermine.conflicting_finishes");
        return (flags & STORED_CONTENTS)!=0 ? Component.translatable("integration.coppermine.empty_parts") : null;
    }
    /** Thermal cell and Solar Hearth plans carry the heat stored in the cells or hearths they compress. */
    boolean carriesCharge(){return isCell(shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY));}
    private static boolean isCell(ItemStack s){
        return s.getItem() instanceof net.minecraft.world.item.BlockItem b&&(b.getBlock() instanceof InsulatedThermalCellBlock||b.getBlock() instanceof SolarHearthBlock);
    }
    /** The Lava Well plan carries the Cobble Crucible's fitted core and records which heat source went in. */
    boolean carriesWell(){return shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY).is(FirstLavaContent.LAVA_WELL_ITEM.get());}
    private static boolean emptyCrucible(ItemStack s){
        if(!s.is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()))return false;
        var data=s.get(FanModuleContent.CARGO.get());
        if(data==null)return true;
        var tag=data.copyTag();
        return java.util.Set.of("Items","Core","DrillProgress").containsAll(tag.getAllKeys())
            &&tag.getList("Items",net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty();
    }
    private static ItemStack wellFrom(ItemStack out,List<ItemStack> items){
        var tag=new net.minecraft.nbt.CompoundTag();
        for(var s:items){
            if(s.is(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get())&&s.has(FanModuleContent.CARGO.get())){
                var drill=s.get(FanModuleContent.CARGO.get()).copyTag();
                var core=drill.getString("Core");
                if(CrucibleCore.fromName(core)!=CrucibleCore.NONE)tag.putString("Core",core);
                if(drill.getInt("DrillProgress")>0)tag.putInt("Drill",drill.getInt("DrillProgress"));
            }
            var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            if(!s.isEmpty()&&LavaWellEntity.HEAT.containsKey(id)&&!id.equals(LavaWellEntity.DEFAULT_HEAT))tag.putString("Heat",id);
        }
        if(!tag.isEmpty())out.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(tag));
        return out;
    }
    private static boolean externalStorage(ItemStack s) {
        var cargo=s.get(DataComponents.CONTAINER);
        return s.has(DataComponents.BLOCK_ENTITY_DATA)||s.has(DataComponents.CONTAINER_LOOT)
            ||cargo!=null&&cargo.nonEmptyItems().iterator().hasNext();
    }
    /** Total charge must fit the actual recipient. Carry the most restrictive explicit heat cap. */
    /** Battery plans carry the FE stored in the batteries they compress. */
    boolean carriesEnergy(){return shape.getResultItem(net.minecraft.core.RegistryAccess.EMPTY).getItem() instanceof net.minecraft.world.item.BlockItem b&&b.getBlock() instanceof PowerBatteryBlock;}
    private static ItemStack mergeEnergy(ItemStack out,List<ItemStack> parts) {
        long remaining=((PowerBatteryBlock)((net.minecraft.world.item.BlockItem)out.getItem()).getBlock()).capacity(),stored=0;
        for(var s:parts){
            if(externalStorage(s))return ItemStack.EMPTY;
            var data=s.get(FanModuleContent.CARGO.get());
            if(data==null)continue;
            var tag=data.copyTag();
            if(!(s.getItem() instanceof net.minecraft.world.item.BlockItem b&&b.getBlock() instanceof PowerBatteryBlock)
                    ||!java.util.Set.of("StoredEnergy").containsAll(tag.getAllKeys()))return ItemStack.EMPTY;
            long energy=tag.getInt("StoredEnergy");
            if(energy<0||energy>remaining)return ItemStack.EMPTY;
            remaining-=energy;stored+=energy;
        }
        if(stored>0){var tag=new net.minecraft.nbt.CompoundTag();tag.putInt("StoredEnergy",(int)stored);out.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(tag));}
        return out;
    }
    private static ItemStack mergeCharge(ItemStack out,List<ItemStack> parts) {
        var block=((net.minecraft.world.item.BlockItem)out.getItem()).getBlock();
        long cells=block instanceof SolarHearthBlock hearth?hearth.cells:((InsulatedThermalCellBlock)block).multiplier;
        long remaining=SolarThermalNetwork.CELL_CAPACITY_JOULES*cells, heat=0;
        var cap=com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING;
        for(var s:parts){
            if(externalStorage(s))return ItemStack.EMPTY;
            var data=s.get(FanModuleContent.CARGO.get());
            if(data==null)continue;
            var tag=data.copyTag();
            if(!isCell(s)||!java.util.Set.of("StoredJoules","Cap").containsAll(tag.getAllKeys()))return ItemStack.EMPTY;
            long joules=tag.getLong("StoredJoules");
            if(joules<0||joules>remaining)return ItemStack.EMPTY;
            remaining-=joules;heat+=joules;
            if(tag.contains("Cap")){
                if(!(block instanceof SolarHearthBlock))return ItemStack.EMPTY;
                var inherited=ThermalReceiver.readCap(tag.getString("Cap"));
                if(inherited.ordinal()<cap.ordinal())cap=inherited;
            }
        }
        var tag=new net.minecraft.nbt.CompoundTag();
        if(heat>0)tag.putLong("StoredJoules",heat);
        if(cap!=com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING)tag.putString("Cap",cap.getSerializedName());
        if(!tag.isEmpty())out.set(FanModuleContent.CARGO.get(),net.minecraft.world.item.component.CustomData.of(tag));
        return out;
    }
    int blockers(int earned,CraftingInput input,HolderLookup.Provider regs){
        if(fuelCompression())return missing(earned)|(FuelGeneratorStore.compress(getResultItem(regs),input.items(),regs).isEmpty()?GENERATOR_PARTS:0);
        if(heater())return missing(earned)|(HeaterAssembly.inspect(input.items()).fits()?0:HEATER_PARTS);
        if (carriesCrew()) return missing(earned) | ArtisanInheritance.combine(getResultItem(regs),input.items(),regs).blocker();
        if(carriesWell()){
            int flags=missing(earned);
            for(var stack:input.items()){
                if(stack.isEmpty())continue;
                if(!externalStorage(stack)&&emptyCrucible(stack))continue;
                var cargo=stack.get(DataComponents.CONTAINER);
                if((cargo!=null&&cargo.nonEmptyItems().iterator().hasNext())||stack.has(DataComponents.BLOCK_ENTITY_DATA)||stack.has(DataComponents.CONTAINER_LOOT)||stack.has(FanModuleContent.CARGO.get()))
                    return flags|STORED_CONTENTS;
            }
            return flags;
        }
        if(carriesEnergy())return missing(earned)|(mergeEnergy(shape.getResultItem(regs).copy(),input.items()).isEmpty()?STORED_CONTENTS:0);
        if(carriesCharge()){
            return missing(earned)|(mergeCharge(shape.getResultItem(regs).copy(),input.items()).isEmpty()?STORED_CONTENTS:0);
        }
        if(carriesStock()){
            int flags=missing(earned);
            if(RefineryUpgrade.fromConstituents(regs,input.items()).isEmpty())flags|=STORED_CONTENTS;
            return flags;
        }
        return blockers(earned,input);
    }
    int blockers(int earned,CraftingInput input){
        int flags=missing(earned);
        for(var stack:input.items()){
            var cargo=stack.get(DataComponents.CONTAINER);
            if((cargo!=null&&cargo.nonEmptyItems().iterator().hasNext())||stack.has(DataComponents.BLOCK_ENTITY_DATA)||stack.has(DataComponents.CONTAINER_LOOT)||stack.has(FanModuleContent.CARGO.get()))
                return flags|STORED_CONTENTS;
        }
        return flags;
    }
    static int missingForLayout(ProjectTableEntity table, Level level, int earned){
        var items=new ArrayList<ItemStack>(9);
        for(int i=0;i<9;i++)items.add(table.isPinned()?table.pattern(i):table.getItem(i));
        var input=CraftingInput.ofPositioned(3,3,items).input();
        if(input.isEmpty())return 0;
        return level.getRecipeManager().getRecipeFor(IntegrationContent.PLANS.get(),input,level)
                .map(r->((IntegrationPlan)r.value()).blockers(earned,input,level.registryAccess())).orElse(0);
    }
    void recordCompletion(ServerPlayer p){
        var fact=p.server.getAdvancements().get(receipt);
        if(fact!=null && p.getAdvancements().award(fact,"witnessed"))Journal.refresh(p);
        creditLesserMills(p);
    }
    /**
     * A stronger water mill counts as the weaker mill it stands in for, so a player who goes straight to the heavy line
     * still clears the quests and shop offers that ask for the earlier machine. Ordered strongest first: one pass is transitive.
     */
    static final List<java.util.Map.Entry<String,String>> COUNTS_AS=List.of(
        java.util.Map.entry("hydraulics/industrial_heavy_mill","hydraulics/advanced_heavy_mill"),
        java.util.Map.entry("hydraulics/industrial_compact_mill","hydraulics/advanced_compact_mill"),
        java.util.Map.entry("hydraulics/advanced_heavy_mill","hydraulics/heavy_mill"),
        java.util.Map.entry("hydraulics/advanced_compact_mill","hydraulics/compact_mill"),
        java.util.Map.entry("hydraulics/heavy_mill","hydraulics/compact_mill"));
    /** Also run at login, so saves that skipped a tier before this rule catch up. */
    static void creditLesserMills(ServerPlayer p){
        for(var e:COUNTS_AS)if(Copperline.has(p,e.getKey())&&!Copperline.has(p,e.getValue()))Copperline.record(p,e.getValue());
    }
    @Override public boolean matches(CraftingInput input, Level l){return shape.matches(input,l);}
    @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider regs){
        var out=shape.assemble(input,regs);
        if(fuelCompression())return FuelGeneratorStore.compress(out,input.items(),regs);
        if(heater())return HeaterAssembly.inspect(input.items()).assemble(out);
        if(carriesCrew())return ArtisanInheritance.combine(out,input.items(),regs).output();
        if(carriesStock())return RefineryUpgrade.fromConstituents(regs,input.items())
            .map(shared->RefineryUpgrade.withSharedTable(out,shared)).orElse(ItemStack.EMPTY);
        if(carriesEnergy())return mergeEnergy(out,input.items());
        if(carriesCharge())return mergeCharge(out,input.items());
        if(blockers(Integer.MAX_VALUE,input,regs)!=0)return ItemStack.EMPTY;
        return carriesWell()?wellFrom(out,input.items()):out;
    }
    @Override public boolean canCraftInDimensions(int w,int h){return shape.canCraftInDimensions(w,h);}
    @Override public ItemStack getResultItem(HolderLookup.Provider regs){return shape.getResultItem(regs);}
    @Override public NonNullList<Ingredient> getIngredients(){return shape.getIngredients();}
    @Override public CraftingBookCategory category(){return CraftingBookCategory.MISC;}
    @Override public boolean isSpecial(){return true;} // This is a Project Table plan, outside vanilla's crafting book.
    @Override public RecipeType<?> getType(){return IntegrationContent.PLANS.get();}
    @Override public RecipeSerializer<?> getSerializer(){return IntegrationContent.PLAN_SERIALIZER.get();}
    static final class Serializer implements RecipeSerializer<IntegrationPlan>{
        private static final MapCodec<IntegrationPlan> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
                ShapedRecipe.Serializer.CODEC.codec().fieldOf("assembly").forGetter(IntegrationPlan::shape),
                StringRepresentable.fromEnum(Mastery::values).listOf(1,Mastery.values().length).fieldOf("requires").forGetter(IntegrationPlan::requires),
                ResourceLocation.CODEC.fieldOf("receipt").forGetter(IntegrationPlan::receipt)
        ).apply(i,IntegrationPlan::new));
        private static final StreamCodec<ByteBuf,Mastery> MASTERY=ByteBufCodecs.idMapper(i->Mastery.values()[i],Mastery::ordinal);
        private static final StreamCodec<RegistryFriendlyByteBuf,IntegrationPlan> NET=StreamCodec.composite(
                ShapedRecipe.Serializer.STREAM_CODEC,IntegrationPlan::shape,MASTERY.apply(ByteBufCodecs.list(Mastery.values().length)),IntegrationPlan::requires,
                ResourceLocation.STREAM_CODEC,IntegrationPlan::receipt,IntegrationPlan::new);
        @Override public MapCodec<IntegrationPlan> codec(){return CODEC;}
        @Override public StreamCodec<RegistryFriendlyByteBuf,IntegrationPlan> streamCodec(){return NET;}
    }
}
