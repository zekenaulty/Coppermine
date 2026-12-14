package dev.mycraft.copperline;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.kinetics.fan.processing.FanProcessingType;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.mycraft.copperline.palette.Palettes;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The retrofitted Copperline job houses: their residents, their job sites, their machines and their place in a village. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class VillageJobGameTests {
    /** Builds a job house the way a settlement does: a rigid legacy element in a world's village style. */
    static BoundingBox build(GameTestHelper h, VillageJobs.Job job, WorldStarts.Kind kind, Rotation rotation) {
        var level = h.getLevel();
        var templates = level.getStructureManager();
        StructurePoolElement element = StructurePoolElement.legacy(job.template().toString()).apply(StructureTemplatePool.Projection.RIGID);
        var style = Palettes.style(level.registryAccess(), ExplorationSettlements.villageStyle(kind)).orElseThrow();
        element = Palettes.styled(element, style);
        // Rotate first, then slide the house back into the lot.
        var corner = h.absolutePos(new BlockPos(0, 1, 0));
        var turned = element.getBoundingBox(templates, corner, rotation);
        var origin = corner.offset(corner.getX() - turned.minX(), 0, corner.getZ() - turned.minZ());
        var box = element.getBoundingBox(templates, origin, rotation);
        element.place(templates, level, level.structureManager(), level.getChunkSource().getGenerator(), origin, origin, rotation, box,
            level.random, LiquidSettings.IGNORE_WATERLOGGING, false);
        return box;
    }

    static BlockPos find(ServerLevel level, BoundingBox box, Block block) {
        BlockPos found = null;
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!level.getBlockState(pos).is(block)) continue;
            if (found != null) throw new IllegalStateException("more than one " + block + " in the house");
            found = pos.immutable();
        }
        if (found == null) throw new IllegalStateException("no " + block + " in the house");
        return found;
    }

    static int count(ServerLevel level, BoundingBox box, Block block) {
        int n = 0;
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            if (level.getBlockState(pos).is(block)) n++;
        return n;
    }

    static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    /** The resident is already employed, and the house holds its job site, a bed and a crafting table. */
    static void home(GameTestHelper h, BoundingBox box, VillageJobs.Job job) {
        var level = h.getLevel();
        var residents = level.getEntitiesOfClass(Villager.class, AABB.of(box));
        h.assertTrue(residents.size() == 1 && residents.getFirst().getVillagerData().getProfession() == job.profession().get(),
            job.house() + " should house one " + job.profession().getId() + ", found " + residents.stream().map(v -> v.getVillagerData().getProfession()).toList());
        find(level, box, job.site().get());
        find(level, box, Blocks.CRAFTING_TABLE);
        h.assertTrue(level.getBlockState(find(level, box, AllBlocks.WATER_WHEEL.get()).below()).getFluidState().isSource(),
            job.house() + " wheel should sit on its trough's source cell");
    }

    static void running(GameTestHelper h, BoundingBox box, String house) {
        var level = h.getLevel();
        var wheel = (WaterWheelBlockEntity) level.getBlockEntity(find(level, box, AllBlocks.WATER_WHEEL.get()));
        h.assertTrue(Math.abs(wheel.getGeneratedSpeed()) == 8 && !wheel.isOverStressed(),
            house + " water race should turn its wheel at 8 RPM, reads " + wheel.getGeneratedSpeed());
    }

    static void fanLine(GameTestHelper h, VillageJobs.Job job, WorldStarts.Kind kind, Rotation rotation,
                        FanProcessingType type, String input, String output, int count) {
        var level = h.getLevel();
        var box = build(h, job, kind, rotation);
        var fan = find(level, box, AllBlocks.ENCASED_FAN.get());
        var depotPos = find(level, box, AllBlocks.DEPOT.get());
        long[] start = {0};
        h.startSequence()
            .thenExecute(() -> home(h, box, job))
            .thenWaitUntil(() -> {
                running(h, box, job.house());
                var be = (EncasedFanBlockEntity) level.getBlockEntity(fan);
                h.assertTrue(be.getSpeed() != 0 && be.getAirCurrent().getTypeAt(1) == type, job.house() + " fan should run through its catalyst");
            })
            .thenExecute(() -> {
                start[0] = h.getTick();
                ((DepotBlockEntity) level.getBlockEntity(depotPos)).setHeldItem(new ItemStack(item(input)));
            })
            .thenWaitUntil(() -> {
                var held = ((DepotBlockEntity) level.getBlockEntity(depotPos)).getHeldItem();
                h.assertTrue(held.is(item(output)) && held.getCount() == count, job.house() + " depot holds " + held + ", expected " + count + " " + output);
            })
            .thenExecute(() -> {
                h.assertTrue(count(level, box, Blocks.FIRE) == 0 && count(level, box, Blocks.OBSIDIAN) == 0, job.house() + " started a fire or set its fluid");
                LogUtils.getLogger().info("VILLAGE_JOB {} {} {}: {} -> {} x{} in {} ticks", job.house(), kind, rotation, input, output, count, h.getTick() - start[0]);
            })
            .thenSucceed();
    }

    @GameTest(template = "village_lot", timeoutTicks = 900)
    public static void washhouseWashesFinesSetOnItsDepot(GameTestHelper h) {
        fanLine(h, VillageJobs.WASHER, WorldStarts.Kind.STONE, Rotation.CLOCKWISE_90,
            AllFanProcessingTypes.SPLASHING, "mycraft:iron_fines", "mycraft:washed_iron_grain", 2);
    }

    @GameTest(template = "village_lot", timeoutTicks = 900)
    public static void blastHouseSmeltsWashedGrainThroughItsForgeLava(GameTestHelper h) {
        fanLine(h, VillageJobs.SMELTER, WorldStarts.Kind.SKY, Rotation.COUNTERCLOCKWISE_90,
            AllFanProcessingTypes.BLASTING, "mycraft:washed_iron_grain", "minecraft:iron_nugget", 1);
    }

    @GameTest(template = "village_lot", timeoutTicks = 2400)
    public static void sandMillFillsItsBarrelFromTheCobblestoneGenerator(GameTestHelper h) {
        var level = h.getLevel();
        var job = VillageJobs.MILLER;
        var box = build(h, job, WorldStarts.Kind.OCEAN, Rotation.CLOCKWISE_180);
        var barrel = find(level, box, Blocks.BARREL);
        h.startSequence()
            .thenExecute(() -> home(h, box, job))
            .thenWaitUntil(() -> running(h, box, job.house()))
            .thenWaitUntil(() -> {
                var inventory = (BarrelBlockEntity) level.getBlockEntity(barrel);
                int sand = 0;
                for (int i = 0; i < inventory.getContainerSize(); i++) if (inventory.getItem(i).is(Items.SAND)) sand += inventory.getItem(i).getCount();
                h.assertTrue(sand >= 2, "the mill's barrel holds " + sand + " sand, waiting for two");
            })
            .thenExecute(() -> {
                h.assertTrue(count(level, box, Blocks.FIRE) == 0 && count(level, box, Blocks.OBSIDIAN) == 0, "the mill set its lava or lit the roof");
                h.assertTrue(count(level, box, Blocks.LAVA) == 1, "the generator's lava source was used up or spread");
                LogUtils.getLogger().info("VILLAGE_JOB sand_mill: two sand in the barrel after {} ticks", h.getTick());
            })
            .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void eachJobSiteHiresOnlyItsOwnProfession(GameTestHelper h) {
        for (var job : VillageJobs.ALL) {
            var poi = PoiTypes.forState(job.site().get().defaultBlockState()).orElseThrow();
            var profession = job.profession().get();
            h.assertTrue(profession.heldJobSite().test(poi) && profession.acquirableJobSite().test(poi), job.house() + " site does not employ its profession");
            h.assertTrue(poi.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), "unemployed villagers cannot take a " + job.site().getId());
            for (var other : VillageJobs.ALL)
                if (other != job) h.assertFalse(other.profession().get().heldJobSite().test(poi), other.profession().getId() + " also works at " + job.site().getId());
        }
        h.succeed();
    }

    /** Lane plots take every Copperline job house before a vanilla workshop, a vanilla home or a repeat. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void villagesBuildEveryJobHouse(GameTestHelper h) {
        var level = h.getLevel();
        var origin = new BlockPos(-19, 65, 29);
        int villages = 0, total = 0;
        for (var kind : WorldStarts.Kind.values()) {
            for (int seed = 0; seed < 8; seed++) {
                for (int size = 0; size < 3; size++) {
                    var builder = new StructurePiecesBuilder();
                    ExplorationSettlements.addPieces(level.getStructureManager(), level.registryAccess(), builder, origin, kind, false, size, seed);
                    Map<String, Integer> houses = new HashMap<>();
                    for (var piece : builder.build().pieces()) {
                        var name = ((PoolElementStructurePiece) piece).getElement().toString();
                        for (var job : VillageJobs.ALL) if (name.contains(job.template().toString())) houses.merge(job.house(), 1, Integer::sum);
                    }
                    h.assertTrue(houses.size() == VillageJobs.ALL.size(), kind + " size " + size + " seed " + seed + " built only " + houses);
                    villages++;
                    total += houses.values().stream().mapToInt(Integer::intValue).sum();
                }
            }
        }
        LogUtils.getLogger().info("VILLAGE_JOB layouts: {} villages, every job house in each, {} job houses in all", villages, total);
        h.succeed();
    }
}
