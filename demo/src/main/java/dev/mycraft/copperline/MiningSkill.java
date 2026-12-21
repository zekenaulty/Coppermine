package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.simibubi.create.AllItems;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class MiningSkill {
    private MiningSkill(){}
    static final int[] START=TradeRanks.START;
    private static final int[] ODDS={16,14,13,11,10,9,8,7,6,5};
    private static final String[] NAMES={
        "Prospector","Stoneworker","Quarry Hand","Assayer","Master Miner",
        "Seam Cutter","Pit Foreman","Deep Delver","Lode Master","Ironmaster"
    };
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS=DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,"mycraft");
    // Only chunks with eligible player-placed blocks pay storage: one local integer per occupied position.
    private static final java.util.function.Supplier<AttachmentType<IntOpenHashSet>> PLACED=ATTACHMENTS.register("placed_quarry_rock",()->AttachmentType
        .builder(()->new IntOpenHashSet()).serialize(Codec.INT_STREAM.xmap(s->new IntOpenHashSet(s.toArray()),s->java.util.Arrays.stream(s.toIntArray())),s->!s.isEmpty()).build());

    static void register(IEventBus bus){
        ATTACHMENTS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,MiningSkill::placed);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,MiningSkill::unharvested);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST,MiningSkill::drops);
        NeoForge.EVENT_BUS.addListener(MiningSkill::commands);
    }
    static long marks(ServerPlayer p){return data(p).getLong("Marks");}
    static int rank(ServerPlayer p){return rank(marks(p));}
    static int rank(long n){return SkillTrees.miningRank(n);}
    static int maxRank(){return START.length;}
    static int pocketXp(int rank){return 5+2*TradeRanks.manual(rank);}
    static int strokeXp(int rank){return rank>=8?4:rank>=5?3:2;}
    private static CompoundTag data(ServerPlayer p){return Copperline.child(Copperline.data(p),"Mining");}
    static int value(BlockState s){
        if(s.getBlock() instanceof CobbleforgeBlock)return 1;
        if(s.hasBlockEntity())return 0;
        if(s.is(Tags.Blocks.ORES)||s.is(Blocks.ANCIENT_DEBRIS))return 3;
        return s.is(BlockTags.BASE_STONE_OVERWORLD)||s.is(BlockTags.BASE_STONE_NETHER)||s.is(Tags.Blocks.COBBLESTONES)
            ||s.is(Blocks.END_STONE)||s.is(Blocks.CALCITE)||s.is(Blocks.DRIPSTONE_BLOCK)||s.is(Blocks.OBSIDIAN)
            ||s.is(Blocks.AMETHYST_BLOCK)||s.is(Blocks.SANDSTONE)||s.is(Blocks.RED_SANDSTONE)||s.is(Blocks.TUFF)
            ||s.is(Blocks.GRANITE)||s.is(Blocks.DIORITE)||s.is(Blocks.ANDESITE)||s.is(Blocks.BASALT)
            ||s.is(Blocks.SMOOTH_BASALT)||s.is(Blocks.BLACKSTONE)||s.is(Blocks.NETHERRACK)||s.is(Tags.Blocks.STONES)?1:0;
    }
    private static int key(ServerLevel l,BlockPos pos){return ((pos.getY()-l.getMinBuildHeight())<<8)|((pos.getZ()&15)<<4)|(pos.getX()&15);}
    private static void placed(BlockEvent.EntityPlaceEvent e){
        if(!(e.getLevel() instanceof ServerLevel l))return;
        var state=e.getPlacedBlock();
        // The casing can be placed, but every stroke mines freshly generated stone.
        if(state.is(StartContent.COBBLEFORGE.get())||(value(state)==0&&!HarvestSkill.tracksPlacement(state)&&OmniTool.soil(state)==0)){
            clearPlacedPlantOrBlock(l,e.getPos(),state);
            return;
        }
        markPlaced(l,e.getPos());
        if(state.getBlock() instanceof DoublePlantBlock){
            var partner=state.getOptionalValue(DoublePlantBlock.HALF).orElse(DoubleBlockHalf.LOWER)==DoubleBlockHalf.LOWER?e.getPos().above():e.getPos().below();
            if(partner.getY()>=l.getMinBuildHeight()&&partner.getY()<l.getMaxBuildHeight())markPlaced(l,partner);
        }
    }
    static void markPlaced(ServerLevel l,BlockPos pos){
        var chunk=l.getChunkAt(pos);
        if(chunk.getData(PLACED.get()).add(key(l,pos)))chunk.setUnsaved(true);
    }
    /** Move only the sparse occupied flags. Read every source before marking an adjacent destination. */
    public static void movePlaced(ServerLevel level,java.util.List<BlockPos> pushed,net.minecraft.core.Direction step){
        java.util.BitSet marked=null;
        for(int i=0;i<pushed.size();i++)if(clearPlaced(level,pushed.get(i))){
            if(marked==null)marked=new java.util.BitSet();marked.set(i);
        }
        if(marked!=null)for(int i=marked.nextSetBit(0);i>=0;i=marked.nextSetBit(i+1))markPlaced(level,pushed.get(i).relative(step));
    }
    /** Was the block at {@code pos} placed by a player (and so worth no skill or tool experience)? */
    static boolean isPlaced(ServerLevel l,BlockPos pos){
        var set=l.getChunkAt(pos).getExistingDataOrNull(PLACED.get());
        return set!=null&&set.contains(key(l,pos));
    }
    static boolean clearPlaced(ServerLevel l,BlockPos pos){
        var chunk=l.getChunkAt(pos);var set=chunk.getExistingDataOrNull(PLACED.get());
        if(set==null||!set.remove(key(l,pos)))return false;
        if(set.isEmpty())chunk.removeData(PLACED.get());
        chunk.setUnsaved(true);return true;
    }
    static boolean clearPlacedPlantOrBlock(ServerLevel l,BlockPos pos,BlockState state){
        boolean wasPlaced=clearPlaced(l,pos);
        if(state.getBlock() instanceof DoublePlantBlock){
            var partner=state.getOptionalValue(DoublePlantBlock.HALF).orElse(DoubleBlockHalf.LOWER)==DoubleBlockHalf.LOWER?pos.above():pos.below();
            if(partner.getY()>=l.getMinBuildHeight()&&partner.getY()<l.getMaxBuildHeight())wasPlaced|=clearPlaced(l,partner);
        }
        return wasPlaced;
    }
    // Creative, wrong-tool and non-skill breaks clear any stale placement flag at the cell.
    private static void unharvested(BlockEvent.BreakEvent e){
        if(e.getLevel() instanceof ServerLevel l && (e.getPlayer().isCreative() || !e.getPlayer().hasCorrectToolForDrops(e.getState(),l,e.getPos())
                || (value(e.getState())==0 && HarvestSkill.value(e.getState())==0
                    && !OmniTool.prospects(e.getPlayer().getMainHandItem(),e.getState()))))
            clearPlacedPlantOrBlock(l,e.getPos(),e.getState());
    }
    private static void drops(BlockDropsEvent e){
        int v=value(e.getState());
        if(v==0&&OmniTool.prospects(e.getTool(),e.getState()))v=1;
        if(v==0)return;
        if(clearPlaced(e.getLevel(),e.getPos()) || !(e.getBreaker() instanceof ServerPlayer p) || p instanceof FakePlayer
           ||p.isCreative()||p.isSpectator()||!e.getTool().is(ItemTags.PICKAXES)
           ||(e.getState().requiresCorrectToolForDrops()&&!e.getTool().isCorrectToolForDrops(e.getState())))return;
        // The placement ledger above rejects re-mining. A silk-touched ore never yields a second product.
        if((e.getState().is(Blocks.EMERALD_ORE)||e.getState().is(Blocks.DEEPSLATE_EMERALD_ORE))
                &&e.getDrops().stream().anyMatch(drop->drop.getItem().is(Items.EMERALD)))
            RewardDelivery.give(p,new ItemStack(CompactReactorContent.FLECK.get(),e.getState().is(Blocks.EMERALD_ORE)?1:4));
        if(v==3)MiningProof.ore(e,p);
        var d=data(p);long old=marks(p),next=TradeRanks.add(d,v+BeltContent.useBonus(p,e.getTool(),v));
        int r=rank(next);
        if(old==0)Copperline.say(p,"Mining ledger opened. Your first pocket turns up within 12 mining strokes. /copperline mining shows your rank. Spend XP with /copperline shop.");
        if(r>rank(old))Copperline.say(p,"Mining rank "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+". Base pocket chance: 1 in "+ODDS[TradeRanks.manual(r)-1]+"; pockets pay "+pocketXp(r)+" XP. Your lifetime practice also funds skill talents and masteries.");
        // A vein advances the trade for every actual block but only rolls one stroke's bonus per tick.
        long tick=p.server.overworld().getGameTime();
        if(d.contains("LastStroke")&&d.getLong("LastStroke")==tick)return;
        d.putLong("LastStroke",tick);
        var rand=p.getRandom();int dry=d.getInt("Dry")+1;
        int maxDry=OmniTool.dryLimit(d.getBoolean("Found")?Math.max(12,22-r):12,e.getTool(),e.getState());
        boolean find=dry>=maxDry||PassiveSkillEffects.find(p,"mining_prospector",rand,ODDS[TradeRanks.manual(r)-1],"mining_prospecting_mastery");
        int xp=rand.nextInt(3)==0?strokeXp(r):0;
        if(find){
            d.putBoolean("Found",true);d.putInt("Dry",0);xp+=pocketXp(r);
            ItemStack gift=v==3?oreSample(e,TradeRanks.manual(r)):ItemStack.EMPTY;
            if(gift.isEmpty())gift=MiningPockets.personal(p,r).roll(rand,false,PassiveSkillEffects.miningYield(p,true));
            else PassiveSkillEffects.richer(p,gift,PassiveSkillEffects.miningYield(p,true));
            ItemStack specimen=specimen(p,false);
            showPocket(p,gift,specimen,xp);
            Copperline.ring(e.getLevel(),e.getPos(),1.15f);
            RewardDelivery.give(p,gift);
            if(!specimen.isEmpty())RewardDelivery.give(p,specimen);
        }else d.putInt("Dry",dry);
        if(xp>0)p.giveExperiencePoints(xp);
    }
    /** Hand-sifting four cobblestone in a stream advances mining skill, rolls panning flecks and can hit a mineral pocket. */
    static void onHandSift(ServerPlayer p,BlockPos pos){
        if(p==null||p instanceof FakePlayer||p.isCreative()||p.isSpectator()||!p.isAlive())return;
        var l=p.serverLevel();
        var d=data(p);long old=marks(p),next=Math.min(Long.MAX_VALUE-2,old)+2;
        int r=rank(next);d.putLong("Marks",next);
        if(old==0)Copperline.say(p,"Mining ledger opened. Hand-sifting and pick work both advance your rank. /copperline mining shows your progress.");
        if(r>rank(old))Copperline.say(p,"Mining rank "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+". Base pocket chance: 1 in "+ODDS[TradeRanks.manual(r)-1]+"; pockets pay "+pocketXp(r)+" XP. Your lifetime practice also funds skill talents and masteries.");
        long tick=p.server.overworld().getGameTime();
        if(d.contains("LastStroke")&&d.getLong("LastStroke")==tick)return;
        d.putLong("LastStroke",tick);
        var rand=p.getRandom();int dry=d.getInt("Dry")+1;
        int maxDry=d.getBoolean("Found")?Math.max(12,22-r):12;
        boolean find=dry>=maxDry||PassiveSkillEffects.find(p,"mining_prospector",rand,ODDS[TradeRanks.manual(r)-1],"mining_prospecting_mastery");
        int xp=rand.nextInt(3)==0?strokeXp(r):0;
        if(find){
            d.putBoolean("Found",true);d.putInt("Dry",0);xp+=pocketXp(r);
            ItemStack gift=MiningPockets.personal(p,r).roll(rand,true,PassiveSkillEffects.handSiftingYield(p,true));
            ItemStack specimen=specimen(p,true);
            showPocket(p,gift,specimen,xp);
            Copperline.ring(l,pos,1.2f);
            RewardDelivery.give(p,gift);
            if(!specimen.isEmpty())RewardDelivery.give(p,specimen);
        }else{
            d.putInt("Dry",dry);
            if(r>=2&&rand.nextInt(100)<15+5*TradeRanks.manual(r)){
                ItemStack fleck=panningFleck(rand,TradeRanks.manual(r));
                PassiveSkillEffects.richer(p,fleck,PassiveSkillEffects.handSiftingYield(p,false));
                p.displayClientMessage(Component.literal("Stream find · +"+fleck.getCount()+" ")
                    .append(fleck.getHoverName()).withStyle(ChatFormatting.GOLD),true);
                RewardDelivery.give(p,fleck);
            }
        }
        if(xp>0)p.giveExperiencePoints(xp);
    }
    /** The ledger key of a golem's mineral pockets in {@link GolemSkills}. */
    static final String GOLEM_POCKETS="mining";
    /**
     * One golem stroke's pocket roll (#259): the gift, empty without a find, and the ledger to keep once the stroke
     * and its gift are stored. A stroke held for room keeps its roll, so retries never re-roll.
     */
    record GolemPocket(ItemStack gift,GolemSkills.Ledger ledger){
        boolean found(){return !gift.isEmpty();}
        /** The stroke's own drops with the gift added, as one list to store whole or not at all. */
        java.util.List<ItemStack> with(java.util.List<ItemStack> cut){
            if(gift.isEmpty())return cut;
            var all=new java.util.ArrayList<>(cut);all.add(gift.copy());return all;
        }
        void commit(GolemSkills skills){skills.record(GOLEM_POCKETS,ledger);}
    }
    static GolemPocket golemPocket(GolemSkills skills, RandomSource rand, ItemStack tool, BlockState state, ServerPlayer operator) {
        return rollPocket(skills, rand, tool, state, MiningPockets.worker(operator, skills));
    }
    static GolemPocket heldPocket(GolemPocket held, GolemSkills skills, ServerPlayer operator) {
        if (!held.found() || MiningPockets.worker(operator, skills).allows(held.gift())) return held;
        return new GolemPocket(new ItemStack(Items.COAL, 3), held.ledger());
    }
    static String companionInfo(GolemSkills skills, ServerPlayer operator) {
        var table = MiningPockets.worker(operator, skills);
        return IndustrialProfile.active(operator.server).id() + " · Finds at Mining " + table.rank() + " · " + table.next();
    }
    static GolemPocket rollPocket(GolemSkills skills, RandomSource rand, ItemStack tool, BlockState state, MiningPockets table) {
        int r=table.rank(),manual=TradeRanks.manual(r);
        var ledger=skills.ledger(GOLEM_POCKETS);
        int dry=ledger.dry()+1;
        int maxDry=OmniTool.dryLimit(ledger.found()?Math.max(12,22-r):12,tool,state);
        boolean find=dry>=maxDry||PassiveSkillEffects.find(rand,ODDS[manual-1],
            skills.talent("mining_prospector")+skills.talent("mining_prospecting_mastery"));
        if(!find)return new GolemPocket(ItemStack.EMPTY,new GolemSkills.Ledger(ledger.found(),dry));
        var gift=table.roll(rand,false,skills.talent("mining_mastery")+skills.talent("mining_rich_seams"));
        return new GolemPocket(gift,new GolemSkills.Ledger(true,0));
    }
    /** The base chance of a pocket at this many marks of practice, before bought talents: 1 in this. */
    static int pocketOdds(long marks){return ODDS[TradeRanks.manual(rank(marks))-1];}
    private static void showPocket(ServerPlayer player,ItemStack gift,ItemStack specimen,int xp){
        var toast=Component.literal("Mineral pocket · "+gift.getCount()+" ").append(gift.getHoverName());
        if(!specimen.isEmpty())toast.append(" + "+specimen.getCount()+" ").append(specimen.getHoverName());
        player.displayClientMessage(toast.append("  +"+xp+" XP").withStyle(ChatFormatting.GOLD),true);
    }
    /** Bought discoveries add a specimen after the original pocket. They neither replace its loot nor train skill XP. */
    static ItemStack specimen(ServerPlayer player,boolean handSift){
        int type=SkillTrees.rollDiscovery(player.getRandom(),SkillTrees.activeDiscoveries(player,SkillTrees.Skill.MINING));
        if(type<0)return ItemStack.EMPTY;
        String id=switch(type){case 0->"quartz_chips";case 1->"luminous_grit";case 2->"lapis_concentrate";default->"tin_fines";};
        var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id(id));
        if(item==Items.AIR)return ItemStack.EMPTY;
        return PassiveSkillEffects.richer(player,new ItemStack(item,2),handSift
            ?PassiveSkillEffects.handSiftingYield(player,true):PassiveSkillEffects.miningYield(player,true));
    }
    private static ItemStack panningFleck(RandomSource rng,int rank){
        int bonus=rank/3;
        return switch(rng.nextInt(4)){
            case 0 -> new ItemStack(AllItems.COPPER_NUGGET.get(),2+bonus);
            case 1 -> new ItemStack(AllItems.ZINC_NUGGET.get(),2+bonus);
            case 2 -> new ItemStack(Items.FLINT,1+bonus/2);
            default -> new ItemStack(BuiltInCoalDust.item(),1+bonus/2);
        };
    }
    static ItemStack panningPocket(RandomSource rng,int rank){
        int pool=rank>=6?8:rank>=3?6:4;
        return panSlot(rng.nextInt(pool),rank);
    }
    static ItemStack panSlot(int slot,int rank){
        int bonus=rank/3;
        return switch(slot){
            case 0 -> new ItemStack(AllItems.COPPER_NUGGET.get(),4+2*bonus);
            case 1 -> new ItemStack(AllItems.ZINC_NUGGET.get(),4+2*bonus);
            case 2 -> new ItemStack(Items.COAL,2+bonus);
            case 3 -> new ItemStack(Items.FLINT,3+bonus);
            case 4 -> new ItemStack(Items.RAW_COPPER,2+bonus);
            case 5 -> new ItemStack(AllItems.RAW_ZINC.get(),1+(bonus+1)/2);
            case 6 -> new ItemStack(Items.GOLD_NUGGET,4+2*bonus);
            default -> new ItemStack(Items.QUARTZ,1+(bonus+1)/2);
        };
    }
    private static final class BuiltInCoalDust {
        static net.minecraft.world.item.Item item(){
            var found=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Copperline.id("coal_dust"));
            return found==Items.AIR?Items.COAL:found;
        }
    }
    // Match an actual harvested product. Silk Touch, block-form ores and unknown mods keep the supply roll.
    private static ItemStack oreSample(BlockDropsEvent event,int rank){
        for(var entity:event.getDrops()){
            var drop=entity.getItem();
            if(drop.is(Items.COAL)||drop.is(Items.REDSTONE)||drop.is(Items.LAPIS_LAZULI)||drop.is(Items.RAW_COPPER)||drop.is(Items.GOLD_NUGGET))
                return drop.copyWithCount(rank>=7?3:rank>=4?2:1);
            if(drop.is(Items.RAW_IRON)||drop.is(Items.QUARTZ)||drop.is(AllItems.RAW_ZINC.get()))
                return drop.copyWithCount(rank>=10?3:rank>=4?2:1);
            if(drop.is(Items.RAW_GOLD))
                return drop.copyWithCount(rank>=10?3:rank>=7?2:1);
            if(rank>=4&&(drop.is(Items.DIAMOND)||drop.is(Items.EMERALD)))
                return drop.copyWithCount(rank>=10?2:1);
        }
        return ItemStack.EMPTY;
    }
    static ItemStack supply(RandomSource rng,int rank){
        int pool=rank>=9?15:rank>=6?14:rank>=3?11:8;
        int slot=rng.nextInt(pool),bonus=rank/3;
        if(slot==13)return rng.nextBoolean()?new ItemStack(Items.QUARTZ,1+(bonus+1)/2):new ItemStack(Items.GOLD_NUGGET,4+2*bonus);
        if(slot==14)return new ItemStack(Items.DIAMOND);
        return supplySlot(slot,rank);
    }
    static ItemStack supplySlot(int slot,int rank){
        int bonus=rank/3;
        return switch(slot){
            case 0 -> new ItemStack(Items.COAL,3+bonus);
            case 1,2 -> new ItemStack(Items.ANDESITE,3+bonus);
            case 3 -> new ItemStack(Items.FLINT,3+bonus);
            case 4 -> new ItemStack(Items.IRON_NUGGET,4+2*bonus);
            case 5,6 -> new ItemStack(AllItems.COPPER_NUGGET.get(),4+2*bonus);
            case 7 -> new ItemStack(AllItems.ZINC_NUGGET.get(),4+2*bonus);
            case 8 -> new ItemStack(Items.RAW_IRON,1+(bonus+1)/2);
            case 9 -> new ItemStack(Items.RAW_COPPER,2+bonus);
            case 10 -> new ItemStack(AllItems.RAW_ZINC.get(),1+(bonus+1)/2);
            case 11 -> new ItemStack(Items.REDSTONE,2+bonus);
            case 12 -> new ItemStack(Items.LAPIS_LAZULI,2+bonus);
            default -> throw new IllegalArgumentException("Unknown supply slot " + slot);
        };
    }
    static String summary(ServerPlayer p){
        long n=marks(p);int r=rank(n);
        return "Mining "+r+"/"+START.length+" · "+TradeRanks.title(NAMES,r)+" · "+n+" marks"
            +(r<START.length?" · "+(START[r]-n)+" to "+TradeRanks.title(NAMES,r+1):" · highest rank")
            +" (base 1 in "+ODDS[TradeRanks.manual(r)-1]+" pocket, +"+pocketXp(r)+" XP; talents can improve rewards)\n"
            +IndustrialProfile.active(p.server).id()+" · "+MiningPockets.personal(p,r).next();
    }
    private static void commands(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("copperline").then(Commands.literal("mining").executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();
            Copperline.say(p,summary(p)+". Quarry stone earns 1 mark and ore earns 3. Each swing can uncover a richer supply pocket and vanilla XP.");
            return 1;
        })));
    }
}
