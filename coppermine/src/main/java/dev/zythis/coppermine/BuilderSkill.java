package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

public final class BuilderSkill {
    private BuilderSkill(){}
    static final int[] START=TradeRanks.START;
    private static final int[] ODDS={14,13,12,10,9,8,7,6,5,4};
    private static final String[] NAMES={
        "Apprentice","Joiner","Mason","Tinker","Millwright",
        "Machinist","Artificer","Master Builder","Chief Engineer","Grand Architect"
    };
    private static final Map<String,Integer> MILESTONES=Map.ofEntries(
        Map.entry("field/project_table",12),
        Map.entry("field/kiln",16),
        Map.entry("field/first_lava",12),
        Map.entry("resonance/pressed",16),
        Map.entry("assay/mill_batch",14),
        Map.entry("assay/wheel_trial",16),
        Map.entry("hydraulics/first_turn",12),
        Map.entry("hydraulics/gear_train",12),
        Map.entry("hydraulics/geared_line",18),
        Map.entry("hydraulics/heavy_line",20),
        Map.entry("hydraulics/field_work",14),
        Map.entry("hydraulics/compact_mill",18),
        Map.entry("hydraulics/heavy_mill",20),
        Map.entry("quarry/made_artisan_golem",26),
        Map.entry("quarry/made_gardener_golem",18),
        Map.entry("hydraulics/advanced_compact_mill",20),
        Map.entry("hydraulics/advanced_heavy_mill",22),
        Map.entry("hydraulics/industrial_compact_mill",22),
        Map.entry("hydraulics/industrial_heavy_mill",24),
        Map.entry("fanworks/water_trial",14),
        Map.entry("fanworks/lava_trial",14),
        Map.entry("fanworks/made_chamber",18),
        Map.entry("fanworks/made_exchanger",18),
        Map.entry("quarry/mill_trial",14),
        Map.entry("quarry/roll_trial",16),
        Map.entry("quarry/made_cobble_crucible",16),
        Map.entry("quarry/fitted_crucible_core",18),
        Map.entry("quarry/made_lava_well",20),
        Map.entry("quarry/solar_kindled",20),
        Map.entry("quarry/made_concentrated_solar_panel",18),
        Map.entry("quarry/made_radiant_solar_panel",22),
        Map.entry("quarry/made_master_solar_panel",28),
        Map.entry("quarry/made_reinforced_thermal_cell",18),
        Map.entry("quarry/made_industrial_thermal_cell",22),
        Map.entry("quarry/made_master_thermal_cell",28),
        Map.entry("quarry/made_thermal_cell",16),
        Map.entry("quarry/made_concentrated_solar_hearth",20),
        Map.entry("quarry/made_radiant_solar_hearth",24),
        Map.entry("quarry/made_master_solar_hearth",30),
        Map.entry("quarry/made_concentrated_solar_generator",18),
        Map.entry("quarry/made_radiant_solar_generator",22),
        Map.entry("quarry/made_master_solar_generator",28),
        Map.entry("quarry/made_concentrated_glowstone_core_generator",20),
        Map.entry("quarry/made_radiant_glowstone_core_generator",24),
        Map.entry("quarry/made_master_glowstone_core_generator",30),
        Map.entry("quarry/made_reinforced_battery",18),
        Map.entry("quarry/made_industrial_battery",22),
        Map.entry("quarry/made_master_battery",28),
        Map.entry("quarry/made_assembly_golem",24),
        Map.entry("quarry/made_column",18),
        Map.entry("quarry/made_crusher",18),
        Map.entry("quarry/made_refinery",22),
        Map.entry("integration/made_kiln",16),
        Map.entry("integration/made_liner",16),
        Map.entry("integration/made_station",18)
    );

    record BenchContext(boolean pinned,boolean integration){}
    private static final ThreadLocal<BenchContext> BENCH=new ThreadLocal<>();

    static void register(IEventBus bus){
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,BuilderSkill::crafted);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,BuilderSkill::placed);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,BuilderSkill::dismantled);
        NeoForge.EVENT_BUS.addListener(BuilderSkill::milestoneEarned);
        NeoForge.EVENT_BUS.addListener(BuilderSkill::login);
        NeoForge.EVENT_BUS.addListener(BuilderSkill::commands);
    }

    static BenchContext beginProjectTableCraft(boolean pinned,boolean integration){
        var prev=BENCH.get();
        BENCH.set(new BenchContext(pinned,integration));
        return prev;
    }
    static void endProjectTableCraft(BenchContext prev){
        if(prev!=null)BENCH.set(prev);else BENCH.remove();
    }

    static long marks(ServerPlayer p){return data(p).getLong("Marks");}
    static int rank(ServerPlayer p){return rank(marks(p));}
    static int rank(long n){int r=1;while(r<START.length&&n>=START[r])r++;return r;}
    static int maxRank(){return START.length;}
    static int dividendXp(int rank){return 4+2*TradeRanks.manual(rank);}
    static int strokeXp(int rank){return rank>=8?4:rank>=5?3:2;}
    private static CompoundTag data(ServerPlayer p){return Copperline.child(Copperline.data(p),"Building");}

    static int placementValue(BlockState s){
        // A renewable mining stroke is not dismantling. Moving the forge cannot farm placements either.
        if(s.isAir()||s.is(Blocks.MOVING_PISTON)||s.getBlock() instanceof CobbleforgeBlock)return 0;
        var key=BuiltInRegistries.BLOCK.getKey(s.getBlock());
        String ns=key.getNamespace();
        if(ns.equals("create")||ns.equals("coppermine"))return 3;
        if(s.hasBlockEntity()||s.is(Blocks.PISTON)||s.is(Blocks.STICKY_PISTON)||s.is(Blocks.OBSERVER)
            ||s.is(Blocks.REPEATER)||s.is(Blocks.COMPARATOR)||s.is(Blocks.REDSTONE_LAMP)||s.is(Blocks.NOTE_BLOCK)
            ||s.is(Blocks.LIGHTNING_ROD)||s.is(Blocks.CRAFTING_TABLE)||s.is(Blocks.STONECUTTER)
            ||s.is(Blocks.SMITHING_TABLE)||s.is(Blocks.GRINDSTONE)||s.is(Blocks.LOOM)
            ||s.is(Blocks.CARTOGRAPHY_TABLE)||s.is(BlockTags.ANVIL)||s.is(Blocks.CAULDRON))return 3;
        if(isArchitecturalBlock(s))return 1;
        return 0;
    }

    private static boolean isArchitecturalBlock(BlockState s){
        return s.is(BlockTags.PLANKS)||s.is(BlockTags.SLABS)||s.is(BlockTags.STAIRS)||s.is(BlockTags.WALLS)
            ||s.is(BlockTags.FENCES)||s.is(BlockTags.FENCE_GATES)||s.is(BlockTags.DOORS)||s.is(BlockTags.TRAPDOORS)
            ||s.is(BlockTags.ALL_SIGNS)||s.is(BlockTags.RAILS)||s.is(BlockTags.STONE_BRICKS)
            ||s.is(Tags.Blocks.GLASS_BLOCKS)||s.is(Tags.Blocks.GLASS_PANES)
            ||s.is(Blocks.BRICKS)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.QUARTZ_BLOCK)
            ||s.is(Blocks.DEEPSLATE_BRICKS)||s.is(Blocks.DEEPSLATE_TILES)||s.is(Blocks.MUD_BRICKS)
            ||s.is(Blocks.NETHER_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.POLISHED_DEEPSLATE)
            ||s.is(Blocks.POLISHED_TUFF)||s.is(Blocks.POLISHED_GRANITE)||s.is(Blocks.POLISHED_DIORITE)
            ||s.is(Blocks.POLISHED_BLACKSTONE)||s.is(Blocks.COPPER_BLOCK)||s.is(Blocks.CUT_COPPER)
            ||s.is(Blocks.LANTERN)||s.is(Blocks.SOUL_LANTERN)||s.is(Blocks.IRON_BARS)
            ||s.is(Blocks.CHAIN)||s.is(Blocks.LADDER);
    }

    private static boolean isMechanismItem(ItemStack s){
        var item=s.getItem();
        var key=BuiltInRegistries.ITEM.getKey(item);
        if(key.getNamespace().equals("create")||key.getNamespace().equals("coppermine")){
            String p=key.getPath();
            return !p.endsWith("_nugget")&&!p.endsWith("_ingot")&&!p.endsWith("_fines")&&!p.endsWith("_grain")
                &&!p.endsWith("_dust")&&!p.endsWith("_grit")&&!p.endsWith("_chips")&&!p.endsWith("_concentrate")
                &&!p.endsWith("_pellet")&&!p.endsWith("_pile");
        }
        if(item instanceof BlockItem bi){
            Block b=bi.getBlock();
            return b instanceof EntityBlock||placementValue(b.defaultBlockState())>=3;
        }
        return item instanceof TieredItem||item instanceof ArmorItem||item instanceof ShearsItem||item instanceof FlintAndSteelItem;
    }

    private static int craftValue(ServerLevel level,ItemStack made,Container grid,BenchContext bench){
        if(made.isEmpty()||grid==null)return 0;
        if(bench!=null&&bench.integration())return 6+(bench.pinned()?2:1);
        int occupied=0;
        Set<Item> distinct=new HashSet<>();
        for(int i=0;i<grid.getContainerSize();i++){
            var cell=grid.getItem(i);
            if(!cell.isEmpty()){occupied++;distinct.add(cell.getItem());}
        }
        // Reject single-slot unpacking/sawing and reversible storage compressions (blocks, ingots, piles, packed drawers).
        if(occupied<2||compression(level,made,occupied,distinct.size()))return 0;
        int base=isMechanismItem(made)?3:1;
        if(bench!=null)base+=bench.pinned()?2:1;
        return base;
    }

    /** Four or more of one item packed into something that unpacks again (blocks, ingots, piles, packed drawers). */
    private static boolean compression(ServerLevel level,ItemStack made,int occupied,int distinct){
        if(occupied<4||distinct!=1)return false;
        var probe=CraftingInput.of(1,1,List.of(made.copyWithCount(1)));
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,probe,level).isPresent();
    }

    /** The ledger key of a golem's bench dividends in {@link GolemSkills}. */
    static final String GOLEM_DIVIDENDS="building";
    /**
     * Whether a golem's craft is one a player would be paid a bench dividend for (#259): a crafting-table, mechanical
     * crafting or integration recipe, with the player's own refusals of single-item unpacking and reversible packing.
     */
    static boolean golemCraftCounts(ServerLevel level,WorkshopPlanner.Producer producer){
        if(producer==null)return false;
        if(producer.kind()==WorkshopPlanner.Kind.FABRICATE)return true;
        if(producer.kind()!=WorkshopPlanner.Kind.CRAFT&&producer.kind()!=WorkshopPlanner.Kind.GRID||producer.outputs().isEmpty())return false;
        int occupied=0;
        Set<Item> distinct=new HashSet<>();
        for(var input:producer.inputs()){
            if(input.isEmpty())continue;
            occupied++;
            var items=input.getItems();
            if(items.length>0)distinct.add(items[0].getItem());
        }
        var made=producer.outputs().getFirst();
        if(distinct.size()==1 && architecture(made))return false;
        return occupied>=2&&!compression(level,made,occupied,distinct.size());
    }
    /**
     * One bench dividend roll for a golem's delivered craft (#259), as a player's craft at a Project Table rolls: the
     * bench odds and shortened dry limit at the rank its Building practice would give, the player's dividend table,
     * and its own Workshop Insight, Workshop Mastery and Workshop Reserve. {@code store} stores the gift whole or not
     * at all. A gift that doesn't fit is held as the player's is: the next craft's roll is a sure find. No Minecraft XP.
     * Returns whether a gift was stored.
     */
    static boolean golemDividend(ServerLevel level,GolemSkills skills,RandomSource rand,java.util.function.Predicate<ItemStack> store){
        int r=rank(skills.earned(SkillTrees.Skill.BUILDING)),manual=TradeRanks.manual(r);
        var ledger=skills.ledger(GOLEM_DIVIDENDS);
        int dry=ledger.dry()+1;
        int odds=Math.max(2,ODDS[manual-1]-3);
        int maxDry=ledger.found()?Math.max(10,20-r-2):10;
        boolean find=dry>=maxDry||PassiveSkillEffects.find(rand,odds,skills.talent("building_craft")+skills.talent("building_workshop_mastery"));
        if(!find){skills.record(GOLEM_DIVIDENDS,new GolemSkills.Ledger(ledger.found(),dry));return false;}
        var gift=PassiveSkillEffects.richer(rand,workshopDividend(rand,manual,true,null,
                ProgressionConfig.building(level.getServer())),
            skills.talent("building_mastery")+skills.talent("building_reserve"));
        if(store.test(gift.copy())){skills.record(GOLEM_DIVIDENDS,new GolemSkills.Ledger(true,0));return true;}
        skills.record(GOLEM_DIVIDENDS,new GolemSkills.Ledger(ledger.found(),maxDry));
        return false;
    }
    /** The base bench-dividend chance at this much Building practice, before bought talents: 1 in this. */
    static int benchOdds(long marks){return Math.max(2,ODDS[TradeRanks.manual(rank(marks))-1]-3);}

    private static boolean architecture(ItemStack made) {
        return made.getItem() instanceof BlockItem block && isArchitecturalBlock(block.getBlock().defaultBlockState());
    }

    private static void crafted(PlayerEvent.ItemCraftedEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p instanceof FakePlayer||p.isCreative()||p.isSpectator())return;
        var bench=BENCH.get();
        int v=craftValue(p.serverLevel(),e.getCrafting(),e.getInventory(),bench);
        if(v<=0)return;
        // Shaping cheap stone into stairs/slabs is practice. The matching reserve is paid when they are placed.
        int rank=practice(p,v);
        if(architecture(e.getCrafting()) && BuilderRewards.singleMaterial(e.getInventory()))return;
        int limit=BuilderRewards.craftLimit(e.getInventory(),IndustrialProfile.active(p.server));
        advance(p,p.blockPosition(),rank,bench!=null,false,limit);
    }

    // Removing the support can return the item without triggering a player break on the paid block.
    // Keep craft recognition separate so making the part still teaches its usual skill.
    static int stablePlacement(BlockState state){
        if(state.is(Blocks.REPEATER)||state.is(Blocks.COMPARATOR)||state.is(Blocks.LADDER)
            ||state.is(BlockTags.RAILS)||state.is(BlockTags.ALL_SIGNS)||state.is(BlockTags.DOORS)
            ||state.is(Blocks.LANTERN)||state.is(Blocks.SOUL_LANTERN)||state.is(BlockTags.BANNERS)
            ||state.is(Blocks.BELL))return 0;
        return placementValue(state);
    }

    private static void dismantled(BlockEvent.BreakEvent e){
        if(!(e.getPlayer() instanceof ServerPlayer p)||p instanceof FakePlayer||p.isCreative()||p.isSpectator())return;
        int v=stablePlacement(e.getState());
        if(v<=0)return;
        BuilderRewards.dismantle(data(p),e.getState());
    }

    private static void placed(BlockEvent.EntityPlaceEvent e){
        if(ConstructionJob.automatic(e.getBlockSnapshot()))return;
        if(!(e.getEntity() instanceof ServerPlayer p)||p instanceof FakePlayer||p.isCreative()||p.isSpectator())return;
        var state=e.getPlacedBlock();
        int v=stablePlacement(state);
        if(v<=0)return;
        int fresh=BuilderRewards.newPlacement(data(p),state,v);
        if(fresh==0)return;
        int rank=practice(p,fresh);
        if(v==1) {
            if(isSafeRefundBlock(state)) reserve(p,e.getPos(),state,rank);
            return;
        }
        advance(p,e.getPos(),rank,false,true,BuilderRewards.placementLimit(state.getBlock().asItem(),IndustrialProfile.active(p.server)));
    }

    static void onDrawerFitted(ServerPlayer p,BlockPos pos,int units){
        Item drawer=units==1?ProjectTableContent.BARREL_DRAWER.get():ProjectTableContent.PACKED_BARREL_DRAWER.get();
        onFitting(p,pos,drawer,units==1?6:16);
    }

    /** Removable parts teach once per item type, even across machines or install routes. */
    static void onFitting(ServerPlayer p,BlockPos pos,Item item,int marksAward){
        if(p==null||p instanceof FakePlayer||p.getAbilities().instabuild||p.isSpectator())return;
        var seen=Copperline.child(data(p),"Fittings");
        String key=BuiltInRegistries.ITEM.getKey(item).toString();
        if(seen.getBoolean(key))return;
        seen.putBoolean(key,true);
        onWorkshopUpgrade(p,pos,marksAward);
    }

    static void onWorkshopUpgrade(ServerPlayer p,BlockPos pos,int marksAward){
        if(p==null||p instanceof FakePlayer||p.getAbilities().instabuild||p.isSpectator()||marksAward<=0)return;
        advance(p,pos,practice(p,marksAward),true,false,Integer.MAX_VALUE);
    }

    public static void onHandCrank(ServerPlayer p,BlockPos pos){
        if(p instanceof FakePlayer||p.getAbilities().instabuild||p.isSpectator())return;
        var d=data(p);
        long tick=p.server.overworld().getGameTime();
        // Held use repeats several times a second. Share one limit across hands, cranks and dimensions.
        if(d.contains("LastCrank")&&tick-d.getLong("LastCrank")<20)return;
        d.putLong("LastCrank",tick);
        // A successful turn teaches Building. A turning shaft alone proves no material was spent.
        practice(p,1);
    }

    private static boolean isSafeRefundBlock(BlockState s){
        if(s.hasBlockEntity()||s.is(Blocks.COPPER_BLOCK)||s.is(Blocks.QUARTZ_BLOCK))return false;
        Item it=s.getBlock().asItem();
        return it!=Items.AIR&&it.getDefaultMaxStackSize()>=64;
    }

    private static void milestoneEarned(AdvancementProgressEvent e){
        if(e.getProgressType()!=AdvancementProgressEvent.ProgressType.GRANT||!e.getAdvancementProgress().isDone()
            ||!(e.getEntity() instanceof ServerPlayer p)||p instanceof FakePlayer)return;
        var id=e.getAdvancement().id();
        if(!id.getNamespace().equals("coppermine"))return;
        Integer bonusMarks=MILESTONES.get(id.getPath());
        if(bonusMarks==null)return;
        creditMilestone(p,id.getPath(),bonusMarks,e.getAdvancement().value().rewards().experience()==0,true);
    }

    private static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p instanceof FakePlayer)return;
        for(var entry:MILESTONES.entrySet()){
            if(Copperline.has(p,entry.getKey()))creditMilestone(p,entry.getKey(),entry.getValue(),false,false);
        }
    }

    private static void creditMilestone(ServerPlayer p,String key,int bonusMarks,boolean payXp,boolean announce){
        var d=data(p);
        var recorded=Copperline.child(d,"Milestones");
        if(recorded.getBoolean(key))return;
        recorded.putBoolean(key,true);
        long old=marks(p),next=Math.min(Long.MAX_VALUE-bonusMarks,old)+bonusMarks;
        int r=rank(next);d.putLong("Marks",next);
        if(announce){
            if(old==0)Copperline.say(p,"Builder’s ledger opened. Crafting, Project Table work, building and machine milestones advance your rank. Check /coppermine build.");
            if(r>rank(old))Copperline.say(p,"Building rank "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+". Base dividend chance: 1 in "+ODDS[TradeRanks.manual(r)-1]+"; standard dividends pay up to "+dividendXp(r)+" XP. Your lifetime practice also funds skill talents and masteries.");
            int xp=payXp?(bonusMarks>=18?16:10):0;
            ItemStack gift=workshopDividend(p.getRandom(),TradeRanks.manual(r),true,p,ProgressionConfig.building(p.server));
            PassiveSkillEffects.richer(p,gift,PassiveSkillEffects.builderYield(p,false));
            boolean delivered=RewardDelivery.giveToBackpack(p,gift);
            if(delivered){
                var msg=Component.literal("Engineering dividend · "+gift.getCount()+" ").append(gift.getHoverName());
                if(xp>0)msg.append("  +"+xp+" XP");
                p.displayClientMessage(msg.withStyle(ChatFormatting.GOLD),true);
            }
            if(xp>0)p.giveExperiencePoints(xp);
        }
    }

    private static int practice(ServerPlayer p,int v){
        var d=data(p);long old=marks(p),next=Math.min(Long.MAX_VALUE-v,old)+v;
        int r=rank(next);d.putLong("Marks",next);
        if(old==0)Copperline.say(p,"Builder’s ledger opened. Crafting, Project Table work, building, hand cranking and machine milestones advance your rank. /coppermine build shows your progress.");
        if(r>rank(old))Copperline.say(p,"Building rank "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+". Base dividend chance: 1 in "+ODDS[TradeRanks.manual(r)-1]+"; standard dividends pay up to "+dividendXp(r)+" XP. Your lifetime practice also funds skill talents and masteries.");
        return r;
    }

    private static boolean canRoll(ServerPlayer p,CompoundTag d){
        long tick=p.server.overworld().getGameTime();
        if(d.contains("LastStroke")&&d.getLong("LastStroke")==tick)return false;
        d.putLong("LastStroke",tick);
        return true;
    }

    /** A reserve never buys a workshop roll. Tallies include the whole wand batch, with one payout per tick. */
    private static void reserve(ServerPlayer p,BlockPos pos,BlockState state,int rank){
        int percent=ProgressionConfig.building(p.server).reservePercent();
        if(percent==0)return;
        var d=data(p);
        var stock=new BuilderRewards.Reserve(d,IndustrialProfile.active(p.server),state,percent);
        if(stock.available()==0 || !canRoll(p,d))return;
        var rand=p.getRandom();
        int dry=d.getInt("ReserveDry")+1;
        int manual=TradeRanks.manual(rank);
        if(dry<Math.max(10,20-manual)&&!PassiveSkillEffects.find(p,"building_place",rand,ODDS[manual-1])){
            d.putInt("ReserveDry",dry);
            return;
        }
        var gift=new ItemStack(state.getBlock().asItem(),3+2*(manual/3));
        PassiveSkillEffects.richer(p,gift,PassiveSkillEffects.builderYield(p,true));
        gift.setCount(Math.min(gift.getCount(),stock.available()));
        if(!RewardDelivery.giveToBackpack(p,gift)){
            d.putInt("ReserveDry",20);
            return;
        }
        stock.delivered(gift.getCount());
        d.putInt("ReserveDry",0);
        p.giveExperiencePoints(1);
        p.displayClientMessage(Component.literal("Builder’s reserve · "+gift.getCount()+" ").append(gift.getHoverName())
                .append("  +1 XP").withStyle(ChatFormatting.GOLD),true);
        Copperline.ring(p.serverLevel(),pos,1.3f);
    }

    private static void advance(ServerPlayer p,BlockPos pos,int r,boolean projectTable,boolean placement,int limit){
        var d=data(p);
        if(!canRoll(p,d))return;
        var policy=ProgressionConfig.building(p.server);
        var rand=p.getRandom();int dry=d.getInt("Dry")+1;
        int odds=projectTable?Math.max(2,ODDS[TradeRanks.manual(r)-1]-3):ODDS[TradeRanks.manual(r)-1];
        int maxDry=d.getBoolean("Found")?Math.max(10,20-r-(projectTable?2:0)):10;
        boolean find=dry>=maxDry||PassiveSkillEffects.find(p,placement?"building_place":"building_craft",rand,odds,
            placement?"":"building_workshop_mastery");
        int stroke=rand.nextInt(3)==0?strokeXp(r):0;
        ItemStack gift=ItemStack.EMPTY;
        if(find){
            gift=workshopDividend(rand,TradeRanks.manual(r),projectTable,p,policy);
            PassiveSkillEffects.richer(p,gift,PassiveSkillEffects.builderYield(p,placement));
            if(RewardDelivery.giveToBackpack(p,gift)){
                d.putBoolean("Found",true);d.putInt("Dry",0);
            }else{
                // Hold the earned dividend ready until belt/backpack room exists.
                d.putInt("Dry",maxDry);
                gift=ItemStack.EMPTY;
            }
        }else d.putInt("Dry",dry);
        int xp=BuilderRewards.award(d,stroke,gift.isEmpty()?0:dividendXp(r),projectTable,policy.benchXpPercent(),limit);
        if(!gift.isEmpty()){
            String label=projectTable?"Bench dividend · ":"Workshop dividend · ";
            p.displayClientMessage(Component.literal(label+gift.getCount()+" ").append(gift.getHoverName())
                    .append("  +"+xp+" XP").withStyle(ChatFormatting.GOLD),true);
            Copperline.ring(p.serverLevel(),pos,1.3f);
        }
        if(xp>0)p.giveExperiencePoints(xp);
    }

    /** Deliver into an existing partial stack or non-selected empty slot so placing the last held block never fills the active hand. */
    static boolean giveToBackpack(ServerPlayer p,ItemStack gift){
        if(gift.isEmpty())return false;
        var inv=p.getInventory();
        int selected=inv.selected;
        int needed=gift.getCount();
        int room=0;
        for(int i=0;i<inv.items.size();i++){
            var s=inv.items.get(i);
            if(s.isEmpty()){if(i!=selected)room+=gift.getMaxStackSize();}
            else if(ItemStack.isSameItemSameComponents(s,gift))room+=Math.max(0,s.getMaxStackSize()-s.getCount());
            if(room>=needed)break;
        }
        if(room<needed)return false;
        ItemStack rem=gift.copy();
        for(int i=0;i<inv.items.size()&&!rem.isEmpty();i++){
            var s=inv.items.get(i);
            if(!s.isEmpty()&&ItemStack.isSameItemSameComponents(s,rem)){
                int add=Math.min(rem.getCount(),s.getMaxStackSize()-s.getCount());
                if(add>0){s.grow(add);rem.shrink(add);}
            }
        }
        for(int i=0;i<inv.items.size()&&!rem.isEmpty();i++){
            if(i==selected)continue;
            if(inv.items.get(i).isEmpty()){
                int add=Math.min(rem.getCount(),rem.getMaxStackSize());
                inv.items.set(i,rem.split(add));
            }
        }
        inv.setChanged();
        return rem.isEmpty();
    }

    private static ItemStack workshopDividend(RandomSource rng,int rank,boolean projectTable,ServerPlayer player,
                                              ProgressionConfig.Building policy){
        return BuilderRewards.permitted(rollGift(rng,rank,projectTable),player,policy.restrictDividends());
    }

    private static ItemStack rollGift(RandomSource rng,int rank,boolean projectTable){
        int bonus=rank/3;
        if(projectTable&&rank>=5&&rng.nextInt(5)==0){
            return new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),1);
        }
        int pool=rank>=8?12:rank>=5?10:rank>=3?7:5;
        return switch(rng.nextInt(pool)){
            case 0 -> new ItemStack(AllBlocks.SHAFT.asItem(),4+2*bonus);
            case 1 -> new ItemStack(AllBlocks.COGWHEEL.asItem(),2+bonus);
            case 2 -> new ItemStack(Items.TORCH,4+2*bonus);
            case 3 -> new ItemStack(Items.ANDESITE,3+bonus);
            case 4 -> new ItemStack(AllItems.ANDESITE_ALLOY.get(),1+bonus);
            case 5 -> new ItemStack(AllBlocks.LARGE_COGWHEEL.asItem(),2+bonus);
            case 6 -> new ItemStack(rng.nextBoolean()?AllItems.COPPER_SHEET.get():AllItems.IRON_SHEET.get(),2+bonus/2);
            case 7 -> new ItemStack(AllBlocks.CHUTE.asItem(),1+bonus/2);
            case 8 -> new ItemStack(AllBlocks.FLUID_PIPE.asItem(),2+bonus);
            case 9 -> rng.nextBoolean()?new ItemStack(AllBlocks.ANDESITE_CASING.asItem(),1+bonus/2):new ItemStack(AllItems.BELT_CONNECTOR.get(),2+bonus);
            case 10 -> new ItemStack(AllBlocks.GEARBOX.asItem(),1);
            default -> new ItemStack(AllItems.BRASS_NUGGET.get(),4+2*bonus);
        };
    }

    static String summary(ServerPlayer p){
        long n=marks(p);int r=rank(n);
        return "Building "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+" · "+n+" marks"
            +(r<START.length?" · "+(START[r]-n)+" to "+TradeRanks.title(NAMES,r+1):" · highest rank")
            +" (base 1 in "+ODDS[TradeRanks.manual(r)-1]+" dividend, 1 in "+Math.max(2,ODDS[TradeRanks.manual(r)-1]-3)+" at Project Table, +"+dividendXp(r)+" base XP; talents can improve rewards). Table pays "
            +ProgressionConfig.building(p.server).benchXpPercent()+"% of its dividend XP before price limits. "
            +"Matching reserve up to "+ProgressionConfig.building(p.server).reservePercent()+"%. Cranks earn practice only.";
    }

    private static void commands(RegisterCommandsEvent e){
        var exec=(com.mojang.brigadier.Command<net.minecraft.commands.CommandSourceStack>)ctx->{
            var p=ctx.getSource().getPlayerOrException();
            Copperline.say(p,summary(p)+". Crafting, Project Table work, building structures, hand cranking, placing machines and unlocking workshop drawings all advance your rank.");
            return 1;
        };
        e.getDispatcher().register(Commands.literal(Copperline.COMMAND)
            .then(Commands.literal("build").executes(exec))
            .then(Commands.literal("craft").executes(exec)));
    }
}
