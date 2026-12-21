package dev.mycraft.copperline;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

public final class HarvestSkill {
    private HarvestSkill(){}
    static final int[] START=TradeRanks.START;
    private static final int[] ODDS={14,13,12,10,9,8,7,6,5,4};
    private static final String[] NAMES={
        "Gleaner","Woodcutter","Crofter","Forester","Orchardist",
        "Timberwright","Seedsman","Land Steward","Master Forester","Grand Steward"
    };
    private static final ThreadLocal<ServerPlayer> RIGHT_CLICK_ACTOR=new ThreadLocal<>();

    static void register(IEventBus bus){
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,HarvestSkill::drops);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,OmniHarvest::spawned);
        NeoForge.EVENT_BUS.addListener(HarvestSkill::commands);
    }

    public static ServerPlayer beginRightClick(ServerPlayer p){
        var prev=RIGHT_CLICK_ACTOR.get();
        if(p!=null&&!(p instanceof FakePlayer)&&!p.isCreative()&&!p.isSpectator())RIGHT_CLICK_ACTOR.set(p);
        else RIGHT_CLICK_ACTOR.remove();
        return prev;
    }
    public static void endRightClick(ServerPlayer prev){
        if(prev!=null)RIGHT_CLICK_ACTOR.set(prev);else RIGHT_CLICK_ACTOR.remove();
    }
    public static ServerPlayer activeRightClickHarvester(){return RIGHT_CLICK_ACTOR.get();}

    static long marks(ServerPlayer p){return data(p).getLong("Marks");}
    static int rank(ServerPlayer p){return rank(marks(p));}
    static int rank(long n){return SkillTrees.tradeRank(n);}
    static int findXp(int rank){return 4+2*TradeRanks.manual(rank);}
    static int strokeXp(int rank){return rank>=8?4:rank>=5?3:2;}
    private static CompoundTag data(ServerPlayer p){return Copperline.child(Copperline.data(p),"Harvest");}

    /** Blocks that can be placed directly in harvestable form must not be recycled for skill marks or yields. */
    static boolean tracksPlacement(BlockState s){
        if(s.hasBlockEntity())return false;
        return isTimberLogOrCap(s)||s.is(BlockTags.LEAVES)||s.is(Blocks.NETHER_WART_BLOCK)||s.is(Blocks.WARPED_WART_BLOCK)
            ||s.is(Blocks.MANGROVE_ROOTS)||s.is(Blocks.BAMBOO)||s.is(Blocks.SUGAR_CANE)||s.is(Blocks.CACTUS)
            ||s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT)||s.is(Blocks.MELON)||s.is(Blocks.PUMPKIN)
            ||s.is(Blocks.TORCHFLOWER)||s.is(Blocks.CHORUS_PLANT)||s.is(Blocks.CHORUS_FLOWER)||isWildFoliage(s);
    }

    private static boolean isTimberLogOrCap(BlockState s){
        return s.is(BlockTags.LOGS)||s.is(Blocks.MUSHROOM_STEM)||s.is(Blocks.BROWN_MUSHROOM_BLOCK)||s.is(Blocks.RED_MUSHROOM_BLOCK);
    }

    private static boolean isWildFoliage(BlockState s){
        return s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)||s.is(Blocks.FERN)||s.is(Blocks.LARGE_FERN)
            ||s.is(Blocks.DEAD_BUSH)||s.is(Blocks.VINE)||s.is(Blocks.GLOW_LICHEN)
            ||s.is(Blocks.SEAGRASS)||s.is(Blocks.TALL_SEAGRASS)||s.is(Blocks.HANGING_ROOTS);
    }

    private static boolean isRipeAgeCrop(BlockState s){
        if(s.getBlock() instanceof CropBlock crop)return crop.isMaxAge(s);
        if(s.is(Blocks.NETHER_WART))return s.getValue(NetherWartBlock.AGE)>=NetherWartBlock.MAX_AGE;
        if(s.is(Blocks.COCOA))return s.getValue(CocoaBlock.AGE)>=CocoaBlock.MAX_AGE;
        if(s.is(Blocks.PITCHER_CROP))return s.getValue(PitcherCropBlock.AGE)>=PitcherCropBlock.MAX_AGE;
        return false;
    }

    private static boolean isRipeBerry(BlockState s){
        if(s.is(Blocks.SWEET_BERRY_BUSH))return s.getValue(SweetBerryBushBlock.AGE)>=2;
        if(s.is(Blocks.CAVE_VINES)||s.is(Blocks.CAVE_VINES_PLANT))return CaveVines.hasGlowBerries(s);
        return false;
    }

    static int value(BlockState s){
        if(s.hasBlockEntity())return 0;
        if(isTimberLogOrCap(s)||isRipeAgeCrop(s)||s.is(Blocks.MELON)||s.is(Blocks.PUMPKIN)
            ||s.is(Blocks.TORCHFLOWER)||s.is(Blocks.CHORUS_FLOWER))return 2;
        if(s.is(BlockTags.LEAVES))return s.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false)?0:1;
        if(s.is(Blocks.NETHER_WART_BLOCK)||s.is(Blocks.WARPED_WART_BLOCK)||s.is(Blocks.MANGROVE_ROOTS)
            ||s.is(Blocks.BAMBOO)||s.is(Blocks.SUGAR_CANE)||s.is(Blocks.CACTUS)
            ||s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT)||s.is(Blocks.CHORUS_PLANT)
            ||isRipeBerry(s)||isWildFoliage(s))return 1;
        return 0;
    }

    public static boolean isRightClickReset(BlockState oldState,BlockState newState){
        if(oldState.getBlock()!=newState.getBlock())return false;
        if(oldState.getBlock() instanceof CropBlock crop)return crop.isMaxAge(oldState)&&!crop.isMaxAge(newState);
        if(oldState.is(Blocks.SWEET_BERRY_BUSH))
            return oldState.getValue(SweetBerryBushBlock.AGE)>=2&&newState.getValue(SweetBerryBushBlock.AGE)<2;
        if(oldState.is(Blocks.COCOA))
            return oldState.getValue(CocoaBlock.AGE)>=CocoaBlock.MAX_AGE&&newState.getValue(CocoaBlock.AGE)<CocoaBlock.MAX_AGE;
        if(oldState.is(Blocks.CAVE_VINES)||oldState.is(Blocks.CAVE_VINES_PLANT))
            return CaveVines.hasGlowBerries(oldState)&&!CaveVines.hasGlowBerries(newState);
        return false;
    }

    private static void drops(BlockDropsEvent e){
        var state=e.getState();
        int v=value(state);
        if(v==0){
            if(tracksPlacement(state))MiningSkill.clearPlacedPlantOrBlock(e.getLevel(),e.getPos(),state);
            return;
        }
        boolean wasPlaced=tracksPlacement(state)&&MiningSkill.clearPlacedPlantOrBlock(e.getLevel(),e.getPos(),state);
        if(wasPlaced||!(e.getBreaker() instanceof ServerPlayer p)||p instanceof FakePlayer||p.isCreative()||p.isSpectator())return;
        HarvestReplant.onBreak(e,p);
        award(e.getLevel(),e.getPos(),state,p,v);
    }

    public static void creditHarvest(ServerLevel level,BlockPos pos,BlockState harvestedState,ServerPlayer p){
        if(p==null||p instanceof FakePlayer||p.isCreative()||p.isSpectator())return;
        int v=value(harvestedState);
        if(v>0&&OmniHarvest.creditBlock(p,pos,harvestedState,v))award(level,pos,harvestedState,p,v);
    }

    private static void award(ServerLevel level,BlockPos pos,BlockState state,ServerPlayer p,int v){
        award(level,pos,state,p,v,OmniHarvest.tool(p),null);
    }

    /** Shearing earns one harvest stroke; a find gives one of the products actually harvested. */
    static void creditShearing(ServerLevel level,BlockPos pos,BlockState state,ServerPlayer p,ItemStack tool,ItemStack product){
        if(p instanceof FakePlayer||p.isCreative()||p.isSpectator()||product.isEmpty())return;
        award(level,pos,state,p,1,tool,List.of(product.copyWithCount(1)));
    }

    /** Called only for a final successful rod catch; the hook owns cancellation and once-per-catch validation. */
    static void onFishing(ServerPlayer player,BlockPos catchPos,List<ItemStack> catches){
        if(player==null||!PassiveSkillEffects.eligible(player)||catches==null||catches.stream().allMatch(ItemStack::isEmpty))return;
        award(player.serverLevel(),catchPos,Blocks.WATER.defaultBlockState(),player,2,ItemStack.EMPTY,catches,true);
    }

    private static void award(ServerLevel level,BlockPos pos,BlockState state,ServerPlayer p,int v,ItemStack tool,List<ItemStack> shearedFind){
        award(level,pos,state,p,v,tool,shearedFind,false);
    }

    private static void award(ServerLevel level,BlockPos pos,BlockState state,ServerPlayer p,int v,ItemStack tool,List<ItemStack> suppliedFind,boolean fishing){
        var d=data(p);long old=marks(p),next=TradeRanks.add(d,v+BeltContent.useBonus(p,tool,v));
        int r=rank(next);
        if(old==0)Copperline.say(p,"Harvest ledger opened. Your first find turns up within 10 harvests. /coppermine harvest shows your rank. Spend XP with /coppermine shop.");
        if(r>rank(old))Copperline.say(p,"Harvest rank "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+". Base find chance: 1 in "+ODDS[TradeRanks.manual(r)-1]+"; finds pay "+findXp(r)+" XP. Your lifetime practice also funds skill talents and masteries.");
        // Ultimine tree or crop batches credit every harvested block and share one bonus roll per server tick.
        long tick=p.server.overworld().getGameTime();
        if(d.contains("LastStroke")&&d.getLong("LastStroke")==tick)return;
        d.putLong("LastStroke",tick);
        var rand=p.getRandom();int dry=d.getInt("Dry")+1;
        int maxDry=OmniTool.dryLimit(d.getBoolean("Found")?Math.max(11,21-r):10,tool,state);
        boolean find=dry>=maxDry||PassiveSkillEffects.find(p,"harvest_gleaner",rand,ODDS[TradeRanks.manual(r)-1],
            PassiveSkillEffects.timber(state)?"harvest_forester_mastery":"harvest_fieldkeeper_mastery");
        int xp=rand.nextInt(3)==0?strokeXp(r):0;
        if(find){
            d.putBoolean("Found",true);d.putInt("Dry",0);xp+=findXp(r);
            var gifts=new ArrayList<>(fishing?fishingFind(suppliedFind,rand)
                :suppliedFind==null?yieldFor(state,rand,TradeRanks.manual(r)):suppliedFind);
            double yieldBonus=PassiveSkillEffects.harvestYield(p,state);
            for(var gift:gifts)PassiveSkillEffects.richer(p,gift,yieldBonus);
            var discovery=discoveryReward(p,state,fishing,suppliedFind!=null&&!fishing);
            if(!discovery.isEmpty())gifts.add(discovery);
            MutableComponent toast=Component.literal("Harvest find · ");
            for(int i=0;i<gifts.size();i++){
                if(i>0)toast.append(", ");
                var g=gifts.get(i);
                toast.append(g.getCount()+" ").append(g.getHoverName());
            }
            toast.append("  +"+xp+" XP").withStyle(ChatFormatting.GOLD);
            p.displayClientMessage(toast,true);
            Copperline.ring(level,pos,1.25f);
            for(var g:gifts)if(!g.isEmpty())RewardDelivery.give(p,g);
        }else d.putInt("Dry",dry);
        if(xp>0)p.giveExperiencePoints(xp);
    }

    /** Ordinary fish and shore supplies only. Never copy an enchanted treasure, tool, or its item components. */
    private static List<ItemStack> fishingFind(List<ItemStack> catches,RandomSource random){
        return switch(random.nextInt(3)){
            case 0->{
                Item fish=Items.COD;
                for(var caught:catches)if(caught.is(Items.COD)||caught.is(Items.SALMON)
                    ||caught.is(Items.TROPICAL_FISH)||caught.is(Items.PUFFERFISH)){fish=caught.getItem();break;}
                yield List.of(new ItemStack(fish,1));
            }
            case 1->List.of(new ItemStack(Items.KELP,2));
            default->List.of(new ItemStack(Items.CLAY_BALL,2));
        };
    }

    /** Activity restrictions keep cultivation supplies out of shearing and honeycomb out of field or rod finds. */
    static ItemStack discoveryReward(ServerPlayer player,BlockState state,boolean fishing,boolean shearing){
        if(shearing)return ItemStack.EMPTY;
        int type=SkillTrees.rollDiscovery(player.getRandom(),SkillTrees.activeDiscoveries(player,SkillTrees.Skill.HARVEST)&discoveryActivity(state,fishing));
        return PassiveSkillEffects.richer(player,discovery(type),PassiveSkillEffects.harvestYield(player,state));
    }
    /** The discovery types a find of this kind may add: field finds, overworld timber and rod catches differ. */
    private static int discoveryActivity(BlockState state,boolean fishing){
        boolean timber=PassiveSkillEffects.timber(state);
        boolean overworldTimber=state.is(BlockTags.LOGS)&&!state.is(BlockTags.CRIMSON_STEMS)&&!state.is(BlockTags.WARPED_STEMS);
        return fishing?0b1001:!timber?0b1011:overworldTimber?0b1100:0;
    }
    private static ItemStack discovery(int type){
        if(type<0)return ItemStack.EMPTY;
        Item item=switch(type){
            case 0->Items.BONE_MEAL;
            case 1->net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("flax_seeds"));
            case 2->Items.HONEYCOMB;
            default->Items.MOSS_BLOCK;
        };
        return item==Items.AIR?ItemStack.EMPTY:new ItemStack(item,type==0?2:1);
    }

    /** The ledger key of a golem's harvest finds in {@link GolemSkills}. */
    static final String GOLEM_FINDS="harvest";
    /** Flax seeds need their owner's garden introduction, which a golem has no record of (#259). */
    static final int GOLEM_DISCOVERIES=0b1101;
    /**
     * One golem harvest's find roll (#259): the gifts, empty without a find, and the ledger to keep once the harvest and
     * its gifts are stored. A harvest that can't be stored keeps its roll for the same plant's next attempt.
     */
    record GolemFind(List<ItemStack> gifts,GolemSkills.Ledger ledger){
        GolemFind{gifts=List.copyOf(gifts);}
        boolean found(){return !gifts.isEmpty();}
        /** The harvest's own drops with the gifts added, as one list to store whole or not at all. */
        List<ItemStack> with(List<ItemStack> drops){
            if(gifts.isEmpty())return drops;
            var all=new ArrayList<>(drops);for(var gift:gifts)all.add(gift.copy());return all;
        }
        void commit(GolemSkills skills){skills.record(GOLEM_FINDS,ledger);}
    }
    /**
     * A golem's harvest rolls the find the same harvest would give a player: rank odds from its Harvest practice, the
     * 10-harvest first-find guarantee and later dry limit with Omni-Tool relief, the player's yield tables, and its own
     * bought Gleaner, masteries, Timbercraft or Field Bounty, and Harvest Discoveries. Golems earn no Minecraft XP.
     */
    static GolemFind golemFind(GolemSkills skills,RandomSource rand,ItemStack tool,BlockState state){
        long earned=skills.earned(SkillTrees.Skill.HARVEST);
        int r=rank(earned),manual=TradeRanks.manual(r);
        var ledger=skills.ledger(GOLEM_FINDS);
        int dry=ledger.dry()+1;
        int maxDry=OmniTool.dryLimit(ledger.found()?Math.max(11,21-r):10,tool,state);
        boolean timber=PassiveSkillEffects.timber(state);
        boolean find=dry>=maxDry||PassiveSkillEffects.find(rand,ODDS[manual-1],
            skills.talent("harvest_gleaner")+skills.talent(timber?"harvest_forester_mastery":"harvest_fieldkeeper_mastery"));
        if(!find)return new GolemFind(List.of(),new GolemSkills.Ledger(ledger.found(),dry));
        var gifts=new ArrayList<>(yieldFor(state,rand,manual));
        double yieldBonus=skills.talent("harvest_mastery")+skills.talent(timber?"harvest_fieldwork":"harvest_bounty");
        for(var gift:gifts)PassiveSkillEffects.richer(rand,gift,yieldBonus);
        int unlocked=0;
        var node=SkillTrees.node("harvest_discoveries").orElse(null);
        if(node!=null)for(var milestone:SkillTrees.rewardMilestones(node,skills.rank(node),earned))
            if(milestone.unlocked())unlocked|=1<<(milestone.rank()-1);
        var found=PassiveSkillEffects.richer(rand,discovery(SkillTrees.rollDiscovery(rand,unlocked&GOLEM_DISCOVERIES&discoveryActivity(state,false))),yieldBonus);
        if(!found.isEmpty())gifts.add(found);
        return new GolemFind(gifts,new GolemSkills.Ledger(true,0));
    }
    /** The base chance of a find at this much harvest practice, before bought talents: 1 in this. */
    static int findOdds(long marks){return ODDS[TradeRanks.manual(rank(marks))-1];}

    private static List<ItemStack> yieldFor(BlockState s,RandomSource rng,int rank){
        int bonus=rank/3;
        if(isTimberLogOrCap(s)){
            if(s.is(Blocks.MUSHROOM_STEM)||s.is(Blocks.BROWN_MUSHROOM_BLOCK)||s.is(Blocks.RED_MUSHROOM_BLOCK)){
                Item cap=s.is(Blocks.RED_MUSHROOM_BLOCK)?Items.RED_MUSHROOM:Items.BROWN_MUSHROOM;
                return List.of(new ItemStack(cap,2+bonus),new ItemStack(Items.STICK,2+2*bonus));
            }
            Item log=s.getBlock().asItem();
            if(log==Items.AIR)log=Items.OAK_LOG;
            if(s.is(BlockTags.CRIMSON_STEMS)||s.is(BlockTags.WARPED_STEMS)){
                return switch(rng.nextInt(3)){
                    case 0 -> List.of(new ItemStack(log,1+bonus),new ItemStack(Items.STICK,3+2*bonus));
                    case 1 -> List.of(new ItemStack(log,2+bonus));
                    default -> List.of(new ItemStack(Items.SHROOMLIGHT,1+bonus/2),new ItemStack(Items.STICK,3+2*bonus));
                };
            }
            int apples=1+(rank>=4?1:0)+bonus/2;
            return switch(rng.nextInt(3)){
                case 0 -> List.of(new ItemStack(log,1+bonus),new ItemStack(Items.STICK,3+2*bonus));
                case 1 -> List.of(new ItemStack(Items.APPLE,apples),new ItemStack(Items.STICK,3+2*bonus));
                default -> List.of(new ItemStack(log,1+bonus),new ItemStack(Items.APPLE,apples));
            };
        }
        if(s.is(Blocks.NETHER_WART_BLOCK)||s.is(Blocks.WARPED_WART_BLOCK))
            return List.of(new ItemStack(Items.NETHER_WART,2+bonus));
        if(s.is(Blocks.MANGROVE_ROOTS)||s.is(Blocks.DEAD_BUSH))
            return List.of(new ItemStack(Items.STICK,3+2*bonus));
        if(s.is(BlockTags.LEAVES))
            return List.of(new ItemStack(Items.STICK,2+2*bonus),new ItemStack(Items.APPLE,1+bonus/2));
        if(s.is(Blocks.WHEAT))
            return List.of(new ItemStack(Items.WHEAT,1+(rank>=4?1:0)+bonus),new ItemStack(Items.WHEAT_SEEDS,2+bonus));
        if(s.is(Blocks.CARROTS))
            return List.of(new ItemStack(Items.CARROT,2+(rank>=5?1:0)+bonus));
        if(s.is(Blocks.POTATOES))
            return List.of(new ItemStack(Items.POTATO,2+(rank>=5?1:0)+bonus));
        if(s.is(Blocks.BEETROOTS))
            return List.of(new ItemStack(Items.BEETROOT,1+(rank>=4?1:0)+bonus),new ItemStack(Items.BEETROOT_SEEDS,2+bonus));
        if(s.is(Blocks.TORCHFLOWER)||s.is(Blocks.TORCHFLOWER_CROP))
            return List.of(new ItemStack(Items.TORCHFLOWER,1+bonus/2),new ItemStack(Items.TORCHFLOWER_SEEDS,1+bonus/2));
        if(s.is(Blocks.PITCHER_CROP))
            return List.of(new ItemStack(Items.PITCHER_PLANT,1+bonus/2),new ItemStack(Items.PITCHER_POD,1+bonus/2));
        if(s.is(Blocks.NETHER_WART))
            return List.of(new ItemStack(Items.NETHER_WART,2+bonus));
        if(s.is(Blocks.COCOA))
            return List.of(new ItemStack(Items.COCOA_BEANS,2+bonus));
        if(s.is(Blocks.SWEET_BERRY_BUSH))
            return List.of(new ItemStack(Items.SWEET_BERRIES,2+bonus));
        if(s.is(Blocks.CAVE_VINES)||s.is(Blocks.CAVE_VINES_PLANT))
            return List.of(new ItemStack(Items.GLOW_BERRIES,2+bonus));
        if(s.is(Blocks.SUGAR_CANE))
            return rank>=3&&rng.nextBoolean()
                ?List.of(new ItemStack(Items.SUGAR_CANE,2+bonus),new ItemStack(Items.PAPER,1+bonus/2))
                :List.of(new ItemStack(Items.SUGAR_CANE,2+bonus));
        if(s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT)||s.is(Blocks.SEAGRASS)||s.is(Blocks.TALL_SEAGRASS))
            return List.of(new ItemStack(Items.KELP,2+bonus));
        if(s.is(Blocks.BAMBOO))
            return List.of(new ItemStack(Items.BAMBOO,2+bonus),new ItemStack(Items.STICK,2+bonus));
        if(s.is(Blocks.CACTUS))
            return List.of(new ItemStack(Items.CACTUS,2+bonus));
        if(s.is(Blocks.MELON))
            return List.of(new ItemStack(Items.MELON_SLICE,3+bonus),new ItemStack(Items.MELON_SEEDS,1+bonus/2));
        if(s.is(Blocks.PUMPKIN))
            return List.of(new ItemStack(Items.PUMPKIN,1+bonus/2),new ItemStack(Items.PUMPKIN_SEEDS,2+bonus));
        if(s.is(Blocks.CHORUS_PLANT)||s.is(Blocks.CHORUS_FLOWER))
            return List.of(new ItemStack(Items.CHORUS_FRUIT,2+bonus));
        if(s.getBlock() instanceof CropBlock){
            Item product=s.getBlock().asItem();
            if(product!=Items.AIR)return List.of(new ItemStack(product,2+bonus));
        }
        // Wild grass, ferns, vines, glow lichen and hanging roots.
        if(rank>=2&&rng.nextBoolean()){
            Item[] wild=rank>=4
                ?new Item[]{Items.CARROT,Items.POTATO,Items.BEETROOT_SEEDS,Items.PUMPKIN_SEEDS,Items.MELON_SEEDS,Items.SWEET_BERRIES,Items.COCOA_BEANS}
                :rank>=3
                ?new Item[]{Items.CARROT,Items.POTATO,Items.BEETROOT_SEEDS,Items.PUMPKIN_SEEDS,Items.MELON_SEEDS}
                :new Item[]{Items.CARROT,Items.POTATO,Items.BEETROOT_SEEDS};
            return List.of(new ItemStack(Items.WHEAT_SEEDS,1+bonus),new ItemStack(wild[rng.nextInt(wild.length)],1+bonus/2));
        }
        Item fiber=rank>=2&&rng.nextBoolean()?Items.STRING:Items.STICK;
        return List.of(new ItemStack(Items.WHEAT_SEEDS,2+bonus),new ItemStack(fiber,1+bonus));
    }

    static String summary(ServerPlayer p){
        long n=marks(p);int r=rank(n);
        return "Harvest "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+" · "+n+" marks"
            +(r<START.length?" · "+(START[r]-n)+" to "+TradeRanks.title(NAMES,r+1):" · highest rank")
            +" (base 1 in "+ODDS[TradeRanks.manual(r)-1]+" find, +"+findXp(r)+" XP; talents can improve rewards)";
    }

    private static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal(Copperline.COMMAND)
            .then(Commands.literal("harvest").then(HarvestReplant.command()).executes(ctx->{
                var p=ctx.getSource().getPlayerOrException();
                Copperline.say(p,summary(p)+". Trees, gourds, ripe crops and successful fishing catches earn 2 marks; grass, leaves, cane, kelp and berries earn 1. Each harvest can yield extra timber, produce or shore supplies and vanilla XP.");
                return 1;
            }))
            .then(skillCommands()));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> skillCommands(){
        var skills=Commands.literal("skills").executes(ctx->SkillTreeMenu.open(ctx.getSource().getPlayerOrException())?1:0);
        skills.then(Commands.literal("summary").executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();
            Copperline.say(p,MiningSkill.summary(p));
            Copperline.say(p,summary(p));
            Copperline.say(p,BuilderSkill.summary(p));
            Copperline.say(p,ExplorationSkill.summary(p));
            Copperline.say(p,CombatSkills.summary(p,false));
            Copperline.say(p,CombatSkills.summary(p,true));
            Copperline.say(p,MarksmanshipSkill.summary(p));
            for(var skill:SkillTrees.Skill.values())Copperline.say(p,SkillTrees.summary(p,skill));
            return 1;
        }));
        for(var skill:SkillTrees.Skill.values())skills.then(Commands.literal(skill.id())
            .executes(ctx->SkillTreeMenu.open(ctx.getSource().getPlayerOrException(),skill)?1:0));
        return skills;
    }
}
