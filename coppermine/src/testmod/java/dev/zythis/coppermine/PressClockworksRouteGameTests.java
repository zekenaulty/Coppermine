package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;

/** Staged building materials, live machine steps, no gift of a mechanism or seeded result. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PressClockworksRouteGameTests {
    private static final Logger LOG = LogUtils.getLogger();

    // Ordinary crafting only. Consume one of every occupied cell, rejecting container remainders.
    private static ItemStack make(ServerLevel level, int width, String id, ItemStack... parts) {
        var grid = CraftingInput.of(width, parts.length / width, List.of(parts));
        var craft = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value();
        var made = craft.assemble(grid, level.registryAccess());
        if (!made.is(item(id)) || made.getCount() != 1 || craft.getRemainingItems(grid).stream().anyMatch(s -> !s.isEmpty()))
            throw new IllegalStateException("check crafting bill for " + id);
        for (var part : parts) if (!part.isEmpty()) part.shrink(1);
        return made;
    }

    private static ItemStack sheet() { return AllItems.BRASS_SHEET.asStack(); }
    private static ItemStack tube(ServerLevel level) {
        return make(level, 1, "create:electron_tube", AllItems.POLISHED_ROSE_QUARTZ.asStack(), AllItems.IRON_SHEET.asStack());
    }

    private static ItemStack deployer(ServerLevel level) {
        var hand = make(level, 3, "create:brass_hand", ItemStack.EMPTY, AllItems.ANDESITE_ALLOY.asStack(), ItemStack.EMPTY,
            sheet(), sheet(), sheet(), ItemStack.EMPTY, sheet(), ItemStack.EMPTY);
        return make(level, 1, "create:deployer", tube(level), AllBlocks.ANDESITE_CASING.asStack(), hand);
    }

    private static ItemStack dock(ServerLevel level, ItemStack mechanism) {
        var arm = make(level, 3, "create:mechanical_arm", sheet(), sheet(), AllItems.ANDESITE_ALLOY.asStack(),
            sheet(), ItemStack.EMPTY, ItemStack.EMPTY, mechanism, AllBlocks.BRASS_CASING.asStack(), ItemStack.EMPTY);
        return make(level, 3, "coppermine:mechanical_assembly_golem", sheet(), tube(level), sheet(),
            AllBlocks.COGWHEEL.asStack(), arm, deployer(level), AllBlocks.COGWHEEL.asStack(),
            AllBlocks.BRASS_CASING.asStack(), AllBlocks.SHAFT.asStack());
    }

    private static void offer(GameTestHelper h, ServerPlayer actor, BlockPos pos, ItemStack part, boolean onDepot) {
        var level = h.getLevel();
        var aim = Vec3.atBottomCenterOf(pos).add(0, onDepot ? .8 : .04, 0);
        var hit = level.clip(new ClipContext(actor.getEyePosition(), aim, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, actor));
        h.assertTrue(hit.getBlockPos().equals(pos) && hit.getDirection() == (onDepot ? Direction.UP : Direction.DOWN)
            && actor.getMainHandItem().isEmpty(), "cannot reach fitting with a free hand");
        actor.setItemInHand(InteractionHand.MAIN_HAND, part);
        actor.gameMode.useItemOn(actor, level, part, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(actor.getMainHandItem().isEmpty(), "part refused");
    }

    private static ItemStack take(GameTestHelper h, DepotBlockEntity depot) {
        var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, depot.getBlockPos(), Direction.UP);
        h.assertTrue(port != null, "missing Depot");
        var taken = port.extractItem(0, 1, false);
        h.assertTrue(taken.getCount() == 1 && depot.getHeldItem().isEmpty(), "bad handoff");
        return taken;
    }

    @GameTest(template = "works_lot", batch = "press_clockworks", timeoutTicks = 3200)
    public static void firstRollFromTheBasinToTheOriginalPressAndBench(GameTestHelper h) {
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 2, 16), Direction.NORTH);
        var level = h.getLevel();
        var lot = shop.lot;
        var surface = lot.local(1, 1, 2);
        // Q is the player's choice. Set the empty Depot aside, keep the actual press.
        h.assertTrue(shop.at(1, 1, 2) instanceof DepotBlockEntity depot && depot.getHeldItem().isEmpty(), "empty Depot");
        var original = level.getBlockState(surface);
        level.setBlockAndUpdate(surface, AllBlocks.BASIN.getDefaultState());
        var basin = (BasinBlockEntity) shop.at(1, 1, 2);
        shop.grow(2);
        var wheel = shop.at(5, 2, 2);
        var builder = IntegratedKilnGameTests.actor(h, lot.local(4, 1, 6));
        builder.setGameMode(GameType.SURVIVAL);
        builder.setShiftKeyDown(false);
        builder.setPos(Vec3.atBottomCenterOf(lot.local(4, 1, 5)));
        var recipe = SequencedAssemblyHelper.findRecipesForProduct(level, AllItems.PRECISION_MECHANISM.get()).getFirst();
        class Trial {
            long start;
            ItemStack first = ItemStack.EMPTY;
            ItemStack worker = ItemStack.EMPTY;
            ProjectTableEntity table;
            ProcessGolemEntity rear;
            DeployerBlockEntity hand;
            DepotBlockEntity bench;
            final CompoundTag ticket = new CompoundTag();

            void arm() {
                var issue = WorkshopTrial.check(level, lot, shop.plan, true);
                h.assertTrue(issue.isEmpty(), issue);
                WorkshopTrial.arm(level, lot, shop.plan, ticket);
                h.assertFalse(WorkshopTrial.remaining(level, lot, shop.plan, ticket).isEmpty(), "credited old work");
                start = h.getTick();
            }

            void finish() {
                var pending = WorkshopTrial.remaining(level, lot, shop.plan, ticket);
                h.assertTrue(pending.isEmpty(), pending);
                WorkshopTrial.clear(level, lot, shop.plan, ticket);
            }

            void log(String event) {
                LOG.info("CLOCK784 {} ticks={}", event, h.getTick() - start);
                start = h.getTick();
            }
            void intact() {
                shop.ready();
                h.assertTrue(shop.at(5, 2, 2) == wheel && hand == shop.at(4, 3, 6) && bench == shop.at(4, 1, 6)
                    && WorkshopClockmaker.ready(level, lot), "lost the wheel or bench");
            }
        }
        var t = new Trial();
        var seq = h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            t.arm();
            for (var stack : List.of(new ItemStack(Items.STONE, 2), new ItemStack(Items.GRAVEL)))
                h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), stack, false).isEmpty(), "charge");
        }).thenWaitUntil(() -> h.assertTrue(!basin.getOutputInventory().isEmpty(), "waiting for cobbled deepslate"))
          .thenExecute(() -> {
              var stone = basin.getOutputInventory().extractItem(0, 64, false);
              h.assertTrue(stone.is(Items.COBBLED_DEEPSLATE) && stone.getCount() == 1
                  && basin.getInputInventory().isEmpty() && basin.getOutputInventory().isEmpty(), "surface still occupied");
              t.finish();
              t.log("Basin");
              level.setBlockAndUpdate(surface, original);
              var paid = deployer(level);
              shop.fit(WorkshopClockmaker.plan());
              t.hand = (DeployerBlockEntity) shop.at(4, 3, 6);
              t.bench = (DepotBlockEntity) shop.at(4, 1, 6);
              h.assertTrue(paid.is(t.hand.getBlockState().getBlock().asItem()), "wrong bench");
              paid.shrink(1);
          }).thenWaitUntil(t::intact).thenExecute(() -> {
              t.start = h.getTick();
              ((DepotBlockEntity) shop.at(1, 1, 2)).setHeldItem(new ItemStack(Items.GOLD_INGOT));
          }).thenWaitUntil(() -> h.assertTrue(((DepotBlockEntity) shop.at(1, 1, 2)).getHeldItem()
              .is(AllItems.GOLDEN_SHEET.get()), "waiting for the original press"))
          .thenExecute(() -> {
              t.log("gold");
              offer(h, builder, t.bench.getBlockPos(), take(h, (DepotBlockEntity) shop.at(1, 1, 2)), true);
          });
        var order = List.of(AllBlocks.COGWHEEL.asItem(), AllBlocks.LARGE_COGWHEEL.asItem(), Items.IRON_NUGGET);
        for (int n = 1; n <= 15; n++) {
            int step = n;
            seq.thenExecute(() -> offer(h, builder, t.hand.getBlockPos(), new ItemStack(order.get((step - 1) % 3)), false))
                .thenWaitUntil(() -> {
                    var work = t.bench.getHeldItem();
                    boolean correct = step == 15
                        ? recipe.value().resultPool.stream().anyMatch(r -> ItemStack.matches(r.getStack(), work))
                        : SequencedAssemblyHelper.matchingTransitionalStep(work, recipe) == step;
                    h.assertTrue(correct && t.hand.getPlayer().getMainHandItem().isEmpty(), "waiting for stroke " + step);
                });
        }
        seq.thenExecute(() -> {
            t.first = take(h, t.bench);
            t.log("15 strokes " + t.first);
            if (t.first.is(AllItems.PRECISION_MECHANISM.get())) {
                t.worker = dock(level, t.first);
                h.assertTrue(t.first.isEmpty(), "mechanism reused");
            }
            shop.grow(3);
            var exit = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.output(VillageBlueprint.PRESS_HOUSE).at(lot));
            exit.policy.ghosts[0] = AllItems.COPPER_SHEET.asStack();
            exit.changed();
        }).thenWaitUntil(t::intact).thenExecute(() -> {
            t.arm();
            ((BarrelBlockEntity) shop.at(1, 1, 4)).setItem(0, new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(((BarrelBlockEntity) shop.at(1, 1, 0)).countItem(AllItems.COPPER_SHEET.get()) == 1,
            "missing front delivery"))
          .thenExecute(() -> {
              t.finish();
              t.log("barrel");
              shop.grow(4);
              t.table = (ProjectTableEntity) shop.at(0, 1, 6);
              t.rear = (ProcessGolemEntity) shop.at(0, 1, 7);
          }).thenWaitUntil(t::intact).thenExecute(() -> {
              t.arm();
              t.rear.select(AllItems.GOLDEN_SHEET.asStack(), null);
              AdvancedWorksGameTests.put(t.table, "minecraft:gold_ingot", 1);
          }).thenWaitUntil(() -> h.assertTrue(t.table.countItem(AllItems.GOLDEN_SHEET.get()) == 1, "IV sheet"))
          .thenExecute(() -> {
              t.finish();
              t.log("IV");
              // A salvage roll stops at IV. Never substitute a free mechanism for a losing roll.
              if (t.worker.isEmpty()) return;
              shop.grow(5);
              h.assertTrue(t.worker.is(shop.at(-1, 1, 6).getBlockState().getBlock().asItem()), "wrong V dock");
              t.worker.shrink(1);
          }).thenWaitUntil(t::intact).thenExecute(() -> {
              h.assertTrue(shop.at(0, 1, 7) == t.rear && shop.at(0, 1, 6) == t.table
                  && t.table.countItem(AllItems.GOLDEN_SHEET.get()) == 1 && t.rear.batches() == 1
                  && ((BarrelBlockEntity) shop.at(1, 1, 0)).countItem(AllItems.COPPER_SHEET.get()) == 1,
                  "lost a worker, paid sheet or shipment");
              if (shop.plan.stage() == 4) {
                  h.assertTrue(!t.first.isEmpty() && !t.first.is(AllItems.PRECISION_MECHANISM.get())
                      && shop.at(-1, 1, 6) == null, "unpaid assembly dock");
                  return;
              }
              var assembly = (AssemblyGolemEntity) shop.at(-1, 1, 6);
              // Ship the retained IV sheet separately. Both docks must earn new receipts before the bonus.
              var shipment = t.table.withdrawDrawer(ProjectTableEntity.GRID, 1, false);
              h.assertTrue(shipment.is(AllItems.GOLDEN_SHEET.get()) && t.table.isEmpty(), "missing IV shipment");
              t.arm();
              h.assertTrue(!WorkshopSpecialists.active(assembly)
                  && assembly.applyPlayerTargetSelection(null, AllItems.PRECISION_MECHANISM.asStack(), null), "V order");
              t.rear.configureProduction(ProductionSettings.NEW_ORDER);
              AdvancedWorksGameTests.put(t.table, "minecraft:gold_ingot", 1);
              AdvancedWorksGameTests.put(t.table, "create:cogwheel", 5);
              AdvancedWorksGameTests.put(t.table, "create:large_cogwheel", 5);
              AdvancedWorksGameTests.put(t.table, "minecraft:iron_nugget", 5);
          }).thenWaitUntil(() -> {
              if (shop.plan.stage() == 4) return;
              var assembly = (AssemblyGolemEntity) shop.at(-1, 1, 6);
              h.assertTrue(assembly.batchesCompleted() == 1 && assembly.pendingOutput().isEmpty(), "V delivery");
          }).thenExecute(() -> {
              t.intact();
              if (shop.plan.stage() == 4) return;
              t.finish();
              h.assertTrue(t.rear.batches() == 2, "missing second press order");
              int outputs = 0;
              for (int i = ProjectTableEntity.GRID; i < t.table.getContainerSize(); i++) {
                  var result = t.table.getItem(i);
                  if (result.isEmpty()) continue;
                  h.assertTrue(recipe.value().resultPool.stream().anyMatch(r -> ItemStack.matches(r.getStack(), result)),
                      "invalid V result " + result);
                  outputs += t.table.drawerCount(i);
                  t.log("V roll " + result);
              }
              h.assertTrue(outputs == 1, "unbalanced V attempt");
              shop.register();
          }).thenWaitUntil(() -> {
              if (shop.plan.stage() == 4) return;
              h.assertTrue(WorkshopSpecialists.active(t.rear)
                  && WorkshopSpecialists.active((AssemblyGolemEntity) shop.at(-1, 1, 6)), "V activation");
          }).thenSucceed();
    }
}
