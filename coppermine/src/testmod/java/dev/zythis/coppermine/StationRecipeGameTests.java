package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import mezz.jei.api.recipe.transfer.RecipeTransferResult;
import mezz.jei.common.network.IConnectionToClient;
import mezz.jei.common.network.ServerPacketContext;
import mezz.jei.common.network.packets.PacketRecipeTransferCountedWithResult;
import mezz.jei.common.network.packets.PacketRecipeTransferResult;
import mezz.jei.common.network.packets.PacketRecipeTransferWithResult;
import mezz.jei.common.network.packets.PlayToClientPacket;
import mezz.jei.common.network.packets.legacy.PacketRecipeTransfer;
import mezz.jei.common.network.packets.legacy.PacketRecipeTransferCounted;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationRecipeGameTests {
    // Slots in the three #587 handler observations at 4041, 4656 and 5749.
    private static final int[] PISTON = {71, 71, 71, 70, 1, 70, 70, 68, 70};

    private static final class Rig {
        final GameTestHelper h;
        final BlockPos at;
        final ProjectTableEntity table;
        final ServerPlayer writer, peer;
        final ProjectTableMenu m, other;

        Rig(GameTestHelper helper) {
            h = helper;
            at = h.absolutePos(new BlockPos(3, 3, 3));
            h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
            table = ((AdvancedRefineryEntity) h.getLevel().getBlockEntity(at)).table();
            writer = actor("Writer773");
            peer = actor("Peer773");
            m = open(writer);
            other = open(peer);
        }

        ServerPlayer actor(String name) {
            var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
            player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
            player.setShiftKeyDown(false);
            return player;
        }

        ProjectTableMenu open(ServerPlayer player) {
            var menu = new ProjectTableMenu(1, player.getInventory(), table);
            player.containerMenu = menu;
            menu.broadcastChanges();
            h.assertTrue(menu.stillValid(player), "dead menu");
            return menu;
        }

        void piston(int sets, ItemStack center) {
            m.getSlot(71).set(new ItemStack(Items.OAK_PLANKS, 3 * sets));
            m.getSlot(70).set(new ItemStack(Items.COBBLESTONE, 4 * sets));
            m.getSlot(68).set(new ItemStack(Items.REDSTONE, sets));
            m.getSlot(72).set(new ItemStack(Items.PISTON));
            table.setItem(0, center);
            m.broadcastChanges();
            other.broadcastChanges();
        }

        void swap(ItemStack replacement) {
            h.assertTrue(other.getSlot(37).getItem().isEmpty(), "peer bag occupied");
            var old = table.getItem(0).copy();
            other.getSlot(37).set(replacement.copy());
            if (!replacement.isEmpty()) other.clicked(37, 0, ClickType.PICKUP, peer);
            other.clicked(1, 0, ClickType.PICKUP, peer);
            other.clicked(37, 0, ClickType.PICKUP, peer);
            h.assertTrue(ItemStack.matches(table.getItem(0), replacement)
                    && ItemStack.matches(other.getSlot(37).getItem(), old)
                    && other.getCarried().isEmpty(), "failed peer swap");
        }

        List<ItemStack> custody() {
            var all = new ArrayList<ItemStack>();
            for (var menu : List.of(m, other)) {
                all.add(menu.getCarried().copy());
                for (var slot : menu.slots) all.add(slot.getItem().copy());
            }
            for (var player : List.of(writer, peer)) all.add(player.getOffhandItem().copy());
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3)).isEmpty(), "drop");
            return all;
        }

        void unchanged(List<ItemStack> before) {
            var after = custody();
            h.assertTrue(before.size() == after.size()
                    && IntStream.range(0, before.size()).allMatch(i -> ItemStack.matches(before.get(i), after.get(i))),
                    "slot, cursor or offhand changed");
        }

        StationRecipeRequest order(boolean maximum) {
            return order(maximum, PISTON);
        }

        StationRecipeRequest order(boolean maximum, int[] sources) {
            var moves = IntStream.range(0, sources.length).mapToObj(i -> new StationRecipeRequest.Move(
                    sources[i], i + 1, 1, m.getSlot(sources[i]).getItem().copyWithCount(1))).toList();
            var request = new StationRecipeRequest(m.containerId, m.transferPlan(),
                    ResourceLocation.withDefaultNamespace("piston"), maximum, 42, moves);
            h.assertTrue(request.fits(h.getLevel().registryAccess()), "piston exceeds packet budget");
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
            try {
                StationRecipeRequest.CODEC.encode(buf, request);
                var decoded = StationRecipeRequest.CODEC.decode(buf);
                h.assertTrue(!buf.isReadable() && decoded.replyId() == 42, "wire receipt");
                return decoded;
            } finally {
                buf.release();
            }
        }

        void refuse(StationRecipeRequest request) {
            var before = custody();
            h.assertTrue(!StationJeiOrders.apply(request, writer), "accepted stale transfer");
            unchanged(before);
        }
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void stalePistonAndQueuedRetry(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.IRON_INGOT));
        var old = r.order(false);
        var queued = r.order(true);
        r.swap(new ItemStack(Items.GOLD_INGOT));
        r.refuse(old);
        r.other.clicked(37, 0, ClickType.PICKUP, r.peer);
        r.other.clicked(1, 0, ClickType.PICKUP, r.peer);
        r.other.clicked(37, 0, ClickType.PICKUP, r.peer);
        r.refuse(queued);
        h.assertTrue(StationJeiOrders.apply(r.order(false), r.writer) && r.table.getItem(4).is(Items.IRON_INGOT)
                && r.other.getSlot(37).getItem().is(Items.GOLD_INGOT), "deliberate retry");
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void validReplacementStillRequiresFreshSelection(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, ProjectTableGameTests.marked(Items.IRON_INGOT, "A", 1));
        var request = r.order(false);
        r.swap(ProjectTableGameTests.marked(Items.IRON_INGOT, "B", 1));
        r.refuse(request);
        var next = r.order(false);
        r.m.getSlot(71).set(new ItemStack(Items.BIRCH_PLANKS, 3));
        r.refuse(next);
        h.assertTrue(StationJeiOrders.apply(r.order(false), r.writer)
                && r.table.getItem(0).is(Items.BIRCH_PLANKS)
                && r.table.getItem(4).getHoverName().getString().equals("B"), "fresh alternative");
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void recipeIdentityAndEmptySource(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.IRON_INGOT));
        var order = r.order(false);
        r.refuse(new StationRecipeRequest(1, r.m.transferPlan(), ResourceLocation.withDefaultNamespace("chest"),
                false, 42, order.moves()));
        var next = r.order(false);
        r.swap(ItemStack.EMPTY);
        r.refuse(next);
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void reusedMenuIdAndUnrelatedStock(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(2, new ItemStack(Items.IRON_INGOT, 2));
        var order = r.order(true);
        var reopened = r.open(r.writer);
        h.assertTrue(!StationJeiOrders.apply(order, r.writer) && r.table.getItem(0).getCount() == 2,
                "ticket survived reopen");
        var fresh = new StationRecipeRequest(1, reopened.transferPlan(), order.recipe(), true, 42, order.moves());
        r.other.getSlot(9).set(new ItemStack(Items.GOLD_INGOT));
        reopened.broadcastChanges();
        h.assertTrue(StationJeiOrders.apply(fresh, r.writer)
                && IntStream.range(0, 9).allMatch(i -> r.table.getItem(i).getCount() == 2)
                && r.writer.getInventory().countItem(Items.GOLD_INGOT)
                        + reopened.matchingDrawerCount(new ItemStack(Items.GOLD_INGOT)) == 1, "shift or displaced stock");
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void stationRecipeExamples(GameTestHelper h) {
        var r = new Rig(h);
        var plan = h.getLevel().getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get()).getFirst();
        h.assertTrue(plan.id().equals(StationRecipeRequest.selectedId(h.getLevel(), plan.value())), "raw integration");
        r.table.setItem(0, new ItemStack(Items.SHULKER_BOX));
        r.table.setItem(1, new ItemStack(Items.RED_DYE));
        var moves = List.of(new StationRecipeRequest.Move(1, 1, 1, r.table.getItem(0).copy()),
                new StationRecipeRequest.Move(2, 2, 1, r.table.getItem(1).copy()));
        var red = new StationRecipeRequest(1, r.m.transferPlan(),
                ResourceLocation.parse("minecraft:jei.shulker.color.block.minecraft.red_shulker_box"), false, 42, moves);
        h.assertTrue(red.matches(r.writer, r.m), "valid special recipe");
        r.refuse(new StationRecipeRequest(1, r.m.transferPlan(),
                ResourceLocation.parse("minecraft:jei.shulker.color.block.minecraft.blue_shulker_box"), false, 42, moves));
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void unboundTransferCannotBypassCheck(GameTestHelper h) {
        var r = new Rig(h);
        r.piston(1, new ItemStack(Items.IRON_INGOT));
        var ops = r.order(false).moves().stream().map(m -> new TransferOperation(m.from(), m.to())).toList();
        var grid = r.m.slots.subList(1, 10);
        var stock = r.m.transferInventorySlots();
        var replies = new ArrayList<RecipeTransferResult>();
        var ctx = new ServerPacketContext(r.writer, null, new IConnectionToClient() {
            @Override public <T extends PlayToClientPacket<T>> void sendPacketToClient(T packet, ServerPlayer player) {
                var result = (PacketRecipeTransferResult) (Object) packet;
                h.assertTrue(player == r.writer && result.transferId == 42, "wrong receipt");
                replies.add(result.result);
            }
        });
        var before = r.custody();
        PacketRecipeTransfer.fromSlots(ops, grid, stock, false, true).process(ctx);
        PacketRecipeTransferCounted.fromSlots(ops, grid, stock, false, true).process(ctx);
        PacketRecipeTransferWithResult.fromSlots(ops, grid, stock, false, true, 42).process(ctx);
        PacketRecipeTransferCountedWithResult.fromSlots(ops, grid, stock, false, true, 42).process(ctx);
        r.unchanged(before);
        h.assertTrue(replies.size() == 2 && !replies.contains(RecipeTransferResult.SUCCESS), "unbound success");
        h.succeed();
    }

    @GameTest(template="test_room", batch="station_recipe")
    public static void validatedPlanStillRollsBackWithoutRoom(GameTestHelper h) {
        var r = new Rig(h);
        for (int i = 0; i < 36; i++) r.writer.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        for (int i = 0; i < 9; i++) r.table.setItem(i, new ItemStack(Items.GOLD_INGOT));
        CountedDrawerMenuGameTests.add(h, r.table, 0, new ItemStack(Items.OAK_PLANKS), 200);
        CountedDrawerMenuGameTests.add(h, r.table, 1, new ItemStack(Items.COBBLESTONE), 300);
        CountedDrawerMenuGameTests.add(h, r.table, 2, new ItemStack(Items.IRON_INGOT), 100);
        CountedDrawerMenuGameTests.add(h, r.table, 3, new ItemStack(Items.REDSTONE), 100);
        for (int i = 4; i < r.m.drawerSlots(); i++)
            CountedDrawerMenuGameTests.add(h, r.table, i, ProjectTableGameTests.marked(Items.FLINT, "Group " + i, 1), 1);
        r.m.broadcastChanges();
        r.other.broadcastChanges();
        int[] sources = IntStream.of(0, 0, 0, 1, 2, 1, 1, 3, 1).map(ProjectTableMenu::drawerMenuSlot).toArray();
        var before = r.custody();
        var totals = IntStream.range(0, r.m.drawerSlots()).map(r.m::drawerTotal).toArray();
        for (boolean shift : new boolean[]{false, true}) {
            var current = r.order(shift, sources);
            h.assertTrue(current.matches(r.writer, r.m) && !StationJeiOrders.apply(current, r.writer), "no room for nine gold");
            r.other.broadcastChanges();
            r.unchanged(before);
            h.assertTrue(IntStream.range(0, totals.length).allMatch(i ->
                    r.m.drawerTotal(i) == totals[i] && r.other.drawerTotal(i) == totals[i]), "changed counted stock");
        }
        r.writer.getInventory().setItem(0, ItemStack.EMPTY);
        h.assertTrue(StationJeiOrders.apply(r.order(false, sources), r.writer), "refused after making room");
        h.assertTrue(r.writer.getInventory().countItem(Items.GOLD_INGOT) == 9
                && r.m.drawerTotal(0) == 197 && r.m.drawerTotal(1) == 296
                && r.m.drawerTotal(2) == 99 && r.m.drawerTotal(3) == 99
                && r.m.getSlot(0).getItem().is(Items.PISTON), "wrong displaced stock or payment");
        r.custody();
        h.succeed();
    }

}
