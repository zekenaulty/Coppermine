package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static dev.mycraft.copperline.MillingGradeGameTests.count;
import static dev.mycraft.copperline.RollCrusherGameTests.motor;

/** Real Create controllers and tickers. Pulse each conduit once to isolate exactly one four-item budget. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class CreateConduitLineGameTests {
    private record Link(ServerLevel level, CopperlineConduitEntity conduit, Direction toMachine, Container barrel) {
        void send() { pulse(toMachine.getOpposite()); }
        void recover() { pulse(toMachine); }

        private void pulse(Direction from) {
            var input = conduit.port(ConduitDomain.ITEM, from);
            var output = conduit.port(ConduitDomain.ITEM, from.getOpposite());
            input.speed = 1;
            input.extract = output.insert = true;
            conduit.portsChanged();
            ConduitTransfer.items(level, conduit, from, input);
            input.extract = output.insert = false;
            conduit.portsChanged();
        }
    }

    private static Link link(ServerLevel level, BlockPos machine, Direction toMachine) {
        var at = machine.relative(toMachine.getOpposite());
        var stock = at.relative(toMachine.getOpposite());
        level.setBlockAndUpdate(stock, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return new Link(level, (CopperlineConduitEntity)level.getBlockEntity(at), toMachine, (Container)level.getBlockEntity(stock));
    }

    private static IItemHandler port(ServerLevel level, BlockPos at, Direction face) {
        return level.getCapability(Capabilities.ItemHandler.BLOCK, at, face);
    }

    @GameTest(template="test_room", timeoutTicks=220)
    public static void movingBeltKeepsThePaidPacketBehindAFilteredThenFullFunnel(GameTestHelper h) {
        var level = h.getLevel();
        var start = h.absolutePos(new BlockPos(2, 2, 3));
        var end = start.east(3);
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(start, shaft);
        level.setBlockAndUpdate(end, shaft);
        BeltConnectorItem.createBelts(level, start, end);
        motor(level, start.north(), Direction.SOUTH, -64);
        var belt = (BeltBlockEntity)level.getBlockEntity(start);
        var link = link(level, start, Direction.EAST);
        var funnel = end.above();
        level.setBlockAndUpdate(funnel.east(), Blocks.BARREL.defaultBlockState());
        var target = (Container)level.getBlockEntity(funnel.east());
        level.setBlockAndUpdate(funnel, AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                .setValue(BeltFunnelBlock.SHAPE, BeltFunnelBlock.Shape.PULLING));
        var filter = BlockEntityBehaviour.get(level, funnel, FilteringBehaviour.TYPE);
        var stock = ProjectTableGameTests.marked(Items.IRON_INGOT, "Rolling stock", 6);
        link.barrel.setItem(0, stock.copy());

        h.startSequence().thenWaitUntil(() -> h.assertTrue(belt.getSpeed() == -64
                && belt.getMovementFacing() == Direction.EAST && port(level, start, Direction.WEST) != null,
                "waiting for an eastbound belt"))
          .thenExecute(() -> {
              for (var side : Direction.values())
                  h.assertTrue(port(level, start, side) != null && port(level, funnel, side) == null,
                          "segment or funnel exposure changed on " + side);
              filter.setFilter(new ItemStack(Items.GOLD_INGOT));
              link.send();
              link.send(); // Create queues the first packet until its next tick. The segment is already occupied.
              h.assertTrue(ItemStack.matches(link.barrel.getItem(0), stock.copyWithCount(2)), "double payment at belt entry");
          })
          .thenWaitUntil(() -> h.assertTrue(ItemStack.matches(port(level, end, Direction.UP).getStackInSlot(0),
                  stock.copyWithCount(4)), "waiting for named ingots on last belt segment"))
          .thenIdle(12).thenExecute(() -> {
              h.assertTrue(target.isEmpty() && ItemStack.matches(port(level, end, Direction.UP).getStackInSlot(0),
                      stock.copyWithCount(4)), "funnel filter did not hold the packet");
              for (int i = 0; i < target.getContainerSize(); i++) target.setItem(i, new ItemStack(Items.STONE, 64));
              filter.setFilter(ItemStack.EMPTY);
          })
          .thenIdle(12).thenExecute(() -> {
              h.assertTrue(ItemStack.matches(port(level, end, Direction.UP).getStackInSlot(0), stock.copyWithCount(4))
                      && target.countItem(Items.IRON_INGOT) == 0, "full barrel consumed the belt packet");
              target.setItem(0, ItemStack.EMPTY);
          })
          .thenWaitUntil(() -> h.assertTrue(ItemStack.matches(target.getItem(0), stock.copyWithCount(4)),
                  "funnel did not resume after reopening slot zero"))
          .thenIdle(4).thenExecute(() -> {
              h.assertTrue(ItemStack.matches(link.barrel.getItem(0), stock.copyWithCount(2))
                      && belt.getInventory().getTransportedItems().isEmpty()
                      && level.getEntitiesOfClass(ItemEntity.class, new AABB(start).expandTowards(4, 1, 0)).isEmpty(),
                      "belt duplicated or spilled stock");
          }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=200)
    public static void filteredDeployerMakesACogAndReturnsOnlyItsOverflow(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(4, 4, 3));
        var depot = at.below(2);
        level.setBlockAndUpdate(depot, AllBlocks.DEPOT.getDefaultState());
        level.setBlockAndUpdate(at, AllBlocks.DEPLOYER.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.DOWN)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false));
        var deployer = (DeployerBlockEntity)level.getBlockEntity(at);
        var link = link(level, at, Direction.EAST);
        var filter = BlockEntityBehaviour.get(level, at, FilteringBehaviour.TYPE);
        var hand = port(level, at, Direction.WEST);
        var work = port(level, depot, Direction.UP);
        var product = link(level, depot, Direction.EAST);
        product.barrel.setItem(0, AllBlocks.SHAFT.asStack());
        filter.setFilter(new ItemStack(Items.OAK_PLANKS));
        link.barrel.setItem(0, new ItemStack(Items.STONE, 2));
        link.barrel.setItem(1, new ItemStack(Items.OAK_PLANKS, 5));
        link.send();
        link.recover();
        h.assertTrue(link.barrel.countItem(Items.STONE) == 2 && link.barrel.countItem(Items.OAK_PLANKS) == 1
                && ItemStack.matches(hand.getStackInSlot(0), new ItemStack(Items.OAK_PLANKS, 4)),
                "deployer filter or held-tool protection bypassed");
        for (var side : Direction.values())
            h.assertTrue(port(level, at, side).extractItem(0, 4, true).isEmpty(), "held supply exposed on " + side);
        motor(level, at.north(), Direction.SOUTH, 64);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(deployer.getSpeed() == 64, "waiting for deployer shaft"))
          .thenExecute(() -> {
              product.send();
              h.assertTrue(product.barrel.isEmpty() && ItemStack.matches(work.getStackInSlot(0), AllBlocks.SHAFT.asStack()),
                      "shaft refused");
          })
          .thenWaitUntil(() -> h.assertTrue(count(work).getOrDefault(AllBlocks.COGWHEEL.asItem(), 0) == 1,
                  "waiting for native cogwheel recipe on depot"))
          .thenExecute(() -> {
              h.assertTrue(count(work).size() == 1 && hand.getStackInSlot(0).getCount() == 3, "shaft or plank payment changed");
              // A cog left here is itself an input to create:deploying/large_cogwheel with another plank.
              product.recover();
              h.assertTrue(count(work).isEmpty() && ItemStack.matches(product.barrel.getItem(0), AllBlocks.COGWHEEL.asStack()),
                      "finished cog stranded on depot " + count(work));
              filter.setFilter(new ItemStack(Items.BIRCH_PLANKS));
          })
          .thenWaitUntil(() -> h.assertTrue(hand.getSlots() == 2 && hand.getStackInSlot(1).isEmpty(),
                  "waiting for displaced planks to enter overflow"))
          .thenExecute(() -> {
              h.assertTrue(ItemStack.matches(hand.extractItem(0, 4, true), new ItemStack(Items.OAK_PLANKS, 3)),
                      "expected three unused planks in overflow, got " + count(hand) + " above " + count(work));
              link.recover();
              link.recover();
              h.assertTrue(hand.getSlots() == 1 && hand.getStackInSlot(0).isEmpty()
                      && link.barrel.countItem(Items.OAK_PLANKS) == 4 && link.barrel.countItem(Items.STONE) == 2,
                      "overflow lost or paid twice, hand " + count(hand) + ", stock " + count(link.barrel));
          }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=220)
    public static void opposedWheelsAcceptOneConduitBatchAndHoldAllRollsForADepot(GameTestHelper h) {
        var level = h.getLevel();
        var gap = h.absolutePos(new BlockPos(3, 3, 3));
        var wheel = AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(gap.east(), wheel);
        level.setBlockAndUpdate(gap.west(), wheel);
        motor(level, gap.east().south(), Direction.NORTH, 128);
        motor(level, gap.west().south(), Direction.NORTH, -128);
        level.setBlockAndUpdate(gap.below(), AllBlocks.DEPOT.getDefaultState());
        var depot = port(level, gap.below(), Direction.UP);
        var link = link(level, gap, Direction.DOWN);
        var fines = BuiltInRegistries.ITEM.get(Copperline.id("gold_fines"));
        var rolled = new HashMap<Item, Integer>();
        var stone = new ItemStack(Items.STONE, 64);
        h.assertTrue(depot.insertItem(0, stone.copy(), false).isEmpty(), "could not block the outlet");
        link.barrel.setItem(0, new ItemStack(Items.SAND, 7));

        h.startSequence().thenWaitUntil(() -> {
            var state = level.getBlockState(gap);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(state) && state.getValue(CrushingWheelControllerBlock.VALID)
                    && state.getValue(CrushingWheelControllerBlock.FACING) == Direction.DOWN, "waiting for inward wheel pair");
        }).thenExecute(() -> {
            link.send();
            link.send();
            link.recover();
            for (var side : Direction.values()) {
                var input = port(level, gap, side);
                h.assertTrue(ItemStack.matches(input.getStackInSlot(0), new ItemStack(Items.SAND, 4))
                        && input.extractItem(0, 4, true).isEmpty(), "active crusher input unprotected on " + side);
            }
            h.assertTrue(link.barrel.countItem(Items.SAND) == 3, "crusher overcharged source");
        }).thenWaitUntil(() -> {
            var inventory = ((CrushingWheelControllerBlockEntity)level.getBlockEntity(gap)).inventory;
            h.assertTrue(inventory.appliedRecipe && inventory.remainingTime == 0, "waiting for stopped crusher discharge");
        }).thenIdle(6).thenExecute(() -> {
            var controller = (CrushingWheelControllerBlockEntity)level.getBlockEntity(gap);
            rolled.putAll(count(controller.inventory));
            int gold = rolled.getOrDefault(fines, 0);
            h.assertTrue(rolled.getOrDefault(Items.CLAY_BALL, 0) == 4 && gold <= 4 && rolled.size() == (gold > 0 ? 2 : 1)
                    && ItemStack.matches(depot.extractItem(0, 64, false), stone), "lost output behind full depot " + rolled);
            var registries = level.registryAccess();
            controller.loadWithComponents(controller.saveWithFullMetadata(registries), registries);
            h.assertTrue(count(controller.inventory).equals(rolled) && controller.inventory.appliedRecipe, "reloaded rolls changed");
        }).thenWaitUntil(() -> h.assertTrue(depot.getStackInSlot(0).is(Items.CLAY_BALL),
                "waiting for reopened crusher outlet"))
          .thenExecute(() -> h.assertTrue(ItemStack.matches(depot.extractItem(0, 64, false), new ItemStack(Items.CLAY_BALL, 4)),
                  "incorrect clay count"))
          .thenWaitUntil(() -> h.assertTrue(((CrushingWheelControllerBlockEntity)level.getBlockEntity(gap)).inventory.isEmpty(),
                  "crusher did not release remaining rolls"))
          .thenExecute(() -> {
              var expected = new ItemStack(fines, rolled.getOrDefault(fines, 0));
              h.assertTrue(ItemStack.matches(depot.extractItem(0, 64, false), expected) && link.barrel.countItem(Items.SAND) == 3
                      && level.getEntitiesOfClass(ItemEntity.class, new AABB(gap).inflate(1)).isEmpty(),
                      "optional gold output changed or spilled");
          }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=300, batch="create_port_reload")
    public static void unloadingAPairedDepotBetweenBatchesDoesNotPullOrForceItsChunk(GameTestHelper h) {
        var level = h.getLevel();
        var near = h.absolutePos(new BlockPos(3, 2, 3));
        var chunk = new ChunkPos(845_011, -748_321);
        var far = chunk.getMiddleBlockPosition(216);
        h.assertTrue(!level.hasChunkAt(far), "receiver must start outside the loaded test area");
        // The fixture's one synchronous lookup grants a short-lived UNKNOWN ticket. Never force this chunk.
        level.getChunk(chunk.x, chunk.z);
        level.setBlockAndUpdate(near.west(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(near, SolarThermalContent.REMOTE.get().defaultBlockState());
        level.setBlockAndUpdate(far, SolarThermalContent.REMOTE.get().defaultBlockState());
        level.setBlockAndUpdate(far.east(), AllBlocks.DEPOT.getDefaultState());
        var source = (CopperlineConduitEntity)level.getBlockEntity(near);
        var receiver = (CopperlineConduitEntity)level.getBlockEntity(far);
        var barrel = (Container)level.getBlockEntity(near.west());
        var first = port(level, far.east(), Direction.WEST);
        RemotePair.connect(level, source, receiver, true);
        var from = source.port(ConduitDomain.ITEM, Direction.WEST);
        from.speed = 1;
        from.extract = true;
        receiver.port(ConduitDomain.ITEM, Direction.EAST).insert = true;
        receiver.portsChanged();
        var stock = ProjectTableGameTests.marked(Items.COPPER_INGOT, "Remote depot", 7);
        barrel.setItem(0, stock.copy());
        ConduitTransfer.items(level, source, Direction.WEST, from);
        h.assertTrue(ItemStack.matches(first.getStackInSlot(0), stock.copyWithCount(4))
                && ItemStack.matches(barrel.getItem(0), stock.copyWithCount(3)), "first batch was not paid exactly once");
        from.extract = false;
        source.portsChanged();

        h.startSequence().thenWaitUntil(() -> h.assertTrue(!level.hasChunkAt(far) && receiver.isRemoved()
                && level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null, "waiting for actual receiver unload"))
          .thenExecute(() -> {
              from.extract = true;
              source.portsChanged();
              ConduitTransfer.items(level, source, Direction.WEST, from);
              h.assertTrue(!level.hasChunkAt(far) && RemotePair.peer(source) == null, "transfer reloaded the depot");
          })
          .thenIdle(24).thenExecute(() -> {
              h.assertTrue(!level.hasChunkAt(far) && !level.getForcedChunks().contains(chunk.toLong())
                      && ItemStack.matches(barrel.getItem(0), stock.copyWithCount(3)), "absent receiver charged stock or gained a ticket");
              level.getChunk(chunk.x, chunk.z);
              var fresh = port(level, far.east(), Direction.WEST);
              h.assertTrue(far.equals(RemotePair.peer(source)) && fresh != null && fresh != first
                      && ItemStack.matches(fresh.extractItem(0, 64, false), stock.copyWithCount(4)),
                      "pair or first payment did not survive chunk reload");
              ConduitTransfer.items(level, source, Direction.WEST, from);
              h.assertTrue(barrel.isEmpty() && ItemStack.matches(fresh.extractItem(0, 64, false), stock.copyWithCount(3))
                      && fresh.extractItem(0, 64, false).isEmpty(), "rejoined route lost or duplicated remaining items");
              RemotePair.connect(level, source, level.getBlockEntity(far), false);
              level.removeBlock(far.east(), false);
              level.removeBlock(far, false);
          }).thenSucceed();
    }
}
