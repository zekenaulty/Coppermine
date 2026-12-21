package dev.zythis.coppermine;

import com.google.common.collect.ImmutableSet;
import com.simibubi.create.AllBlocks;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A native restocking trade profession at the vise in an expedition village. */
final class LineFitter {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "coppermine");
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "coppermine");
    private static final DeferredRegister<PoiType> SITES = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, "coppermine");
    private static final DeferredRegister<VillagerProfession> JOBS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, "coppermine");
    static final DeferredHolder<Block, Block> VISE = BLOCKS.register("fitters_vise", () -> new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.SMITHING_TABLE).noOcclusion()));
    private static final DeferredHolder<Item, BlockItem> VISE_ITEM = ITEMS.register("fitters_vise", () -> new BlockItem(VISE.get(), new Item.Properties()));
    static final DeferredHolder<PoiType, PoiType> SITE = SITES.register("fitters_vise",
        () -> new PoiType(Set.copyOf(VISE.get().getStateDefinition().getPossibleStates()), 1, 1));
    static final DeferredHolder<VillagerProfession, VillagerProfession> JOB = JOBS.register("line_fitter", () ->
        new VillagerProfession("coppermine:line_fitter", site -> site.is(SITE.getKey()), site -> site.is(SITE.getKey()),
            ImmutableSet.of(), ImmutableSet.of(), SoundEvents.VILLAGER_WORK_TOOLSMITH));

    static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        SITES.register(bus);
        JOBS.register(bus);
        NeoForge.EVENT_BUS.addListener(LineFitter::trades);
    }

    private static VillagerTrades.ItemListing exchange(ItemLike input, int cost, ItemLike output, int count, int uses, int xp) {
        return (trader, random) -> new MerchantOffer(new ItemCost(input, cost), new ItemStack(output, count), uses, xp, .05f);
    }

    private static void trades(VillagerTradesEvent event) {
        if (event.getType() != JOB.get()) return;
        var tiers = event.getTrades();
        tiers.get(1).add(exchange(Items.FLINT, 12, Items.EMERALD, 1, 12, 2));
        tiers.get(1).add(exchange(Items.EMERALD, 1, AllBlocks.SHAFT.get(), 4, 12, 2));
        tiers.get(2).add(exchange(Items.COPPER_INGOT, 12, Items.EMERALD, 1, 10, 10));
        tiers.get(2).add(exchange(Items.EMERALD, 2, AllBlocks.COGWHEEL.get(), 4, 10, 5));
        tiers.get(3).add(exchange(Items.EMERALD, 4, AllBlocks.GEARBOX.get(), 1, 6, 10));
        tiers.get(4).add(exchange(Items.EMERALD, 6, VISE_ITEM.get(), 1, 4, 15));
        tiers.get(5).add(exchange(Items.EMERALD, 10, ToolmakingContent.COUNTERWEIGHT_GRIP.get(), 1, 3, 20));
    }
}
