package dev.zythis.coppermine;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ReactorHarvestGameTests {
    private static final String BATCH = "reactor_harvest";
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private record Bay(BlockPos pos, ServerPlayer player, CompactReactorEntity reactor) {}

    private static Bay stocked(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, CompactReactorContent.BLOCK.get().defaultBlockState()
                .setValue(HORIZONTAL_FACING, Direction.SOUTH));
        level.setBlockAndUpdate(pos.west(), CompactReactorContent.HEADER.get().defaultBlockState()
                .setValue(HORIZONTAL_FACING, Direction.EAST));
        level.setBlockAndUpdate(pos.west().above(), CompactReactorContent.FIN.get().defaultBlockState());
        var player = IntegratedKilnGameTests.actor(h, pos);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        var reactor = (CompactReactorEntity) level.getBlockEntity(pos);
        var rack = reactor.rack;
        rack.setStackInSlot(CompactReactorEntity.FUEL, new ItemStack(CompactReactorContent.FUEL.get(), 2));
        rack.setStackInSlot(CompactReactorEntity.CORE, new ItemStack(AdvancedWorksContent.COG_CORES.getFirst().get()));
        rack.setStackInSlot(CompactReactorEntity.SPENT, new ItemStack(CompactReactorContent.SPENT.get(), 3));
        rack.setStackInSlot(CompactReactorEntity.BONUS, new ItemStack(CompactReactorContent.FLECK.get(), 4));
        var saved = reactor.saveWithoutMetadata(level.registryAccess());
        saved.putInt("Completed", 6);
        saved.putInt("Cycle", 3);
        saved.putInt("Credit", 3_000);
        reactor.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(reactor.jacket.configure(player, ReactorJacket.Side.LEFT, true), "could not fit test bank");
        return new Bay(pos, player, reactor);
    }

    private static ItemStack packed(CompactReactorEntity reactor) {
        var item = new ItemStack(CompactReactorContent.BLOCK.get());
        item.applyComponents(reactor.collectComponents());
        return item;
    }

    private static void harvest(GameTestHelper h, GameType mode, ItemStack tool) {
        var bay = stocked(h);
        var level = h.getLevel();
        var pos = bay.pos();
        var player = bay.player();
        var old = bay.reactor();
        var viewer = IntegratedKilnGameTests.actor(h, pos);
        var menu = new CompactReactorMenu(1, viewer.getInventory(), old);
        viewer.containerMenu = menu;
        h.assertTrue(menu.stillValid(viewer), "viewer did not start live");
        var port = old.port;
        var expected = packed(old);
        player.setGameMode(mode);
        player.setItemInHand(HAND, tool);
        h.assertTrue(player.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "native player break failed");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
        h.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst().getItem(), expected),
                "expected exactly one packed controller, got " + drops);
        h.assertTrue(level.getBlockState(pos.west()).is(CompactReactorContent.HEADER.get())
                && level.getBlockState(pos.west().above()).is(CompactReactorContent.FIN.get()), "lost bank");
        player.setGameMode(GameType.SURVIVAL);
        var drop = drops.getFirst();
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        var bag = player.getInventory();
        int slot = bag.findSlotMatchingItem(expected);
        h.assertTrue(drop.isRemoved() && slot >= 0 && slot < 9 && bag.countItem(expected.getItem()) == 1,
                "expected one collected controller in the nearly empty hotbar");
        bag.selected = slot;
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), HAND,
                new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, .5, 0), Direction.UP, pos.below(), false));
        h.assertTrue(player.getMainHandItem().isEmpty() && level.getBlockEntity(pos) instanceof CompactReactorEntity,
                "one controller did not place");
        var moved = (CompactReactorEntity) level.getBlockEntity(pos);
        h.assertTrue(moved != old && !menu.stillValid(viewer) && !menu.clickMenuButton(viewer, 1)
                && menu.quickMoveStack(viewer, 2).isEmpty() && port.getStackInSlot(0).isEmpty()
                && port.extractItem(1, 3, false).isEmpty()
                && port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false).getCount() == 1,
                "stale access after same-site replacement");
        h.assertTrue(!moved.enabled() && moved.jacket.mask() == 0 && moved.remaining() == 3_000 && moved.xp() == 6
                && moved.saveWithoutMetadata(level.registryAccess()).getInt("Cycle") == 3
                && moved.rack.getStackInSlot(0).getCount() == 2 && moved.rack.getStackInSlot(1).getCount() == 1
                && moved.rack.getStackInSlot(2).getCount() == 3 && moved.rack.getStackInSlot(3).getCount() == 4
                && ItemStack.matches(expected, packed(moved)), "cargo, credit or site rights changed on return");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void bareHandRecoversPaidReactor(GameTestHelper h) {
        harvest(h, GameType.SURVIVAL, ItemStack.EMPTY);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void pickaxeRecoversPaidReactor(GameTestHelper h) {
        harvest(h, GameType.SURVIVAL, new ItemStack(Items.DIAMOND_PICKAXE));
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void creativeBreakStillReturnsCargoOnce(GameTestHelper h) {
        harvest(h, GameType.CREATIVE, ItemStack.EMPTY);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void cancelledBreakKeepsTheLiveController(GameTestHelper h) {
        var bay = stocked(h);
        var level = h.getLevel();
        var before = bay.reactor().saveWithoutMetadata(level.registryAccess());
        Consumer<BlockEvent.BreakEvent> cancel = event -> {
            if (event.getPlayer() == bay.player() && event.getPos().equals(bay.pos())) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(cancel);
        try {
            h.assertTrue(!bay.player().gameMode.destroyBlock(bay.pos()), "cancelled break succeeded");
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        h.assertTrue(level.getBlockEntity(bay.pos()) == bay.reactor()
                && bay.reactor().saveWithoutMetadata(level.registryAccess()).equals(before)
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(bay.pos()).inflate(1.5)).isEmpty(),
                "cancelled break paid out or changed the controller");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void toolSpeedAndHarvestVetoStayIndependent(GameTestHelper h) {
        var bay = stocked(h);
        var state = bay.reactor().getBlockState();
        var player = bay.player();
        var level = h.getLevel();
        player.setItemInHand(HAND, ItemStack.EMPTY);
        float byHand = state.getDestroyProgress(player, level, bay.pos());
        h.assertTrue(byHand > 0 && state.canHarvestBlock(level, bay.pos(), player), "bare hand cannot recover cargo");
        player.setItemInHand(HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(state.getDestroyProgress(player, level, bay.pos()) > byHand, "pick lost its speed advantage");
        Consumer<PlayerEvent.HarvestCheck> veto = event -> {
            if (event.getEntity() == player && event.getPos().equals(bay.pos())) event.setCanHarvest(false);
        };
        NeoForge.EVENT_BUS.addListener(veto);
        try {
            h.assertTrue(!state.canHarvestBlock(level, bay.pos(), player), "native harvest veto ignored");
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        h.succeed();
    }
}
