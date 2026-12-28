package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.commands.Commands;
import net.minecraft.ChatFormatting;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.bus.api.EventPriority;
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
 * void; its gates found homes for the player's team in Sky Islands, Stone Block, Ocean World or the Wilds.
 * Each team gets its own homestead on a plot far from every other, and a Hub Gate there leads back.
 * Death and beds return players to their home, not the hub.
 */
@EventBusSubscriber(modid="coppermine")
public final class HubContent {
    private HubContent(){}
    /** Home worlds. Every team's plot sits {@link #SPACING} blocks from the next, so neighbours never meet by accident. */
    public enum Home{
        SKY(WorldStarts.Kind.SKY,"home_sky"),STONE(WorldStarts.Kind.STONE,"home_stone"),OCEAN(WorldStarts.Kind.OCEAN,"home_ocean"),
        WILDS(WorldStarts.Kind.WILDS,"wilds");
        public final WorldStarts.Kind kind;public final ResourceKey<Level> dimension;
        Home(WorldStarts.Kind kind,String id){this.kind=kind;this.dimension=ResourceKey.create(Registries.DIMENSION,Copperline.id(id));}
        public static Home of(ResourceKey<Level> dimension){for(var h:values())if(h.dimension==dimension)return h;return null;}
    }
    public static final int SPACING=4096,ROW=32;
    /** Where a plot's homestead stands. Plots fill rows of {@link #ROW}, starting one step from the origin. */
    public static BlockPos plot(int index){
        return new BlockPos((1+index%ROW)*SPACING,WorldStarts.START_Y,(index/ROW)*SPACING);
    }

    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"coppermine");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"coppermine");
    private static BlockBehaviour.Properties gate(Block look){return BlockBehaviour.Properties.ofFullCopy(look).strength(8f,1200f).lightLevel(s->12);}
    public static final DeferredHolder<Block,GateBlock> SKY_GATE=BLOCKS.register("sky_gate",()->new GateBlock(gate(Blocks.CALCITE),Home.SKY));
    public static final DeferredHolder<Block,GateBlock> STONE_GATE=BLOCKS.register("stone_gate",()->new GateBlock(gate(Blocks.STONE_BRICKS),Home.STONE));
    public static final DeferredHolder<Block,GateBlock> OCEAN_GATE=BLOCKS.register("ocean_gate",()->new GateBlock(gate(Blocks.PRISMARINE),Home.OCEAN));
    public static final DeferredHolder<Block,GateBlock> WILDS_GATE=BLOCKS.register("wilds_home_gate",()->new GateBlock(gate(Blocks.MOSSY_STONE_BRICKS),Home.WILDS));
    public static final DeferredHolder<Block,GateBlock> HUB_GATE=BLOCKS.register("hub_gate",()->new GateBlock(gate(Blocks.CRYING_OBSIDIAN),null));
    static{
        for(var b:List.of(SKY_GATE,STONE_GATE,OCEAN_GATE,WILDS_GATE,HUB_GATE))ITEMS.register(b.getId().getPath(),()->new BlockItem(b.get(),new Item.Properties()){
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
                super.appendHoverText(stack,context,lines,flag);
                lines.add(Component.translatable("guide.coppermine.gate."+b.getId().getPath()).withStyle(ChatFormatting.AQUA));
            }
        });
    }
    public static final DeferredHolder<Item,Item> MANUAL=ITEMS.register("workshop_manual",()->new WorkshopManual.Book(new Item.Properties().stacksTo(1)
        .component(net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT,WorkshopManual.content())));
    public static void register(IEventBus bus){
        BLOCKS.register(bus);ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{
            if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)for(var b:List.of(SKY_GATE,STONE_GATE,OCEAN_GATE,WILDS_GATE,HUB_GATE))e.accept(b.get());
            if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)e.accept(MANUAL.get());
        });
    }
    public static GateBlock gateFor(Home home){return home==null?HUB_GATE.get():switch(home){case SKY->SKY_GATE.get();case STONE->STONE_GATE.get();case OCEAN->OCEAN_GATE.get();case WILDS->WILDS_GATE.get();};}

    // ---------------- which world is this ----------------
    /** A Copperline Hub world: its Overworld is the empty void preset with the void biome. */
    public static boolean isHubWorld(MinecraftServer server){return server!=null&&isHub(server.overworld());}
    public static boolean isHub(Level level){
        if(!(level instanceof ServerLevel sl)||sl.dimension()!=Level.OVERWORLD)return false;
        return sl.getChunkSource().getGenerator() instanceof FlatLevelSource flat&&flat.settings().getLayersInfo().isEmpty()
            &&flat.settings().getBiome().is(Biomes.THE_VOID);
    }
    /**
     * Something at {@code pos} is a Hub exhibit (#387): a Hub world's Overworld, in the chunk columns the server claims
     * for the exchange. Exhibits teach and give readings, but nothing there grants quests, lessons, mastery or skills.
     * Callers pass where the event happens, not where the player stands, so work elsewhere still counts.
     */
    public static boolean exhibit(Level level,BlockPos pos){return isHub(level)&&campus(pos);}
    /** The exchange's claimed chunk columns around the origin, at every height (see {@link ServerClaims#hubBounds()}). */
    static boolean campus(BlockPos pos){
        var area=ServerClaims.hubBounds();
        int x=pos.getX()>>4,z=pos.getZ()>>4;
        return x>=(net.minecraft.util.Mth.floor(area.minX)>>4)&&x<=(net.minecraft.util.Mth.floor(Math.nextDown(area.maxX))>>4)
            &&z>=(net.minecraft.util.Mth.floor(area.minZ)>>4)&&z<=(net.minecraft.util.Mth.floor(Math.nextDown(area.maxZ))>>4);
    }

    @SubscribeEvent static void addWildsGate(net.neoforged.neoforge.event.server.ServerStartedEvent event){
        var level=event.getServer().overworld();
        if(isHub(level))HubBuilder.addWildsGate(level,new BlockPos(0,WorldStarts.START_Y,0));
    }

    // ---------------- homes ----------------
    /** The building site stays put when the team changes its preferred arrival with /home set. */
    public record Homestead(Home home,BlockPos pos,BlockPos origin){
        public Homestead(Home home, BlockPos pos) { this(home, pos, pos); }

        public Homestead {
            pos = pos.immutable();
            origin = origin.immutable();
        }

        BlockPos arrivalAt(BlockPos destination) {
            return destination.offset(pos.subtract(origin));
        }

        boolean arrivalInside(BlockPos min, BlockPos max) {
            return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ()
                && pos.getY() > min.getY() && pos.getY() < max.getY();
        }
    }
    /** Snapshot the roster on the tick a home is built. Never grant a pair to a temporary login fallback. */
    record Founders(UUID owner,Set<UUID> members){
        static Optional<Founders> current(ServerPlayer player){
            if(player==null)return Optional.empty();
            if(!ModList.get().isLoaded("ftbteams"))
                return Optional.of(new Founders(player.getUUID(),Set.of(player.getUUID())));
            try{
                return dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager().getTeamForPlayer(player).map(team->{
                    var members=new HashSet<>(team.getMembers());
                    members.add(player.getUUID());
                    return new Founders(team.getId(),Set.copyOf(members));
                });
            }catch(RuntimeException|LinkageError notReady){
                return Optional.empty();
            }
        }
    }

    /** Which homes exist and how many plots each home world has handed out. Kept with the Overworld's data. */
    public static final class Registry extends SavedData {
        private final Map<UUID,EnumMap<Home,Homestead>> homes=new LinkedHashMap<>();
        private final Map<UUID,Home> active=new LinkedHashMap<>();
        private final Set<UUID> equipped=new LinkedHashSet<>();
        private final int[] next=new int[Home.values().length];
        public static Registry of(MinecraftServer server){
            return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Registry::new,Registry::load,null),"coppermine_homes");
        }
        public Homestead get(UUID owner){var kind=active.get(owner);return kind==null?null:get(owner,kind);}
        public Homestead get(UUID owner,Home home){var all=homes.get(owner);return all==null?null:all.get(home);}
        boolean homeClearance(Home home,BlockPos target,int radius){
            for(var all:homes.values()){
                var h=all.get(home);
                if(h==null)continue;
                if(near(h.origin(),target,radius) || near(h.pos(),target,radius))return false;
            }
            return true;
        }
        private static boolean near(BlockPos at, BlockPos target, int radius) {
            long dx=(long)at.getX()-target.getX(),dz=(long)at.getZ()-target.getZ();
            return dx*dx+dz*dz<(long)radius*radius;
        }
        public int founded(Home home){return next[home.ordinal()];}
        /** Idempotent per team and world type; legacy single-home entries retain their exact plot. */
        public Homestead claim(UUID owner,Home home){
            var existing=get(owner,home);if(existing!=null)return existing;
            int index=reservePlot(home);
            return register(owner,home,plot(index));
        }
        int reservePlot(Home home){setDirty();return next[home.ordinal()]++;}
        boolean settle(ServerLevel level,Founders party,Home home,BlockPos spawn){
            var server=level.getServer();
            return settle(level,party,home,spawn,ProgressionConfig.oneStarterPair(server),
                WorldStarts.kindOf(server.overworld())!=null);
        }
        /** Reservations never spend an allowance. Only stock a new, verified plot once. */
        boolean settle(ServerLevel level,Founders party,Home home,BlockPos spawn,boolean limited,boolean directStart){
            if(get(party.owner(),home)!=null)return false;
            // Older saves have addresses but no roster. A personal address also counts after joining a party.
            boolean pair=!limited || (!directStart && !homes.containsKey(party.owner())
                && party.members().stream().anyMatch(id->!equipped.contains(id)&&!homes.containsKey(id)));
            if(!StartBuilder.stock(level,spawn,pair))return false;
            if(pair)equipped.addAll(party.members());
            register(party.owner(),home,spawn);
            return true;
        }
        Homestead register(UUID owner,Home home,BlockPos pos){
            var h=new Homestead(home,pos.immutable());
            homes.computeIfAbsent(owner,k->new EnumMap<>(Home.class)).put(home,h);
            active.put(owner,home);setDirty();return h;
        }
        void visit(UUID owner,Home home){if(get(owner,home)!=null){active.put(owner,home);setDirty();}}
        void setArrival(UUID owner,Home home,BlockPos pos){
            var current=get(owner,home);
            if(current!=null)relocate(owner,home,current.origin(),pos);
        }
        void relocate(UUID owner,Home home,BlockPos origin,BlockPos arrival){
            if(get(owner,home)==null)return;
            homes.get(owner).put(home,new Homestead(home,arrival,origin));setDirty();
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider r){
            var list=new ListTag();
            homes.forEach((id,all)->all.forEach((kind,h)->{
                var e=new CompoundTag();e.putUUID("Owner",id);e.putString("Home",kind.name());e.putLong("Pos",h.pos().asLong());
                e.putLong("Origin",h.origin().asLong());
                e.putBoolean("Active",active.get(id)==kind);list.add(e);
            }));
            var recipients=new ListTag();
            for(var id:equipped)recipients.add(net.minecraft.nbt.NbtUtils.createUUID(id));
            t.put("StarterMembers",recipients);
            t.put("Homes",list);t.putIntArray("Next",next.clone());return t;
        }
        static Registry load(CompoundTag t,HolderLookup.Provider r){
            var reg=new Registry();
            for(var tag:t.getList("StarterMembers",net.minecraft.nbt.Tag.TAG_INT_ARRAY)){
                if(((net.minecraft.nbt.IntArrayTag)tag).size()==4)reg.equipped.add(net.minecraft.nbt.NbtUtils.loadUUID(tag));
            }
            for(var tag:t.getList("Homes",10)){
                var e=(CompoundTag)tag;
                try{
                    var id=e.getUUID("Owner");var kind=Home.valueOf(e.getString("Home"));
                    var arrival=BlockPos.of(e.getLong("Pos"));
                    // Old saves stored only the arrival. Never guess an older site from the plot counter.
                    var origin=e.contains("Origin",net.minecraft.nbt.Tag.TAG_LONG)?BlockPos.of(e.getLong("Origin")):arrival;
                    reg.homes.computeIfAbsent(id,k->new EnumMap<>(Home.class)).put(kind,new Homestead(kind,arrival,origin));
                    if(e.getBoolean("Active")||!reg.active.containsKey(id))reg.active.put(id,kind);
                }catch(IllegalArgumentException ignored){}
            }
            var n=t.getIntArray("Next");for(int i=0;i<Math.min(n.length,reg.next.length);i++)reg.next[i]=Math.max(0,n[i]);
            return reg;
        }
    }

    /** The home owner a player belongs to: their FTB team, so a party shares one homestead; otherwise the player. */
    static Optional<UUID> currentOwner(ServerPlayer player){
        if(ModList.get()!=null&&ModList.get().isLoaded("ftbteams")){
            try{
                var team=dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().getManager().getTeamForPlayer(player);
                return team.map(t->t.getId());
            }catch(RuntimeException|LinkageError notReady){return Optional.empty();}
        }
        return Optional.of(player.getUUID());
    }
    public static UUID owner(ServerPlayer player){
        return currentOwner(player).orElse(player.getUUID());
    }
    public static Homestead homeOf(ServerPlayer player){
        var kind=Home.of(player.level().dimension());
        if(kind!=null){var here=homeOf(player,kind);if(here!=null)return here;}
        return activeHome(player);
    }
    static Homestead activeHome(ServerPlayer player){
        var reg=Registry.of(player.server);var h=reg.get(owner(player));return h!=null?h:reg.get(player.getUUID());
    }
    /** Only the current owner and the caller's own address may participate in a lookup. */
    enum Binding { TEAM, PERSONAL, FALLBACK, UNFOUNDED, NO_TEAM_HOME, WAITING, WAITING_PERSONAL }
    record Lookup(Homestead address, Binding binding){
        Component message(Home kind){
            String key=binding==Binding.UNFOUNDED?"unfounded":"check."+binding.name().toLowerCase(Locale.ROOT);
            return Component.translatable("message.coppermine.home_gate."+key,
                Component.translatable("dimension.coppermine."+kind.dimension.location().getPath()));
        }
    }
    static Lookup lookup(Registry reg,Home kind,UUID player,Optional<UUID> owner){
        var personal=reg.get(player,kind);
        if(owner.isEmpty())return new Lookup(personal,personal==null?Binding.WAITING:Binding.WAITING_PERSONAL);
        if(owner.get().equals(player))return new Lookup(personal,personal==null?Binding.UNFOUNDED:Binding.PERSONAL);
        var team=reg.get(owner.get(),kind);
        if(team!=null)return new Lookup(team,Binding.TEAM);
        return new Lookup(personal,personal==null?Binding.NO_TEAM_HOME:Binding.FALLBACK);
    }
    private static Lookup lookup(ServerPlayer player,Home kind){
        return lookup(Registry.of(player.server),kind,player.getUUID(),currentOwner(player));
    }
    public static Homestead homeOf(ServerPlayer player,Home kind){
        return lookup(player,kind).address();
    }
    // A player keeps its supporting block across a teleport. The first movement tick would
    // read that old position in the new world, potentially generating distant terrain inline.
    static final DimensionTransition.PostDimensionTransition HOME_ARRIVAL = entity -> {
        entity.setOnGround(false);
        DimensionTransition.PLAY_PORTAL_SOUND.onTransition(entity);
    };

    /** A gate may found a new world; chat travel only visits an already founded home. */
    public static boolean goHome(ServerPlayer player,Home wanted){return goHome(player,wanted,true);}
    static boolean goHome(ServerPlayer player,Home wanted,boolean mayFound){
        var level=player.server.getLevel(wanted.dimension);if(level==null){player.displayClientMessage(Component.translatable("message.coppermine.home_gate.unavailable"),false);return false;}
        var reg=Registry.of(player.server);
        var route=lookup(reg,wanted,player.getUUID(),currentOwner(player));
        var h=route.address();boolean founded=false;
        if(h==null){
            if(!mayFound){player.displayClientMessage(route.message(wanted),false);return false;}
            if(wanted==Home.WILDS){
                return NearbyWildsHomes.request(player);
            }else{
                if((wanted==Home.SKY||wanted==Home.OCEAN) && level.structureManager().shouldGenerateStructures())
                    return VillageLandfall.request(player,level,wanted);
                var party=Founders.current(player);
                if(party.isEmpty()){
                    Copperline.say(player,"Waiting for your team. Try the gate again shortly.");
                    return false;
                }
                var spawn=found(level,plot(reg.reservePlot(wanted)),wanted);
                if(!safeHome(level,spawn)||!reg.settle(level,party.get(),wanted,spawn)){
                    Copperline.say(player,"Could not verify the new landing and its starter barrel. Try the gate again.");
                    return false;
                }
                h=reg.get(party.get().owner(),wanted);
            }
            founded=true;
        }
        if(!safeHome(level,h.pos())){
            player.displayClientMessage(Component.translatable("message.coppermine.home_gate.blocked"),false);return false;
        }
        var team=owner(player);
        var selected=reg.get(team,wanted)!=null?team:player.getUUID();
        float yaw=NearbyVillageLookup.startAt(level,h.pos().below())!=null ? 180f : 0f;
        if(!land(player,level,h,yaw,reg,selected))return false;
        var where=Component.translatable("dimension.coppermine."+wanted.dimension.location().getPath());
        player.displayClientMessage(Component.translatable(founded?"message.coppermine.home_gate.founded":"message.coppermine.home_gate.arrived",where),false);
        return true;
    }
    static boolean land(ServerPlayer player,ServerLevel level,Homestead home,float yaw,Registry registry,UUID selected){
        // NeoForge can veto the transition. Only select a return address after a successful trip.
        var trip=new DimensionTransition(level,Vec3.atBottomCenterOf(home.pos()),Vec3.ZERO,yaw,0f,HOME_ARRIVAL);
        if(player.changeDimension(trip)==null){
            player.displayClientMessage(Component.translatable("message.coppermine.home_gate.travel.cancelled"),false);
            return false;
        }
        registry.visit(selected,home.home());
        EndJourney.setHomeRespawn(player,home.home().dimension,home.pos());
        return true;
    }
    static boolean safeHome(ServerLevel level,BlockPos pos){
        level.getChunk(pos);
        return safeHome((net.minecraft.world.level.BlockGetter)level,pos);
    }
    static boolean safeHome(net.minecraft.world.level.BlockGetter level,BlockPos pos){
        var floor=level.getBlockState(pos.below());var shape=floor.getCollisionShape(level,pos.below());
        // Legacy dirt paths and dry bottom slabs remain valid supported arrivals.
        double top=shape.isEmpty()?0:shape.max(net.minecraft.core.Direction.Axis.Y);
        boolean supported=top>=.5&&top<=1;
        // Waterlogged supports must reach the arrival's centered feet, not just have a tall side face.
        var fluid=floor.getFluidState();
        boolean drySurface=fluid.isEmpty()||(fluid.is(net.minecraft.tags.FluidTags.WATER)&&shape.toAabbs().stream()
            .anyMatch(box->box.maxY==1&&box.minX<=.5&&box.maxX>=.5&&box.minZ<=.5&&box.maxZ>=.5));
        return supported&&drySurface&&!floor.is(Blocks.CACTUS)&&!floor.is(Blocks.MAGMA_BLOCK)&&!floor.is(Blocks.CAMPFIRE)&&!floor.is(Blocks.SOUL_CAMPFIRE)
            &&level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()&&level.getFluidState(pos).isEmpty()
            &&level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty()&&level.getFluidState(pos.above()).isEmpty();
    }
    static BlockPos arrivalAt(Vec3 feet){return BlockPos.containing(feet.x,Math.ceil(feet.y),feet.z);}
    @SubscribeEvent static void commands(RegisterCommandsEvent e){
        var home=Commands.literal("home").executes(c->{
            c.getSource().sendSuccess(()->Component.translatable("message.coppermine.home_gate.commands"),false);return 1;
        });
        var check=Commands.literal("check");
        for(var kind:Home.values()){
            var name=kind.name().toLowerCase(Locale.ROOT);
            home.then(Commands.literal(name).executes(c->HomeTravel.request(c.getSource().getPlayerOrException(),kind,false)?1:0));
            check.then(Commands.literal(name).executes(c->{
                var route=lookup(c.getSource().getPlayerOrException(),kind);
                c.getSource().sendSuccess(()->route.message(kind),false);
                return 1;
            }));
        }
        home.then(check);
        home.then(Commands.literal("cancel").executes(c->HomeTravel.cancel(c.getSource().getPlayerOrException())?1:0));
        home.then(Commands.literal("set").executes(c->{
            var p=c.getSource().getPlayerOrException();var kind=Home.of(p.level().dimension());var arrival=arrivalAt(p.position());
            if(kind==null||Registry.of(p.server).get(owner(p),kind)==null||!safeHome(p.serverLevel(),arrival)||!IntegrationContent.mayModify(p,arrival,net.minecraft.world.InteractionHand.MAIN_HAND)){
                c.getSource().sendFailure(Component.translatable("message.coppermine.home_gate.set_failed"));return 0;
            }
            Registry.of(p.server).setArrival(owner(p),kind,arrival);
            p.setRespawnPosition(kind.dimension,arrival,p.getYRot(),true,false);
            c.getSource().sendSuccess(()->Component.translatable("message.coppermine.home_gate.set"),false);return 1;
        }));
        e.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(home)
            .then(Commands.literal("guide").executes(c->{WorkshopManual.give(c.getSource().getPlayerOrException());return 1;}))
            .then(Commands.literal("hub").then(Commands.literal("rebuild").requires(c->c.hasPermission(2))
                .executes(c->{var l=c.getSource().getLevel();if(!isHub(l))return 0;
                    var spawn=HubBuilder.build(l,new BlockPos(0,WorldStarts.START_Y,0));l.setDefaultSpawnPos(spawn,180f);return 1;}))));
    }

    /** Build a landing and return gate. Registry.settle stocks the workshop after verification. */
    public static BlockPos found(ServerLevel level,BlockPos pos,Home home){
        var spawn=StartBuilder.buildPlot(level,pos,home.kind);
        level.setBlockAndUpdate(spawn.offset(StartBuilder.HUB_GATE),HUB_GATE.get().defaultBlockState());
        return spawn;
    }
    public static void goToHub(ServerPlayer player){
        var hub=player.server.overworld();var spawn=hub.getSharedSpawnPos();
        if(player.changeDimension(new DimensionTransition(hub,Vec3.atBottomCenterOf(spawn),Vec3.ZERO,hub.getSharedSpawnAngle(),0f,HOME_ARRIVAL))==null)return;
        player.displayClientMessage(Component.translatable("message.coppermine.home_gate.hub"),true);
    }

    public static final class GateBlock extends Block {
        private static final MapCodec<GateBlock> CODEC=simpleCodec(p->new GateBlock(p,null));
        public final Home home;
        public GateBlock(Properties p,Home home){super(p);this.home=home;}
        @Override protected MapCodec<? extends Block> codec(){return CODEC;}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
            if(!player.getMainHandItem().isEmpty())return InteractionResult.PASS;
            if(level.isClientSide)return InteractionResult.SUCCESS;
            if(!(player instanceof ServerPlayer sp))return InteractionResult.PASS;
            HomeTravel.useGate(sp,pos,this);
            return InteractionResult.CONSUME;
        }
    }

    /**
     * Pick up a gate or Cobbleforge with a crouching Omni-Tool, independently of tool mode. Claims still apply. While a
     * companion is selected for work, that Shift-use is its assignment instead ({@link CompanionWork#assign}).
     */
    @SubscribeEvent(priority=EventPriority.HIGH) static void pickUpStation(PlayerInteractEvent.RightClickBlock e){
        if(!e.getEntity().isShiftKeyDown()||!(e.getItemStack().getItem() instanceof OmniTool))return;
        if(e.getEntity() instanceof ServerPlayer selecting&&CompanionWork.selected(selecting)!=null)return;
        var block=e.getLevel().getBlockState(e.getPos()).getBlock();
        if(!(block instanceof GateBlock)&&block!=WildsContent.GATE.get()&&block!=DungeonContent.GATE.get()&&block!=StartContent.COBBLEFORGE.get())return;
        if(e.getUseItem()==TriState.FALSE||e.getUseBlock()==TriState.FALSE)return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if(!(e.getEntity() instanceof ServerPlayer p)||!p.canInteractWithBlock(e.getPos(),0))return;
        if(isHub(p.level())){deny(p);return;}
        if(!IntegrationContent.mayModify(p,e.getPos(),e.getHand())||OmniTool.broken(e.getItemStack()))return;
        if(net.neoforged.neoforge.common.CommonHooks.fireBlockBreak(p.serverLevel(),p.gameMode.getGameModeForPlayer(),p,e.getPos(),p.level().getBlockState(e.getPos())).isCanceled())return;
        if(p.level().getBlockEntity(e.getPos()) instanceof WildsContent.GateEntity wild)wild.unlink();
        var packed=new ItemStack(block);
        if(block instanceof CobbleforgeBlock){
            if(!(p.level().getBlockEntity(e.getPos()) instanceof CobbleforgeEntity forge))return;
            packed.applyComponents(forge.collectComponents());
        }
        if(p.level().removeBlock(e.getPos(),false))p.getInventory().placeItemBackInInventory(packed);
    }

    // ---------------- a protected hub ----------------
    /** Builders (operators in creative) may change the hub; nobody else can. */
    static boolean guarded(Player player,Level level){
        return isHub(level)&&!(player.isCreative()&&player.hasPermissions(2));
    }
    private static void deny(Player player){if(player instanceof ServerPlayer sp)sp.displayClientMessage(Component.translatable("message.coppermine.hub.protected"),true);}
    @SubscribeEvent static void noBreaking(BlockEvent.BreakEvent e){if(e.getLevel() instanceof Level l&&guarded(e.getPlayer(),l)){e.setCanceled(true);deny(e.getPlayer());}}
    @SubscribeEvent static void noPlacing(BlockEvent.EntityPlaceEvent e){if(e.getEntity() instanceof Player p&&e.getLevel() instanceof Level l&&guarded(p,l)){e.setCanceled(true);deny(p);}}
    @SubscribeEvent(priority=EventPriority.LOWEST) static void noItemsOnBlocks(PlayerInteractEvent.RightClickBlock e){
        // Gates and doors work; buckets, flint and steel and the like do not.
        if(!e.getLevel().isClientSide&&guarded(e.getEntity(),e.getLevel())&&!e.getItemStack().isEmpty())e.setUseItem(TriState.FALSE);
    }
    @SubscribeEvent(priority=EventPriority.HIGH) static void readHubManual(PlayerInteractEvent.RightClickBlock e){
        if(!guarded(e.getEntity(),e.getLevel())||!(e.getLevel().getBlockEntity(e.getPos()) instanceof net.minecraft.world.level.block.entity.LecternBlockEntity lectern))return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(e.getEntity() instanceof ServerPlayer p){
            var book=new net.minecraft.world.SimpleContainer(1);book.setItem(0,lectern.getBook().copy());
            p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,user)->
                new net.minecraft.world.inventory.LecternMenu(id,book,new net.minecraft.world.inventory.SimpleContainerData(1)){
                    @Override public boolean clickMenuButton(Player reader,int action){return action!=3&&super.clickMenuButton(reader,action);}
                },Component.translatable("item.coppermine.workshop_manual")));
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGH) static void showAssayStock(PlayerInteractEvent.RightClickBlock event){
        if (!guarded(event.getEntity(),event.getLevel()) || !event.getItemStack().isEmpty()
            || !(event.getLevel().getBlockEntity(event.getPos()) instanceof ProjectTableEntity table)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            var fines=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("iron_fines"));
            player.displayClientMessage(Component.literal("Assay drawer · "+table.countItem(fines)
                +" iron fines delivered · "+table.drawerSlots()+" supply slots. See JEI for the Project Table."),true);
        }
    }
    @SubscribeEvent static void protectExhibits(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Open e){
        var p=e.getEntity();
        if(guarded(p,p.level())&&!(e.getContainer() instanceof net.minecraft.world.inventory.LecternMenu)&&!personal(e.getContainer())
            &&p instanceof ServerPlayer sp)sp.closeContainer();
    }
    /**
     * A player's own Work Belt and the workshop it carries are their inventory, not Hub exhibits (#490). With a belt worn,
     * the inventory key opens the belt instead of the plain inventory, so closing it left Hub visitors with no inventory.
     */
    static boolean personal(net.minecraft.world.inventory.AbstractContainerMenu menu){
        return menu instanceof BeltMenu||menu instanceof ProjectTableMenu table&&table.beltWorkshop();
    }
    @SubscribeEvent static void noScooping(PlayerInteractEvent.RightClickItem e){
        // Buckets and boats aim at fluids, not blocks: the fountain stays full and nothing floats off.
        var item=e.getItemStack().getItem();
        if(!e.getLevel().isClientSide&&(item instanceof BucketItem||item instanceof BoatItem)&&guarded(e.getEntity(),e.getLevel())){e.setCanceled(true);deny(e.getEntity());}
    }
    @SubscribeEvent static void noHarm(LivingIncomingDamageEvent e){if(e.getEntity() instanceof Player&&isHub(e.getEntity().level()))e.setCanceled(true);}
    @SubscribeEvent static void noBlasts(ExplosionEvent.Detonate e){if(isHub(e.getLevel()))e.getAffectedBlocks().clear();}
    @SubscribeEvent static void welcome(PlayerTickEvent.Post e){
        if(e.getEntity() instanceof ServerPlayer p&&p.tickCount%40==0&&isHub(p.level())&&!Copperline.data(p).getBoolean("WorkshopManualIssued")){
            WorkshopManual.give(p);
            for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(MANUAL.get())){Copperline.data(p).putBoolean("WorkshopManualIssued",true);break;}
        }
    }
    @SubscribeEvent static void catchFallers(PlayerTickEvent.Post e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.tickCount%10!=0||p.getY()>WorldStarts.START_Y-24||!isHub(p.level()))return;
        var spawn=p.serverLevel().getSharedSpawnPos();p.fallDistance=0;
        p.teleportTo(p.serverLevel(),spawn.getX()+0.5,spawn.getY(),spawn.getZ()+0.5,p.getYRot(),p.getXRot());
    }
}
