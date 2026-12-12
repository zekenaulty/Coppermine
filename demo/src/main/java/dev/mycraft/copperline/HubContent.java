package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Copperline Hub world type, for servers (and single player). The Overworld is a protected plaza floating in the
 * void; three gates found a home for the player's team in one of three home dimensions (Sky Islands, Stone Block,
 * Ocean World). Each team gets its own homestead on a plot far from every other, and a Hub Gate there leads back.
 * Death and beds return players to their home, not the hub.
 */
@EventBusSubscriber(modid="mycraft")
public final class HubContent {
    private HubContent(){}
    /** Home worlds. Every team's plot sits {@link #SPACING} blocks from the next, so neighbours never meet by accident. */
    public enum Home{
        SKY(WorldStarts.Kind.SKY,"home_sky"),STONE(WorldStarts.Kind.STONE,"home_stone"),OCEAN(WorldStarts.Kind.OCEAN,"home_ocean");
        public final WorldStarts.Kind kind;public final ResourceKey<Level> dimension;
        Home(WorldStarts.Kind kind,String id){this.kind=kind;this.dimension=ResourceKey.create(Registries.DIMENSION,Copperline.id(id));}
        public static Home of(ResourceKey<Level> dimension){for(var h:values())if(h.dimension==dimension)return h;return null;}
    }
    public static final int SPACING=4096,ROW=32;
    /** Where a plot's homestead stands. Plots fill rows of {@link #ROW}, starting one step from the origin. */
    public static BlockPos plot(int index){
        return new BlockPos((1+index%ROW)*SPACING,WorldStarts.START_Y,(index/ROW)*SPACING);
    }

    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"mycraft");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    private static BlockBehaviour.Properties gate(Block look){return BlockBehaviour.Properties.ofFullCopy(look).strength(-1f,3_600_000f).lightLevel(s->12).noLootTable();}
    public static final DeferredHolder<Block,GateBlock> SKY_GATE=BLOCKS.register("sky_gate",()->new GateBlock(gate(Blocks.CALCITE),Home.SKY));
    public static final DeferredHolder<Block,GateBlock> STONE_GATE=BLOCKS.register("stone_gate",()->new GateBlock(gate(Blocks.STONE_BRICKS),Home.STONE));
    public static final DeferredHolder<Block,GateBlock> OCEAN_GATE=BLOCKS.register("ocean_gate",()->new GateBlock(gate(Blocks.PRISMARINE),Home.OCEAN));
    public static final DeferredHolder<Block,GateBlock> HUB_GATE=BLOCKS.register("hub_gate",()->new GateBlock(gate(Blocks.CRYING_OBSIDIAN),null));
    static{
        for(var b:List.of(SKY_GATE,STONE_GATE,OCEAN_GATE,HUB_GATE))ITEMS.register(b.getId().getPath(),()->new BlockItem(b.get(),new Item.Properties()));
    }
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.OP_BLOCKS&&e.hasPermissions())for(var b:List.of(SKY_GATE,STONE_GATE,OCEAN_GATE,HUB_GATE))e.accept(b.get());
        });
    }
    public static GateBlock gateFor(Home home){return home==null?HUB_GATE.get():switch(home){case SKY->SKY_GATE.get();case STONE->STONE_GATE.get();case OCEAN->OCEAN_GATE.get();};}

    // ---------------- which world is this ----------------
    /** A Copperline Hub world: its Overworld is the empty void preset with the void biome. */
    public static boolean isHubWorld(MinecraftServer server){return server!=null&&isHub(server.overworld());}
    public static boolean isHub(Level level){
        if(!(level instanceof ServerLevel sl)||sl.dimension()!=Level.OVERWORLD)return false;
        return sl.getChunkSource().getGenerator() instanceof FlatLevelSource flat&&flat.settings().getLayersInfo().isEmpty()
            &&flat.settings().getBiome().is(Biomes.THE_VOID);
    }

    // ---------------- homes ----------------
    public record Homestead(Home home,BlockPos pos){}
    /** Which homes exist and how many plots each home world has handed out. Kept with the Overworld's data. */
    public static final class Registry extends SavedData {
        private final Map<UUID,Homestead> homes=new LinkedHashMap<>();
        private final int[] next=new int[Home.values().length];
        public static Registry of(MinecraftServer server){
            return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Registry::new,Registry::load,null),"mycraft_homes");
        }
        public Homestead get(UUID owner){return homes.get(owner);}
        public int founded(Home home){return next[home.ordinal()];}
        /** Claims the next free plot in {@code home} for {@code owner}. */
        public Homestead claim(UUID owner,Home home){
            var h=new Homestead(home,plot(next[home.ordinal()]++));homes.put(owner,h);setDirty();return h;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider r){
            var list=new ListTag();
            homes.forEach((id,h)->{var e=new CompoundTag();e.putUUID("Owner",id);e.putString("Home",h.home().name());e.putLong("Pos",h.pos().asLong());list.add(e);});
            t.put("Homes",list);t.putIntArray("Next",next.clone());return t;
        }
        static Registry load(CompoundTag t,HolderLookup.Provider r){
            var reg=new Registry();
            for(var tag:t.getList("Homes",10)){
                var e=(CompoundTag)tag;
                try{reg.homes.put(e.getUUID("Owner"),new Homestead(Home.valueOf(e.getString("Home")),BlockPos.of(e.getLong("Pos"))));}catch(IllegalArgumentException ignored){}
            }
            var n=t.getIntArray("Next");for(int i=0;i<Math.min(n.length,reg.next.length);i++)reg.next[i]=n[i];
            return reg;
        }
    }
    /** The home owner a player belongs to: their FTB team, so a party shares one homestead; otherwise the player. */
    public static UUID owner(ServerPlayer player){
        if(ModList.get()!=null&&ModList.get().isLoaded("ftbteams")){
            try{
                var team=dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager().getTeamForPlayer(player);
                if(team.isPresent())return team.get().getId();
            }catch(RuntimeException|LinkageError ignored){} // teams not ready yet: fall back to the player
        }
        return player.getUUID();
    }
    public static Homestead homeOf(ServerPlayer player){
        var reg=Registry.of(player.server);var h=reg.get(owner(player));return h!=null?h:reg.get(player.getUUID());
    }

    /**
     * Founds {@code home} for the player's team (or finds the one they have) and takes them there. The homestead
     * is the same start the single-world types get, plus a Hub Gate beside the spawn.
     */
    public static boolean goHome(ServerPlayer player,Home wanted){
        var existing=homeOf(player);var reg=Registry.of(player.server);
        Homestead h=existing;boolean founded=false;
        if(h==null){
            var level=player.server.getLevel(wanted.dimension);if(level==null)return false;
            h=reg.claim(owner(player),wanted);
            found(level,h.pos(),wanted);founded=true;
        }
        var level=player.server.getLevel(h.home().dimension);if(level==null)return false;
        player.setRespawnPosition(h.home().dimension,h.pos(),0f,true,false);
        player.changeDimension(new DimensionTransition(level,Vec3.atBottomCenterOf(h.pos()),Vec3.ZERO,0f,0f,DimensionTransition.PLAY_PORTAL_SOUND));
        var where=Component.translatable("dimension.mycraft."+h.home().dimension.location().getPath());
        player.displayClientMessage(founded?Component.translatable("message.mycraft.home_gate.founded",where)
            :h.home()==wanted?Component.translatable("message.mycraft.home_gate.home"):Component.translatable("message.mycraft.home_gate.other",where),false);
        return true;
    }
    /** Builds a homestead at {@code pos} and its way back to the hub. */
    public static BlockPos found(ServerLevel level,BlockPos pos,Home home){
        var spawn=WorldStarts.build(level,pos,home.kind);
        level.setBlockAndUpdate(spawn.offset(StartBuilder.HUB_GATE),HUB_GATE.get().defaultBlockState());
        return spawn;
    }
    public static void goToHub(ServerPlayer player){
        var hub=player.server.overworld();var spawn=hub.getSharedSpawnPos();
        player.changeDimension(new DimensionTransition(hub,Vec3.atBottomCenterOf(spawn),Vec3.ZERO,0f,0f,DimensionTransition.PLAY_PORTAL_SOUND));
        player.displayClientMessage(Component.translatable("message.mycraft.home_gate.hub"),true);
    }

    public static final class GateBlock extends Block {
        private static final MapCodec<GateBlock> CODEC=simpleCodec(p->new GateBlock(p,null));
        public final Home home;
        public GateBlock(Properties p,Home home){super(p);this.home=home;}
        @Override protected MapCodec<? extends Block> codec(){return CODEC;}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
            if(level.isClientSide)return InteractionResult.SUCCESS;
            if(!(player instanceof ServerPlayer sp))return InteractionResult.PASS;
            if(!isHubWorld(sp.server)){sp.displayClientMessage(Component.translatable("message.mycraft.home_gate.no_hub"),true);return InteractionResult.CONSUME;}
            if(home==null)goToHub(sp);else goHome(sp,home);
            return InteractionResult.CONSUME;
        }
    }

    // ---------------- a protected hub ----------------
    /** Builders (operators in creative) may change the hub; nobody else can. */
    static boolean guarded(Player player,Level level){
        return isHub(level)&&!(player.isCreative()&&player.hasPermissions(2));
    }
    private static void deny(Player player){if(player instanceof ServerPlayer sp)sp.displayClientMessage(Component.translatable("message.mycraft.hub.protected"),true);}
    @SubscribeEvent static void noBreaking(BlockEvent.BreakEvent e){if(e.getLevel() instanceof Level l&&guarded(e.getPlayer(),l)){e.setCanceled(true);deny(e.getPlayer());}}
    @SubscribeEvent static void noPlacing(BlockEvent.EntityPlaceEvent e){if(e.getEntity() instanceof Player p&&e.getLevel() instanceof Level l&&guarded(p,l)){e.setCanceled(true);deny(p);}}
    @SubscribeEvent static void noItemsOnBlocks(PlayerInteractEvent.RightClickBlock e){
        // Gates and doors work; buckets, flint and steel and the like do not.
        if(!e.getLevel().isClientSide&&guarded(e.getEntity(),e.getLevel())&&!e.getItemStack().isEmpty())e.setUseItem(TriState.FALSE);
    }
    @SubscribeEvent static void noScooping(PlayerInteractEvent.RightClickItem e){
        // Buckets and boats aim at fluids, not blocks: the fountain stays full and nothing floats off.
        var item=e.getItemStack().getItem();
        if(!e.getLevel().isClientSide&&(item instanceof BucketItem||item instanceof BoatItem)&&guarded(e.getEntity(),e.getLevel())){e.setCanceled(true);deny(e.getEntity());}
    }
    @SubscribeEvent static void noHarm(LivingIncomingDamageEvent e){if(e.getEntity() instanceof Player&&isHub(e.getEntity().level()))e.setCanceled(true);}
    @SubscribeEvent static void noBlasts(ExplosionEvent.Detonate e){if(isHub(e.getLevel()))e.getAffectedBlocks().clear();}
    @SubscribeEvent static void catchFallers(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.tickCount%10!=0||p.getY()>WorldStarts.START_Y-24||!isHub(p.level()))return;
        var spawn=p.serverLevel().getSharedSpawnPos();p.fallDistance=0;
        p.teleportTo(p.serverLevel(),spawn.getX()+0.5,spawn.getY(),spawn.getZ()+0.5,p.getYRot(),p.getXRot());
    }
}
