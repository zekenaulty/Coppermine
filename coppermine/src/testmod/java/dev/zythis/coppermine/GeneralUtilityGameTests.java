package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GeneralUtilityGameTests {
    private static ServerPlayer actor(GameTestHelper h, int rank) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "FieldWorker"));
        p.setGameMode(GameType.SURVIVAL);
        var at = h.absolutePos(new BlockPos(3, 3, 3));
        p.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        p.setShiftKeyDown(false);
        var ranks = Copperline.child(SkillTrees.allocation(p, SkillTrees.Skill.GENERAL), "Ranks");
        ranks.putInt("general_gather", rank);
        ranks.putInt("general_trail", 1);
        ranks.putInt("general_wayback", 1);
        return p;
    }

    private static int run(ServerPlayer p, String command) throws Exception {
        return p.server.getCommands().getDispatcher().execute("coppermine " + command,
            p.createCommandSourceStack().withPermission(0));
    }

    private static ItemEntity harvest(ServerPlayer p, ItemStack stack, double offset) {
        var level = p.serverLevel();
        var item = new ItemEntity(level, p.getX() + offset, p.getY() + .25, p.getZ(), stack);
        item.setNoPickUpDelay();
        GeneralUtility.harvest(new BlockDropsEvent(level, item.blockPosition(), Blocks.STONE.defaultBlockState(),
            null, List.of(item), p, ItemStack.EMPTY));
        level.addFreshEntity(item);
        return item;
    }

    @GameTest(template = "test_room")
    public static void gatheringUsesOnlyPersonalVisibleHarvestAndNativeRoom(GameTestHelper h) throws Exception {
        var p = actor(h, 1);
        var friend = actor(h, 3);
        var ore = harvest(p, new ItemStack(Items.COAL, 4), 1.5);
        var distant = harvest(p, new ItemStack(Items.COAL), 2.5);
        var delayed = harvest(p, new ItemStack(Items.COAL), 1);
        delayed.setDefaultPickUpDelay();
        var reserved = harvest(p, new ItemStack(Items.COAL), 1);
        reserved.setTarget(friend.getUUID());
        var merged = harvest(p, new ItemStack(Items.COAL), 1);
        merged.getItem().grow(1);
        var replaced = harvest(p, new ItemStack(Items.COAL, 4), 1);
        replaced.getItem().shrink(1);
        replaced.setItem(replaced.getItem().copyWithCount(4)); // native merge into a partial stack keeps its UUID
        var other = harvest(friend, new ItemStack(Items.COAL), 1);
        var behind = harvest(p, new ItemStack(Items.COAL), -1.9);
        var wall = p.blockPosition().west();
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(wall.above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(run(p, "gather") == 4 && ore.isRemoved() && p.getInventory().countItem(Items.COAL) == 4,
            "should collect exactly the personal reachable stack");
        for (var drop : List.of(distant, delayed, reserved, merged, replaced, other, behind))
            h.assertTrue(drop.isAlive(), "took a blocked drop or someone else's harvest");
        for (int i = 0; i < 36; i++) friend.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        h.assertTrue(run(friend, "gather") == 0 && other.isAlive() && other.getItem().getCount() == 1,
            "full inventory consumed an item");
        p.discard();
        friend.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void familiarUsesMatchingComponentsAndBeltFiltersWithoutStackingMagnets(GameTestHelper h) throws Exception {
        var p = actor(h, 3);
        Copperline.child(SkillTrees.allocation(p, SkillTrees.Skill.GENERAL), "Ranks").putInt("general_familiar", 1);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, p.registryAccess());
        BeltContent.insert(stock, new ItemStack(Items.COAL));
        data.putInt("FilterMode", 2);
        Copperline.child(data, "Filter").putString("0", "minecraft:flint");
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        p.setItemInHand(InteractionHand.OFF_HAND, belt);
        p.getInventory().add(new ItemStack(Items.FLINT));
        p.getInventory().add(new ItemStack(Items.WHEAT));
        var named = new ItemStack(Items.COAL);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Marked"));
        var coal = harvest(p, new ItemStack(Items.COAL, 3), 3.5);
        var wheat = harvest(p, new ItemStack(Items.WHEAT), 2.5);
        var denied = harvest(p, new ItemStack(Items.FLINT), 1.5);
        var stranger = harvest(p, new ItemStack(Items.STICK), 1.5);
        var variant = harvest(p, named, 1.5);
        h.assertTrue(run(p, "gather") == 4 && coal.isRemoved() && wheat.isRemoved()
            && denied.isAlive() && stranger.isAlive() && variant.isAlive(), "familiarity, filters or reach mismatch");
        var magnet = actor(h, 3);
        var equipped = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(equipped, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(equipped, new ItemStack(BeltContent.MAGNET.get()));
        magnet.setItemInHand(InteractionHand.OFF_HAND, equipped);
        var distant = harvest(magnet, new ItemStack(Items.COAL), 3.5);
        h.assertTrue(run(magnet, "gather") == 0 && distant.isAlive(), "extended an active magnet");
        p.discard();
        magnet.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void bearingsArePrivateBoundedWorldDirectionsAndNeverTeleport(GameTestHelper h) throws Exception {
        var p = actor(h, 2);
        var friend = actor(h, 2);
        h.assertTrue(run(p, "trail") == 0 && run(p, "trail back") == 0, "invented an unvisited point");
        var at = p.blockPosition();
        h.assertTrue(run(p, "trail mark") == 1, "could not save a marker");
        var tossed = new ItemEntity(h.getLevel(), p.getX(), p.getY(), p.getZ(), new ItemStack(Items.STICK));
        NeoForge.EVENT_BUS.post(new ItemTossEvent(tossed, p));
        tossed.discard();
        p.setPos(p.position().add(2, 0, 1));
        var here = p.position();
        h.assertTrue(run(p, "trail back") == 1 && run(p, "trail") == 1 && here.equals(p.position()),
            "bearing moved the player or relied on a live item");
        h.assertTrue(run(friend, "trail back") == 0 && run(friend, "trail") == 0, "leaked another player's marker");
        var spot = Copperline.data(p).getCompound("GeneralLastToss");
        h.assertTrue(spot.getLong("Position") == at.asLong() && !spot.hasUUID("Owner"), "expected a fixed personal drop spot");
        spot.putLong("Time", spot.getLong("Time") - 6000);
        h.assertTrue(run(p, "trail") == 0 && run(p, "trail back") == 1, "toss expiry affected the saved mark");
        h.assertTrue(GeneralUtility.compass(new BlockPos(0, 0, -2)).equals("N")
            && GeneralUtility.compass(new BlockPos(-1, 1, 1)).equals("SW")
            && GeneralUtility.compass(new BlockPos(1, -3, 0)).equals("E"), "compass is inverted");
        GeneralSkills.toggle(p, "general_wayback");
        h.assertTrue(run(p, "trail mark") == 0 && run(p, "trail back") == 0, "disabled return perk worked");
        GeneralSkills.toggle(p, "general_wayback");
        Copperline.data(p).getCompound("GeneralWayback").putString("World", "minecraft:the_nether");
        h.assertTrue(run(p, "trail back") == 0, "used coordinates from a different world");
        p.discard();
        friend.discard();
        h.succeed();
    }
}
