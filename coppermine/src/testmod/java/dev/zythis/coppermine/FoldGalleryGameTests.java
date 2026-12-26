package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Use real protected cells and native travel with the same FTB players as the arena tests. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FoldGalleryGameTests {
    private FoldGalleryGameTests() {}

    // The flat GameTest world can have its default spawn high above the ground.
    private static BlockPos spawn;
    private static float angle;

    @net.minecraft.gametest.framework.BeforeBatch(batch = "gallery")
    public static void surfaceSpawn(net.minecraft.server.level.ServerLevel world) {
        spawn = world.getSharedSpawnPos();
        angle = world.getSharedSpawnAngle();
        world.setDefaultSpawnPos(world.getHeightmapPos(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn), angle);
    }

    @net.minecraft.gametest.framework.AfterBatch(batch = "gallery")
    public static void restoreSpawn(net.minecraft.server.level.ServerLevel world) {
        world.setDefaultSpawnPos(spawn, angle);
    }

    private static BlockPos place(ServerPlayer p) {
        p.setOnGround(true);
        var pos = p.blockPosition().south(2);
        p.serverLevel().setBlockAndUpdate(pos, TieredStorageContent.barrel(StorageTier.COPPER).defaultBlockState());
        p.getInventory().setItem(12, new ItemStack(Items.DIAMOND, 23));
        return pos;
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void perchedPetsStayWithTheirOwner(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var source = FoldGallery.source(p, place(p));
        var parrot = new net.minecraft.nbt.CompoundTag();
        parrot.putString("id", "minecraft:parrot");
        h.assertTrue(source != null && p.setEntityOnShoulder(parrot), "shoulder fixture failed");
        h.assertFalse(FoldGallery.enter(p, source), "left passenger allowed");
        h.assertTrue(p.setEntityOnShoulder(parrot.copy()), "right shoulder fixture failed");
        p.getShoulderEntityLeft().remove("id");
        h.assertFalse(FoldGallery.enter(p, source), "right passenger allowed");
        h.assertTrue(p.level() == h.getLevel() && !p.getShoulderEntityRight().isEmpty(), "pet lost");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void emptyShellReturnsTheActualPlayerAndRejectsRemoteActions(GameTestHelper h) {
        var scope = new MonsterArenaProtectionGameTests.Scope(h);
        var p = scope.actor();
        var pos = place(p);
        var origin = p.position();
        var source = FoldGallery.source(p, pos);
        p.setOnGround(false);
        p.fallDistance = 12;
        h.assertFalse(FoldGallery.enter(p, source), "visitor escaped a fall");
        p.fallDistance = 0;
        p.setOnGround(true);
        p.inventoryMenu.setCarried(new ItemStack(Items.BRICK));
        h.assertFalse(FoldGallery.enter(p, source), "cursor allowed");
        p.inventoryMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(FoldGallery.enter(p, source) && FoldGallery.inside(p), "protected entry failed");
        h.assertFalse(FoldGallery.enter(p, source), "recursive return overwrite");
        h.assertFalse(p.connection.shouldHandleMessage(new ServerboundSetCarriedItemPacket(2)), "inventory packet accepted");
        float before = p.getFoodData().getExhaustionLevel();
        p.causeFoodExhaustion(2);
        h.assertTrue(p.getFoodData().getExhaustionLevel() == before, "walk cost hunger");
        var world = p.serverLevel();
        var dropped = new ItemEntity(world, p.getX(), p.getY(), p.getZ(), new ItemStack(Items.DIAMOND));
        h.assertFalse(world.addFreshEntity(dropped), "collectible item in aisle");
        p.hurt(world.damageSources().genericKill(), 10000);
        h.assertTrue(p.isAlive() && FoldGallery.inside(p), "visitor died");
        h.assertTrue(FoldGallery.leave(p) && p.level() == h.getLevel() && p.position().equals(origin), "departure lost");
        h.assertFalse(FoldGallery.leave(p), "double return");
        p.causeFoodExhaustion(2);
        h.assertTrue(p.getFoodData().getExhaustionLevel() == before + 2, "hunger did not resume");
        h.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 23
                && p.getInventory().getItem(12).getCount() == 23, "inventory changed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void removalAndBlockedReturnUseNearbyFooting(GameTestHelper h) {
        var scope = new MonsterArenaProtectionGameTests.Scope(h);
        var p = scope.actor();
        var pos = place(p);
        var feet = p.blockPosition();
        var site = FoldGallery.source(p, pos);
        h.assertTrue(FoldGallery.enter(p, site), "entry failed");
        var outside = h.getLevel();
        outside.setBlockAndUpdate(feet.east().below(), Blocks.STONE.defaultBlockState());
        outside.setBlockAndUpdate(feet.east(), Blocks.AIR.defaultBlockState());
        outside.setBlockAndUpdate(feet.east().above(), Blocks.AIR.defaultBlockState());
        outside.setBlockAndUpdate(feet, Blocks.STONE.defaultBlockState());
        outside.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        outside.setBlockAndUpdate(pos, TieredStorageContent.barrel(StorageTier.COPPER).defaultBlockState());
        FoldGallery.tick(p, p.server.getTickCount());
        h.assertTrue(p.level() == outside && !p.blockPosition().equals(feet)
                && HubContent.safeHome(outside, p.blockPosition()), "blocked origin was unsafe");
        h.assertFalse(site.valid(p), "replacement inherited a lease");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void openTrapdoorCannotServeAsReturnFooting(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var site = FoldGallery.source(p, place(p));
        var feet = p.blockPosition();
        h.assertTrue(FoldGallery.enter(p, site), "entry failed");
        var outside = h.getLevel();
        outside.setBlockAndUpdate(feet.below(), Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN, true));
        outside.setBlockAndUpdate(feet.east().below(), Blocks.STONE.defaultBlockState());
        outside.setBlockAndUpdate(feet.east(), Blocks.AIR.defaultBlockState());
        outside.setBlockAndUpdate(feet.east().above(), Blocks.AIR.defaultBlockState());
        h.assertTrue(outside.getBlockState(feet.below()).getValue(net.minecraft.world.level.block.TrapDoorBlock.OPEN),
                "trapdoor closed before the return");
        h.assertTrue(FoldGallery.leave(p) && p.level() == outside && !p.blockPosition().equals(feet)
                && HubContent.safeHome(outside, p.blockPosition()), "returned above the open shaft");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void twoVisitorsSeparateAndRecoverAfterLogoutAndRevocation(GameTestHelper h) {
        var scope = new MonsterArenaProtectionGameTests.Scope(h);
        var p = scope.actor();
        var pos = place(p);
        var q = scope.actor();
        q.moveTo(p.getX() + 1, p.getY(), p.getZ(), 0, 0);
        h.getLevel().setBlockAndUpdate(q.blockPosition().below(), Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(q.blockPosition(), Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(q.blockPosition().above(), Blocks.AIR.defaultBlockState());
        var source = FoldGallery.source(p, pos);
        q.setOnGround(true);
        var second = FoldGallery.source(q, pos);
        h.assertTrue(FoldGallery.enter(p, source) && FoldGallery.enter(q, second), "second visit failed");
        h.assertTrue(p.distanceTo(q) > 1500, "visitors share tracking range");
        FoldGallery.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
        // Model the stale saved coordinates of someone connecting after their room was reassigned.
        var stillVisiting = q.position();
        p.moveTo(q.getX() + .1, q.getY(), q.getZ(), 0, 0);
        FoldGallery.login(new PlayerEvent.PlayerLoggedInEvent(p));
        FoldGallery.tick(p, 19);
        h.assertTrue(!p.broadcastToPlayer(q) && !q.broadcastToPlayer(p)
                && !p.isPushable() && !q.isPushable(), "a reconnect could see or push the next visitor");
        FoldGallery.tick(p, 20);
        h.assertTrue(p.isPushable() && q.position().equals(stillVisiting), "recovery changed other visitor or collisions");
        h.assertTrue(p.level() == h.getLevel() && FoldGallery.inside(q), "disconnect affected other visitor");
        var api = FTBChunksAPI.api().getManager();
        var chunk = new ChunkDimPos(h.getLevel(), pos);
        h.assertTrue(api.getChunk(chunk) == null, "source fixture must be public");
        scope.newClaims.add(chunk);
        h.assertTrue(api.getOrCreateData(p).claim(scope.source().withLevel(h.getLevel()), chunk, false).isSuccess(),
                "could not change access");
        FoldGallery.tick(q, q.server.getTickCount());
        h.assertFalse(second.valid(q), "foreign claim retained access");
        h.assertTrue(q.level() == h.getLevel() && HubContent.safeHome(h.getLevel(), q.blockPosition())
                && StationEndpoint.canAccess(q, h.getLevel(), q.blockPosition(), net.minecraft.world.InteractionHand.MAIN_HAND),
                "guest did not reach safe ground outside the revoked claim");
        var unloaded = new BlockPos(25_000_000, 80, 25_000_000);
        h.assertFalse(new FoldGallery.Source(h.getLevel(), unloaded, source.barrel(), source.lifetime(), null).valid(p),
                "unloaded source still valid");
        h.assertFalse(Postmark.loaded(h.getLevel(), unloaded), "authorization loaded a chunk");
        h.succeed();
    }
}
