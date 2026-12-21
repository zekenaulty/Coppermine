package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Explicit disposable-world architecture fixtures; excluded from the ordinary release. */
@EventBusSubscriber(modid = "coppermine")
public final class VillageWorkshopPlayReview {
    private static final boolean PILOT = Boolean.getBoolean("coppermine.villagePilot");
    private static final boolean LANDMARKS = Boolean.getBoolean("coppermine.landmarks");
    static final boolean ASTRA = Boolean.getBoolean("coppermine.astraReview");
    static final boolean TOWNS = Boolean.getBoolean("coppermine.towns");
    static final boolean WARDS = Boolean.getBoolean("coppermine.wards");
    static final boolean SURVEY = ASTRA && Boolean.getBoolean("coppermine.astraSurvey");
    static final String WORLD_NAME = SURVEY ? "Astra Isles"+System.getProperty("coppermine.landfall","") : ASTRA ? "Astra" : TOWNS ? "Copperline Fort Towns II" : WARDS ? "Copperline Three Wards" : LANDMARKS ? "Copperline Landmark District" : PILOT ? "Copperline Pilot Street" : "Copperline Village Workshop Review";
    static final List<String> TEMPLATES = ASTRA ? astra() : TOWNS ?
        List.of("highland","river","crown").stream().flatMap(style -> java.util.stream.IntStream.rangeClosed(1,4)
            .mapToObj(age -> style+"/"+age)).toList() : WARDS ? wards() : LANDMARKS ?
        List.of("mill","gate","inn","stars").stream().flatMap(f -> java.util.stream.IntStream.rangeClosed(1,4)
            .mapToObj(step -> f + "_" + step)).toList() : PILOT ? List.of("sand_mill", "washhouse", "dispatch_post",
        "jobs/sand_mill", "jobs/washhouse", "v1/dispatch_post") : List.of("jobs/sand_mill", "jobs/crushing_house", "jobs/pressing_house",
        "jobs/washhouse", "jobs/blast_house", "v1/ore_mill", "v1/wash_mill", "v1/ore_crusher", "v1/wash_crusher",
        "v1/quarry_station", "v1/refinery_crew", "v1/press_shed", "v1/mixer_shed", "v1/gardener_yard",
        "v1/dispatch_post", "v1/freight_yard", "v1/watch_store", "v1/assay_archive", "v1/dungeon_supply",
        "v1/dungeon_cache", "v1/contraption_bench", "v1/power_gallery");

    private static List<String> astra() {
        if (SURVEY) return java.util.stream.IntStream.range(0,22)
            .mapToObj(i -> i==21 ? "coppermine village" : "village_workshop_review view "+i).toList();
        var commands = new java.util.ArrayList<>(List.of("astra crown","astra river","astra highland"));
        for (var key : AstraVillage.book().plots().keySet()) commands.add("astra crown " + key);
        for (int i=40;i<48;i++) commands.add("village_workshop_review view "+i);
        return List.copyOf(commands);
    }

    private static List<String> wards() {
        var result = new java.util.ArrayList<String>();
        for (var style : List.of("highland","river","crown")) {
            for (var type : List.of("keep","townhall","barracks","mayor","stables","farm","tower"))
                for (int stage=1;stage<=5;stage++) result.add(style+"/"+type+"_"+stage);
            result.add(style+"/circuit");
        }
        return List.copyOf(result);
    }

    private VillageWorkshopPlayReview() {}

    @SubscribeEvent static void commands(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("village_workshop_review").requires(source -> source.hasPermission(2))
            .then(Commands.literal("display").executes(c -> display(review(c.getSource().getPlayerOrException()))))
            .then(Commands.literal("view").then(Commands.argument("house", IntegerArgumentType.integer(0, TEMPLATES.size() - 1))
                .executes(c -> view(review(c.getSource().getPlayerOrException()), IntegerArgumentType.getInteger(c, "house"), false))
                .then(Commands.literal("back").executes(c -> view(review(c.getSource().getPlayerOrException()),
                    IntegerArgumentType.getInteger(c, "house"), true))))));
    }

    private static ServerPlayer review(ServerPlayer player) throws CommandSyntaxException {
        if (!Boolean.getBoolean("copperline.villageWorkshopReview") || !player.server.isSingleplayer()
                || player.server.isDedicatedServer() || !player.server.isSingleplayerOwner(player.getGameProfile())
                || !WORLD_NAME.equals(player.server.getWorldData().getLevelName()))
            throw new SimpleCommandExceptionType(Component.literal("Use the exact disposable village workshop review world.")).create();
        return player;
    }

    private static BlockPos origin(int index) {
        if (TOWNS) return new BlockPos((index%4)*512,66,(index/4)*512);
        if (WARDS) return new BlockPos((index % 6)*160,-61,(index / 6)*160);
        if (LANDMARKS) return new BlockPos((index % 4)*96, -61, (index / 4)*96);
        if (PILOT) return new BlockPos(20 + (index % 3) * 25, index % 3 == 2 ? -61 : -62, 20 + (index / 3) * 32);
        return new BlockPos((index % 4) * 48, 80, (index / 4) * 48);
    }
    private static ResourceLocation template(int index) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", (TOWNS ? "towns/" : WARDS ? "wards/" : LANDMARKS ? "landmarks/" : PILOT && index < 3 ? "village_pilot/" : "village/") + TEMPLATES.get(index));
    }

    private static int display(ServerPlayer player) throws CommandSyntaxException {
        if (ASTRA) return AstraVillage.visit(player,"crown","court");
        var level = player.serverLevel();
        player.setGameMode(GameType.SPECTATOR);
        for (int i = 0; !LANDMARKS && !WARDS && !TOWNS && i < TEMPLATES.size(); i++) {
            var at = origin(i);
            for (var entity : level.getEntitiesOfClass(Entity.class, new AABB(at.getX() - 4, at.getY(), at.getZ() - 4,
                    at.getX() + 22, at.getY() + 22, at.getZ() + 22),
                    e -> !(e instanceof ServerPlayer))) entity.discard();
            if (!PILOT) for (var pos : BlockPos.betweenClosed(at.offset(-4, -2, -4), at.offset(24, -1, 24)))
                level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
            for (var pos : BlockPos.betweenClosed(at, at.offset(22, 22, 22)))
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            var house = level.getStructureManager().get(template(i)).orElseThrow();
            var settings = new StructurePlaceSettings().setRotation(Rotation.NONE)
                .addProcessor(JigsawReplacementProcessor.INSTANCE);
            if (PILOT) {
                int grade = i % 3 == 2 ? 0 : 1;
                for (var pos : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(22, grade, 22)))
                    level.setBlockAndUpdate(pos, pos.getY() == at.getY() + grade &&
                        (pos.getZ() < at.getZ() || (i % 3 != 2 && pos.getX() < at.getX() && pos.getZ() <= at.getZ()+12))
                        ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
            }
            house.placeInWorld(level, at, at, settings, RandomSource.create(i), 3);
            if (!PILOT) for (var pos : BlockPos.betweenClosed(at.offset(-4, -1, -3), at.offset(-1, -1, 20)))
                level.setBlockAndUpdate(pos, Blocks.DIRT_PATH.defaultBlockState());
        }
        level.setDayTime(6000);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, player.server);
        level.setWeatherParameters(6000, 0, false, false);
        player.sendSystemMessage(Component.literal("VILLAGE WORKSHOP REVIEW: " + TEMPLATES.size()
            + " supplied structure fixtures, ordinary templates and live machines."));
        return view(player, 0, false);
    }

    private static int view(ServerPlayer player, int index, boolean back) {
        if (ASTRA) {
            if (SURVEY && index>=12 && index<20) return FortTownReview.survey(player,index);
            if (SURVEY && index>=8) {
                if(index==8 || index==9) return HubContent.goHome(player,index==8?HubContent.Home.SKY:HubContent.Home.OCEAN)?1:0;
                var level=player.serverLevel();
                var spawn=HubContent.Home.of(level.dimension())==null?level.getSharedSpawnPos():HubContent.homeOf(player).pos();
                var center=NearbyVillageLookup.existing(level,spawn);
                Copperline.say(player,"Landfall check "+spawn+" village "+center+" safe "+HubContent.safeHome(level,spawn)
                    +" residents "+level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,new AABB(spawn).inflate(48)).size());
                player.getAbilities().flying=true;
                player.onUpdateAbilities();
                level.setDayTime(2500);
                if (index==20) player.teleportTo(level,spawn.getX()-43,spawn.getY()+12,spawn.getZ()-7,-37,15);
                else player.teleportTo(level,spawn.getX()-17,spawn.getY()+(index==10?51:13),spawn.getZ()+(index==10?43:4),-158,index==10?47:24);
                return 1;
            }
            if (SURVEY) return FortTownReview.survey(player,index);
            if (index>=40) return FortTownReview.island(player,index-40);
            var args=TEMPLATES.get(index).split(" ");
            return AstraVillage.visit(player,args[1],args.length>2 ? args[2] : "court");
        }
        var at = origin(index);
        var size = player.serverLevel().getStructureManager().get(template(index)).orElseThrow().getSize();
        double x = at.getX() + (back ? size.getX() + 10 : -12);
        double y = at.getY() + Math.max(7, size.getY() * .65);
        double z = at.getZ() - 9;
        if (PILOT) {
            x = at.getX() + (back ? size.getX() + 8 : -8);
            z = at.getZ() + (back ? size.getZ() + 9 : -8);
        }
        if (LANDMARKS || WARDS) {
            var level = player.serverLevel();
            if (!level.getBlockState(at.offset(size.getX()/2,0,0)).is(Blocks.STONE_BRICKS)) {
                var settings = new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
                level.getStructureManager().get(template(index)).orElseThrow()
                    .placeInWorld(level, at, at, settings, RandomSource.create(index), 3);
            }
            double distance = index % 4 == 0 ? 18 : index % 4 == 1 ? 25 : 27;
            x = at.getX() + 22 + (back ? distance : -distance * .55);
            z = at.getZ() + 19 + (back ? distance : -distance * 1.35);
            y = at.getY() + size.getY() * .63;
        }
        if (WARDS) {
            boolean circuit = index % 36 == 35;
            double distance = circuit ? 68 : Math.max(21, size.getY() * .8);
            x = at.getX() + size.getX()/2.0 + (back ? distance : -distance*.61);
            z = at.getZ() + size.getZ()/2.0 + (back ? distance : -distance*1.30);
            y = at.getY() + (circuit ? 68 : Math.max(14,size.getY()*.76));
        }
        if (TOWNS) {
            var level = player.serverLevel();
            if (!level.getBlockState(at.offset(38,0,75)).is(Blocks.STONE_BRICKS)) {
                var t = level.getStructureManager().get(template(index)).orElseThrow();
                FortTownReview.land(level,at,index);
                t.placeInWorld(level,at,at,new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE),
                        RandomSource.create(index),3);
            }
            x = at.getX() + (back ? 120 : 72);
            z = at.getZ() + (back ? 36 : -6);
            y = at.getY() + (back ? 43 : 182);
        }
        double dx = at.getX() + size.getX() / 2.0 - x;
        double dz = at.getZ() + size.getZ() / 2.0 - z;
        double dy = y + player.getEyeHeight() - (at.getY() + size.getY() * .40);
        if (TOWNS && back) {
            dx = 36;
            dz = 54;
            dy = 36;
        }
        float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float)Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        player.teleportTo(player.serverLevel(), x, y, z, yaw, pitch);
        return 1;
    }
}
