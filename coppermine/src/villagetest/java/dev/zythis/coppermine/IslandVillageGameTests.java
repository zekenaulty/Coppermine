package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IslandVillageGameTests {
    @GameTest(template="test_room")
    public static void starterSelection(GameTestHelper h) {
        var roles = new HashSet<String>();
        var relics = new HashSet<String>();
        for (var kind : List.of(WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN)) {
            var layouts = new HashSet<List<String>>();
            for (int index = 0; index < 256; index++) {
                var site = NearbyVillagePlacement.commons(h.getLevel(), HubContent.plot(index), kind).site();
                var plan = ExplorationSettlements.cottages(site);
                h.assertTrue(plan.equals(ExplorationSettlements.cottages(site)), "Home rerolled");
                h.assertTrue(plan.homes().size() == 3 && new HashSet<>(plan.homes()).size() == 3, "Duplicate professions");
                h.assertTrue(plan.homes().stream().anyMatch(List.of("farmer","fisherman")::contains), "Missing food trade");
                h.assertTrue(plan.homes().stream().anyMatch(List.of("toolsmith","mason","armorer","cartographer")::contains),
                    "Missing industrial specialist");
                h.assertTrue(plan.landmark().equals(kind == WorldStarts.Kind.SKY ? "windmill" : "boathouse"), "Wrong landmark");
                layouts.add(plan.homes());
                roles.addAll(plan.homes());
                relics.add(plan.relic());
            }
            h.assertTrue(layouts.size() > 60, "Team addresses have little variation " + layouts.size());
        }
        h.assertTrue(roles.size() == 9 && relics.equals(java.util.Set.of("", "watchtower", "ruin")), "Missing variants");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=500)
    public static void commissionsGrowOneIsland(GameTestHelper h) {
        var level = h.getLevel();
        var home = h.absolutePos(BlockPos.ZERO).offset(2992,0,2048).atY(64);
        var plan = NearbyVillagePlacement.commons(level,home,WorldStarts.Kind.SKY);
        h.assertTrue(plan.bounds().getXSpan()==95 && plan.bounds().getZSpan()==95, "Starter grew");
        h.assertTrue(NearbyVillagePlacement.createSpawnVillage(level,plan), "Founding failed");
        WorldStarts.build(level,home,WorldStarts.Kind.SKY);
        VillageLandfall.connect(level,home);
        var registry = VillageCommissions.Villages.in(level);
        var id = registry.islandAt(level,home);
        var residents = level.getEntitiesOfClass(Villager.class, AABB.of(plan.bounds()));
        h.assertTrue(!id.isEmpty() && residents.size()==3, "Missing town or residents " + residents.size());
        for (var resident : residents) {
            resident.setNoAi(true);
            h.assertTrue(id.equals(VillageCommissions.settlement(level,resident)), "A cottage split off");
        }
        for (int x : new int[]{-34,24}) for (int dx=0;dx<11;dx++) for (int dz=26;dz<=34;dz++) {
            var pos = home.offset(x+dx,0,dz);
            h.assertTrue(level.getBlockState(pos.below()).isSolidRender(level,pos.below()) && level.isEmptyBlock(pos)
                && level.isEmptyBlock(pos.above()), "Obstructed building plot " + pos);
        }
        var resident = residents.getFirst();
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "GreenBuilder"));
        var commands = level.getServer().getCommands();
        var plot = home.offset(-24,0,26);
        player.setPos(resident.position());
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, resident));
        player.setPos(plot.getX()+.5,plot.getY(),plot.getZ()+.5);
        player.setYRot(0);
        commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village canopy");
        var ledger = VillageCommissions.ledger(player);
        h.assertTrue(ledger.getCompound("ActiveProject").getString("Village").equals(id), "Distant terrace could not accept");
        for (var cell : VillageBlueprint.CANOPY.cells(plot, Direction.SOUTH)) {
            var block = switch (cell.symbol()) {
                case 'P' -> Blocks.OAK_FENCE;
                case 'A' -> Blocks.AIR;
                default -> Blocks.OAK_PLANKS;
            };
            level.setBlock(cell.pos(), block.defaultBlockState(), 2);
        }
        commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village inspect");
        h.assertTrue(registry.site(id).getInt("VillageXp")==0, "Claimed from outside inspection range");
        player.setPos(resident.position());
        commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village inspect");
        commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village inspect");
        var saved = registry.save(new CompoundTag(),level.registryAccess());
        var reloaded = VillageCommissions.Villages.load(saved,level.registryAccess());
        var town = reloaded.site(id);
        h.assertTrue(id.equals(reloaded.islandAt(level,plot)) && town.getInt("VillageXp")==180
                && town.getCompound("DistrictXp").getInt("civic")==180 && town.getCompound("Plots").size()==1
                && VillageIndustry.progress(town).contains("level 2/8"), "Shared village did not retain its level " + town);
        level.setBlock(home.offset(0,0,-19), Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(plot.east(), Blocks.BELL.defaultBlockState(), 3);
        h.assertTrue(id.equals(reloaded.register(level,plot.east())), "Relocating a bell changed the island");
        h.assertTrue(reloaded.islandAt(level,home.east(128)).isEmpty(), "Village extended to the void");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void existingVillageKeepsItsWork(GameTestHelper h) {
        var level = h.getLevel();
        var floor = h.absolutePos(BlockPos.ZERO).offset(3504,0,2048).atY(66);
        var plan = NearbyVillagePlacement.plan(level, floor, WorldStarts.Kind.OCEAN, 1004L);
        var terrain = (SurveyTerrainPiece) plan.start().getPieces().getFirst();
        h.assertTrue(!terrain.hasTerraces(), "An expedition island received starter plots");
        var saved = new CompoundTag();
        var villages = Copperline.child(saved,"Villages");
        var first = Copperline.child(villages,"first");
        var second = Copperline.child(villages,"second");
        var other = Copperline.child(villages,"other");
        first.putLong("Center", floor.west(9).above().asLong());
        second.putLong("Center", floor.east(20).above().asLong());
        other.putLong("Center", floor.north(320).asLong());
        first.putInt("VillageXp", 100);
        second.putInt("VillageXp", 180);
        Copperline.child(second,"DistrictXp").putInt("civic", 180);
        Copperline.child(second,"Plots").putLongArray("work",new long[]{floor.asLong()});
        var registry = VillageCommissions.Villages.load(saved,level.registryAccess());
        String id = registry.link(terrain);
        h.assertTrue("first".equals(id) && id.equals(registry.link(terrain)), "Unstable settlement identity");
        var town = registry.site(id);
        h.assertTrue(town.getInt("VillageXp")==280 && town.getCompound("DistrictXp").getInt("civic")==180
                && registry.overlaps(java.util.Set.of(floor.asLong())) && !registry.site("other").contains("Island"),
            "Old works lost, duplicated or attached to the wrong island");
        var data = new CompoundTag();
        Copperline.child(data,"Reputation").putInt("first",100);
        Copperline.child(data,"Reputation").putInt("second",180);
        Copperline.child(Copperline.child(data,"Paid"),"second").putBoolean("CANOPY",true);
        Copperline.child(data,"IndustrialProject").putString("Village","second");
        for (int i=0; i<2; i++) VillageCommissions.adoptRecords(data,town,id);
        h.assertTrue(data.getCompound("Reputation").getInt(id)==280 && data.getCompound("Paid").getCompound(id).getBoolean("CANOPY")
                && data.getCompound("IndustrialProject").getString("Village").equals(id), "Private ledger lost or duplicated");
        var reloaded = VillageCommissions.Villages.load(registry.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
        h.assertTrue(reloaded.link(terrain).equals(id) && reloaded.site(id).getInt("VillageXp")==280, "Duplicate island after reload");
        h.succeed();
    }
}
