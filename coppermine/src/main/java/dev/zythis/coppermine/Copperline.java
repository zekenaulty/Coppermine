package dev.zythis.coppermine;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@Mod("coppermine")
public class Copperline {
    static final String COMMAND = "coppermine";
    static final String HOME="home", FIELD="field", OWNER="CopperlineOwner";
    static final String KILN="field/kiln", ORIGIN="field/origin", SURVEY="field/survey", AGE="field/age_two",
        PRESS="resonance/pressed", TUNED="resonance/tuned", DELIVERY="resonance/delivery",
        RETURN_FREIGHT="resonance/return_freight";
    static final String ASSAY_DELIVERED="assay/sample_delivered", QUARRY_POSTAGE="assay/quarry_postage";
    static final String INTERWORLD_FREIGHT="resonance/interworld_freight";
    static final String QUARRY_MANIFEST="quarryPostageManifest";
    private static final CompoundTag QUARRY_STAMP=new CompoundTag();
    static { QUARRY_STAMP.putBoolean("coppermine:quarry_redstone",true); }
    static final ResourceLocation ZINC_SAMPLE=id("washed_zinc_grain");

    public Copperline(net.neoforged.bus.api.IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, CopperlineConfig.SPEC);
        ProjectTableContent.register(modBus);
        AdvancedWorksContent.register(modBus);
        ProcessGolemContent.register(modBus);
        ArtisanGolemContent.register(modBus);
        GardenContent.register(modBus);
        WildsContent.register(modBus);
        StartContent.register(modBus);
        HubContent.register(modBus);
        ProvingGround.register(modBus);
        SurveyContent.register(modBus);
        DungeonContent.register(modBus);
        FieldKitContent.register(modBus);
        ExpeditionContent.register(modBus);
        LineFitter.register(modBus);
        VillageJobs.register(modBus);
        BlastGrate.register(modBus);
        VillageCommissions.register();
        IntegrationContent.register(modBus);
        AssayContent.register(modBus);
        MetallurgyContent.register(modBus);
        ResourceCompression.register(modBus);
        CompressedFuel.register(modBus);
        IndustrialProfile.register(modBus);
        QuestBundles.register();
        if (net.neoforged.fml.ModList.get().isLoaded("ftbquests")) QuestClaims.register(modBus);
        IndustrialParts.register(modBus);
        ToolmakingContent.register(modBus);
        OmniAttachments.register(modBus);
        OmniMaintenance.register(modBus);
        PlaytestEquipment.register();
        GridCraftingContent.register(modBus);
        CoordinatorContent.register(modBus);
        MillGearing.register(modBus);
        WaterMillContent.register(modBus);
        ChopperContent.register(modBus);
        EquipmentContent.register(modBus);
        FlintlockContent.register(modBus);
        BeltContent.register(modBus);
        GalleryView.register(modBus);
        MobileGolemContent.register(modBus);
        CompanionContent.register(modBus);
        FanModuleContent.register(modBus);
        RefinerContent.register(modBus);
        FoldstoneContent.register(modBus);
        FirstLavaContent.register(modBus);
        SolarThermalContent.register(modBus);
        FoundryContent.register(modBus);
        CompactReactorContent.register(modBus);
        BuildersWandContent.register(modBus);
        ConduitContent.register(modBus);
        PowerContent.register(modBus);
        LightingContent.register(modBus);
        VillageBoardContent.register(modBus);
        GolemContent.register(modBus);
        PrecisionContent.register(modBus);
        ShiftTransmissionContent.register(modBus);
        CompoundGearboxContent.register(modBus);
        TieredStorageContent.register(modBus);
        MiningSkill.register(modBus);
        WorkshopCursor.register(modBus);
        HarvestSkill.register(modBus);
        BuilderSkill.register(modBus);
        MarksmanshipSkill.register(modBus);
        SkillTrees.register(modBus);
        PassiveSkillEffects.register(modBus);
        GeneralSkills.register(modBus);
        CombatSkills.register(modBus);
        dev.zythis.coppermine.worldedit.WorldEdit.register(modBus);
        dev.zythis.coppermine.palette.Palettes.register(modBus);
        // The hammer has already converted the base stone. Gather and smelt the bonuses with it.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CobbleforgeEntity::harvest);
        // Skills inspect the original samples before the equipped belt collects the processed drops.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ToolmakingContent::treatedDrops);
        NeoForge.EVENT_BUS.addListener(HandSifting::guardOffhandPlacement);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Copperline::rightClick);
        NeoForge.EVENT_BUS.addListener(Copperline::tick);
        NeoForge.EVENT_BUS.addListener(Copperline::login);
        NeoForge.EVENT_BUS.addListener(Copperline::assayEntry);
        NeoForge.EVENT_BUS.addListener(Copperline::commands);
    }

    static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("coppermine",path); }
    private static void assayEntry(AdvancementProgressEvent e) {
        var fact=e.getAdvancement().id();
        if(e.getProgressType()==AdvancementProgressEvent.ProgressType.GRANT&&e.getAdvancementProgress().isDone()
                &&fact.getNamespace().equals("coppermine")&&e.getEntity() instanceof ServerPlayer learner)
            IntegrationPlan.Mastery.earned(learner);
        // Hidden advancements have no display and therefore don't emit AdvancementEarnEvent in 1.21.1.
        // The inventory and furnace triggers still emit progress after each granted criterion.
        if (e.getProgressType()==AdvancementProgressEvent.ProgressType.GRANT && e.getAdvancementProgress().isDone()
                && fact.getNamespace().equals("coppermine") && fact.getPath().startsWith("assay/")
                && !fact.getPath().equals(ASSAY_DELIVERED) && !fact.getPath().equals(QUARRY_POSTAGE)
                && e.getEntity() instanceof ServerPlayer p) Journal.refresh(p);
    }
    static CompoundTag child(CompoundTag root,String key) {
        if (!root.contains(key,10)) root.put(key,new CompoundTag());
        return root.getCompound(key);
    }
    static CompoundTag data(ServerPlayer p) {
        return child(child(p.getPersistentData(),Player.PERSISTED_NBT_TAG),"CoppermineCopperline");
    }
    static boolean has(ServerPlayer p,String path) {
        AdvancementHolder a=p.server.getAdvancements().get(id(path));
        return a!=null && p.getAdvancements().getOrStartProgress(a).isDone();
    }
    static void record(ServerPlayer p,String path) {
        var a=p.server.getAdvancements().get(id(path));
        if (a==null) throw new IllegalStateException("Missing Coppermine advancement "+path);
        if (p.getAdvancements().award(a,"witnessed")) Journal.refresh(p);
    }
    static void age(ServerPlayer p) {
        if (!has(p,AGE) && has(p,KILN) && has(p,SURVEY)) {
            record(p,AGE);
            say(p,"Age II · Resonance. The ledger has changed. A turning press can now commission the line.");
            ring(p.serverLevel(),p.blockPosition(),1.35f);
        }
    }
    static void say(ServerPlayer p,String text) {
        p.sendSystemMessage(Component.literal("Coppermine  ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(text).withStyle(ChatFormatting.WHITE)));
    }
    static void ring(ServerLevel level,BlockPos pos,float pitch) {
        level.playSound(null,pos,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,0.8f,pitch);
        level.sendParticles(ParticleTypes.WAX_ON,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,12,.35,.45,.35,0);
    }
    static String coords(BlockPos b) {return b.getX()+", "+b.getY()+", "+b.getZ();}
    static BlockPos site(CompoundTag d,String key) {return BlockPos.of(d.getLong(key));}
    /**
     * The dimension a station was signed in. Folios from before this was recorded were signed in the Overworld.
     */
    static net.minecraft.resources.ResourceKey<Level> siteDimension(CompoundTag d,String key) {
        String id=d.getString(key+"Dim");
        var rl=id.isEmpty()?null:net.minecraft.resources.ResourceLocation.tryParse(id);
        return rl==null?Level.OVERWORLD:net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,rl);
    }
    /** The player is in the world where their {@code key} station was signed. */
    static boolean inSiteWorld(ServerPlayer p,CompoundTag d,String key) {
        return d.contains(key)&&siteDimension(d,key).equals(p.serverLevel().dimension());
    }
    /** {@code at}, in the player's world, is their {@code key} station. */
    static boolean isSite(ServerPlayer p,CompoundTag d,String key,BlockPos at) {
        return inSiteWorld(p,d,key)&&site(d,key).equals(at);
    }
    /** A world's name for the folio. */
    static String worldName(net.minecraft.resources.ResourceKey<Level> dim) {
        if (dim.equals(Level.OVERWORLD)) return "Overworld";
        if (dim.equals(Level.NETHER)) return "Nether";
        if (dim.equals(Level.END)) return "End";
        var home=HubContent.Home.of(dim);
        if (home!=null) return switch(home){case SKY->"Sky Islands";case STONE->"Stone Block";case OCEAN->"Ocean World";case WILDS->"Wilds";};
        if (dim.equals(DungeonContent.WORLD)) return "The Underworks";
        return dim.location().toString();
    }
    static boolean canUse(ServerPlayer p,BlockPos at,InteractionHand hand) {
        if (!p.serverLevel().mayInteract(p,at) || p.isSpectator()) return false;
        var api=FTBChunksAPI.api();
        return !api.isManagerLoaded() || !api.getManager().shouldPreventInteraction(p,hand,at,Protection.INTERACT_BLOCK,null);
    }
    static String label(CompoundTag d,String k) {
        String value=d.getString(k+"Label");
        return !value.isBlank()?value:d.contains(k,4)?coords(site(d,k)):k;
    }
    static String shortText(String value,int max) {
        value=value.strip().replaceAll("[\\p{Cntrl}§]", "");
        return value.codePointCount(0,value.length())<=max?value:value.substring(0,value.offsetByCodePoints(0,max));
    }
    static int nameStation(ServerPlayer p,String k,String value) {
        var d=data(p);value=shortText(value,32);
        if(value.isBlank() || !inSiteWorld(p,d,k)
                || !p.blockPosition().closerThan(site(d,k),8) || signed(p,k)==null
                || !canUse(p,site(d,k),InteractionHand.MAIN_HAND)) {
            say(p,"Stand beside your signed "+k+" address and choose a name up to 32 characters.");return 0;
        }
        d.putString(k+"Label",value);Journal.refresh(p);say(p,"Entered "+value+" in your route book.");return 1;
    }
    static boolean rod(Level l,BlockPos at) {
        var s=l.getBlockState(at.above());
        return s.is(Blocks.LIGHTNING_ROD) && s.getValue(LightningRodBlock.FACING)==Direction.UP;
    }
    /** What inspects the line: a copper ingot, or an Omni-Tool that still works (it is kept, like the ingot). */
    static boolean inspector(ItemStack s) {return s.is(Items.COPPER_INGOT)||OmniTool.usable(s);}
    /** What reads a trial's marks on a depot, millstone or crushing wheel: paper, or an Omni-Tool. */
    static boolean reader(ItemStack s) {return s.is(Items.PAPER)||OmniTool.usable(s);}
    static boolean foil(ItemStack s) {return BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals("create:copper_sheet");}
    static boolean relevant(Level l,BlockPos at,ItemStack s) {
        // A fitted survey instrument owns its selected action, including crouching on a workshop. So does the explicit Wrench:
        // crouched it takes a machine apart rather than inspecting it (#400); Smart still inspects.
        if(OmniTool.is(s)&&(OmniTool.mode(s)==OmniTool.Mode.SURVEY_CORD||OmniTool.mode(s)==OmniTool.Mode.SURVEY_COMPASS
            ||OmniTool.mode(s)==OmniTool.Mode.WRENCH))return false;
        var block=l.getBlockState(at);
        // The Omni-Tool is also a wrench: it inspects only a station or kiln proper, so other barrels and furnaces still turn.
        boolean omni=OmniTool.usable(s);
        // Only a registered workshop changes the Omni-Tool's normal Create action.
        return (s.is(Items.BOOK) && MillUpgrade.machine(block))
            || (omni && MillUpgrade.machine(block) && l instanceof ServerLevel server && !MillUpgrade.registered(server, at).isEmpty())
            || (s.is(IntegrationContent.TRANSIT_NODE.get())&&StationEndpoint.isBlock(block))
            || (inspector(s) && (HydraulicCommission.target(block)
            || block.is(Blocks.FURNACE) && (!omni || l instanceof ServerLevel sl && kilnShape(sl,at) || l.isClientSide && l.getBlockState(at.below()).is(Blocks.HOPPER))
            || StationEndpoint.isBlock(block) && (!omni || block.is(IntegrationContent.STATION.get()) || StationEndpoint.isWorkshop(block) || rod(l,at))
            || BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString().equals("create:depot")))
            || (reader(s) && (block.is(com.simibubi.create.AllBlocks.DEPOT.get())||RefinerCommission.target(block)))
            || (StationEndpoint.isBlock(block) && (foil(s)||s.is(Items.REDSTONE)
                || (s.is(Items.PAPER)||DungeonContent.isHearthstone(s)) && (!block.is(Blocks.BARREL)||rod(l,at))))
            || (s.is(IntegrationContent.STATION_ITEM.get()) && block.is(Blocks.BARREL) && rod(l,at));
    }
    static void rightClick(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand()!=InteractionHand.MAIN_HAND || e.getUseBlock()==TriState.FALSE || e.getUseItem()==TriState.FALSE) return;
        if (!e.getEntity().isShiftKeyDown()) {
            if (e.getEntity() instanceof ServerPlayer p) MillRecovery.use(p, e.getPos());
            return;
        }
        if ((OmniTool.is(e.getItemStack()) && OmniWrench.ctrlDown(e.getEntity()))
                || !relevant(e.getLevel(),e.getPos(),e.getItemStack())) return;
        // A selected companion owns the next Omni-Tool assignment. Do not register the table as a station first.
        if (e.getEntity() instanceof ServerPlayer selecting && OmniTool.is(e.getItemStack())
                && CompanionWork.selected(selecting) != null) return;
        if (e.getEntity() instanceof ServerPlayer p) inspect(p,e.getPos(),e.getHand());
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        e.setCanceled(true);
    }
    // Only reached from an actual block-use event; GameTests call this same authoritative operation.
    static void inspect(ServerPlayer p,BlockPos at,InteractionHand hand) {
        ServerLevel l=p.serverLevel();
        if (!l.hasChunkAt(at) || !canUse(p,at,hand)) {say(p,"You cannot work on that block here.");return;}
        ItemStack s=p.getItemInHand(hand);
        if (MillUpgrade.tool(s) && !MillRecovery.use(p, at)) return;
        if (MillUpgrade.machine(l.getBlockState(at)) && (s.is(Items.BOOK)
                || MillUpgrade.tool(s) && !MillUpgrade.registered(l, at).isEmpty())) {
            // A mill inspection still reads both lessons, including for a visitor who cannot upgrade.
            if (MillUpgrade.tool(s) && l.getBlockEntity(at) instanceof com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity mill)
                readMillstone(p, at, mill);
            if (MillUpgrade.tool(s)) BuildingSession.machine(p, at);
            else MillUpgrade.open(p, at);
            return;
        }
        if(s.is(IntegrationContent.TRANSIT_NODE.get())){StationEndpoint.fitTransit(p,at,s);return;}
        var be=l.getBlockEntity(at);
        if (be instanceof com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity mill && inspector(s) && reader(s)) {
            readMillstone(p,at,mill);
            if (MillUpgrade.tool(s)) {
                var hint = MillUpgrade.raisedMillHint(p, at, null);
                if (!hint.isEmpty()) say(p, hint);
            }
            return;
        }
        if (inspector(s) && HydraulicCommission.target(l.getBlockState(at))) {HydraulicCommission.inspect(p,at);return;}
        if (be instanceof FurnaceBlockEntity && inspector(s)) {armKiln(p,at);return;}
        if (reader(s) && RefinerCommission.target(l.getBlockState(at))) {RefinerCommission.read(p,be);return;}
        // The Omni-Tool does both depot jobs: under a press it checks the press, anywhere else it reads the fan marks.
        boolean underPress=l.getBlockEntity(at.above(2)) instanceof MechanicalPressBlockEntity;
        if (be instanceof DepotBlockEntity depot && (s.is(Items.PAPER)||OmniTool.usable(s)&&!underPress)) {FanCommission.read(p,depot);return;}
        if (be instanceof DepotBlockEntity depot && inspector(s)) {press(p,at,depot);return;}
        var barrel=StationEndpoint.storage(l,at);
        if (barrel==null) return;
        if (s.is(IntegrationContent.STATION_ITEM.get())) {StationEndpoint.install(p,at,s);return;}
        if (!StationEndpoint.canOperate(p,barrel)) {say(p,"Choose storage you can open, with its inventory established.");return;}
        if (!StationEndpoint.usableFootprint(p,at,hand)) {say(p,"Use a workshop, Freight Station or a barrel with an upright lightning rod. You need access to the entire address.");return;}
        if (inspector(s)) register(p,at,barrel);
        else if (foil(s)) tune(p,at,s);
        else if (s.is(Items.REDSTONE)) dispatch(p,at,s);
        else if (s.is(Items.PAPER)) PassengerService.board(p,at,s);
        else if (DungeonContent.isHearthstone(s)) PassengerService.boardWithInventoryFare(p,at);
    }
    /**
     * The Omni-Tool is both inspector and reader, and a millstone answers to both: the water-mill field work and the
     * quarry's gravel measure. Sign every reading the stone supports; with none, explain the ones still owed.
     */
    static void readMillstone(ServerPlayer p,BlockPos at,com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity mill) {
        boolean quarry=RefinerCommission.marked(mill), water=HydraulicCommission.hasSample(mill)&&HydraulicCommission.compactPower(mill);
        if (quarry) RefinerCommission.read(p,mill);
        if (water) HydraulicCommission.inspect(p,at);
        if (quarry||water) return;
        boolean owesWater=!has(p,HydraulicCommission.FIELD_WORK), owesQuarry=!has(p,RefinerCommission.MILL);
        if (owesWater) HydraulicCommission.inspect(p,at);
        if (owesQuarry||!owesWater) RefinerCommission.read(p,mill);
    }
    static boolean kilnShape(ServerLevel l,BlockPos at) {
        return l.getBlockEntity(at) instanceof FurnaceBlockEntity
            && l.getBlockEntity(at.below()) instanceof HopperBlockEntity
            && l.getBlockState(at.below()).getValue(HopperBlock.FACING)==Direction.DOWN
            && l.getBlockEntity(at.below(2)) instanceof ChestBlockEntity
            && l.getBlockState(at.below(2)).is(Blocks.CHEST)
            && l.getBlockState(at.below(2)).getValue(ChestBlock.TYPE)==ChestType.SINGLE;
    }
    static int smeltCount(ServerLevel l,FurnaceBlockEntity f) {
        return f.saveWithoutMetadata(l.registryAccess()).getCompound("RecipesUsed").getInt("minecraft:stone");
    }
    static void armKiln(ServerPlayer p,BlockPos at) {
        if (has(p,KILN)) {say(p,"Your folio already records a working kiln.");return;}
        var l=p.serverLevel(); var d=data(p);
        if (!kilnShape(l,at)) {say(p,"Build straight down: regular furnace, downward-facing hopper, single chest. Inspect the furnace.");return;}
        if (!canUse(p,at.below(),InteractionHand.MAIN_HAND) || !canUse(p,at.below(2),InteractionHand.MAIN_HAND)) {
            say(p,"You need access to all three parts of the kiln.");return;
        }
        var f=(FurnaceBlockEntity)l.getBlockEntity(at);
        var h=(HopperBlockEntity)l.getBlockEntity(at.below());
        var chest=(ChestBlockEntity)l.getBlockEntity(at.below(2));
        if (!f.getItem(0).is(Items.COBBLESTONE)||f.getItem(0).getCount()<4||!f.getItem(2).isEmpty()||!h.isEmpty()||!chest.isEmpty()) {
            say(p,"Load at least four cobblestone. Start with the furnace output, hopper and chest empty. Fuel may be added after inspection.");return;
        }
        var witness=child(d,"batch");
        witness.putLong("pos",at.asLong());witness.putString("Dim",l.dimension().location().toString());witness.putInt("before",smeltCount(l,f));
        var meter=h.getPersistentData();
        String existing=meter.getString("CopperlineBatch");
        boolean same=!existing.isEmpty() && existing.equals(f.getPersistentData().getString("CopperlineBatch")) && existing.equals(chest.getPersistentData().getString("CopperlineBatch"));
        String mark=same?existing:java.util.UUID.randomUUID().toString();
        if (!same) {meter.putInt("CopperlinePulled",0);meter.putInt("CopperlineDelivered",0);}
        int base=meter.getInt("CopperlineDelivered");
        witness.putInt("deliveredBefore",base);meter.putInt("CopperlineTarget",base+4);
        meter.putBoolean("CopperlineWatching",true);((KilnMeter)h).copperline$startMeter();
        witness.putString("seal",mark);
        for (var be:java.util.List.of(f,h,chest)) {be.getPersistentData().putString("CopperlineBatch",mark);be.setChanged();}
        say(p,"Batch witnessed. Add fuel, keep the kiln ticking and leave the output alone. Four smelts and four collected stone will seal the page.");
    }
    static void tick(PlayerTickEvent.Post e) {
        if (e.getEntity() instanceof ServerPlayer p && p.tickCount%20==0 && data(p).contains("batch")) tickKiln(p);
    }
    static void tickKiln(ServerPlayer p) {
        var d=data(p);if (!d.contains("batch"))return;
        var w=d.getCompound("batch"); var pos=BlockPos.of(w.getLong("pos"));
        var l=p.server.getLevel(siteDimension(w,""));
        if (l==null || !l.hasChunkAt(pos)) return;
        if (!kilnShape(l,pos)) {d.remove("batch");say(p,"The kiln changed. Re-arm it with a fresh batch.");return;}
        var f=(FurnaceBlockEntity)l.getBlockEntity(pos);
        var h=(HopperBlockEntity)l.getBlockEntity(pos.below());
        var c=(ChestBlockEntity)l.getBlockEntity(pos.below(2));
        String mark=w.getString("seal");
        if (java.util.List.of(f,h,c).stream().anyMatch(be->!mark.equals(be.getPersistentData().getString("CopperlineBatch")))) {
            d.remove("batch");say(p,"The witnessed assembly was replaced. Start another batch.");return;
        }
        int n=c.countItem(Items.STONE);
        if (n>=4 && smeltCount(l,f)-w.getInt("before")>=4 && h.getPersistentData().getInt("CopperlineDelivered")-w.getInt("deliveredBefore")>=4) {
            d.remove("batch");record(p,KILN);age(p);say(p,"Four stone, delivered. Claim your workshop parts in Fieldwork.");ring(l,pos,.8f);
        }
    }
    static boolean owns(net.minecraft.world.level.block.entity.BlockEntity b,ServerPlayer p) {
        var t=b.getPersistentData();return t.hasUUID(OWNER) && p.getUUID().equals(t.getUUID(OWNER));
    }
    static void register(ServerPlayer p,BlockPos at,BaseContainerBlockEntity storage) {
        var level=p.serverLevel();var b=level.getBlockEntity(at);if(b==null)return;
        var d=data(p);
        for (var k:java.util.List.of(HOME,FIELD)) if(isSite(p,d,k,at)&&owns(b,p)){
            say(p,Journal.stationStatus(p,k));return;
        }
        if (b.getPersistentData().hasUUID(OWNER)&&!owns(b,p)) {say(p,"Another surveyor has signed this station.");return;}
        String k=!d.contains(HOME)?HOME:!d.contains(FIELD)?FIELD:null;
        if(k==null){say(p,"Both ends are signed. To relocate one, stand at it and use /coppermine release home or node.");return;}
        if ((b instanceof AdvancedRefineryEntity||storage instanceof ProjectTableEntity&&FIELD.equals(k))&&!StationEndpoint.fitted(level,at)) {
            say(p,"Fit a Transit Node before signing this machine as a freight address.");return;
        }
        String other=k.equals(HOME)?FIELD:HOME;
        if (d.contains(other)) {
            if (!inSiteWorld(p,d,other)) {
                var peer=p.server.getLevel(siteDimension(d,other));var remote=site(d,other);
                if(peer==null||signed(p,other)==null||!StationEndpoint.fitted(peer,remote)||!StationEndpoint.fitted(level,at)){
                    say(p,"For a cross-world line, fit Transit Nodes at both addresses and keep the other station loaded.");return;
                }
            }else{
                var o=site(d,other);long dx=(long)o.getX()-at.getX(), dz=(long)o.getZ()-at.getZ();
                if(dx*dx+dz*dz<96L*96){say(p,"Too close to the other station. The line needs 96 horizontal blocks.");return;}
            }
        }
        d.putLong(k,at.asLong()); d.putString(k+"Dim",p.serverLevel().dimension().location().toString()); d.putString(k+"Biome",p.serverLevel().getBiome(at).unwrapKey().map(v->v.location().getPath().replace('_',' ')).orElse("unmapped land"));
        if(storage.hasCustomName())d.putString(k+"Label",shortText(storage.getCustomName().getString(),32));
        b.getPersistentData().putUUID(OWNER,p.getUUID());b.setChanged();
        record(p,k.equals(HOME)?ORIGIN:SURVEY);age(p);Journal.refresh(p);
        say(p,"Signed the "+k+" ledger at "+coords(at)+". "+Journal.status(p));ring(p.serverLevel(),at,1f);
    }
    static void press(ServerPlayer p,BlockPos pos,DepotBlockEntity depot) {
        if (!has(p,AGE)) {say(p,"You can prototype this press now. The line's commission needs both Fieldwork observations.");return;}
        var press=p.serverLevel().getBlockEntity(pos.above(2));
        if (!(press instanceof MechanicalPressBlockEntity m) || m.getKineticSpeed()==0 || !foil(depot.getHeldItem())) {
            say(p,"Inspect the depot while a press two blocks above it is turning and a copper sheet rests on the depot. A water wheel keeps turning while you inspect.");return;
        }
        record(p,PRESS);say(p,"Press commissioned. Take the copper sheet to your home station. Use it to commission your two signed stations.");ring(p.serverLevel(),pos,1.2f);
    }
    static BaseContainerBlockEntity signed(ServerPlayer p,String k) {
        var d=data(p);if(!d.contains(k,4))return null;
        var pos=site(d,k);var l=p.server.getLevel(siteDimension(d,k));
        if(l==null||!StationEndpoint.usableFootprint(p,l,pos,InteractionHand.MAIN_HAND))return null;
        var be=l.getBlockEntity(pos);
        if(be==null||!owns(be,p))return null;
        var storage=StationEndpoint.storage(l,pos);
        if((be instanceof AdvancedRefineryEntity||FIELD.equals(k)&&storage instanceof ProjectTableEntity)
                &&!StationEndpoint.fitted(l,pos))return null;
        return storage;
    }
    static boolean freightLinked(ServerLevel source,BlockPos from,ServerLevel target,BlockPos to){
        return source==target||StationEndpoint.fitted(source,from)&&StationEndpoint.fitted(target,to);
    }
    static void tune(ServerPlayer p,BlockPos pos,ItemStack foil) {
        var d=data(p);
        if (!has(p,AGE)||!has(p,PRESS)) {say(p,"The foil stays cold. Commission a powered press in Age II first.");return;}
        if (!isSite(p,d,HOME,pos)||signed(p,HOME)==null||!d.contains(FIELD)) {say(p,"Commission the line at your own signed home address, with a signed node.");return;}
        if (d.getBoolean("attuned")) {say(p,"Already tuned. Open Resonance to claim 'The first two fares' if you still need your starter redstone. Crouch-use dust on a station to send cargo.");return;}
        var destination=p.server.getLevel(siteDimension(d,FIELD));
        var field=signed(p,FIELD);
        if (destination==null||field==null||!StationEndpoint.canOperate(p,field)
                ||!freightLinked(p.serverLevel(),pos,destination,site(d,FIELD))) {
            say(p,"Load and verify the signed far station. Your sheet stayed here.");return;
        }
        if (!p.getAbilities().instabuild) foil.shrink(1);
        d.putBoolean("attuned",true); record(p,TUNED);Journal.refresh(p);
        ring(p.serverLevel(),pos,1.25f);
        say(p,"The Copperline is open from "+label(d,HOME)+" to "+label(d,FIELD)+". Claim 'The first two fares' in Resonance. Load either station, then crouch-use redstone dust to send cargo.");
    }
    private static boolean quarryPostage(ItemStack dust) {
        if (!dust.is(Items.REDSTONE)) return false;
        var stamp=dust.get(DataComponents.CUSTOM_DATA);
        return stamp!=null && stamp.matchedBy(QUARRY_STAMP);
    }
    static void dispatch(ServerPlayer p,BlockPos at,ItemStack dust) {
        var d=data(p);if (!d.getBoolean("attuned")||!has(p,AGE)||!has(p,TUNED)) {say(p,"The line is silent. Tune it at home before sending cargo.");return;}
        String k=isSite(p,d,HOME,at)?HOME:isSite(p,d,FIELD,at)?FIELD:null;
        if(k==null){say(p,"This station is not an endpoint of your line.");return;}
        String other=k.equals(HOME)?FIELD:HOME;var a=signed(p,k);var b=signed(p,other);
        var destination=p.server.getLevel(siteDimension(d,other));
        if(a==null||b==null||destination==null||!freightLinked(p.serverLevel(),at,destination,b.getBlockPos())){
            say(p,"No answer. Check that both addresses are loaded and fitted with Transit Nodes for cross-world freight. Cargo and dust stayed here.");return;
        }
        if(!StationEndpoint.canOperate(p,a)||!StationEndpoint.canOperate(p,b)){say(p,"Both addresses need to grant you access.");return;}
        int slot=a instanceof ProjectTableEntity?ProjectTableEntity.GRID:0;
        ItemStack cargo=ItemStack.EMPTY;
        for(;slot<a.getContainerSize();slot++){
            cargo=StationEndpoint.take(a,slot,true);
            if(!cargo.isEmpty())break;
        }
        if(cargo.isEmpty()){say(p,"The dispatch address has no available cargo in storage.");return;}
        int amount=cargo.getCount();
        if(!StationEndpoint.receive(b,cargo,true)){say(p,"The receiver has no room for the whole batch. No dust was spent.");return;}
        String label=shortText(cargo.getHoverName().getString(),42);
        boolean first=d.getInt("trips")==0&&!d.contains("firstCargo");
        String firstKind=first?freightKind(cargo):"";
        boolean assayShipment=amount>=2 && ZINC_SAMPLE.equals(BuiltInRegistries.ITEM.getKey(cargo.getItem()));
        // A final dust in hand becomes empty on payment. Inspect its stamp now and sign only after delivery.
        boolean quarryPaid=FIELD.equals(k) && !p.getAbilities().instabuild && quarryPostage(dust);
        // Both implementations plan against their own native storage on the server thread before committing.
        StationEndpoint.receive(b,cargo,false);StationEndpoint.take(a,slot,false);
        a.setChanged();b.setChanged();if(!p.getAbilities().instabuild)dust.shrink(1);
        if(first) {
            d.putString("firstCargo",amount+" × "+label);d.putString("firstFrom",label(d,k));d.putString("firstTo",label(d,other));
            d.putLong("firstDestination",b.getBlockPos().asLong());d.putString("firstDirection",k);d.putString("firstCargoKind",firstKind);
        }
        boolean returned=isReturnLeg(d,k,other,at,b.getBlockPos());
        d.putString("cargo",amount+" × "+label);d.putString("arrival",label(d,other));d.putInt("trips",d.getInt("trips")+1);
        record(p,DELIVERY);
        if(destination!=p.serverLevel())record(p,INTERWORLD_FREIGHT);
        if (quarryPaid && !has(p,QUARRY_POSTAGE)) {
            if (!d.contains(QUARRY_MANIFEST)) d.putString(QUARRY_MANIFEST,
                    label(d,HOME)+" received "+amount+" × "+label+" from "+label(d,FIELD)+".");
            record(p,QUARRY_POSTAGE);
            say(p,"Ada signed for the quarry’s first self-paid shipment home. The cargo is in the home station.");
        }
        if(assayShipment && !has(p,ASSAY_DELIVERED)) {
            record(p,ASSAY_DELIVERED);
            say(p,"The receiving clerk signed for the washed zinc sample. The grains are yours to collect at the far station.");
        }
        if(returned&&!has(p,RETURN_FREIGHT)){
            record(p,RETURN_FREIGHT);
            say(p,"Return freight received. Your passenger stamp is ready for same-world travel.");
        }
        Journal.refresh(p);ring(p.serverLevel(),at,.85f);ring(destination,b.getBlockPos(),1.4f);
        say(p,"Received at "+label(d,other)+" · "+amount+" × "+label+".");
    }
    static String freightKind(ItemStack cargo) {
        if(cargo.is(Items.TORCH)||cargo.is(Items.SOUL_TORCH)||cargo.is(Items.LANTERN)||cargo.is(Items.SOUL_LANTERN))return "light";
        if(cargo.has(net.minecraft.core.component.DataComponents.FOOD))return "provisions";
        if(cargo.is(net.minecraft.tags.ItemTags.PLANKS)||cargo.is(Items.STONE)||cargo.is(Items.COBBLESTONE)||cargo.is(Items.GLASS)||cargo.is(Items.BRICKS))return "building";
        return "other";
    }
    // Called only after a whole batch moved. Stable endpoint roles survive station renames.
    static boolean isReturnLeg(CompoundTag d,String from,String to,BlockPos source,BlockPos destination) {
        String first=d.getString("firstDirection");
        if(!first.isEmpty())return !first.equals(from);
        // Older folios saved a physical first destination, not an endpoint role. Never infer from display names.
        if(d.contains("firstDestination",4)){
            long pos=d.getLong("firstDestination");
            if(pos==source.asLong()||pos==destination.asLong()){
                first=pos==source.asLong()?to:from;
                d.putString("firstDirection",first);
                return !first.equals(from);
            }
        }
        // Older, relocated routes need two actually observed directions to earn their return stamp.
        if(!d.contains("observedFreightDirection"))d.putString("observedFreightDirection",from);
        return !from.equals(d.getString("observedFreightDirection"));
    }
    static int release(ServerPlayer p,String k) {
        var d=data(p);if(!d.contains(k)) {say(p,"No "+k+" entry to release.");return 0;}
        var pos=site(d,k);
        if(!inSiteWorld(p,d,k) || !p.blockPosition().closerThan(pos,8)){say(p,"Stand within eight blocks of the recorded site to release it, even if its barrel was broken.");return 0;}
        if(!Postmark.loaded(p.serverLevel(),pos)||!canUse(p,pos,InteractionHand.MAIN_HAND)){say(p,"You need access to release this station.");return 0;}
        var b=Postmark.loaded(p.serverLevel(),pos)?p.serverLevel().getBlockEntity(pos):null;
        if(b!=null && owns(b,p)) {b.getPersistentData().remove(OWNER);b.setChanged();}
        d.remove(k);d.remove(k+"Dim");d.remove(k+"Biome");d.remove(k+"Label");d.putBoolean("attuned",false);Journal.refresh(p);say(p,"Station released. History is kept, and a new pair will need tuning.");return Command.SINGLE_SUCCESS;
    }
    static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if(e.getEntity() instanceof ServerPlayer p){IntegrationPlan.creditLesserMills(p);GearTrain.creditEarlierMakers(p);PlanUnlocks.baseline(p);IndustrialProfile.welcome(p);if(!data(p).getBoolean("issued")){Journal.issue(p);say(p,"Ada Pike left a ledger in your pack. Read it, then open your inventory's quest book to begin Fieldwork.");}else Journal.refresh(p);}
    }

    static void commands(RegisterCommandsEvent e) {
        var root=Commands.literal(COMMAND);
        root.then(IndustrialProfile.command());
        root.executes(c->{var p=c.getSource().getPlayerOrException();say(p,Journal.status(p));return 1;});
        root.then(Commands.literal("status").executes(c->{var p=c.getSource().getPlayerOrException();say(p,Journal.status(p));return 1;}));
        root.then(Commands.literal("journal").executes(c->{Journal.issue(c.getSource().getPlayerOrException());return 1;}));
        var name=Commands.literal("name");
        var release=Commands.literal("release");
        for(String role:java.util.List.of(HOME,"node",FIELD)){
            String key=role.equals(HOME)?HOME:FIELD;
            name.then(Commands.literal(role).then(Commands.argument("label",StringArgumentType.greedyString())
                .executes(c->nameStation(c.getSource().getPlayerOrException(),key,StringArgumentType.getString(c,"label")))));
            release.then(Commands.literal(role).executes(c->release(c.getSource().getPlayerOrException(),key)));
        }
        root.then(name);
        root.then(Commands.literal("waypoint")
            .executes(c->PassengerService.waypoints(c.getSource().getPlayerOrException()))
            .then(Commands.argument("destination",StringArgumentType.greedyString())
                .executes(c->PassengerService.waypoint(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"destination")))));
        e.getDispatcher().register(root.then(release));
    }
}
