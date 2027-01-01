package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Integration checks. Run with the indexed socket, server tick and downward port guards installed. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class AssayOutletGameTests {
    private static BarrelBlockEntity barrel(GameTestHelper h, BlockPos pos) {
        h.assertTrue(h.getLevel().isEmptyBlock(pos), "not an optional slot " + pos);
        h.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        return (BarrelBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    private static void fill(BarrelBlockEntity bin) {
        for (int i = 0; i < bin.getContainerSize(); i++) bin.setItem(i, new ItemStack(Items.STONE, 64));
    }

    private static CompoundTag snapshot(HydraulicWashingChamberEntity washer) {
        var saved = new CompoundTag();
        washer.writeModule(saved, washer.getLevel().registryAccess());
        return saved;
    }

    private static void blocked(GameTestHelper h, HydraulicWashingChamberEntity washer) {
        var port = washer.itemPort(Direction.DOWN);
        var before = snapshot(washer);
        h.assertTrue(port.getStackInSlot(0).isEmpty() && port.extractItem(0, 64, true).isEmpty()
            && port.extractItem(0, 64, false).isEmpty() && before.equals(snapshot(washer)),
            "reserved head visible, lost or extracted");
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 420)
    public static void assayHoldsThroughMissingBinLossOfPowerAndManualRecovery(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.WASH_HOUSE, "assay");
        var lot = shop.lot;
        var level = h.getLevel();
        var washer = shop.washer;
        var motor = lot.local(0, 5, 6);
        var drive = level.getBlockState(motor);
        var metal = barrel(h, lot.local(2, 5, 6));
        var other = barrel(h, lot.local(2, 5, 7));
        var user = IntegratedKilnGameTests.actor(h, lot.local(1, 5, 5));
        user.setGameMode(GameType.SURVIVAL);
        // A deterministic restored discharge makes the interruption independent of roll luck.
        var products = new ListTag();
        products.add(new ItemStack(Items.FLINT, 7).save(level.registryAccess()));
        products.add(new ItemStack(Items.IRON_NUGGET, 3).save(level.registryAccess()));
        var save = new CompoundTag();
        save.put("Products", products);
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            shop.order("mixed_fines");
            washer.readModule(save, level.registryAccess());
            blocked(h, washer);
        }).thenIdle(16).thenExecute(() -> {
            h.assertTrue(save.equals(snapshot(washer)) && shop.emptyLeg(4), "missing mate drained the queue");
            level.removeBlock(motor, false);
        }).thenWaitUntil(() -> h.assertTrue(washer.getSpeed() == 0, "shaft still turning")).thenExecute(() -> {
            barrel(h, lot.local(1, 5, 7));
            shop.order("mixed_fines");
            blocked(h, washer);
        }).thenIdle(16).thenExecute(() -> {
            var tails = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 5, 7));
            h.assertTrue(save.equals(snapshot(washer)) && tails.isEmpty() && metal.isEmpty(), "unpowered transfer");
            user.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            FanWorksGameTests.click(user, washer.getBlockPos(), lot.forward().getOpposite(), false);
            h.assertTrue(ItemStack.matches(user.getMainHandItem(), new ItemStack(Items.FLINT, 7)), "manual recovery failed");
            blocked(h, washer);
            level.setBlockAndUpdate(motor, drive);
        }).thenWaitUntil(() -> h.assertTrue(metal.countItem(Items.IRON_NUGGET) == 3, "no restart"))
            .thenIdle(16).thenExecute(() -> {
                h.assertTrue(snapshot(washer).isEmpty() && shop.emptyLeg(4) && other.isEmpty()
                    && metal.countItem(Items.IRON_NUGGET) == 3, "wrong neighbor, double transfer or kiln leak");
                LogUtils.getLogger().info("ASSAY_STOP missing=16 stopped=16 manual_flint=7 restart_nuggets=3");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 620)
    public static void liveMixedAssayKeepsExactlyItsFirstRollAndFiresTheNextPile(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.WASH_HOUSE, "assay");
        var washer = shop.washer;
        var tails = barrel(h, shop.lot.local(1, 5, 7));
        var metal = barrel(h, shop.lot.local(2, 5, 6));
        var inlet = washer.itemPort(Direction.UP);
        var regs = h.getLevel().registryAccess();
        var tin = BuiltInRegistries.ITEM.getOptional(Copperline.id("tin_fines")).orElseThrow();
        var gold = BuiltInRegistries.ITEM.getOptional(Copperline.id("gold_fines")).orElseThrow();
        var tinNugget = BuiltInRegistries.ITEM.getOptional(Copperline.id("tin_nugget")).orElseThrow();
        var paid = new HashMap<Item, Integer>();
        var delivered = new HashMap<Item, Integer>();
        var fines = new HashMap<Item, ItemStack>();
        shop.order("mixed_fines");
        shop.loadFuel();
        class Run {
            long start;
            CompoundTag retained;
            void feed(Item item) {
                fill(tails);
                fill(metal);
                h.assertTrue(inlet.insertItem(0, new ItemStack(item, 64), false).isEmpty(), "refused " + item);
            }
            void finished() {
                h.assertTrue(washer.workingStack().isEmpty() && inlet.getStackInSlot(0).isEmpty(), "still washing");
            }
            void record() {
                retained = snapshot(washer);
                for (var entry : retained.getList("Products", Tag.TAG_COMPOUND)) {
                    var part = ItemStack.parseOptional(regs, (CompoundTag) entry);
                    paid.merge(part.getItem(), part.getCount(), Integer::sum);
                }
                blocked(h, washer);
            }
            void resume() {
                h.assertTrue(retained.equals(snapshot(washer)) && shop.emptyLeg(4), "jam changed the first roll");
                washer.readModule(new CompoundTag(), regs);
                washer.readModule(retained, regs);
                blocked(h, washer);
                tails.clearContent();
                metal.clearContent();
            }
            void check() {
                h.assertTrue(snapshot(washer).isEmpty(), "stranded recovery");
                var actual = new HashMap<Item, Integer>();
                for (var bin : new BarrelBlockEntity[]{tails, metal}) {
                    for (int i = 0; i < bin.getContainerSize(); i++) {
                        var part = bin.getItem(i);
                        if (part.isEmpty()) continue;
                        h.assertTrue(bin == tails ? part.is(Items.FLINT) || part.is(Items.CLAY_BALL)
                            : part.is(Items.IRON_NUGGET) || part.is(tin) || part.is(gold), "misrouted " + part);
                        actual.merge(part.getItem(), part.getCount(), Integer::sum);
                    }
                }
                h.assertTrue(paid.equals(actual) && shop.emptyLeg(4), "reroll, loss or duplication " + paid + " vs " + actual);
                actual.forEach((product, count) -> delivered.merge(product, count, Integer::sum));
                for (int i = 0; i < metal.getContainerSize(); i++) {
                    var part = metal.getItem(i);
                    if (part.is(tin) || part.is(gold)) {
                        var taken = metal.removeItemNoUpdate(i);
                        h.assertFalse(fines.containsKey(taken.getItem()), "unexpected split of one grade");
                        fines.put(taken.getItem(), taken);
                    }
                }
                tails.clearContent();
                metal.clearContent();
                paid.clear();
            }
            void rewash(Item fine) {
                var recovered = fines.remove(fine);
                if (recovered != null) h.assertTrue(inlet.insertItem(0, recovered, false).isEmpty(), "refused recovered fine");
            }
            void fired(Item fine, Item product) {
                h.assertTrue(shop.output.countItem(product) == delivered.getOrDefault(fine, 0) * 3
                    && snapshot(washer).isEmpty(), "still recovering " + fine);
            }
        }
        var run = new Run();
        var sequence = h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> run.start = h.getTick());
        for (var item : new Item[]{Items.GRAVEL, Items.SAND}) {
            sequence.thenExecute(() -> run.feed(item)).thenWaitUntil(run::finished).thenExecute(run::record)
                .thenIdle(16).thenExecute(run::resume).thenWaitUntil(() -> h.assertTrue(snapshot(washer).isEmpty(), "bin still blocked"))
                .thenExecute(run::check);
        }
        sequence.thenExecute(() -> shop.order("wash_fines")).thenExecute(() -> run.rewash(tin)).thenWaitUntil(() -> run.fired(tin, tinNugget))
            .thenExecute(() -> run.rewash(gold)).thenWaitUntil(() -> run.fired(gold, Items.GOLD_NUGGET))
            .thenExecute(() -> shop.order("wash_piles")).thenExecute(() -> shop.feed(1))
            .thenWaitUntil(() -> h.assertTrue(shop.output.countItem(Items.IRON_INGOT) == 3, "kiln failed to follow the catches"))
            .thenExecute(() -> {
                shop.ready();
                h.assertTrue(washer.mediumReady() && shop.emptyLeg(4) && shop.emptyLeg(2)
                    && snapshot(washer).isEmpty(), "residual material");
                run.fired(tin, tinNugget);
                run.fired(gold, Items.GOLD_NUGGET);
                LogUtils.getLogger().info("ASSAY_OUTLET gravel=64 sand=64 iron_pile=1 blocked_ticks=32 recovered={} "
                    + "tin_nuggets={} gold_nuggets={} iron_ingots=3 elapsed={}", delivered, shop.output.countItem(tinNugget),
                    shop.output.countItem(Items.GOLD_NUGGET), h.getTick() - run.start);
            }).thenSucceed();
    }
}
