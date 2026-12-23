package dev.zythis.coppermine.compat;

import com.mojang.logging.LogUtils;
import dev.zythis.coppermine.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.slf4j.Logger;

/**
 * Where Copperline's machines meet JEI: which of our machines work which Create (and vanilla) recipe pages, and pages
 * for the ways of getting things that are not recipes at all: field works done by hand, Ada's supply shelf, garden
 * pots, and equipment investments and treatments.
 *
 * <p>Create names its JEI pages after the machine, not the recipe type: compacting is {@code create:packing}, cutting
 * is {@code create:sawing}, splashing is {@code create:fan_washing}. A catalyst for a page JEI does not know is silently
 * dropped, so every page named here is checked once JEI is running and a missing one is logged.
 */
@JeiPlugin
public final class CopperlineJEI implements IModPlugin {
    private static final Logger LOG=LogUtils.getLogger();
    public static final RecipeType<Note> FIELD_WORKS=RecipeType.create("coppermine","field_works",Note.class);
    public static final RecipeType<Note> SUPPLY_SHELF=RecipeType.create("coppermine","supply_shelf",Note.class);
    public static final RecipeType<Note> GARDEN=RecipeType.create("coppermine","garden_pot",Note.class);
    public static final RecipeType<Note> OMNI=RecipeType.create("coppermine","omni_tool",Note.class);
    /** Create pages we register catalysts for; checked against JEI's own list at runtime. */
    private static final Map<String,RecipeType<?>> CREATE=new LinkedHashMap<>();
    private static RecipeType<?> create(String page){
        return CREATE.computeIfAbsent(page,p->RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create",p)));
    }

    /**
     * One page entry: inputs and catalysts on the left, outputs on the right, then a few lines of explanation. Each
     * slot is a list so a tag (any burnable log, any soil) cycles.
     */
    public record Note(List<List<ItemStack>> inputs,List<ItemStack> catalysts,List<List<ItemStack>> outputs,java.util.function.Supplier<List<Component>> text){
        public Note(List<List<ItemStack>> inputs,List<ItemStack> catalysts,List<List<ItemStack>> outputs,List<Component> lines){
            this(inputs,catalysts,outputs,()->lines);
        }
        public List<Component> lines(){return text.get();}
    }

    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","copperline");}

    @Override public void registerCategories(IRecipeCategoryRegistration r){
        var gui=r.getJeiHelpers().getGuiHelper();
        r.addRecipeCategories(
            new NoteCategory(gui,FIELD_WORKS,"jei.coppermine.field_works",new ItemStack(FirstLavaContent.CRUCIBLE_ITEM.get()),4),
            new NoteCategory(gui,SUPPLY_SHELF,"jei.coppermine.supply_shelf",new ItemStack(Items.EXPERIENCE_BOTTLE),8),
            new NoteCategory(gui,GARDEN,"jei.coppermine.garden_pot",new ItemStack(GardenContent.CROP_POT_ITEM.get()),3),
            new NoteCategory(gui,OMNI,"jei.coppermine.omni_tool",new ItemStack(ToolmakingContent.OMNI_TOOL.get()),13));
    }

    @Override public void registerRecipes(IRecipeRegistration r){
        r.addRecipes(FIELD_WORKS,fieldWorks());
        r.addRecipes(SUPPLY_SHELF,shelf());
        r.addRecipes(GARDEN,garden());
        r.addRecipes(OMNI,omni());
        r.addRecipes(RecipeTypes.CRAFTING,repairs());
        for(var gate:List.of(HubContent.SKY_GATE,HubContent.STONE_GATE,HubContent.OCEAN_GATE,HubContent.WILDS_GATE,HubContent.HUB_GATE))
            r.addItemStackInfo(new ItemStack(gate.get()),Component.translatable("guide.coppermine.gate."+gate.getId().getPath()),Component.translatable("jei.coppermine.gates"));
        r.addItemStackInfo(new ItemStack(DungeonContent.GATE_ITEM.get()),Component.literal("The Underworks. Empty-hand the gate to found or visit your team's FTB-claimed hold. The return gate remembers where you entered."));
        r.addItemStackInfo(new ItemStack(HubContent.WILDS_GATE.get()),Component.translatable("jei.coppermine.wilds_home_gate"));
        r.addItemStackInfo(new ItemStack(dev.zythis.coppermine.LightingContent.SWITCH_ITEM.get()),
            Component.translatable("block.coppermine.channel_switch.hint"),Component.translatable("jei.coppermine.channel_switch"));
        r.addItemStackInfo(new ItemStack(dev.zythis.coppermine.LightingContent.BUTTON_ITEM.get()),
            Component.translatable("block.coppermine.channel_button.hint"),Component.translatable("jei.coppermine.channel_button"));
        r.addItemStackInfo(new ItemStack(dev.zythis.coppermine.SolarThermalContent.COVER_TOOL.get()),
            Component.translatable("item.coppermine.cover_tool.hint"),Component.translatable("jei.coppermine.cover_tool"));
        r.addItemStackInfo(new ItemStack(dev.zythis.coppermine.BuildersWandContent.WAND.get()),
            Component.translatable("item.coppermine.builders_wand.hint"),Component.translatable("jei.coppermine.builders_wand"));
        r.addItemStackInfo(new ItemStack(DungeonContent.HEARTHSTONE.get()),Component.translatable("item.coppermine.hearthstone.hint"),
            Component.translatable("item.coppermine.hearthstone.passage"));
        r.addItemStackInfo(new ItemStack(IntegrationContent.TRANSIT_NODE.get()),Component.translatable("tooltip.coppermine.transit_node.controls"),
            Component.translatable("tooltip.coppermine.transit_node.ports"));
        r.addItemStackInfo(new ItemStack(WildsContent.GATE.get()),Component.translatable("jei.coppermine.wild_gate"));
        r.addItemStackInfo(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),Component.translatable("jei.coppermine.refinery.in_place"));
        // #399: an unfiltered press picks the largest recipe the basin can finish, so tell players how to load for seals.
        r.addItemStackInfo(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("coppermine:ceramic_seal"))),
                Component.translatable("item.coppermine.ceramic_seal.loading"));
        // #399: Create still compacts nine diamonds in an unfiltered basin, so the pellet's page says to filter for Diamond.
        r.addItemStackInfo(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("coppermine:fired_carbon_pellet"))),
                Component.translatable("item.coppermine.assay.fired_carbon_pellet"),Component.translatable("item.coppermine.assay.diamond_filter"));
        // #392: what each tier holds, how the metals line up, and what a kit refuses.
        var storage=new java.util.ArrayList<ItemStack>();var kits=new java.util.ArrayList<ItemStack>();
        for(var tier:dev.zythis.coppermine.StorageTier.UPGRADES){
            storage.add(new ItemStack(dev.zythis.coppermine.TieredStorageContent.chest(tier)));
            storage.add(new ItemStack(dev.zythis.coppermine.TieredStorageContent.barrel(tier)));
            kits.add(new ItemStack(dev.zythis.coppermine.TieredStorageContent.kit(tier)));
        }
        r.addItemStackInfo(storage,Component.translatable("jei.coppermine.tiered_storage"),Component.translatable("jei.coppermine.tiered_storage.screen"));
        r.addItemStackInfo(kits,Component.translatable("jei.coppermine.storage_upgrade"));
        for(var gearbox:CompoundGearboxContent.TIERS)
            r.addItemStackInfo(new ItemStack(gearbox.get()),
                Component.translatable("jei.coppermine.compound_gearbox"),
                Component.translatable("jei.coppermine.compound_gearbox.crafting"),
                Component.translatable("jei.coppermine.compound_gearbox.limits"));
    }

    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        // Only machines that take any recipe of a page are listed on it. The Quarry Refinery, Milling Column and
        // Advanced Refinery run their own stone and fines lines through Create's recipes, not every recipe there.
        Item rolls=RefinerContent.ROLL_CRUSHER.get().asItem(),refinery=AdvancedWorksContent.REFINERY_ITEM.get(),
            washer=FanModuleContent.WASHING_CHAMBER.get().asItem(),kiln=IntegrationContent.KILN_ITEM.get(),
            mixer=ProcessGolemContent.MIXER_ITEM.get(),press=ProcessGolemContent.PRESS_ITEM.get(),artisan=ArtisanGolemContent.ITEM.get(),
            grid=GridCraftingContent.MODULE.get();
        catalyst(r,"crushing",rolls);
        catalyst(r,"milling",rolls);
        catalyst(r,"fan_washing",washer);
        catalyst(r,"mixing",mixer,artisan);
        catalyst(r,"pressing",press,artisan);
        catalyst(r,"packing",press,artisan);
        catalyst(r,"sawing",artisan);
        catalyst(r,"item_application",artisan);
        catalyst(r,"deploying",artisan);
        catalyst(r,"sequenced_assembly",GolemContent.ASSEMBLY_GOLEM_ITEM.get(),artisan);
        catalyst(r,"mechanical_crafting",grid,refinery,mixer);
        // The kiln (and the refinery's kiln bay) cooks furnace and blast-furnace recipes alike.
        r.addRecipeCatalysts(RecipeTypes.SMELTING,kiln,refinery);
        r.addRecipeCatalysts(RecipeTypes.BLASTING,kiln,refinery);
        r.addRecipeCatalysts(RecipeTypes.CRAFTING,refinery,mixer,artisan);
        r.addRecipeCatalysts(FIELD_WORKS,FirstLavaContent.CRUCIBLE_ITEM.get(),FirstLavaContent.LAVA_WELL_ITEM.get());
        for(var mesh:RefineryMesh.values())if(mesh!=RefineryMesh.NONE)r.addRecipeCatalysts(FIELD_WORKS,mesh.sample().getItem());
        r.addRecipeCatalysts(GARDEN,GardenContent.CROP_POT_ITEM.get(),GardenContent.TREE_POT_ITEM.get(),GardenContent.GARDENER_ITEM.get());
        r.addRecipeCatalysts(OMNI,ProjectTableContent.ITEM.get(),AdvancedWorksContent.REFINERY_ITEM.get(),ToolmakingContent.MODULE.get());
    }
    private static void catalyst(IRecipeCatalystRegistration r,String page,Item... machines){r.addRecipeCatalysts(create(page),machines);}

    @Override public void onRuntimeAvailable(IJeiRuntime runtime){
        var known=runtime.getRecipeManager();
        for(var page:CREATE.values())if(known.getRecipeType(page.getUid()).isEmpty())
            LOG.warn("Coppermine: JEI has no page {}; machines registered for it are not shown there",page.getUid());
    }

    // ---------------- pages ----------------
    private static List<ItemStack> one(Item item,int count){return List.of(new ItemStack(item,count));}
    private static List<ItemStack> tag(net.minecraft.tags.TagKey<Item> tag,int count){
        var out=new ArrayList<ItemStack>();
        for(var h:BuiltInRegistries.ITEM.getTagOrEmpty(tag))out.add(new ItemStack(h.value(),count));
        return out;
    }
    private static net.minecraft.network.chat.MutableComponent line(String key,Object... args){return Component.translatable(key,args);}

    static List<Note> fieldWorks(){
        return List.of(
            new Note(List.of(one(Items.COBBLESTONE,8),tag(ItemTags.LOGS_THAT_BURN,4),one(FirstLavaContent.STARTER.get(),1),one(Items.BUCKET,1)),
                List.of(new ItemStack(FirstLavaContent.CRUCIBLE_ITEM.get())),List.of(one(Items.LAVA_BUCKET,1)),
                List.of(line("jei.coppermine.field_works.crucible"),line("jei.coppermine.field_works.crucible.time"))),
            new Note(List.of(one(Items.COBBLESTONE,4)),List.of(new ItemStack(RefinerContent.FIBER_MESH.get())),
                List.of(one(Items.ANDESITE,1),one(Items.IRON_NUGGET,1)),
                List.of(line("jei.coppermine.field_works.sifting"),line("jei.coppermine.field_works.sifting.how"))),
            new Note(List.of(),List.of(new ItemStack(FirstLavaContent.LAVA_WELL_ITEM.get())),List.of(one(Items.LAVA_BUCKET,1)),
                List.of(line("jei.coppermine.field_works.lava_well"),
                    line("jei.coppermine.field_works.lava_well.rate",secs(dev.zythis.coppermine.CrucibleCore.NONE,"coppermine:solar_hearth",64),
                        secs(dev.zythis.coppermine.CrucibleCore.NONE,"coppermine:master_solar_hearth",256),secs(dev.zythis.coppermine.CrucibleCore.NETHER,"coppermine:master_solar_hearth",256)),
                    line("jei.coppermine.field_works.lava_well.heat"))));
    }
    private static String secs(dev.zythis.coppermine.CrucibleCore core,String heat,int rpm){
        return String.format(java.util.Locale.ROOT,"%.1f",dev.zythis.coppermine.LavaWellEntity.ticksPerBucket(core,heat,rpm)/20);
    }

    static List<Component> shelfLines(MiningShop.Listing l,IndustrialProfile profile){
        var lines=new ArrayList<Component>();
        lines.add(Component.literal(l.shelf()+" · "+profile.id()));
        if(l.cost()==0)lines.add(Component.literal(l.requirement()));
        else{
            lines.add(Component.literal(l.cost()+" XP"));
            lines.add(l.requirement()==null?line("jei.coppermine.supply_shelf.open"):line("jei.coppermine.supply_shelf.locked",l.requirement()));
            lines.add(line("jei.coppermine.supply_shelf.how"));
        }
        return List.copyOf(lines);
    }

    public static List<Note> shelf(){
        int count=MiningShop.listingCount();
        var out=new ArrayList<Note>(count);
        for(int i=0;i<count;i++){
            int index=i;
            var stack=MiningShop.listing(index,IndustrialProfile.NORMAL).stack();
            out.add(new Note(List.of(),List.of(),List.of(List.of(stack)),()->{
                var profile=IndustrialProfile.client();
                return shelfLines(MiningShop.listing(index,profile),profile);
            }));
        }
        return out;
    }

    static List<Note> garden(){
        var out=new ArrayList<Note>();
        for(var item:BuiltInRegistries.ITEM){
            var plant=new ItemStack(item);
            boolean tree=GardenPotEntity.treePlant(plant);
            if(!tree&&!GardenPotEntity.cropPlant(plant))continue;
            var needs=GardenPotEntity.needs(plant);
            var soils=new ArrayList<ItemStack>();
            for(var soil:needs.soils())soils.addAll(tag(soil.tag,1));
            var inputs=new ArrayList<List<ItemStack>>(List.of(List.of(plant),soils));
            if(needs.water()!=GardenPotEntity.Water.NONE)inputs.add(one(Items.WATER_BUCKET,1));
            var lines=new ArrayList<Component>();
            int dry=GardenPotEntity.ripenTicks(tree,1,false),wet=GardenPotEntity.ripenTicks(tree,2,false);
            lines.add(switch(needs.water()){
                case HELPS->line("jei.coppermine.garden_pot.helps",seconds(dry),seconds(wet));
                case REQUIRED->line("jei.coppermine.garden_pot.required",seconds(dry));
                case NONE->line("jei.coppermine.garden_pot.dry",seconds(dry));
            });
            lines.add(line("jei.coppermine.garden_pot.fed",seconds(GardenPotEntity.ripenTicks(tree,needs.water()==GardenPotEntity.Water.HELPS?2:1,true))));
            lines.add(line(tree?"jei.coppermine.garden_pot.tree":"jei.coppermine.garden_pot.crop"));
            out.add(new Note(inputs,List.of(new ItemStack(tree?GardenContent.TREE_POT_ITEM.get():GardenContent.CROP_POT_ITEM.get())),List.of(),lines));
        }
        return out;
    }
    static String seconds(int ticks){return String.format(Locale.ROOT,"%d s",(ticks+19)/20);}

    static List<Note> omni(){
        var out=new ArrayList<Note>();
        var samples=List.of(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),new ItemStack(EquipmentContent.CHEST.get()),
                new ItemStack(FlintlockContent.PISTOL.get()));
        for(var item:BuiltInRegistries.ITEM){
            var input=new ItemStack(item);
            // Compressed tiers pay through their family's ordinary block; listing all nine of each would bury the notes.
            if(ResourceCompression.tier(input)>0)continue;
            var payment=Metalwork.payment(input);
            var treatment=OmniTreatment.of(input);
            if(payment==null&&treatment==null)continue;
            for(var sample:samples){
                boolean pistol=PistolProgression.is(sample);
                if(treatment!=null&&!OmniTool.is(sample)&&!(pistol&&PistolProgression.pistolTreatment(treatment.treatment())))continue;
                var station=new ArrayList<ItemStack>();
                station.add(new ItemStack(ProjectTableContent.ITEM.get()));
                if(ToolmakingMenu.requiresModule(sample,input,true))station.add(new ItemStack(ToolmakingContent.MODULE.get()));
                var lines=new ArrayList<Component>();
                if(payment!=null){
                    var m=OmniMaterial.of(payment.item());
                    lines.add(line("material.coppermine."+m.material()));
                    lines.addAll(EquipmentGuide.material(input,sample));
                    lines.add(Component.literal(EquipmentGuide.source(m)));
                }else lines.addAll(EquipmentGuide.treatment(input,pistol));
                var outputs=sample.getItem() instanceof EquipmentContent.Armor
                    ?List.of(new ItemStack(EquipmentContent.HELMET.get()),sample,new ItemStack(EquipmentContent.LEGS.get()),new ItemStack(EquipmentContent.BOOTS.get()))
                    :List.of(sample);
                out.add(new Note(List.of(List.of(input.copyWithCount(treatment==null?1:treatment.count()))),station,List.of(outputs),lines));
            }
        }
        return out;
    }

    /**
     * The repair recipe is a special crafting recipe JEI cannot draw, so show one example per core material: a worn
     * tool on that core and one unit of it.
     */
    static List<RecipeHolder<CraftingRecipe>> repairs(){
        var out=new ArrayList<RecipeHolder<CraftingRecipe>>();
        for(var item:BuiltInRegistries.ITEM){
            var m=OmniMaterial.of(item);
            if(m==null||m.core().isEmpty())continue;
            var worn=new ItemStack(ToolmakingContent.OMNI_TOOL.get());
            worn.set(ToolmakingContent.OMNI_CORE.get(),item);
            OmniTool.refresh(worn);
            worn.setDamageValue(worn.getMaxDamage()/2);
            var mended=worn.copy();
            mended.setDamageValue(Math.max(0,worn.getDamageValue()-OmniTool.repairPer(worn)));
            var id=ResourceLocation.fromNamespaceAndPath("coppermine","jei/omni_repair/"+BuiltInRegistries.ITEM.getKey(item).getPath());
            out.add(new RecipeHolder<>(id,new ShapelessRecipe("",CraftingBookCategory.EQUIPMENT,mended,
                NonNullList.of(Ingredient.EMPTY,Ingredient.of(worn),Ingredient.of(item)))));
        }
        return out;
    }

    // ---------------- drawing ----------------
    static final class NoteCategory implements IRecipeCategory<Note>{
        static final int WIDTH=170,SLOTS_Y=4,TEXT_Y=28,LINE=10;
        final RecipeType<Note> type;final Component title;final IDrawable icon,arrow;final int lines;
        NoteCategory(IGuiHelper gui,RecipeType<Note> type,String title,ItemStack icon,int lines){
            this.type=type;this.title=Component.translatable(title);this.icon=gui.createDrawableItemStack(icon);this.arrow=gui.getRecipeArrow();this.lines=lines;
        }
        public RecipeType<Note> getRecipeType(){return type;}
        public Component getTitle(){return title;}
        public IDrawable getIcon(){return icon;}
        public int getWidth(){return WIDTH;}
        public int getHeight(){return TEXT_Y+lines*LINE+2;}
        public void setRecipe(IRecipeLayoutBuilder layout,Note note,IFocusGroup focus){
            int x=4;
            for(var in:note.inputs()){layout.addSlot(RecipeIngredientRole.INPUT,x,SLOTS_Y).addItemStacks(in).setStandardSlotBackground();x+=19;}
            for(var c:note.catalysts()){layout.addSlot(RecipeIngredientRole.CATALYST,x,SLOTS_Y).addItemStack(c).setStandardSlotBackground();x+=19;}
            int ox=WIDTH-4-19*note.outputs().size()+1;
            for(var o:note.outputs()){layout.addSlot(RecipeIngredientRole.OUTPUT,ox,SLOTS_Y).addItemStacks(o).setStandardSlotBackground();ox+=19;}
        }
        public void draw(Note note,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var font=Minecraft.getInstance().font;
            if(!note.outputs().isEmpty()&&!(note.inputs().isEmpty()&&note.catalysts().isEmpty()))
                arrow.draw(g,WIDTH-4-19*note.outputs().size()-28,SLOTS_Y+1);
            int y=TEXT_Y,end=TEXT_Y+lines*LINE;
            for(var text:note.lines())for(var row:font.split(text,WIDTH-6)){
                if(y+font.lineHeight>end+1)return;
                g.drawString(font,row,3,y,0xff3b3932,false);y+=LINE;
            }
        }
    }
}
