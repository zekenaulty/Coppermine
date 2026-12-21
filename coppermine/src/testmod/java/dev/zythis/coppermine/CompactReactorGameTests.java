package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class CompactReactorGameTests {
    private static final BlockPos AT = new BlockPos(2, 2, 2);

    private static CompactReactorEntity place(GameTestHelper h) {
        h.setBlock(AT, CompactReactorContent.BLOCK.get());
        return (CompactReactorEntity)h.getBlockEntity(AT);
    }
    private static ItemStack fuel(int count) { return new ItemStack(CompactReactorContent.FUEL.get(), count); }

    @GameTest(template = "test_room")
    public static void higherMeshFlecksAndShellRecycling(GameTestHelper h) {
        var level = h.getLevel();
        var gravel = new ItemStack(Items.GRAVEL);
        var diamond = SiftingRecipe.find(level, gravel, new ItemStack(RefinerContent.DIAMOND_MESH.get())).orElseThrow().value();
        var gold = SiftingRecipe.find(level, gravel, new ItemStack(RefinerContent.GOLD_MESH.get())).orElseThrow().value();
        var fleck = CompactReactorContent.FLECK.get();
        h.assertTrue(gold.results().stream().noneMatch(d -> d.item() == fleck)
                && diamond.results().stream().anyMatch(d -> d.item() == fleck && d.chance() == 2), "wrong mesh gate");
        var recycled = CraftingInput.of(3, 2, List.of(ItemStack.EMPTY, new ItemStack(Items.AMETHYST_SHARD), ItemStack.EMPTY,
                new ItemStack(fleck), new ItemStack(CompactReactorContent.SPENT.get()), new ItemStack(fleck)));
        var output = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, recycled, level)
                .orElseThrow().value().assemble(recycled, level.registryAccess());
        h.assertTrue(ItemStack.matches(output, fuel(1)), "recycling must return exactly one full cartridge");
        for (String recipe : List.of("compact_reactor", "verdant_cartridge"))
            h.assertTrue(level.getRecipeManager().byKey(Copperline.id(recipe)).isPresent(), "missing " + recipe);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void automateConsumablesAndStopSafely(GameTestHelper h) {
        var reactor = place(h);
        var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, reactor.getBlockPos(), Direction.NORTH);
        var core = new ItemStack(AdvancedWorksContent.COG_CORES.get(3).get());
        h.assertTrue(port != null && port.getSlots() == 3 && !port.insertItem(0, core, false).isEmpty(), "exposed core");
        h.assertTrue(port.insertItem(0, fuel(2), true).isEmpty() && port.getStackInSlot(0).isEmpty(), "simulation mutated fuel");
        port.insertItem(0, fuel(2), false);
        h.assertTrue(reactor.offerWatts() == 0 && port.extractItem(0, 2, false).isEmpty(), "unsafe default or fuel extraction");
        reactor.setEnabled(true);
        h.setBlock(AT.above(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(reactor.offerWatts() == 0 && reactor.status() == CompactReactorEntity.Status.PAUSED, "pause ignored");
        h.setBlock(AT.above(), Blocks.AIR);
        var spent = new ItemStack(CompactReactorContent.SPENT.get(), 64);
        h.assertTrue(!port.insertItem(1, spent, false).isEmpty(), "output accepted input");
        reactor.rack.setStackInSlot(CompactReactorEntity.SPENT, spent);
        h.assertTrue(reactor.offerWatts() == 0 && reactor.status() == CompactReactorEntity.Status.BLOCKED, "shell overflow");
        port.extractItem(1, 64, false);
        h.assertTrue(reactor.offerWatts() == 48_000, "redstone release failed");
        reactor.deliver(48_000);
        h.assertTrue(reactor.remaining() == 11_976_000 && reactor.signal() == 15 && port.getStackInSlot(0).getCount() == 1
                && port.extractItem(1, 1, true).is(CompactReactorContent.SPENT.get()), "incorrect shell or energy debit");
        reactor.setEnabled(false);
        h.assertTrue(reactor.offerWatts() == 0 && reactor.remaining() == 11_976_000 && reactor.signal() == 0, "lost paused credit");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void masteryRolloverAndPacking(GameTestHelper h) {
        var reactor = place(h);
        var regs = h.getLevel().registryAccess();
        reactor.rack.insertItem(CompactReactorEntity.CORE, new ItemStack(AdvancedWorksContent.COG_CORES.get(3).get()), false);
        h.assertTrue(reactor.ratedWatts() == 96_000, "industrial core rating");
        reactor.port.insertItem(0, fuel(2), false);
        reactor.setEnabled(true);
        var saved = reactor.saveWithoutMetadata(regs);
        saved.putInt("Completed", 16);
        saved.putInt("Credit", 11);
        saved.putInt("Cycle", 3);
        reactor.loadWithComponents(saved, regs);
        h.assertTrue(reactor.offerWatts() == 104_000, "partial cartridge blocked rollover");
        reactor.deliver(24_000);
        h.assertTrue(reactor.xp() == 16 && reactor.remaining() == 14_400_000 + 11 - 12_000
                && reactor.port.getStackInSlot(2).is(CompactReactorContent.FLECK.get()), "mastery rollover or bonus");
        saved = reactor.saveWithoutMetadata(regs);
        var packed = new ItemStack(CompactReactorContent.ITEM.get());
        packed.applyComponents(reactor.collectComponents());
        h.setBlock(AT, Blocks.AIR);
        var restored = place(h);
        restored.loadWithComponents(saved, regs);
        h.assertTrue(restored.enabled() && restored.remaining() == reactor.remaining() && restored.signal() == 0,
                "reload forgot credit or replayed prior output");
        h.setBlock(AT, Blocks.AIR);
        var moved = place(h);
        moved.applyComponentsFromItemStack(packed);
        h.assertTrue(!moved.enabled() && moved.remaining() == reactor.remaining() && moved.ratedWatts() == 104_000
                && moved.xp() == 16 && moved.port.getStackInSlot(0).getCount() == 1 && moved.port.getStackInSlot(1).getCount() == 1
                && moved.port.getStackInSlot(2).getCount() == 1, "packed inventory, progression or safe restart lost");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 65)
    public static void chargeOnlyAcceptedHeatAcrossConduit(GameTestHelper h) {
        var reactor = place(h);
        h.setBlock(AT.east(), SolarThermalContent.CONDUIT.get());
        h.setBlock(AT.east(2), SolarThermalContent.THERMAL_CELL.get());
        var cell = (InsulatedThermalCellEntity)h.getBlockEntity(AT.east(2));
        cell.setStoredJoules(cell.capacity());
        reactor.port.insertItem(0, fuel(2), false);
        reactor.setEnabled(true);
        h.runAfterDelay(13, () -> {
            SolarThermalNetwork.inspect(h.getLevel(), reactor.getBlockPos());
            h.assertTrue(reactor.remaining() == 0 && reactor.port.getStackInSlot(0).getCount() == 2, "full cell spent fuel");
            cell.extractJoules(777);
            SolarThermalNetwork.inspect(h.getLevel(), reactor.getBlockPos());
            h.assertTrue(reactor.remaining() == 0, "inspection opened fuel");
            h.runAfterDelay(23, () -> {
                h.assertTrue(cell.storedJoules() == cell.capacity() && reactor.remaining() == 12_000_000 - 777
                        && reactor.lastWatts() == 0, "charge exceeded actual accepted heat or failed to idle");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 55)
    public static void inspectionCannotSpendStoredHeatAgain(GameTestHelper h) {
        var level = h.getLevel();
        var reactor = place(h);
        h.setBlock(AT.east(), SolarThermalContent.CONDUIT.get());
        h.setBlock(AT.east(2), SolarThermalContent.THERMAL_CELL.get());
        h.setBlock(AT.east(3), Blocks.REDSTONE_BLOCK);
        var cell = (InsulatedThermalCellEntity)h.getBlockEntity(AT.east(2));
        reactor.port.insertItem(0, fuel(1), false);
        var receiverAt = AT.south();
        var panelAt = AT.south(2);
        // panelSeesSky samples the air one block above the panel. Shade that air and
        // wait for the native skylight update before starting the first paid step.
        h.setBlock(panelAt.above(2), Blocks.STONE);
        h.startSequence()
                .thenWaitUntil(() -> h.assertFalse(SolarThermalNetwork.panelSeesSky(level, h.absolutePos(panelAt)),
                        "waiting for the canopy to shade the panel"))
                .thenExecute(() -> reactor.setEnabled(true))
                .thenWaitUntil(() -> h.assertTrue(level.getGameTime() % SolarThermalNetwork.STEP_TICKS == 1
                        && reactor.lastWatts() == 24_000, "waiting for a settled cell charge"))
                .thenExecute(() -> {
                    h.assertTrue(cell.isHoldingReserve() && cell.storedJoules() == 12_000, "missing locked charge");
                    h.setBlock(receiverAt, SolarThermalContent.SOLAR_RECEIVER.get());
                    var receiver = (SolarHeatReceiverEntity)h.getBlockEntity(receiverAt);
                    // Force an out-of-date panel appearance. Only the paid step should update it.
                    h.setBlock(panelAt, SolarThermalContent.SOLAR_PANEL.get().defaultBlockState()
                            .setValue(SolarThermalPanelBlock.LIT, true));
                    var seen = SolarThermalNetwork.inspect(level, receiver.getBlockPos());
                    h.assertTrue(seen.totalReceivers() == 1 && seen.totalPanels() == 1 && seen.clearPanels() == 0
                            && seen.receiverWatts() == 0 && seen.deliveredLevel() == HeatLevel.NONE,
                            "inspection reported unearned heat to Skyfire: " + seen);
                    SolarThermalNetwork.markDirty(level, receiver.getBlockPos());
                    SolarThermalNetwork.tickEndpoint(level, receiver.getBlockPos());
                    h.assertTrue(receiver.heatLevel() == HeatLevel.NONE && reactor.remaining() == 11_988_000
                            && cell.storedJoules() == 12_000 && h.getBlockState(panelAt).getValue(SolarThermalPanelBlock.LIT),
                            "inspection or dirty refresh changed the world between paid steps");
                })
                .thenWaitUntil(() -> h.assertTrue(((SolarHeatReceiverEntity)h.getBlockEntity(receiverAt)).heatLevel()
                        == HeatLevel.SEETHING, "receiver never received a paid step"))
                .thenExecute(() -> h.assertTrue(reactor.remaining() == 11_964_000 && cell.storedJoules() == 24_000
                        && !h.getBlockState(panelAt).getValue(SolarThermalPanelBlock.LIT),
                        "the next step must pay for both the receiver and the locked cell"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 50)
    public static void hearthHasPriorityAndDisconnectStopsFuelUse(GameTestHelper h) {
        var reactor = place(h);
        reactor.port.insertItem(0, fuel(1), false);
        reactor.setEnabled(true);
        h.setBlock(AT.east(), SolarThermalContent.SOLAR_RECEIVER.get());
        h.setBlock(AT.east(2), SolarThermalContent.MASTER_HEARTH.get());
        // A hearth is also a store. Leave a small gap that its own surplus can fill.
        var hearth = (SolarHearthEntity)h.getBlockEntity(AT.east(2));
        hearth.setStoredJoules(hearth.capacity() - 1_000);
        h.runAfterDelay(11, () -> {
            h.assertTrue(reactor.port.getStackInSlot(0).getCount() == 1, "spent fuel alongside sufficient hearth power");
            h.setBlock(AT.east(2), Blocks.AIR);
            h.runAfterDelay(11, () -> {
                h.assertTrue(reactor.lastWatts() == 24_000, "receiver did not call for Seething heat");
                int credit = reactor.remaining();
                h.setBlock(AT.east(), Blocks.AIR);
                h.runAfterDelay(11, () -> {
                    h.assertTrue(reactor.remaining() == credit && reactor.signal() == 0, "disconnected network still running");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "test_room")
    public static void concurrentMenusAndStaleAccess(GameTestHelper h) {
        var reactor = place(h);
        var first = IntegratedKilnGameTests.actor(h, reactor.getBlockPos());
        var second = IntegratedKilnGameTests.actor(h, reactor.getBlockPos());
        var a = new CompactReactorMenu(1, first.getInventory(), reactor);
        var b = new CompactReactorMenu(2, second.getInventory(), reactor);
        first.containerMenu = a;
        second.containerMenu = b;
        h.assertTrue(a.clickMenuButton(first, 1) && b.enabled(), "second player missed state");
        h.assertTrue(!a.clickMenuButton(second, 0) && !b.clickMenuButton(second, 2), "foreign menu or unknown command");
        b.setCarried(fuel(1));
        h.assertTrue(!b.clickMenuButton(second, 0) && a.enabled(), "held cursor toggled");
        b.setCarried(ItemStack.EMPTY);
        first.getInventory().setItem(9, fuel(1));
        h.assertTrue(!a.quickMoveStack(first, 4).isEmpty() && b.getSlot(0).hasItem(), "two menus did not share inventory");
        h.setBlock(AT, Blocks.AIR);
        h.assertTrue(!a.stillValid(first) && !b.clickMenuButton(second, 0) && a.quickMoveStack(first, 0).isEmpty(), "stale edits");
        h.succeed();
    }
}
