package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class SurveyStructure extends Structure {
    private static final MapCodec<SurveyStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        settingsCodec(i), Codec.intRange(0,100).fieldOf("village_percent").forGetter(s->s.villages),
        Codec.intRange(0,100).fieldOf("dungeon_percent").forGetter(s->s.dungeons),
        Codec.intRange(0,100).fieldOf("large_percent").forGetter(s->s.large),
        SurveyTerrainProfile.CODEC.listOf(1,16).fieldOf("terrain_profiles").forGetter(s->s.profiles)
    ).apply(i,SurveyStructure::new));

    private static final DeferredRegister<StructureType<?>> TYPES=DeferredRegister.create(Registries.STRUCTURE_TYPE,"coppermine");
    private static final DeferredRegister<StructurePieceType> PIECES=DeferredRegister.create(Registries.STRUCTURE_PIECE,"coppermine");
    private static final java.util.function.Supplier<StructureType<SurveyStructure>> TYPE=TYPES.register("survey_site",()->()->CODEC);
    static final java.util.function.Supplier<StructurePieceType> TERRAIN=PIECES.register("survey_terrain_v1",()->(ctx,tag)->new SurveyTerrainPiece(tag));
    static final java.util.function.Supplier<StructurePieceType> FOUNDATIONS=PIECES.register("survey_foundations_v1",()->(ctx,tag)->new SurveyFoundationPiece(tag));
    static final java.util.function.Supplier<StructurePieceType> SEAMS=PIECES.register("survey_seams_v1",()->(ctx,tag)->new SurveySeamPiece(tag));
    static void register(IEventBus bus){TYPES.register(bus);PIECES.register(bus);}

    private final int villages,dungeons,large;
    private final java.util.List<SurveyTerrainProfile> profiles;
    private SurveyStructure(StructureSettings settings,int villages,int dungeons,int large,java.util.List<SurveyTerrainProfile> profiles){
        super(settings);this.villages=villages;this.dungeons=dungeons;this.large=large;this.profiles=java.util.List.copyOf(profiles);
        if(villages+dungeons>100)throw new IllegalArgumentException("Village and dungeon percentages must sum to at most 100.");
    }

    ExplorationSites.Site describe(WorldStarts.Kind environment,long worldSeed,ChunkPos pos){
        int x=pos.getMiddleBlockX(), z=pos.getMiddleBlockZ();
        if (ExplorationSites.reserved(x,z)) return null;
        long seed = net.minecraft.util.Mth.getSeed(x,environment.ordinal()+1,z)^worldSeed;
        var random=RandomSource.create(seed);
        int roll=random.nextInt(100);
        var type=roll<villages?ExplorationSites.Type.VILLAGE:roll<villages+dungeons?ExplorationSites.Type.DUNGEON:ExplorationSites.Type.LANDFORM;
        int sizeRoll=random.nextInt(100);
        int size=sizeRoll<large?2:sizeRoll<55?0:1;
        int y=switch(environment){
            case SKY->70+random.nextInt(28);case OCEAN->66;case STONE->50+random.nextInt(22);
            case WILDS->throw new IllegalArgumentException("The Wilds use native Overworld structures.");
        };
        return new ExplorationSites.Site(type,new BlockPos(x,y,z),size,seed,environment,profiles.get(Math.floorMod(seed,profiles.size())));
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext context){
        var environment=ExplorationSites.terrainEnvironment(context.chunkGenerator(),context.seed());
        if(environment==null) return Optional.empty();
        var site=describe(environment,context.seed(),context.chunkPos());
        if(site==null)return Optional.empty();
        var set=context.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(ExplorationSites.SET);
        if(set!=null && set.placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement grid
                && !VillageSpacing.allowsSurvey(this,site,context.seed(),context.chunkPos(),grid,CopperlineConfig.villageGapChunks()))return Optional.empty();
        return Optional.of(new GenerationStub(site.center(), builder->compose(context.structureTemplateManager(),context.registryAccess(),builder,site)));
    }

    // Select only among new landform starts. Do not reroll existing survey types or move village bearings.
    static String discovery(ExplorationSites.Site site) {
        if(site.type()!=ExplorationSites.Type.LANDFORM || site.size()==2
                || (site.environment()!=WorldStarts.Kind.SKY && site.environment()!=WorldStarts.Kind.OCEAN)) return "";
        boolean sky=site.environment()==WorldStarts.Kind.SKY;
        return switch(RandomSource.create(site.seed()^0x51A1D5L).nextInt(16)) {
            case 0,1,2,3 -> "";
            case 4 -> "landfall/camp";
            case 5 -> "landfall/archive";
            case 6 -> "landfall/glasshouse";
            case 7 -> "landfall/quarry";
            case 8,9 -> sky?"landfall/balloon":"landfall/beacon";
            case 10,11 -> sky?"landfall/signal":"landfall/reef";
            case 12,13 -> sky?"landfall/corsair":"landfall/blackwake";
            case 14 -> sky?"underworks_library/v1/the_bell_that_calls_a0594f64":"underworks_library/v1/tideglass_customs_ba415997";
            default -> sky?"underworks_library/v1/ivory_nadir_station_5d8fc8eb":"underworks_library/v1/maras_dark_seed_363c60eb";
        };
    }

    /** Terrain first, then the settlement, then the village ground pass that repairs what vanilla templates carved, then the seams. */
    static void compose(net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates,
                        net.minecraft.core.RegistryAccess registries,StructurePiecesBuilder builder,ExplorationSites.Site site){
        var interior=new StructurePiecesBuilder();
        String find=discovery(site);
        if(!find.isEmpty()) ExplorationSettlements.discovery(templates,registries,interior,site,find);
        else if(site.type()!=ExplorationSites.Type.LANDFORM)
            ExplorationSettlements.addPieces(templates,registries,interior,site.center(),site.environment(),site.type()==ExplorationSites.Type.DUNGEON,site.size(),site.seed());
        builder.addPiece(new SurveyTerrainPiece(site,interior.isEmpty()?null:interior.getBoundingBox()));
        interior.build().pieces().forEach(builder::addPiece);
        if(site.type()==ExplorationSites.Type.VILLAGE&&!interior.isEmpty())
            builder.addPiece(new SurveyFoundationPiece(interior.getBoundingBox(),site.center().getY()));
        if(!interior.isEmpty())builder.addPiece(new SurveySeamPiece(interior.getBoundingBox()));
    }
    @Override public StructureType<?> type(){return TYPE.get();}
}
