package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import dev.zythis.coppermine.CopperlineConduitBlock.Link;
import dev.zythis.coppermine.CopperlineConduitEntity.ItemMode;

/** Conduit faces pull from and push into neighbouring inventories, Ender IO style, on their own. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitItemGameTests {
    private static ChestBlockEntity chest(GameTestHelper h, BlockPos local) {
        h.setBlock(local, Blocks.CHEST);
        return (ChestBlockEntity) h.getBlockEntity(local);
    }

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return (CopperlineConduitEntity) h.getBlockEntity(local);
    }

    private static int count(ChestBlockEntity chest) {
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) n += chest.getItem(i).getCount();
        return n;
    }

    /** Lets a test player open menus: a real channel that drops what it is sent. */
    static void localConnection(net.minecraft.server.level.ServerPlayer player) {
        var wire = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
        };
    }

    private static void redraw(GameTestHelper h, BlockPos local) {
        var at = h.absolutePos(local);
        var state = h.getLevel().getBlockState(at);
        h.getLevel().setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().computeArms(h.getLevel(), at, state));
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void anExtractingFaceMovesStacksToEachInsertingFaceInTurn(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 1, 3));
        var first = chest(h, new BlockPos(5, 1, 2));
        var second = chest(h, new BlockPos(5, 1, 4));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        conduit(h, new BlockPos(3, 1, 3));
        var hub = conduit(h, new BlockPos(4, 1, 3));
        var north = conduit(h, new BlockPos(4, 1, 2));
        var south = conduit(h, new BlockPos(4, 1, 4));
        source.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        source.setItem(1, new ItemStack(Items.COBBLESTONE, 64));
        pull.setItemMode(Direction.WEST, ItemMode.EXTRACT);
        north.setItemMode(Direction.EAST, ItemMode.INSERT);
        south.setItemMode(Direction.EAST, ItemMode.INSERT);
        // The hub touches no inventory, so its faces stay off and it only carries the items through.
        h.assertTrue(hub.itemMode(Direction.EAST) == ItemMode.OFF, "a passive segment began with a port");
        for (var at : new BlockPos[]{new BlockPos(2, 1, 3), new BlockPos(4, 1, 2), new BlockPos(4, 1, 4)}) redraw(h, at);
        h.assertTrue(h.getBlockState(new BlockPos(2, 1, 3)).getValue(CopperlineConduitBlock.WEST) == Link.EXTRACT, "no cog on the extracting face");
        h.assertTrue(h.getBlockState(new BlockPos(4, 1, 2)).getValue(CopperlineConduitBlock.EAST) == Link.INSERT, "no flange on the inserting face");
        h.succeedWhen(() -> {
            h.assertTrue(count(source) == 0, "source still holds " + count(source));
            h.assertTrue(count(first) == 64 && count(second) == 64, "stacks were not shared in turn: " + count(first) + " / " + count(second));
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void aRedstoneSignalPausesExtractionAndOffFacesNeverTakeItems(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 1, 3));
        var off = chest(h, new BlockPos(3, 1, 4));
        var paused = conduit(h, new BlockPos(2, 1, 3));
        var end = conduit(h, new BlockPos(3, 1, 3));
        var target = chest(h, new BlockPos(4, 1, 3));
        source.setItem(0, new ItemStack(Items.FLINT, 16));
        paused.setItemMode(Direction.WEST, ItemMode.EXTRACT);
        end.setItemMode(Direction.EAST, ItemMode.INSERT);
        h.setBlock(new BlockPos(2, 2, 3), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(50, () -> {
            h.assertTrue(count(source) == 16 && count(target) == 0, "a powered conduit still extracted");
            h.assertTrue(count(off) == 0, "an off face received items");
            h.setBlock(new BlockPos(2, 2, 3), Blocks.AIR);
        });
        h.succeedWhen(() -> {
            h.assertTrue(count(target) == 16 && count(off) == 0, "items did not move once unpowered, or reached the off face");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theOmniToolOpensAFacesPortsAndCrouchingClosesIt(GameTestHelper h) {
        chest(h, new BlockPos(2, 1, 3));
        var c = conduit(h, new BlockPos(3, 1, 3));
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        var p = IntegratedKilnGameTests.actor(h, at);
        localConnection(p);
        // Aim at the west arm, where the chest is, not at the conduit's core.
        var hit = new BlockHitResult(Vec3.atCenterOf(at).add(-0.4, 0, 0), Direction.UP, at, false);
        p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.gameMode.useItemOn(p, h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(c.itemMode(Direction.WEST) == ItemMode.OFF && !(p.containerMenu instanceof ConduitMenu), "an empty hand still set a port");
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.setShiftKeyDown(false);
        // An unset chest has no arm yet, so the click lands on the body's west end.
        p.gameMode.useItemOn(p, h.getLevel(), tool, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at).add(-0.15, 0, 0), Direction.WEST, at, false));
        if (!(p.containerMenu instanceof ConduitMenu m)) throw new net.minecraft.gametest.framework.GameTestAssertException("the Omni Tool opened no port screen");
        h.assertTrue(m.side() == Direction.WEST && m.domain() == ConduitDomain.ITEM, "the screen opened on " + m.side() + " " + m.domain());
        m.clickMenuButton(p, ConduitMenu.INSERT);
        h.assertTrue(c.itemMode(Direction.WEST) == ItemMode.INSERT, "insert did not switch on");
        m.clickMenuButton(p, ConduitMenu.EXTRACT);
        h.assertTrue(c.itemMode(Direction.WEST) == ItemMode.BOTH, "extract did not switch on");
        redraw(h, new BlockPos(3, 1, 3));
        h.assertTrue(h.getBlockState(new BlockPos(3, 1, 3)).getValue(CopperlineConduitBlock.WEST) == Link.EXTRACT, "no cog on the extracting face");
        // The inventory is a palette: a click copies a sample into the filter and takes nothing.
        p.getInventory().setItem(0, new ItemStack(Items.FLINT, 5));
        m.clicked(27, 0, net.minecraft.world.inventory.ClickType.PICKUP, p);
        h.assertTrue(c.port(ConduitDomain.ITEM, Direction.WEST).insertFilter.items[0].is(Items.FLINT) && p.getInventory().getItem(0).getCount() == 5,
                "the palette click did not copy a sample, or took the item");
        m.clickMenuButton(p, 10 + 1);
        h.assertTrue(m.domain() == ConduitDomain.FLUID, "the fluid tab did not open");
        p.closeContainer();
        p.setShiftKeyDown(true);
        p.gameMode.useItemOn(p, h.getLevel(), tool, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(c.isSideClosed(Direction.WEST) && !(p.containerMenu instanceof ConduitMenu), "crouch-use did not close the face");
        h.assertTrue(h.getBlockState(new BlockPos(3, 1, 3)).getValue(CopperlineConduitBlock.WEST) == Link.NONE, "a closed face kept its arm");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void savedItemOutletsLoadAsInsertingFaces(GameTestHelper h) {
        var c = conduit(h, new BlockPos(3, 1, 3));
        var tag = new CompoundTag();
        tag.putInt("ItemOutlets", 1 << Direction.SOUTH.ordinal());
        c.loadWithComponents(tag, h.getLevel().registryAccess());
        h.assertTrue(c.itemMode(Direction.SOUTH) == ItemMode.INSERT && c.itemMode(Direction.NORTH) == ItemMode.OFF,
            "an old item outlet did not become an inserting face");
        h.assertTrue(c.supportsDomain(ConduitDomain.HEAT) && c.supportsDomain(ConduitDomain.ITEM), "an old conduit lost a channel");
        h.succeed();
    }
}
