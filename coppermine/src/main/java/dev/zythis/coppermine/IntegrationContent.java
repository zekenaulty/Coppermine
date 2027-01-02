package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.FTBChunksTags;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftbchunks.integration.PermissionsHelper;
import dev.ftb.mods.ftbchunks.util.DimensionFilter;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IntegrationContent {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"coppermine");
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"coppermine");
    private static final DeferredRegister<RecipeType<?>> TYPES=DeferredRegister.create(Registries.RECIPE_TYPE,"coppermine");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"coppermine");
    public static final DeferredHolder<Block,IntegratedKilnBlock> KILN=BLOCKS.register("integrated_kiln",()->
            new IntegratedKilnBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.FURNACE).noOcclusion()
                    .lightLevel(s->s.getValue(BlockStateProperties.LIT)?13:0)));
    public static final DeferredHolder<Block,FreightStationBlock> STATION=BLOCKS.register("freight_station",()->
            new FreightStationBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).noOcclusion().sound(SoundType.COPPER)));
    public static final DeferredHolder<Item,BlockItem> KILN_ITEM=ITEMS.register("integrated_kiln",()->new PackedWorkshop.WorkshopItem(KILN.get(),new Item.Properties()));
    public static final DeferredHolder<Item,BlockItem> STATION_ITEM=ITEMS.register("freight_station",()->new BlockItem(STATION.get(),new Item.Properties()));
    public static final DeferredHolder<Item,Item> LINER=ITEMS.register("kiln_liner",()->new Item(new Item.Properties()));
    public static final DeferredHolder<Item,StationModule.ModuleItem> TRANSIT_NODE=ITEMS.register("transit_node",()->new StationModule.ModuleItem(StationModule.TRANSIT));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<IntegratedKilnEntity>> KILN_ENTITY=ENTITIES.register("integrated_kiln",()->
            BlockEntityType.Builder.of(IntegratedKilnEntity::new,KILN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<FreightStationEntity>> STATION_ENTITY=ENTITIES.register("freight_station",()->
            BlockEntityType.Builder.of(FreightStationEntity::new,STATION.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<IntegratedKilnMenu>> KILN_MENU=MENUS.register("integrated_kiln",()->
            IMenuTypeExtension.create(IntegratedKilnMenu::new));
    public static final DeferredHolder<RecipeType<?>,RecipeType<CraftingRecipe>> PLANS=TYPES.register("integration",()->
            RecipeType.simple(Copperline.id("integration")));
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<IntegrationPlan>> PLAN_SERIALIZER=SERIALIZERS.register("integration",IntegrationPlan.Serializer::new);
    public static final DeferredHolder<RecipeType<?>,RecipeType<SiftingRecipe>> SIFTING=TYPES.register("refinery_sifting",()->RecipeType.simple(Copperline.id("refinery_sifting")));
    public static final DeferredHolder<RecipeSerializer<?>,RecipeSerializer<SiftingRecipe>> SIFTING_SERIALIZER=SERIALIZERS.register("refinery_sifting",SiftingRecipe.Serializer::new);
    private IntegrationContent(){}
    static boolean mayModify(ServerPlayer p,BlockPos pos,InteractionHand hand){
        var claims=FTBChunksAPI.api();
        return !HubContent.guarded(p,p.level())&&p.mayBuild()&&!p.isSpectator()&&p.serverLevel().mayInteract(p,pos)
                && (!claims.isManagerLoaded()||!claims.getManager().shouldPreventInteraction(p,hand,pos,Protection.EDIT_AND_INTERACT_BLOCK,null));
    }
    /** FTB Chunks 2101.1.24 reads the actor's world for the claim, wilderness rule and block tag.
     * For an online companion owner away from a loaded forge, resolve all three at the worksite. */
    static boolean mayWorkAt(ServerPlayer owner, ServerLevel level, BlockPos pos) {
        if (!GolemOperator.ticking(level, pos) || !FTBChunksAPI.api().isManagerLoaded()
                || !GolemOperator.ownerAccess(owner, level, pos)) return false;
        if (owner.serverLevel() == level) return mayModify(owner, pos, InteractionHand.MAIN_HAND);
        if (!level.isLoaded(pos) || HubContent.guarded(owner, level) || !owner.mayBuild()
                || owner.isSpectator() || !level.mayInteract(owner, pos)) return false;
        var api = FTBChunksAPI.api();
        if (FTBChunksWorldConfig.DISABLE_PROTECTION.get()) return true;
        if (!api.isManagerLoaded()) return false;
        var manager = api.getManager();
        if (manager.getBypassProtection(owner.getUUID())) return true;
        var claim = manager.getChunk(new ChunkDimPos(level, pos));
        if (claim == null && !DimensionFilter.isNoWildernessDimension(level.dimension())
                && !PermissionsHelper.getNoWilderness(owner, FTBChunksWorldConfig.NO_WILDERNESS.get())) return true;
        return level.getBlockState(pos).is(FTBChunksTags.Blocks.INTERACT_WHITELIST_TAG)
                || claim != null && claim.getTeamData().canPlayerUse(owner, FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE);
    }
    /**
     * What {@link #mayModify} would answer, without FTB's side effects: its check tells the player that a claim stopped them
     * and logs the attempt, which is right for a click and wrong for a preview (#222). For real players only.
     */
    static boolean mightModify(ServerPlayer p,BlockPos pos,InteractionHand hand){
        if(HubContent.guarded(p,p.level())||!p.mayBuild()||p.isSpectator()||!p.serverLevel().mayInteract(p,pos))return false;
        return previewClaim(p, pos, hand, Protection.EDIT_AND_INTERACT_BLOCK);
    }

    /** Silent part of the pinned FTB Chunks decision. Use the policy for the actual interaction. */
    static boolean previewClaim(ServerPlayer p, BlockPos pos, InteractionHand hand, Protection protection) {
        var claims=FTBChunksAPI.api();
        if(!claims.isManagerLoaded()||FTBChunksWorldConfig.DISABLE_PROTECTION.get()||claims.getManager().getBypassProtection(p.getUUID()))return true;
        var claim=claims.getManager().getChunk(new ChunkDimPos(p.level(),pos));
        if(claim==null&&!FTBChunksWorldConfig.noWilderness(p))return true;
        // Neither allowed nor denied outright means FTB stops the player.
        var policy=protection.getProtectionPolicy(p,pos,hand,claim,null);
        return policy.isOverride()&&!policy.shouldPreventInteraction();
    }
    static void register(IEventBus bus){
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus); TYPES.register(bus); SERIALIZERS.register(bus);
        bus.addListener(IntegrationContent::capabilities); bus.addListener(IntegrationContent::creative);
    }
    private static void capabilities(RegisterCapabilitiesEvent event){
        // An unsided query followed the top face before side settings existed. It still obeys that face's role.
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,KILN_ENTITY.get(),
                (be,side)->new KilnItemPort(be,side==null?Direction.UP:side));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,STATION_ENTITY.get(),(be,side)->new InvWrapper(be));
    }
    private static void creative(BuildCreativeModeTabContentsEvent event){
        if(event.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS){event.accept(KILN_ITEM.get());event.accept(STATION_ITEM.get());event.accept(LINER.get());event.accept(TRANSIT_NODE.get());}
    }
}
