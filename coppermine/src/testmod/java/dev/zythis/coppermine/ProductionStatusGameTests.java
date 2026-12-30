package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ProductionStatusGameTests {
    private static final String ROOM = "Make room in workshop stock for crafting returns";

    private record Update(long tick, String orders, String crew, long stock, long pending) {
        boolean both(String text) { return orders.contains(text) && crew.contains(text); }
        boolean either(String text) { return orders.contains(text) || crew.contains(text); }
    }

    // Capture sends, not the server's cached snapshot. An omitted update leaves the previous text on screen.
    private static final class Viewer {
        final List<Update> sent = new ArrayList<>();
        final CoordinatorMenu menu;

        Viewer(GameTestHelper h, ProjectTableEntity table, String name) {
            var p = VillageBoardGameTests.viewer(h.getLevel(), name);
            p.setPos(Vec3.atBottomCenterOf(table.getBlockPos().north()));
            var wire = p.connection.getConnection();
            new EmbeddedChannel(wire);
            p.connection = new ServerGamePacketListenerImpl(p.server, wire, p,
                    CommonListenerCookie.createInitial(p.getGameProfile(), false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof CoordinatorMenu.View view
                            && view.menu() == p.containerMenu.containerId) {
                        var row = view.data().getList("Orders", Tag.TAG_COMPOUND).getCompound(0);
                        var worker = view.data().getList("Workers", Tag.TAG_COMPOUND).getCompound(0);
                        var update = new Update(h.getTick(), row.getString("Status"), worker.getString("Status"),
                                row.getLong("Stock"), row.getLong("Pending"));
                        sent.add(update);
                        LogUtils.getLogger().info("Production {} {}", name, update);
                    }
                }
            };
            h.assertTrue(CoordinatorContent.open(p, table), "Production did not open");
            menu = (CoordinatorMenu)p.containerMenu;
        }

        Update read() {
            menu.broadcastChanges();
            return sent.getLast();
        }
    }

    private static void put(GameTestHelper h, ProjectTableEntity table, Item item, int count) {
        while (count > 0) {
            int n = Math.min(count, item.getDefaultMaxStackSize());
            h.assertTrue(table.depositDrawer(-1, new ItemStack(item, n), false).isEmpty(), "could not stage " + item);
            count -= n;
        }
    }

    private static ProjectTableEntity order(GameTestHelper h, Item item, String recipe, int amount) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
        h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "Coordinator");
        h.assertTrue(table.coordinator().add(h.getLevel(), new ItemStack(item), ResourceLocation.parse(recipe),
                true, amount, 0) > 0, "order " + recipe);
        return table;
    }

    @GameTest(template = "test_room", batch = "production_status", timeoutTicks = 240)
    public static void productionShowsTheLastPickupWithoutAskingForSpace(GameTestHelper h) {
        var ledger = CoordinatorContent.LEDGER.get();
        var table = order(h, ledger, "coppermine:order_ledger", 1);
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        var pos = artisan.getBlockPos().east();
        h.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity)h.getLevel().getBlockEntity(pos);
        var sheet = AllItems.BRASS_SHEET.get();
        var rest = List.of(Items.BOOK, AllItems.PRECISION_MECHANISM.get(), AllItems.ELECTRON_TUBE.get());
        rest.forEach(item -> put(h, table, item, 1));
        var aligned = new Viewer(h, table, "Aligned");
        var offset = new Viewer(h, table, "Offset");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(artisan.stationJob() != null
                && artisan.status().contains("Supply"), "waiting for shortage: " + artisan.status()))
            .thenExecute(() -> {
                h.assertTrue(aligned.read().both("Supply"), "genuine shortage " + aligned.sent);
                barrel.setItem(0, new ItemStack(sheet, 2));
            })
            // The next fetch is 20 ticks after the empty attempt. The two menus refresh every ten.
            .thenExecuteAfter(1, () -> h.assertTrue(offset.read().both("Supply"), "offset shortage " + offset.sent))
            .thenExecuteFor(80, () -> {
                var a = aligned.read();
                var b = offset.read();
                long paid = artisan.pendingUnits(new ItemStack(ledger));
                if (artisan.fetched() == 0) {
                    h.assertTrue(barrel.countItem(sheet) == 2 && artisan.batches() == 0 && paid == 0, "early spend");
                } else if (table.physicalSupplyType(sheet) == 2) {
                    h.assertTrue(barrel.isEmpty() && artisan.fetched() == 2 && artisan.batches() == 0 && paid == 0
                            && rest.stream().allMatch(i -> table.physicalSupplyType(i) == 1)
                            && a.tick == h.getTick() && b.tick < a.tick && b.both("Supply"), "pickup or phase mismatch");
                    LogUtils.getLogger().info("Pickup {} internal={} aligned={} offset={}", h.getTick(), artisan.status(), a.tick, b.tick);
                } else {
                    h.assertTrue(table.physicalSupplyType(sheet) == 0 && rest.stream().allMatch(i -> table.physicalSupplyType(i) == 0)
                            && paid + artisan.batches() == 1 && table.physicalSupplyType(ledger) == artisan.batches(),
                            "expected a single debit into pending or delivered stock");
                }
            }).thenExecute(() -> {
                for (var viewer : List.of(aligned, offset)) {
                    h.assertTrue(viewer.read().stock == 1 && viewer.read().pending == 0, "missed delivery " + viewer.sent);
                    h.assertFalse(viewer.sent.stream().anyMatch(u -> u.either(ROOM)), "false warning " + viewer.sent);
                }
                h.assertTrue(aligned.sent.stream().anyMatch(u -> u.both("Collected ingredients") && u.pending == 0)
                        && offset.sent.stream().noneMatch(u -> u.either("Collected ingredients"))
                        && offset.sent.stream().anyMatch(u -> u.pending == 1 && u.stock == 0), "wrong refresh phase");
                h.assertTrue(artisan.fetched() == 2 && artisan.batches() == 1 && barrel.isEmpty()
                        && table.occupiedDrawerGroups() == 1 && table.physicalSupplyType(ledger) == 1, "ledger accounting");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "production_status", timeoutTicks = 240)
    public static void productionStillReportsBlockedBottleReturn(GameTestHelper h) {
        var table = order(h, Items.SUGAR, "minecraft:sugar_from_honey_bottle", 3);
        var artisan = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        int full = table.capacity(new ItemStack(Items.GLASS_BOTTLE));
        put(h, table, Items.GLASS_BOTTLE, full);
        // Fetch the last input as above. The next payment really does need room for the empty bottle.
        var pos = artisan.getBlockPos().east();
        h.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var barrel = (BarrelBlockEntity)h.getLevel().getBlockEntity(pos);
        barrel.setItem(0, new ItemStack(Items.HONEY_BOTTLE));
        var viewer = new Viewer(h, table, "Return");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(viewer.read().both(ROOM), "blocked return " + viewer.sent))
            .thenExecuteAfter(12, () -> {
                h.assertTrue(viewer.read().both(ROOM) && artisan.status().equals(ROOM)
                        && artisan.fetched() == 1 && barrel.isEmpty()
                        && table.physicalSupplyType(Items.GLASS_BOTTLE) == full
                        && table.physicalSupplyType(Items.HONEY_BOTTLE) == 1 && artisan.batches() == 0
                        && table.physicalSupplyType(Items.SUGAR) == 0 && artisan.pendingUnits(new ItemStack(Items.SUGAR)) == 0,
                        "spent before a bottle could return");
                h.assertTrue(table.withdrawDrawer(ProjectTableEntity.GRID, 1, false).is(Items.GLASS_BOTTLE), "make room");
            }).thenWaitUntil(() -> h.assertTrue(artisan.batches() == 1, "no sugar after freeing space"))
            .thenExecute(() -> h.assertTrue(table.physicalSupplyType(Items.SUGAR) == 3
                    && table.physicalSupplyType(Items.GLASS_BOTTLE) == full
                    && table.physicalSupplyType(Items.HONEY_BOTTLE) == 0, "bottle accounting"))
            .thenSucceed();
    }
}
