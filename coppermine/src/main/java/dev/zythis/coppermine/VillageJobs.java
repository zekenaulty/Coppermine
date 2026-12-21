package dev.zythis.coppermine;

import com.google.common.collect.ImmutableSet;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerData;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Copperline village jobs. Each one lives in a vanilla village house retrofitted around a small Create line,
 * built by {@code scripts/village_jobs.py}, and works at its own job site block in that house.
 */
final class VillageJobs {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<PoiType> SITES = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, "coppermine");
    private static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, "coppermine");

    /** A job: its house template, its job site block and item, the site's point of interest and the profession. */
    record Job(String house, DeferredHolder<Block, Block> site, DeferredHolder<Item, BlockItem> item,
               DeferredHolder<PoiType, PoiType> poi, DeferredHolder<VillagerProfession, VillagerProfession> profession,
               String folder) {
        ResourceLocation template() { return ResourceLocation.fromNamespaceAndPath("coppermine", folder + house); }
    }

    /** Cobblestone generator, drill and millstone: a barrel of sand. */
    static final Job MILLER = job("miller", "sand_mill", "millers_quern", Blocks.GRINDSTONE,
        Block.box(1, 0, 1, 15, 14, 15), SoundEvents.VILLAGER_WORK_MASON);
    /** A fan through a water basin onto a depot: washing for whatever a player sets down. */
    static final Job WASHER = job("washer", "washhouse", "wash_tub", Blocks.BARREL,
        Block.box(1, 0, 1, 15, 11, 15), SoundEvents.VILLAGER_WORK_FISHERMAN);
    /** A fan through the forge's lava onto a depot: bulk blasting. */
    static final Job SMELTER = job("smelter", "blast_house", "casting_bench", Blocks.SMOOTH_STONE,
        Block.box(0, 0, 0, 16, 14, 16), SoundEvents.VILLAGER_WORK_ARMORER);
    /** Two ordinary crushing wheels turn gravel into the fines used by the washhouse and forge. */
    static final Job CRUSHER = job("crusher", "crushing_house", "crushers_anvil", Blocks.STONECUTTER,
        Block.box(1, 0, 1, 15, 16, 15), SoundEvents.VILLAGER_WORK_MASON);
    /** The village's first metal sheets come from a water-powered press above a depot. */
    static final Job PRESSWRIGHT = job("presswright", "pressing_house", "presswrights_bench", Blocks.SMITHING_TABLE,
        Block.box(0, 0, 0, 16, 16, 16), SoundEvents.VILLAGER_WORK_TOOLSMITH);
    static final List<Job> ALL = List.of(MILLER, WASHER, SMELTER, CRUSHER, PRESSWRIGHT);

    // The works quarter: whole production lines of the pack's own design, built by scripts/village_works.py.
    /** A tree pot feeds a barker and a plank saw: shaved logs on the shelf, planks in the barrel. */
    static final Job SAWYER = works("sawyer", "lumber_mill", "sawbench", Blocks.OAK_PLANKS,
        Block.box(0, 0, 2, 16, 13, 14), SoundEvents.VILLAGER_WORK_FLETCHER);
    /** A mill tower grinds generated cobblestone down to iron fines, and a fan washes them into grain. */
    static final Job ORE_DRESSER = works("ore_dresser", "dressing_works", "dressers_buddle", Blocks.SMOOTH_STONE,
        Block.box(0, 0, 0, 16, 10, 16), SoundEvents.VILLAGER_WORK_MASON);
    static final List<Job> WORKS = List.of(SAWYER, ORE_DRESSER);
    /** Every Copperline profession, house and works alike. */
    static final List<Job> EVERY = java.util.stream.Stream.concat(ALL.stream(), WORKS.stream()).toList();

    private VillageJobs() {}

    private static Job works(String name, String house, String siteName, Block like, VoxelShape shape, SoundEvent sound) {
        return job(name, house, siteName, like, shape, sound, "village/works/");
    }

    private static Job job(String name, String house, String siteName, Block like, VoxelShape shape, SoundEvent sound) {
        return job(name, house, siteName, like, shape, sound, "village/jobs/");
    }

    private static Job job(String name, String house, String siteName, Block like, VoxelShape shape, SoundEvent sound, String folder) {
        DeferredHolder<Block, Block> site = BLOCKS.register(siteName, () -> new Block(BlockBehaviour.Properties.ofFullCopy(like).noOcclusion()) {
            @Override
            protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
                return shape;
            }
        });
        var item = ITEMS.register(siteName, () -> new BlockItem(site.get(), new Item.Properties()));
        var poi = SITES.register(siteName, () -> new PoiType(Set.copyOf(site.get().getStateDefinition().getPossibleStates()), 1, 1));
        var profession = PROFESSIONS.register(name, () -> new VillagerProfession("coppermine:" + name,
            holder -> holder.is(poi.getKey()), holder -> holder.is(poi.getKey()), ImmutableSet.of(), ImmutableSet.of(), sound));
        return new Job(house, site, item, poi, profession, folder);
    }

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        SITES.register(bus);
        PROFESSIONS.register(bus);
        bus.addListener(VillageJobs::creative);
        NeoForge.EVENT_BUS.addListener(VillageJobs::trades);
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> updateSawyer(e.getEntity()));
        // A cured villager joins before its profession and persisted offers are restored.
        NeoForge.EVENT_BUS.addListener((LivingConversionEvent.Post e) -> updateSawyer(e.getOutcome()));
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) for (var job : EVERY) event.accept(job.item().get());
    }

    private static Item coppermine(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("coppermine", id));
    }

    private static VillagerTrades.ItemListing exchange(ItemLike input, int cost, ItemLike output, int count, int uses, int xp) {
        return (trader, random) -> new MerchantOffer(new ItemCost(input, cost), new ItemStack(output, count), uses, xp, .05f);
    }

    private static final int TIMBER_PARCEL = 32;

    /** A resident's saved stock is shared by every buyer and survives profile changes. */
    private static void updateSawyer(Entity entity) {
        if (!(entity instanceof Villager villager) || villager.level().isClientSide()
                || villager.getVillagerData().getProfession() != SAWYER.profession().get()
                || villager.getVillagerData().getLevel() != VillagerData.MAX_VILLAGER_LEVEL) return;
        var retired = new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 4);
        var offers = villager.getOffers();
        for (int index = 0; index < offers.size(); index++) {
            var offer = offers.get(index);
            if (offer.getBaseCostA().is(Items.EMERALD) && offer.getBaseCostA().getCount() == 5
                    && offer.getCostB().isEmpty() && ItemStack.matches(offer.getResult(), retired))
                offers.set(index, VillageCommissions.replaceResult(villager, offer, new ItemStack(Items.STRIPPED_OAK_LOG, TIMBER_PARCEL)));
        }
    }

    private static void trades(VillagerTradesEvent event) {
        var tiers = event.getTrades();
        if (event.getType() == MILLER.profession().get()) {
            tiers.get(1).add(exchange(Items.COBBLESTONE, 24, Items.EMERALD, 1, 16, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.SAND, 12, 12, 1));
            tiers.get(2).add(exchange(Items.WHEAT, 20, Items.EMERALD, 1, 16, 10));
            tiers.get(2).add(exchange(Items.EMERALD, 3, AllBlocks.MILLSTONE.get(), 1, 6, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 2, Items.GRAVEL, 8, 10, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, MILLER.item().get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 6, AllBlocks.MECHANICAL_DRILL.get(), 1, 3, 20));
        } else if (event.getType() == WASHER.profession().get()) {
            tiers.get(1).add(exchange(Items.GRAVEL, 10, Items.EMERALD, 1, 12, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.CLAY_BALL, 6, 12, 1));
            tiers.get(2).add(exchange(Items.EMERALD, 3, AllBlocks.ENCASED_FAN.get(), 1, 6, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 2, coppermine("washed_iron_grain"), 6, 8, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, WASHER.item().get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 5, coppermine("washed_gold_grain"), 6, 4, 20));
        } else if (event.getType() == SMELTER.profession().get()) {
            tiers.get(1).add(exchange(Items.COAL, 15, Items.EMERALD, 1, 16, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.GLASS, 8, 12, 1));
            tiers.get(2).add(exchange(Items.EMERALD, 2, AllBlocks.DEPOT.get(), 1, 8, 5));
            tiers.get(2).add(exchange(Items.EMERALD, 1, Items.BRICK, 10, 12, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 3, Items.IRON_INGOT, 2, 8, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, SMELTER.item().get(), 1, 4, 15));
            tiers.get(5).add((trader, random) -> new MerchantOffer(new ItemCost(Items.EMERALD, 4), Optional.of(new ItemCost(Items.BUCKET, 1)),
                new ItemStack(Items.LAVA_BUCKET), 4, 20, .05f));
        } else if (event.getType() == CRUSHER.profession().get()) {
            tiers.get(1).add(exchange(Items.GRAVEL, 16, Items.EMERALD, 1, 12, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.FLINT, 4, 12, 1));
            tiers.get(2).add(exchange(Items.EMERALD, 2, coppermine("iron_fines"), 6, 10, 5));
            tiers.get(2).add(exchange(Items.EMERALD, 2, coppermine("copper_fines"), 6, 10, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 2, coppermine("zinc_fines"), 6, 8, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, CRUSHER.item().get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 3, AllBlocks.CHUTE.get(), 4, 6, 20));
        } else if (event.getType() == PRESSWRIGHT.profession().get()) {
            tiers.get(1).add(exchange(Items.COPPER_INGOT, 12, Items.EMERALD, 1, 12, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 2, AllItems.COPPER_SHEET.get(), 3, 12, 1));
            tiers.get(2).add(exchange(Items.IRON_INGOT, 8, Items.EMERALD, 1, 10, 10));
            tiers.get(2).add(exchange(Items.EMERALD, 2, AllItems.IRON_SHEET.get(), 2, 10, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 3, AllBlocks.DEPOT.get(), 1, 8, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, PRESSWRIGHT.item().get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 3, AllItems.GOLDEN_SHEET.get(), 2, 6, 20));
        } else if (event.getType() == SAWYER.profession().get()) {
            tiers.get(1).add(exchange(Items.OAK_LOG, 16, Items.EMERALD, 1, 16, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.OAK_PLANKS, 16, 16, 1));
            tiers.get(2).add(exchange(Items.EMERALD, 1, Items.STRIPPED_OAK_LOG, 6, 12, 5));
            tiers.get(2).add(exchange(Items.OAK_SAPLING, 8, Items.EMERALD, 1, 12, 10));
            tiers.get(3).add(exchange(Items.EMERALD, 4, coppermine("tree_pot"), 1, 4, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, SAWYER.item().get(), 1, 4, 15));
            tiers.get(4).add(exchange(Items.EMERALD, 5, AllBlocks.MECHANICAL_SAW.get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 5, Items.STRIPPED_OAK_LOG, TIMBER_PARCEL, 4, 20));
        } else if (event.getType() == ORE_DRESSER.profession().get()) {
            tiers.get(1).add(exchange(Items.COBBLESTONE, 24, Items.EMERALD, 1, 16, 2));
            tiers.get(1).add(exchange(Items.EMERALD, 1, Items.FLINT, 4, 12, 1));
            tiers.get(2).add(exchange(Items.EMERALD, 2, coppermine("iron_fines"), 6, 10, 5));
            tiers.get(2).add(exchange(Items.EMERALD, 3, AllBlocks.MILLSTONE.get(), 1, 6, 5));
            tiers.get(3).add(exchange(Items.EMERALD, 2, coppermine("washed_iron_grain"), 6, 8, 10));
            tiers.get(3).add(exchange(Items.EMERALD, 2, coppermine("coal_dust"), 6, 8, 10));
            tiers.get(4).add(exchange(Items.EMERALD, 4, ORE_DRESSER.item().get(), 1, 4, 15));
            tiers.get(5).add(exchange(Items.EMERALD, 4, coppermine("washed_copper_grain"), 6, 4, 20));
            tiers.get(5).add(exchange(Items.EMERALD, 4, coppermine("washed_zinc_grain"), 6, 4, 20));
        }
    }
}
