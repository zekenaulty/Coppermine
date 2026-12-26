package dev.zythis.coppermine;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** The personal atlas records travel. The dimension counter measures new terrain admitted by the server. */
@EventBusSubscriber(modid = "coppermine")
public final class ExplorationSkill {
    private static final int[] THRESHOLDS = {0, 32, 128, 384, 1024};
    private static final String[] TITLES = {"Walker", "Scout", "Wayfinder", "Surveyor", "Cartographer"};
    private ExplorationSkill() {}

    static CompoundTag atlas(ServerPlayer player) { return Copperline.child(Copperline.data(player), "TravelAtlas"); }
    static int rank(long chunks) {
        int rank = 0;
        while (rank + 1 < THRESHOLDS.length && chunks >= THRESHOLDS[rank + 1]) rank++;
        return rank;
    }
    /** One bit per chunk in a 32 by 32 region. The dimension is part of the address. */
    static boolean visit(CompoundTag atlas, String dimension, int x, int z) {
        CompoundTag regions = Copperline.child(Copperline.child(atlas, "Maps"), dimension);
        String key = (x >> 5) + "," + (z >> 5);
        int index = (x & 31) + ((z & 31) << 5);
        long[] bits = regions.getLongArray(key);
        if (bits.length != 16) bits = java.util.Arrays.copyOf(bits, 16);
        int word = index >>> 6;
        long mask = 1L << (index & 63);
        if ((bits[word] & mask) != 0) return false;
        bits[word] |= mask;
        regions.putLongArray(key, bits);
        atlas.putLong("Charted", Math.min(Long.MAX_VALUE - 1, Math.max(0, atlas.getLong("Charted"))) + 1);
        return true;
    }
    // Crossing the aisle or logging back into a pending return must never train equipment or the atlas.
    private static boolean exploring(ServerPlayer player) {
        return !player.isSpectator() && !player.isCreative() && !(player instanceof FakePlayer)
                && !FoldGallery.inside(player) && !FoldGallery.crossing(player);
    }
    static void travel(ServerPlayer player, int x, int z) {
        if (!exploring(player)) return;
        // Login and section changes both supply the destination chunk. The Hub claim covers its full height.
        if (HubContent.exhibit(player.level(), new BlockPos(x << 4, 0, z << 4))) return;
        var atlas = atlas(player);
        if (!visit(atlas, player.level().dimension().location().toString(), x, z)) return;
        for(var stack:player.getArmorSlots())if(stack.getItem() instanceof EquipmentContent.Armor)
            EquipmentProgress.experience(stack,"Travel",1);
        for(var item:java.util.List.of(EquipmentContent.HARNESS.get(),EquipmentContent.ANKLET.get(),EquipmentContent.LENS.get()))
            EquipmentProgress.experience(EquipmentContent.accessory(player,item),"Travel",1);
        long charted = atlas.getLong("Charted");
        int grade = rank(charted);
        if (charted % 16 == 0) player.giveExperiencePoints(2 + grade);
        if (grade > rank(charted - 1))
            player.displayClientMessage(Component.literal("Exploration · " + TITLES[grade] + " · " + charted + " chunks charted"), true);
    }
    @SubscribeEvent static void moved(EntityEvent.EnteringSection event) {
        if (event.getEntity() instanceof ServerPlayer player && exploring(player)) {
            var pos = event.getNewPos();
            if (event.didChunkChange()) travel(player, pos.x(), pos.z());
            discover(player);
        }
    }
    private static void discover(ServerPlayer player) {
        ExplorationSites.arrival(player.serverLevel(), player.blockPosition()).ifPresent(site ->
            discover(player, site.type(), site.center(), switch (site.type()) {
                case LANDFORM -> "natural landmark"; case VILLAGE -> "settlement"; case DUNGEON -> "vault";
            }));
    }
    /** Both persisted structure arrivals and real encounter entries share the same personal atlas. */
    static boolean discover(ServerPlayer player, ExplorationSites.Type type, BlockPos center, String title) {
        if (!exploring(player)) return false;
        if (HubContent.exhibit(player.level(), center)) return false;
        var atlas = atlas(player);
        var sites = Copperline.child(Copperline.child(atlas,"Landmarks"),player.level().dimension().location().toString());
        // Revisits change the return bearing without paying a second discovery reward.
        Copperline.child(atlas, "LastSurvey").putLong(player.level().dimension().location().toString(), center.asLong());
        String key = Long.toString(center.asLong());
        if (sites.contains(key)) return false;
        sites.putString(key,type.name());
        atlas.putLong("Discoveries", Math.min(Long.MAX_VALUE - 1, Math.max(0, atlas.getLong("Discoveries"))) + 1);
        int reward=EquipmentContent.accessory(player,EquipmentContent.LENS.get()).isEmpty()?8:10;
        // Carry fractional paid bonuses across unique sites, rather than rounding small XP rewards away.
        double carry=atlas.getDouble("SurveyXpRemainder");
        if(!Double.isFinite(carry)||carry<0||carry>=1)carry=0;
        double extra=reward*(SkillTrees.value(player,"exploration_survey")
            +SkillTrees.explorationMastery(player,SkillTrees.ExplorationBenefit.SURVEY)
            +SkillTrees.value(player,"exploration_cartography_mastery"))+carry;
        int bonus=(int)Math.floor(extra+1e-9);
        atlas.putDouble("SurveyXpRemainder",Math.max(0,extra-bonus));
        reward+=bonus;
        player.giveExperiencePoints(reward);
        player.displayClientMessage(Component.literal("Site surveyed · " + title + " · +"+reward+" XP"), true);
        return true;
    }
    @SubscribeEvent static void arrived(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) travel(p, p.chunkPosition().x, p.chunkPosition().z);
    }

    static final class GenerationCount extends SavedData {
        long count;
        static GenerationCount of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(GenerationCount::new, GenerationCount::load), "coppermine_generation_count");
        }
        private static GenerationCount load(CompoundTag tag, HolderLookup.Provider ignored) {
            var value = new GenerationCount();
            value.count = tag.getLong("Chunks");
            return value;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider ignored) {
            tag.putLong("Chunks", count);
            return tag;
        }
    }
    @SubscribeEvent static void generated(ChunkEvent.Load event) {
        if (event.isNewChunk() && event.getLevel() instanceof ServerLevel level) {
            var count = GenerationCount.of(level);
            count.count++;
            count.setDirty();
        }
    }
    static String summary(ServerPlayer player) {
        long charted = atlas(player).getLong("Charted");
        int grade = rank(charted);
        return "Exploration " + (grade+1) + "/" + TITLES.length + " · " + TITLES[grade] + " · " + charted
            + " different chunks visited" + (grade+1 < TITLES.length ? " · next rank at " + THRESHOLDS[grade+1] : "")
            + " · " + atlas(player).getLong("Discoveries") + " sites surveyed. This dimension has generated "
            + GenerationCount.of(player.serverLevel()).count + " new chunks since tracking began."
            + DungeonProgress.summary(player);
    }
    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("survey")
            .then(Commands.literal("back").executes(ctx -> SurveyReturn.back(ctx.getSource().getPlayerOrException())))));
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("exploration").executes(ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            Copperline.say(player, summary(player));
            return 1;
        })));
    }
}
