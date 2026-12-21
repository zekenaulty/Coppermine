package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The works quarter: whole production buildings that villages lay out on their own works streets. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class VillageWorksGameTests {
    /** A works building placed the way a village places it, from its pool element, turned and slid back into the lot. */
    private static BlockPos place(GameTestHelper h, VillageSchematics.Plan plan, Rotation rotation) {
        var level = h.getLevel();
        var templates = level.getStructureManager();
        h.assertTrue(templates.get(plan.template()).orElseThrow().getSize().equals(plan.size()), plan.id() + " template and dictionary disagree on size");
        var pool = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL)
            .getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, Copperline.id("expedition/v1/works")));
        StructurePoolElement element = pool.getShuffledTemplates(RandomSource.create(13)).stream()
            .filter(e -> e.toString().contains(plan.template().toString())).findFirst().orElseThrow();
        var corner = h.absolutePos(new BlockPos(0, 1, 0));
        var turned = element.getBoundingBox(templates, corner, rotation);
        var origin = corner.offset(corner.getX() - turned.minX(), 0, corner.getZ() - turned.minZ());
        var box = element.getBoundingBox(templates, origin, rotation);
        h.assertTrue(element.place(templates, level, level.structureManager(), level.getChunkSource().getGenerator(), origin, origin,
            rotation, box, RandomSource.create(13), LiquidSettings.IGNORE_WATERLOGGING, false), plan.id() + " did not place");
        return origin;
    }

    /** Every cell of the plan stands as the dictionary says, the industry board knows the building, and one specialist lives there. */
    private static void standing(GameTestHelper h, VillageSchematics.Plan plan, VillageJobs.Job job, BlockPos origin, Rotation rotation) {
        var level = h.getLevel();
        for (var cell : plan.cells())
            h.assertTrue(cell.matches(level, origin, rotation), plan.id() + " differs from its plan at " + cell.offset() + " " + cell.state());
        h.assertTrue(VillageSchematics.matchingPlan(level, plan.id(), origin, rotation) == plan, "the industry board does not recognise " + plan.id());
        var size = plan.size();
        var far = VillageSchematics.at(origin, size.offset(-1, -1, -1), rotation);
        var box = BoundingBox.fromCorners(origin, far);
        var residents = level.getEntitiesOfClass(Villager.class, AABB.of(box));
        h.assertTrue(residents.size() == 1 && residents.getFirst().getVillagerData().getProfession() == job.profession().get(),
            plan.id() + " should house one " + job.profession().getId());
        h.assertTrue(VillageJobGameTests.count(level, box, job.site().get()) == 1
            && VillageJobGameTests.count(level, box, Blocks.CRAFTING_TABLE) == 1, plan.id() + " lacks its job site or crafting table");
    }

    private static BarrelBlockEntity barrel(GameTestHelper h, BlockPos origin, Rotation rotation, int x, int y, int z) {
        return (BarrelBlockEntity) h.getLevel().getBlockEntity(VillageSchematics.at(origin, new BlockPos(x, y, z), rotation));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static void proven(GameTestHelper h, VillageSchematics.Plan plan, BlockPos origin, Rotation rotation) {
        for (var stage : plan.proof()) {
            var at = VillageSchematics.at(origin, stage.offset(), rotation);
            h.assertTrue(VillageSchematics.completed(h.getLevel().getBlockEntity(at), stage.stage()) > 0,
                "waiting for " + plan.id() + " " + stage.stage() + " at " + at.toShortString());
        }
    }

    /** The tree pot's logs go to the barker, its shaved logs to the shelf and the plank saw, and delivered bone meal to the pot. */
    @GameTest(template = "works_lot", timeoutTicks = 2400)
    public static void lumberMillShavesAndPlanksThePotsLogs(GameTestHelper h) {
        lumber(h, Rotation.CLOCKWISE_90);
    }

    static void lumber(GameTestHelper h, Rotation rotation) {
        var plan = VillageSchematics.get("lumber_mill");
        var origin = place(h, plan, rotation);
        var pot = (GardenPotEntity) h.getLevel().getBlockEntity(VillageSchematics.at(origin, new BlockPos(8, 1, 14), rotation));
        long[] start = {0};
        h.startSequence()
            .thenExecute(() -> {
                standing(h, plan, VillageJobs.SAWYER, origin, rotation);
                // A grown tree's harvest waits in the tray, and the golem's bone meal waits by the door.
                pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.OAK_LOG, 6));
                pot.inventory().setStackInSlot(GardenPotEntity.FERTILIZER, ItemStack.EMPTY);
                barrel(h, origin, rotation, 5, 1, 9).setItem(0, new ItemStack(Items.BONE_MEAL, 4));
                start[0] = h.getTick();
            })
            .thenWaitUntil(() -> {
                proven(h, plan, origin, rotation);
                h.assertTrue(barrel(h, origin, rotation, 8, 1, 10).countItem(Items.STRIPPED_OAK_LOG) > 0, "no shaved logs on the shelf");
                h.assertTrue(barrel(h, origin, rotation, 6, 1, 10).countItem(Items.OAK_PLANKS) > 0, "no planks in the plank barrel");
                h.assertTrue(barrel(h, origin, rotation, 5, 1, 9).countItem(Items.BONE_MEAL) < 4, "the delivered bone meal never reached the pot");
            })
            .thenExecute(() -> LogUtils.getLogger().info("VILLAGE_WORKS lumber_mill {}: planks and shaved logs in {} ticks",
                rotation, h.getTick() - start[0]))
            .thenSucceed();
    }

    /** The tower grinds its own cobblestone to iron fines, and the wash bay turns them into washed grain in the barrel. */
    @GameTest(template = "works_lot", timeoutTicks = 4800)
    public static void dressingWorksGrindsAndWashesIron(GameTestHelper h) {
        dressing(h, Rotation.COUNTERCLOCKWISE_90);
    }

    static void dressing(GameTestHelper h, Rotation rotation) {
        var plan = VillageSchematics.get("dressing_works");
        var origin = place(h, plan, rotation);
        long[] start = {0};
        h.startSequence()
            .thenExecute(() -> {
                standing(h, plan, VillageJobs.ORE_DRESSER, origin, rotation);
                start[0] = h.getTick();
            })
            .thenWaitUntil(() -> {
                proven(h, plan, origin, rotation);
                h.assertTrue(barrel(h, origin, rotation, 11, 1, 13).countItem(item("coppermine:washed_iron_grain")) > 0,
                    "no washed iron grain in the grain barrel");
            })
            .thenExecute(() -> {
                var level = h.getLevel();
                var far = VillageSchematics.at(origin, plan.size().offset(-1, -1, -1), rotation);
                var box = BoundingBox.fromCorners(origin, far);
                h.assertTrue(VillageJobGameTests.count(level, box, Blocks.FIRE) == 0 && VillageJobGameTests.count(level, box, Blocks.OBSIDIAN) == 0,
                    "the generator started a fire or set its lava");
                LogUtils.getLogger().info("VILLAGE_WORKS dressing_works {}: washed grain in {} ticks", rotation, h.getTick() - start[0]);
            })
            .thenSucceed();
    }

    /** A turned or mirrored works building turns its conduits' saved ports and closed sides with it. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void conduitPortsTurnWithTheirBuilding(GameTestHelper h) {
        var tag = new net.minecraft.nbt.CompoundTag();
        var faces = new net.minecraft.nbt.CompoundTag();
        var port = new net.minecraft.nbt.CompoundTag();
        port.putBoolean("Insert", true);
        faces.put("north", port);
        var ports = new net.minecraft.nbt.CompoundTag();
        ports.put("item", faces);
        tag.put("Ports", ports);
        tag.putInt("ClosedSides", (1 << Direction.UP.ordinal()) | (1 << Direction.EAST.ordinal()));
        for (var mirror : net.minecraft.world.level.block.Mirror.values()) {
            for (var rotation : Rotation.values()) {
                var turned = ConduitTurnProcessor.turn(tag, mirror, rotation);
                var north = rotation.rotate(mirror.mirror(Direction.NORTH));
                var east = rotation.rotate(mirror.mirror(Direction.EAST));
                var item = turned.getCompound("Ports").getCompound("item");
                h.assertTrue(item.size() == 1 && item.getCompound(north.getName()).getBoolean("Insert"),
                    mirror + " " + rotation + " moved the north port to " + item.getAllKeys());
                h.assertTrue(turned.getInt("ClosedSides") == ((1 << Direction.UP.ordinal()) | (1 << east.ordinal())),
                    mirror + " " + rotation + " closed the wrong sides");
            }
        }
        h.succeed();
    }

    /** Every village lays out the whole works quarter once, clear of every other piece, inside its reach. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void villagesLayOutTheWorksQuarter(GameTestHelper h) {
        var level = h.getLevel();
        var origin = new BlockPos(-19, 65, 29);
        int villages = 0, streets = 0;
        for (var kind : WorldStarts.Kind.values()) {
            for (int size = 0; size < 3; size++) {
                for (int seed = 0; seed < 12; seed++) {
                    var builder = new StructurePiecesBuilder();
                    ExplorationSettlements.addPieces(level.getStructureManager(), level.registryAccess(), builder, origin, kind, false, size, seed);
                    var pieces = builder.build().pieces();
                    Map<String, Integer> works = new HashMap<>();
                    for (var piece : pieces) {
                        var p = (PoolElementStructurePiece) piece;
                        var name = p.getElement().toString();
                        if (name.contains("coppermine:village/works/") || name.contains("coppermine:village/v1/"))
                            h.assertTrue(p.getPosition().getY() == origin.getY(), name + " is off street level at " + p.getPosition());
                        if (name.contains("works_street") || name.contains("works_road")) {
                            streets++;
                            continue;
                        }
                        var job = VillageJobs.WORKS.stream().filter(j -> name.contains(j.template().toString())).findFirst();
                        if (job.isEmpty()) continue;
                        works.merge(job.get().house(), 1, Integer::sum);
                        var box = p.getBoundingBox();
                        h.assertTrue(box.minX() >= origin.getX() - 80 && box.maxX() <= origin.getX() + 80
                            && box.minZ() >= origin.getZ() - 80 && box.maxZ() <= origin.getZ() + 80 && box.maxY() <= origin.getY() + 16,
                            name + " leaves the island at " + kind + " size " + size + " seed " + seed);
                        for (var other : pieces)
                            h.assertTrue(other == piece || !other.getBoundingBox().intersects(box),
                                name + " overlaps " + ((PoolElementStructurePiece) other).getElement() + " at " + kind + " size " + size + " seed " + seed);
                    }
                    h.assertTrue(works.size() == VillageJobs.WORKS.size() && works.values().stream().allMatch(n -> n == 1),
                        kind + " size " + size + " seed " + seed + " built the works quarter as " + works);
                    villages++;
                }
            }
        }
        LogUtils.getLogger().info("VILLAGE_WORKS layouts: {} villages, every works building once in each, {} works road pieces", villages, streets);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void newSavedAndCuredMasterSawyersSellTimberWithoutRerollingTrades(GameTestHelper h) {
        var resident = EntityType.VILLAGER.create(h.getLevel());
        var sawyer = VillageJobs.SAWYER.profession().get();
        resident.setVillagerData(resident.getVillagerData().setProfession(sawyer).setLevel(5));
        var timber = new ItemStack(Items.STRIPPED_OAK_LOG, 32);
        var retired = new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 4);
        boolean found = false;
        for (var listing : VillagerTrades.TRADES.get(sawyer).get(5)) {
            var offer = listing.getOffer(resident, h.getLevel().random);
            h.assertFalse(offer.getResult().is(retired.getItem()), "new Sawyer still sells finished conduits");
            if (ItemStack.matches(offer.getResult(), timber) && offer.getBaseCostA().is(Items.EMERALD)
                    && offer.getBaseCostA().getCount() == 5 && offer.getMaxUses() == 4) found = true;
        }
        h.assertTrue(found, "missing the master timber bundle");
        var ops = resident.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var legacy = new MerchantOffer(new ItemCost(Items.EMERALD, 5), retired, 4, 20, .05f);
        var saved = (CompoundTag) MerchantOffer.CODEC.encodeStart(ops, legacy).getOrThrow();
        saved.putInt("uses", 3);
        saved.putInt("specialPrice", -2);
        saved.putInt("demand", 6);
        saved.putBoolean("rewardExp", false);
        var offers = resident.getOffers();
        offers.clear();
        offers.add(MerchantOffer.CODEC.parse(ops, saved).getOrThrow());
        var neighbor = new MerchantOffer(new ItemCost(Items.EMERALD), new ItemStack(Items.OAK_PLANKS, 16), 16, 1, .05f);
        offers.add(neighbor);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(resident, h.getLevel(), true));
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(resident, h.getLevel(), true));
        h.assertTrue(offers.size() == 2 && offers.get(1) == neighbor && ItemStack.matches(offers.getFirst().getResult(), timber),
                "repeat load rerolled a neighboring trade or exposed the legacy conduit parcel");
        var after = (CompoundTag) MerchantOffer.CODEC.encodeStart(ops, offers.getFirst()).getOrThrow();
        saved.put("sell", timber.save(resident.registryAccess()));
        h.assertTrue(saved.equals(after), "migration changed demand, discount, uses or rewards");
        offers.set(0, legacy);
        var zombie = EntityType.ZOMBIE_VILLAGER.create(h.getLevel());
        NeoForge.EVENT_BUS.post(new LivingConversionEvent.Post(zombie, resident));
        h.assertTrue(ItemStack.matches(offers.getFirst().getResult(), timber), "curing recovered retired stock");
        zombie.discard();
        resident.discard();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void worksSpecialistsTradeAtAllFiveLevelsAndHoldTheirOwnSites(GameTestHelper h) {
        var resident = EntityType.VILLAGER.create(h.getLevel());
        for (var job : VillageJobs.WORKS) {
            var stock = VillagerTrades.TRADES.get(job.profession().get());
            h.assertTrue(stock != null, "missing trades for " + job.profession().getId());
            for (int level = 1; level <= 5; level++) {
                var listings = stock.get(level);
                h.assertTrue(listings != null && listings.length > 0, "empty merchant level " + level + " for " + job.house());
                for (var listing : listings) {
                    var offer = listing.getOffer(resident, h.getLevel().random);
                    h.assertTrue(offer != null && !offer.getResult().isEmpty() && !offer.getBaseCostA().isEmpty(),
                        "unresolved item in " + job.house() + " merchant level " + level);
                }
            }
            var poi = PoiTypes.forState(job.site().get().defaultBlockState()).orElseThrow();
            var profession = job.profession().get();
            h.assertTrue(profession.heldJobSite().test(poi) && profession.acquirableJobSite().test(poi), job.house() + " site does not employ its profession");
            h.assertTrue(poi.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), "unemployed villagers cannot take a " + job.site().getId());
            for (var other : VillageJobs.EVERY)
                if (other != job) h.assertFalse(other.profession().get().heldJobSite().test(poi), other.profession().getId() + " also works at " + job.site().getId());
        }
        resident.discard();
        h.succeed();
    }
}
